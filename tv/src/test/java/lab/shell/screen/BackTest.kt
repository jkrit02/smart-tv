package lab.shell.screen

import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import lab.shell.document.TvInputId
import org.junit.Assert.assertEquals
import org.junit.Test

/** Back on the Shell moves focus to the Sidebar; it never leaves the Shell, which is the TV's home screen. */
class BackTest {

    private val playStation = LaunchTile("PlayStation", Destination.Input(TvInputId("com.mediatek.tvinput/.hdmi.HDMIInputService/HW4")))
    private val youTube = LaunchTile("YouTube", Destination.App(PackageName("com.google.android.youtube.tv")))
    private val shown = HomeState(HomeDocument(home = HomeContent(listOf(playStation, youTube))))

    private fun screenAfter(vararg actions: ViewerAction): Screen =
        screenState(shown, emptyList(), actions.fold(ViewerState()) { viewer, action -> viewer.after(action, shown) })

    @Test
    fun `Back on a tile moves focus to the chosen Section in the Sidebar`() {
        val screen = screenAfter(focus(Section.Watch), focusTile("placeholder"), ViewerAction.Back)

        assertEquals(Focus.OnSidebar(Section.Watch), screen.focus)
    }

    @Test
    fun `after Back the Content Pane stays on the tile that was focused`() {
        val screen = screenAfter(focusTile("app:com.google.android.youtube.tv"), ViewerAction.Back)

        assertEquals("YouTube", screen.heading.title)
    }

    @Test
    fun `Back with focus already in the Sidebar leaves it there`() {
        val screen = screenAfter(focus(Section.Apps), ViewerAction.Back)

        assertEquals(Focus.OnSidebar(Section.Apps), screen.focus)
    }
}
