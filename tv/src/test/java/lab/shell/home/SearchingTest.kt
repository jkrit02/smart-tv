package lab.shell.home

import lab.shell.document.MediaServerKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import lab.shell.document.FoundItem
import lab.shell.document.MediaItemId
import lab.shell.screen.LibrarySearch
import lab.shell.screen.Search
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.concurrent.CountDownLatch

class SearchingTest {
    private val jellyfin = FakeServer()
    private val connection = MediaServerConnection(MediaServerKind.Jellyfin, jellyfin.url, "Jellyfin", "u1", "sam", "secret-token")
    private val warnings = mutableListOf<String>()

    private suspend fun Searching.done(): Search = withTimeout(5_000) {
        while (search.value.library == LibrarySearch.Looking) yield()
        search.value
    }

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking { jellyfin.use { block() } }

    @Test
    fun `what was typed is searched for in Jellyfin, as its user`() = test {
        jellyfin.answers["GET /Items"] = { 200 to """{"Items":[{"Id":"f1","Name":"Amélie","Type":"Movie","ProductionYear":2001}]}""" }
        val searching = Searching(this, warnings::add)

        searching.search(" Amélie & co ", connection)
        assertEquals(Search("Amélie & co", LibrarySearch.Looking), searching.search.value)

        assertEquals(Search("Amélie & co", LibrarySearch.Found(listOf(FoundItem(MediaItemId("f1"), "Amélie", "Movie · 2001")))), searching.done())
        val asked = jellyfin.requests.single()
        assertEquals(true, "userId=u1&searchTerm=Am%C3%A9lie+%26+co&" in asked)
    }

    @Test
    fun `a Jellyfin that fails, or answers nonsense, fails the search, and the log names neither the token nor the term`() = test {
        val searching = Searching(this, warnings::add)
        searching.search("private", connection)
        assertEquals(LibrarySearch.Failed, searching.done().library)

        jellyfin.answers["GET /Items"] = { 200 to "<html>private" }
        searching.search("private", connection)
        assertEquals(LibrarySearch.Failed, searching.done().library)

        assertEquals(2, warnings.size)
        warnings.forEach { assertFalse(it, "secret-token" in it || "private" in it) }
    }

    @Test
    fun `without a Jellyfin, or with nothing typed, nothing is asked`() = test {
        val searching = Searching(this, warnings::add)
        searching.search("tube", null)
        assertEquals(Search("tube", LibrarySearch.NotConnected), searching.search.value)
        searching.search("  ", connection)
        assertEquals(Search(), searching.search.value)
        assertEquals(emptyList<String>(), jellyfin.requests)
    }

    @Test
    fun `a slow answer to an earlier search doesn't replace a later one's`() = test {
        val slow = CountDownLatch(1)
        val searching = Searching(this, warnings::add, find = { _, term ->
            if (term == "first") slow.await()
            listOf(FoundItem(MediaItemId(term), term, "Movie"))
        })
        searching.search("first", connection)
        yield()
        searching.search("second", connection)
        searching.done()
        slow.countDown()
        repeat(100) { yield() }

        assertEquals("second", searching.search.value.term)
        assertEquals(LibrarySearch.Found(listOf(FoundItem(MediaItemId("second"), "second", "Movie"))), searching.search.value.library)
    }
}
