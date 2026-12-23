package lab.shell.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lab.shell.screen.Tile

/** The Search Section: the box to type in, and under it what was found, which scrolls. */
@Composable
internal fun SearchPane(
    tiles: List<Tile>,
    inViewKey: String,
    wantsFocus: (Tile) -> Boolean,
    onFocus: (Tile) -> Unit,
    onChoose: (Tile) -> Unit,
    modifier: Modifier,
) {
    val box = remember(tiles) { tiles.firstNotNullOf { it as? Tile.SearchBox } }
    val found = remember(tiles) { tiles.filterNot { it is Tile.SearchBox } }
    val landing = remember { FocusRequester() }
    // Another search starts at its first results, however far the one before was scrolled.
    val grid = key(box.term) { rememberLazyGridState() }
    val landingKey by rememberUpdatedState(inViewKey)
    Column(
        modifier.landsOn(landing) { landingKey == box.key || grid.layoutInfo.visibleItemsInfo.any { it.key == landingKey } }.focusGroup(),
    ) {
        @Composable
        fun requesterOf(tile: Tile) = remember { FocusRequester() }.let { if (tile.key == inViewKey) landing else it }
        SearchField(box, wantsFocus(box), { onFocus(box) }, { onChoose(box) }, requesterOf(box))
        Spacer(Modifier.height(20.dp))
        LazyVerticalGrid(
            GridCells.Fixed(FOUND_ACROSS), Modifier.focusGroup(), state = grid,
            horizontalArrangement = Arrangement.spacedBy(ButtonGap), verticalArrangement = Arrangement.spacedBy(ButtonGap),
        ) {
            items(found, key = { it.key }) { tile ->
                val (kind, name) = when (tile) {
                    is Tile.Found -> tile.detail to tile.item.title
                    is Tile.Launch -> "App" to tile.launchTile.title
                    else -> "" to tile.key
                }
                FoundButton(kind, name, wantsFocus(tile), { onFocus(tile) }, { onChoose(tile) }, requesterOf(tile))
            }
        }
    }
}

private const val FOUND_ACROSS = 3

/** Something found: its [name] under a small line of what [kind] of thing it is. */
@Composable
private fun FoundButton(kind: String, name: String, wantsFocus: Boolean, onFocus: () -> Unit, onClick: () -> Unit, requester: FocusRequester) {
    val tracker = rememberFocusTracker()
    val lift = tracker.lift()
    val palette = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().height(66.dp).plainFill(palette, lift).drawBehind { drawPlainEdge(palette) }
            .pressable(tracker, wantsFocus, onFocus, onClick, requester).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        BasicText(
            kind, style = TextStyle(fontFamily = ShellFont, fontSize = 14.sp, fontWeight = FontWeight.Medium),
            color = { palette.onPlain(palette.textDim, lift.value) }, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            name, style = TextStyle(fontFamily = ShellFont, fontSize = 19.sp, fontWeight = FontWeight.Bold),
            color = { palette.onPlain(palette.text, lift.value) }, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Looks like a box to type in, but OK opens the one with the keyboard ([TextDialog]). */
@Composable
private fun SearchField(tile: Tile.SearchBox, wantsFocus: Boolean, onFocus: () -> Unit, onClick: () -> Unit, requester: FocusRequester) {
    val tracker = rememberFocusTracker()
    val lift = tracker.lift()
    val palette = LocalPalette.current
    val blank = tile.term.isEmpty()
    val colour = if (blank) palette.textDim else palette.text
    Row(
        Modifier.fillMaxWidth().height(60.dp).plainFill(palette, lift).drawBehind { drawPlainEdge(palette) }
            .pressable(tracker, wantsFocus, onFocus, onClick, requester).padding(horizontal = 18.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(Magnifier, 24.dp) { palette.onPlain(colour, lift.value) }
        BasicText(
            if (blank) "Movie, show or app" else tile.term,
            style = TextStyle(fontFamily = ShellFont, fontSize = 20.sp, fontWeight = if (blank) FontWeight.Medium else FontWeight.Bold),
            color = { palette.onPlain(colour, lift.value) }, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
