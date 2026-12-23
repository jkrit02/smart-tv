package lab.shell

import android.content.Intent
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings.Secure
import android.provider.Settings.System
import android.util.Log
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lab.shell.screen.Opening
import lab.shell.screen.SettingsPage
import lab.shell.screen.HomeButton
import lab.shell.screen.HomeButtonAction
import lab.shell.screen.HomeSettings
import lab.shell.screen.AppToTurnOff
import lab.shell.screen.ViewerAction
import lab.shell.screen.ViewerState
import lab.shell.screen.key
import lab.shell.screen.ShellSettings
import lab.shell.screen.opens
import lab.shell.screen.releaseNotes
import lab.shell.screen.screenState
import lab.shell.screen.tvNameFrom
import androidx.compose.ui.graphics.ImageBitmap
import lab.shell.document.ShellRelease
import lab.shell.document.ThemeName
import lab.shell.home.MediaServerConnection
import lab.shell.home.MediaServerSetup
import lab.shell.home.JellyfinSignIn
import lab.shell.home.OnTheTv
import lab.shell.home.PlexSignIn
import lab.shell.home.Searching
import lab.shell.home.TvHome
import lab.shell.home.tvInputs
import lab.shell.tv.AppIcons
import lab.shell.tv.HomeButtonSwitch
import lab.shell.tv.HomeKeeper
import lab.shell.tv.IdleWatch
import lab.shell.tv.RefreshLoop
import lab.shell.tv.ThemeChoiceStore
import lab.shell.tv.ShellSettingsStore
import lab.shell.tv.StartGuard
import lab.shell.tv.homeButton
import lab.shell.tv.ShellUpdater
import lab.shell.tv.SleepTimerService
import lab.shell.tv.installedShell
import lab.shell.tv.installedApps
import lab.shell.tv.appsToTurnOff
import lab.shell.tv.openAppDetails
import lab.shell.tv.screensaverWait
import lab.shell.tv.open
import lab.shell.tv.openInMediaApp
import lab.shell.tv.openTvHomeDetails
import lab.shell.tv.openTvSettings
import lab.shell.ui.AppIconSize
import lab.shell.ui.ShellScreen
import lab.shell.ui.rescueScreen
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val onTheTv = mutableStateOf(OnTheTv(emptyList(), emptyList()))
    private val viewer = mutableStateOf(ViewerState())
    private val appIcons by lazy { AppIcons(packageManager, (AppIconSize.value * resources.displayMetrics.density).roundToInt()) }
    private var loadingIcons: Job? = null
    private val toTurnOff = mutableStateOf(emptyList<AppToTurnOff>())
    private val themeChoiceStore by lazy { ThemeChoiceStore(this) }
    /** The Theme the viewer chose in Settings, or null for the built-in one. */
    private var themeChoice: ThemeName? = null
    private val settingsStore by lazy { ShellSettingsStore(this) }
    /** What the viewer set in Settings, kept on the TV (ADR-0008). */
    private val settings = mutableStateOf(ShellSettings())
    /** What the Home button opens, read again as the Shell comes to the front and as the viewer turns its service off. */
    private val homeButton = mutableStateOf(HomeButton())
    private val homeButtonChanges = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            homeButton.value = homeButton(this@MainActivity)
        }
    }
    private val startGuard by lazy { StartGuard(this) }
    private var isRescue = false
    /** What the viewer is being asked to type, or null for nothing. */
    private val asking = mutableStateOf<Opening.Ask?>(null)
    /** What each release changed, bundled with the Shell so it needs no internet: read when it's first shown. */
    private val releaseNotes by lazy { releaseNotes(assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }) }
    private val showsReleaseNotes = mutableStateOf(false)
    private val refreshes = RefreshLoop(firstWaitMs = AFTER_RETURN_MS, intervalMs = REFRESH_INTERVAL_MS)

    /** Makes the home document and its Artwork (ADR-0006). */
    private val tvHome by lazy { TvHome(applicationContext, lifecycleScope, onChange = refreshes::refreshNow) }

    /** The home document and Artwork as they are now. Until the first is made there's an empty Home: the Shell never waits. */
    private val homeKeeper by lazy {
        HomeKeeper(refreshes, lifecycleScope, make = { tvHome.document(themeChoice, named()) }, loadArtwork = tvHome::loadArtwork)
    }

    /** Keeps [theme] as the viewer's choice and makes the home document in it straight away (ADR-0005). */
    private fun chooseTheme(theme: ThemeName) {
        themeChoice = theme
        themeChoiceStore.save(theme)
        refreshes.refreshNow()
    }

    /** Tells this TV from others where it signs in. */
    private val deviceId by lazy { Secure.getString(contentResolver, Secure.ANDROID_ID).orEmpty().ifEmpty { Build.MODEL } }

    /** Connecting a Media Server in Settings. */
    private val mediaServerSetup by lazy {
        MediaServerSetup(
            lifecycleScope,
            JellyfinSignIn(Build.MODEL, deviceId, installedShell.version),
            PlexSignIn(Build.MODEL, deviceId, installedShell.version),
            onConnected = ::connectMediaServer,
        )
    }

    private val searching by lazy { Searching(lifecycleScope, warn = { Log.w("Shell", it) }) }

    /** What's on the TV, its Inputs by the names the viewer gave them. */
    private fun named() = onTheTv.value.named(settings.value.inputNames)

    /** What Home and the Media Server are set to. Read as Compose state. */
    private fun homeSettings() = HomeSettings(
        named().tiles, onTheTv.value.launchTiles(tvHome.chosenTiles).map { it.key }, onTheTv.value.inputs, tvHome.mediaServer,
        mediaServerSetup.servers.value, mediaServerSetup.state.value, homeButton.value, toTurnOff.value,
    )

    private fun connectMediaServer(connection: MediaServerConnection?) {
        tvHome.connect(connection)
        // What was found may be from another server.
        searching.search("", connection)
        mediaServerSetup.look()
    }

    /** The viewer does [action]. A Media Server is looked for, and signed in to, only while its page is open. */
    private fun act(action: ViewerAction) {
        val before = viewer.value.page
        viewer.value = viewer.value.after(action, homeKeeper.home.value)
        val page = viewer.value.page
        if (page == before) return
        if (page == SettingsPage.MediaServer) mediaServerSetup.look() else if (before == SettingsPage.MediaServer) mediaServerSetup.close()
    }

    private fun change(next: ShellSettings) {
        settings.value = next
        settingsStore.save(next)
    }

    /** Whether nobody is using the Shell, so the Screensaver shows. */
    private val idleWatch = IdleWatch()

    /** The key that ended the Screensaver, until it's let go: it does nothing else. */
    private var wakingKey: Int? = null

    /**
     * How long until the Screensaver, in ms, or null for never: also while the viewer types or reads something in a window of
     * its own, whose keys aren't seen here, or is off entering a code to sign in.
     */
    private fun screensaverWaitMs(): Long? {
        if (asking.value != null || showsReleaseNotes.value || viewer.value.page == SettingsPage.MediaServer) return null
        val chosen = settings.value.screensaver.minutes ?: return null
        val tvs = System.getInt(contentResolver, System.SCREEN_OFF_TIMEOUT, 0).toLong().takeIf { it > 0 }
        return screensaverWait(chosen * 60_000L, tvs)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // The volume goes up and down with the Screensaver on.
        if (event.keyCode in VOLUME_KEYS) return super.dispatchKeyEvent(event)
        // Pressed anew, so whatever ended the Screensaver has been let go, even if that wasn't seen here.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) wakingKey = null
        if (idleWatch.idle) wakingKey = event.keyCode
        idleWatch.used()
        if (event.keyCode != wakingKey) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_UP) wakingKey = null
        return true
    }

    /** Home, pressed on the Shell, which is given no key for it. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        idleWatch.used()
    }

    private val installedShell by lazy { installedShell(this) }

    /** Updates the Shell to [release], from GitHub (ADR-0007). */
    private fun updateShell(release: ShellRelease) {
        lifecycleScope.launch { ShellUpdater.update(applicationContext, release) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (startGuard.isFailing) return rescue()
        startGuard.starting()
        themeChoice = themeChoiceStore.load()
        settings.value = settingsStore.load()
        // The Backdrop covers the whole window, so the window's own fill is wasted GPU work (ADR-0004).
        window.setBackgroundDrawable(null)
        setContent {
            // The Shell is the TV's home screen: Back moves focus to the Sidebar and never leaves the Shell.
            BackHandler { act(ViewerAction.Back) }
            ShellScreen(
                screenState(
                    homeKeeper.home.value, onTheTv.value.apps, viewer.value,
                    installedShell, ShellUpdater.status.value, settings.value, homeSettings(), searching.search.value,
                    SleepTimerService.timer.value.copy(isPossible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P),
                ),
                images = homeKeeper::artwork,
                onAction = ::act,
                onChoose = { tile ->
                    when (val opening = tile.opens) {
                        is Opening.FullScreen -> open(this, opening.destination)
                        is Opening.InMediaApp -> tvHome.mediaServer?.let { openInMediaApp(this, it, opening.item, opening.show) }
                        is Opening.ChooseTheme -> chooseTheme(opening.theme)
                        is Opening.UpdateShell -> updateShell(opening.release)
                        is Opening.Page -> act(ViewerAction.OpenPage(opening.page))
                        is Opening.ToggleTile -> tvHome.toggleTile(opening.key, onTheTv.value)
                        is Opening.ConnectJellyfin -> mediaServerSetup.connect(opening.address)
                        Opening.SignInToPlex -> mediaServerSetup.signInToPlex()
                        is Opening.ConnectPlexServer -> mediaServerSetup.connect(opening.server)
                        Opening.CancelSignIn -> mediaServerSetup.look()
                        Opening.DisconnectMediaServer -> connectMediaServer(null)
                        is Opening.ChangeSettings -> change(opening.settings)
                        is Opening.HomeButton -> act(opening.action)
                        is Opening.AppDetails -> openAppDetails(this, opening.app)
                        is Opening.SetSleepTimer -> SleepTimerService.set(opening.minutes)
                        Opening.AllowSleepTimer -> SleepTimerService.openPermission(this)
                        Opening.ShowReleaseNotes -> showsReleaseNotes.value = true
                        is Opening.Ask -> asking.value = opening
                        null -> Unit
                    }
                },
                appIcons = appIcons::of,
                asking = asking.value,
                onTyped = { typed ->
                    when (val asked = asking.value) {
                        is Opening.NameTv -> change(settings.value.copy(tvName = tvNameFrom(typed)))
                        is Opening.NameInput -> {
                            change(settings.value.withInputName(asked.input.id, asked.input.label, typed))
                            // Its tile on Home has the name too.
                            refreshes.refreshNow()
                        }
                        Opening.TypeJellyfinAddress -> mediaServerSetup.connect(typed)
                        Opening.TypeSearch -> searching.search(typed, tvHome.mediaServer)
                        null -> Unit
                    }
                },
                onAskingDone = { asking.value = null },
                releaseNotes = if (showsReleaseNotes.value) releaseNotes else null,
                onReleaseNotesDone = { showsReleaseNotes.value = false },
                showsScreensaver = idleWatch.idle,
                nextPicture = tvHome::nextScreensaverPicture,
            )
        }
        // It has started well once it's been up for a while.
        lifecycleScope.launch {
            delay(SETTLED_MS)
            startGuard.settled()
        }
        // Make the home document while the Shell is in the foreground: at once on returning to it, again soon after (by
        // when the Media Server has been asked where playback stopped), then every 15 s; and at once when something in it changes.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                homeKeeper.run()
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                idleWatch.run(::screensaverWaitMs)
            }
        }
        // Look on GitHub for a later Shell now and then, while the TV is used.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    tvHome.refreshReleases()
                    delay(RELEASES_CHECK_MS)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (isRescue) return
        homeButton.value = homeButton(this)
        contentResolver.registerContentObserver(Secure.getUriFor(Secure.ENABLED_ACCESSIBILITY_SERVICES), false, homeButtonChanges)
        // Apps may have been installed, removed or turned off, and Inputs named, while the viewer was elsewhere.
        val now = OnTheTv(tvInputs(this), installedApps(this))
        onTheTv.value = now
        loadingIcons?.cancel()
        loadingIcons = lifecycleScope.launch {
            // It asks the TV about each App, so not on the main thread.
            toTurnOff.value = withContext(Dispatchers.Default) { appsToTurnOff(applicationContext) }
            appIcons.load((now.apps + toTurnOff.value.map { it.app }).distinctBy { it.packageName })
        }
    }

    override fun onPause() {
        super.onPause()
        contentResolver.unregisterContentObserver(homeButtonChanges)
    }

    override fun onStop() {
        super.onStop()
        // The viewer went elsewhere, so it was working.
        if (!isRescue) startGuard.settled()
    }

    /** Shows the ways out of a Shell that keeps failing to start, instead of starting it. */
    private fun rescue() {
        isRescue = true
        // What tv-setup knows it by, so that it doesn't take it for a Shell that works.
        window.attributes = window.attributes.apply { title = "ShellRescue" }
        val tvHome = homeButton(this).tvHome
        setContentView(rescueScreen(this, "Shell couldn't start", listOfNotNull(
            "Try again" to {
                startGuard.settled()
                recreate()
            },
            tvHome?.let {
                if (it.turnedOff) "Bring back the TV's own home screen (then choose Enable)" to { openTvHomeDetails(this) }
                else "Open the TV's own home screen" to { HomeButtonSwitch.openTvHome(this) }
            },
            "Open the TV's settings" to { openTvSettings(this) },
        )))
    }

    private fun act(action: HomeButtonAction) = when (action) {
        HomeButtonAction.TurnOn -> HomeButtonSwitch.turnOn(this)
        HomeButtonAction.TurnOff -> HomeButtonSwitch.turnOff(this)
        HomeButtonAction.OpenTvHome -> HomeButtonSwitch.openTvHome(this)
        HomeButtonAction.RestoreTvHome -> openTvHomeDetails(this)
    }

    private companion object {
        /** How long the Shell must run to have started well. */
        const val SETTLED_MS = 10_000L

        const val REFRESH_INTERVAL_MS = 15_000L

        val VOLUME_KEYS = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)

        /** How often to see whether it's time to ask GitHub, which is far less often. */
        const val RELEASES_CHECK_MS = 10 * 60_000L

        /** A little longer than the wait between asking the Media Server twice (5 s), so this document has the new position. */
        const val AFTER_RETURN_MS = 6_000L
    }
}
