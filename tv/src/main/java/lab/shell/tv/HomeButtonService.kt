package lab.shell.tv

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import lab.shell.MainActivity
import java.io.File

/**
 * Makes the Home button open the Shell while the TV keeps its own home screen (ADR-0012). It's an accessibility service, as
 * that's the only way Android lets an App have the Home button without a computer; the viewer turns it on in the TV's
 * settings. It sees which screen comes up and the remote's buttons, looks only for Home and the TV's own home screen, and
 * reads nothing on the screen. Without it, turned off or uninstalled, Home is the TV's again.
 *
 * It runs in a process of its own, so that it goes on when the Shell crashes or hangs: Android gives up on a service that
 * crashed until the TV is restarted. The Shell reaches it through [HomeButtonSwitch].
 */
class HomeButtonService : AccessibilityService() {
    private val presses = HomePresses()
    private val handler = Handler(Looper.getMainLooper())
    private val startGuard by lazy { StartGuard(this) }
    private var tvHome: ComponentName? = null
    private var isListening = false

    /** Whether Home is down and is the Shell's to handle. */
    private var isPressing = false
    private var wasHeld = false

    /** Home stops the screensaver, which only the TV can do. */
    private var isDreaming = false
    private val told = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_DREAMING_STARTED -> isDreaming = true
                Intent.ACTION_DREAMING_STOPPED -> isDreaming = false
                HomeButtonSwitch.OPEN_TV_HOME -> showTvHome()
                HomeButtonSwitch.TURN_OFF -> disableSelf()
            }
        }
    }
    private val held = Runnable {
        wasHeld = true
        showTvHome()
    }

    override fun onServiceConnected() {
        tvHome = tvHomeActivity(this)
        if (!isListening) {
            val filter = IntentFilter().apply {
                listOf(
                    Intent.ACTION_DREAMING_STARTED, Intent.ACTION_DREAMING_STOPPED,
                    HomeButtonSwitch.OPEN_TV_HOME, HomeButtonSwitch.TURN_OFF,
                ).forEach(::addAction)
            }
            ContextCompat.registerReceiver(this, told, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            isListening = true
        }
        // Not whenever it starts: an update restarts it too, maybe while somebody is watching something.
        val isAwaited = HomeButtonSwitch.takeAwaited(this)
        if ((isFirstSinceTvStarted() || isAwaited) && !startGuard.isFailing) openShell()
    }

    /** Whether the TV has been started since this last ran. */
    private fun isFirstSinceTvStarted(): Boolean {
        val prefs = getSharedPreferences("home-button", Context.MODE_PRIVATE)
        val boot = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1)
        val isFirst = prefs.getInt(BOOT, -1) != boot
        prefs.edit().putInt(BOOT, boot).apply()
        return isFirst
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                isPressing = !isDreaming && !startGuard.isFailing
                wasHeld = false
                if (isPressing) handler.postDelayed(held, HOLD_MS)
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(held)
                if (isPressing && !wasHeld) {
                    presses.pressed()
                    openShell()
                }
                return isPressing.also { isPressing = false }
            }
        }
        return isPressing
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val home = tvHome ?: return
        if (event.packageName != home.packageName || event.className != home.className) return
        if (!startGuard.isFailing && presses.tvHomeShown(SystemClock.elapsedRealtime())) openShell()
    }

    private fun showTvHome() {
        presses.wantsTvHome()
        openTvHome(this)
    }

    /** As the TV's list of Apps opens it: asked for as a home screen, Android would keep a second Shell beside that one. */
    private fun openShell() = startActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(held)
        if (isListening) unregisterReceiver(told)
        super.onDestroy()
    }

    private companion object {
        const val BOOT = "boot"
        const val HOLD_MS = 700L
    }
}

/** The Shell's side of [HomeButtonService], which runs in another process. */
object HomeButtonSwitch {
    internal const val OPEN_TV_HOME = "lab.shell.OPEN_TV_HOME"
    internal const val TURN_OFF = "lab.shell.TURN_OFF_HOME_BUTTON"

    /** There while the viewer has gone from the Shell to turn the service on, which then opens the Shell again. */
    private fun awaited(context: Context) = File(context.filesDir, "home-button-awaited")
    private const val AWAITED_MS = 10 * 60_000L

    /** Whether the viewer has turned the service on. */
    fun isOn(context: Context): Boolean {
        val service = ComponentName(context, HomeButtonService::class.java)
        return Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it) == service }
    }

    /** Takes the viewer to the TV's settings, to turn it on. */
    fun turnOn(context: Context) {
        awaited(context).run { delete(); createNewFile() }
        openAccessibilitySettings(context)
    }

    internal fun takeAwaited(context: Context): Boolean = awaited(context).run {
        val isRecent = System.currentTimeMillis() - lastModified() < AWAITED_MS
        delete() && isRecent
    }

    fun turnOff(context: Context) = tell(context, TURN_OFF)

    /** Opens the TV's own home screen, over the Shell, to stay until the viewer presses Home. */
    fun openTvHome(context: Context) {
        // The service opens it if it's on, as it would otherwise open the Shell over it again.
        if (isOn(context) && !StartGuard(context).isFailing) tell(context, OPEN_TV_HOME) else lab.shell.tv.openTvHome(context)
    }

    private fun tell(context: Context, action: String) = context.sendBroadcast(Intent(action).setPackage(context.packageName))
}
