package lab.shell.home

import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Connecting a Jellyfin on Settings' page for it: the servers found on the network, and signing in to one with [signIn].
 * Read as Compose state; every call is made from the thread [scope] runs on. [onConnected] is given the connection.
 */
class JellyfinSetup(
    private val scope: CoroutineScope,
    private val signIn: JellyfinSignIn,
    private val onConnected: (JellyfinConnection) -> Unit,
    private val discover: () -> List<JellyfinServer> = { discoverJellyfin() },
) {
    private val _servers = mutableStateOf<List<JellyfinServer>?>(null)
    private val _state = mutableStateOf<SignIn?>(null)
    private var looking: Job? = null
    private var signingIn: Job? = null

    /** The servers found, or null while they're being looked for. */
    val servers: State<List<JellyfinServer>?> get() = _servers

    /** How signing in is going, or null while there's no server chosen. */
    val state: State<SignIn?> get() = _state

    /** Looks for servers, giving up any signing in: as the page opens, and to choose again. */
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
        signingIn?.cancel()
        _state.value = SignIn.Reaching
        signingIn = scope.launch {
            signIn.signIn(addresses).collect {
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
