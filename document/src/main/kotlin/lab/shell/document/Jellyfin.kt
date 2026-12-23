package lab.shell.document

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * How Jellyfin is reached: its address, a user's [token], and that user, whose partly watched items and next episodes are
 * Continue Watching, but for those of nothing watched within [keptFor]. While they've been asked for within [inUseFor],
 * Jellyfin is asked for the partly watched items every [pollInterval], and for the next episodes, which cost it more to
 * work out, every [nextUpInterval] and whenever the partly watched items change. An answer taking longer than [timeout]
 * counts as a failure.
 */
data class JellyfinSettings(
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

/** The Jellyfin adapter: the calls Continue Watching, the [Library], Search and the Screensaver's [LibraryArt] make to Jellyfin's HTTP API through [http], and nothing else. */
internal class Jellyfin(settings: JellyfinSettings, private val http: HttpGet) {
    private val authorization = "Authorization" to """MediaBrowser Token="${settings.token}""""

    /** The partly watched videos of the user [userId], most recently watched first, as Jellyfin orders them. */
    fun resumeItems(userId: String): List<JellyfinItem> {
        val query = "userId=${encode(userId)}&mediaTypes=Video&enableUserData=true" +
            "&$IMAGES_QUERY"
        return items("/UserItems/Resume?$query")
    }

    /**
     * The next episode to watch of each series the user [userId] has watched an episode of since [since], leaving out one
     * that's partly watched, as [resumeItems] has it.
     */
    fun nextUp(userId: String, since: Instant): List<JellyfinItem> = items(
        "/Shows/NextUp?userId=${encode(userId)}&nextUpDateCutoff=${encode(since.toString())}" +
            "&enableResumable=false&disableFirstEpisode=true&enableUserData=true&$IMAGES_QUERY",
    )

    /** The episodes the user [userId] finished last, most recent first, enough of them to tell when each series was watched. */
    fun lastFinishedEpisodes(userId: String): List<JellyfinItem> = items(
        "/Items?userId=${encode(userId)}&recursive=true&includeItemTypes=Episode&filters=IsPlayed" +
            "&sortBy=DatePlayed&sortOrder=Descending&limit=500&enableUserData=true&enableImages=false",
    )

    /** The movies and series the user [userId] may see whose title matches [term], best match first, as Jellyfin orders them. */
    fun search(userId: String, term: String): List<JellyfinItem> = items(
        "/Items?userId=${encode(userId)}&searchTerm=${encode(term)}&recursive=true&includeItemTypes=Movie,Series" +
            "&limit=$MOST_FOUND&enableTotalRecordCount=false&enableUserData=false&enableImages=false",
    )

    /** The [limit] unwatched movies last added, newest first. */
    fun newFilms(userId: String, limit: Int): List<JellyfinItem> = items(unwatchedFilms(userId) + "&sortBy=DateCreated&sortOrder=Descending&limit=$limit")

    /** [limit] unwatched movies picked at random: others every time it's asked. */
    fun someFilms(userId: String, limit: Int): List<JellyfinItem> = items(unwatchedFilms(userId) + "&sortBy=Random&limit=$limit")

    /** Those of the movies [ids] that are still there and unwatched, in no given order. */
    fun stillUnwatched(userId: String, ids: List<String>): List<JellyfinItem> =
        items(unwatchedFilms(userId) + "&ids=${encode(ids.joinToString(","))}")

    private fun unwatchedFilms(userId: String) = library(userId, "Movie") + "&filters=IsUnplayed"

    /** The [limit] series that last had an episode added, latest first, each with how many of its episodes are unwatched. */
    fun latestSeries(userId: String, limit: Int): List<JellyfinItem> =
        items(library(userId, "Series") + "&sortBy=DateLastContentAdded&sortOrder=Descending&limit=$limit")

    private fun library(userId: String, type: String) =
        "/Items?userId=${encode(userId)}&recursive=true&includeItemTypes=$type&collapseBoxSetItems=false" +
            "&enableUserData=true&enableImageTypes=${JellyfinImageType.Primary.apiName}&imageTypeLimit=1"
    /** Movies and series with a backdrop image that the user [userId] may see, a handful in random order, for the Screensaver. */
    fun anyWithBackdrops(userId: String): List<JellyfinItem> = items(
        "/Items?userId=${encode(userId)}&recursive=true&includeItemTypes=Movie,Series&imageTypes=Backdrop&collapseBoxSetItems=false" +
            "&sortBy=Random&limit=50&enableUserData=false&$IMAGES_QUERY",
    )

    private fun items(pathAndQuery: String): List<JellyfinItem> =
        JellyfinJson.decodeFromString<ItemsResult>(http.getBytes(pathAndQuery, authorization).decodeToString()).items

    /**
     * The bytes of [image], as JPEG at most [maxWidth] px wide, which is far fewer bytes than an original 4K backdrop
     * image.
     */
    fun image(image: JellyfinImage, maxWidth: Int): ByteArray =
        http.getBytes(
            "/Items/${encode(image.itemId)}/Images/${image.type.apiName}?tag=${encode(image.tag)}&maxWidth=$maxWidth&format=Jpg",
            authorization,
        )

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8") // Android 11 has no overload taking a Charset

    private companion object {
        /** Enough for any title's few words; a search that finds more is better typed further. */
        const val MOST_FOUND = 30

        val JellyfinJson = Json { ignoreUnknownKeys = true }

        /** Asks for one image of each kind artwork is made from. */
        val IMAGES_QUERY = "enableImageTypes=${JellyfinImageType.entries.joinToString(",") { it.apiName }}&imageTypeLimit=1"
    }
}

/** One of an item's images. Jellyfin gives it a new [tag] whenever it changes. */
internal data class JellyfinImage(val itemId: String, val type: JellyfinImageType, val tag: String)

/**
 * The kinds of Jellyfin image artwork is made from, by the name Jellyfin's API gives each. Jellyfin's
 * backdrop image is only source art: it isn't the Shell's Backdrop, which the artwork pipeline renders from it.
 */
internal enum class JellyfinImageType(val apiName: String) {
    /** Jellyfin's wide backdrop image (fan art). */
    BackdropImage("Backdrop"),
    /** A wide thumbnail. */
    Thumb("Thumb"),
    /** The poster, or for an episode a still from it. */
    Primary("Primary"),
}

/** What kind of item Jellyfin says an item is (`BaseItemKind`), e.g. `Episode` or `Movie`. */
@Serializable
@JvmInline
internal value class JellyfinItemType(val name: String) {
    companion object {
        val Episode = JellyfinItemType("Episode")
        val Series = JellyfinItemType("Series")
    }
}

/** Jellyfin's answer to a list of items. */
@Serializable
private data class ItemsResult(@SerialName("Items") val items: List<JellyfinItem> = emptyList())

/** One item (`BaseItemDto`) as Jellyfin lists it, with only the fields read here. */
@Serializable
internal data class JellyfinItem(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String = "",
    @SerialName("Type") val type: JellyfinItemType = JellyfinItemType(""),
    @SerialName("SeriesName") val seriesName: String? = null,
    @SerialName("SeriesId") val seriesId: String? = null,
    /** The season's number, for an episode. */
    @SerialName("ParentIndexNumber") val seasonNumber: Int? = null,
    /** The episode's number in its season, for an episode. */
    @SerialName("IndexNumber") val episodeNumber: Int? = null,
    /** The year a movie came out, or a series began. */
    @SerialName("ProductionYear") val year: Int? = null,
    /** Its length, in ticks of 100 ns. */
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("UserData") val userData: UserData? = null,
    @SerialName("ImageTags") val imageTags: Map<String, String> = emptyMap(),
    @SerialName("BackdropImageTags") val backdropImageTags: List<String> = emptyList(),
    /** For an episode with no backdrop image of its own, the item (its series) whose backdrop image stands in. */
    @SerialName("ParentBackdropItemId") val parentBackdropItemId: String? = null,
    @SerialName("ParentBackdropImageTags") val parentBackdropImageTags: List<String> = emptyList(),
) {
    /**
     * The image its artwork is made from: its own backdrop image, else (for an episode) its series' backdrop
     * image, else its Thumb or Primary image (an episode's Primary is a still from it), else none.
     */
    val art: JellyfinImage? get() =
        backdropImageTags.firstOrNull()?.let { JellyfinImage(id, JellyfinImageType.BackdropImage, it) }
            ?: parentBackdropItemId?.let { parent ->
                parentBackdropImageTags.firstOrNull()?.let { JellyfinImage(parent, JellyfinImageType.BackdropImage, it) }
            }
            ?: tagged(JellyfinImageType.Thumb)
            ?: tagged(JellyfinImageType.Primary)

    /** The upright image of a movie or series, or null if it has none. */
    val cover: JellyfinImage? get() = tagged(JellyfinImageType.Primary)

    private fun tagged(type: JellyfinImageType) = imageTags[type.apiName]?.let { JellyfinImage(id, type, it) }

    @Serializable
    data class UserData(
        /** How far it's been watched, in ticks of 100 ns. */
        @SerialName("PlaybackPositionTicks") val playbackPositionTicks: Long = 0,
        @SerialName("PlayedPercentage") val playedPercentage: Double? = null,
        /** For a series, how many of its episodes are unwatched. */
        @SerialName("UnplayedItemCount") val unplayedItemCount: Int? = null,
        @SerialName("LastPlayedDate") val lastPlayedDate: String? = null,
    ) {
        /** When it was last watched, or null if Jellyfin doesn't say. */
        val lastPlayed: Instant? get() = lastPlayedDate?.let { runCatching { Instant.parse(it) }.getOrNull() }
    }
}
