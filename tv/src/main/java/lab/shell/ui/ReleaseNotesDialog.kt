package lab.shell.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import lab.shell.screen.ReleaseNotes

/**
 * What each of [releases] changed, newest first, one focusable block a release. Up and Down first scroll through a block
 * that is taller than the list, then move on to the next. Back closes it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReleaseNotesDialog(releases: List<ReleaseNotes>, onDone: () -> Unit) {
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val palette = LocalPalette.current
        val first = remember { FocusRequester() }
        val list = rememberLazyListState()
        val scope = rememberCoroutineScope()
        var focused by remember { mutableIntStateOf(0) }
        var scrolling by remember { mutableStateOf<Job?>(null) }
        LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

        /** Scrolls the focused block, if more of it lies that way. A held key waits for each step, so it scrolls evenly. */
        fun onKey(event: KeyEvent): Boolean {
            val down = when (event.key) {
                Key.DirectionDown -> true
                Key.DirectionUp -> false
                else -> return false
            }
            if (event.type != KeyEventType.KeyDown) return false
            if (event.nativeKeyEvent.repeatCount > 0 && scrolling?.isActive == true) return true
            val block = list.layoutInfo.visibleItemsInfo.find { it.index == focused } ?: return false
            val distance = scrollWithin(block.offset, block.size, list.layoutInfo.viewportEndOffset, down)
            if (distance == 0) return false
            scrolling = scope.launch { list.animateScrollBy(distance.toFloat(), tween(SCROLL_MS)) }
            return true
        }

        Box(Modifier.fillMaxSize().padding(vertical = 36.dp), Alignment.Center) {
            Column(
                Modifier.width(600.dp).fillMaxHeight().background(palette.ink, RoundedCornerShape(18.dp))
                    .border(1.dp, palette.textDim.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(start = 22.dp, top = 20.dp, end = 22.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BasicText("What's new", style = TextStyle(palette.text, 24.sp, FontWeight.Bold, fontFamily = ShellFont))
                // A TV's own spec puts a focused view a third of the way down, which would skip the end of a tall block on the way up.
                CompositionLocalProvider(LocalBringIntoViewSpec provides NearestEdge) {
                    LazyColumn(Modifier.weight(1f).onPreviewKeyEvent(::onKey), list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(releases, key = { _, release -> release.version }) { i, release ->
                            Release(release, if (i == 0) Modifier.focusRequester(first) else Modifier, onFocus = { focused = i })
                        }
                    }
                }
                BasicText("Back to close", style = TextStyle(palette.textDim, 14.sp, FontWeight.Medium, fontFamily = ShellFont))
            }
        }
    }
}

/**
 * How far one press of Down, or of Up if not [down], scrolls a block at [offset] of height [size] in a list of height
 * [viewport]: most of the list's height, but not past the block's end. 0 if there's no more of it that way.
 */
internal fun scrollWithin(offset: Int, size: Int, viewport: Int, down: Boolean): Int {
    val step = viewport * 3 / 5
    return if (down) (offset + size - viewport).coerceIn(0, step) else offset.coerceIn(-step, 0)
}

private const val SCROLL_MS = 220

/** Scrolls a focused view only as far as it takes to see it, from whichever side it comes. */
@OptIn(ExperimentalFoundationApi::class)
private val NearestEdge = object : BringIntoViewSpec {}

@Composable
private fun Release(release: ReleaseNotes, modifier: Modifier, onFocus: () -> Unit) {
    val tracker = rememberFocusTracker()
    val lift = tracker.lift()
    val palette = LocalPalette.current
    Column(
        modifier.fillMaxWidth().plainFill(palette, lift).then(tracker.modifier(onFocus)).focusable().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            "Version ${release.version}", style = TextStyle(fontFamily = ShellFont, fontSize = 18.sp, fontWeight = FontWeight.Bold),
            color = { palette.onPlain(palette.text, lift.value) },
        )
        release.changes.forEach {
            BasicText(
                "\u2022  $it", style = TextStyle(fontFamily = ShellFont, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 21.sp),
                color = { palette.onPlain(palette.textDim, lift.value) },
            )
        }
    }
}
