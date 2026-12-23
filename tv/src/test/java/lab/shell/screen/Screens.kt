package lab.shell.screen

import lab.shell.document.LaunchTile

/** What the screen shows before the first home document, after the viewer does [actions], one at a time, as on the TV. */
fun screenAtStart(installedApps: List<InstalledApp> = emptyList(), vararg actions: ViewerAction): Screen =
    screenState(HomeState(), installedApps, viewerAfter(*actions))

/** The viewer's state after [actions], one at a time, on a screen showing [home]. */
fun viewerAfter(vararg actions: ViewerAction, home: HomeState = HomeState()): ViewerState =
    actions.fold(ViewerState()) { state, action -> state.after(action, home) }

fun focus(section: Section) = ViewerAction.FocusSection(section)

fun focusTile(key: String) = ViewerAction.FocusTile(key)

/** What Home's Content Pane shows with no Launch Tiles to show. */
val noLaunchTiles = listOf(Tile.Placeholder("No Launch Tiles are set up yet"))

/** The Launch Tiles in the Content Pane, leaving out any placeholder. */
val Screen.launchTiles: List<LaunchTile>
    get() = contentPane.filterIsInstance<Tile.Launch>().map { it.launchTile }

/** The titles of the plain settings in Settings, which are always there. */
val settingTitles = listOf("Themes", "Clock", "Date", "Screensaver", "Home button", "Home tiles", "HDMI names", "Continue Watching", "Jellyfin or Plex", "Sleep timer", "TV name", "What's new")
