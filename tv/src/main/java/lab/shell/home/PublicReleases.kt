package lab.shell.home

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lab.shell.document.ShellRelease
import lab.shell.document.SHELL_REPOSITORY
import lab.shell.document.newestRelease
import lab.shell.document.releasesPath
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * The Shell's newest release as anybody can read it from GitHub, for the TV to update to (ADR-0007). While
 * GitHub has none, or doesn't answer, the TV is simply offered no updates. GitHub lets an address
 * ask 60 times an hour, so it's asked every [interval], whether it answers or not.
 */
class PublicReleases(
    private val apiUrl: String = "https://api.github.com",
    private val interval: Duration = 6.hours,
    private val log: (String) -> Unit = {},
) {
    @Volatile private var newest: ShellRelease? = null
    private var asked: TimeSource.Monotonic.ValueTimeMark? = null

    /** The newest release last read, or null for none. */
    fun newest(): ShellRelease? = newest

    /** Asks GitHub again if it's time to. */
    suspend fun refresh() {
        if (asked.let { it != null && it.elapsedNow() < interval }) return
        asked = TimeSource.Monotonic.markNow()
        try {
            withContext(Dispatchers.IO) {
                val releases = httpRequest("$apiUrl${releasesPath(SHELL_REPOSITORY)}", 10.seconds, listOf("Accept" to "application/vnd.github+json"))
                newestRelease(releases.decodeToString())?.let { newest = it }
            }
        } catch (e: IOException) {
            log("No releases to read: $e")
        } catch (e: IllegalArgumentException) {
            // kotlinx.serialization's SerializationException is one.
            log("GitHub's answer isn't a list of releases: $e")
        }
    }
}
