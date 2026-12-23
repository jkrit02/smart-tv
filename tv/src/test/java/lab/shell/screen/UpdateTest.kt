package lab.shell.screen

import lab.shell.document.ColourRoles
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.ShellRelease
import lab.shell.document.ThemeEntry
import lab.shell.document.ThemeName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings tells which Shell the TV runs, and updates it when there's a later release (ADR-0007). */
class UpdateTest {

    private val release = ShellRelease("0.4.0", 4_000, "https://github.com/o/r/releases/download/v0.4.0/smart-tv-0.4.0.apk")
    private val older = InstalledShell("0.3.0", 3_000)
    private val shellTheme = ThemeEntry(ThemeName("shell"), ColourRoles.Shell)

    private fun settings(installed: InstalledShell?, status: UpdateStatus = UpdateStatus.Idle, offered: ShellRelease? = release, section: Section = Section.Settings): Screen {
        val document = HomeDocument(HomeContent(emptyList()), themes = listOf(shellTheme), theme = shellTheme.name, shellRelease = offered)
        val home = HomeState(document)
        return screenState(home, emptyList(), ViewerState().after(focus(section), home), installedShell = installed, updateStatus = status)
    }

    private val Screen.updateTile get() = contentPane.filterIsInstance<Tile.Update>().singleOrNull()

    @Test
    fun `with a later release out, Settings starts with a tile that updates to it, and the Sidebar marks Settings`() {
        val screen = settings(older)

        assertEquals("update", screen.contentPane.first().key)
        assertEquals(listOf("Update now", "A new version is ready", "0.4.0"), screen.updateTile!!.run { listOf(title, detail, value) })
        assertEquals(Opening.UpdateShell(release), screen.updateTile!!.opens)
        assertTrue(screen.updateWaiting)
        assertTrue("whatever the Section", settings(older, section = Section.Home).updateWaiting)
    }

    @Test
    fun `on the newest release, or a later one, Settings ends with the version, and nothing to update`() {
        for (installed in listOf(InstalledShell("0.4.0", 4_000), InstalledShell("0.5.0", 5_000))) {
            val screen = settings(installed)

            assertEquals("update", screen.contentPane.last().key)
            assertEquals("Version", screen.updateTile!!.title)
            assertEquals(installed.version, screen.updateTile!!.value)
            assertEquals("Up to date", screen.updateTile!!.detail)
            assertNull(screen.updateTile!!.opens)
            assertFalse(screen.updateWaiting)
        }
    }

    @Test
    fun `a build of one's own is offered no release, which couldn't install over it`() {
        val screen = settings(InstalledShell("0.1", 1))

        assertEquals("This build can't update itself", screen.updateTile!!.detail)
        assertNull(screen.updateTile!!.opens)
        assertFalse(screen.updateWaiting)
    }

    @Test
    fun `with no release found, Settings only says which version the TV runs`() {
        val tile = settings(older, offered = null).updateTile!!
        assertEquals(listOf("Version", "The app on this TV", "0.3.0"), listOf(tile.title, tile.detail, tile.value))
        assertNull(tile.opens)
        assertFalse(settings(older, offered = null).updateWaiting)
    }

    @Test
    fun `while it downloads the tile shows how far it is, and OK doesn't start it again`() {
        val tile = settings(older, UpdateStatus.Downloading(0.4f)).updateTile!!

        assertEquals("Downloading", tile.title)
        assertEquals(0.4f, tile.progress)
        assertNull(tile.opens)
    }

    @Test
    fun `while the TV waits for it to be confirmed, OK asks again`() {
        val tile = settings(older, UpdateStatus.Installing).updateTile!!

        assertEquals("Installing", tile.title)
        assertNull(tile.progress)
        assertEquals(Opening.UpdateShell(release), tile.opens)
    }

    @Test
    fun `a failed update says why, and OK tries again`() {
        val tile = settings(older, UpdateStatus.Failed("The TV is out of space")).updateTile!!

        assertEquals("Update failed", tile.title)
        assertEquals("The TV is out of space. OK to try again", tile.detail)
        assertEquals(Opening.UpdateShell(release), tile.opens)
    }
}
