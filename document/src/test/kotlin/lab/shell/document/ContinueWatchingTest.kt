package lab.shell.document

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import lab.shell.document.FakeJellyfin.Companion.episode
import lab.shell.document.FakeJellyfin.Companion.movie
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.fail
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class ContinueWatchingTest {
    private val jellyfin = FakeJellyfin()
    private val warnings = CopyOnWriteArrayList<String>()
    @Volatile private var changes = 0

    /** Runs [test] on the Continue Watching of [jellyfin], polled often, so that no test waits for long. */
    private fun watching(
        inUseFor: Duration = 1.minutes,
        nextUpInterval: Duration = 1.minutes,
        test: suspend CoroutineScope.(ContinueWatching<String>) -> Unit,
    ) = runBlocking {
        val settings = MediaServerSettings(MediaServerKind.Jellyfin,
            "http://192.168.1.5:8096", FakeJellyfin.TOKEN, FakeJellyfin.USER_ID,
            pollInterval = 10.milliseconds, inUseFor = inUseFor, nextUpInterval = nextUpInterval,
        )
        val watching = ContinueWatching(
            settings, jellyfin,
            decodeArt = { bytes -> bytes.decodeToString().takeIf { it.startsWith("image") } },
            warn = { warnings += it },
            onChange = { changes++ },
        )
        watching.start(this)
        test(watching)
        coroutineContext.cancelChildren()
    }

    /** The first items that pass [check], asked for every few ms for up to 5 s. */
    private suspend fun ContinueWatching<String>.once(check: (List<WatchedItem<String>>) -> Boolean): List<WatchedItem<String>> {
        val start = TimeSource.Monotonic.markNow()
        while (start.elapsedNow() < 5.seconds) {
            items().takeIf(check)?.let { return it }
            delay(5)
        }
        fail("No items passed the check within 5 s; the last were ${items().watching}")
    }

    private val List<WatchedItem<*>>.watching get() = map { it.item.title to it.item.detail }

    private fun daysAgo(days: Long) = Instant.now().minus(days, ChronoUnit.DAYS)

    /** Episode [number] of Severance's second season, 48 min long. */
    private fun severance(number: Int, watchedMinutes: Long = 0, lastPlayed: Instant? = null, backdrop: Boolean = false) = episode(
        "sev-$number", series = "Severance", season = 2, episode = number, runTimeMinutes = 48, watchedMinutes = watchedMinutes,
        lastPlayed = lastPlayed, seriesId = "severance", backdrop = backdrop,
    )

    private val interstellar = movie("film-1", name = "Interstellar", runTimeMinutes = 169, watchedMinutes = 97, lastPlayed = daysAgo(1))

    @Test
    fun `it holds the partly watched items, in Jellyfin's order, each with its title, time left and progress`() {
        jellyfin.resumeItems = listOf(
            episode("ep-205", series = "Severance", season = 2, episode = 5, runTimeMinutes = 48, watchedMinutes = 30),
            movie("film-1", name = "Interstellar", runTimeMinutes = 169, watchedMinutes = 97),
            episode("ep-112", series = "Slow Horses", season = 1, episode = 12, runTimeMinutes = 50, watchedMinutes = 10),
        )
        watching { watching ->
            val items = watching.once { it.isNotEmpty() }.map { it.item }

            assertEquals(
                listOf(
                    Triple("ep-205", "Severance", "S2 · E5 — 18 min left"),
                    Triple("film-1", "Interstellar", "1 h 12 min left"),
                    Triple("ep-112", "Slow Horses", "S1 · E12 — 40 min left"),
                ),
                items.map { Triple(it.mediaItemId.value, it.title, it.detail) },
            )
            listOf(0.625f, 0.574f, 0.2f).zip(items) { expected, item -> assertEquals(expected, item.progress, 0.001f, item.title) }
        }
    }

    @Test
    fun `the next episode of a series is among the partly watched items, by when the series was last watched`() {
        jellyfin.resumeItems = listOf(
            interstellar,
            movie("film-2", name = "Ex Machina", runTimeMinutes = 108, watchedMinutes = 21, lastPlayed = daysAgo(5)),
        )
        jellyfin.nextUp = listOf(severance(6))
        jellyfin.finished = listOf(severance(5, lastPlayed = daysAgo(3)), severance(4, lastPlayed = daysAgo(9)))
        watching { watching ->
            val items = watching.once { it.isNotEmpty() }

            assertEquals(listOf("Interstellar" to "1 h 12 min left", "Severance" to "S2 · E6 — 48 min", "Ex Machina" to "1 h 27 min left"), items.watching)
            assertEquals(0f, items[1].item.progress)
        }
    }

    @Test
    fun `finishing an episode puts the next one in its place at once`() {
        jellyfin.resumeItems = listOf(severance(5, watchedMinutes = 40, lastPlayed = daysAgo(0)))
        watching { watching ->
            watching.once { it.isNotEmpty() }

            jellyfin.nextUp = listOf(severance(6))
            jellyfin.finished = listOf(severance(5, lastPlayed = daysAgo(0)))
            jellyfin.resumeItems = emptyList()

            watching.once { it.watching == listOf("Severance" to "S2 · E6 — 48 min") }
        }
    }

    @Test
    fun `a series has one item, the episode it was last left at`() {
        jellyfin.resumeItems = listOf(severance(2, watchedMinutes = 10, lastPlayed = daysAgo(6)))
        jellyfin.nextUp = listOf(severance(6))
        jellyfin.finished = listOf(severance(5, lastPlayed = daysAgo(3)))
        watching { watching ->
            assertEquals(listOf("Severance" to "S2 · E6 — 48 min"), watching.once { it.isNotEmpty() }.watching)

            jellyfin.resumeItems = listOf(severance(7, watchedMinutes = 10, lastPlayed = daysAgo(0)))

            watching.once { it.watching == listOf("Severance" to "S2 · E7 — 38 min left") }
        }
    }

    @Test
    fun `what hasn't been watched for four weeks is left out, partly watched or a next episode`() {
        jellyfin.resumeItems = listOf(
            movie("film-1", name = "Interstellar", runTimeMinutes = 169, watchedMinutes = 97, lastPlayed = daysAgo(27)),
            movie("film-2", name = "Ex Machina", runTimeMinutes = 108, watchedMinutes = 21, lastPlayed = daysAgo(29)),
        )
        jellyfin.nextUp = listOf(severance(6))
        jellyfin.finished = listOf(severance(5, lastPlayed = daysAgo(29)))
        watching { watching ->
            assertEquals(listOf("Interstellar" to "1 h 12 min left"), watching.once { it.isNotEmpty() }.watching)
        }
    }

    @Test
    fun `while only the next episodes fail, the last ones stay and the partly watched items are up to date`() {
        jellyfin.resumeItems = listOf(interstellar)
        jellyfin.nextUp = listOf(severance(6))
        jellyfin.finished = listOf(severance(5, lastPlayed = daysAgo(3)))
        watching(nextUpInterval = 10.milliseconds) { watching ->
            watching.once { it.size == 2 }

            jellyfin.nextUpFails = true
            jellyfin.resumeItems = listOf(movie("film-1", name = "Interstellar", runTimeMinutes = 169, watchedMinutes = 109, lastPlayed = daysAgo(0)))

            watching.once { it.watching == listOf("Interstellar" to "1 h left", "Severance" to "S2 · E6 — 48 min") }
        }
    }

    @Test
    fun `while Jellyfin fails, the last good items and their art stay, until it recovers`() {
        jellyfin.resumeItems = listOf(severance(5, watchedMinutes = 30, backdrop = true))
        jellyfin.images["sev-5/Backdrop"] = "image of the severed floor"
        watching { watching ->
            watching.once { it.isNotEmpty() }

            jellyfin.resumeFails = true
            jellyfin.resumeItems = listOf(severance(5, watchedMinutes = 44, backdrop = true))
            val polls = jellyfin.resumeRequests
            val failing = watching.once { jellyfin.resumeRequests > polls + 3 }
            assertEquals(listOf("Severance" to "S2 · E5 — 18 min left"), failing.watching)
            assertEquals("image of the severed floor", failing.single().artwork.art?.image)

            jellyfin.resumeFails = false
            watching.once { it.watching == listOf("Severance" to "S2 · E5 — 4 min left") }
        }
        assertEquals(true, warnings.any { "last good result stays" in it })
    }

    @Test
    fun `while Jellyfin has failed every poll so far there are no items`() {
        jellyfin.resumeItems = listOf(severance(5, watchedMinutes = 30))
        jellyfin.resumeFails = true
        watching { watching ->
            assertEquals(emptyList(), watching.once { jellyfin.resumeRequests > 2 }.watching)
        }
    }

    @Test
    fun `it's told of a change once, and not of polls that change nothing`() {
        jellyfin.resumeItems = listOf(severance(5, watchedMinutes = 30))
        watching { watching ->
            watching.once { jellyfin.resumeRequests > 5 }
            assertEquals(1, changes)
        }
    }

    @Test
    fun `Jellyfin is asked only while the items are, and again once they are`() {
        jellyfin.resumeItems = listOf(severance(5, watchedMinutes = 30))
        watching(inUseFor = 100.milliseconds) { watching ->
            watching.once { it.isNotEmpty() }
            delay(300)
            val polls = jellyfin.resumeRequests
            delay(200)
            assertEquals(polls, jellyfin.resumeRequests)

            watching.once { jellyfin.resumeRequests > polls }
        }
    }

    @Test
    fun `an item's art is its own backdrop image, else its series', else its own image`() {
        jellyfin.resumeItems = listOf(
            movie("film-1", name = "Interstellar", runTimeMinutes = 169, watchedMinutes = 97, backdrop = true),
            episode("ep-205", series = "Severance", season = 2, episode = 5, runTimeMinutes = 48, watchedMinutes = 30, seriesBackdrop = true),
            episode("ep-112", series = "Slow Horses", season = 1, episode = 12, runTimeMinutes = 50, watchedMinutes = 10),
        )
        jellyfin.images["film-1/Backdrop"] = "image of a black hole"
        jellyfin.images["series-ep-205/Backdrop"] = "image of the severed floor"
        jellyfin.images["ep-112/Primary"] = "image of Slough House"
        watching { watching ->
            assertEquals(
                listOf("image of a black hole", "image of the severed floor", "image of Slough House"),
                watching.once { it.size == 3 }.map { it.artwork.art?.image },
            )
        }
    }

    @Test
    fun `an item whose art Jellyfin can't give, or gives as no image, is there without`() {
        jellyfin.resumeItems = listOf(
            movie("film-1", name = "Interstellar", runTimeMinutes = 169, watchedMinutes = 97, backdrop = true),
            movie("film-2", name = "Ex Machina", runTimeMinutes = 108, watchedMinutes = 21, backdrop = true),
        )
        jellyfin.images["film-2/Backdrop"] = "<html>"
        watching { watching ->
            val items = watching.once { it.size == 2 }

            assertEquals(listOf("Interstellar", "Ex Machina"), items.map { it.artwork.title })
            items.forEach { assertNull(it.artwork.art) }
        }
    }

    @Test
    fun `an item's art is fetched once while it's unchanged, however often Jellyfin is polled`() {
        jellyfin.resumeItems = listOf(severance(5, watchedMinutes = 30, backdrop = true))
        jellyfin.images["sev-5/Backdrop"] = "image of the severed floor"
        watching { watching ->
            watching.once { it.isNotEmpty() }
            jellyfin.resumeItems = listOf(severance(5, watchedMinutes = 40, backdrop = true))
            watching.once { it.single().item.progress > 0.7f }

            assertEquals(listOf("sev-5/Backdrop"), jellyfin.imageRequests)
        }
    }
}
