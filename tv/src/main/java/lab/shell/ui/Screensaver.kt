package lab.shell.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import lab.shell.home.ScreensaverPicture
import lab.shell.screen.ClockFormat
import lab.shell.screen.clockTime
import java.util.Date
import java.util.Locale

/** What the Screensaver shows for one turn: a [picture] with the clock at its foot, or with none the clock by itself. */
internal data class SaverTurn(val number: Int, val picture: ScreensaverPicture?)

/**
 * The Screensaver, over the whole Shell: art from the viewer's Media Server, one [nextPicture] after another, with the clock. While
 * there's none it's the clock alone, over [plain] (the Default Artwork's Backdrop) or the Theme's dark colour. What's bright
 * moves at every turn, so nothing burns in.
 *
 * It comes up over the Shell, and calls [onCovered] once nothing of the Shell is seen, so that it needn't be drawn (ADR-0004:
 * that leaves one full-screen draw, and two while pictures fade).
 */
@Composable
internal fun Screensaver(
    clock: ClockFormat,
    showsDate: Boolean,
    plain: ImageBitmap?,
    nextPicture: suspend () -> ScreensaverPicture?,
    onCovered: (Boolean) -> Unit,
) {
    val palette = LocalPalette.current
    // Dark in a light Theme too: a bright screen that nobody is using is a nuisance in the evening.
    val dark = if (palette.isLight) Color.Black else palette.ink
    val under by rememberUpdatedState(plain.takeUnless { palette.isLight })
    val pictures by rememberUpdatedState(nextPicture)
    val covered by rememberUpdatedState(onCovered)

    val cover = remember { Animatable(0f) }
    val fade = remember { BackdropFade(null, dark, PICTURE_FADE_MS) }
    var turn by remember { mutableStateOf<SaverTurn?>(null) }
    val textAlpha = remember { Animatable(0f) }

    KeepScreenOn()
    DisposableEffect(Unit) { onDispose { covered(false) } }
    LaunchedEffect(Unit) {
        coroutineScope {
            // Each picture is loaded during the turn before it.
            var loading = async { pictures() }
            cover.animateTo(1f, tween(COVER_MS, easing = LinearEasing))
            covered(true)
            while (true) {
                // One that's slow to come is shown a turn late rather than holding up the clock.
                val came = withTimeoutOrNull(PATIENCE_MS) { loading.await().let(::listOf) }
                textAlpha.animateTo(0f, tween(TEXT_FADE_MS))
                val picture = if (came == null) turn?.picture else came.single()
                turn = SaverTurn((turn?.number ?: -1) + 1, picture)
                if (came != null) loading = async { pictures() }
                fade.fadeTo(picture?.image ?: under)
                textAlpha.animateTo(1f, tween(TEXT_FADE_MS))
                delay(TURN_MS)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        // Its own layer, so a fade re-records only this one draw.
        Box(
            Modifier.fillMaxSize().graphicsLayer().drawBehind {
                if (cover.value < 1f) drawRect(dark, alpha = cover.value) else fade.drawBackdrop(this)
            },
        )
        turn?.let { SaverText(it, clock, showsDate, alpha = { textAlpha.value }) }
    }
}

/** The clock, and the title of the picture if there's one, for [turn], drawn as strongly as [alpha] says. */
@Composable
internal fun SaverText(turn: SaverTurn, clock: ClockFormat, showsDate: Boolean, alpha: () -> Float) {
    val now by rememberNow()
    val locale = Locale.getDefault()
    val time = clockTime(now, clock, locale)
    // White on any picture, as they're all darkened, and not quite white where it's alone in the dark.
    val bright = { Color.White.copy(alpha = alpha() * if (turn.picture == null) 0.85f else 1f) }
    val dim = { Color.White.copy(alpha = alpha() * 0.75f) }
    Box(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 36.dp)) {
        val places = if (turn.picture == null) PLAIN_PLACES else PICTURE_PLACES
        val place = places[turn.number % places.size]
        val shift = SHIFTS[turn.number / places.size % SHIFTS.size].dp
        Column(
            Modifier.align(place).offset(shift, -shift),
            horizontalAlignment = if (place.horizontalBias > 0.5f) Alignment.End else Alignment.Start,
        ) {
            Row {
                BasicText(
                    time.digits, Modifier.alignByBaseline(), color = bright, maxLines = 1,
                    style = TextStyle(fontFamily = ShellFont, fontSize = 88.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-2).sp, fontFeatureSettings = "tnum"),
                )
                if (time.half != null) {
                    BasicText(time.half, Modifier.alignByBaseline().padding(start = 8.dp), color = dim, maxLines = 1, style = TextStyle(fontFamily = ShellFont, fontSize = 30.sp, fontWeight = FontWeight.SemiBold))
                }
            }
            if (showsDate) BasicText(dateText(now, locale), color = bright, maxLines = 1, style = TextStyle(fontFamily = ShellFont, fontSize = 22.sp, fontWeight = FontWeight.Medium))
        }
        if (turn.picture != null) {
            BasicText(
                turn.picture.title,
                // Across from the clock.
                Modifier.align(BiasAlignment(-place.horizontalBias, 1f)).offset(shift, -shift).padding(bottom = 14.dp).widthIn(max = 420.dp),
                color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = ShellFont, fontSize = 20.sp, fontWeight = FontWeight.Medium),
            )
        }
    }
}

/** Keeps the TV from starting its own screensaver over this one for [KEEP_ON_MS]. After that the TV sleeps when it always would. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    LaunchedEffect(view) {
        view.keepScreenOn = true
        delay(KEEP_ON_MS)
        view.keepScreenOn = false
    }
    DisposableEffect(view) { onDispose { view.keepScreenOn = false } }
}

private const val COVER_MS = 800
private const val PICTURE_FADE_MS = 1_500
private const val TEXT_FADE_MS = 500
private const val TURN_MS = 30_000L
private const val PATIENCE_MS = 2_000L
private const val KEEP_ON_MS = 60 * 60_000L

/** Where the clock goes, turn by turn: on a picture along its foot, and by itself all over the screen. */
private val PICTURE_PLACES = listOf(BiasAlignment(-1f, 1f), BiasAlignment(1f, 1f))
private val PLAIN_PLACES = listOf(
    BiasAlignment(0f, 0f), BiasAlignment(-0.8f, 0.7f), BiasAlignment(0.7f, -0.6f), BiasAlignment(-0.5f, -0.8f), BiasAlignment(0.9f, 0.8f), BiasAlignment(-0.9f, 0f),
)

/** How far it's moved from there, in dp, each time round, so it's never quite where it was. */
private val SHIFTS = listOf(0, 10, -6, 4, -10, 7)
