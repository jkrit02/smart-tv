package lab.shell.screen

import lab.shell.document.Artwork
import lab.shell.document.ColourRoles
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.ThemeEntry
import lab.shell.document.ThemeName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings, the last Section, where the viewer chooses the Shell's Theme from those there are. */
class SettingsSectionTest {

    private val document = HomeDocument(home = HomeContent(emptyList()))

    @Test
    fun `the Sidebar lists Settings last, after Home, Watch and Apps`() {
        val screen = screenState(HomeState(document), emptyList(), ViewerState())

        assertEquals(listOf(Section.Home, Section.Watch, Section.Apps, Section.Search, Section.Settings), screen.sections)
    }

    @Test
    fun `before the first home document Settings holds its settings, drawn in the shell roles`() {
        val screen = screenAtStart(emptyList(), focus(Section.Settings))

        assertEquals(Section.Settings, screen.chosenSection)
        assertEquals(settingTitles, screen.contentPane.map { (it as Tile.Setting).title })
        assertEquals(ColourRoles.Shell, screen.colourRoles)
    }

    private val shell = ThemeEntry(ThemeName("shell"), ColourRoles.Shell)
    private val tokyoNight = ThemeEntry(ThemeName("tokyo-night"), ColourRoles.Shell.copy(ink = "#1a1b26", accent = "#7aa2f7"))
    private val catppuccinLatte = ThemeEntry(ThemeName("catppuccin-latte"), ColourRoles.Shell.copy(ink = "#eff1f5", accent = "#1e66f5"))

    /** Settings' page of Themes after [actions]. */
    private fun themesIn(document: HomeDocument, vararg actions: ViewerAction) =
        settingsIn(document, ViewerAction.OpenPage(SettingsPage.Themes), *actions)

    private fun settingsIn(document: HomeDocument, vararg actions: ViewerAction): Screen {
        val home = HomeState(document)
        val viewer = (listOf(focus(Section.Settings)) + actions).fold(ViewerState()) { state, action -> state.after(action, home) }
        return screenState(home, emptyList(), viewer)
    }

    @Test
    fun `the Themes have a page of their own, in order, with the one the document is in marked current`() {
        val themed = document.copy(theme = ThemeName("tokyo-night"), themes = listOf(shell, tokyoNight, catppuccinLatte))
        val link = settingsIn(themed).contentPane.first() as Tile.Setting
        assertEquals("Tokyo Night", link.value)
        assertEquals(Opening.Page(SettingsPage.Themes), link.opens)

        val screen = themesIn(themed)
        assertEquals(
            listOf(Tile.Theme(shell, current = false), Tile.Theme(tokyoNight, current = true), Tile.Theme(catppuccinLatte, current = false)),
            screen.contentPane,
        )
        assertEquals("it opens on the Theme in use", Focus.OnTile(Section.Settings, "theme:tokyo-night"), screen.focus)
    }

    @Test
    fun `a chosen Theme there no longer is isn't marked current, but the Theme the document is in instead is`() {
        // The viewer chose catppuccin-latte, which is gone, so the document is in another.
        val screen = themesIn(document.copy(theme = ThemeName("tokyo-night"), themes = listOf(shell, tokyoNight)))

        assertEquals(listOf("tokyo-night"), screen.contentPane.filterIsInstance<Tile.Theme>().filter { it.current }.map { it.entry.name.value })
    }

    @Test
    fun `the heading names the focused Theme, and says whether it's in use`() {
        val themed = document.copy(theme = ThemeName("tokyo-night"), themes = listOf(shell, tokyoNight))

        assertEquals(Heading("Themes", "Tokyo Night, in use"), themesIn(themed, focusTile("theme:tokyo-night")).heading)
        assertEquals(Heading("Themes", "OK to use Shell"), themesIn(themed, focusTile("theme:shell")).heading)
    }

    @Test
    fun `a Theme's tile has no artwork, so it's drawn plain and the Backdrop is plain ink, as for any tile without art`() {
        val artwork = Artwork("/artwork/default-tile.png", "/artwork/default-backdrop.png")
        val screen = themesIn(document.copy(theme = ThemeName("shell"), themes = listOf(shell), defaultArtwork = artwork))

        assertNull(screen.contentPane.single().artwork)
        assertEquals(Backdrop.PlainInk, screen.backdrop)
    }

    @Test
    fun `Back from a Theme's tile leads to Settings, where Themes is focused`() {
        val screen = themesIn(document.copy(theme = ThemeName("shell"), themes = listOf(shell, tokyoNight)), focusTile("theme:tokyo-night"), ViewerAction.Back)

        assertNull(screen.page)
        assertEquals(Focus.OnTile(Section.Settings, "page:Themes"), screen.focus)
        assertEquals(Heading("Settings", ""), screen.heading)
    }

    @Test
    fun `OK on a Theme's tile chooses that Theme, and opens nothing`() {
        val screen = themesIn(document.copy(theme = ThemeName("tokyo-night"), themes = listOf(shell, tokyoNight, catppuccinLatte)))

        assertEquals(Opening.ChooseTheme(ThemeName("catppuccin-latte")), screen.contentPane.single { it.key == "theme:catppuccin-latte" }.opens)
    }

    @Test
    fun `OK on the current Theme's tile chooses it too`() {
        val screen = themesIn(document.copy(theme = ThemeName("tokyo-night"), themes = listOf(shell, tokyoNight)))

        assertEquals(Opening.ChooseTheme(ThemeName("tokyo-night")), screen.contentPane.single { it.key == "theme:tokyo-night" }.opens)
    }

    @Test
    fun `OK on any other tile, or on a plain setting, chooses no Theme`() {
        assertTrue(screenAtStart(emptyList(), focus(Section.Settings)).contentPane.none { it.opens is Opening.ChooseTheme })
        assertTrue(screenAtStart().contentPane.first().opens !is Opening.ChooseTheme)
    }
}
