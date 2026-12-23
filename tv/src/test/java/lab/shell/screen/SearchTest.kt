package lab.shell.screen

import lab.shell.document.MediaServerKind
import lab.shell.document.Artwork
import lab.shell.document.Destination
import lab.shell.document.FoundItem
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.MediaItemId
import lab.shell.document.PackageName
import lab.shell.home.MediaServerConnection
import org.junit.Assert.assertEquals
import org.junit.Test

/** The Search Section: a box to type in, and what was found on the TV and in Jellyfin. */
class SearchTest {
    private val apps = listOf("YouTube", "Jellyfin", "Disney+", "Pokémon TV", "Apple TV", "TV Guide").map { InstalledApp(PackageName(it), it) }
    private val interstellar = FoundItem(MediaItemId("f1"), "Interstellar", "Movie · 2014")
    private val home = HomeState(HomeDocument(HomeContent(emptyList()), defaultArtwork = Artwork("tile", "backdrop")))
    private val connected = HomeSettings(mediaServer = MediaServerConnection(MediaServerKind.Jellyfin, "http://jellyfin", "Jellyfin", "u", "sam", "token"))

    private fun screen(search: Search, vararg then: ViewerAction, homeSettings: HomeSettings = connected) =
        screenState(home, apps, viewerAfter(focus(Section.Search), *then, home = home), homeSettings = homeSettings, search = search)

    private fun Screen.found() = contentPane.drop(1).map { heading(it) }
    private fun heading(tile: Tile) = when (tile) {
        is Tile.Launch -> tile.launchTile.title
        is Tile.Found -> tile.item.title
        else -> "not a result: $tile"
    }

    @Test
    fun `before any search there's only the box, which asks what to search for`() {
        val screen = screen(Search())

        assertEquals(listOf(Opening.TypeSearch), screen.contentPane.map { it.opens })
        assertEquals(Heading("Search", "OK to type the name of a movie, show or app"), screen.heading)
    }

    @Test
    fun `without a Jellyfin the box says what connecting one adds`() {
        val screen = screen(Search(), homeSettings = HomeSettings())

        assertEquals("OK to type the name of an app. Connect Jellyfin or Plex in Settings to find movies and shows too", screen.heading.detail)
    }

    @Test
    fun `it finds Apps and what Jellyfin has, Apps first, and opens each`() {
        val screen = screen(Search("e", LibrarySearch.Found(listOf(interstellar))))

        assertEquals(listOf("Apple TV", "Disney+", "Jellyfin", "Pokémon TV", "TV Guide", "YouTube", "Interstellar"), screen.found())
        assertEquals(Opening.FullScreen(Destination.App(PackageName("Apple TV"))), screen.contentPane[1].opens)
        assertEquals(Opening.InMediaApp(MediaItemId("f1")), screen.contentPane.last().opens)
        assertEquals(Heading("\u201ce\u201d", "7 results. OK to search for something else"), screen.heading)
    }

    @Test
    fun `an App is found whatever the case, accents, spaces and signs, those that begin with it first`() {
        fun found(term: String) = screen(Search(term, LibrarySearch.Found(emptyList()))).found()

        assertEquals(listOf("YouTube"), found("you tube"))
        assertEquals(listOf("Pokémon TV"), found("pokemon"))
        assertEquals(listOf("Disney+"), found("Disney +"))
        assertEquals(listOf("TV Guide", "Apple TV", "Pokémon TV"), found("tv"))
        assertEquals(emptyList<String>(), found("?"))
    }

    @Test
    fun `Apps are there while Jellyfin is searched, and if it fails`() {
        val looking = screen(Search("jelly", LibrarySearch.Looking))
        val failed = screen(Search("jelly", LibrarySearch.Failed))

        assertEquals(listOf("Jellyfin"), looking.found())
        assertEquals("Searching for movies and shows", looking.heading.detail)
        assertEquals(listOf("Jellyfin"), failed.found())
        assertEquals("1 result. Your server didn't answer, so only apps were searched", failed.heading.detail)
    }

    @Test
    fun `finding nothing is said`() {
        assertEquals("Nothing found. OK to search for something else", screen(Search("zzz", LibrarySearch.Found(emptyList()))).heading.detail)
    }

    @Test
    fun `focus stays on a result, over the Default Artwork's Backdrop`() {
        val screen = screen(Search("inter", LibrarySearch.Found(listOf(interstellar))), focusTile("found:f1"))

        assertEquals(Focus.OnTile(Section.Search, "found:f1"), screen.focus)
        assertEquals(Heading("Interstellar", "Movie · 2014"), screen.heading)
        assertEquals(Backdrop.Image("backdrop"), screen.backdrop)
    }
}
