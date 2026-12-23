package lab.shell.screen

/** What the remote's Home button opens, and how to change that; see ADR-0012. */
data class HomeButton(
    val opens: HomeOpens = HomeOpens.TvHome,
    /** The TV's own home screen, or null if it has none the Shell can find. */
    val tvHome: TvHomeScreen? = null,
    /** Whether the TV can open its accessibility settings directly, which it can't up to Android 11: the viewer finds them. */
    val hasAccessibilityLink: Boolean = true,
    /** Whether the TV may turn the Shell's service back off by itself, as Android 13 and later do for an App installed from a file. */
    val mayBeRefused: Boolean = false,
)

enum class HomeOpens {
    /** The TV's own home screen: the Shell is an App like any other. */
    TvHome,

    /** The Shell, by its accessibility service. The TV's own home screen is still there underneath. */
    ShellByService,

    /** The Shell, as Android's home screen, set from a computer with `tv-setup`. */
    ShellAsHome,
}

/** The TV's own home screen: the App [packageName]. `tv-setup` turns it off where the TV would otherwise prefer it to the Shell. */
data class TvHomeScreen(val packageName: String, val turnedOff: Boolean)

/** Something that Settings' page for the Home button does. */
enum class HomeButtonAction {
    /** Opens the TV's accessibility settings, where the viewer turns the Shell's service on: no App can do that itself. */
    TurnOn,
    TurnOff,
    OpenTvHome,

    /** Opens the TV's page about its own home screen, where the viewer enables it: no App can do that itself either. */
    RestoreTvHome,
}

/** What the page shows; never empty. */
internal fun HomeButton.tiles(): List<Tile> {
    fun change(value: String, detail: String, action: HomeButtonAction) =
        Tile.Setting("Home opens this app", value, detail, Opening.HomeButton(action), "home:button")
    fun original(value: String, detail: String, action: HomeButtonAction) =
        Tile.Setting("TV's own home screen", value, detail, Opening.HomeButton(action), "home:tv")
    return listOfNotNull(
        when (opens) {
            HomeOpens.TvHome -> change(
                "Off",
                when {
                    mayBeRefused -> "Press OK, then turn on Shell Home button. If it goes back off, a computer has to turn it on once"
                    hasAccessibilityLink -> "Press OK, then turn on Shell Home button"
                    else -> "Press OK, find Accessibility (often in Device Preferences or System), then turn on Shell Home button"
                },
                HomeButtonAction.TurnOn,
            )
            HomeOpens.ShellByService -> change("On", "Hold Home for the TV's own home screen", HomeButtonAction.TurnOff)
            HomeOpens.ShellAsHome -> null
        },
        when {
            tvHome == null -> null
            tvHome.turnedOff -> original("Turned off", "To bring it back, press OK, then choose Enable", HomeButtonAction.RestoreTvHome)
            else -> original("Open", if (opens == HomeOpens.TvHome) "The one that came with the TV" else "Press Home to come back", HomeButtonAction.OpenTvHome)
        },
    ).ifEmpty { listOf(Tile.Placeholder("This app is the TV's only home screen")) }
}
