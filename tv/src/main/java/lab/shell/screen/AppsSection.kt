package lab.shell.screen

import lab.shell.document.Artwork
import lab.shell.document.Destination
import lab.shell.document.LaunchTile

private fun List<InstalledApp>.byName() = sortedBy { it.label.lowercase() }

private fun List<InstalledApp>.hiddenBy(settings: ShellSettings) = count { it.packageName in settings.hiddenApps }

/**
 * The Apps the viewer hasn't hidden, by name, then the button to show or hide some: it's there even with all of them hidden,
 * so they can always be brought back. Empty with no Apps on the TV. Only Apps that are Launch Tiles have artwork of their
 * own, so here they all have [defaultArtwork].
 */
internal fun appTiles(installed: List<InstalledApp>, settings: ShellSettings, defaultArtwork: Artwork?): List<Tile> {
    if (installed.isEmpty()) return emptyList()
    val shown = installed.filter { it.packageName !in settings.hiddenApps }.byName()
    val hidden = installed.hiddenBy(settings)
    return shown.map { Tile.Launch(LaunchTile(it.label, Destination.App(it.packageName), defaultArtwork)) } + Tile.Setting(
        SettingsPage.Apps.title, if (hidden == 0) "None hidden" else "$hidden hidden", "Choose which apps are here",
        Opening.Page(SettingsPage.Apps), pageKey(SettingsPage.Apps),
    )
}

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
