package lab.shell.home

import lab.shell.document.MediaServerKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import lab.shell.tv.InMemoryPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Connecting the TV to a Jellyfin: finding it, and signing in with Quick Connect. */
class JellyfinSignInTest {
    private val jellyfin = FakeServer()
    private val signIn = JellyfinSignIn("Bedroom \"TV\" é", "id-1", "0.6.0", pollInterval = 5.milliseconds, timeout = 2.seconds)
    private var approved = false
    private var codes = 0

    init {
        jellyfin.answers["GET /System/Info/Public"] = { 200 to """{"Id":"abc","ServerName":"Media","Version":"10.11.0"}""" }
        jellyfin.answers["POST /QuickConnect/Initiate"] = { 200 to """{"Authenticated":false,"Secret":"s ${++codes}","Code":"12345$codes"}""" }
        jellyfin.answers["GET /QuickConnect/Connect"] = { 200 to """{"Authenticated":$approved,"Secret":"s","Code":"123451"}""" }
        jellyfin.answers["POST /Users/AuthenticateWithQuickConnect"] = {
            if (it.body == """{"Secret":"s 1"}""") 200 to """{"User":{"Id":"u1","Name":"sam"},"AccessToken":"t0ken","ServerId":"abc"}""" else 400 to ""
        }
    }

    @After
    fun stop() = jellyfin.close()

    @Test
    fun `once the code is approved the TV is connected as whoever approved it`() = runBlocking {
        jellyfin.answers["GET /QuickConnect/Connect"] = {
            assertEquals("secret=s+1", it.query)
            // Approved at the third time of asking.
            val asked = jellyfin.requests.count { request -> "/QuickConnect/Connect" in request }
            200 to """{"Authenticated":${asked >= 3},"Secret":"s","Code":"123451"}"""
        }

        val states = signIn.signIn(listOf(jellyfin.url)).toList()

        assertEquals(
            listOf(SignIn.Reaching, SignIn.Approve("Media", "123451"), SignIn.Connected(MediaServerConnection(MediaServerKind.Jellyfin, jellyfin.url, "Media", "u1", "sam", "t0ken"))),
            states,
        )
    }

    @Test
    fun `it says who's asking, in what can be in a header`() = runBlocking {
        var said = ""
        jellyfin.answers["POST /QuickConnect/Initiate"] = { said = it.headers.getValue("authorization"); 401 to "" }

        signIn.signIn(listOf(jellyfin.url)).toList()

        assertEquals("""MediaBrowser Client="Shell for TV", Device="Bedroom TV ", DeviceId="id-1", Version="0.6.0"""", said)
    }

    @Test
    fun `an address with no Jellyfin is passed over for the next`() = runBlocking {
        val states = signIn.signIn(listOf("http://127.0.0.1:1", "not an address", jellyfin.url)).first { it is SignIn.Approve }

        assertEquals(SignIn.Approve("Media", "123451"), states)
    }

    @Test
    fun `with no Jellyfin at any address it fails, saying so`() = runBlocking {
        assertEquals(
            listOf(SignIn.Reaching, SignIn.Failed("There's no Jellyfin at that address")),
            signIn.signIn(listOf("http://127.0.0.1:1")).toList(),
        )
    }

    @Test
    fun `with Quick Connect off it fails, saying where to turn it on`() = runBlocking {
        jellyfin.answers["POST /QuickConnect/Initiate"] = { 401 to "" }

        assertEquals(SignIn.Failed("Quick Connect is off: turn it on in Jellyfin's Dashboard"), signIn.signIn(listOf(jellyfin.url)).toList().last())
    }

    @Test
    fun `a code Jellyfin has forgotten is replaced by another`() = runBlocking {
        jellyfin.answers["GET /QuickConnect/Connect"] = { 404 to "" }

        val second = signIn.signIn(listOf(jellyfin.url)).first { it is SignIn.Approve && it.code != "123451" }

        assertEquals(SignIn.Approve("Media", "123452"), second)
    }

    @Test
    fun `a typed address is tried at Jellyfin's own port, unless it says one or how it's reached`() {
        assertEquals(listOf("http://192.168.1.5:8096", "https://192.168.1.5", "http://192.168.1.5"), jellyfinAddresses(" 192.168.1.5 "))
        assertEquals(listOf("http://media.local:80", "https://media.local:80"), jellyfinAddresses("media.local:80"))
        assertEquals(listOf("https://jellyfin.example.com/media"), jellyfinAddresses("https://jellyfin.example.com/media/"))
        assertEquals(emptyList<String>(), jellyfinAddresses("  "))
    }

    @Test
    fun `servers that answer Jellyfin's discovery are found, each once, whatever else answers`() {
        DatagramSocket(0, InetAddress.getLoopbackAddress()).use { socket ->
            thread {
                val question = DatagramPacket(ByteArray(100), 100).also(socket::receive)
                assertEquals("Who is JellyfinServer?", String(question.data, 0, question.length))
                val media = """{"Address":"http://192.168.1.5:8096/","Id":"abc","Name":"Media"}"""
                for (answer in listOf("hello", media, media)) {
                    socket.send(DatagramPacket(answer.toByteArray(), answer.toByteArray().size, question.socketAddress))
                }
            }

            val found = discoverJellyfin(within = 500.milliseconds, to = InetAddress.getLoopbackAddress(), port = socket.localPort)

            assertEquals(listOf(JellyfinServer("http://192.168.1.5:8096", "Media")), found)
        }
    }

    @Test
    fun `the connection is kept on the TV until it's disconnected, which forgets its token`() {
        val prefs = InMemoryPreferences()
        val connection = MediaServerConnection(MediaServerKind.Jellyfin, "http://192.168.1.5:8096", "Media", "u1", "sam", "t0ken")
        MediaServerConnectionStore(prefs).save(connection)
        assertEquals(connection, MediaServerConnectionStore(prefs).load())

        MediaServerConnectionStore(prefs).save(null)

        assertNull(MediaServerConnectionStore(prefs).load())
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun `a connection to Plex is kept too, and one kept before there was Plex is still to Jellyfin`() {
        val plex = MediaServerConnection(MediaServerKind.Plex, "https://plex", "Media", "", "sam", "t0ken", serverId = "m1")
        val prefs = InMemoryPreferences()
        MediaServerConnectionStore(prefs).save(plex)
        assertEquals(plex, MediaServerConnectionStore(prefs).load())

        prefs.edit().clear().putString("url", "http://media").putString("server-name", "Media").putString("user-id", "u1")
            .putString("user-name", "sam").putString("token", "t0ken").apply()
        assertEquals(MediaServerConnection(MediaServerKind.Jellyfin, "http://media", "Media", "u1", "sam", "t0ken"), MediaServerConnectionStore(prefs).load())
    }

    @Test
    fun `a connection's token isn't in its description, which may be logged`() {
        assertFalse("t0ken" in MediaServerConnection(MediaServerKind.Jellyfin, "http://192.168.1.5:8096", "Media", "u1", "sam", "t0ken").toString())
    }
}
