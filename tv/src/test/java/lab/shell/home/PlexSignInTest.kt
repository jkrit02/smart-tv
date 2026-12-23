package lab.shell.home

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import lab.shell.document.MediaServerKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Connecting the TV to a Plex Media Server, with a code entered at plex.tv/link. */
class PlexSignInTest {
    private val plexTv = FakeServer()
    private val server = FakeServer()
    private val signIn = PlexSignIn("Bedroom \"TV\" é", "id-1", "0.11.0", plexTv.url, pollInterval = 5.milliseconds, timeout = 2.seconds)
    private var pins = 0

    init {
        plexTv.answers["POST /api/v2/pins"] = { 201 to """{"id":${++pins},"code":"AB$pins","product":"Shell for TV","expiresIn":900,"authToken":null}""" }
        plexTv.answers["GET /api/v2/pins/1"] = { 200 to """{"id":1,"code":"AB1","authToken":"account"}""" }
        plexTv.answers["GET /api/v2/user"] = { 200 to """{"id":5,"username":"sam","title":"Sam","email":"private"}""" }
        plexTv.answers["GET /api/v2/resources"] = { 200 to "[${tv()},${resource("m1", "Media")}]" }
        server.answers["GET /identity"] = { 200 to """{"MediaContainer":{"size":0,"machineIdentifier":"m1","version":"1.42"}}""" }
    }

    @After
    fun stop() {
        plexTv.close()
        server.close()
    }

    private fun tv() = """{"name":"Phone","clientIdentifier":"p1","provides":"client,player","accessToken":null,"connections":[]}"""

    private fun connection(url: String, local: Boolean = true, relay: Boolean = false): String {
        val (address, port) = url.substringAfter("://").split(':')
        return """{"protocol":"https","address":"$address","port":$port,"uri":"$url","local":$local,"relay":$relay,"IPv6":false}"""
    }

    private fun resource(id: String, name: String, owned: Boolean = true, connections: String = "${connection("https://127.0.0.1:1")},${connection(server.url)}") =
        """{"name":"$name","product":"Plex Media Server","clientIdentifier":"$id","provides":"server","owned":$owned,"accessToken":"for-$id","connections":[$connections]}"""

    private val media get() = MediaServerConnection(MediaServerKind.Plex, server.url, "Media", "", "sam", "for-m1", serverId = "m1")

    @Test
    fun `once the code is entered the TV is connected to the account's one server, where it answers`() = runBlocking {
        plexTv.answers["GET /api/v2/pins/1"] = {
            val asked = plexTv.requests.count { request -> "/pins/1" in request }
            200 to """{"id":1,"code":"AB1","authToken":${if (asked >= 3) "\"account\"" else "null"}}"""
        }

        assertEquals(listOf(SignIn.Reaching, SignIn.ApproveAtPlex("AB1"), SignIn.Reaching, SignIn.Connected(media)), signIn.signIn().toList())
    }

    @Test
    fun `it says who's asking, in what can be in a header, and asks for a code short enough to type`() = runBlocking {
        lateinit var asked: FakeRequest
        plexTv.answers["POST /api/v2/pins"] = { asked = it; 500 to "" }

        assertEquals(SignIn.Failed("Plex answered with an error (500)"), signIn.signIn().toList().last())
        assertEquals(listOf("Bedroom TV ", "id-1", "0.11.0"), listOf("x-plex-device", "x-plex-client-identifier", "x-plex-version").map(asked.headers::get))
        assertEquals("" to "", asked.query to asked.body)
    }

    @Test
    fun `a code Plex has forgotten is replaced by another, and a busy Plex is asked again`() = runBlocking {
        var busy = true
        plexTv.answers["GET /api/v2/pins/1"] = { if (busy) 429.also { busy = false } to "" else 404 to "" }

        assertEquals(SignIn.ApproveAtPlex("AB2"), signIn.signIn().first { it is SignIn.ApproveAtPlex && it.code != "AB1" })
    }

    @Test
    fun `with several servers the viewer chooses, their own first`() = runBlocking {
        plexTv.answers["GET /api/v2/resources"] = { 200 to "[${resource("m2", "Friend's", owned = false)},${resource("m1", "Media")}]" }

        val choice = signIn.signIn().toList().last() as SignIn.ChoosePlexServer

        assertEquals(listOf("Media", "Friend's"), choice.servers.map { it.name })
        assertEquals(listOf(SignIn.Reaching, SignIn.Connected(media)), signIn.connect(choice.servers.first()).toList())
    }

    @Test
    fun `another server at the address isn't taken for it, and is sent no token`() = runBlocking {
        lateinit var headers: Map<String, String>
        server.answers["GET /identity"] = { headers = it.headers; 200 to """{"MediaContainer":{"machineIdentifier":"other"}}""" }

        assertEquals(SignIn.Failed("Media can't be reached from this TV"), signIn.signIn().toList().last())
        assertNull(headers["x-plex-token"])
    }

    @Test
    fun `an account with no server says so`() = runBlocking {
        plexTv.answers["GET /api/v2/resources"] = { 200 to "[${tv()}]" }

        assertEquals(SignIn.Failed("Your Plex account has no server"), signIn.signIn().toList().last())
    }

    @Test
    fun `the home network comes first, then the internet and the relay, which are only used encrypted`() = runBlocking {
        val connections = listOf(
            connection("https://relay.plex.direct:443", local = false, relay = true), connection("http://203.0.113.9:32400", local = false),
            connection("https://203-0-113-9.x.plex.direct:32400", local = false),
            """{"address":"192.168.1.5","port":32400,"uri":"https://192-168-1-5.x.plex.direct:32400","local":true,"relay":false}""",
        ).joinToString()
        plexTv.answers["GET /api/v2/resources"] = { 200 to "[${resource("m1", "Mine", connections = connections)},${resource("m2", "Theirs", owned = false, connections = connections)}]" }

        val (mine, theirs) = (signIn.signIn().toList().last() as SignIn.ChoosePlexServer).servers

        val away = listOf("https://203-0-113-9.x.plex.direct:32400", "https://relay.plex.direct:443")
        assertEquals(listOf("https://192-168-1-5.x.plex.direct:32400", "http://192.168.1.5:32400") + away, mine.addresses)
        assertEquals(away, theirs.addresses)
        assertFalse("for-m1" in mine.toString())
    }
}
