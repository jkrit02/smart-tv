package lab.shell.screen

import lab.shell.document.Artwork
import lab.shell.document.ContinueWatchingItem
import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.JellyfinItemId
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import lab.shell.document.WatchContent
import org.junit.Assert.assertEquals
import org.junit.Test

/** Home shows the first few Continue Watching items and the Watch Section the rest, or all of them if they're kept off Home. */
class ContinueWatchingTest {

    private val jellyfin = LaunchTile("Jellyfin", Destination.App(PackageName("org.jellyfin.androidtv")))
    private val severance = item("a1", "Severance", "S2 · E5 — 18 min left", 0.6f)
    private val andor = item("b2", "Andor", "S1 · E3 — 31 min left", 0.25f)
    private val dune = item("c3", "Dune: Part Two", "1 h 12 min left", 0.45f)

    private val shown = HomeState(
        HomeDocument(
            home = HomeContent(listOf(jellyfin), continueWatchingShown = 2),
            watch = WatchContent(listOf(severance, andor, dune)),        ),
    )

    @Test
    fun `Home shows the first few Continue Watching items, then its Launch Tiles`() {
        val screen = screenOn(shown)

        assertEquals(listOf("watch:a1", "watch:b2", "app:org.jellyfin.androidtv"), screen.contentPane.map { it.key })
    }

    @Test
    fun `the first Continue Watching item is open on the shelf until another is focused`() {
        assertEquals("watch:a1", screenOn(shown).openOnShelf)
        assertEquals("watch:b2", screenOn(shown, focusTile("watch:b2")).openOnShelf)
    }

    @Test
    fun `the item last focused stays open while focus is on a Launch Tile, in the Sidebar or in another Section`() {
        assertEquals("watch:b2", screenOn(shown, focusTile("watch:b2"), focusTile("app:org.jellyfin.androidtv")).openOnShelf)
        assertEquals("watch:b2", screenOn(shown, focusTile("watch:b2"), ViewerAction.Back).openOnShelf)
        assertEquals("watch:b2", screenOn(shown, focusTile("watch:b2"), focus(Section.Watch), focus(Section.Home)).openOnShelf)
    }

    @Test
    fun `an item last focused in Watch that Home doesn't show leaves Home's first open`() {
        assertEquals("watch:a1", screenOn(shown, focus(Section.Watch), focusTile("watch:c3"), focus(Section.Home)).openOnShelf)
    }

    @Test
    fun `nothing is open where there's no Continue Watching`() {
        assertEquals(null, screenOn(shown, focus(Section.Apps)).openOnShelf)
    }

    @Test
    fun `the Watch Section shows only the Continue Watching items Home has no room for`() {
        assertEquals(listOf("watch:c3"), screenOn(shown, focus(Section.Watch)).contentPane.map { it.key })
    }

    @Test
    fun `kept off Home, every Continue Watching item is in Watch, in the same order`() {
        assertEquals(listOf("watch:a1", "watch:b2", "watch:c3"), screenOn(shown, focus(Section.Watch), settings = offHome).contentPane.map { it.key })
    }

    @Test
    fun `a focused Continue Watching item is the Heading, with its time left as Detail, and its artwork is the Backdrop`() {
        val screen = screenOn(shown, focus(Section.Watch), focusTile("watch:b2"), settings = offHome)

        assertEquals(Focus.OnTile(Section.Watch, "watch:b2"), screen.focus)
        assertEquals(Heading("Andor", "S1 · E3 — 31 min left"), screen.heading)
        assertEquals(Backdrop.Image("/artwork/b2/backdrop.png"), screen.backdrop)
        assertEquals(listOf("S2 · E5 — 18 min left", "S1 · E3 — 31 min left", "1 h 12 min left"), screen.contentPane.map { it.detail })
    }

    @Test
    fun `focus stays on a Continue Watching item when a later document brings its new position`() {
        val moved = HomeState(
            HomeDocument(
                home = HomeContent(listOf(jellyfin), continueWatchingShown = 2),
                watch = WatchContent(listOf(andor.copy(detail = "S1 · E3 — 5 min left", progress = 0.9f), severance, dune)),
            ),
        )
        val viewer = listOf(focus(Section.Watch), focusTile("watch:b2")).fold(ViewerState()) { state, action -> state.after(action, shown) }

        val screen = screenState(moved, emptyList(), viewer, settings = offHome)

        assertEquals(Focus.OnTile(Section.Watch, "watch:b2"), screen.focus)
        assertEquals(Heading("Andor", "S1 · E3 — 5 min left"), screen.heading)
        assertEquals(listOf("watch:b2", "watch:a1", "watch:c3"), screen.contentPane.map { it.key })
    }

    @Test
    fun `with nothing partly watched, Home shows only its Launch Tiles and Watch a placeholder`() {
        val nothing = HomeState(HomeDocument(home = HomeContent(listOf(jellyfin), continueWatchingShown = 2)))

        assertEquals(listOf("app:org.jellyfin.androidtv"), screenOn(nothing).contentPane.map { it.key })
        assertEquals(listOf("placeholder"), screenOn(nothing, focus(Section.Watch)).contentPane.map { it.key })
    }

    @Test
    fun `a Continue Watching item's progress shows between none and all of it, whatever the document says`() {
        val odd = HomeState(
            HomeDocument(
                home = HomeContent(emptyList()),
                watch = WatchContent(listOf(severance.copy(progress = 1.3f), andor.copy(progress = -0.2f), dune)),            ),
        )

        val screen = screenOn(odd, focus(Section.Watch))

        assertEquals(listOf(1f, 0f, 0.45f), screen.contentPane.map { (it as Tile.ContinueWatching).progress })
    }

    private fun item(id: String, title: String, detail: String, progress: Float) =
        ContinueWatchingItem(JellyfinItemId(id), title, detail, progress, Artwork("/artwork/$id/tile.png", "/artwork/$id/backdrop.png"))

    private val offHome = ShellSettings(continueWatchingOnHome = false)

    private fun screenOn(home: HomeState, vararg actions: ViewerAction, settings: ShellSettings = ShellSettings()): Screen =
        screenState(home, emptyList(), actions.fold(ViewerState()) { state, action -> state.after(action, home) }, settings = settings)
}
