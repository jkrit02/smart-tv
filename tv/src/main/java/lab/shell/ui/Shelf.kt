package lab.shell.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lab.shell.screen.Tile

/**
 * Continue Watching as a shelf: every item stands as a narrow spine with its title running down it, but the one with
 * [openKey], which is open at 16:9. Moving focus along closes one as it opens the next, so the shelf's length never changes;
 * one longer than the screen slides to keep the open item in view with its neighbours beside it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Shelf(
    items: List<Tile.ContinueWatching>,
    openKey: String?,
    height: Dp,
    images: (String) -> ImageBitmap?,
    wantsFocus: (Tile) -> Boolean,
    onFocus: (Tile) -> Unit,
    onChoose: (Tile) -> Unit,
) {
    val openIndex = items.indexOfFirst { it.key == openKey }.coerceAtLeast(0)
    // Where along the shelf it's open: between two items while one closes and the other opens. Read only in layout.
    val openAt = animateFloatAsState(openIndex.toFloat(), tween(OPEN_MS), label = "openAt")
    val openRequester = remember { FocusRequester() }
    val openWidth = height * 16 / 9

    Layout(
        content = {
            items.forEachIndexed { i, item ->
                key(item.key) {
                    Spine(
                        item, item.artwork?.let { images(it.tile) }, openWidth, height,
                        wantsFocus = wantsFocus(item), onFocus = { onFocus(item) }, onClick = { onChoose(item) },
                        requester = remember { FocusRequester() }.let { if (i == openIndex) openRequester else it },
                    )
                }
            }
        },
        modifier = Modifier.fillMaxWidth().height(height)
            // Coming to the shelf lands on the open item, not whichever spine is nearest.
            .focusProperties { enter = { openRequester } }
            .focusGroup()
            // A plain rectangle, so no clip layer; a little larger than the shelf, for the focus ring.
            .drawWithContent {
                val room = FocusRingWidth.toPx()
                clipRect(-room, -room, size.width + room, size.height + room) { this@drawWithContent.drawContent() }
            },
    ) { measurables, constraints ->
        val at = openAt.value.coerceIn(0f, (measurables.size - 1).coerceAtLeast(0).toFloat())
        val spine = SpineWidth.toPx()
        val step = spine + SpineGap.toPx()
        val grown = openWidth.toPx() - spine
        // Each item is as open as it's near to where the shelf is open, so together they're always exactly one open item.
        fun left(i: Int) = i * step + grown * (i - at).coerceIn(0f, 1f)
        val viewport = constraints.maxWidth.toFloat()
        val length = left(measurables.size) - SpineGap.toPx()
        val slide = (at * step - (viewport - openWidth.toPx()) / 2).coerceIn(0f, (length - viewport).coerceAtLeast(0f))
        val placeables = measurables.mapIndexed { i, measurable ->
            val width = left(i + 1) - left(i) - SpineGap.toPx()
            measurable.measure(Constraints.fixed(width.toInt(), constraints.maxHeight))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { i, placeable -> placeable.place((left(i) - slide).toInt(), 0) }
        }
    }
}

/**
 * One item on the shelf, drawn whole in one node whatever its width: the middle of its [art] as far as it's open, the
 * spine's cover of `ink` and title fading as it opens, and its progress. All rounded shapes drawn as such, so there's no
 * clip layer, and opening it builds no new shader or text (ADR-0004).
 */
@Composable
private fun Spine(
    item: Tile.ContinueWatching,
    art: ImageBitmap?,
    openWidth: Dp,
    height: Dp,
    wantsFocus: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    requester: FocusRequester,
) {
    val tracker = rememberFocusTracker()
    val lift = tracker.lift()
    val palette = LocalPalette.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val openSize = with(density) { Size(openWidth.toPx(), height.toPx()) }
    val artBrush = remember(art, openSize) { art?.let { coverBrush(it, openSize) } }
    val title = remember(item.item.title, height, density) {
        fun at(size: TextUnit) = measurer.measure(
            item.item.title, TextStyle(fontFamily = SpineFont, fontSize = size, fontWeight = FontWeight.Bold),
            TextOverflow.Ellipsis, softWrap = false, maxLines = 1,
            constraints = with(density) { Constraints(maxWidth = (height - SpineTitleTop - SpineTitleBottom).roundToPx()) },
        )
        // A long title is smaller, down to what still reads from the sofa, before it's cut short.
        SpineTitleSizes.asSequence().map(::at).let { sizes -> sizes.firstOrNull { !it.hasVisualOverflow } ?: at(SpineTitleSizes.last()) }
    }
    Box(
        Modifier
            .semantics { contentDescription = item.item.title }
            .drawBehind {
                val spine = SpineWidth.toPx()
                val open = ((size.width - spine) / (openSize.width - spine)).coerceIn(0f, 1f)
                val corner = CornerRadius(SpineCorner.toPx())
                if (artBrush != null) {
                    // The art stays put, centred, while the spine opens over it.
                    val hidden = (openSize.width - size.width) / 2
                    translate(-hidden) { drawRoundRect(artBrush, Offset(hidden, 0f), size, corner) }
                } else {
                    drawRoundRect(palette.panel, cornerRadius = corner)
                }
                if (open < 1f) {
                    if (artBrush != null) drawRoundRect(palette.ink, cornerRadius = corner, alpha = palette.spineScrimAlpha * (1f - open))
                    translate((size.width + title.size.height) / 2, SpineTitleTop.toPx()) {
                        rotate(90f, Offset.Zero) { drawText(title, palette.text, alpha = 1f - open) }
                    }
                }
                val inset = 10.dp.toPx()
                val bar = Size(size.width - 2 * inset, 5.dp.toPx())
                val at = Offset(inset, size.height - inset - bar.height)
                val round = CornerRadius(bar.height / 2)
                // Its track is ink, so the bar reads over any artwork.
                drawRoundRect(palette.ink, at, bar, round, alpha = 0.6f)
                if (item.progress > 0f) drawRoundRect(palette.text, at, bar.copy(width = maxOf(bar.width * item.progress, bar.height)), round)
                drawFocusRing(palette.accent, corner.x, lift.value)
            }
            .pressable(tracker, wantsFocus, onFocus, onClick, requester),
    )
}

private const val OPEN_MS = 260
private val SpineWidth = 66.dp
private val SpineGap = 9.dp
private val SpineCorner = 10.dp
private val SpineTitleSizes = listOf(23.sp, 20.sp, 18.sp)
private val SpineTitleTop = 16.dp
/** Room under a spine's title for its progress bar. */
private val SpineTitleBottom = 28.dp
