package lab.shell.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import lab.shell.screen.ReleaseNotes

/** What each of [releases] changed, newest first, one focusable block a release so the remote scrolls through them. Back closes it. */
@Composable
internal fun ReleaseNotesDialog(releases: List<ReleaseNotes>, onDone: () -> Unit) {
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val palette = LocalPalette.current
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
        Box(Modifier.fillMaxSize().padding(vertical = 36.dp), Alignment.Center) {
            Column(
                Modifier.width(600.dp).fillMaxHeight().background(palette.ink, RoundedCornerShape(18.dp))
                    .border(1.dp, palette.textDim.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(start = 22.dp, top = 20.dp, end = 22.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BasicText("What's new", style = TextStyle(palette.text, 24.sp, FontWeight.Bold, fontFamily = ShellFont))
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(releases, key = { _, release -> release.version }) { i, release ->
                        Release(release, if (i == 0) Modifier.focusRequester(first) else Modifier)
                    }
                }
                BasicText("Back to close", style = TextStyle(palette.textDim, 14.sp, FontWeight.Medium, fontFamily = ShellFont))
            }
        }
    }
}

@Composable
private fun Release(release: ReleaseNotes, modifier: Modifier) {
    val tracker = rememberFocusTracker()
    val lift = tracker.lift()
    val palette = LocalPalette.current
    Column(
        modifier.fillMaxWidth().plainFill(palette, lift).then(tracker.modifier()).focusable().padding(horizontal = 16.dp, vertical = 12.dp),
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
