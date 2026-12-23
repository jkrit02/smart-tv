package lab.shell.document

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * The Plex adapter: the calls to a Plex Media Server's HTTP API, made through [http]. What Plex has for a user follows from
 * their token, so no call names them.
 */
internal class Plex(settings: MediaServerSettings, private val http: HttpGet) : MediaServer {
    private val headers = arrayOf("X-Plex-Token" to settings.token, "Accept" to "application/json")

    /** As Plex orders it. What has been left alone for a while Plex leaves out by itself, after as long as its owner set. */
    override fun watching(): List<MediaItem> =
        ask("/hubs/continueWatching/items", most = MOST_WATCHING).items.toMediaItems().distinctBy { it.seriesId ?: it.id }

    override fun search(term: String): List<MediaItem> =
        ask("/hubs/search?query=${encode(term)}&limit=$MOST_FOUND").hubs
            .filter { it.type == MOVIE || it.type == SHOW }
            .flatMap { it.items.toMediaItems() }

    override fun newFilms(limit: Int): List<MediaItem> =
        libraries(MOVIE).flatMap { inLibrary(it, "type=1&unwatched=1&sort=addedAt:desc", limit) }
            .sortedByDescending { it.addedAt ?: 0 }.take(limit).toMediaItems()

    override fun someFilms(limit: Int): List<MediaItem> =
        libraries(MOVIE).flatMap { inLibrary(it, "type=1&unwatched=1&sort=random", limit) }.shuffled().take(limit).toMediaItems()

    override fun stillUnwatched(ids: List<String>): List<MediaItem> =
        ask("/library/metadata/${ids.joinToString(",", transform = ::encode)}").items.filter { (it.viewCount ?: 0) == 0 }.toMediaItems()

    /** With several libraries of shows, the latest of each in turn: Plex doesn't say when a show's last episode was added. */
    override fun latestSeries(limit: Int): List<MediaItem> {
        val each = libraries(SHOW).map { inLibrary(it, "type=2&sort=episode.addedAt:desc", limit) }
        return (0 until limit).flatMap { place -> each.mapNotNull { it.getOrNull(place) } }.take(limit).toMediaItems()
    }

    override fun anyWithBackdrops(): List<MediaItem> =
        (libraries(MOVIE).map { it to 1 } + libraries(SHOW).map { it to 2 })
            .flatMap { (library, type) -> inLibrary(library, "type=$type&sort=random", MOST_PICTURED) }
            .filter { it.art != null }.shuffled().take(MOST_PICTURED).toMediaItems()

    /** Plex fits an image in a box, so with one twice as tall as it's wide only its width counts, whatever its shape. */
    override fun image(image: MediaImage, maxWidth: Int): ByteArray = http.getBytes(
        "/photo/:/transcode?url=${encode(image.path)}&width=$maxWidth&height=${2 * maxWidth}&minSize=0&upscale=0&format=jpeg",
        headers[0],
    )

    /** The keys of the libraries of [type], without those kept off Plex's own home screen. */
    private fun libraries(type: String): List<String> =
        ask("/library/sections").libraries.filter { it.type == type && it.hidden == 0 }.map { it.key }

    private fun inLibrary(key: String, query: String, limit: Int): List<PlexItem> = ask("/library/sections/${encode(key)}/all?$query", limit).items

    /** Plex's answer to [pathAndQuery], with the first [most] of its items, or for null as many as it gives. */
    private fun ask(pathAndQuery: String, most: Int? = null): Container {
        val paging = if (most == null) emptyArray() else arrayOf("X-Plex-Container-Start" to "0", "X-Plex-Container-Size" to "$most")
        return PlexJson.decodeFromString<Answer>(http.getBytes(pathAndQuery, *headers, *paging).decodeToString()).container
    }

    private fun List<PlexItem>.toMediaItems() = mapNotNull { it.toMediaItem() }

    private companion object {
        const val MOVIE = "movie"
        const val SHOW = "show"

        /** More than anybody goes through on a shelf. */
        const val MOST_WATCHING = 50

        /** Enough of each kind for any title's few words; a search that finds more is better typed further. */
        const val MOST_FOUND = 15

        const val MOST_PICTURED = 50

        // Lenient, as some versions of Plex write ids as numbers.
        val PlexJson = Json { ignoreUnknownKeys = true; isLenient = true }
    }
}

/** Every answer of Plex's is in one of these. */
@Serializable
private data class Answer(@SerialName("MediaContainer") val container: Container = Container())

@Serializable
private data class Container(
    @SerialName("Metadata") val items: List<PlexItem> = emptyList(),
    @SerialName("Hub") val hubs: List<Hub> = emptyList(),
    @SerialName("Directory") val libraries: List<PlexLibrary> = emptyList(),
)

/** What a search found of one kind, e.g. `movie`. */
@Serializable
private data class Hub(val type: String = "", @SerialName("Metadata") val items: List<PlexItem> = emptyList())

/** One library; [hidden] is 0 for one that's on Plex's home screen. */
@Serializable
private data class PlexLibrary(val key: String = "", val type: String = "", val hidden: Int = 0)

/** One item as Plex lists it, with only the fields read here. Times are in seconds since 1970, lengths in ms. */
@Serializable
private data class PlexItem(
    val ratingKey: String = "",
    val type: String = "",
    val title: String = "",
    val year: Int? = null,
    val duration: Long? = null,
    val viewOffset: Long? = null,
    val viewCount: Int? = null,
    val addedAt: Long? = null,
    /** The episode's number in its season, and the season's. */
    val index: Int? = null,
    val parentIndex: Int? = null,
    val grandparentTitle: String? = null,
    val grandparentRatingKey: String? = null,
    /** How many episodes a show has, and how many of them have been watched. */
    val leafCount: Int? = null,
    val viewedLeafCount: Int? = null,
    /** Its images' paths: a wide one, and a movie's or show's cover or an episode's still. */
    val art: String? = null,
    val grandparentArt: String? = null,
    val thumb: String? = null,
) {
    /** The item, or null if it's of a kind the Shell doesn't show, such as a song. */
    fun toMediaItem(): MediaItem? {
        val kind = when (type) {
            "movie" -> MediaItemType.Movie
            "show" -> MediaItemType.Series
            "episode" -> MediaItemType.Episode
            else -> return null
        }
        return MediaItem(
            id = ratingKey,
            name = title,
            type = kind,
            seriesName = grandparentTitle,
            seriesId = grandparentRatingKey,
            seasonNumber = parentIndex,
            episodeNumber = index,
            year = year,
            length = duration?.takeIf { it > 0 }?.milliseconds,
            position = viewOffset?.milliseconds ?: Duration.ZERO,
            unwatchedEpisodes = leafCount?.let { it - (viewedLeafCount ?: 0) },
            art = (art ?: grandparentArt ?: thumb)?.let(::MediaImage),
            cover = thumb?.let(::MediaImage),
        )
    }
}
