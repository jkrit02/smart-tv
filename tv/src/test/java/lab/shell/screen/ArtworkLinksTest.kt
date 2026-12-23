package lab.shell.screen

import lab.shell.document.Artwork
import lab.shell.document.ContinueWatchingItem
import lab.shell.document.JellyfinItemId
import lab.shell.document.WatchContent
import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import org.junit.Assert.assertEquals
import org.junit.Test

/** The Shell loads every image of a home document that it draws before it's focused, so first focus doesn't wait on the network. */
class ArtworkLinksTest {

    @Test
    fun `a home document's artwork links have every Launch Tile's Backdrop and the default artwork's, each once, but not their tile images, which are never drawn`() {
        val shared = Artwork("/artwork/s/tile.png", "/artwork/s/backdrop.png")
        val document = HomeDocument(
            home = HomeContent(
                listOf(
                    LaunchTile("Jellyfin", Destination.App(PackageName("org.jellyfin.androidtv")), Artwork("/artwork/j/tile.png", "/artwork/j/backdrop.png")),
                    LaunchTile("YouTube", Destination.App(PackageName("com.google.android.youtube.tv")), shared),
                    LaunchTile("Plain", Destination.App(PackageName("old"))),
                ),
            ),
            defaultArtwork = shared,
        )

        assertEquals(
            setOf("/artwork/j/backdrop.png", "/artwork/s/backdrop.png"),
            artworkLinks(document),
        )
    }

    @Test
    fun `a home document's artwork links include every Continue Watching item's images, Home's few and Watch's rest alike`() {
        val document = HomeDocument(
            home = HomeContent(emptyList(), continueWatchingShown = 1),
            watch = WatchContent(
                listOf(
                    ContinueWatchingItem(JellyfinItemId("a1"), "Severance", "S2 · E5 — 18 min left", 0.6f, Artwork("/artwork/a/tile.png", "/artwork/a/backdrop.png")),
                    ContinueWatchingItem(JellyfinItemId("b2"), "Andor", "S1 · E3 — 31 min left", 0.25f, Artwork("/artwork/b/tile.png", "/artwork/b/backdrop.png")),
                    ContinueWatchingItem(JellyfinItemId("c3"), "Plain", "1 h left", 0.1f),
                ),
            ),
        )

        assertEquals(
            setOf("/artwork/a/tile.png", "/artwork/a/backdrop.png", "/artwork/b/tile.png", "/artwork/b/backdrop.png"),
            artworkLinks(document),
        )
    }

    @Test
    fun `with no home document yet there's no artwork`() {
        assertEquals(emptySet<String>(), artworkLinks(null))
    }
}
