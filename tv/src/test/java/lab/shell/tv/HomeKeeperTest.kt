package lab.shell.tv

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import lab.shell.document.Artwork
import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import lab.shell.screen.HomeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the Shell keeps to show: the last home document made, and the artwork it links. */
class HomeKeeperTest {
    private fun homeWith(app: String) =
        HomeState(HomeDocument(home = HomeContent(listOf(LaunchTile(app, Destination.App(PackageName(app)), Artwork("/$app/tile", "/$app/backdrop"))))))

    @Test
    fun `it shows the last document made, with its artwork loaded and the one before's forgotten`() = runBlocking {
        var next = homeWith("plex")
        val keeper = HomeKeeper(RefreshLoop(60_000, 60_000), this, make = { next }, loadArtwork = { "image at $it" })
        assertEquals(HomeState(), keeper.home.value)

        keeper.refresh()
        yield()
        assertEquals(homeWith("plex"), keeper.home.value)
        assertEquals("image at /plex/backdrop", keeper.artwork("/plex/backdrop"))

        next = homeWith("kodi")
        keeper.refresh()
        yield()
        assertEquals("image at /kodi/backdrop", keeper.artwork("/kodi/backdrop"))
        assertNull(keeper.artwork("/plex/backdrop"))
    }
}
