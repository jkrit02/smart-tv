package lab.shell.tv

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The artwork images the Shell keeps loaded, by link, each loaded with [load] in [scope] (null: it failed).
 * Drawing code reads them as Compose state, so an item drawn plain while its image loads redraws once it arrives.
 *
 * A link names its image's content (see `Artwork`), so a loaded image never goes stale: it's kept for as long as the home
 * document links it, and never loaded twice.
 */
class ArtworkCache<I : Any>(private val scope: CoroutineScope, private val load: suspend (link: String) -> I?) {
    private val loaded = mutableStateMapOf<String, I>()
    private val loading = HashMap<String, Job>()

    /** The image at [link], or null until it has loaded. */
    operator fun get(link: String): I? = loaded[link]

    /**
     * Starts loading every one of [links] not yet loaded or loading, and forgets images no longer linked. It
     * returns at once, so the caller (the home document's refresh loop) never waits on artwork. An image that
     * fails to load is tried again the next time. Call it from the thread [scope] runs on.
     */
    fun keep(links: Set<String>) {
        (loaded.keys - links).forEach { loaded.remove(it) }
        (loading.keys - links).forEach { loading.remove(it)?.cancel() }
        for (link in links - loaded.keys - loading.keys) {
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    load(link)?.let { loaded[link] = it }
                } finally {
                    // Only this load's own entry: a cancelled load may finish after its link was kept again.
                    loading.remove(link, coroutineContext[Job])
                }
            }
            loading[link] = job
            job.start()
        }
    }
}
