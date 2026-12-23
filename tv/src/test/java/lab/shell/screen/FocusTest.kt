package lab.shell.screen

import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import lab.shell.document.TvInputId
import org.junit.Assert.assertEquals
import org.junit.Test

/** Focus must always be on something that's on screen, even after Sections or tiles disappear. */
class FocusTest {

    private val playStation = LaunchTile("PlayStation", Destination.Input(TvInputId("com.mediatek.tvinput/.hdmi.HDMIInputService/HW4")))
    private val youTube = LaunchTile("YouTube", Destination.App(PackageName("com.google.android.youtube.tv")))

    private val document = HomeDocument(home = HomeContent(listOf(playStation, youTube)))
    private val shown = HomeState(document)
    private val withoutYouTube = HomeState(document.copy(home = HomeContent(listOf(playStation))))
    private val withoutWatch = HomeState(document, without = setOf(Section.Watch))

    @Test
    fun `at start-up focus is on Home in the Sidebar`() {
        val screen = screenAtStart()

        assertEquals(Focus.OnSidebar(Section.Home), screen.focus)
    }

    @Test
    fun `focus stays on a tile the viewer moved onto`() {
        val viewer = viewerOn(shown, focusTile("app:com.google.android.youtube.tv"))

        assertEquals(Focus.OnTile(Section.Home, "app:com.google.android.youtube.tv"), screenState(shown, emptyList(), viewer).focus)
    }

    @Test
    fun `focus on a tile in Watch moves to Home in the Sidebar once there's no Watch, as when Jellyfin is disconnected`() {
        val viewer = viewerOn(shown, focus(Section.Watch), focusTile("placeholder"))

        val screen = screenState(withoutWatch, emptyList(), viewer)

        assertEquals(Focus.OnSidebar(Section.Home), screen.focus)
    }

    @Test
    fun `focus on a Launch Tile stays on it when Watch goes`() {
        val viewer = viewerOn(shown, focusTile(playStation.key))

        val screen = screenState(withoutWatch, emptyList(), viewer)

        assertEquals(Focus.OnTile(Section.Home, playStation.key), screen.focus)
    }

    @Test
    fun `focus on a Launch Tile taken off Home moves to its Section in the Sidebar`() {
        val viewer = viewerOn(shown, focusTile("app:com.google.android.youtube.tv"))

        val screen = screenState(withoutYouTube, emptyList(), viewer)

        assertEquals(Focus.OnSidebar(Section.Home), screen.focus)
    }

    private fun viewerOn(home: HomeState, vararg actions: ViewerAction): ViewerState =
        actions.fold(ViewerState()) { state, action -> state.after(action, home) }
}
