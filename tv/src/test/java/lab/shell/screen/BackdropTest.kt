package lab.shell.screen

import lab.shell.document.Artwork
import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import lab.shell.document.TvInputId
import org.junit.Assert.assertEquals
import org.junit.Test

/** The Backdrop is the focused item's artwork, so it changes as focus moves. */
class BackdropTest {

    private val playStationArt = Artwork("/artwork/aaaa/tile.png", "/artwork/aaaa/backdrop.png")
    private val youTubeArt = Artwork("/artwork/bbbb/tile.png", "/artwork/bbbb/backdrop.png")
    private val defaultArt = Artwork("/artwork/dddd/tile.png", "/artwork/dddd/backdrop.png")

    private val playStation =
        LaunchTile("PlayStation", Destination.Input(TvInputId("com.mediatek.tvinput/.hdmi.HDMIInputService/HW4")), playStationArt)
    private val youTube = LaunchTile("YouTube", Destination.App(PackageName("com.google.android.youtube.tv")), youTubeArt)

    private val shown = HomeState(HomeDocument(home = HomeContent(listOf(playStation, youTube)), defaultArtwork = defaultArt))

    @Test
    fun `the Backdrop is the focused Launch Tile's Backdrop image`() {
        val screen = screenOn(shown, focusTile("app:com.google.android.youtube.tv"))

        assertEquals(Backdrop.Image("/artwork/bbbb/backdrop.png"), screen.backdrop)
    }

    @Test
    fun `at start-up, with focus on Home in the Sidebar, the Backdrop is Home's first Launch Tile's`() {
        val screen = screenOn(shown)

        assertEquals(Backdrop.Image("/artwork/aaaa/backdrop.png"), screen.backdrop)
    }

    @Test
    fun `moving from a Launch Tile back to its Section in the Sidebar keeps that tile's Backdrop`() {
        val screen = screenOn(shown, focusTile("app:com.google.android.youtube.tv"), focus(Section.Home))

        assertEquals(Focus.OnSidebar(Section.Home), screen.focus)
        assertEquals(Backdrop.Image("/artwork/bbbb/backdrop.png"), screen.backdrop)
    }

    @Test
    fun `an App installed on the TV has the default artwork, as tile image and Backdrop`() {
        val youTube = InstalledApp(PackageName("com.google.android.youtube.tv"), "YouTube")
        val viewer = listOf(focus(Section.Apps), focusTile("app:com.google.android.youtube.tv"))
            .fold(ViewerState()) { state, action -> state.after(action, shown) }

        val screen = screenState(shown, listOf(youTube), viewer)

        assertEquals(Backdrop.Image("/artwork/dddd/backdrop.png"), screen.backdrop)
        assertEquals(listOf(defaultArt), screen.launchTiles.map { it.artwork })
    }

    @Test
    fun `a placeholder has the default artwork, as tile image and Backdrop`() {
        val screen = screenOn(shown, focus(Section.Watch), focusTile("placeholder"))

        assertEquals(Backdrop.Image("/artwork/dddd/backdrop.png"), screen.backdrop)
        assertEquals(listOf(defaultArt), screen.contentPane.map { it.artwork })
    }

    private fun screenOn(home: HomeState, vararg actions: ViewerAction): Screen =
        screenState(home, emptyList(), actions.fold(ViewerState()) { state, action -> state.after(action, home) })
}
