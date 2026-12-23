package lab.shell.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Asks for [title] with the TV's own keyboard, starting from [current] and with [hint] under it, at the top of the screen as
 * the keyboard covers the foot of it. The keyboard's Done, or Search, does as the button [save] does; Back closes the keyboard, then
 * leaves it all as it was. It's a window of its own, so the Shell under it keeps its focus, and drawn only while it's open
 * (ADR-0004).
 */
@Composable
internal fun TextDialog(
    title: String,
    current: String,
    hint: String,
    maxLength: Int,
    save: String,
    keyboardOptions: KeyboardOptions,
    onTyped: (String) -> Unit,
    onDone: () -> Unit,
) {
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val palette = LocalPalette.current
        var text by remember { mutableStateOf(TextFieldValue(current, TextRange(current.length))) }
        val field = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        val focus = LocalFocusManager.current
        val onSave = { onTyped(text.text); onDone() }
        LaunchedEffect(Unit) {
            field.requestFocus()
            keyboard?.show()
        }
        Box(Modifier.fillMaxSize().padding(top = 40.dp), Alignment.TopCenter) {
            Column(
                Modifier.width(460.dp).background(palette.ink, RoundedCornerShape(18.dp))
                    .border(1.dp, palette.textDim.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BasicText(title, style = TextStyle(palette.text, 24.sp, FontWeight.Bold, fontFamily = ShellFont))
                BasicTextField(
                    text, { if (it.text.length <= maxLength) text = it },
                    Modifier.fillMaxWidth().focusRequester(field)
                        // The keyboard takes the remote's arrows while it's open. Once it's closed, Down goes on to Save: a text
                        // field of one line would keep it for its cursor, from any remote the TV doesn't call a D-pad.
                        .onPreviewKeyEvent { (it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown) && focus.moveFocus(FocusDirection.Down) }
                        .border(2.dp, palette.accent, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                    textStyle = TextStyle(palette.text, 20.sp, FontWeight.SemiBold, fontFamily = ShellFont),
                    cursorBrush = SolidColor(palette.accent), singleLine = true,
                    keyboardOptions = keyboardOptions,
                    keyboardActions = KeyboardActions { onSave() },
                )
                BasicText(
                    hint,
                    style = TextStyle(palette.textDim, 15.sp, FontWeight.Medium, fontFamily = ShellFont),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DialogButton(save, Modifier.weight(1f), onSave)
                    DialogButton("Cancel", Modifier.weight(1f), onDone)
                }
            }
        }
    }
}

@Composable
private fun DialogButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    val tracker = rememberFocusTracker()
    val lift = tracker.lift()
    val palette = LocalPalette.current
    Box(modifier.plainFill(palette, lift).pressable(tracker, wantsFocus = false, {}, onClick).padding(vertical = 11.dp), Alignment.Center) {
        BasicText(label, style = TextStyle(fontFamily = ShellFont, fontSize = 17.sp, fontWeight = FontWeight.Bold), color = { palette.onPlain(palette.text, lift.value) })
    }
}
