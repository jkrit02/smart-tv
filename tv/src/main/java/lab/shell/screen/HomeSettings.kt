package lab.shell.screen

import lab.shell.document.LaunchTile
import lab.shell.home.MediaServerConnection
import lab.shell.home.JellyfinServer
import lab.shell.home.SignIn
import lab.shell.home.TvInput

/** A page [section] opens in place of its own tiles; Back leaves it. [title] and [hint] are its Heading. */
enum class SettingsPage(val title: String, val hint: String, val section: Section = Section.Settings) {
    Themes("Themes", ""),
    HomeButton("Home button", "What the remote's Home button opens"),
    LaunchTiles("Home tiles", "OK adds or removes a tile"),
    Inputs("HDMI names", "OK renames an input"),
    MediaServer("Jellyfin or Plex", "Shows what you're watching on this TV"),
    SleepTimer("Sleep timer", "Turns the TV off, whatever is on"),

    /** Which Apps the Apps Section shows, opened from there. */
    Apps("Show or hide apps", "OK shows or hides an app", Section.Apps),

    /** The Apps the viewer may want to turn off, opened from the Apps Section too. */
    TurnOffApps("Turn off apps", "OK opens the TV's page for an app, to disable or remove it", Section.Apps),
}

/** What Home and the Media Server are set to, and could be, for Settings' pages for them. */
data class HomeSettings(
    /** Everything the TV can have as a Launch Tile. */
    val possibleTiles: List<LaunchTile> = emptyList(),
    /** The Launch Tiles on Home, by [LaunchTile.key], in order. */
    val chosenTiles: List<String> = emptyList(),
    /** The TV's Inputs, by the TV's own names for them. */
    val inputs: List<TvInput> = emptyList(),
    /** The Media Server the TV is connected to, or null for none. */
    val mediaServer: MediaServerConnection? = null,
    /** The Jellyfin servers found on the network, or null while they're being looked for. */
    val servers: List<JellyfinServer>? = null,
    /** How connecting to one is going, or null while none has been chosen. */
    val signIn: SignIn? = null,
    /** What the remote's Home button opens. */
    val homeButton: HomeButton = HomeButton(),
    /** The Apps the TV can do without, for the page to turn them off. */
    val appsToTurnOff: List<AppToTurnOff> = emptyList(),
)

/** The key of the button in Settings that opens [page]. */
internal fun pageKey(page: SettingsPage) = "page:${page.name}"

/** The button in Settings that opens [page]. */
private fun link(page: SettingsPage, value: String, detail: String, group: SettingsGroup) =
    Tile.Setting(page.title, value, detail, Opening.Page(page), pageKey(page), group)

private fun onOff(on: Boolean) = if (on) "On" else "Off"

/**
 * The settings in Settings itself, whatever's on the TV, each with a few words on what it changes. [theme] is the Theme the
 * Shell is in, or null while it isn't known.
 */
internal fun HomeSettings.settingTiles(settings: ShellSettings, theme: Tile.Theme?, sleepTimer: SleepTimer): List<Tile.Setting> = listOfNotNull(
    link(SettingsPage.Themes, theme?.title.orEmpty(), "Colours and background", SettingsGroup.Look),
    Tile.Setting(
        "Clock", if (settings.clock == ClockFormat.TwelveHour) "12-hour" else "24-hour", "How the time is shown",
        Opening.ChangeSettings(settings.copy(clock = if (settings.clock == ClockFormat.TwelveHour) ClockFormat.TwentyFourHour else ClockFormat.TwelveHour)),
        group = SettingsGroup.Look,
    ),
    Tile.Setting(
        "Date", onOff(settings.showsDate), "Shown under the clock",
        Opening.ChangeSettings(settings.copy(showsDate = !settings.showsDate)), group = SettingsGroup.Look,
    ),
    Tile.Setting(
        "Screensaver", settings.screensaver.minutes?.let { "$it minutes" } ?: "Off", "Artwork and the clock when idle",
        Opening.ChangeSettings(settings.copy(screensaver = settings.screensaver.next)), group = SettingsGroup.Look,
    ),
    link(SettingsPage.HomeButton, if (homeButton.opens == HomeOpens.TvHome) "TV's home" else "This app", "What it opens", SettingsGroup.Home),
    link(SettingsPage.LaunchTiles, if (chosenTiles.size == 1) "1 tile" else "${chosenTiles.size} tiles", "Apps and inputs on Home", SettingsGroup.Home),
    link(SettingsPage.Inputs, "", "Call a port PlayStation, for example", SettingsGroup.Home),
    Tile.Setting(
        "Continue Watching", if (settings.continueWatchingOnHome) "On Home" else "In Watch", "Where to show it",
        Opening.ChangeSettings(settings.copy(continueWatchingOnHome = !settings.continueWatchingOnHome)), group = SettingsGroup.Home,
    ),
    link(SettingsPage.MediaServer, mediaServer?.serverName ?: "Not connected", "Your movies and shows", SettingsGroup.Home),
    link(SettingsPage.SleepTimer, sleepTimer.minutesLeft?.let { "$it min left" } ?: "Off", "Turns the TV off after a while", SettingsGroup.App)
        .takeIf { sleepTimer.isPossible },
    Tile.Setting("TV name", settings.tvName ?: UNNAMED_TV, "Shown under the clock", Opening.NameTv(settings.tvName ?: UNNAMED_TV), group = SettingsGroup.App),
    Tile.Setting("What's new", "", "Changes in each version", Opening.ShowReleaseNotes, group = SettingsGroup.App),
)

/** What [page] shows; never empty. The [themes] are the Themes' tiles. */
internal fun HomeSettings.tiles(page: SettingsPage, themes: List<Tile.Theme>, settings: ShellSettings, sleepTimer: SleepTimer): List<Tile> = when (page) {
    SettingsPage.Themes -> themes.ifEmpty { listOf(Tile.Placeholder("No themes yet")) }
    SettingsPage.LaunchTiles -> possibleTiles.map { tile ->
        val place = chosenTiles.indexOf(tile.key) + 1
        Tile.Setting(
            tile.title, if (place > 0) "On" else "Off", if (place > 0) "Tile $place on Home" else "Not on Home",
            Opening.ToggleTile(tile.key), "choose:${tile.key}",
        )
    }.ifEmpty { listOf(Tile.Placeholder("No apps or inputs found on the TV")) }
    SettingsPage.Inputs -> inputs.map { input ->
        val name = settings.inputNames[input.id]
        Tile.Setting(input.label, name.orEmpty(), if (name == null) "No name yet" else "Renamed", Opening.NameInput(input, name.orEmpty()), "name:${input.id.value}")
    }.ifEmpty { listOf(Tile.Placeholder("No inputs found on the TV")) }
    SettingsPage.MediaServer -> mediaServerTiles()
    SettingsPage.HomeButton -> homeButton.tiles()
    SettingsPage.SleepTimer -> sleepTimer.tiles()
    // They're in the Apps Section, which makes their tiles: see appChoices and turnOffChoices.
    SettingsPage.Apps, SettingsPage.TurnOffApps -> emptyList()
}

private fun HomeSettings.mediaServerTiles(): List<Tile> {
    if (mediaServer != null) {
        return listOf(
            Tile.Setting(
                mediaServer.serverName, "Disconnect", "Connected to ${mediaServer.kind.title} as ${mediaServer.userName}",
                Opening.DisconnectMediaServer, "server:disconnect",
            ),
        )
    }
    val again = Tile.Setting("Jellyfin or Plex", "Start again", "Choose another server", Opening.CancelSignIn, "server:again")
    return when (signIn) {
        SignIn.Reaching -> listOf(Tile.Setting("Jellyfin or Plex", "Connecting", "Just a moment", change = null, "server:reaching"))
        is SignIn.Approve -> listOf(
            Tile.Setting(
                "Code ${signIn.code}", "Waiting",
                "On your phone, open ${signIn.server}, your profile, then Quick Connect, and enter this code",
                change = null, "jellyfin:code",
            ),
            again,
        )
        is SignIn.ApproveAtPlex -> listOf(
            Tile.Setting(
                "Code ${signIn.code}", "Waiting", "On your phone or computer, go to plex.tv/link and enter this code",
                change = null, "plex:code",
            ),
            again,
        )
        is SignIn.ChoosePlexServer -> signIn.servers.map {
            Tile.Setting(it.name, "Connect", "One of your Plex servers", Opening.ConnectPlexServer(it), "plex:server:${it.id}")
        } + again
        is SignIn.Failed -> listOf(again.copy(title = "Couldn't connect", value = "Try again", detail = signIn.reason))
        is SignIn.Connected, null -> {
            val found = servers.orEmpty().map {
                Tile.Setting(it.name, "Connect", "Jellyfin at ${it.url.substringAfter("://")}", Opening.ConnectJellyfin(it.url), "jellyfin:server:${it.url}")
            }
            val plex = Tile.Setting("Plex", "Sign in", "Shows a code to enter on your phone", Opening.SignInToPlex, "plex:sign-in")
            val type = Tile.Setting(
                "Jellyfin address", "Type",
                when {
                    servers == null -> "Looking for Jellyfin on your network"
                    found.isEmpty() -> "No Jellyfin found on your network"
                    else -> "For a server that isn't listed"
                },
                Opening.TypeJellyfinAddress, "jellyfin:type",
            )
            found + plex + type
        }
    }
}
