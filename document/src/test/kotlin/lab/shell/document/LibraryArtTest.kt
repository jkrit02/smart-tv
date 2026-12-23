package lab.shell.document

import lab.shell.document.FakeJellyfin.Companion.movie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The pictures the Screensaver shows from Jellyfin. */
class LibraryArtTest {
    private val jellyfin = FakeJellyfin()
    private val warnings = mutableListOf<String>()
    private val art = LibraryArt(MediaServerSettings(MediaServerKind.Jellyfin, "http://192.168.1.5:8096", FakeJellyfin.TOKEN, FakeJellyfin.USER_ID), jellyfin) { warnings += it }

    private fun film(id: String, name: String, image: String? = "image of $name"): String {
        if (image != null) jellyfin.images["$id/Backdrop"] = image
        return movie(id, name, runTimeMinutes = 100, watchedMinutes = 0, backdrop = true)
    }

    private fun next() = art.next()?.let { it.title to it.bytes.decodeToString() }

    @Test
    fun `it gives one film after another, and asks for the library again only once it has given them all`() {
        jellyfin.pictured = listOf(film("1", "Interstellar"), film("2", "Arrival"))

        assertEquals(listOf("Interstellar" to "image of Interstellar", "Arrival" to "image of Arrival"), listOf(next(), next()))
        assertEquals(1, jellyfin.picturedRequests)
        assertEquals("Interstellar", next()?.first)
        assertEquals(2, jellyfin.picturedRequests)
    }

    @Test
    fun `a film whose image can't be fetched is passed over`() {
        jellyfin.pictured = listOf(film("1", "Interstellar", image = null), film("2", "Arrival"))

        assertEquals("Arrival", next()?.first)
        assertEquals(1, warnings.size)
    }

    @Test
    fun `an empty library has none`() {
        assertNull(next())
        assertEquals(emptyList(), warnings)
    }

    @Test
    fun `while Jellyfin can't be reached there's none, and there is again once it can`() {
        jellyfin.pictured = listOf(film("1", "Interstellar"))
        jellyfin.picturedFail = true
        assertNull(next())

        jellyfin.picturedFail = false
        assertEquals("Interstellar", next()?.first)
    }
}
