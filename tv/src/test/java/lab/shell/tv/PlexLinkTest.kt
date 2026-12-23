package lab.shell.tv

import lab.shell.document.MediaItemId
import org.junit.Assert.assertEquals
import org.junit.Test

class PlexLinkTest {
    private fun link(version: String, show: String? = null) = plexLink("m1", MediaItemId("55"), show?.let(::MediaItemId), version)

    @Test
    fun `the Plex App since 2026_19 is given a film's page, or for an episode its show's`() {
        for (version in listOf("2026.19.1", "2026.20.0.1234", "2027.1.0")) {
            assertEquals("plex://libraries/m1/unmatched/%2Flibrary%2Fmetadata%2F55", link(version))
            assertEquals("plex://libraries/m1/unmatched/tv/%2Flibrary%2Fmetadata%2F50", link(version, show = "50"))
        }
    }

    @Test
    fun `an older one is given the item's own page`() {
        for (version in listOf("10.28.0", "2026.18.0", "")) {
            assertEquals("plex://server://m1/com.plexapp.plugins.library/library/metadata/55", link(version, show = "50"))
        }
    }
}
