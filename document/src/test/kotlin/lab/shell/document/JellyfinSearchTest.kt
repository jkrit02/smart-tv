package lab.shell.document

import kotlin.test.Test
import kotlin.test.assertEquals

class JellyfinSearchTest {
    @Test
    fun `it asks for films and series by title with the user's token, and says what each is`() {
        lateinit var asked: String
        val http = HttpGet { pathAndQuery, headers ->
            asked = pathAndQuery
            assertEquals("""MediaBrowser Token="t"""", headers.toMap()["Authorization"])
            """{"Items":[
                {"Id":"a","Name":"Severance","Type":"Series","ProductionYear":2022,"Status":"Continuing"},
                {"Id":"b","Name":"The Severed Sun","Type":"Movie"}
            ]}""".toByteArray()
        }

        val found = searchMediaServer(MediaServerSettings(MediaServerKind.Jellyfin, "http://jellyfin", token = "t", userId = "u"), http, "sever ed&x")

        assertEquals(
            listOf(FoundItem(MediaItemId("a"), "Severance", "Show · 2022", show = MediaItemId("a")), FoundItem(MediaItemId("b"), "The Severed Sun", "Movie")),
            found,
        )
        val query = asked.substringAfter("/Items?").split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
        assertEquals(listOf("u", "sever+ed%26x", "true", "Movie,Series"), listOf("userId", "searchTerm", "recursive", "includeItemTypes").map(query::get))
    }
}
