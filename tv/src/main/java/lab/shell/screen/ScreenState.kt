package lab.shell.screen

import lab.shell.document.Artwork
import lab.shell.document.ColourRoles
import lab.shell.document.ContinueWatchingItem
import lab.shell.document.Destination
import lab.shell.document.FoundItem
import lab.shell.document.HomeDocument
import lab.shell.document.MediaItemId
import lab.shell.document.LaunchTile
import lab.shell.document.LibraryRowKind
import lab.shell.document.PackageName
import lab.shell.document.Poster
import lab.shell.document.ShellRelease
import lab.shell.document.ThemeEntry
import lab.shell.document.ThemeName
import lab.shell.home.PlexServer
import lab.shell.home.TvInput

/** What the Shell knows of what to show: its [document], or null until the first one is made, moments after it starts. */
data class HomeState(
    val document: HomeDocument? = null,
    /** The Sections there's nothing for, so they aren't shown. */
    private val without: Set<Section> = emptySet(),
) {
    /** The Sections the Shell shows now. */
    val sections: List<Section> get() = Section.entries - if (document == null) setOf(Section.Watch) else without
}

/** The Sections are fixed in the TV app (ADR-0003), in the Sidebar's order. */
enum class Section { Home, Watch, Apps, Search, Settings }

/** An App installed on the TV, as the TV reports it. */
data class InstalledApp(val packageName: PackageName, val label: String)

/** Something the viewer did on the Shell. */
sealed interface ViewerAction {
    data class FocusSection(val section: Section) : ViewerAction

    /** Focus moved onto the tile with this [Tile.key], in the chosen Section. */
    data class FocusTile(val key: String) : ViewerAction

    /** The viewer opened [page]. */
    data class OpenPage(val page: SettingsPage) : ViewerAction

    /**
     * The remote's Back: it leaves a page for the Section it's in, and otherwise focus goes to the chosen Section in
     * the Sidebar. The Shell is the home screen, so Back never leaves it.
     */
    data object Back : ViewerAction
}

/** Where focus is on the Shell. */
sealed interface Focus {
    /** On this Section's item in the Sidebar. */
    data class OnSidebar(val section: Section) : Focus

    /** On the tile with this [Tile.key] in the Content Pane, showing [section]. */
    data class OnTile(val section: Section, val key: String) : Focus
}

/** Names this destination uniquely among all destinations. */
val Destination.key: String
    get() = when (this) {
        is Destination.App -> "app:${packageName.value}"
        is Destination.Input -> "input:${inputId.value}"
    }

/** Unique among the tiles of one Section, so a list of tiles can be keyed by it. */
val LaunchTile.key: String get() = destination.key

/** What's drawn full-screen behind the Shell: the focused item's Backdrop image, or the Theme's plain ink when it has none. */
sealed interface Backdrop {
    data object PlainInk : Backdrop

    /** The Backdrop image at this link, already blurred and darkened (for a light Theme, lightened) towards ink. */
    data class Image(val link: String) : Backdrop
}

/** What a Continue Watching item's [Tile.key] starts with. */
private const val WATCH_KEY = "watch:"

/** One focusable item in the Content Pane. */
sealed interface Tile {
    /** Unique among the tiles of one Section, so a list of tiles can be keyed by it. */
    val key: String

    /** Its tile image and Backdrop (the Default Artwork if it has none of its own), or null to draw it plain. */
    val artwork: Artwork?

    /** A line about the item: under the tile while it's focused, and in the [Heading] while it's in view. Null for none. */
    val detail: String?

    data class Launch(val launchTile: LaunchTile) : Tile {
        override val key: String get() = launchTile.key
        override val artwork: Artwork? get() = launchTile.artwork
        override val detail: String get() = launchTile.destination.kindName
    }

    /** An item on the Media Server to carry on with, partly watched or a next episode; choosing it opens its page in the Media Server's App. */
    data class ContinueWatching(val item: ContinueWatchingItem) : Tile {
        override val key: String get() = WATCH_KEY + item.mediaItemId.value
        override val artwork: Artwork? get() = item.artwork
        override val detail: String get() = item.detail
        /** How much of it has been watched, from 0 to 1. */
        val progress: Float get() = item.progress.coerceIn(0f, 1f)
    }

    /** A movie or series in one of Watch's Library Rows; choosing it opens its page in the Media Server's App. */
    data class InLibrary(val poster: Poster) : Tile {
        override val key: String get() = "library:" + poster.mediaItemId.value
        override val artwork: Artwork? get() = poster.artwork
        override val detail: String get() = poster.detail
    }

    /**
     * One Theme, in Settings: [current] if the home document is in it. Choosing it keeps it on the TV (ADR-0005). It has no artwork, not even the Default Artwork: it's drawn plain, with its name
     * and swatches of its Colour Roles, and its Backdrop is plain ink.
     */
    data class Theme(val entry: ThemeEntry, val current: Boolean) : Tile {
        override val key: String get() = "theme:${entry.name.value}"
        override val artwork: Artwork? get() = null
        override val detail: String get() = if (current) "$title, in use" else "OK to use $title"
        /** The Theme's name for people: "Tokyo Night" for `tokyo-night`. */
        val title: String get() = entry.name.value.split('-', '_').joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
    }

    /** The Shell itself, in Settings: which version the TV runs, and updating it when there's a later one (ADR-0007). */
    data class Update(val update: ShellUpdate) : Tile {
        override val key: String get() = "update"
        override val artwork: Artwork? get() = null
        val title: String get() = if (!update.isWaiting) "Version" else when (update.status) {
            UpdateStatus.Idle -> "Update now"
            is UpdateStatus.Downloading -> "Downloading"
            UpdateStatus.Installing -> "Installing"
            is UpdateStatus.Failed -> "Update failed"
        }
        override val detail: String get() = when {
            update.installed.isOwnBuild -> "This build can't update itself"
            update.release == null -> "The app on this TV"
            !update.isWaiting -> "Up to date"
            else -> when (val status = update.status) {
                UpdateStatus.Idle -> "A new version is ready"
                is UpdateStatus.Downloading -> "It installs by itself"
                UpdateStatus.Installing -> "Say yes when the TV asks"
                is UpdateStatus.Failed -> "${status.reason}. OK to try again"
            }
        }
        /** The version it's about: the one to update to, or else the one the TV runs. */
        val value: String get() = update.release?.version?.takeIf { update.isWaiting } ?: update.installed.version
        /** How much of the APK has been downloaded, from 0 to 1, or null while it isn't downloading. */
        val progress: Float? get() = (update.status as? UpdateStatus.Downloading)?.progress?.takeIf { update.isWaiting }
    }

    /**
     * One setting in Settings, with what it's set to: OK does [change], or nothing for null. Like a Theme's tile it has no
     * artwork.
     */
    data class Setting(
        val title: String,
        val value: String,
        override val detail: String,
        val change: Opening?,
        override val key: String = "setting:$title",
        val group: SettingsGroup? = null,
    ) : Tile {
        override val artwork: Artwork? get() = null
    }

    /** Where the viewer types what to search for: it shows the [term] last searched for, or blank for none. */
    data class SearchBox(val term: String, override val detail: String) : Tile {
        override val key: String get() = "search"
        override val artwork: Artwork? get() = null
    }

    /** A movie or show that Search found; choosing it opens its page in the Media Server's App. */
    data class Found(val item: FoundItem) : Tile {
        override val key: String get() = "found:${item.mediaItemId.value}"
        override val artwork: Artwork? get() = null
        override val detail: String get() = item.detail
    }

    /** One App on the page that shows and hides them: OK does the other of the two, which keeps [settings]. */
    data class AppChoice(val app: InstalledApp, val hidden: Boolean, val settings: ShellSettings) : Tile {
        override val key: String get() = "choose:app:${app.packageName.value}"
        override val artwork: Artwork? get() = null
        override val detail: String get() = if (hidden) "Hidden" else "Shown"
    }

    /** One App on the page to turn Apps off: OK opens the TV's own page about it. */
    data class TurnOffChoice(val choice: AppToTurnOff) : Tile {
        override val key: String get() = "off:app:${choice.app.packageName.value}"
        override val artwork: Artwork? get() = null
        override val detail: String get() = when {
            choice.isOff -> "Turned off"
            choice.cameWithTv -> "Came with the TV"
            else -> "Installed later"
        }
    }

    /** Stands in for content that isn't there, so its Section still has something to focus. It opens nothing. */
    data class Placeholder(val message: String, override val artwork: Artwork? = null) : Tile {
        override val key: String get() = "placeholder"
        override val detail: String? get() = null
    }
}

/** Settings that belong together, set a little apart from the others. */
enum class SettingsGroup { Look, Home, App }

/** The Shell the TV runs now. */
data class InstalledShell(val version: String, val versionCode: Int) {
    /** Whether it was built on somebody's machine: signed with another key than a release, so no release installs over it. */
    val isOwnBuild: Boolean get() = versionCode <= OWN_BUILD_VERSION_CODE

    private companion object {
        /** The versionCode of every build that isn't a release (see `tv/build.gradle.kts`). */
        const val OWN_BUILD_VERSION_CODE = 1
    }
}

/** How updating the Shell is going. Once it's installed there's nothing left to tell: the TV restarts the Shell. */
sealed interface UpdateStatus {
    data object Idle : UpdateStatus

    /** Downloading the APK, [progress] of it so far, from 0 to 1. */
    data class Downloading(val progress: Float) : UpdateStatus

    /** Handed to the TV, which may ask the viewer to confirm it. */
    data object Installing : UpdateStatus

    /** [reason] is a few words for the viewer. */
    data class Failed(val reason: String) : UpdateStatus
}

/** The Shell the TV runs, the newest [release] or null if none was found, and how updating to it is going. */
data class ShellUpdate(val installed: InstalledShell, val release: ShellRelease?, val status: UpdateStatus = UpdateStatus.Idle) {
    /** Whether [release] is later than what's installed, and can be installed over it. */
    val isWaiting: Boolean get() = !installed.isOwnBuild && release != null && release.versionCode > installed.versionCode
}

/** What choosing a tile does: opens something, or for a Theme's tile, chooses that Theme, or updates the Shell. */
sealed interface Opening {
    /** An App or an Input, full-screen. */
    data class FullScreen(val destination: Destination) : Opening

    /**
     * The page of a Continue Watching item, or of a Poster's or a found movie or series, in the Media Server's App. [show] is
     * the series it is or is an episode of, if any.
     */
    data class InMediaApp(val item: MediaItemId, val show: MediaItemId? = null) : Opening

    /**
     * Opens nothing, but makes [theme] the Theme the TV keeps (ADR-0005), so the Shell is redrawn in it.
     */
    data class ChooseTheme(val theme: ThemeName) : Opening

    /** Opens nothing, but updates the Shell to [release] (ADR-0007). */
    data class UpdateShell(val release: ShellRelease) : Opening

    /** Opens [page], in place of its Section's own tiles. */
    data class Page(val page: SettingsPage) : Opening

    /** Opens nothing, but adds the Launch Tile with this key to Home, or takes it away. */
    data class ToggleTile(val key: String) : Opening

    /** Opens nothing, but starts signing in to the Jellyfin at [address], as found on the network or typed. */
    data class ConnectJellyfin(val address: String) : Opening

    /** Opens nothing, but starts signing in to Plex. */
    data object SignInToPlex : Opening

    /** Opens nothing, but connects to [server], one of those the viewer may use. */
    data class ConnectPlexServer(val server: PlexServer) : Opening

    /** Asks the viewer to type something, with the TV's keyboard. */
    sealed interface Ask : Opening

    /** Asks for a Jellyfin's address. */
    data object TypeJellyfinAddress : Ask

    /** Asks what to search for. */
    data object TypeSearch : Ask

    /** Opens nothing, but gives up signing in, to choose a Media Server again. */
    data object CancelSignIn : Opening

    /** Opens nothing, but disconnects the Media Server. */
    data object DisconnectMediaServer : Opening

    /** Opens nothing, but makes [settings] what the TV keeps (ADR-0008). */
    data class ChangeSettings(val settings: ShellSettings) : Opening

    /** Does [action] about what the Home button opens. */
    data class HomeButton(val action: HomeButtonAction) : Opening

    /** Opens the TV's own page about [app], where the viewer turns it off, or on again, or removes it. */
    data class AppDetails(val app: PackageName) : Opening

    /** Opens nothing, but sets the Sleep Timer to [minutes], or stops it for null. */
    data class SetSleepTimer(val minutes: Int?) : Opening

    /** Opens the TV's own settings, where the viewer lets the Shell turn the TV off. */
    data object AllowSleepTimer : Opening

    /** Shows what each release changed, over the Shell. */
    data object ShowReleaseNotes : Opening

    /** Asks the viewer for the TV's name, starting from [current]; left blank, the TV is called [UNNAMED_TV]. */
    data class NameTv(val current: String) : Ask

    /** Asks the viewer for a name for [input], starting from [current], the one it was given or blank; left blank, it has the TV's own name for it. */
    data class NameInput(val input: TvInput, val current: String) : Ask
}

/** What choosing this tile does, or null for nothing. */
val Tile.opens: Opening?
    get() = when (this) {
        is Tile.Launch -> Opening.FullScreen(launchTile.destination)
        is Tile.ContinueWatching -> Opening.InMediaApp(item.mediaItemId, item.show)
        is Tile.InLibrary -> Opening.InMediaApp(poster.mediaItemId, poster.show)
        is Tile.Theme -> Opening.ChooseTheme(entry.name)
        is Tile.Update -> update.release?.takeIf { update.isWaiting && update.status !is UpdateStatus.Downloading }?.let(Opening::UpdateShell)
        is Tile.Setting -> change
        is Tile.SearchBox -> Opening.TypeSearch
        is Tile.Found -> Opening.InMediaApp(item.mediaItemId, item.show)
        is Tile.AppChoice -> Opening.ChangeSettings(settings)
        is Tile.TurnOffChoice -> Opening.AppDetails(choice.app.packageName)
        is Tile.Placeholder -> null
    }

/** What kind of destination this is, in the viewer's words. */
private val Destination.kindName: String
    get() = when (this) {
        is Destination.App -> "App on the TV"
        is Destination.Input -> "TV Input"
    }

/**
 * The top of the Content Pane: the title of the item in view and a line of detail about it. In Settings, where each item
 * says that itself, it's about the page instead; [detail] is empty when there's nothing to add.
 */
data class Heading(val title: String, val detail: String)

private fun heading(tile: Tile, section: Section, page: SettingsPage?): Heading = when (tile) {
    is Tile.Launch -> Heading(tile.launchTile.title, tile.detail)
    is Tile.ContinueWatching -> Heading(tile.item.title, tile.detail)
    is Tile.InLibrary -> Heading(tile.poster.title, tile.detail)
    is Tile.Theme -> Heading(page?.title ?: section.name, tile.detail)
    is Tile.Update, is Tile.Setting, is Tile.AppChoice, is Tile.TurnOffChoice -> Heading(page?.title ?: section.name, page?.hint.orEmpty())
    is Tile.SearchBox -> Heading(if (tile.term.isEmpty()) section.name else "\u201c${tile.term}\u201d", tile.detail)
    is Tile.Found -> Heading(tile.item.title, tile.detail)
    is Tile.Placeholder -> Heading(page?.title ?: section.name, if (page == null) tile.message else "")
}

/** One of the Watch Section's rows of tiles, under its [title]. */
data class TileRow(val title: String, val tiles: List<Tile>)

data class Screen(
    /** The TV's name, shown in the Sidebar: the viewer's, or else [UNNAMED_TV]. */
    val tvName: String,
    /** The Backdrop of the item in view: the focused tile, or with focus in the Sidebar the chosen Section's last focused tile. */
    val backdrop: Backdrop,
    /** About the same item in view as [backdrop]. */
    val heading: Heading,
    val sections: List<Section>,
    val chosenSection: Section,
    /** Never empty: every Section holds something focusable. */
    val contentPane: List<Tile>,
    /** In Watch, the same tiles as [contentPane] in the rows they're shown in; empty in other Sections, and with only a Placeholder. */
    val rows: List<TileRow>,
    /** Always on something shown: a Sidebar item or a tile in [contentPane]. */
    val focus: Focus,
    /** The Colour Roles to draw everything with. */
    val colourRoles: ColourRoles,
    /** The [Tile.key] of the Continue Watching item open on the shelf, the others being spines; null with no shelf in [contentPane]. */
    val openOnShelf: String?,
    /** The [Tile.key] of the item in view, which [backdrop] and [heading] are about: coming from the Sidebar lands on it. */
    val inViewKey: String,
    /** The page that [contentPane] holds, or null for the chosen Section's own tiles. */
    val page: SettingsPage? = null,
    /** Whether a later Shell is out, which Settings can update to: the Sidebar marks Settings with a dot. */
    val updateWaiting: Boolean = false,
    /** How the Sidebar's clock tells the time, and whether the date is under it. */
    val clock: ClockFormat = ClockFormat.TwentyFourHour,
    val showsDate: Boolean = false,
    /** In how many minutes the Sleep Timer turns the TV off, which the Sidebar says, or null while it isn't set. */
    val turnsOffIn: Int? = null,
    /** The Default Artwork's Backdrop, by its link, which the Screensaver shows while it has no picture. */
    val defaultBackdrop: String? = null,
)

/**
 * What the viewer has done so far, folded down to what still matters, so it stays the same size
 * however long the Shell runs.
 */
data class ViewerState(
    val chosenSection: Section = Section.Home,
    /** Where the viewer last put focus. It may since have disappeared; [screenState] decides where focus is now. */
    val focus: Focus = Focus.OnSidebar(Section.Home),
    /**
     * The tile last focused in [chosenSection], remembered while focus is in the Sidebar so the Backdrop
     * and the heading of the Content Pane stay on it rather than jumping back to the first tile.
     */
    val lastTileKey: String? = null,
    /** The Continue Watching item last focused, in any Section: it stays open on the shelf while focus is elsewhere. */
    val lastWatchKey: String? = null,
    /** The page that's open, or null for the chosen Section itself. */
    val page: SettingsPage? = null,
) {
    /** The viewer state once [action] has happened, with [home] as what the Shell knows of the home document. */
    fun after(action: ViewerAction, home: HomeState): ViewerState = when (action) {
        is ViewerAction.FocusSection ->
            if (action.section in home.sections) {
                ViewerState(action.section, Focus.OnSidebar(action.section), lastTileKey.takeIf { action.section == chosenSection }, lastWatchKey, page.takeIf { action.section == chosenSection })
            } else {
                this
            }
        is ViewerAction.FocusTile -> copy(
            focus = Focus.OnTile(chosenSection, action.key), lastTileKey = action.key,
            lastWatchKey = action.key.takeIf { it.startsWith(WATCH_KEY) } ?: lastWatchKey,
        )
        // Focus follows to the page's first tile, as none is remembered in it yet.
        is ViewerAction.OpenPage -> copy(focus = Focus.OnTile(chosenSection, action.page.name), lastTileKey = null, page = action.page)
        ViewerAction.Back -> if (page != null) {
            val link = pageKey(page)
            copy(focus = Focus.OnTile(chosenSection, link), lastTileKey = link, page = null)
        } else {
            copy(focus = Focus.OnSidebar(chosenSection))
        }
    }
}

private fun placeholderMessage(section: Section) = when (section) {
    Section.Home -> "No Launch Tiles are set up yet"
    Section.Watch -> "New movies and shows will show here"
    Section.Apps -> "No Apps found on the TV"
    // Never drawn: there's always the box to type in, and there are always settings.
    Section.Search -> "Nothing to search"
    Section.Settings -> "No settings"
}

fun screenState(
    home: HomeState,
    installedApps: List<InstalledApp>,
    viewer: ViewerState,
    /** The Shell the TV runs, or null if unknown: Settings then says nothing of it, nor offers an update. */
    installedShell: InstalledShell? = null,
    updateStatus: UpdateStatus = UpdateStatus.Idle,
    settings: ShellSettings = ShellSettings(),
    /** What Home and the Media Server are set to, for Settings' pages for them. */
    homeSettings: HomeSettings = HomeSettings(),
    search: Search = Search(),
    sleepTimer: SleepTimer = SleepTimer(),
): Screen {
    val document = home.document
    val update = installedShell?.let { ShellUpdate(it, document?.shellRelease, updateStatus) }
    val sections = home.sections
    val chosen = viewer.chosenSection.takeIf { it in sections } ?: Section.Home
    val page = viewer.page?.takeIf { chosen == it.section }
    val continueWatching = document?.watch?.continueWatching.orEmpty().map(Tile::ContinueWatching)
    val shownOnHome = document?.home?.continueWatchingShown?.takeIf { settings.continueWatchingOnHome } ?: 0
    val rows = if (chosen == Section.Watch) watchRows(document, continueWatching.drop(shownOnHome), settings) else emptyList()
    val sectionTiles: List<Tile> = when (chosen) {
        // Continue Watching is the shelf at the top, so it comes first.
        Section.Home -> continueWatching.take(shownOnHome) + document?.home?.launchTiles.orEmpty().map(Tile::Launch)
        Section.Watch -> rows.flatMap { it.tiles }
        Section.Apps -> when (page) {
            null -> appTiles(installedApps, settings, homeSettings.appsToTurnOff, document?.defaultArtwork)
            SettingsPage.TurnOffApps -> turnOffChoices(homeSettings.appsToTurnOff)
            else -> appChoices(installedApps, settings)
        }
        Section.Search -> searchTiles(search, installedApps, mediaServerConnected = homeSettings.mediaServer != null)
        Section.Settings -> {
            val themes = document?.themes.orEmpty().map { Tile.Theme(it, current = it.name == document?.theme) }
            val own = homeSettings.settingTiles(settings, themes.firstOrNull { it.current }, sleepTimer)
            val updating = listOfNotNull(update?.let(Tile::Update))
            when {
                page != null -> homeSettings.tiles(page, themes, settings, sleepTimer)
                // An update waiting comes first, where the viewer lands; with none, the version is only worth a look last.
                update?.isWaiting == true -> updating + own
                else -> own + updating
            }
        }
    }
    val tiles = sectionTiles
        .ifEmpty { listOf(Tile.Placeholder(placeholderMessage(chosen), document?.defaultArtwork)) }
    val focus = focusOn(viewer.focus, sections, chosen, tiles, inPage = page != null)
    val inView = inView(focus, viewer.lastTileKey.takeIf { viewer.chosenSection == chosen }, tiles)
    // The Backdrop stays the same all over Apps, also on the buttons that show and hide them, and what Search found has no artwork.
    val artwork = inView.artwork ?: document?.defaultArtwork.takeIf { chosen == Section.Apps || chosen == Section.Search }
    val backdrop = artwork?.let { Backdrop.Image(it.backdrop) } ?: Backdrop.PlainInk
    return Screen(
        settings.tvName ?: UNNAMED_TV, backdrop,
        if (chosen == Section.Apps && page == null) appsHeading(installedApps, settings) else heading(inView, chosen, page),
        sections, chosen, tiles, rows, focus,
        document?.colourRoles ?: ColourRoles.Shell,
        openOnShelf = if (chosen == Section.Watch) null else tiles.filterIsInstance<Tile.ContinueWatching>().openOn(viewer.lastWatchKey),
        inViewKey = inView.key,
        page = page,
        updateWaiting = update?.isWaiting == true,
        clock = settings.clock,
        showsDate = settings.showsDate,
        turnsOffIn = sleepTimer.minutesLeft,
        defaultBackdrop = document?.defaultArtwork?.backdrop,
    )
}

/**
 * Watch is for finding something to watch, so its Library Rows come first and what's in Continue Watching on Home isn't here
 * again: only [notOnHome], what Home has no room for. If the viewer keeps Continue Watching off Home, all of it leads.
 */
private fun watchRows(document: HomeDocument?, notOnHome: List<Tile>, settings: ShellSettings): List<TileRow> {
    val library = document?.watch?.libraryRows.orEmpty().map { TileRow(it.kind.title, it.posters.map(Tile::InLibrary)) }
    val watching = TileRow("Continue Watching", notOnHome)
    return (if (settings.continueWatchingOnHome) library + watching else listOf(watching) + library).filter { it.tiles.isNotEmpty() }
}

/** The name of a Library Row, in the viewer's words. */
private val LibraryRowKind.title: String
    get() = when (this) {
        LibraryRowKind.NewFilms -> "New movies"
        LibraryRowKind.NewShows -> "New shows and episodes"
        LibraryRowKind.UnseenFilms -> "Movies you haven't seen"
    }

/** The item open on the shelf these make: the one last focused, or else the first. */
private fun List<Tile.ContinueWatching>.openOn(lastWatchKey: String?): String? =
    (firstOrNull { it.key == lastWatchKey } ?: firstOrNull())?.key

/** Where the viewer put focus if it's still shown, or else the chosen Section's item in the Sidebar. */
private fun focusOn(wanted: Focus, sections: List<Section>, chosen: Section, tiles: List<Tile>, inPage: Boolean): Focus {
    val stillShown = when (wanted) {
        is Focus.OnSidebar -> wanted.section in sections
        is Focus.OnTile -> wanted.section == chosen && tiles.any { it.key == wanted.key }
    }
    return when {
        stillShown -> wanted
        // A page's tiles come and go by themselves, as while signing in to a Media Server: the viewer stays in it.
        inPage && wanted is Focus.OnTile -> Focus.OnTile(chosen, tiles.landing.key)
        else -> Focus.OnSidebar(chosen)
    }
}

/**
 * The tile the Backdrop and the Content Pane's heading are about: the focused tile, or with focus in the
 * Sidebar the tile last focused in the chosen Section, or else its first tile.
 */
private fun inView(focus: Focus, lastTileKey: String?, tiles: List<Tile>): Tile {
    val key = (focus as? Focus.OnTile)?.key ?: lastTileKey
    return tiles.firstOrNull { it.key == key } ?: tiles.landing
}

/** Where a viewer who hasn't been among these lands: on the Theme in use, or else the first. */
private val List<Tile>.landing: Tile get() = firstOrNull { it is Tile.Theme && it.current } ?: first()

/**
 * Every image of [document] the Shell draws, each once: what the Shell keeps loaded, so first focus on an item never
 * waits for it.
 */
fun artworkLinks(document: HomeDocument?): Set<String> {
    if (document == null) return emptySet()
    val watching = document.watch.continueWatching.mapNotNull { it.artwork } +
        document.watch.libraryRows.flatMap { it.posters }.mapNotNull { it.artwork }
    // Launch Tiles and Apps are drawn plain, so only their Backdrops are ever shown.
    val plain = document.home.launchTiles.mapNotNull { it.artwork } + listOfNotNull(document.defaultArtwork)
    return watching.flatMapTo(LinkedHashSet()) { listOf(it.tile, it.backdrop) } + plain.map { it.backdrop }
}
