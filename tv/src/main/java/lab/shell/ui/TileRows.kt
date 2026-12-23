package lab.shell.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lab.shell.screen.Tile
import lab.shell.screen.TileRow

/**
 * The Watch Section: [rows] of pictures, each under its title and scrolling sideways as focus moves along it. There's room
 * for two; the rows slide up and down so the one with [inViewKey] is whole, title and all.
 */
@Composable
internal fun TileRows(
    rows: List<TileRow>,
    inViewKey: String,
    images: (String) -> ImageBitmap?,
    wantsFocus: (Tile) -> Boolean,
    onFocus: (Tile) -> Unit,
    onChoose: (Tile) -> Unit,
    modifier: Modifier,
) {
    val inView = rows.indexOfFirst { row -> row.tiles.any { it.key == inViewKey } }.coerceAtLeast(0)
    // Which row is at the top: between two while they slide. Read only in layout.
    val top = animateFloatAsState(inView.toFloat(), tween(SLIDE_MS), label = "topRow")
    val landing = remember { FocusRequester() }
    val lists = remember { HashMap<String, LazyListState>() }
    val landingRow by rememberUpdatedState(rows[inView].title)
    val landingKey by rememberUpdatedState(inViewKey)
    Layout(
        content = {
            rows.forEach { row ->
                key(row.title) {
                    val list = remember { lists.getOrPut(row.title) { LazyListState() } }
                    PictureRow(row, list, inViewKey, landing, images, wantsFocus, onFocus, onChoose)
                }
            }
        },
        modifier = modifier
            .landsOn(landing) { lists[landingRow]?.layoutInfo?.visibleItemsInfo.orEmpty().any { it.key == landingKey } }
            .focusGroup()
            // A plain rectangle, so no clip layer; a little larger than the rows, for the focus ring.
            .drawWithContent {
                val room = FocusRingWidth.toPx()
                clipRect(-room, -room, size.width + room, size.height + room) { this@drawWithContent.drawContent() }
            },
    ) { measurables, constraints ->
        val pitch = (RowHeight + RowGap).roundToPx()
        val length = pitch * measurables.size - RowGap.roundToPx()
        val height = minOf(length, constraints.maxHeight)
        val slide = (top.value * pitch).coerceIn(0f, (length - height).toFloat()).toInt()
        val placeables = measurables.map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
        layout(constraints.maxWidth, height) {
            placeables.forEachIndexed { i, placeable -> placeable.place(0, i * pitch - slide) }
        }
    }
}

@Composable
private fun PictureRow(
    row: TileRow,
    list: LazyListState,
    inViewKey: String,
    landing: FocusRequester,
    images: (String) -> ImageBitmap?,
    wantsFocus: (Tile) -> Boolean,
    onFocus: (Tile) -> Unit,
    onChoose: (Tile) -> Unit,
) {
    val palette = LocalPalette.current
    Column {
        BasicText(
            row.title, Modifier.height(RowTitleHeight), maxLines = 1,
            style = TextStyle(palette.text, 17.sp, FontWeight.SemiBold, fontFamily = ShellFont, lineHeight = 22.sp),
        )
        // Each picture has room for its focus ring around it, which scrolls into view with it.
        LazyRow(Modifier.offset(x = -FocusRingWidth).focusGroup(), list, horizontalArrangement = Arrangement.spacedBy(12.dp - FocusRingWidth * 2)) {
            items(row.tiles, key = { it.key }) { tile ->
                Picture(
                    tile, tile.artwork?.let { images(it.tile) }, wantsFocus(tile), { onFocus(tile) }, { onChoose(tile) },
                    requester = remember { FocusRequester() }.let { if (tile.key == inViewKey) landing else it },
                )
            }
        }
    }
}

/**
 * One item: a Poster upright, a Continue Watching item wide with how much of it has been watched. Its title is on it unless
 * its cover has it already. Drawn as rounded shapes, with no clip layer (ADR-0004).
 */
@Composable
private fun Picture(tile: Tile, art: ImageBitmap?, wantsFocus: Boolean, onFocus: () -> Unit, onClick: () -> Unit, requester: FocusRequester) {
    val tracker = rememberFocusTracker()
    val lift = tracker.lift()
    val palette = LocalPalette.current
    val watching = tile as? Tile.ContinueWatching
    val poster = (tile as? Tile.InLibrary)?.poster
    val title = watching?.item?.title ?: poster?.title.orEmpty()
    val width = if (watching != null) WideWidth else PosterWidth
    val size = with(LocalDensity.current) { Size(width.toPx(), PictureHeight.toPx()) }
    val brush = remember(art, size) { art?.let { coverBrush(it, size) } }
    val titled = art == null || poster?.hasCover != true
    // Under the title, so it reads over any artwork: `ink` as strong as a spine's, fading out upwards.
    val scrim = remember(palette) {
        val under = palette.ink.copy(alpha = palette.spineScrimAlpha)
        Brush.verticalGradient(0f to palette.ink.copy(alpha = 0f), 0.6f to under, 1f to under)
    }
    Box(
        Modifier.pressable(tracker, wantsFocus, onFocus, onClick, requester)
            .padding(FocusRingWidth)
            .size(width, PictureHeight)
            .semantics { contentDescription = title }
            .drawBehind {
                val corner = CornerRadius(PictureCorner.toPx())
                if (brush != null) drawRoundRect(brush, cornerRadius = corner) else drawRoundRect(palette.panel, cornerRadius = corner)
                if (titled && brush != null) drawRoundRect(scrim, cornerRadius = corner)
                if (watching != null) {
                    val inset = 10.dp.toPx()
                    val bar = Size(this.size.width - 2 * inset, 5.dp.toPx())
                    val at = Offset(inset, this.size.height - inset - bar.height)
                    val round = CornerRadius(bar.height / 2)
                    drawRoundRect(palette.ink, at, bar, round, alpha = 0.6f)
                    if (watching.progress > 0f) drawRoundRect(palette.text, at, bar.copy(width = maxOf(bar.width * watching.progress, bar.height)), round)
                }
                drawFocusRing(palette.accent, corner.x, lift.value)
            }
            .padding(start = 10.dp, end = 10.dp, bottom = if (watching != null) 22.dp else 10.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        if (titled) {
            BasicText(
                title, style = TextStyle(palette.text, 16.sp, FontWeight.Bold, fontFamily = ShellFont, lineHeight = 19.sp),
                maxLines = if (watching != null) 1 else 4, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val SLIDE_MS = 260
private val PictureHeight = 162.dp
private val PosterWidth = 108.dp
private val WideWidth = 288.dp
private val PictureCorner = 10.dp
private val RowTitleHeight = 24.dp
private val RowHeight = RowTitleHeight + PictureHeight + FocusRingWidth * 2
private val RowGap = 14.dp
