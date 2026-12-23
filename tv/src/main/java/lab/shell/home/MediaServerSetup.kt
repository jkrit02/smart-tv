package lab.shell.home

import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Connecting a Media Server on Settings' page for it: the Jellyfin servers found on the network, signing in to one with
 * [jellyfin], and signing in to Plex with [plex].
 * Read as Compose state; every call is made from the thread [scope] runs on. [onConnected] is given the connection.
 */
class MediaServerSetup(
    private val scope: CoroutineScope,
    private val jellyfin: JellyfinSignIn,
    private val plex: PlexSignIn,
    private val onConnected: (MediaServerConnection) -> Unit,
    private val discover: () -> List<JellyfinServer> = { discoverJellyfin() },
) {
    private val _servers = mutableStateOf<List<JellyfinServer>?>(null)
    private val _state = mutableStateOf<SignIn?>(null)
    private var looking: Job? = null
    private var signingIn: Job? = null

    /** The Jellyfin servers found, or null while they're being looked for. */
    val servers: State<List<JellyfinServer>?> get() = _servers

    /** How signing in is going, or null while nothing has been chosen. */
    val state: State<SignIn?> get() = _state

    /** Looks for Jellyfin servers, giving up any signing in: as the page opens, and to choose again. */
    fun look() {
        close()
        _servers.value = null
        looking = scope.launch {
            _servers.value = withContext(Dispatchers.IO) {
                try {
                    discover()
                } catch (e: IOException) {
                    // No network, most likely: the viewer can still type an address.
                    Log.w("Shell", "Couldn't look for Jellyfin: $e")
                    emptyList()
                }
            }
        }
    }

    /** Signs in to the Jellyfin at [address], as found or as the viewer typed it. */
    fun connect(address: String) {
        val addresses = jellyfinAddresses(address).ifEmpty { return }
        follow(jellyfin.signIn(addresses))
    }

    /** Signs in to Plex. */
    fun signInToPlex() = follow(plex.signIn())

    /** Connects to [server], chosen from those Plex has for the viewer. */
    fun connect(server: PlexServer) = follow(plex.connect(server))

    private fun follow(states: Flow<SignIn>) {
        signingIn?.cancel()
        _state.value = SignIn.Reaching
        signingIn = scope.launch {
            states.collect {
                _state.value = it
                if (it is SignIn.Connected) onConnected(it.connection)
            }
        }
    }

    /** Stops whatever is going on: as the page is left. */
    fun close() {
        looking?.cancel()
        signingIn?.cancel()
        _state.value = null
    }
}
