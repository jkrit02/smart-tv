package lab.shell.home

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import lab.shell.document.MediaServerKind
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * A Plex Media Server that [userName] may use, by their [token] for it. [addresses] are where it may be reached, best first:
 * which of them work depends on the network the TV is on.
 */
data class PlexServer(val id: String, val name: String, val userName: String, val token: String, val addresses: List<String>) {
    /** Leaves the token out, so it can't end up in a log. */
    override fun toString() = "PlexServer($id, $name, $addresses)"
}

/**
 * Signs in to Plex as its own TV apps do, so nobody types a password with a remote: the Shell shows a code, which the viewer
 * enters at plex.tv/link on another device. Plex then says which servers they may use, and the Shell talks to the one it's
 * connected to directly. [device] names this TV among the devices of their Plex account, and [deviceId] tells it from others.
 */
class PlexSignIn(
    private val device: String,
    private val deviceId: String,
    private val version: String,
    private val plexTv: String = "https://plex.tv",
    private val pollInterval: Duration = 2.seconds,
    private val timeout: Duration = 5.seconds,
) {
    /** Signs in, until there's a server connected or to be chosen, or it fails; cancelled, it's given up. */
    fun signIn(): Flow<SignIn> = states {
        emit(SignIn.Reaching)
        val account = approvedToken()
        emit(SignIn.Reaching)
        val servers = servers(account)
        when (servers.size) {
            0 -> emit(SignIn.Failed("Your Plex account has no server"))
            1 -> emit(connected(servers.single()))
            else -> emit(SignIn.ChoosePlexServer(servers))
        }
    }

    /** Connects to [server], one of those there were to choose from. */
    fun connect(server: PlexServer): Flow<SignIn> = states {
        emit(SignIn.Reaching)
        emit(connected(server))
    }

    private fun states(block: suspend FlowCollector<SignIn>.() -> Unit): Flow<SignIn> = flow {
        try {
            block()
        } catch (e: HttpStatusException) {
            emit(SignIn.Failed("Plex answered with an error (${e.status})"))
        } catch (e: IOException) {
            emit(SignIn.Failed("Couldn't reach plex.tv"))
        } catch (e: IllegalArgumentException) {
            // kotlinx.serialization's SerializationException is one.
            emit(SignIn.Failed("Plex's answer couldn't be read"))
        }
    }.flowOn(Dispatchers.IO)

    /** The token of whoever enters the code this shows. */
    private suspend fun FlowCollector<SignIn>.approvedToken(): String {
        var pin = newPin()
        emit(SignIn.ApproveAtPlex(pin.code))
        while (currentCoroutineContext().isActive) {
            delay(pollInterval)
            val token = try {
                ask<Pin>("$plexTv/api/v2/pins/${pin.id}").authToken
            } catch (e: HttpStatusException) {
                when {
                    // Plex forgets a code after some minutes: the viewer gets another.
                    e.status == 404 || e.status == 410 -> {
                        pin = newPin()
                        emit(SignIn.ApproveAtPlex(pin.code))
                    }
                    // Plex is busy, or wants to be asked less.
                    e.status == 429 || e.status >= 500 -> Unit
                    else -> throw e
                }
                null
            } catch (e: IOException) {
                // A moment's loss of the network doesn't end it.
                null
            }
            if (!token.isNullOrEmpty()) return token
        }
        throw IOException("Given up")
    }

    // Not asked to be "strong", which makes a code far too long to type.
    private fun newPin(): Pin = ask("$plexTv/api/v2/pins", body = "")

    /** The servers the user of the token [account] may use, their own first. */
    private fun servers(account: String): List<PlexServer> {
        val user = ask<User>("$plexTv/api/v2/user", token = account)
        return ask<List<Resource>>("$plexTv/api/v2/resources?includeHttps=1&includeRelay=1", token = account)
            .filter { "server" in it.provides.split(',') && it.accessToken != null }
            .sortedByDescending { it.owned }
            .map { PlexServer(it.id, it.name, user.username.ifEmpty { user.title }, it.accessToken.orEmpty(), it.addresses()) }
    }

    /**
     * [server] at the best of its addresses that it answers at. They're all tried at once, as some never answer, such as a
     * container's own; and none is sent the token before the server there has said it's the right one.
     */
    private suspend fun connected(server: PlexServer): SignIn = coroutineScope {
        val answers = server.addresses.map { address -> async { address.takeIf { idAt(it) == server.id } } }.awaitAll()
        val address = answers.firstNotNullOfOrNull { it } ?: return@coroutineScope SignIn.Failed("${server.name} can't be reached from this TV")
        SignIn.Connected(
            MediaServerConnection(MediaServerKind.Plex, address, server.name, userId = "", server.userName, server.token, serverId = server.id),
        )
    }

    /** What the Plex Media Server at [address] calls itself, or null if none answers there. */
    private fun idAt(address: String): String? = try {
        ask<Identity>("$address/identity").container.id
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private inline fun <reified T> ask(url: String, token: String? = null, body: String? = null): T {
        val headers = headers + listOfNotNull(token?.let { "X-Plex-Token" to it })
        return PlexSignInJson.decodeFromString(httpRequest(url, timeout, headers, body, bodyType = "application/x-www-form-urlencoded").decodeToString())
    }

    /** Who's asking, as Plex wants it said. */
    private val headers = listOf(
        "Accept" to "application/json",
        "X-Plex-Product" to "Shell for TV",
        "X-Plex-Version" to version.forHeader(),
        "X-Plex-Client-Identifier" to deviceId.forHeader(),
        "X-Plex-Platform" to "Android",
        "X-Plex-Device" to device.forHeader(),
        "X-Plex-Device-Name" to device.forHeader(),
    )
}

private val PlexSignInJson = Json { ignoreUnknownKeys = true; isLenient = true }

@Serializable
private data class Pin(val id: String, val code: String, val authToken: String? = null)

@Serializable
private data class User(val username: String = "", val title: String = "")

/** One of the servers and Apps of a Plex account. */
@Serializable
private data class Resource(
    val name: String = "Plex",
    @SerialName("clientIdentifier") val id: String,
    /** What it is, e.g. `server` or `client,player`. */
    val provides: String = "",
    val owned: Boolean = false,
    val accessToken: String? = null,
    val httpsRequired: Boolean = false,
    /** Whether it's on the internet connection the TV is on, so its local addresses may be the TV's network's. */
    val publicAddressMatches: Boolean = false,
    val connections: List<Connection> = emptyList(),
) {
    /**
     * Where it may be reached, best first: on the home network, over the internet, and through Plex's slow relay. The
     * encrypted address comes before the plain one, which is only for the home network: some routers block the name the
     * encrypted one goes by.
     */
    fun addresses(): List<String> {
        val (relayed, direct) = connections.partition { it.relay }
        val (local, remote) = direct.partition { it.local }
        val home = if (owned || publicAddressMatches) local else emptyList()
        val plain = if (httpsRequired) emptyList() else home.filter { ':' !in it.address }.map { "http://${it.address}:${it.port}" }
        return (home.map { it.uri } + plain + (remote + relayed).map { it.uri }.filter { it.startsWith("https://") }).map { it.trimEnd('/') }.distinct()
    }
}

@Serializable
private data class Connection(val address: String = "", val port: Int = 32400, val uri: String, val local: Boolean = false, val relay: Boolean = false)

@Serializable
private data class Identity(@SerialName("MediaContainer") val container: Container) {
    @Serializable
    data class Container(@SerialName("machineIdentifier") val id: String = "")
}
