package lab.shell.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import lab.shell.document.ColourRoles

/**
 * The colours the Shell draws with: a Theme's Colour Roles, each read once from its `#RRGGBB` rather than on every
 * frame. A value that isn't `#RRGGBB` is drawn as the built-in `shell`
 * role's colour. What each role colours is described on [ColourRoles].
 */
@Immutable
internal class Palette(roles: ColourRoles) {
    /** [ColourRoles.ink]. */
    val ink = colour(roles.ink, ColourRoles.Shell.ink)
    /** [ColourRoles.text]. */
    val text = colour(roles.text, ColourRoles.Shell.text)
    /** [ColourRoles.textDim]. */
    val textDim = colour(roles.textDim, ColourRoles.Shell.textDim)
    /** [ColourRoles.accent]. */
    val accent = colour(roles.accent, ColourRoles.Shell.accent)
    /** [ColourRoles.glass]. */
    val glass = colour(roles.glass, ColourRoles.Shell.glass)

    /** Whether the Theme is a light one: its text darker than its ink, so its ink is the light end of what it draws. */
    val isLight: Boolean = text.luminance() < ink.luminance()

    /**
     * The see-through fill of anything drawn plain on the Backdrop: buttons and an item with no art yet. In a light Theme it's `ink`, as `glass` there is about as grey as the Backdrop.
     */
    val panel: Color = if (isLight) ink.copy(alpha = 0.55f) else glassOnInk(0.12f, seen = 1.3f)

    /** The Sidebar's glass over the Backdrop: a quieter [panel]. */
    val sidebar: Color = if (isLight) ink.copy(alpha = 0.45f) else glassOnInk(0.09f, seen = 1.2f)

    /**
     * `glass` at [least], or as much more as it takes to stand out from `ink` by a contrast of [seen] (all of it, if even
     * that doesn't), over a wash of `ink`: as one colour, so it's one draw. Over a bright Backdrop the wash darkens it for
     * the text on it. A Theme whose `glass` is near its `ink`, as many have, needs more of it than one whose glass is white.
     */
    private fun glassOnInk(least: Float, seen: Float): Color {
        val alpha = generateSequence(least) { it + 0.01f }.takeWhile { it < 1f }
            .firstOrNull { contrast(glass.copy(alpha = it).compositeOver(ink), ink) >= seen } ?: 1f
        return glass.copy(alpha = alpha).compositeOver(ink.copy(alpha = GlassInk))
    }

    /**
     * How strongly a spine on the shelf is covered with `ink` over its artwork: the least, in hundredths, that takes even
     * the artwork hardest to read on (white in a dark Theme, black in a light one) far enough towards `ink` for `text` to
     * have [TitleContrast] on it (all ink, if `text` falls short even there).
     */
    val spineScrimAlpha: Float =
        (0..100).map { it / 100f }.firstOrNull { readable(towardsInk(if (isLight) Color.Black else Color.White, it)) } ?: 1f

    /** Whether `text` reads on [under], which must be on `ink`'s side of it. */
    private fun readable(under: Color) =
        (under.luminance() > text.luminance()) == isLight && contrast(text, under) >= TitleContrast

    /** [over] with `ink` drawn on it at [alpha], blended as the GPU does, in sRGB. */
    private fun towardsInk(over: Color, alpha: Float) = Color(
        over.red + (ink.red - over.red) * alpha,
        over.green + (ink.green - over.green) * alpha,
        over.blue + (ink.blue - over.blue) * alpha,
    )

    /** The Theme's Colour Roles, in [ColourRoles]' order, for a strip of swatches on its tile in Settings. */
    val swatches: List<Color> = listOf(
        ink, text, textDim, accent, glass,
        colour(roles.green, ColourRoles.Shell.green),
        colour(roles.red, ColourRoles.Shell.red),
        colour(roles.yellow, ColourRoles.Shell.yellow),
    )

    private companion object {
        /** The WCAG contrast a spine's title needs over its scrim: the bar for `text` on `ink`. */
        const val TitleContrast = 4.5f

        /** How strong the wash of `ink` under a dark Theme's glass is. */
        const val GlassInk = 0.6f

        /** The WCAG contrast ratio of two colours, from 1 to 21. */
        fun contrast(a: Color, b: Color): Float {
            val la = a.luminance()
            val lb = b.luminance()
            return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
        }

        fun colour(value: String, shell: String): Color =
            Color(0xFF shl 24 or (ColourRoles.rgb(value) ?: checkNotNull(ColourRoles.rgb(shell))))
    }
}

/** The Palette of the current Theme: the one place the UI takes its colours from. */
internal val LocalPalette = staticCompositionLocalOf { Palette(ColourRoles.Shell) }
