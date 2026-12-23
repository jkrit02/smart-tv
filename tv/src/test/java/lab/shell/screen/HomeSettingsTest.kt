package lab.shell.screen

import lab.shell.document.WatchContent
import lab.shell.document.ColourRoles
import lab.shell.document.ContinueWatchingItem
import lab.shell.document.Artwork
import lab.shell.document.Destination
import lab.shell.document.JellyfinItemId
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import lab.shell.document.ThemeEntry
import lab.shell.document.ThemeName
import lab.shell.document.TvInputId
import lab.shell.document.ArtPalette
import lab.shell.home.BundledTheme
import lab.shell.home.JellyfinConnection
import lab.shell.home.JellyfinServer
import lab.shell.home.SignIn
import lab.shell.home.TvInput
import lab.shell.home.homeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the viewer can set up in Settings: Home's tiles, and a Jellyfin. */
class HomeSettingsTest {
    private val hdmi = LaunchTile("HDMI 1", Destination.Input(TvInputId("hw1")))
    private val plex = LaunchTile("Plex", Destination.App(PackageName("plex")))
    private val youTube = LaunchTile("YouTube", Destination.App(PackageName("youtube")))
    private val film = ContinueWatchingItem(JellyfinItemId("1"), "Big Film", "12 min left", 0.5f)
    private val shell = BundledTheme(ThemeName.Shell, ColourRoles.Shell, ArtPalette.Shell, themeBackground = null)

    private fun home(watching: List<ContinueWatchingItem>?) =
        homeState(listOf(hdmi, plex), watching?.let(::WatchContent), shell, listOf(ThemeEntry(shell.name, shell.colourRoles)), Artwork("/t", "/b"), release = null)

    private val settings = HomeSettings(listOf(hdmi, plex, youTube), listOf(plex.key, hdmi.key))
    private val connection = JellyfinConnection("http://192.168.1.5:8096", "Media", "u1", "sam", "t0ken")

    private fun screen(vararg actions: ViewerAction, watching: List<ContinueWatchingItem>? = null, settings: HomeSettings = this.settings): Screen {
        val home = home(watching)
        return screenState(home, emptyList(), viewerAfter(*actions, home = home), homeSettings = settings)
    }

    private fun page(page: SettingsPage, vararg then: ViewerAction, settings: HomeSettings = this.settings) =
        screen(focus(Section.Settings), ViewerAction.OpenPage(page), *then, settings = settings)

    private val Screen.titles get() = contentPane.map { (it as Tile.Setting).title }

    @Test
    fun `with no Jellyfin there's Home, Apps and Settings, and Home holds the Launch Tiles`() {
        val screen = screen()

        assertEquals(listOf(Section.Home, Section.Apps, Section.Search, Section.Settings), screen.sections)
        assertEquals(listOf(hdmi, plex), screen.launchTiles)
    }

    @Test
    fun `with a Jellyfin there's Watch too, even while there's nothing to carry on with, and Home shows what there is first`() {
        assertEquals(listOf(Section.Home, Section.Watch, Section.Apps, Section.Search, Section.Settings), screen(watching = emptyList()).sections)

        assertEquals(Tile.ContinueWatching(film), screen(watching = listOf(film)).contentPane.first())
    }

    @Test
    fun `Settings opens a page for each of these, and says how many tiles there are and what Jellyfin it's connected to`() {
        val links = screen(focus(Section.Settings), settings = settings.copy(jellyfin = connection)).contentPane.filter { it.opens is Opening.Page }

        assertEquals(listOf(SettingsPage.Themes, SettingsPage.HomeButton, SettingsPage.LaunchTiles, SettingsPage.Inputs, SettingsPage.Jellyfin, SettingsPage.SleepTimer).map(Opening::Page), links.map { it.opens })
        assertEquals(listOf("Shell", "TV's home", "2 tiles", "", "Media", "Off"), links.map { (it as Tile.Setting).value })
    }

    @Test
    fun `the page for Home's tiles lists all the TV has, marking those on Home with their place`() {
        val screen = page(SettingsPage.LaunchTiles)

        assertEquals(listOf("HDMI 1", "Plex", "YouTube"), screen.titles)
        assertEquals(listOf("Tile 2 on Home", "Tile 1 on Home", "Not on Home"), screen.contentPane.map { it.detail })
        assertEquals(listOf("On", "On", "Off"), screen.contentPane.map { (it as Tile.Setting).value })
        assertEquals(Opening.ToggleTile("app:youtube"), screen.contentPane[2].opens)
    }

    @Test
    fun `a page opens on its first tile, and Back leaves it for the tile that opened it, then for the Sidebar`() {
        val opened = page(SettingsPage.LaunchTiles)
        assertEquals(Focus.OnTile(Section.Settings, opened.contentPane.first().key), opened.focus)

        val back = page(SettingsPage.LaunchTiles, focusTile("choose:app:plex"), ViewerAction.Back)
        assertNull(back.page)
        assertEquals(Focus.OnTile(Section.Settings, "page:LaunchTiles"), back.focus)

        assertEquals(Focus.OnSidebar(Section.Settings), page(SettingsPage.LaunchTiles, ViewerAction.Back, ViewerAction.Back).focus)
    }

    @Test
    fun `the page of HDMI names lists every Input by the TV's name with the viewer's beside it, and OK renames it`() {
        val inputs = listOf(TvInput(TvInputId("hw1"), "HDMI 1"), TvInput(TvInputId("hw2"), "HDMI 2"))
        val home = home(watching = null)
        val viewer = viewerAfter(focus(Section.Settings), ViewerAction.OpenPage(SettingsPage.Inputs), home = home)
        val named = ShellSettings(inputNames = mapOf(TvInputId("hw2") to "PlayStation"))
        val screen = screenState(home, emptyList(), viewer, settings = named, homeSettings = settings.copy(inputs = inputs))

        assertEquals(listOf("HDMI 1", "HDMI 2"), screen.titles)
        assertEquals(listOf("", "PlayStation"), screen.contentPane.map { (it as Tile.Setting).value })
        assertEquals(listOf(Opening.NameInput(inputs[0], ""), Opening.NameInput(inputs[1], "PlayStation")), screen.contentPane.map { it.opens })
    }

    @Test
    fun `another Section leaves the page`() {
        assertNull(page(SettingsPage.LaunchTiles, focus(Section.Home), focus(Section.Settings)).page)
    }

    @Test
    fun `the Jellyfin page offers the servers found, and typing an address`() {
        assertEquals(listOf("Another address"), page(SettingsPage.Jellyfin).titles)

        val found = page(SettingsPage.Jellyfin, settings = settings.copy(servers = listOf(JellyfinServer("http://192.168.1.5:8096", "Media"))))

        assertEquals(listOf("Media", "Another address"), found.titles)
        assertEquals(Opening.ConnectJellyfin("http://192.168.1.5:8096"), found.contentPane.first().opens)
    }

    @Test
    fun `while signing in, focus stays on the page and the page shows the code to approve`() {
        val screen = page(
            SettingsPage.Jellyfin, focusTile("jellyfin:server:http://192.168.1.5:8096"),
            settings = settings.copy(signIn = SignIn.Approve("Media", "123456")),
        )

        assertEquals("Code 123456", screen.titles.first())
        assertEquals(Focus.OnTile(Section.Settings, "jellyfin:code"), screen.focus)
        assertNull(screen.contentPane.first().opens)
    }

    @Test
    fun `when signing in fails the page says why, and OK starts again`() {
        val screen = page(SettingsPage.Jellyfin, settings = settings.copy(signIn = SignIn.Failed("Quick Connect is off")))

        assertEquals(listOf("Couldn't connect"), screen.titles)
        assertEquals("Quick Connect is off", screen.contentPane.single().detail)
        assertEquals(Opening.CancelSignIn, screen.contentPane.single().opens)
    }

    @Test
    fun `once connected the page only offers to disconnect`() {
        val screen = page(SettingsPage.Jellyfin, settings = settings.copy(jellyfin = connection, signIn = SignIn.Connected(connection)))

        assertEquals(listOf(Opening.DisconnectJellyfin), screen.contentPane.map { it.opens })
    }
}
