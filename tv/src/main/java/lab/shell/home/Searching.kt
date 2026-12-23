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
import lab.shell.document.searchMediaServer
import lab.shell.screen.LibrarySearch
import lab.shell.screen.Search
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/**
 * What the viewer searches for. Read as Compose state; every call is made from the thread [scope] runs on. The Media Server is asked
 * with [find], off that thread, and [warn] is told, for the log, when it can't be.
 */
class Searching(
    private val scope: CoroutineScope,
    private val warn: (String) -> Unit,
    private val find: (MediaServerConnection, String) -> List<FoundItem> = ::findInMediaServer,
) {
    private val _search = mutableStateOf(Search())
    private var asking: Job? = null

    val search: State<Search> get() = _search

    /** Searches for [typed], on [server] too if there's one, in place of the search before; blank clears it. */
    fun search(typed: String, server: MediaServerConnection?) {
        asking?.cancel()
        val term = typed.trim()
        if (term.isEmpty() || server == null) {
            _search.value = Search(term)
            return
        }
        _search.value = Search(term, LibrarySearch.Looking)
        asking = scope.launch {
            val library = try {
                LibrarySearch.Found(withContext(Dispatchers.IO) { find(server, term) })
            } catch (e: IOException) {
                warn("Couldn't search ${server.kind.title}: $e")
                LibrarySearch.Failed
            } catch (e: SerializationException) {
                warn("Couldn't read what ${server.kind.title} found: ${e.javaClass.simpleName}")
                LibrarySearch.Failed
            }
            _search.value = Search(term, library)
        }
    }
}

private fun findInMediaServer(server: MediaServerConnection, term: String): List<FoundItem> {
    // Longer than Continue Watching gives it, as searching a large library takes a server a while.
    val settings = server.settings(timeout = 15.seconds)
    return searchMediaServer(settings, AndroidHttpGet(settings.url, settings.timeout), term)
}
