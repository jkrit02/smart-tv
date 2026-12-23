package lab.shell.document

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import lab.shell.document.FakeJellyfin.Companion.movie
import lab.shell.document.FakeJellyfin.Companion.series
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** What Watch offers from Jellyfin that the viewer isn't watching yet. */
class LibraryTest {
    private val jellyfin = FakeJellyfin()
    private val warnings = CopyOnWriteArrayList<String>()
    @Volatile private var changes = 0
    @Volatile private var today = LocalDate.of(2026, 1, 5)

    private fun library(test: suspend CoroutineScope.(Library<String>) -> Unit) = runBlocking {
        val settings = MediaServerSettings(MediaServerKind.Jellyfin, "http://192.168.1.5:8096", FakeJellyfin.TOKEN, FakeJellyfin.USER_ID, pollInterval = 10.milliseconds, inUseFor = 1.minutes)
        val library = Library(
            settings, jellyfin,
            decodeArt = { bytes -> bytes.decodeToString().takeIf { it.startsWith("image") } },
            warn = { warnings += it }, onChange = { changes++ }, interval = 10.milliseconds, today = { today },
        )
        library.start(this)
        test(library)
        coroutineContext.cancelChildren()
    }

    private suspend fun Library<String>.once(
        watching: List<WatchedItem<String>> = emptyList(), check: (Map<LibraryRowKind, List<String>>) -> Boolean,
    ): List<FoundRow<String>> {
        val start = TimeSource.Monotonic.markNow()
        while (start.elapsedNow() < 5.seconds) {
            rows(watching).takeIf { check(it.titles) }?.let { return it }
            delay(5)
        }
        fail("No rows passed the check within 5 s; the last were ${rows(watching).titles}")
    }

    private val List<FoundRow<String>>.titles get() = associate { row -> row.kind to row.posters.map { it.poster.title } }

    private fun film(name: String) = movie(name.lowercase(), name, runTimeMinutes = 169, watchedMinutes = 0)

    private fun watched(id: String, seriesId: String? = null) = WatchedItem<String>(
        ContinueWatchingItem(MediaItemId(id), id, "", 0f, show = seriesId?.let(::MediaItemId)), ArtworkSource(id, null),
    )

    @Test
    fun `it has the new films, the series with episodes to watch and other unseen films, each with its year and size`() {
        jellyfin.films = listOf(film("Interstellar"))
        jellyfin.series = listOf(series("sev", "Severance", 2022, unwatched = 3), series("done", "Finished", 2010, unwatched = 0), series("one", "Andor", 2022, unwatched = 1))
        jellyfin.randomFilms = listOf(film("Alien"))
        library { library ->
            val rows = library.once { it.size == 3 }

            assertEquals(LibraryRowKind.entries, rows.map { it.kind })
            assertEquals(
                listOf("Interstellar" to "2014 · 2 h 49 min", "Severance" to "2022 · 3 episodes to watch", "Andor" to "2022 · 1 episode to watch", "Alien" to "2014 · 2 h 49 min"),
                rows.flatMap { it.posters }.map { it.poster.title to it.poster.detail },
            )
        }
    }

    @Test
    fun `what's being watched is left out, by film or by series, and no film is in two rows`() {
        jellyfin.films = listOf(film("Dune"), film("Interstellar"))
        jellyfin.series = listOf(series("sev", "Severance", 2022, unwatched = 3), series("and", "Andor", 2022, unwatched = 1))
        jellyfin.randomFilms = listOf(film("Interstellar"), film("Dune"), film("Alien"))
        library { library ->
            val rows = library.once(listOf(watched("dune"), watched("sev-5", seriesId = "sev"))) { it.size == 3 }

            assertEquals(
                mapOf(LibraryRowKind.NewFilms to listOf("Interstellar"), LibraryRowKind.NewShows to listOf("Andor"), LibraryRowKind.UnseenFilms to listOf("Alien")),
                rows.titles,
            )
        }
    }

    @Test
    fun `a row is at most ten long, and one with nothing in it isn't there`() {
        jellyfin.films = (1..20).map { film("Film $it") }
        jellyfin.randomFilms = (1..10).map { film("Film $it") }
        library { library ->
            assertEquals(mapOf(LibraryRowKind.NewFilms to (1..10).map { "Film $it" }), library.once { it.isNotEmpty() }.titles)
        }
    }

    @Test
    fun `the unseen films are picked once a day, and one watched since goes`() {
        jellyfin.randomFilms = listOf(film("Alien"), film("Heat"))
        library { library ->
            library.once { it[LibraryRowKind.UnseenFilms] == listOf("Alien", "Heat") }
            assertEquals(1, jellyfin.randomRequests)

            jellyfin.films = (1..10).map { film("New $it") } + film("Heat")
            library.once { it[LibraryRowKind.UnseenFilms] == listOf("Heat") }
            assertEquals(1, jellyfin.randomRequests)

            jellyfin.randomFilms = listOf(film("Ronin"))
            today = today.plusDays(1)
            library.once { it[LibraryRowKind.UnseenFilms] == listOf("Ronin") }
        }
    }

    @Test
    fun `while one row fails, it stays as it was and the others are up to date`() {
        jellyfin.films = listOf(film("Dune"))
        jellyfin.series = listOf(series("sev", "Severance", 2022, unwatched = 3))
        library { library ->
            library.once { it.size == 2 }
            jellyfin.seriesFail = true
            jellyfin.films = listOf(film("Alien"))

            library.once { it == mapOf(LibraryRowKind.NewFilms to listOf("Alien"), LibraryRowKind.NewShows to listOf("Severance")) }
        }
        assertTrue(warnings.any { "NewShows" in it })
    }

    @Test
    fun `a poster's art is its cover, fetched once, and one without is marked so`() {
        jellyfin.films = listOf(film("Dune"), film("Alien"))
        jellyfin.images["dune/Primary"] = "image of a worm"
        library { library ->
            val posters = library.once { it.isNotEmpty() }.single().posters

            assertEquals(listOf("image of a worm", null), posters.map { it.artwork.art?.image })
            assertEquals(listOf(true, false), posters.map { it.poster.hasCover })
            delay(100)
            assertEquals(1, jellyfin.imageRequests.count { it == "dune/Primary" })
            assertEquals(1, changes)
        }
    }
}
