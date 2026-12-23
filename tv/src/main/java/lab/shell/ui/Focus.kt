package lab.shell.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Whether a view has focus, for views that draw themselves differently when focused. */
internal class FocusTracker {
    var isFocused by mutableStateOf(false)
        private set

    /** Tracks focus on the view it's applied to, calling [onFocus] each time the view gains focus. */
    fun modifier(onFocus: () -> Unit = {}): Modifier = Modifier.onFocusChanged {
        isFocused = it.isFocused
        if (it.isFocused) onFocus()
    }
}

@Composable
internal fun rememberFocusTracker() = remember { FocusTracker() }

/** How focused a view is, from 0 to 1, animated: read it while drawing, so focus animation only redraws. */
@Composable
internal fun FocusTracker.lift(): State<Float> = animateFloatAsState(if (isFocused) 1f else 0f, tween(FOCUS_MS), label = "lift")

internal const val FOCUS_MS = 160

/**
 * Coming into this group from the Sidebar lands on [landing] while it's [inView], not on whatever is nearest the Sidebar's
 * Section; coming from above or below lands on the nearest, as ever.
 */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.landsOn(landing: FocusRequester, inView: () -> Boolean): Modifier = focusProperties {
    enter = { if (it == FocusDirection.Right && inView()) landing else FocusRequester.Default }
}

/** Makes a view focusable and pressable with OK, and gives it focus whenever the screen state [wantsFocus] on it. */
@Composable
internal fun Modifier.pressable(
    tracker: FocusTracker,
    wantsFocus: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    requester: FocusRequester = remember { FocusRequester() },
): Modifier {
    LaunchedEffect(wantsFocus) { if (wantsFocus) runCatching { requester.requestFocus() } }
    return focusRequester(requester)
        .then(tracker.modifier(onFocus))
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
}

/**
 * The ring a focused picture gains: [accent], just outside its edge with [cornerRadius], as strong as [lift]. Drawn as a
 * stroked rounded shape, with no clip or alpha layer (ADR-0004).
 */
internal fun DrawScope.drawFocusRing(accent: Color, cornerRadius: Float, lift: Float) {
    if (lift <= 0.01f) return
    val ring = FocusRingWidth.toPx()
    drawRoundRect(
        accent, Offset(-ring / 2, -ring / 2), Size(size.width + ring, size.height + ring),
        CornerRadius(cornerRadius + ring / 2), Stroke(ring), alpha = lift,
    )
}

internal val FocusRingWidth = 3.dp
