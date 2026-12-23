package lab.shell.screen

import lab.shell.document.Artwork
import lab.shell.document.ContinueWatchingItem
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.JellyfinItemId
import lab.shell.document.LibraryRow
import lab.shell.document.LibraryRowKind
import lab.shell.document.Poster
import lab.shell.document.WatchContent
import org.junit.Assert.assertEquals
import org.junit.Test

/** Watch is for finding something to watch: rows of what's on Jellyfin, not Home's Continue Watching again. */
class WatchTest {
    private val dune = Poster(JellyfinItemId("d"), "Dune", "2021 · 2 h 35 min", hasCover = true, Artwork("/artwork/d/poster.png", "/artwork/d/backdrop.png"))
    private val andor = Poster(JellyfinItemId("a"), "Andor", "2022 · 3 episodes to watch", hasCover = true)
    private val severance = ContinueWatchingItem(JellyfinItemId("s"), "Severance", "S2 · E5 — 18 min left", 0.6f)
    private val slowHorses = ContinueWatchingItem(JellyfinItemId("h"), "Slow Horses", "S1 · E2 — 40 min left", 0.2f)
    private val library = listOf(LibraryRow(LibraryRowKind.NewFilms, listOf(dune)), LibraryRow(LibraryRowKind.NewShows, listOf(andor)))

    private fun watch(shownOnHome: Int, settings: ShellSettings = ShellSettings(), rows: List<LibraryRow> = library, vararg actions: ViewerAction): Screen {
        val home = HomeState(HomeDocument(HomeContent(emptyList(), shownOnHome), WatchContent(listOf(severance, slowHorses), rows)))
        return screenState(home, emptyList(), viewerAfter(focus(Section.Watch), *actions, home = home), settings = settings)
    }

    private val Screen.titles get() = rows.map { it.title }

    @Test
    fun `it shows the Library Rows, and not what Home shows already`() {
        val screen = watch(shownOnHome = 2)

        assertEquals(listOf("New movies", "New shows and episodes"), screen.titles)
        assertEquals(listOf("library:d", "library:a"), screen.contentPane.map { it.key })
        assertEquals(null, screen.openOnShelf)
    }

    @Test
    fun `what Home has no room for comes last`() {
        val screen = watch(shownOnHome = 1)

        assertEquals(listOf("New movies", "New shows and episodes", "Continue Watching"), screen.titles)
        assertEquals(listOf("watch:h"), screen.rows.last().tiles.map { it.key })
    }

    @Test
    fun `Continue Watching kept off Home comes first, all of it`() {
        val screen = watch(shownOnHome = 2, ShellSettings(continueWatchingOnHome = false))

        assertEquals("Continue Watching", screen.titles.first())
        assertEquals(listOf("watch:s", "watch:h"), screen.rows.first().tiles.map { it.key })
    }

    @Test
    fun `a focused Poster is the Heading and Backdrop, and opens its page in Jellyfin`() {
        val screen = watch(2, actions = arrayOf(focusTile("library:d")))

        assertEquals(Focus.OnTile(Section.Watch, "library:d"), screen.focus)
        assertEquals(Heading("Dune", "2021 · 2 h 35 min"), screen.heading)
        assertEquals(Backdrop.Image("/artwork/d/backdrop.png"), screen.backdrop)
        assertEquals(Opening.InJellyfin(JellyfinItemId("d")), screen.contentPane.first().opens)
    }

    @Test
    fun `with nothing to offer there's a placeholder and no rows`() {
        val screen = watch(shownOnHome = 2, rows = emptyList())

        assertEquals(listOf("placeholder"), screen.contentPane.map { it.key })
        assertEquals(emptyList<TileRow>(), screen.rows)
    }

    @Test
    fun `Posters' images are kept loaded`() {
        val document = HomeDocument(HomeContent(emptyList()), WatchContent(libraryRows = library))

        assertEquals(setOf("/artwork/d/poster.png", "/artwork/d/backdrop.png"), artworkLinks(document))
    }
}
