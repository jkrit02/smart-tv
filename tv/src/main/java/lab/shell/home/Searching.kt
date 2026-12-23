package lab.shell.home

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import lab.shell.document.FoundItem
import lab.shell.document.JellyfinSettings
import lab.shell.document.searchJellyfin
import lab.shell.screen.LibrarySearch
import lab.shell.screen.Search
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/**
 * What the viewer searches for. Read as Compose state; every call is made from the thread [scope] runs on. Jellyfin is asked
 * with [find], off that thread, and [warn] is told, for the log, when it can't be.
 */
class Searching(
    private val scope: CoroutineScope,
    private val warn: (String) -> Unit,
    private val find: (JellyfinConnection, String) -> List<FoundItem> = ::findInJellyfin,
) {
    private val _search = mutableStateOf(Search())
    private var asking: Job? = null

    val search: State<Search> get() = _search

    /** Searches for [typed], in [jellyfin] too if there's one, in place of the search before; blank clears it. */
    fun search(typed: String, jellyfin: JellyfinConnection?) {
        asking?.cancel()
        val term = typed.trim()
        if (term.isEmpty() || jellyfin == null) {
            _search.value = Search(term)
            return
        }
        _search.value = Search(term, LibrarySearch.Looking)
        asking = scope.launch {
            val library = try {
                LibrarySearch.Found(withContext(Dispatchers.IO) { find(jellyfin, term) })
            } catch (e: IOException) {
                warn("Couldn't search Jellyfin: $e")
                LibrarySearch.Failed
            } catch (e: SerializationException) {
                warn("Couldn't read what Jellyfin found: ${e.javaClass.simpleName}")
                LibrarySearch.Failed
            }
            _search.value = Search(term, library)
        }
    }
}

private fun findInJellyfin(jellyfin: JellyfinConnection, term: String): List<FoundItem> {
    // Longer than Continue Watching gives it, as searching a large library takes Jellyfin a while.
    val settings = JellyfinSettings(jellyfin.url, token = jellyfin.token, userId = jellyfin.userId, timeout = 15.seconds)
    return searchJellyfin(settings, AndroidHttpGet(settings.url, settings.timeout), term)
}
