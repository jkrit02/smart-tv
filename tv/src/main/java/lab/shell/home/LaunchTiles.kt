package lab.shell.home

import lab.shell.document.Destination
import lab.shell.document.LaunchTile
import lab.shell.document.TvInputId
import lab.shell.screen.InstalledApp
import lab.shell.screen.key

/** One of the TV's Inputs, by the name the TV gives it, or the viewer gave it in the TV's own settings. */
data class TvInput(val id: TvInputId, val label: String)

/** Everything the TV can have as a Launch Tile: its [inputs] in the TV's order, then its [apps] by name. */
data class OnTheTv(val inputs: List<TvInput>, val apps: List<InstalledApp>) {
    val tiles: List<LaunchTile> = inputs.map { LaunchTile(it.label, Destination.Input(it.id)) } +
        apps.sortedBy { it.label.lowercase() }.map { LaunchTile(it.label, Destination.App(it.packageName)) }

    /** The same with the viewer's own [names] for Inputs, in the same order. */
    fun named(names: Map<TvInputId, String>) = copy(inputs = inputs.map { it.copy(label = names[it.id] ?: it.label) })

    /**
     * The Launch Tiles to show: the [chosen] ones, by [key], in the order they were chosen, without any whose App or
     * Input is gone (it's back if that is); or until the viewer chooses, every Input and the first few Apps.
     */
    fun launchTiles(chosen: List<String>?): List<LaunchTile> {
        if (chosen == null) return tiles.take(inputs.size + APPS_BY_DEFAULT)
        val byKey = tiles.associateBy { it.key }
        return chosen.mapNotNull(byKey::get)
    }

    /**
     * The choice after the viewer adds the tile [key] at the end, or takes it away if it's there. The first change
     * starts from the tiles shown by default.
     */
    fun toggled(chosen: List<String>?, key: String): List<String> {
        val now = chosen ?: launchTiles(null).map { it.key }
        return if (key in now) now - key else now + key
    }

    private companion object {
        const val APPS_BY_DEFAULT = 5
    }
}
