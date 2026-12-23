package lab.shell.document

import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The kinds of Media Server the TV can be connected to, each by the [title] viewers know it by. */
enum class MediaServerKind(val title: String) { Jellyfin("Jellyfin"), Plex("Plex") }

/**
 * How the viewer's Media Server is reached: what [kind] it is, its address, a user's [token], and that user (Plex tells who
 * they are by the token alone, so [userId] is only for Jellyfin). While its content has been asked for within [inUseFor], it's
 * asked for Continue Watching every [pollInterval]. From Jellyfin, items of nothing watched within [keptFor] are left out, and
 * the next episodes, which cost it more to work out, are asked for only every [nextUpInterval] and whenever the partly watched
 * items change. An answer taking longer than [timeout] counts as a failure.
 */
data class MediaServerSettings(
    val kind: MediaServerKind,
    val url: String,
    val token: String,
    val userId: String,
    val pollInterval: Duration = DEFAULT_POLL_INTERVAL,
    val timeout: Duration = 5.seconds,
    val inUseFor: Duration = DEFAULT_IN_USE_FOR,
    val keptFor: Duration = DEFAULT_KEPT_FOR,
    val nextUpInterval: Duration = 1.minutes,
) {
    companion object {
        /** Often enough that a position from playback is there soon after the viewer returns to the Shell. */
        val DEFAULT_POLL_INTERVAL = 5.seconds

        /** A little more than the wait between two documents (15 s in the foreground), so it's never paused between them. */
        val DEFAULT_IN_USE_FOR = 20.seconds

        /** Long enough for a series watched now and then, short enough that what was given up on goes. */
        val DEFAULT_KEPT_FOR = 28.days
    }
}

/**
 * GETs from one server, by Android's HTTP client on the TV. Anything but a 200 whose whole body comes in time throws. It
 * blocks, so it's called off the main thread.
 */
fun interface HttpGet {
    /** The body of the answer to [pathAndQuery] (e.g. `/metrics`), asked with [headers]. */
    fun getBytes(pathAndQuery: String, vararg headers: Pair<String, String>): ByteArray
}

/**
 * All that Continue Watching, the [Library], Search and the Screensaver's [LibraryArt] ask of the viewer's Media Server, each
 * as the user it's connected as. Every call blocks, and throws if the server can't answer it.
 */
internal interface MediaServer {
    /** What the viewer is watching, most recently watched first: partly watched items and next episodes, one for each series. */
    fun watching(): List<MediaItem>

    /** The movies and series whose title matches [term], best match first. */
    fun search(term: String): List<MediaItem>

    /** The [limit] unwatched movies last added, newest first. */
    fun newFilms(limit: Int): List<MediaItem>

    /** [limit] unwatched movies picked at random: others every time it's asked. */
    fun someFilms(limit: Int): List<MediaItem>

    /** Those of the movies [ids] that are still there and unwatched, in no given order. */
    fun stillUnwatched(ids: List<String>): List<MediaItem>

    /** The [limit] series that last had an episode added, latest first, each with how many of its episodes are unwatched. */
    fun latestSeries(limit: Int): List<MediaItem>

    /** Movies and series with wide art, a handful in random order, for the Screensaver. */
    fun anyWithBackdrops(): List<MediaItem>

    /** The bytes of [image], as JPEG at most [maxWidth] px wide, which is far fewer bytes than an original 4K one. */
    fun image(image: MediaImage, maxWidth: Int): ByteArray
}

/** The adapter for [settings]' kind of server, which is asked through [http]; [warn] is told, for the log, of what it couldn't give. */
internal fun mediaServer(settings: MediaServerSettings, http: HttpGet, warn: (String) -> Unit = {}): MediaServer = when (settings.kind) {
    MediaServerKind.Jellyfin -> Jellyfin(settings, http, warn)
    MediaServerKind.Plex -> Plex(settings, http)
}

/** One of a Media Server's images, by its [path] there, which changes whenever the image does. */
internal data class MediaImage(val path: String)

internal enum class MediaItemType { Movie, Series, Episode }

/** A movie, series or episode, as either kind of Media Server has it. */
internal data class MediaItem(
    val id: String,
    val name: String,
    val type: MediaItemType,
    /** For an episode, its series. */
    val seriesName: String? = null,
    val seriesId: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    /** The year a movie came out, or a series began. */
    val year: Int? = null,
    val length: Duration? = null,
    /** How far it's been watched. */
    val position: Duration = Duration.ZERO,
    /** How much of it has been watched, from 0 to 1, if the server says so but not its length. */
    val fractionWatched: Double? = null,
    /** For a series, how many of its episodes are unwatched. */
    val unwatchedEpisodes: Int? = null,
    /** The image its artwork is made from: a wide one if there is one. */
    val art: MediaImage? = null,
    /** The upright image of a movie or series. */
    val cover: MediaImage? = null,
) {
    /** The show whose page it's on in the server's App: an episode's series, or a series itself. */
    val show: MediaItemId? get() = (if (type == MediaItemType.Series) id else seriesId)?.let(::MediaItemId)
}

/** This length in the viewer's words, rounded up to the minute, so it never says "0 min left" while something is. */
internal fun Duration.inWords(): String {
    val minutes = ceil(inWholeMilliseconds / 60_000.0).toLong()
    return when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0L -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}
