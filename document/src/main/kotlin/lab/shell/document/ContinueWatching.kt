package lab.shell.document

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import kotlin.math.ceil
import kotlin.time.TimeSource

/**
 * The Continue Watching of [settings]' Jellyfin user: the partly watched items and the next episode of each series
 * being watched, most recently watched first, without those left alone for [JellyfinSettings.keptFor]. It's polled
 * from Jellyfin on its own interval and held, so the home document serves the latest result without waiting on
 * Jellyfin. While Jellyfin fails or is too slow, the last good result stays, items, art and all; only until Jellyfin
 * first answers is Continue Watching empty. The rest of the document is untouched. Polling pauses once the items haven't
 * been asked for within [JellyfinSettings.inUseFor], and carries on when they are.
 *
 * Each item's artwork is made from its Jellyfin art (see [JellyfinItem.art]), fetched when Jellyfin is polled, not
 * when the Shell asks, and held only while Continue Watching holds the item.
 *
 * Jellyfin is asked through [http]. [decodeArt] makes an image's bytes into source art, whatever the platform holds that
 * as, or null if they aren't an image. [warn] is told, for the log, of whatever Jellyfin couldn't give, and [onChange]
 * whenever the items have changed, both off the main thread.
 */
class ContinueWatching<A : Any>(
    private val settings: JellyfinSettings,
    http: HttpGet,
    decodeArt: (ByteArray) -> A?,
    private val warn: (String) -> Unit,
    private val onChange: () -> Unit = {},
) {
    private val userId = settings.userId
    private val jellyfin = Jellyfin(settings, http)

    @Volatile private var latest = emptyList<WatchedItem<A>>()

    /** When [items] were last asked for, so that Jellyfin is polled only while they're in use. */
    @Volatile private var asked = TimeSource.Monotonic.markNow()

    /** The next episodes Jellyfin last gave, for which partly watched items, and when it was asked. Touched only by [poll]. */
    private var nextEpisodes = emptyList<Watched>()
    private var nextEpisodesFor: Set<String>? = null
    private var nextEpisodesAsked = TimeSource.Monotonic.markNow()

    /** Touched only by [poll]. */
    private val sourceArt = SourceArt(jellyfin, SOURCE_WIDTH, decodeArt, warn)

    /** The latest Continue Watching items, most recently watched first, each with what its artwork is made from. */
    fun items(): List<WatchedItem<A>> {
        asked = TimeSource.Monotonic.markNow()
        return latest
    }

    /** Polls Jellyfin in [scope] until it's cancelled. */
    fun start(scope: CoroutineScope) = scope.launch(Dispatchers.IO) {
        while (isActive) {
            // Whatever goes wrong, the loop carries on and the last good result stays.
            try {
                if (asked.elapsedNow() < settings.inUseFor) poll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                warn("Couldn't read Continue Watching from Jellyfin, so the last good result stays: $e")
            }
            delay(settings.pollInterval)
        }
    }

    private fun poll() {
        val since = Instant.now().minus(Duration.ofMillis(settings.keptFor.inWholeMilliseconds))
        val partlyWatched = jellyfin.resumeItems(userId).map { Watched(it, it.userData?.lastPlayed) }
        // An episode finished leaves the partly watched items, so its series' next one shows at the same poll.
        val ids = partlyWatched.mapTo(HashSet()) { it.item.id }
        if (ids != nextEpisodesFor || nextEpisodesAsked.elapsedNow() >= settings.nextUpInterval) {
            nextEpisodesFor = ids
            nextEpisodesAsked = TimeSource.Monotonic.markNow()
            // Without them the partly watched items are still worth showing, up to date.
            runCatching { nextEpisodes(since) }.onSuccess { nextEpisodes = it }
                .onFailure { warn("Couldn't read the next episodes from Jellyfin, so the last ones stay: $it") }
        }
        val items = (partlyWatched + nextEpisodes)
            // An item Jellyfin gives no date for stays, after those it does.
            .filter { it.at == null || it.at >= since }
            .sortedByDescending { it.at ?: Instant.MIN }
            // One tile a series: the episode it was last left at.
            .distinctBy { it.item.seriesId ?: it.item.id }
            .map { it.item }
        val watching = items.map { item -> WatchedItem(item.toContinueWatching(), ArtworkSource(item.title, item.art?.let(sourceArt::of)), item.seriesId?.let(::JellyfinItemId)) }
        sourceArt.keepOnly(items.mapNotNull { it.art })
        val changed = watching.map { it.item } != latest.map { it.item }
        latest = watching
        if (changed) onChange()
    }

    /** An item and when it, or for a next episode its series, was last watched. */
    private class Watched(val item: JellyfinItem, val at: Instant?)

    /**
     * The next episode of each series watched since [since]. It hasn't been watched itself, so its date is that of
     * the last episode of its series to be finished.
     */
    private fun nextEpisodes(since: Instant): List<Watched> {
        val next = jellyfin.nextUp(userId, since)
        if (next.isEmpty()) return emptyList()
        val finished = HashMap<String, Instant>()
        for (episode in jellyfin.lastFinishedEpisodes(userId)) {
            val at = episode.userData?.lastPlayed ?: continue
            finished.merge(episode.seriesId ?: continue, at, ::maxOf)
        }
        return next.mapNotNull { episode -> finished[episode.seriesId]?.let { Watched(episode, it) } }
    }

    /** An episode goes by its series' name; the Detail says which episode. */
    private val JellyfinItem.title get() = if (type == JellyfinItemType.Episode) seriesName ?: name else name

    /** The item as the Shell gets it, but for its artwork links, which follow the Theme. */
    private fun JellyfinItem.toContinueWatching(): ContinueWatchingItem {
        val position = userData?.playbackPositionTicks ?: 0
        val progress = runTimeTicks?.takeIf { it > 0 }?.let { position.toDouble() / it }
            ?: userData?.playedPercentage?.let { it / 100 }
            ?: 0.0
        return ContinueWatchingItem(
            jellyfinItemId = JellyfinItemId(id),
            title = title,
            detail = detail(position),
            progress = progress.toFloat().coerceIn(0f, 1f),
        )
    }

    /** E.g. "S2 · E5 — 18 min left" for an episode, "1 h 12 min left" for a movie, "S2 · E6 — 48 min" for one not started. */
    private fun JellyfinItem.detail(position: Long): String {
        val episode = when {
            type != JellyfinItemType.Episode || episodeNumber == null -> null
            seasonNumber == null -> "E$episodeNumber"
            else -> "S$seasonNumber · E$episodeNumber"
        }
        val left = runTimeTicks?.takeIf { it > position }?.let { length(it - position) + if (position > 0) " left" else "" }
        return listOfNotNull(episode, left).joinToString(" — ")
    }

    private companion object {
        /** How wide its art is fetched, in px: enough for the 960×540 tile image. */
        const val SOURCE_WIDTH = 1280
    }
}

/** A length of [ticks] of 100 ns, as Jellyfin counts time. Rounded up to the minute, so it never says "0 min left" while something is. */
internal fun length(ticks: Long): String {
    val minutes = ceil(ticks / TICKS_PER_MINUTE).toLong()
    return when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0L -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}

private const val TICKS_PER_MINUTE = 600_000_000.0

/** A Continue Watching item, with no artwork links yet, what its artwork is made from and, for an episode, its series. */
class WatchedItem<A : Any>(val item: ContinueWatchingItem, val artwork: ArtworkSource<A>, val seriesId: JellyfinItemId? = null)

/** Source art from [jellyfin], fetched at most [maxWidth] px wide and held while it's used. It's used from one thread at a time. */
internal class SourceArt<A : Any>(
    private val jellyfin: Jellyfin,
    private val maxWidth: Int,
    private val decode: (ByteArray) -> A?,
    private val warn: (String) -> Unit,
) {
    private val held = HashMap<JellyfinImage, DecodedArt<A>>()

    /**
     * The decoded art of [image], fetched from Jellyfin only the first time it's needed (a changed image has a
     * new tag), or null if Jellyfin can't give it as an image: the item then gets art generated from its title
     * and the next poll tries again.
     */
    fun of(image: JellyfinImage): DecodedArt<A>? = held[image] ?: runCatching {
        val bytes = jellyfin.image(image, maxWidth)
        decode(bytes)?.let { DecodedArt(sha256(bytes), it) }
    }.onFailure { warn("Couldn't fetch $image from Jellyfin: $it") }.getOrNull()
        ?.also { held[image] = it }

    /** Forgets all but [images]. */
    fun keepOnly(images: Collection<JellyfinImage>) {
        held.keys.retainAll(images.toSet())
    }
}
