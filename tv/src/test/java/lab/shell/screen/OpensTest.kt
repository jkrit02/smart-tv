package lab.shell.screen

import lab.shell.document.ContinueWatchingItem
import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.JellyfinItemId
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import lab.shell.document.TvInputId
import lab.shell.document.WatchContent
import org.junit.Assert.assertEquals
import org.junit.Test

/** What choosing each tile opens. */
class OpensTest {

    private val playStation = LaunchTile("PlayStation", Destination.Input(TvInputId("com.mediatek.tvinput/.hdmi.HDMIInputService/HW4")))
    private val jellyfinApp = LaunchTile("Jellyfin", Destination.App(PackageName("org.jellyfin.androidtv")))
    private val severance = ContinueWatchingItem(JellyfinItemId("a1"), "Severance", "S2 · E5 — 18 min left", 0.6f)

    private val shown = HomeState(
        HomeDocument(
            home = HomeContent(listOf(playStation, jellyfinApp), continueWatchingShown = 1),
            watch = WatchContent(listOf(severance)),        ),
    )

    private fun screenOn(vararg actions: ViewerAction): Screen =
        screenState(shown, emptyList(), actions.fold(ViewerState()) { state, action -> state.after(action, shown) })

    @Test
    fun `on Home, a Continue Watching item opens in Jellyfin, and Apps and Inputs open full-screen`() {
        assertEquals(
            listOf(
                Opening.InJellyfin(JellyfinItemId("a1")),
                Opening.FullScreen(playStation.destination),
                Opening.FullScreen(jellyfinApp.destination),
            ),
            screenOn().contentPane.map { it.opens },
        )
    }

    @Test
    fun `a placeholder opens nothing`() {
        val nothing = HomeState(HomeDocument(home = HomeContent(emptyList())))

        val screen = screenState(nothing, emptyList(), ViewerState().after(focus(Section.Watch), nothing))

        assertEquals(listOf(null), screen.contentPane.map { it.opens })
    }
}
