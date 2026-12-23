package lab.shell.document

/**
 * Everything the Shell shows that isn't on the TV already: its Launch Tiles, Continue Watching and Themes, with their
 * artwork. The Sections are fixed in the TV app (ADR-0003): the document only fills them.
 */
data class HomeDocument(
    val home: HomeContent,
    val watch: WatchContent = WatchContent(),
    /** Artwork for focusable items that have none of their own, such as the TV's Apps and placeholders. */
    val defaultArtwork: Artwork? = null,
    /** The Colour Roles of [theme], the Theme everything here is in. */
    val colourRoles: ColourRoles = ColourRoles.Shell,
    /** The Theme the viewer chose, or `shell` if they chose none or it's gone. */
    val theme: ThemeName = ThemeName.Shell,
    /** Every Theme there is, for Settings to offer. */
    val themes: List<ThemeEntry> = emptyList(),
    /** The newest release of the Shell, whether or not the TV already runs it, or null if none has been found. */
    val shellRelease: ShellRelease? = null,
)

/** One release of the Shell, for the TV to update itself to (ADR-0007). */
data class ShellRelease(
    /** E.g. `1.4.2`, the APK's versionName. */
    val version: String,
    /** The APK's versionCode, e.g. 1004002: a later release always has a greater one. */
    val versionCode: Int,
    /** Where its signed APK is downloaded from. */
    val apk: String,
)

/** One Theme, as Settings offers it: its name and its Colour Roles, for a strip of swatches. */
data class ThemeEntry(val name: ThemeName, val colourRoles: ColourRoles)

/**
 * The Shell's Colour Roles: its fixed set of named colours, each used for one purpose. A Theme gives each its value and
 * the Shell draws only with these. Every value is an opaque `#RRGGBB` string; the text roles are checked to be readable
 * on [ink] (see [resolveColourRoles]).
 */
data class ColourRoles(
    /**
     * The Theme's base colour, near-black for a dark Theme: the plain Backdrop, the text on the focused Section's pill.
     * Backdrops, and the scrim under a tile's text, go towards it: darker for a dark Theme, lighter for a light one.
     */
    val ink: String,
    /** Titles and other primary text, and the progress bar. */
    val text: String,
    /** Secondary text: detail lines, unchosen Sections, placeholders. */
    val textDim: String,
    /** Focus: the focused Section's pill and the focus ring. */
    val accent: String,
    /** The tint of the glass Sidebar's lift and edge and of other glass surfaces, always drawn translucent over the Backdrop. */
    val glass: String,
    /** The Theme's green, red and yellow: with [accent], what generated Artwork starts from. */
    val green: String,
    val red: String,
    val yellow: String,
) {
    companion object {
        /** The built-in `shell` Theme's roles: the Shell's original look. */
        val Shell = ColourRoles(
            ink = "#0B0B0F",
            text = "#FFFFFF",
            // White at 62% over ink, made opaque.
            textDim = "#A2A2A4",
            accent = "#FFFFFF",
            glass = "#FFFFFF",
            green = "#4ADE80",
            red = "#F87171",
            yellow = "#FBBF24",
        )

        /** Whether [value] is a colour as a Colour Role holds one: `#` and six hex digits, in either case. */
        fun isColour(value: String): Boolean = RRGGBB.matches(value)

        /**
         * [value], a colour as a Colour Role holds one, as `0xRRGGBB`: its red, green and blue, with no alpha; or null
         * if it isn't one. The one place a Colour Role's string is read as a colour.
         */
        fun rgb(value: String): Int? = if (isColour(value)) value.substring(1).toInt(16) else null

        private val RRGGBB = Regex("#[0-9A-Fa-f]{6}")
    }
}

/** What fills the Home Section. */
data class HomeContent(
    val launchTiles: List<LaunchTile>,
    /** How many Continue Watching items Home shows; the Watch Section shows the rest. */
    val continueWatchingShown: Int = 0,
)

/** What the viewer's Media Server has for the TV: Continue Watching, which Home shows first, and the Library Rows of the Watch Section. */
data class WatchContent(
    val continueWatching: List<ContinueWatchingItem> = emptyList(),
    /** In the order they're shown, each with something in it. */
    val libraryRows: List<LibraryRow> = emptyList(),
)

/** One Library Row: some of the movies or series on the Media Server that the viewer isn't watching yet. */
data class LibraryRow(val kind: LibraryRowKind, val posters: List<Poster>)

/** The Library Rows there are, in the order Watch shows them. */
enum class LibraryRowKind {
    /** The unwatched movies last added to the Media Server. */
    NewFilms,
    /** The series with something unwatched that last had an episode added. */
    NewShows,
    /** Other unwatched movies, picked at random, anew each day. */
    UnseenFilms,
}

/** A movie or series in a Library Row. */
data class Poster(
    val mediaItemId: MediaItemId,
    val title: String,
    /** E.g. "2014 · 2 h 49 min". */
    val detail: String,
    /** Whether its artwork is its own cover, which has its title on it, and not art generated for it. */
    val hasCover: Boolean,
    /** Its tile image, upright, and Backdrop, or null until they're named. */
    val artwork: Artwork? = null,
    /** The show it is, or null for a movie. */
    val show: MediaItemId? = null,
)

data class ContinueWatchingItem(
    val mediaItemId: MediaItemId,
    val title: String,
    /** E.g. "S2 · E5 — 18 min left". */
    val detail: String,
    /** How much has been watched, from 0 to 1. */
    val progress: Float,
    /** Its tile image and Backdrop, or null until they're named. */
    val artwork: Artwork? = null,
    /** For an episode, the show it's of. */
    val show: MediaItemId? = null,
)

/** A large, focusable item that opens one destination full-screen. */
data class LaunchTile(val title: String, val destination: Destination, val artwork: Artwork? = null)

/**
 * A focusable item's two images, by their links. A link names the image's content: if the artwork changes, so does the
 * link, so the Shell may keep an image by its link for as long as it likes.
 */
data class Artwork(
    /** The sharp image drawn on the tile itself, 960×540, or for a [Poster] 216×324. */
    val tile: String,
    /** The item's Backdrop, 384×216, opaque, already blurred and darkened, so the Shell draws it as is. */
    val backdrop: String,
)

/** Where a Launch Tile goes when chosen: an App or an Input. */
sealed interface Destination {
    data class App(val packageName: PackageName) : Destination

    data class Input(val inputId: TvInputId) : Destination
}

/** The package an App is installed as on the TV, e.g. `org.jellyfin.androidtv`. */
@JvmInline
value class PackageName(val value: String)

/** The id the TV gives one of its Inputs, e.g. `com.mediatek.tvinput/.hdmi.HDMIInputService/HW4`. */
@JvmInline
value class TvInputId(val value: String)

/** Names one Theme: its folder's name, e.g. `catppuccin-latte`, or `shell` for the built-in Theme. */
@JvmInline
value class ThemeName(val value: String) {
    companion object {
        /** The built-in Theme, which there always is. */
        val Shell = ThemeName("shell")
    }
}

/** The id the Media Server gives one of its items, so its App can open it. */
@JvmInline
value class MediaItemId(val value: String)
