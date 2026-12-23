package lab.shell.screen

import lab.shell.document.Destination
import lab.shell.document.FoundItem
import lab.shell.document.LaunchTile
import java.text.Normalizer

/** What the viewer last searched for, or blank for nothing yet, and what their Media Server has of it. */
data class Search(val term: String = "", val library: LibrarySearch = LibrarySearch.NotConnected)

/** What searching the Media Server has come to. The TV's own Apps are searched as the screen is made, so they never wait for it. */
sealed interface LibrarySearch {
    /** There's no Media Server to search. */
    data object NotConnected : LibrarySearch

    data object Looking : LibrarySearch

    data object Failed : LibrarySearch

    data class Found(val items: List<FoundItem>) : LibrarySearch
}

/** The longest term the viewer can type. */
const val MAX_SEARCH_TERM = 60

/**
 * What the Search Section shows: the box to type in, then what was found: Apps first, as they're there at once and so
 * nothing moves when the Media Server answers.
 */
internal fun searchTiles(search: Search, apps: List<InstalledApp>, mediaServerConnected: Boolean): List<Tile> {
    if (search.term.isBlank()) {
        val detail = if (mediaServerConnected) "OK to type the name of a movie, show or app" else "OK to type the name of an app. Connect Jellyfin or Plex in Settings to find movies and shows too"
        return listOf(Tile.SearchBox("", detail))
    }
    val found = appsNamed(search.term, apps).map { Tile.Launch(LaunchTile(it.label, Destination.App(it.packageName))) } +
        (search.library as? LibrarySearch.Found)?.items.orEmpty().map(Tile::Found)
    val count = when (found.size) {
        0 -> "Nothing found"
        1 -> "1 result"
        else -> "${found.size} results"
    }
    val detail = when (search.library) {
        LibrarySearch.Looking -> "Searching for movies and shows"
        LibrarySearch.Failed -> "$count. Your server didn't answer, so only apps were searched"
        LibrarySearch.NotConnected -> "$count. Connect Jellyfin or Plex in Settings to find movies and shows too"
        is LibrarySearch.Found -> "$count. OK to search for something else"
    }
    return listOf(Tile.SearchBox(search.term, detail)) + found
}

/** The [apps] with [term] in their name, those it begins first and then by name. */
private fun appsNamed(term: String, apps: List<InstalledApp>): List<InstalledApp> {
    val wanted = term.forMatching().ifEmpty { return emptyList() }
    return apps.filter { wanted in it.label.forMatching() }
        .sortedWith(compareBy({ !it.label.forMatching().startsWith(wanted) }, { it.label.lowercase() }))
}

/** Only its letters and digits, without case or accents, so "you tube" finds YouTube and "disney" finds Disney+. */
private fun String.forMatching(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).filter(Char::isLetterOrDigit).lowercase()
