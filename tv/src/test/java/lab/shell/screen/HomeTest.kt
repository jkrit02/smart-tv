package lab.shell.screen

import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import lab.shell.document.TvInputId
import org.junit.Assert.assertEquals
import org.junit.Test

/** The Sections there are, and what Home shows, before the first home document and with one. */
class HomeTest {
    private val playStation = LaunchTile("PlayStation", Destination.Input(TvInputId("hdmi4")))
    private val jellyfin = LaunchTile("Jellyfin", Destination.App(PackageName("org.jellyfin.androidtv")))
    private val home = HomeState(HomeDocument(home = HomeContent(listOf(playStation, jellyfin))))

    private fun screen(vararg actions: ViewerAction) = screenState(home, emptyList(), viewerAfter(*actions, home = home))

    @Test
    fun `before the first document the Shell waits for nothing, with Home, Apps and Settings, and a placeholder on Home`() {
        val screen = screenAtStart()

        assertEquals(listOf(Section.Home, Section.Apps, Section.Search, Section.Settings), screen.sections)
        assertEquals(Section.Home, screen.chosenSection)
        assertEquals(noLaunchTiles, screen.contentPane)
        assertEquals("TV", screen.tvName)
        assertEquals(Backdrop.PlainInk, screen.backdrop)
    }

    @Test
    fun `with a document there are every Section, and Home shows its Launch Tiles in order`() {
        assertEquals(listOf(Section.Home, Section.Watch, Section.Apps, Section.Search, Section.Settings), screen().sections)
        assertEquals(listOf(playStation, jellyfin), screen().launchTiles)
    }

    @Test
    fun `focus on a Section that isn't shown leaves the chosen Section as it was`() {
        assertEquals(Section.Apps, screenAtStart(emptyList(), focus(Section.Apps), focus(Section.Watch)).chosenSection)
    }

    @Test
    fun `moving focus back onto Home shows its Launch Tiles again`() {
        val screen = screen(focus(Section.Apps), focus(Section.Home))

        assertEquals(Section.Home, screen.chosenSection)
        assertEquals(listOf(playStation, jellyfin), screen.launchTiles)
    }

    @Test
    fun `after a long session of focus moves the viewer state is the same as after the last move alone`() {
        val longSession = List(10_000) { focus(if (it % 2 == 0) Section.Apps else Section.Home) } + focus(Section.Apps)

        assertEquals(viewerAfter(focus(Section.Apps)), viewerAfter(*longSession.toTypedArray()))
    }

    @Test
    fun `each Launch Tile has a key naming its destination`() {
        assertEquals(listOf("input:hdmi4", "app:org.jellyfin.androidtv"), screen().contentPane.map { it.key })
    }
}
