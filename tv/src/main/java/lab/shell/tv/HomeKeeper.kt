package lab.shell.tv

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import lab.shell.screen.HomeState
import lab.shell.screen.artworkLinks

/**
 * Keeps what the Shell shows up to date: the home document, made again and again in [loop], and the Artwork it links.
 *
 * It's read as Compose state, and every call is made from the thread [scope] runs on.
 */
class HomeKeeper<I : Any>(
    private val loop: RefreshLoop,
    scope: CoroutineScope,
    /** Makes the home document as it is now. */
    private val make: suspend () -> HomeState,
    /** Loads the image a home document links, or null if it can't. */
    loadArtwork: suspend (link: String) -> I?,
) {
    private val _home = mutableStateOf(HomeState())

    /** What the Shell shows. */
    val home: State<HomeState> get() = _home

    private val artwork = ArtworkCache(scope, loadArtwork)

    /** The image at [link] in the home document, or null until it has loaded. */
    fun artwork(link: String): I? = artwork[link]

    /** Makes the home document once more. */
    suspend fun refresh() {
        _home.value = make()
        // Load every image the document links before it's focused, alongside the next documents rather than in them, so
        // none is ever held up by artwork.
        artwork.keep(artworkLinks(_home.value.document))
    }

    /** Refreshes in [loop] until cancelled, as long as the Shell is in the foreground. */
    suspend fun run(): Nothing = loop.run { refresh() }
}
