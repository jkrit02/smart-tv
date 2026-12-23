package lab.shell.home

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.plus
import kotlinx.coroutines.withContext
import lab.shell.document.Artwork
import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.LaunchTile
import lab.shell.document.Library
import lab.shell.document.LibraryRow
import lab.shell.document.FoundRow
import lab.shell.document.ShellRelease
import lab.shell.document.ThemeEntry
import lab.shell.document.ThemeName
import lab.shell.document.WatchContent
import lab.shell.document.ArtworkSource
import lab.shell.document.ContinueWatching
import lab.shell.document.JellyfinSettings
import lab.shell.document.ThemedArtwork
import lab.shell.document.WatchedItem
import lab.shell.screen.HomeState
import lab.shell.screen.Section
import java.io.File

/**
 * Builds the TV's home document (ADR-0006), from the Launch Tiles chosen on the TV, the Themes in the APK and a Jellyfin the
 * TV may be connected to, and makes its artwork.
 * [onChange] is called, off the main thread, when there's something new for the next document. It's used from the main thread.
 */
class TvHome(private val context: Context, private val scope: CoroutineScope, private val onChange: () -> Unit) {
    private val launchTilesStore = LaunchTilesStore(context)
    private val jellyfinStore = JellyfinConnectionStore(context)
    private val themes = BundledThemes(context.assets)
    private val artwork = TvArtworkFiles(File(context.cacheDir, "artwork"))
    private val releases = PublicReleases(log = { Log.i("Shell", it) })
    private var watching: Watching? = null
    private var screensaver: ScreensaverArt? = null

    /** The keys of the Launch Tiles the viewer chose, in order, or null until they choose. */
    var chosenTiles: List<String>? by mutableStateOf(launchTilesStore.load())
        private set

    /** The Jellyfin the TV is connected to, or null for none. */
    var jellyfin: JellyfinConnection? by mutableStateOf(jellyfinStore.load())
        private set

    /** Adds the Launch Tile [key], or takes it away. */
    fun toggleTile(key: String, onTheTv: OnTheTv) {
        chosenTiles = onTheTv.toggled(chosenTiles, key).also(launchTilesStore::save)
        onChange()
    }

    /** Connects the TV to [connection]'s Jellyfin, or with null disconnects it, which forgets its token. */
    fun connect(connection: JellyfinConnection?) {
        jellyfin = connection
        jellyfinStore.save(connection)
        watching?.stop()
        watching = null
        screensaver = null
        onChange()
    }

    /** The home document as it is now, in the Theme [theme] if there's one by that name. It waits on no network. */
    suspend fun document(theme: ThemeName?, onTheTv: OnTheTv): HomeState {
        val connection = jellyfin
        val jellyfin = connection?.let { watching ?: Watching(it).also { new -> watching = new } }
        val watched = jellyfin?.items().orEmpty()
        val library = jellyfin?.rows(watched).orEmpty()
        val chosen = chosenTiles
        return withContext(Dispatchers.Default) {
            val chosenTheme = themes.of(theme)
            fun themed(source: ArtworkSource<TvArt>) = ThemedArtwork(source, chosenTheme.palette)
            val tiles = onTheTv.launchTiles(chosen).map { tile ->
                val art = (tile.destination as? Destination.App)?.let { appArt(context, it.packageName) }
                tile to themed(ArtworkSource(tile.title, art))
            }
            val watchingArt = watched.map { it.item to themed(it.artwork) }
            val libraryArt = library.map { row ->
                row.kind to row.posters.map { it.poster to ThemedArtwork(it.artwork, chosenTheme.palette, upright = true) }
            }
            val default = themed(ArtworkSource(title = null, chosenTheme.themeBackground))
            artwork.show(tiles.map { it.second } + watchingArt.map { it.second } + libraryArt.flatMap { (_, posters) -> posters.map { it.second } } + default)
            homeState(
                launchTiles = tiles.map { (tile, art) -> tile.copy(artwork = art.links) },
                watch = connection?.let {
                    WatchContent(
                        watchingArt.map { (item, art) -> item.copy(artwork = art.links) },
                        libraryArt.map { (kind, posters) -> LibraryRow(kind, posters.map { (poster, art) -> poster.copy(artwork = art.links) }) },
                    )
                },
                theme = chosenTheme,
                themes = themes.entries,
                defaultArtwork = default.links,
                release = releases.newest(),
            )
        }
    }

    /** Looks for a later Shell, if it's time to. */
    suspend fun refreshReleases() {
        val before = releases.newest()
        releases.refresh()
        if (releases.newest() != before) onChange()
    }

    /** The image at [link] in the last [document], made if it hasn't been, or null if it can't be. */
    suspend fun loadArtwork(link: String): ImageBitmap? = artwork.load(link)?.asImageBitmap()?.also { it.prepareToDraw() }

    /** The Screensaver's next picture, or null for none, as with no Jellyfin connected. */
    suspend fun nextScreensaverPicture(): ScreensaverPicture? =
        jellyfin?.let { (screensaver ?: ScreensaverArt(it).also { new -> screensaver = new }).next() }

    /** Continue Watching and the Library Rows from [connection]'s Jellyfin, polled while the document is asked for, so only while the Shell is seen. */
    private inner class Watching(connection: JellyfinConnection) {
        private val job = SupervisorJob(scope.coroutineContext[Job])
        private val settings = JellyfinSettings(connection.url, token = connection.token, userId = connection.userId)
        private val http = AndroidHttpGet(settings.url, settings.timeout)
        private val continueWatching = ContinueWatching(
            settings,
            http,
            decodeArt = ::undecoded,
            warn = { Log.w("Shell", it) },
            onChange = onChange,
        ).also { it.start(scope + job) }

        private val library = Library(settings, http, decodeArt = ::undecoded, warn = { Log.w("Shell", it) }, onChange = onChange)
            .also { it.start(scope + job) }

        fun items(): List<WatchedItem<TvArt>> = continueWatching.items()

        /** The Library Rows, without what's [watched]. */
        fun rows(watched: List<WatchedItem<TvArt>>): List<FoundRow<TvArt>> = library.rows(watched)

        fun stop() = job.cancel()
    }
}

/** [bytes] kept as they came, for the TV's memory's sake, if they're an image at all. */
private fun undecoded(bytes: ByteArray): TvArt? {
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
    return if (size.outWidth > 0 && size.outHeight > 0) TvArt { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) } else null
}

/**
 * The home document, and the Sections there's nothing for. [watch] is null with no Jellyfin connected: there's then no
 * Watch Section.
 */
internal fun homeState(
    launchTiles: List<LaunchTile>,
    watch: WatchContent?,
    theme: BundledTheme,
    themes: List<ThemeEntry>,
    defaultArtwork: Artwork,
    release: ShellRelease?,
) = HomeState(
    HomeDocument(
        home = HomeContent(launchTiles, continueWatchingShown = minOf(WATCHING_ON_HOME, watch?.continueWatching.orEmpty().size)),
        watch = watch ?: WatchContent(),
        defaultArtwork = defaultArtwork,
        colourRoles = theme.colourRoles,
        theme = theme.name,
        themes = themes,
        shellRelease = release,
    ),
    without = if (watch == null) setOf(Section.Watch) else emptySet(),
)

/** How many Continue Watching items Home shows; the Watch Section shows the rest. */
private const val WATCHING_ON_HOME = 4
