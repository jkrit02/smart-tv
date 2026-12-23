package lab.shell.document

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.time.Duration
import java.time.Instant
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.TimeSource

/** The Jellyfin adapter: the calls to Jellyfin's HTTP API, made through [http]. [watching] is called from one thread at a time. */
internal class Jellyfin(private val settings: MediaServerSettings, private val http: HttpGet, private val warn: (String) -> Unit) : MediaServer {
    private val userId = settings.userId
    private val authorization = "Authorization" to """MediaBrowser Token="${settings.token}""""

    /** The next episodes Jellyfin last gave, for which partly watched items, and when it was asked. Touched only by [watching]. */
    private var nextEpisodes = emptyList<Watched>()
    private var nextEpisodesFor: Set<String>? = null
    private var nextEpisodesAsked = TimeSource.Monotonic.markNow()

    override fun watching(): List<MediaItem> {
        val since = Instant.now().minus(Duration.ofMillis(settings.keptFor.inWholeMilliseconds))
        val partlyWatched = resumeItems().map { Watched(it, it.userData?.lastPlayed) }
        // An episode finished leaves the partly watched items, so its series' next one shows at the same poll.
        val ids = partlyWatched.mapTo(HashSet()) { it.item.id }
        if (ids != nextEpisodesFor || nextEpisodesAsked.elapsedNow() >= settings.nextUpInterval) {
            nextEpisodesFor = ids
            nextEpisodesAsked = TimeSource.Monotonic.markNow()
            // Without them the partly watched items are still worth showing, up to date.
            runCatching { nextEpisodes(since) }.onSuccess { nextEpisodes = it }
                .onFailure { warn("Couldn't read the next episodes from Jellyfin, so the last ones stay: $it") }
        }
        return (partlyWatched + nextEpisodes)
            // An item Jellyfin gives no date for stays, after those it does.
            .filter { it.at == null || it.at >= since }
            .sortedByDescending { it.at ?: Instant.MIN }
            // One tile a series: the episode it was last left at.
            .distinctBy { it.item.seriesId ?: it.item.id }
            .map { it.item.toMediaItem() }
    }

    /** An item and when it, or for a next episode its series, was last watched. */
    private class Watched(val item: JellyfinItem, val at: Instant?)

    /**
     * The next episode of each series watched since [since]. It hasn't been watched itself, so its date is that of
     * the last episode of its series to be finished.
     */
    private fun nextEpisodes(since: Instant): List<Watched> {
        val next = nextUp(since)
        if (next.isEmpty()) return emptyList()
        val finished = HashMap<String, Instant>()
        for (episode in lastFinishedEpisodes()) {
            val at = episode.userData?.lastPlayed ?: continue
            finished.merge(episode.seriesId ?: continue, at, ::maxOf)
        }
        return next.mapNotNull { episode -> finished[episode.seriesId]?.let { Watched(episode, it) } }
    }

    /** The user's partly watched videos, most recently watched first, as Jellyfin orders them. */
    private fun resumeItems(): List<JellyfinItem> {
        val query = "userId=${encode(userId)}&mediaTypes=Video&enableUserData=true" +
            "&$IMAGES_QUERY"
        return items("/UserItems/Resume?$query")
    }

    /**
     * The next episode to watch of each series the user has watched an episode of since [since], leaving out one
     * that's partly watched, as [resumeItems] has it.
     */
    private fun nextUp(since: Instant): List<JellyfinItem> = items(
        "/Shows/NextUp?userId=${encode(userId)}&nextUpDateCutoff=${encode(since.toString())}" +
            "&enableResumable=false&disableFirstEpisode=true&enableUserData=true&$IMAGES_QUERY",
    )

    /** The episodes the user finished last, most recent first, enough of them to tell when each series was watched. */
    private fun lastFinishedEpisodes(): List<JellyfinItem> = items(
        "/Items?userId=${encode(userId)}&recursive=true&includeItemTypes=Episode&filters=IsPlayed" +
            "&sortBy=DatePlayed&sortOrder=Descending&limit=500&enableUserData=true&enableImages=false",
    )

    override fun search(term: String): List<MediaItem> = mediaItems(
        "/Items?userId=${encode(userId)}&searchTerm=${encode(term)}&recursive=true&includeItemTypes=Movie,Series" +
            "&limit=$MOST_FOUND&enableTotalRecordCount=false&enableUserData=false&enableImages=false",
    )

    override fun newFilms(limit: Int): List<MediaItem> = mediaItems(unwatchedFilms() + "&sortBy=DateCreated&sortOrder=Descending&limit=$limit")

    override fun someFilms(limit: Int): List<MediaItem> = mediaItems(unwatchedFilms() + "&sortBy=Random&limit=$limit")

    override fun stillUnwatched(ids: List<String>): List<MediaItem> =
        mediaItems(unwatchedFilms() + "&ids=${encode(ids.joinToString(","))}")

    private fun unwatchedFilms() = library("Movie") + "&filters=IsUnplayed"

    override fun latestSeries(limit: Int): List<MediaItem> =
        mediaItems(library("Series") + "&sortBy=DateLastContentAdded&sortOrder=Descending&limit=$limit")

    private fun library(type: String) =
        "/Items?userId=${encode(userId)}&recursive=true&includeItemTypes=$type&collapseBoxSetItems=false" +
            "&enableUserData=true&enableImageTypes=${JellyfinImageType.Primary.apiName}&imageTypeLimit=1"

    override fun anyWithBackdrops(): List<MediaItem> = mediaItems(
        "/Items?userId=${encode(userId)}&recursive=true&includeItemTypes=Movie,Series&imageTypes=Backdrop&collapseBoxSetItems=false" +
            "&sortBy=Random&limit=50&enableUserData=false&$IMAGES_QUERY",
    )

    private fun mediaItems(pathAndQuery: String) = items(pathAndQuery).map { it.toMediaItem() }

    private fun items(pathAndQuery: String): List<JellyfinItem> =
        JellyfinJson.decodeFromString<ItemsResult>(http.getBytes(pathAndQuery, authorization).decodeToString()).items

    override fun image(image: MediaImage, maxWidth: Int): ByteArray = http.getBytes("${image.path}&maxWidth=$maxWidth&format=Jpg", authorization)

    private companion object {
        /** Enough for any title's few words; a search that finds more is better typed further. */
        const val MOST_FOUND = 30

        val JellyfinJson = Json { ignoreUnknownKeys = true }

        /** Asks for one image of each kind artwork is made from. */
        val IMAGES_QUERY = "enableImageTypes=${JellyfinImageType.entries.joinToString(",") { it.apiName }}&imageTypeLimit=1"
    }
}

internal fun encode(value: String): String = URLEncoder.encode(value, "UTF-8") // Android 11 has no overload taking a Charset

/** One of an item's images, at most as wide as asked for. Jellyfin gives it a new [tag] whenever it changes. */
private fun jellyfinImage(itemId: String, type: JellyfinImageType, tag: String) =
    MediaImage("/Items/${encode(itemId)}/Images/${type.apiName}?tag=${encode(tag)}")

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
    val art: MediaImage? get() =
        backdropImageTags.firstOrNull()?.let { jellyfinImage(id, JellyfinImageType.BackdropImage, it) }
            ?: parentBackdropItemId?.let { parent ->
                parentBackdropImageTags.firstOrNull()?.let { jellyfinImage(parent, JellyfinImageType.BackdropImage, it) }
            }
            ?: tagged(JellyfinImageType.Thumb)
            ?: tagged(JellyfinImageType.Primary)

    /** The upright image of a movie or series, or null if it has none. */
    val cover: MediaImage? get() = tagged(JellyfinImageType.Primary)

    fun toMediaItem() = MediaItem(
        id = id,
        name = name,
        type = when (type) {
            JellyfinItemType.Episode -> MediaItemType.Episode
            JellyfinItemType.Series -> MediaItemType.Series
            else -> MediaItemType.Movie
        },
        seriesName = seriesName,
        seriesId = seriesId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        year = year,
        length = runTimeTicks?.takeIf { it > 0 }?.ticks,
        position = (userData?.playbackPositionTicks ?: 0).ticks,
        fractionWatched = userData?.playedPercentage?.let { it / 100 },
        unwatchedEpisodes = userData?.unplayedItemCount,
        art = art,
        cover = cover,
    )

    private fun tagged(type: JellyfinImageType) = imageTags[type.apiName]?.let { jellyfinImage(id, type, it) }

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

/** This many of Jellyfin's ticks, of 100 ns. */
private val Long.ticks get() = (this / 10).microseconds
