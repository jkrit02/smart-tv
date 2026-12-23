package lab.shell.tv

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The artwork images the Shell keeps loaded, by link. Images here are stand-in strings. */
class ArtworkCacheTest {

    @Test
    fun `keeping links returns while their images are still loading, so the next home document never waits on artwork`() = runBlocking {
        val answer = CompletableDeferred<String?>()
        val cache = ArtworkCache(CoroutineScope(coroutineContext)) { answer.await() }

        cache.keep(setOf("/artwork/aaaa/tile.png"))
        yield()

        assertNull(cache["/artwork/aaaa/tile.png"])
        answer.complete("PlayStation tile")
        yield()
        assertEquals("PlayStation tile", cache["/artwork/aaaa/tile.png"])
    }

    @Test
    fun `an image still loading isn't loaded again when its link is kept again`() = runBlocking {
        val answer = CompletableDeferred<String?>()
        val loads = mutableListOf<String>()
        val cache = ArtworkCache(CoroutineScope(coroutineContext)) { link -> loads += link; answer.await() }

        cache.keep(setOf("/artwork/aaaa/tile.png"))
        yield()
        cache.keep(setOf("/artwork/aaaa/tile.png"))
        answer.complete("PlayStation tile")
        yield()
        cache.keep(setOf("/artwork/aaaa/tile.png"))
        yield()

        assertEquals(listOf("/artwork/aaaa/tile.png"), loads)
    }

    @Test
    fun `an image that failed to load is tried again the next time its link is kept`() = runBlocking {
        val answers = ArrayDeque(listOf(null, "PlayStation tile"))
        val cache = ArtworkCache(CoroutineScope(coroutineContext)) { answers.removeFirst() }

        cache.keep(setOf("/artwork/aaaa/tile.png"))
        yield()
        assertNull(cache["/artwork/aaaa/tile.png"])
        cache.keep(setOf("/artwork/aaaa/tile.png"))
        yield()

        assertEquals("PlayStation tile", cache["/artwork/aaaa/tile.png"])
    }

    @Test
    fun `an image no longer linked is forgotten`() = runBlocking {
        val cache = ArtworkCache(CoroutineScope(coroutineContext)) { link -> "image at $link" }
        cache.keep(setOf("/artwork/aaaa/tile.png", "/artwork/bbbb/tile.png"))
        yield()

        cache.keep(setOf("/artwork/bbbb/tile.png"))

        assertNull(cache["/artwork/aaaa/tile.png"])
        assertEquals("image at /artwork/bbbb/tile.png", cache["/artwork/bbbb/tile.png"])
    }
}
