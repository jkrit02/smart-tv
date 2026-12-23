package lab.shell.home

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import lab.shell.document.ColourRoles
import lab.shell.document.ThemeEntry
import lab.shell.document.ThemeName
import lab.shell.document.ArtPalette
import lab.shell.document.COLORS_TOML
import lab.shell.document.DecodedArt
import lab.shell.document.bundledColours
import lab.shell.document.resolveColourRoles
import lab.shell.document.sha256

/** A Theme that comes with the Shell. */
class BundledTheme(val name: ThemeName, val colourRoles: ColourRoles, val palette: ArtPalette, val themeBackground: DecodedArt<TvArt>?)

/**
 * The Themes there are: the built-in `shell`, and those in the APK, each a folder of `assets/themes`. Read once, when first
 * needed.
 */
class BundledThemes(private val assets: AssetManager) {
    private val themes: List<BundledTheme> by lazy {
        val shell = BundledTheme(ThemeName.Shell, ColourRoles.Shell, ArtPalette.Shell, themeBackground = null)
        listOf(shell) + assets.list(THEMES).orEmpty().sorted().map(::read)
    }

    val entries: List<ThemeEntry> get() = themes.map { ThemeEntry(it.name, it.colourRoles) }

    /** The Theme named [chosen], or `shell` if there's none by that name or none was chosen. */
    fun of(chosen: ThemeName?): BundledTheme = themes.firstOrNull { it.name == chosen } ?: themes.first()

    private fun read(name: String): BundledTheme {
        val colours = bundledColours(assets.open("$THEMES/$name/$COLORS_TOML").bufferedReader().use { it.readText() })
        val roles = resolveColourRoles(name, colours)
        val background = assets.list("$THEMES/$name/$BACKGROUNDS").orEmpty().minOrNull()?.let { file ->
            val read = { assets.open("$THEMES/$name/$BACKGROUNDS/$file").use { it.readBytes() } }
            DecodedArt(sha256(read()), TvArt { read().let { BitmapFactory.decodeByteArray(it, 0, it.size) } })
        }
        return BundledTheme(ThemeName(name), roles, ArtPalette.of(roles), background)
    }

    private companion object {
        const val THEMES = "themes"
        const val BACKGROUNDS = "backgrounds"
    }
}
