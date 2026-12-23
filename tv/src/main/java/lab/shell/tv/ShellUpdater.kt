package lab.shell.tv

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.core.content.pm.PackageInfoCompat
import lab.shell.MainActivity
import lab.shell.document.ShellRelease
import lab.shell.screen.InstalledShell
import lab.shell.screen.UpdateStatus
import java.io.File
import java.io.IOException

/**
 * Updates the Shell to a release found on GitHub (ADR-0007): downloads the APK and hands it to the TV to install over this
 * one, which keeps everything the Shell keeps on the TV. Android checks that it's signed with the same key and is
 * later. Before Android 12 the TV asks the viewer to confirm it. The TV stops the Shell to replace it, and the new one
 * opens itself again (see [UpdatedReceiver]).
 *
 * One for the whole process, as the TV answers through [UpdateResultReceiver], which it makes itself.
 */
object ShellUpdater {
    private val _status = mutableStateOf<UpdateStatus>(UpdateStatus.Idle)
    val status: State<UpdateStatus> get() = _status

    /** The install session the [status] is about; answers about any other are from an update since started over. */
    @Volatile private var session: Int? = null

    /** Updates to [release]; does nothing while an update is downloading. Call it from the main thread. */
    suspend fun update(context: Context, release: ShellRelease) {
        if (_status.value is UpdateStatus.Downloading) return
        _status.value = UpdateStatus.Downloading(0f)
        val apk = File(context.cacheDir, "update.apk")
        try {
            withContext(Dispatchers.IO) {
                downloadApk(release.apk, apk) { _status.value = UpdateStatus.Downloading(it) }
                _status.value = UpdateStatus.Installing
                install(context, apk)
            }
        } catch (e: CancellationException) {
            _status.value = UpdateStatus.Idle
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't update to ${release.version}: $e")
            _status.value = UpdateStatus.Failed("It couldn't be downloaded")
        } catch (e: RuntimeException) {
            // The package installer throws these for a session the TV won't take.
            Log.w(TAG, "Couldn't install ${release.version}", e)
            _status.value = UpdateStatus.Failed("The TV couldn't install it")
        } finally {
            apk.delete()
        }
    }

    private fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        // An update never confirmed leaves its session behind.
        session = null
        installer.mySessions.forEach { old -> runCatching { installer.abandonSession(old.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        session = id
        installer.openSession(id).use { open ->
            open.write("base.apk", apk.length()) { to -> apk.inputStream().use { it.copyTo(to) } }
            if (Build.VERSION.SDK_INT in Build.VERSION_CODES.P..Build.VERSION_CODES.R) {
                dexMetadata(apk)?.let { dm -> open.write("base.dm", dm.size.toLong()) { it.write(dm) } }
            }
            // The TV adds its answer to the intent, so it must be mutable, which Android 12 and later want said.
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val answer = PendingIntent.getBroadcast(
                context, id, Intent(context, UpdateResultReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or mutable,
            )
            open.commit(answer.intentSender)
        }
    }

    private fun PackageInstaller.Session.write(name: String, size: Long, content: (java.io.OutputStream) -> Unit) =
        openWrite(name, 0, size).use { content(it); fsync(it) }

    /** What the TV says of the install session [id]. */
    internal fun onAnswer(context: Context, id: Int, answer: Int, message: String?, confirm: Intent?) {
        if (id != session) return
        when (answer) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                if (confirm != null) context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            PackageInstaller.STATUS_SUCCESS -> _status.value = UpdateStatus.Idle
            else -> {
                Log.w(TAG, "The TV didn't install the update: $answer $message")
                _status.value = updateRefused(answer)
            }
        }
    }
}

/** Where updating stands once the TV hasn't installed it, for [answer], one of [PackageInstaller]'s `STATUS_FAILURE` codes. */
internal fun updateRefused(answer: Int): UpdateStatus = when (answer) {
    // The viewer said no: the update waits as before.
    PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateStatus.Idle
    PackageInstaller.STATUS_FAILURE_BLOCKED -> UpdateStatus.Failed("The TV doesn't let the Shell install updates")
    PackageInstaller.STATUS_FAILURE_CONFLICT -> UpdateStatus.Failed("It's signed with another key than this Shell")
    PackageInstaller.STATUS_FAILURE_STORAGE -> UpdateStatus.Failed("The TV is out of space")
    else -> UpdateStatus.Failed("The TV couldn't install it")
}

/** Gets the TV's answers about an update being installed; see [ShellUpdater]. */
class UpdateResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        @Suppress("DEPRECATION") // The typed getter is Android 13's.
        val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        ShellUpdater.onAnswer(
            context,
            id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1),
            answer = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE),
            message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
            confirm = confirm,
        )
    }
}

/**
 * Opens the new Shell once it has replaced the one before: the TV stops the old one, and would otherwise show whatever App
 * was open underneath it. Only after the Shell updated itself, from its own screen: one installed over ADB may arrive
 * while someone is watching something. Android opens it from the background only if the Shell may draw over other Apps,
 * which `tv-setup` allows; without that the viewer presses Home.
 */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pm = context.packageManager
        @Suppress("DEPRECATION") // What came before Android 11's.
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) pm.getInstallSourceInfo(context.packageName).installingPackageName
        else pm.getInstallerPackageName(context.packageName)
        if (installer != context.packageName) return
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** The Shell running now, as the TV has it installed. */
fun installedShell(context: Context): InstalledShell = context.packageManager.getPackageInfo(context.packageName, 0)
    .let { InstalledShell(it.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(it).toInt()) }

private const val TAG = "Shell"
