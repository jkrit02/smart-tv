package lab.shell.tv

import android.content.Context
import java.io.File
import java.io.IOException

/**
 * Notices when the Shell can't start, so that a broken one never leaves a TV without a usable home screen: after
 * [MOST_FAILED] starts in a row that crashed or hung, the Shell shows its rescue screen instead, and [HomeButtonService]
 * leaves the Home button to the TV. Once the Shell is updated, or installed again, it starts afresh.
 *
 * It keeps when the Shell was installed and its unsettled starts in [file], not in preferences, as the service reads it from another process.
 */
class StartGuard(private val file: File, private val installedAt: Long) {
    constructor(context: Context) : this(
        File(context.filesDir, "starts"), context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime,
    )

    val isFailing: Boolean get() = unsettled >= MOST_FAILED

    private var unsettled: Int
        get() = try {
            val (installed, starts) = file.readText().split(' ').map(String::toLong)
            if (installed == installedAt) starts.toInt() else 0
        } catch (e: IOException) {
            0 // It hasn't started yet.
        } catch (e: RuntimeException) {
            0 // Cut short, by the TV being unplugged.
        }
        set(starts) = try {
            file.writeText("$installedAt $starts")
        } catch (e: IOException) {
            // The TV is out of space, which is no reason not to start.
        }

    /** The Shell is starting. */
    fun starting() {
        unsettled += 1
    }

    /** The Shell started well, or is to be tried again. */
    fun settled() {
        unsettled = 0
    }

    private companion object {
        const val MOST_FAILED = 3
    }
}
