package lab.shell.document

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.EnumMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/**
 * The Library Rows: what [settings]' Jellyfin user could start watching. Like [ContinueWatching], it's polled from Jellyfin
 * and held, only while it's asked for, but no more often than every [interval], as a library changes slowly. A row Jellyfin
 * can't give stays as it last was; the others are still brought up to date.
 *
 * The other parameters are as [ContinueWatching] has them. [today] is the day it is for the viewer.
 */
class Library<A : Any>(
    private val settings: JellyfinSettings,
    http: HttpGet,
    decodeArt: (ByteArray) -> A?,
    private val warn: (String) -> Unit,
    private val onChange: () -> Unit = {},
    private val interval: Duration = 1.minutes,
    private val today: () -> LocalDate = LocalDate::now,
) {
    private val userId = settings.userId
    private val jellyfin = Jellyfin(settings, http)

    @Volatile private var latest: Map<LibraryRowKind, List<FoundPoster<A>>> = emptyMap()

    /** When [rows] were last asked for, so that Jellyfin is polled only while they're in use. */
    @Volatile private var asked = TimeSource.Monotonic.markNow()

    // Touched only by [poll].
    private val sourceArt = SourceArt(jellyfin, SOURCE_WIDTH, decodeArt, warn)
    private val found = EnumMap<LibraryRowKind, List<JellyfinItem>>(LibraryRowKind::class.java)
    private var pickedOn: LocalDate? = null

    /**
     * The latest Library Rows that have anything in them. What's in [watching] is in none of them, nor is any movie in two:
     * they're for finding something else to watch.
     */
    fun rows(watching: List<WatchedItem<A>>): List<FoundRow<A>> {
        asked = TimeSource.Monotonic.markNow()
        val shown = watching.flatMapTo(HashSet()) { listOfNotNull(it.item.jellyfinItemId, it.seriesId) }
        val rows = latest
        return LibraryRowKind.entries.mapNotNull { kind ->
            val posters = rows[kind].orEmpty().filter { it.poster.jellyfinItemId !in shown }.take(ROW_LENGTH)
            shown += posters.map { it.poster.jellyfinItemId }
            if (posters.isEmpty()) null else FoundRow(kind, posters)
        }
    }

    /** Polls Jellyfin in [scope] until it's cancelled. */
    fun start(scope: CoroutineScope) = scope.launch(Dispatchers.IO) {
        var polled: TimeSource.Monotonic.ValueTimeMark? = null
        while (isActive) {
            val due = polled.let { it == null || it.elapsedNow() >= interval }
            // Whatever goes wrong, the loop carries on and the last good result stays.
            try {
                if (due && asked.elapsedNow() < settings.inUseFor) {
                    polled = TimeSource.Monotonic.markNow()
                    // A row that failed is tried again at the next turn, not only after the interval.
                    if (!poll()) polled = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                warn("Couldn't read the library from Jellyfin, so the last good result stays: $e")
            }
            delay(settings.pollInterval)
        }
    }

    /** Whether Jellyfin gave every row. */
    private fun poll(): Boolean {
        var complete = true
        for (kind in LibraryRowKind.entries) {
            runCatching { ask(kind) }.onSuccess { found[kind] = it }.onFailure {
                complete = false
                warn("Couldn't read $kind from Jellyfin, so the last ones stay: $it")
            }
        }
        val rows = found.mapValues { (_, items) -> items.map(::poster) }
        sourceArt.keepOnly(found.values.flatten().mapNotNull { it.cover })
        val changed = rows.mapValues { (_, posters) -> posters.map { it.poster } } != latest.mapValues { (_, posters) -> posters.map { it.poster } }
        latest = rows
        if (changed) onChange()
        return complete
    }

    private fun ask(kind: LibraryRowKind): List<JellyfinItem> = when (kind) {
        LibraryRowKind.NewFilms -> jellyfin.newFilms(userId, ASKED)
        // A series has no filter of its own for this, so those watched to the end are left out here.
        LibraryRowKind.NewShows -> jellyfin.latestSeries(userId, SERIES_ASKED).filter { (it.userData?.unplayedItemCount ?: 0) > 0 }.take(ASKED)
        LibraryRowKind.UnseenFilms -> unseenFilms()
    }

    /** The day's picks, picked once a day so they don't change under the viewer, but for those watched since. */
    private fun unseenFilms(): List<JellyfinItem> {
        val day = today()
        val picks = found[LibraryRowKind.UnseenFilms]
        if (day != pickedOn || picks.isNullOrEmpty()) return jellyfin.someFilms(userId, ASKED).also { pickedOn = day }
        val still = jellyfin.stillUnwatched(userId, picks.map { it.id }).associateBy { it.id }
        return picks.mapNotNull { still[it.id] }
    }

    private fun poster(item: JellyfinItem): FoundPoster<A> {
        val cover = item.cover?.let(sourceArt::of)
        return FoundPoster(
            Poster(JellyfinItemId(item.id), item.name, item.detail, hasCover = cover != null),
            ArtworkSource(item.name, cover),
        )
    }

    /** E.g. "2014 · 2 h 49 min" for a movie, "2022 · 3 episodes to watch" for a series. */
    private val JellyfinItem.detail: String
        get() {
            val toWatch = userData?.unplayedItemCount
            val size = when {
                type == JellyfinItemType.Series -> toWatch?.let { if (it == 1) "1 episode to watch" else "$it episodes to watch" }
                else -> runTimeTicks?.takeIf { it > 0 }?.let(::length)
            }
            return listOfNotNull(year?.toString(), size).joinToString(" · ")
        }

    companion object {
        /** The most Posters in a Library Row: a few screens' width, and few enough for the TV's memory. */
        const val ROW_LENGTH = 10

        /** How many are asked for, so a row is still full without what's being watched or in another row. */
        private const val ASKED = 2 * ROW_LENGTH

        /** More for the series, as those watched to the end are among them. */
        private const val SERIES_ASKED = 5 * ROW_LENGTH

        /** How wide a cover is fetched, in px: enough for the 216×324 tile image, and for a Backdrop, which is blurred. */
        private const val SOURCE_WIDTH = 320
    }
}

/** A Library Row, with no artwork links yet. */
class FoundRow<A : Any>(val kind: LibraryRowKind, val posters: List<FoundPoster<A>>)

/** A Poster, with no artwork links yet, and what its artwork is made from. */
class FoundPoster<A : Any>(val poster: Poster, val artwork: ArtworkSource<A>)
