package lab.shell.home

import lab.shell.document.PackageName
import lab.shell.document.TvInputId
import lab.shell.screen.InstalledApp
import lab.shell.screen.key
import lab.shell.tv.InMemoryPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which Launch Tiles the TV shows, and how the viewer chooses them. */
class LaunchTilesTest {
    private val inputs = listOf(TvInput(TvInputId("hw1"), "HDMI 1"), TvInput(TvInputId("hw2"), "PlayStation"))
    private val apps = listOf("YouTube", "Jellyfin", "Netflix", "Arte", "Plex", "Spotify", "Kodi").map { InstalledApp(PackageName(it.lowercase()), it) }
    private val tv = OnTheTv(inputs, apps)

    private fun titles(chosen: List<String>?, on: OnTheTv = tv) = on.launchTiles(chosen).map { it.title }

    @Test
    fun `until the viewer chooses, every Input shows, then the first few Apps by name`() {
        assertEquals(listOf("HDMI 1", "PlayStation", "Arte", "Jellyfin", "Kodi", "Netflix", "Plex"), titles(null))
    }

    @Test
    fun `the first change keeps the other tiles shown by default`() {
        assertEquals(listOf("PlayStation", "Arte", "Jellyfin", "Kodi", "Netflix", "Plex"), titles(tv.toggled(null, "input:hw1")))
    }

    @Test
    fun `tiles show in the order they're added, so taking one away and adding it again moves it last`() {
        val both = tv.toggled(tv.toggled(emptyList(), "app:youtube"), "input:hw2")
        assertEquals(listOf("YouTube", "PlayStation"), titles(both))

        assertEquals(listOf("PlayStation", "YouTube"), titles(tv.toggled(tv.toggled(both, "app:youtube"), "app:youtube")))
    }

    @Test
    fun `a chosen App that's uninstalled isn't shown, and is back in its place when it's installed again`() {
        val chosen = listOf("app:netflix", "input:hw1")

        assertEquals(listOf("HDMI 1"), titles(chosen, OnTheTv(inputs, apps.filter { it.label != "Netflix" })))
        assertEquals(listOf("Netflix", "HDMI 1"), titles(chosen))
    }

    @Test
    fun `a renamed Input shows by its new name, in the same place`() {
        val renamed = tv.named(mapOf(TvInputId("hw1") to "Switch", TvInputId("gone") to "Old player"))

        assertEquals(listOf("YouTube", "Switch"), titles(listOf("app:youtube", "input:hw1"), renamed))
        assertEquals(listOf("Switch", "PlayStation"), titles(null, renamed).take(2))
    }

    @Test
    fun `every tile can be taken away, and none come back by default`() {
        val none = tv.launchTiles(null).map { it.key }.fold(null as List<String>?) { chosen, key -> tv.toggled(chosen, key) }

        assertEquals(emptyList<String>(), titles(none))
    }

    @Test
    fun `the choice is kept on the TV, and there's none until one is made`() {
        val prefs = InMemoryPreferences()
        assertNull(LaunchTilesStore(prefs).load())

        LaunchTilesStore(prefs).save(listOf("input:hw1", "app:plex"))

        assertEquals(listOf("input:hw1", "app:plex"), LaunchTilesStore(prefs).load())
    }
}
