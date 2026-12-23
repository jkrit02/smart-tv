package lab.shell.screen

import lab.shell.document.Artwork
import lab.shell.document.Destination
import lab.shell.document.LaunchTile

private fun List<InstalledApp>.byName() = sortedBy { it.label.lowercase() }

private fun List<InstalledApp>.hiddenBy(settings: ShellSettings) = count { it.packageName in settings.hiddenApps }

/**
 * The Apps the viewer hasn't hidden, by name, then the buttons to show or hide some and to turn some off: they're there even
 * with all Apps hidden, so they can always be brought back. Empty with no Apps on the TV. Only Apps that are Launch Tiles have artwork of their
 * own, so here they all have [defaultArtwork].
 */
internal fun appTiles(installed: List<InstalledApp>, settings: ShellSettings, toTurnOff: List<AppToTurnOff>, defaultArtwork: Artwork?): List<Tile> {
    if (installed.isEmpty()) return emptyList()
    val shown = installed.filter { it.packageName !in settings.hiddenApps }.byName()
    val hidden = installed.hiddenBy(settings)
    return shown.map { Tile.Launch(LaunchTile(it.label, Destination.App(it.packageName), defaultArtwork)) } + Tile.Setting(
        SettingsPage.Apps.title, if (hidden == 0) "None hidden" else "$hidden hidden", "Choose which apps are here",
        Opening.Page(SettingsPage.Apps), pageKey(SettingsPage.Apps),
    ) + Tile.Setting(
        SettingsPage.TurnOffApps.title, toTurnOff.count { it.isOff }.let { if (it == 0) "None off" else "$it off" }, "Stop apps you don't want",
        Opening.Page(SettingsPage.TurnOffApps), pageKey(SettingsPage.TurnOffApps),
    )
}

/** An App that the TV can do without: turned off, it stays on the TV but can't run. */
data class AppToTurnOff(
    val app: InstalledApp,
    val isOff: Boolean,
    /** Whether it can only be turned off, not removed. */
    val cameWithTv: Boolean,
)

/**
 * The Apps the viewer may want to turn off, by name, those that came with the TV first, as only they can't just be removed. One
 * stays where it is when it's turned off, and so does focus.
 */
internal fun turnOffChoices(apps: List<AppToTurnOff>): List<Tile> =
    apps.sortedWith(compareBy({ !it.cameWithTv }, { it.app.label.lowercase() })).map(Tile::TurnOffChoice)
        .ifEmpty { listOf(Tile.Placeholder("No apps here that the TV can do without")) }

/** Every App on the TV, by name, each shown or hidden. An App stays where it is when that changes, and so does focus. */
internal fun appChoices(installed: List<InstalledApp>, settings: ShellSettings): List<Tile> = installed.byName().map {
    val hidden = it.packageName in settings.hiddenApps
    Tile.AppChoice(
        it, hidden,
        settings.copy(hiddenApps = if (hidden) settings.hiddenApps - it.packageName else settings.hiddenApps + it.packageName),
    )
}

/** Every App's button has its name, so the Heading is about them all rather than the focused one. */
internal fun appsHeading(installed: List<InstalledApp>, settings: ShellSettings): Heading {
    if (installed.isEmpty()) return Heading("Apps", "No Apps found on the TV")
    val hidden = installed.hiddenBy(settings)
    val shown = installed.size - hidden
    return Heading("Apps", (if (shown == 1) "1 app" else "$shown apps") + if (hidden > 0) ", $hidden hidden" else "")
}
