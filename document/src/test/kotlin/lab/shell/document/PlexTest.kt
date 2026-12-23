package lab.shell.document

import java.io.IOException
import java.net.URLDecoder
import kotlin.test.Test
import kotlin.test.assertEquals

/** What Continue Watching, Watch, Search and the Screensaver get from a Plex Media Server, answering as Plex does. */
class PlexTest {
    /** Each path's answer, by its path and the `type` or library asked for. */
    private val answers = HashMap<String, String>()
    private val asked = mutableListOf<String>()
    private val http = HttpGet { pathAndQuery, headers ->
        assertEquals("t0ken", headers.toMap()["X-Plex-Token"])
        asked += pathAndQuery + headers.toMap()["X-Plex-Container-Size"]?.let { " most $it" }.orEmpty()
        (answers[pathAndQuery.substringBefore('?')] ?: throw IOException("404")).toByteArray()
    }
    private val settings = MediaServerSettings(MediaServerKind.Plex, "http://plex", token = "t0ken", userId = "")
    private val plex = mediaServer(settings, http)

    private fun container(vararg items: String, name: String = "Metadata") = """{"MediaContainer":{"size":${items.size},"$name":[${items.joinToString()}]}}"""

    private fun film(id: Int, title: String, more: String = "") =
        """{"ratingKey":"$id","key":"/library/metadata/$id","type":"movie","title":"$title","year":2014,"duration":10140000,"thumb":"/library/metadata/$id/thumb/17","art":"/library/metadata/$id/art/17","Media":[{"id":1}]$more}"""

    private fun show(id: Int, title: String, episodes: Int, watched: Int) =
        """{"ratingKey":"$id","type":"show","title":"$title","year":2022,"leafCount":$episodes,"viewedLeafCount":$watched,"thumb":"/library/metadata/$id/thumb/17"}"""

    private val episode = """{"ratingKey":"55","type":"episode","title":"Hide and Seek","grandparentTitle":"Severance","grandparentRatingKey":"50",
        "parentIndex":1,"index":6,"duration":2700000,"viewOffset":1620000,"lastViewedAt":1766400000,
        "thumb":"/library/metadata/55/thumb/17","grandparentArt":"/library/metadata/50/art/17"}"""

    private fun libraries(vararg libraries: String) {
        answers["/library/sections"] = container(*libraries, name = "Directory")
    }

    private val films = """{"key":"1","type":"movie","title":"Movies","hidden":0}"""
    private val shows = """{"key":"2","type":"show","title":"TV","hidden":0}"""

    @Test
    fun `what's being watched is as Plex orders it, one for each series, without what isn't a video`() {
        answers["/hubs/continueWatching/items"] =
            container(episode, episode.replace("55", "56"), film(7, "Interstellar", ""","viewOffset":60000"""), """{"ratingKey":"9","type":"track","title":"A song"}""")

        val watching = plex.watching()

        assertEquals(listOf("55", "7"), watching.map { it.id })
        assertEquals(listOf(MediaItemId("50"), null), watching.map { it.show })
        assertEquals(listOf(MediaImage("/library/metadata/50/art/17"), MediaImage("/library/metadata/7/art/17")), watching.map { it.art })
        val severance = watching.first()
        assertEquals(listOf("Severance", 1, 6), listOf(severance.seriesName, severance.seasonNumber, severance.episodeNumber))
        assertEquals("18 min", (severance.length!! - severance.position).inWords())
    }

    @Test
    fun `new films come from every library shown on Plex's home screen, newest first`() {
        libraries(films, films.replace("\"1\"", "\"3\""), films.replace("\"1\"", "\"4\"").replace("0}", "2}"), shows)
        answers["/library/sections/1/all"] = container(film(1, "Old", ""","addedAt":100"""), film(2, "Older", ""","addedAt":50"""))
        answers["/library/sections/3/all"] = container(film(3, "New", ""","addedAt":200"""))

        assertEquals(listOf("New", "Old"), plex.newFilms(2).map { it.name })
        assertEquals("/library/sections/1/all?type=1&unwatched=1&sort=addedAt:desc most 2", asked[1])
    }

    @Test
    fun `shows come with how many episodes are unwatched, those of several libraries in turn`() {
        libraries(shows, shows.replace("\"2\"", "\"5\""))
        answers["/library/sections/2/all"] = container(show(1, "Andor", 12, 9), show(2, "Silo", 10, 10))
        answers["/library/sections/5/all"] = container(show(3, "Bluey", 100, 0))

        assertEquals(listOf("Andor" to 3, "Bluey" to 100, "Silo" to 0), plex.latestSeries(5).map { it.name to it.unwatchedEpisodes })
    }

    @Test
    fun `films that have been watched since are told from those that haven't`() {
        answers["/library/metadata/1,2"] = container(film(1, "Seen", ""","viewCount":1"""), film(2, "Unseen"))

        assertEquals(listOf("2"), plex.stillUnwatched(listOf("1", "2")).map { it.id })
    }

    @Test
    fun `search finds films and shows, not people or episodes`() {
        fun hub(type: String, vararg items: String) = """{"type":"$type","Metadata":[${items.joinToString()}]}"""
        answers["/hubs/search"] = container(hub("movie", film(1, "Dune")), """{"type":"actor","Directory":[{"tag":"x"}]}""", hub("episode", episode), hub("show", show(2, "Dune: Prophecy", 6, 0)), name = "Hub")

        assertEquals(
            listOf(FoundItem(MediaItemId("1"), "Dune", "Movie · 2014"), FoundItem(MediaItemId("2"), "Dune: Prophecy", "Show · 2022", show = MediaItemId("2"))),
            searchMediaServer(settings, http, "du ne&x"),
        )
        assertEquals("/hubs/search?query=du+ne%26x&limit=15", asked.single())
    }

    @Test
    fun `an image is asked for no wider than needed, by its path`() {
        answers["/photo/:/transcode"] = "image"

        assertEquals("image", plex.image(MediaImage("/library/metadata/50/art/17"), 1280).decodeToString())
        val query = asked.single().substringAfter('?').split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        assertEquals(listOf("/library/metadata/50/art/17", "1280", "0"), listOf("url", "width", "upscale").map(query::get))
    }

    @Test
    fun `the Screensaver gets what has wide art, and an empty server has nothing`() {
        libraries(films, shows)
        answers["/library/sections/1/all"] = container(film(1, "Dune"))
        answers["/library/sections/2/all"] = container(show(2, "No art", 6, 0))
        assertEquals(listOf("Dune"), plex.anyWithBackdrops().map { it.name })

        answers["/library/sections"] = """{"MediaContainer":{"size":0}}"""
        assertEquals(emptyList(), plex.anyWithBackdrops())
    }
}
