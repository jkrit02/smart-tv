package lab.shell.document

import java.io.IOException
import java.net.URLDecoder
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals

/**
 * A Jellyfin, answering the calls Continue Watching and the Library make the way Jellyfin does: the user's resume items, next episodes,
 * finished episodes and item images, all only with the user's token.
 */
class FakeJellyfin : HttpGet {
    /** What each list holds, as Jellyfin's JSON objects (`BaseItemDto`), in Jellyfin's order. */
    @Volatile var resumeItems = emptyList<String>()
    @Volatile var nextUp = emptyList<String>()
    @Volatile var finished = emptyList<String>()

    /** What the Screensaver may show. */
    @Volatile var pictured = emptyList<String>()
    @Volatile var picturedFail = false
    @Volatile var picturedRequests = 0
        private set

    /** Its unwatched films, newest first, and its series, the last added to first. */
    @Volatile var films = emptyList<String>()
    @Volatile var series = emptyList<String>()

    /** The films it gives when asked for random ones. */
    @Volatile var randomFilms = emptyList<String>()

    /** How many times random films have been asked for. */
    @Volatile var randomRequests = 0
        private set

    @Volatile var seriesFail = false
    @Volatile var resumeFails = false
    @Volatile var nextUpFails = false

    /** Images by `"<item id>/<type>"`, e.g. `"ep-5/Backdrop"`. */
    val images = ConcurrentHashMap<String, String>()

    /** Every image asked for, as [images] names it. */
    val imageRequests = CopyOnWriteArrayList<String>()

    /** How many times the resume items have been asked for. */
    @Volatile var resumeRequests = 0
        private set

    override fun getBytes(pathAndQuery: String, vararg headers: Pair<String, String>): ByteArray {
        assertEquals("""MediaBrowser Token="$TOKEN"""", headers.toMap()["Authorization"])
        val path = pathAndQuery.substringBefore('?')
        val query = pathAndQuery.substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
        IMAGE.matchEntire(path)?.let { image ->
            val (item, type) = image.destructured
            imageRequests += "$item/$type"
            return images["$item/$type"]?.toByteArray() ?: throw IOException("404")
        }
        assertEquals(USER_ID, query["userId"])
        val items = when (path) {
            "/UserItems/Resume" -> {
                resumeRequests++
                if (resumeFails) throw IOException("500")
                resumeItems
            }
            "/Shows/NextUp" -> {
                if (nextUpFails) throw IOException("500")
                assertEquals("false" to "true", query["enableResumable"] to query["disableFirstEpisode"])
                nextUp
            }
            "/Items" -> if (query["imageTypes"] == "Backdrop") {
                picturedRequests++
                if (picturedFail) throw IOException("500")
                assertEquals(listOf("Movie,Series", "Random", "true"), listOf(query["includeItemTypes"], query["sortBy"], query["recursive"]))
                pictured
            } else if (query["includeItemTypes"] != "Episode") library(query) else {
                assertEquals(listOf("IsPlayed", "Episode", "true"), listOf(query["filters"], query["includeItemTypes"], query["recursive"]))
                finished
            }
            else -> throw IOException("404")
        }
        return """{ "Items": [${items.joinToString(",")}], "TotalRecordCount": ${items.size}, "StartIndex": 0 }""".toByteArray()
    }

    private fun library(query: Map<String, String>): List<String> {
        assertEquals(listOf("true", "false", "Primary"), listOf(query["recursive"], query["collapseBoxSetItems"], query["enableImageTypes"]))
        if (query["includeItemTypes"] == "Series") {
            if (seriesFail) throw IOException("500")
            assertEquals("DateLastContentAdded" to "Descending", query["sortBy"] to query["sortOrder"])
            return series
        }
        assertEquals("Movie" to "IsUnplayed", query["includeItemTypes"] to query["filters"])
        val ids = query["ids"]?.let { URLDecoder.decode(it, "UTF-8").split(',') }
        return when {
            ids != null -> films.filter { film -> ids.any { "\"Id\": \"$it\"" in film } }
            query["sortBy"] == "Random" -> randomFilms.also { randomRequests++ }
            else -> films.also { assertEquals("DateCreated" to "Descending", query["sortBy"] to query["sortOrder"]) }
        }
    }

    companion object {
        const val TOKEN = "0123456789abcdef0123456789abcdef"
        const val USER_ID = "4c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5f"
        private val IMAGE = Regex("/Items/([^/]+)/Images/([^/]+)")

        /** One minute in Jellyfin's ticks (100 ns each). */
        private const val MINUTE = 600_000_000L

        /** A partly watched episode, as Jellyfin lists it. */
        fun episode(
            id: String, series: String, season: Int, episode: Int, runTimeMinutes: Long, watchedMinutes: Long,
            backdrop: Boolean = false, seriesBackdrop: Boolean = false, lastPlayed: Instant? = null, seriesId: String = "series-$id",
        ): String {
            return """
            {
              "Name": "Episode $episode", "ServerId": "7216c937b79742bcb9d330ed8891e424", "Id": "$id", "Type": "Episode",
              "SeriesName": "$series", "SeriesId": "$seriesId", "ParentIndexNumber": $season, "IndexNumber": $episode,
              "RunTimeTicks": ${runTimeMinutes * MINUTE}, "IsFolder": false, "MediaType": "Video",
              "UserData": ${userData(id, runTimeMinutes, watchedMinutes, lastPlayed)},
              "ImageTags": { "Primary": "p-$id" },
              "BackdropImageTags": [${if (backdrop) "\"b-$id\"" else ""}],
              ${if (seriesBackdrop) "\"ParentBackdropItemId\": \"$seriesId\", \"ParentBackdropImageTags\": [\"b-$seriesId\"]," else ""}
              "LocationType": "FileSystem"
            }
            """
        }

        /** A partly watched film, as Jellyfin lists it. */
        fun movie(id: String, name: String, runTimeMinutes: Long, watchedMinutes: Long, backdrop: Boolean = false, lastPlayed: Instant? = null) = """
            {
              "Name": "$name", "ServerId": "7216c937b79742bcb9d330ed8891e424", "Id": "$id", "Type": "Movie",
              "ProductionYear": 2014, "RunTimeTicks": ${runTimeMinutes * MINUTE}, "IsFolder": false, "MediaType": "Video",
              "UserData": ${userData(id, runTimeMinutes, watchedMinutes, lastPlayed)},
              "ImageTags": { "Primary": "p-$id" },
              "BackdropImageTags": [${if (backdrop) "\"b-$id\"" else ""}],
              "LocationType": "FileSystem"
            }
        """

        /** A series with [unwatched] episodes to watch, as Jellyfin lists it. */
        fun series(id: String, name: String, year: Int, unwatched: Int) = """
            {
              "Name": "$name", "Id": "$id", "Type": "Series", "ProductionYear": $year, "IsFolder": true,
              "UserData": { "UnplayedItemCount": $unwatched, "PlaybackPositionTicks": 0, "PlayCount": 0, "Played": ${unwatched == 0}, "Key": "$id" },
              "ImageTags": { "Primary": "p-$id" }, "BackdropImageTags": []
            }
        """

        private fun userData(id: String, runTimeMinutes: Long, watchedMinutes: Long, lastPlayed: Instant?) = """
            { "PlaybackPositionTicks": ${watchedMinutes * MINUTE}, "PlayedPercentage": ${100.0 * watchedMinutes / runTimeMinutes},
              ${lastPlayed?.let { "\"LastPlayedDate\": \"$it\"," } ?: ""} "PlayCount": 0, "IsFavorite": false, "Played": false, "Key": "$id" }
        """
    }
}
