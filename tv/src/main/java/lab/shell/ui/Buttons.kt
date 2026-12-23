package lab.shell.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lab.shell.document.Destination
import lab.shell.screen.Opening
import lab.shell.screen.Tile

private val ButtonCorner = 10.dp

/**
 * The fill of anything with no picture of its own: the Palette's `panel`, turning to solid `accent` with [lift], as the Sidebar's
 * focused Section does. What's on it goes to `ink` with it: see [onPlain].
 */
internal fun Modifier.plainFill(palette: Palette, lift: State<Float>, corner: Dp = ButtonCorner): Modifier = drawBehind {
    val l = lift.value
    val round = CornerRadius(corner.toPx())
    if (l < 1f) drawRoundRect(palette.panel, cornerRadius = round)
    if (l > 0f) drawRoundRect(palette.accent, cornerRadius = round, alpha = l)
}

/** The colour of text in [colour] on a [plainFill] as focused as [lift]. */
internal fun Palette.onPlain(colour: Color, lift: Float) = lerp(colour, ink, lift)

/** A Launch Tile, an App or a Placeholder: a plain button with its name, and above it an icon of what it opens. */
@Composable
internal fun PlainButton(
    tile: Tile,
    height: Dp,
    showIcon: Boolean,
    wantsFocus: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    requester: FocusRequester = remember { FocusRequester() },
) {
    val tracker = rememberFocusTracker()
    val lift = tracker.lift()
    val palette = LocalPalette.current
    val placeholder = tile is Tile.Placeholder
    val name = when (tile) {
        is Tile.Launch -> tile.launchTile.title
        is Tile.Placeholder -> tile.message
        else -> tile.key
    }
    val icon = (tile as? Tile.Launch)?.launchTile?.destination?.icon.takeIf { showIcon }
    val colour = if (placeholder) palette.textDim else palette.text
    val label: @Composable () -> Unit = {
        BasicText(
            name, style = TextStyle(fontFamily = ShellFont, fontSize = if (placeholder) 17.sp else if (height < NameHeight) 16.sp else 20.sp, fontWeight = if (placeholder) FontWeight.Medium else FontWeight.Bold),
            color = { palette.onPlain(colour, lift.value) }, maxLines = if (placeholder) 3 else 1, overflow = TextOverflow.Ellipsis,
        )
    }
    val face = Modifier.fillMaxWidth().height(height).plainFill(palette, lift).pressable(tracker, wantsFocus, onFocus, onClick, requester)
    if (icon != null && height >= StackedHeight) {
        Column(face.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(icon, 32.dp) { palette.onPlain(colour, lift.value) }
            label()
        }
    } else {
        Row(face.padding(horizontal = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            if (icon != null) Icon(icon, 20.dp) { palette.onPlain(colour, lift.value) }
            label()
        }
    }
}

/** From this height a button's name is full size. */
private val NameHeight = 60.dp

/** From this height a button's icon stands above its name; in a lower one, beside it. */
private val StackedHeight = 84.dp

/** [icon] as lines in [colour], which is read while drawing. */
@Composable
internal fun Icon(icon: Path, size: Dp, modifier: Modifier = Modifier, colour: () -> Color) {
    Spacer(
        modifier.size(size).drawBehind {
            scale(this.size.width / ICON_BOX, Offset.Zero) { drawPath(icon, colour(), style = IconStroke) }
        },
    )
}

/** The icons' paths are drawn in a square of this size. */
private const val ICON_BOX = 64f
private val IconStroke = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private val Destination.icon: Path
    get() = when (this) {
        is Destination.Input -> Port
        is Destination.App -> PlayScreen
    }

private fun path(data: String) = PathParser().parsePathString(data).toPath()
/** A plug's socket, as an Input may be any device: a console, a player or a computer. */
private val Port by lazy { path("M6 20H58V36L48 46H16L6 36ZM18 32H46") }
internal val Magnifier by lazy { path("M44 26A18 18 0 1 1 8 26A18 18 0 1 1 44 26ZM39 39L56 56") }
internal val PlayScreen by lazy { path("M8 12H56V46H8ZM22 56H42M28 22L40 29L28 36Z") }
/** An eye, for showing and hiding. */
internal val Eye by lazy { path("M6 32Q32 6 58 32Q32 58 6 32ZM32 24A8 8 0 1 1 32 40A8 8 0 1 1 32 24Z") }
/** A power sign, for turning off. */
internal val Power by lazy { path("M32 8V32M20 15A21 21 0 1 0 44 15") }
private val Next by lazy { path("M24 12L44 32L24 52") }

/**
 * A Theme in Settings, drawn in its own colours: its name in its `text` on its `ink`, its Colour Roles as small
 * solid swatches, and a dot of its accent if it's the current one.
 */
@Composable
internal fun ThemeButton(tile: Tile.Theme, wantsFocus: Boolean, onFocus: () -> Unit, onClick: () -> Unit, requester: FocusRequester) {
    val tracker = rememberFocusTracker()
    val lift = tracker.lift()
    val palette = LocalPalette.current
    val own = remember(tile.entry.colourRoles) { Palette(tile.entry.colourRoles) }
    Box(
        Modifier.size(ThemeWidth, ThemeHeight)
            .drawBehind {
                val corner = CornerRadius(ButtonCorner.toPx())
                drawRoundRect(own.ink, cornerRadius = corner)
                // Sets it apart from a Backdrop of the same ink.
                val edge = 1.dp.toPx()
                drawRoundRect(palette.textDim, Offset(edge / 2, edge / 2), Size(size.width - edge, size.height - edge), corner, Stroke(edge), alpha = 0.5f)
                val swatch = 14.dp.toPx()
                val step = (size.width - 32.dp.toPx() - swatch) / (own.swatches.size - 1)
                own.swatches.forEachIndexed { i, colour ->
                    drawRoundRect(colour, Offset(16.dp.toPx() + i * step, size.height - 16.dp.toPx() - swatch), Size(swatch, swatch), CornerRadius(swatch / 4))
                    // The first is the ink it's drawn on, so it needs an edge to be seen.
                    if (i == 0) drawRoundRect(own.textDim, Offset(16.dp.toPx(), size.height - 16.dp.toPx() - swatch), Size(swatch, swatch), CornerRadius(swatch / 4), Stroke(edge))
                }
                if (tile.current) drawCircle(own.accent, 6.dp.toPx(), Offset(size.width - 20.dp.toPx(), 26.dp.toPx()))
                drawFocusRing(palette.accent, corner.x, lift.value)
            }
            .pressable(tracker, wantsFocus, onFocus, onClick, requester)
            .padding(start = 16.dp, top = 14.dp, end = 36.dp),
    ) {
        BasicText(tile.title, style = TextStyle(own.text, 19.sp, FontWeight.Bold, fontFamily = ShellFont), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The size of a Theme's button. */
private val ThemeWidth = 208.dp
private val ThemeHeight = 117.dp

/** The edge a Theme's button has, for the other buttons in Settings, so they're seen on a Backdrop of plain ink too. */
internal fun DrawScope.drawPlainEdge(palette: Palette) {
    val edge = 1.dp.toPx()
    drawRoundRect(palette.textDim, Offset(edge / 2, edge / 2), Size(size.width - edge, size.height - edge), CornerRadius(ButtonCorner.toPx()), Stroke(edge), alpha = 0.5f)
}

/** One setting in Settings: its title, a few words on what it changes, and at the end what it's set to. */
@Composable
internal fun SettingRow(tile: Tile.Setting, wantsFocus: Boolean, onFocus: () -> Unit, onClick: () -> Unit, requester: FocusRequester, modifier: Modifier) =
    ListRow(tile.title, tile.detail, tile.value, opensPage = tile.change is Opening.Page, progress = null, wantsFocus, onFocus, onClick, requester, modifier)

/** The Shell itself in Settings: the version the TV runs, or an Update to install, with a bar of how much has been downloaded. */
@Composable
internal fun UpdateRow(tile: Tile.Update, wantsFocus: Boolean, onFocus: () -> Unit, onClick: () -> Unit, requester: FocusRequester, modifier: Modifier) =
    ListRow(tile.title, tile.detail, tile.value, opensPage = false, tile.progress, wantsFocus, onFocus, onClick, requester, modifier)

@Composable
private fun ListRow(
    title: String,
    detail: String,
    value: String,
    opensPage: Boolean,
    progress: Float?,
    wantsFocus: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    requester: FocusRequester,
    modifier: Modifier,
) {
    val tracker = rememberFocusTracker()
    val lift = tracker.lift()
    val palette = LocalPalette.current
    val text = { palette.onPlain(palette.text, lift.value) }
    val dim = { palette.onPlain(palette.textDim, lift.value) }
    Row(
        modifier.fillMaxWidth().heightIn(min = 54.dp).plainFill(palette, lift)
            .drawBehind {
                drawPlainEdge(palette)
                if (progress == null) return@drawBehind
                val inset = 16.dp.toPx()
                val bar = Size(size.width - 2 * inset, 3.dp.toPx())
                val at = Offset(inset, size.height - 5.dp.toPx())
                val round = CornerRadius(bar.height / 2)
                drawRoundRect(text(), at, bar, round, alpha = 0.28f)
                if (progress > 0f) drawRoundRect(text(), at, Size(maxOf(bar.width * progress, bar.height), bar.height), round)
            }
            .pressable(tracker, wantsFocus, onFocus, onClick, requester)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                title, style = TextStyle(fontFamily = ShellFont, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                color = text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty()) BasicText(
                detail, style = TextStyle(fontFamily = ShellFont, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                color = dim, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        BasicText(
            value, Modifier.widthIn(max = 260.dp), style = TextStyle(fontFamily = ShellFont, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
            color = text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (opensPage) Icon(Next, 16.dp, colour = dim)
    }
}
