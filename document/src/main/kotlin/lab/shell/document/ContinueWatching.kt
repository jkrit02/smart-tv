package lab.shell.document

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * The Continue Watching of [settings]' user: the partly watched items and the next episode of each series being watched,
 * most recently watched first, as their Media Server has them (see [MediaServer.watching]). It's polled from the server on its
 * own interval and held, so the home document serves the latest result without waiting on it. While the server fails or is too
 * slow, the last good result stays, items, art and all; only until it first answers is Continue Watching empty. The rest of the
 * document is untouched. Polling pauses once the items haven't been asked for within [MediaServerSettings.inUseFor], and
 * carries on when they are.
 *
 * Each item's artwork is made from its art on the server (see [MediaItem.art]), fetched when the server is polled, not
 * when the Shell asks, and held only while Continue Watching holds the item.
 *
 * The server is asked through [http]. [decodeArt] makes an image's bytes into source art, whatever the platform holds that
 * as, or null if they aren't an image. [warn] is told, for the log, of whatever it couldn't give, and [onChange]
 * whenever the items have changed, both off the main thread.
 */
class ContinueWatching<A : Any>(
    private val settings: MediaServerSettings,
    http: HttpGet,
    decodeArt: (ByteArray) -> A?,
    private val warn: (String) -> Unit,
    private val onChange: () -> Unit = {},
) {
    private val server = mediaServer(settings, http, warn)

    @Volatile private var latest = emptyList<WatchedItem<A>>()

    /** When [items] were last asked for, so that the server is polled only while they're in use. */
    @Volatile private var asked = TimeSource.Monotonic.markNow()

    /** Touched only by [poll]. */
    private val sourceArt = SourceArt(server, SOURCE_WIDTH, decodeArt, warn)

    /** The latest Continue Watching items, most recently watched first, each with what its artwork is made from. */
    fun items(): List<WatchedItem<A>> {
        asked = TimeSource.Monotonic.markNow()
        return latest
    }

    /** Polls the server in [scope] until it's cancelled. */
    fun start(scope: CoroutineScope) = scope.launch(Dispatchers.IO) {
        while (isActive) {
            // Whatever goes wrong, the loop carries on and the last good result stays.
            try {
                if (asked.elapsedNow() < settings.inUseFor) poll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                warn("Couldn't read Continue Watching from ${settings.kind.title}, so the last good result stays: $e")
            }
            delay(settings.pollInterval)
        }
    }

    private fun poll() {
        val items = server.watching()
        val watching = items.map { item -> WatchedItem(item.toContinueWatching(), ArtworkSource(item.title, item.art?.let(sourceArt::of))) }
        sourceArt.keepOnly(items.mapNotNull { it.art })
        val changed = watching.map { it.item } != latest.map { it.item }
        latest = watching
        if (changed) onChange()
    }

    /** An episode goes by its series' name; the Detail says which episode. */
    private val MediaItem.title get() = if (type == MediaItemType.Episode) seriesName ?: name else name

    /** The item as the Shell gets it, but for its artwork links, which follow the Theme. */
    private fun MediaItem.toContinueWatching() = ContinueWatchingItem(
        mediaItemId = MediaItemId(id),
        title = title,
        detail = detail,
        progress = (length?.let { position / it } ?: fractionWatched ?: 0.0).toFloat().coerceIn(0f, 1f),
        show = show,
    )

    /** E.g. "S2 · E5 — 18 min left" for an episode, "1 h 12 min left" for a movie, "S2 · E6 — 48 min" for one not started. */
    private val MediaItem.detail: String
        get() {
            val episode = when {
                type != MediaItemType.Episode || episodeNumber == null -> null
                seasonNumber == null -> "E$episodeNumber"
                else -> "S$seasonNumber · E$episodeNumber"
            }
            val left = length?.takeIf { it > position }?.let { (it - position).inWords() + if (position > Duration.ZERO) " left" else "" }
            return listOfNotNull(episode, left).joinToString(" — ")
        }

    private companion object {
        /** How wide its art is fetched, in px: enough for the 960×540 tile image. */
        const val SOURCE_WIDTH = 1280
    }
}

/** A Continue Watching item, with no artwork links yet, and what its artwork is made from. */
class WatchedItem<A : Any>(val item: ContinueWatchingItem, val artwork: ArtworkSource<A>)

/** Source art from [server], fetched at most [maxWidth] px wide and held while it's used. It's used from one thread at a time. */
internal class SourceArt<A : Any>(
    private val server: MediaServer,
    private val maxWidth: Int,
    private val decode: (ByteArray) -> A?,
    private val warn: (String) -> Unit,
) {
    private val held = HashMap<MediaImage, DecodedArt<A>>()

    /**
     * The decoded art of [image], fetched from the server only the first time it's needed (a changed image has a
     * new path), or null if the server can't give it as an image: the item then gets art generated from its title
     * and the next poll tries again.
     */
    fun of(image: MediaImage): DecodedArt<A>? = held[image] ?: runCatching {
        val bytes = server.image(image, maxWidth)
        decode(bytes)?.let { DecodedArt(sha256(bytes), it) }
    }.onFailure { warn("Couldn't fetch ${image.path.substringBefore('?')}: $it") }.getOrNull()
        ?.also { held[image] = it }

    /** Forgets all but [images]. */
    fun keepOnly(images: Collection<MediaImage>) {
        held.keys.retainAll(images.toSet())
    }
}
