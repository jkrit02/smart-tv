package lab.shell.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import android.text.format.DateFormat
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.delay
import lab.shell.document.PackageName
import lab.shell.home.ScreensaverPicture
import lab.shell.screen.Backdrop
import lab.shell.screen.ClockFormat
import lab.shell.screen.Focus
import lab.shell.screen.MAX_INPUT_NAME
import lab.shell.screen.MAX_SEARCH_TERM
import lab.shell.screen.MAX_TV_NAME
import lab.shell.screen.Opening
import lab.shell.screen.ReleaseNotes
import lab.shell.screen.Screen
import lab.shell.screen.Section
import lab.shell.screen.SettingsGroup
import lab.shell.screen.SettingsPage
import lab.shell.screen.Tile
import lab.shell.screen.UNNAMED_TV
import lab.shell.screen.ViewerAction
import lab.shell.screen.clockTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Everything here keeps to the GPU budget in ADR-0004: one opaque full-screen Backdrop draw (two while it
// fades), no elevation, no live blur, no offscreen alpha layers, no window background and no root fill.
// Values that animate are read only while drawing or in graphicsLayer blocks, so animation never recomposes.

private val SidebarCorner = 24.dp
private val SidebarSectionCorner = 12.dp

/**
 * The Shell's one screen: a thin drawing of [screen]. All decisions about what's shown live in screenState.
 * [images] gives the loaded image at an artwork link, or null while it's not loaded (the item is then drawn plain).
 * [appIcons] gives an App's own icon, or null while it's not loaded or for an App without one.
 * While [asking] isn't null the viewer is asked for it: [onTyped] is called with what they typed if they save it, and
 * [onAskingDone] once they're finished either way.
 * [releaseNotes] are shown while they aren't null, until [onReleaseNotesDone].
 * While [showsScreensaver], the Screensaver is over it all, with each [nextPicture].
 */
@Composable
fun ShellScreen(
    screen: Screen,
    images: (String) -> ImageBitmap?,
    onAction: (ViewerAction) -> Unit,
    onChoose: (Tile) -> Unit,
    appIcons: (PackageName) -> ImageBitmap? = { null },
    asking: Opening.Ask? = null,
    onTyped: (String) -> Unit = {},
    onAskingDone: () -> Unit = {},
    releaseNotes: List<ReleaseNotes>? = null,
    onReleaseNotesDone: () -> Unit = {},
    showsScreensaver: Boolean = false,
    nextPicture: suspend () -> ScreensaverPicture? = { null },
) {
    val backdropImage = when (val backdrop = screen.backdrop) {
        Backdrop.PlainInk -> null
        is Backdrop.Image -> images(backdrop.link)
    }
    // Read from its roles once per Theme, not per frame; a new one recomposes the screen once, with nothing animated.
    val palette = remember(screen.colourRoles) { Palette(screen.colourRoles) }
    val backdrop = rememberBackdropFade(backdropImage, palette.ink)
    CompositionLocalProvider(LocalPalette provides palette) {
        // The Shell stays as it was under the Screensaver, focus and all, but isn't drawn once it's covered.
        var covered by remember { mutableStateOf(false) }
        // No root fill: the Backdrop is the one opaque full-screen paint.
        Box(Modifier.fillMaxSize().drawWithContent { if (!covered) drawContent() }) {
            BackdropLayer(backdrop)
            Row(Modifier.fillMaxSize().padding(24.dp)) {
                Sidebar(screen, backdrop, onAction)
                Spacer(Modifier.width(28.dp))
                ContentPane(screen, images, appIcons, onAction, onChoose, Modifier.weight(1f))
            }
        }
        if (showsScreensaver) {
            Screensaver(screen.clock, screen.showsDate, screen.defaultBackdrop?.let(images), nextPicture, onCovered = { covered = it })
        }
        when (asking) {
            is Opening.NameTv -> TextDialog(
                "TV name", asking.current, "Leave it blank to use \u201c$UNNAMED_TV\u201d.", MAX_TV_NAME, "Save",
                KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done), onTyped, onAskingDone,
            )
            is Opening.NameInput -> TextDialog(
                "Name for ${asking.input.label}", asking.current, "Leave it blank to use \u201c${asking.input.label}\u201d.", MAX_INPUT_NAME, "Save",
                KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done), onTyped, onAskingDone,
            )
            Opening.TypeJellyfinAddress -> TextDialog(
                "Jellyfin address", "", "As in your browser, such as 192.168.1.50 or jellyfin.example.com.", MAX_ADDRESS, "Connect",
                KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done), onTyped, onAskingDone,
            )
            Opening.TypeSearch -> TextDialog(
                "Search", "", "A movie, a show or an app.", MAX_SEARCH_TERM, "Search",
                KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search), onTyped, onAskingDone,
            )
            null -> Unit
        }
        if (releaseNotes != null) ReleaseNotesDialog(releaseNotes, onReleaseNotesDone)
    }
}

@Composable
private fun BackdropLayer(backdrop: BackdropFade) {
    // Its own layer, so a fade re-records only this one draw, not the whole screen.
    Box(Modifier.fillMaxSize().graphicsLayer().drawBehind { backdrop.drawBackdrop(this) })
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Sidebar(screen: Screen, backdrop: BackdropFade, onAction: (ViewerAction) -> Unit) {
    val chosenSection = screen.chosenSection
    val focus = screen.focus
    val requesters = remember { Section.entries.associateWith { FocusRequester() } }
    val chosen = requesters.getValue(chosenSection)
    val palette = LocalPalette.current
    // Puts focus where the screen state says, e.g. back on a Sidebar item when the focused item disappears.
    LaunchedEffect(focus) { if (focus is Focus.OnSidebar) runCatching { requesters.getValue(focus.section).requestFocus() } }

    Column(
        Modifier.width(180.dp).fillMaxHeight()
            .glass(backdrop)
            // Coming back into the Sidebar lands on the chosen Section, not whichever is nearest.
            .focusProperties { enter = { chosen } }
            .focusGroup()
            .padding(14.dp),
    ) {
        Column(Modifier.padding(start = 10.dp, top = 2.dp)) {
            Clock(screen.clock, screen.showsDate)
            BasicText(screen.tvName, style = TextStyle(palette.textDim, 15.sp, FontWeight.Medium, fontFamily = ShellFont), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (screen.turnsOffIn != null) {
                BasicText("Off in ${screen.turnsOffIn} min", style = TextStyle(palette.text, 15.sp, FontWeight.Medium, fontFamily = ShellFont), maxLines = 1)
            }
        }
        Spacer(Modifier.height(22.dp))
        screen.sections.forEach { section ->
            SidebarSection(
                section,
                chosen = section == chosenSection,
                marked = screen.updateWaiting && section == Section.Settings,
                modifier = Modifier.focusRequester(requesters.getValue(section)),
                onFocus = { onAction(ViewerAction.FocusSection(section)) },
            )
        }
    }
}

/**
 * Frosted glass without a live blur: draws the part of the already blurred Backdrop that lies under it,
 * crossfading with the Backdrop, then one merged tint. The Backdrop is darkened towards `ink` (for a light Theme,
 * lightened), so the tint is a light one ([Palette.sidebar]) that sets the glass a little apart from what's around it.
 * Rounded by drawing rounded shapes rather than by clipping, like the tiles: no clip layer (ADR-0004).
 */
@Composable
private fun Modifier.glass(backdrop: BackdropFade): Modifier {
    val place = remember { GlassPlace() }
    val palette = LocalPalette.current
    val edge = remember(palette) {
        Brush.verticalGradient(listOf(palette.glass.copy(alpha = GlassEdgeTopAlpha), palette.glass.copy(alpha = GlassEdgeBottomAlpha)))
    }
    return this
        .onGloballyPositioned { place.topLeft = it.positionInRoot(); place.rootSize = it.findRootCoordinates().size.toSize() }
        .drawBehind {
            val corner = CornerRadius(SidebarCorner.toPx())
            val rootSize = place.rootSize
            if (rootSize.width > 0f && rootSize.height > 0f) {
                backdrop.drawUnder(this, place.topLeft, rootSize, corner)
            } else {
                drawRoundRect(palette.ink, cornerRadius = corner)
            }
            drawRoundRect(palette.sidebar, cornerRadius = corner)
        }
        .border(1.dp, edge, RoundedCornerShape(SidebarCorner))
}

/** Where the glass sits on screen: written in layout, read in draw, so it redraws (once) when first placed. */
private class GlassPlace {
    var topLeft by mutableStateOf(Offset.Zero)
    var rootSize by mutableStateOf(Size.Zero)
}

// The glass's edge, top to bottom: the `glass` colour, this strong.
private const val GlassEdgeTopAlpha = 0.28f
private const val GlassEdgeBottomAlpha = 0.06f

/** One Section in the Sidebar; [marked] with a dot when something in it waits for the viewer. */
@Composable
private fun SidebarSection(section: Section, chosen: Boolean, marked: Boolean, modifier: Modifier, onFocus: () -> Unit) {
    val focus = rememberFocusTracker()
    val palette = LocalPalette.current
    // How focused and how chosen it is animate, not its colours, so a new Theme's colours apply at once.
    val lift = focus.lift()
    val chosenness = animateFloatAsState(if (chosen) 1f else 0f, tween(FOCUS_MS), label = "chosenness")
    val fg = { lerp(lerp(palette.textDim, palette.text, chosenness.value), palette.ink, lift.value) }
    Box(
        modifier.fillMaxWidth().padding(vertical = 3.dp)
            // Drawn rather than clipped and filled: no clip layer, and the fade only redraws.
            .drawBehind {
                val l = lift.value
                if (l > 0f) drawRoundRect(palette.accent, cornerRadius = CornerRadius(SidebarSectionCorner.toPx()), alpha = l)
                // Accent on the glass, ink on the focused Section's accent pill, as its text goes.
                if (marked) drawCircle(lerp(palette.accent, palette.ink, l), 4.dp.toPx(), Offset(size.width - 18.dp.toPx(), size.height / 2))
            }
            .then(focus.modifier(onFocus))
            .focusable()
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        BasicText(section.name, style = TextStyle(fontFamily = ShellFont, fontSize = 18.sp, fontWeight = FontWeight.SemiBold), color = fg)
    }
}

@Composable
private fun ContentPane(
    screen: Screen,
    images: (String) -> ImageBitmap?,
    appIcons: (PackageName) -> ImageBitmap?,
    onAction: (ViewerAction) -> Unit,
    onChoose: (Tile) -> Unit,
    modifier: Modifier,
) {
    val section = screen.chosenSection
    val palette = LocalPalette.current
    Column(modifier) {
        BasicText(
            screen.heading.title, style = TextStyle(palette.text, 38.sp, FontWeight.Bold, fontFamily = ShellFont, letterSpacing = (-0.6).sp, lineHeight = 44.sp),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (screen.heading.detail.isNotEmpty()) BasicText(
            screen.heading.detail, style = TextStyle(palette.textDim, 16.sp, FontWeight.Medium, fontFamily = ShellFont, lineHeight = 22.sp),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        val wantsFocus = { tile: Tile -> screen.focus == Focus.OnTile(section, tile.key) }
        val onFocus = remember(onAction) { { tile: Tile -> onAction(ViewerAction.FocusTile(tile.key)) } }
        Spacer(Modifier.height(22.dp))
        when {
            section == Section.Search -> SearchPane(screen.contentPane, screen.inViewKey, wantsFocus, onFocus, onChoose, Modifier.weight(1f, fill = false))
            section == Section.Apps && screen.contentPane.first() !is Tile.Placeholder ->
                key(screen.page) { AppsGrid(screen, appIcons, wantsFocus, onFocus, onChoose, Modifier.weight(1f, fill = false)) }
            section == Section.Settings -> key(screen.page) { Settings(screen, wantsFocus, onFocus, onChoose, Modifier.weight(1f, fill = false)) }
            screen.rows.isNotEmpty() -> TileRows(screen.rows, screen.inViewKey, images, wantsFocus, onFocus, onChoose, Modifier.weight(1f, fill = false))
            else -> ShelfAndButtons(screen, images, wantsFocus, onFocus, onChoose, Modifier.weight(1f, fill = false))
        }
    }
}

/**
 * Settings or one of its pages: a list of settings, one to a line, the groups a little apart, or for the Themes a grid. It
 * scrolls.
 */
@Composable
private fun Settings(screen: Screen, wantsFocus: (Tile) -> Boolean, onFocus: (Tile) -> Unit, onChoose: (Tile) -> Unit, modifier: Modifier) {
    val tiles = screen.contentPane
    val landing = remember { FocusRequester() }
    val requester = @Composable { tile: Tile -> remember { FocusRequester() }.let { if (tile.key == screen.inViewKey) landing else it } }
    // Room for the Themes' focus ring on every side.
    Column(
        modifier.offset(x = -FocusRingWidth).landsOn(landing) { true }.focusGroup().verticalScroll(rememberScrollState()).padding(FocusRingWidth),
        verticalArrangement = Arrangement.spacedBy(SettingGap),
    ) {
        if (screen.page == SettingsPage.Themes) {
            tiles.filterIsInstance<Tile.Theme>().chunked(THEMES_ACROSS).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    line.forEach { key(it.key) { ThemeButton(it, wantsFocus(it), { onFocus(it) }, { onChoose(it) }, requester(it)) } }
                }
                Spacer(Modifier.height(16.dp - SettingGap))
            }
        }
        tiles.forEachIndexed { i, tile ->
            key(tile.key) {
                val apart = i > 0 && tile.group != tiles[i - 1].group
                val place = Modifier.padding(top = if (apart) GroupGap - SettingGap else 0.dp)
                when (tile) {
                    is Tile.Setting -> SettingRow(tile, wantsFocus(tile), { onFocus(tile) }, { onChoose(tile) }, requester(tile), place)
                    is Tile.Update -> UpdateRow(tile, wantsFocus(tile), { onFocus(tile) }, { onChoose(tile) }, requester(tile), place)
                    is Tile.Placeholder -> PlainButton(tile, ButtonHeight, showIcon = false, wantsFocus(tile), { onFocus(tile) }, { onChoose(tile) }, requester(tile))
                    else -> Unit
                }
            }
        }
    }
}

private val Tile.group: SettingsGroup?
    get() = when (this) {
        is Tile.Setting -> group
        // With the Shell's other settings at the end; an update waiting is first, apart from them.
        is Tile.Update -> SettingsGroup.App
        else -> null
    }

private const val THEMES_ACROSS = 3
private val SettingGap = 6.dp
private val GroupGap = 20.dp
private const val MAX_ADDRESS = 200

/**
 * Home, or a Section with nothing in it: Continue Watching as a shelf, if there is any, and the rest as plain buttons under
 * it.
 */
@Composable
private fun ShelfAndButtons(
    screen: Screen,
    images: (String) -> ImageBitmap?,
    wantsFocus: (Tile) -> Boolean,
    onFocus: (Tile) -> Unit,
    onChoose: (Tile) -> Unit,
    modifier: Modifier,
) {
    val watching = remember(screen.contentPane) { screen.contentPane.filterIsInstance<Tile.ContinueWatching>() }
    val buttons = remember(screen.contentPane) { screen.contentPane.filterNot { it is Tile.ContinueWatching } }
    BoxWithConstraints(modifier) {
        val room = maxHeight
        val shelfHeight = when {
            watching.isEmpty() -> 0.dp
            buttons.isEmpty() -> minOf(room, WatchShelfHeight)
            else -> (room - ShelfGap - ButtonHeight).coerceIn(LeastShelfHeight, HomeShelfHeight)
        }
        Column {
            if (watching.isNotEmpty()) Shelf(watching, screen.openOnShelf, shelfHeight, images, wantsFocus, onFocus, onChoose)
            if (buttons.isNotEmpty()) {
                if (watching.isNotEmpty()) Spacer(Modifier.height(ShelfGap))
                val left = if (watching.isEmpty()) ButtonHeight else room - shelfHeight - ShelfGap
                val across = buttons.size.coerceIn(3, 4)
                // Under a shelf there's room for one tall line of buttons or two low ones; more scroll.
                val height = when {
                    watching.isNotEmpty() && buttons.size > across -> ((left - ButtonGap) / 2).coerceIn(LeastButtonHeight, ButtonHeight)
                    else -> left.coerceIn(LeastButtonHeight, ButtonHeight)
                }
                val landing = remember { FocusRequester() }
                val grid = rememberLazyGridState()
                val landingKey by rememberUpdatedState(screen.inViewKey)
                LazyVerticalGrid(
                    GridCells.Fixed(if (buttons.first() is Tile.Placeholder) 1 else across),
                    Modifier.landsOn(landing) { grid.layoutInfo.visibleItemsInfo.any { it.key == landingKey } }.focusGroup(),
                    state = grid,
                    horizontalArrangement = Arrangement.spacedBy(ButtonGap), verticalArrangement = Arrangement.spacedBy(ButtonGap),
                ) {
                    items(buttons, key = { it.key }) { tile ->
                        PlainButton(
                            tile, height, showIcon = true, wantsFocus(tile), { onFocus(tile) }, { onChoose(tile) },
                            requester = remember { FocusRequester() }.let { if (tile.key == screen.inViewKey) landing else it },
                        )
                    }
                }
            }
        }
    }
}

private val HomeShelfHeight = 270.dp
private val WatchShelfHeight = 320.dp
private val LeastShelfHeight = 130.dp
private val ShelfGap = 28.dp
private val ButtonHeight = 102.dp
private val LeastButtonHeight = 36.dp
internal val ButtonGap = 12.dp

/** The time now, near enough for a clock. */
@Composable
internal fun rememberNow(): State<Date> {
    val now = remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now.value = Date(); delay(15_000) } }
    return now
}

/** [now]'s date, its parts in the order the TV's language puts them, e.g. "Tue 22 Dec". */
@Composable
internal fun dateText(now: Date, locale: Locale): String {
    val pattern = remember(locale) { DateFormat.getBestDateTimePattern(locale, "EEEdMMM") }
    return SimpleDateFormat(pattern, locale).format(now)
}

@Composable
private fun Clock(format: ClockFormat, showsDate: Boolean) {
    val now by rememberNow()
    val palette = LocalPalette.current
    val locale = Locale.getDefault()
    val time = clockTime(now, format, locale)
    Row {
        BasicText(time.digits, Modifier.alignByBaseline(), style = TextStyle(palette.text, 42.sp, FontWeight.SemiBold, fontFamily = ShellFont, letterSpacing = (-1).sp, fontFeatureSettings = "tnum"), maxLines = 1)
        if (time.half != null) {
            BasicText(time.half, Modifier.alignByBaseline().padding(start = 5.dp), style = TextStyle(palette.textDim, 17.sp, FontWeight.SemiBold, fontFamily = ShellFont), maxLines = 1)
        }
    }
    if (showsDate) {
        BasicText(dateText(now, locale), style = TextStyle(palette.text, 15.sp, FontWeight.Medium, fontFamily = ShellFont), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
