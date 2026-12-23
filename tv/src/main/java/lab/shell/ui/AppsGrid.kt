package lab.shell.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lab.shell.document.Destination
import lab.shell.document.PackageName
import lab.shell.screen.Screen
import lab.shell.screen.SettingsPage
import lab.shell.screen.Tile
import lab.shell.screen.pageKey

/** The Apps Section, or a page of it that shows and hides Apps or turns them off: a grid of buttons, each with the App's own icon and its name. */
@Composable
internal fun AppsGrid(
    screen: Screen,
    appIcons: (PackageName) -> ImageBitmap?,
    wantsFocus: (Tile) -> Boolean,
    onFocus: (Tile) -> Unit,
    onChoose: (Tile) -> Unit,
    modifier: Modifier,
) {
    val landing = remember { FocusRequester() }
    val grid = rememberLazyGridState()
    val landingKey by rememberUpdatedState(screen.inViewKey)
    LazyVerticalGrid(
        GridCells.Fixed(APPS_ACROSS),
        modifier.landsOn(landing) { grid.layoutInfo.visibleItemsInfo.any { it.key == landingKey } }.focusGroup(),
        state = grid,
        horizontalArrangement = Arrangement.spacedBy(ButtonGap), verticalArrangement = Arrangement.spacedBy(ButtonGap),
    ) {
        items(screen.contentPane, key = { it.key }) { tile ->
            val requester = remember { FocusRequester() }.let { if (tile.key == screen.inViewKey) landing else it }
            when (tile) {
                is Tile.Launch -> {
                    val app = (tile.launchTile.destination as? Destination.App)?.packageName
                    AppButton(tile.launchTile.title, null, app?.let(appIcons), PlayScreen, false, wantsFocus(tile), { onFocus(tile) }, { onChoose(tile) }, requester)
                }
                is Tile.AppChoice -> AppButton(
                    tile.app.label, tile.detail, appIcons(tile.app.packageName), PlayScreen, tile.hidden,
                    wantsFocus(tile), { onFocus(tile) }, { onChoose(tile) }, requester,
                )
                is Tile.TurnOffChoice -> AppButton(
                    tile.choice.app.label, tile.detail, appIcons(tile.choice.app.packageName), PlayScreen, tile.choice.isOff,
                    wantsFocus(tile), { onFocus(tile) }, { onChoose(tile) }, requester,
                )
                is Tile.Setting -> AppButton(tile.title, tile.value, null, if (tile.key == pageKey(SettingsPage.TurnOffApps)) Power else Eye, false, wantsFocus(tile), { onFocus(tile) }, { onChoose(tile) }, requester)
                else -> Unit
            }
        }
    }
}

/** A button with [icon], or without one [glyph], then [name] and under it [note], if any. A [faded] one is for a hidden App. */
@Composable
private fun AppButton(
    name: String,
    note: String?,
    icon: ImageBitmap?,
    glyph: Path,
    faded: Boolean,
    wantsFocus: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    requester: FocusRequester,
) {
    val tracker = rememberFocusTracker()
    val lift = tracker.lift()
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(AppHeight).plainFill(palette, lift).pressable(tracker, wantsFocus, onFocus, onClick, requester)
            .padding(start = 12.dp, end = 14.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) {
            // Faded by its own paint, so with no alpha layer (ADR-0004).
            Spacer(
                Modifier.size(AppIconSize).drawBehind {
                    drawImage(icon, dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = if (faded) FADED else 1f, filterQuality = FilterQuality.Low)
                },
            )
        } else {
            // As wide as an icon, so the names line up.
            Icon(glyph, 32.dp, Modifier.padding(horizontal = (AppIconSize - 32.dp) / 2)) { palette.onPlain(if (faded) palette.textDim else palette.text, lift.value) }
        }
        Column {
            BasicText(
                name, style = TextStyle(fontFamily = ShellFont, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold),
                color = { palette.onPlain(if (faded) palette.textDim else palette.text, lift.value) },
                maxLines = if (note == null) 2 else 1, overflow = TextOverflow.Ellipsis,
            )
            if (note != null) {
                BasicText(
                    note, style = TextStyle(fontFamily = ShellFont, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                    color = { palette.onPlain(palette.textDim, lift.value) }, maxLines = 1,
                )
            }
        }
    }
}

private const val APPS_ACROSS = 3
private const val FADED = 0.4f
private val AppHeight = 72.dp

/** How big an App's icon is drawn, which is also the size it's loaded at. */
internal val AppIconSize = 44.dp
