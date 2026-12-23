package lab.shell.document

import kotlin.reflect.KProperty1

/** A Theme's palette file, in Omarchy's layout. */
const val COLORS_TOML = "colors.toml"

/**
 * The colours in [toml], a [COLORS_TOML] that's only `key = "#RRGGBB"` lines and comments, as Omarchy's are: so the Shell
 * needs no TOML parser.
 */
fun bundledColours(toml: String): Map<String, String> =
    COLOUR_LINE.findAll(toml).associate { it.groupValues[1] to it.groupValues[2] }

private val COLOUR_LINE = Regex("""^(\w+)\s*=\s*"(#[0-9A-Fa-f]{6})"""", RegexOption.MULTILINE)

/**
 * The Colour Roles of the Theme named [theme]: each from [colors], its [COLORS_TOML], else `shell`'s; and `shell`'s if it
 * isn't readable. What of it falls back is added to [problems]: the Themes that come with the Shell have none.
 */
fun resolveColourRoles(theme: String, colors: Map<String, String>, problems: MutableList<String> = mutableListOf()): ColourRoles {
    val roles = Role.entries.associateWithTo(LinkedHashMap()) { role ->
        derivedRole(theme, colors, role, problems) ?: role.shell
    }
    val ink = roles.getValue(Role.Ink)
    for (role in Role.entries) {
        val minimum = role.minimumContrast ?: continue
        val ratio = contrast(roles.getValue(role), ink)
        if (ratio < minimum && roles.getValue(role) != role.shell) {
            problems += "The Theme \"$theme\"'s ${role.key} has a contrast of %.1f:1 with its ink, under %.1f:1, so its ${role.key} is $SHELL_THEME's"
                .format(ratio, minimum)
            roles[role] = role.shell
        }
        // shell's value, the Theme's own or a fallback, is used whatever its contrast: there's nothing left to fall back to.
        val shellRatio = contrast(role.shell, ink)
        if (roles.getValue(role) == role.shell && shellRatio < minimum) {
            problems += "The Theme \"$theme\"'s ink leaves $SHELL_THEME's ${role.key} unreadable too, at %.1f:1, under %.1f:1, but it's used anyway"
                .format(shellRatio, minimum)
        }
    }
    // shell's own is left alone: it's chosen to read, or if it doesn't on this ink, that's a problem above.
    if (roles.getValue(Role.TextDim) != Role.TextDim.shell) {
        roles[Role.TextDim] = legibleDim(roles.getValue(Role.TextDim), roles.getValue(Role.Text), ink)
    }
    return Role.colourRoles(roles)
}

/**
 * [dim], taken only as far towards [text] as it takes to have [DIM_CONTRAST] on [ink]: many palettes' dim colours are meant
 * for comments in an editor, and are too faint for a TV across the room. At most it's [text] itself.
 */
private fun legibleDim(dim: String, text: String, ink: String): String =
    (0..100).asSequence().map { "#%06X".format(mix(rgb(dim), rgb(text), it / 100.0)) }.firstOrNull { contrast(it, ink) >= DIM_CONTRAST } ?: text

/**
 * The WCAG contrast `textDim` is given on plain `ink`. That's well over the usual minimum of 4.5, as it's also drawn on
 * glass and over Backdrops, which are nearer to it than `ink` is: with this it has 4.5 there too.
 */
private const val DIM_CONTRAST = 6.0

/** [role] from the first of its sources in `colors.toml` that's a colour, or null if none is (which is a problem). */
private fun derivedRole(theme: String, colors: Map<String, String>, role: Role, problems: MutableList<String>): String? {
    role.sources.firstNotNullOfOrNull { colors[it] }?.let { return it.uppercase() }
    problems += "The Theme \"$theme\" is missing ${role.sources.joinToString(" and ")} in $COLORS_TOML, so its ${role.key} is $SHELL_THEME's"
    return null
}

/**
 * The Colour Roles, each with its [property] in [ColourRoles]; the `colors.toml` keys it's taken from, the first there is
 * winning; and, if it's checked for readability, the WCAG contrast it needs against `ink`. Adding a role is one entry
 * here, one in [ColourRoles] (with its `shell` value), and one in the TV's `Palette`, which names each role's colour for
 * the UI to draw with.
 *
 * Each role's own key comes first (`darker_background`, `bright_foreground` and so on), then the keys Omarchy's own
 * `colors.toml` files have: `background`, `foreground`, `accent` and `color0` to `color15`.
 */
internal enum class Role(val property: KProperty1<ColourRoles, String>, val sources: List<String>, val minimumContrast: Double? = null) {
    Ink(ColourRoles::ink, listOf("darker_background", "background")),
    Text(ColourRoles::text, listOf("bright_foreground", "foreground"), minimumContrast = 4.5),
    TextDim(ColourRoles::textDim, listOf("dark_foreground", "muted", "color7"), minimumContrast = 3.0),
    // The focused Section draws ink text on accent.
    Accent(ColourRoles::accent, listOf("accent"), minimumContrast = 3.0),
    Glass(ColourRoles::glass, listOf("lighter_background", "color0")),
    Green(ColourRoles::green, listOf("green", "color2")),
    Red(ColourRoles::red, listOf("red", "color1")),
    Yellow(ColourRoles::yellow, listOf("yellow", "color3")),
    ;

    val key: String get() = property.name

    /** The built-in `shell` Theme's value. */
    val shell: String get() = property.get(ColourRoles.Shell)

    companion object {
        /** The Colour Roles with these [values], one for every role. */
        fun colourRoles(values: Map<Role, String>): ColourRoles = with(values) {
            ColourRoles(
                ink = getValue(Ink), text = getValue(Text), textDim = getValue(TextDim), accent = getValue(Accent),
                glass = getValue(Glass), green = getValue(Green), red = getValue(Red), yellow = getValue(Yellow),
            )
        }
    }
}

/** The WCAG contrast ratio of two `#RRGGBB` colours, from 1 to 21. */
fun contrast(a: String, b: String): Double = contrast(relativeLuminance(rgb(a)), relativeLuminance(rgb(b)))

/** The WCAG contrast ratio of two colours by their [relativeLuminance]. */
internal fun contrast(a: Double, b: Double): Double = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)

private fun rgb(rrggbb: String): Int = checkNotNull(ColourRoles.rgb(rrggbb)) { "$rrggbb isn't a #RRGGBB colour" }

/** What each value of a channel adds to the light a colour gives off, worked out once: a Backdrop asks many times a pixel. */
private val CHANNEL_LIGHT = DoubleArray(256) {
    val c = it / 255.0
    if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
}

/** The WCAG relative luminance of the colour [rgb] (`0xRRGGBB`), from 0 to 1. */
internal fun relativeLuminance(rgb: Int): Double =
    0.2126 * CHANNEL_LIGHT[(rgb shr 16) and 0xFF] + 0.7152 * CHANNEL_LIGHT[(rgb shr 8) and 0xFF] + 0.0722 * CHANNEL_LIGHT[rgb and 0xFF]

/** The name of the built-in Theme, as log lines give it. */
private val SHELL_THEME = ThemeName.Shell.value
