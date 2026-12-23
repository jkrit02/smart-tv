package lab.shell.home

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URLEncoder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** A Jellyfin server found on the home network. */
data class JellyfinServer(val url: String, val name: String)

/** The Jellyfin servers that answer on the home network within [within], each once, by Jellyfin's own discovery. */
internal fun discoverJellyfin(
    within: Duration = 3.seconds,
    to: InetAddress = InetAddress.getByName("255.255.255.255"),
    port: Int = 7359,
): List<JellyfinServer> = DatagramSocket().use { socket ->
    val servers = LinkedHashMap<String, JellyfinServer>()
    val question = "Who is JellyfinServer?".toByteArray()
    socket.broadcast = true
    socket.send(DatagramPacket(question, question.size, to, port))
    val started = TimeSource.Monotonic.markNow()
    val answer = DatagramPacket(ByteArray(4096), 4096)
    while (true) {
        val left = (within - started.elapsedNow()).inWholeMilliseconds.toInt()
        if (left <= 0) break
        socket.soTimeout = left
        try {
            socket.receive(answer)
        } catch (e: SocketTimeoutException) {
            break
        }
        // Whatever isn't Jellyfin's answer is skipped.
        val found = runCatching { SignInJson.decodeFromString<Discovered>(String(answer.data, 0, answer.length)) }.getOrNull() ?: continue
        servers[found.id] = JellyfinServer(found.address.trimEnd('/'), found.name)
    }
    servers.values.toList()
}

/**
 * The addresses to try for a Jellyfin the viewer typed as [typed]: as typed, if it says http or https, and otherwise at
 * Jellyfin's usual port and then the web's.
 */
internal fun jellyfinAddresses(typed: String): List<String> {
    val address = typed.trim().trimEnd('/')
    return when {
        address.isEmpty() -> emptyList()
        address.startsWith("http://", ignoreCase = true) || address.startsWith("https://", ignoreCase = true) -> listOf(address)
        Regex(".*:\\d+(/.*)?").matches(address) -> listOf("http://$address", "https://$address")
        else -> listOf("http://$address:8096", "https://$address", "http://$address")
    }
}

/** How signing in to a Jellyfin is going. */
sealed interface SignIn {
    /** Reaching the server. */
    data object Reaching : SignIn

    /** The viewer is to enter [code] under Quick Connect in Jellyfin, signed in to [server] on another device. */
    data class Approve(val server: String, val code: String) : SignIn

    data class Connected(val connection: JellyfinConnection) : SignIn

    /** [reason] is a few words for the viewer. */
    data class Failed(val reason: String) : SignIn
}

/**
 * Signs in to Jellyfin with its Quick Connect, so nobody types a password with a remote: the Shell shows a code, which
 * the viewer approves in Jellyfin on a device they're signed in on. [device] names this TV in Jellyfin's Dashboard, and
 * [deviceId] tells it from others.
 */
class JellyfinSignIn(
    private val device: String,
    private val deviceId: String,
    private val version: String,
    private val pollInterval: Duration = 3.seconds,
    private val timeout: Duration = 5.seconds,
) {
    /** Signs in to the first of [addresses] that's a Jellyfin, until it's connected or fails; cancelled, it's given up. */
    fun signIn(addresses: List<String>): Flow<SignIn> = flow {
        emit(SignIn.Reaching)
        val (url, server) = addresses.firstNotNullOfOrNull { url -> publicInfo(url)?.let { url to it } }
            ?: return@flow emit(SignIn.Failed("There's no Jellyfin at that address"))
        try {
            var started = initiate(url)
            emit(SignIn.Approve(server.name, started.code))
            while (currentCoroutineContext().isActive) {
                delay(pollInterval)
                val state = try {
                    ask<QuickConnect>("$url/QuickConnect/Connect?secret=${URLEncoder.encode(started.secret, "UTF-8")}")
                } catch (e: HttpStatusException) {
                    // Jellyfin forgets a code after some minutes: the viewer gets another.
                    if (e.status != 404) throw e
                    started = initiate(url)
                    emit(SignIn.Approve(server.name, started.code))
                    continue
                } catch (e: IOException) {
                    // A moment's loss of the network doesn't end it.
                    continue
                }
                if (!state.authenticated) continue
                val secret = JsonObject(mapOf("Secret" to JsonPrimitive(started.secret))).toString()
                val signedIn = ask<SignedIn>("$url/Users/AuthenticateWithQuickConnect", body = secret)
                return@flow emit(SignIn.Connected(JellyfinConnection(url, server.name, signedIn.user.id, signedIn.user.name, signedIn.accessToken)))
            }
        } catch (e: HttpStatusException) {
            emit(SignIn.Failed(if (e.status == 401) "Quick Connect is off: turn it on in Jellyfin's Dashboard" else "Jellyfin answered with an error (${e.status})"))
        } catch (e: IOException) {
            emit(SignIn.Failed("Jellyfin stopped answering"))
        } catch (e: IllegalArgumentException) {
            // kotlinx.serialization's SerializationException is one.
            emit(SignIn.Failed("Jellyfin's answer couldn't be read"))
        }
    }.flowOn(Dispatchers.IO)

    /** What the server at [url] says of itself, or null if it isn't a Jellyfin that answers. */
    private fun publicInfo(url: String): PublicInfo? = try {
        ask<PublicInfo>("$url/System/Info/Public").takeIf { it.id.isNotEmpty() }
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private fun initiate(url: String): QuickConnect = try {
        ask("$url/QuickConnect/Initiate", body = "")
    } catch (e: HttpStatusException) {
        // Before 10.9 it was a GET.
        if (e.status != 405) throw e
        ask("$url/QuickConnect/Initiate")
    }

    private inline fun <reified T> ask(url: String, body: String? = null): T =
        SignInJson.decodeFromString(httpRequest(url, timeout, listOf("Authorization" to authorization), body).decodeToString())

    /** Who's asking, as Jellyfin wants it said before there's a token. Quotes and all but ASCII can't be in a header. */
    private val authorization = listOf("Client" to "Shell for TV", "Device" to device, "DeviceId" to deviceId, "Version" to version)
        .joinToString(", ", prefix = "MediaBrowser ") { (name, value) -> "$name=\"${value.filter { it in ' '..'~' && it != '"' }}\"" }
}

private val SignInJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class Discovered(@SerialName("Address") val address: String, @SerialName("Id") val id: String, @SerialName("Name") val name: String)

@Serializable
private data class PublicInfo(@SerialName("Id") val id: String = "", @SerialName("ServerName") val name: String = "Jellyfin")

@Serializable
private data class QuickConnect(
    @SerialName("Secret") val secret: String,
    @SerialName("Code") val code: String,
    @SerialName("Authenticated") val authenticated: Boolean = false,
)

@Serializable
private data class SignedIn(@SerialName("AccessToken") val accessToken: String, @SerialName("User") val user: User) {
    @Serializable
    data class User(@SerialName("Id") val id: String, @SerialName("Name") val name: String)
}
