package lab.shell.screen

import lab.shell.document.Artwork
import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import org.junit.Assert.assertEquals
import org.junit.Test

class AppsSectionTest {

    private val youTube = InstalledApp(PackageName("com.google.android.youtube.tv"), "YouTube")
    private val jellyfin = InstalledApp(PackageName("org.jellyfin.androidtv"), "Jellyfin")
    private val netflix = InstalledApp(PackageName("com.netflix.ninja"), "Netflix")
    private val settings = InstalledApp(PackageName("com.android.tv.settings"), "Settings")

    @Test
    fun `moving focus onto Apps lists the installed Apps by name, Settings among them`() {
        val screen = screenAtStart(listOf(youTube, settings, jellyfin, netflix), focus(Section.Apps))

        assertEquals(Section.Apps, screen.chosenSection)
        assertEquals(
            listOf(
                LaunchTile("Jellyfin", Destination.App(PackageName("org.jellyfin.androidtv"))),
                LaunchTile("Netflix", Destination.App(PackageName("com.netflix.ninja"))),
                LaunchTile("Settings", Destination.App(PackageName("com.android.tv.settings"))),
                LaunchTile("YouTube", Destination.App(PackageName("com.google.android.youtube.tv"))),
            ),
            screen.launchTiles,
        )
    }

    @Test
    fun `the heading is about all the Apps, as each has its name on its button`() {
        assertEquals(Heading("Apps", "3 apps"), apps().heading)
        assertEquals(Heading("Apps", "1 app, 2 hidden"), apps(hiding(netflix, youTube)).heading)
        assertEquals(Heading("Apps", "No Apps found on the TV"), screenAtStart(emptyList(), focus(Section.Apps)).heading)
    }

    @Test
    fun `an App the viewer hid isn't shown`() {
        assertEquals(listOf("Jellyfin", "YouTube"), apps(hiding(netflix)).launchTiles.map { it.title })
    }

    @Test
    fun `a button after the Apps opens a page of every App, shown or hidden`() {
        assertEquals(pageButtons, apps(hiding(netflix)).contentPane.takeLast(2).map { it.opens })

        val page = apps(hiding(netflix), openPage)

        assertEquals(listOf("Jellyfin" to false, "Netflix" to true, "YouTube" to false), page.choices.map { it.app.label to it.hidden })
        assertEquals(Section.Apps, page.chosenSection)
        assertEquals(Focus.OnTile(Section.Apps, page.choices.first().key), page.focus)
    }

    @Test
    fun `OK on that page hides an App and OK again brings it back, with focus staying on it and other settings kept`() {
        val before = ShellSettings(tvName = "Cinema")
        val onNetflix = focusTile(apps(before, openPage).choices[1].key)
        fun pressOk(settings: ShellSettings) = (apps(settings, openPage, onNetflix).choices[1].opens as Opening.ChangeSettings).settings

        val hidden = pressOk(before)

        assertEquals(before.copy(hiddenApps = setOf(netflix.packageName)), hidden)
        assertEquals(onNetflix.key, (apps(hidden, openPage, onNetflix).focus as Focus.OnTile).key)
        assertEquals(before, pressOk(hidden))
    }

    @Test
    fun `with every App hidden the button to bring them back is still there`() {
        assertEquals(pageButtons, apps(hiding(jellyfin, netflix, youTube)).contentPane.map { it.opens })
    }

    @Test
    fun `Back leaves the page for Apps, on the button that opened it`() {
        val screen = apps(ShellSettings(), openPage, ViewerAction.Back)

        assertEquals(null, screen.page)
        assertEquals(Focus.OnTile(Section.Apps, pageKey(SettingsPage.Apps)), screen.focus)
    }

    @Test
    fun `the page to turn Apps off has those that came with the TV first, and OK opens the TV's page about one`() {
        val page = turnOff(AppToTurnOff(jellyfin, isOff = false, cameWithTv = false), AppToTurnOff(youTube, isOff = true, cameWithTv = true), AppToTurnOff(netflix, isOff = false, cameWithTv = true))

        assertEquals(listOf("Came with the TV", "Turned off", "Installed later"), page.contentPane.map { it.detail })
        assertEquals(listOf(netflix, youTube, jellyfin).map { Opening.AppDetails(it.packageName) }, page.contentPane.map { it.opens })
    }

    @Test
    fun `the page to turn Apps off has something on it even with none`() {
        assertEquals(listOf(null), turnOff().contentPane.map { it.opens })
    }

    @Test
    fun `the Backdrop stays the same on every button and on the page`() {
        val home = HomeState(HomeDocument(home = HomeContent(emptyList()), defaultArtwork = Artwork("/t", "/b")))
        fun backdrop(vararg then: ViewerAction) =
            screenState(home, listOf(youTube, netflix), viewerAfter(focus(Section.Apps), *then, home = home)).backdrop

        val all = listOf(backdrop(), backdrop(focusTile("app:${netflix.packageName.value}")), backdrop(focusTile(pageKey(SettingsPage.Apps))), backdrop(openPage))

        assertEquals(List(4) { Backdrop.Image("/b") }, all)
    }

    private val pageButtons = listOf(Opening.Page(SettingsPage.Apps), Opening.Page(SettingsPage.TurnOffApps))

    private fun turnOff(vararg apps: AppToTurnOff) = screenState(
        HomeState(), listOf(youTube, jellyfin, netflix), viewerAfter(focus(Section.Apps), ViewerAction.OpenPage(SettingsPage.TurnOffApps)),
        homeSettings = HomeSettings(appsToTurnOff = apps.toList()),
    )

    private val openPage = ViewerAction.OpenPage(SettingsPage.Apps)
    private val Screen.choices get() = contentPane.map { it as Tile.AppChoice }

    private fun hiding(vararg apps: InstalledApp) = ShellSettings(hiddenApps = apps.map { it.packageName }.toSet())

    private fun apps(settings: ShellSettings = ShellSettings(), vararg then: ViewerAction) =
        screenState(HomeState(), listOf(youTube, jellyfin, netflix), viewerAfter(focus(Section.Apps), *then), settings = settings)
}
