package lab.shell.screen

import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import lab.shell.document.TvInputId
import org.junit.Assert.assertEquals
import org.junit.Test

/** The top of the Content Pane names the item in view, and says what it is. */
class HeadingTest {

    private val playStation = LaunchTile("PlayStation", Destination.Input(TvInputId("com.mediatek.tvinput/.hdmi.HDMIInputService/HW4")))
    private val jellyfin = LaunchTile("Jellyfin", Destination.App(PackageName("org.jellyfin.androidtv")))

    private val shown = HomeState(HomeDocument(home = HomeContent(listOf(playStation, jellyfin))))

    @Test
    fun `the heading is the focused Launch Tile's title, with what kind of destination it opens as its detail`() {
        assertEquals(Heading("PlayStation", "TV Input"), screenOn(focusTile(playStation.key)).heading)
        assertEquals(Heading("Jellyfin", "App on the TV"), screenOn(focusTile(jellyfin.key)).heading)
    }

    @Test
    fun `at start-up the heading is Home's first Launch Tile`() {
        assertEquals(Heading("PlayStation", "TV Input"), screenState(shown, emptyList(), ViewerState()).heading)
    }

    @Test
    fun `a placeholder's heading is its Section, with the placeholder's message as detail`() {
        val screen = screenOn(focus(Section.Watch), focusTile("placeholder"))

        assertEquals(Heading("Watch", "New movies and shows on your Jellyfin will show here"), screen.heading)
    }

    @Test
    fun `a Launch Tile's detail is shown both under it when focused and in the Heading, and a placeholder has none`() {
        assertEquals(listOf("TV Input", "App on the TV"), screenOn().contentPane.map { it.detail })
        assertEquals(listOf(null), screenOn(focus(Section.Watch)).contentPane.map { it.detail })
    }

    private fun screenOn(vararg actions: ViewerAction): Screen =
        screenState(shown, emptyList(), actions.fold(ViewerState()) { state, action -> state.after(action, shown) })
}
