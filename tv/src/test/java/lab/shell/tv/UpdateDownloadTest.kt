package lab.shell.tv

import android.content.pm.PackageInstaller
import lab.shell.screen.UpdateStatus
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread

/** Fetching an update's APK from GitHub, and what goes with it into the TV's installer. */
class UpdateDownloadTest {
    @get:Rule val folder = TemporaryFolder()

    private val apk = ByteArray(300_000) { it.toByte() }
    private var status = "200 OK"
    private var sent = apk
    private val github = ServerSocket(0, 50, InetAddress.getLoopbackAddress())

    init {
        thread(isDaemon = true) {
            while (!github.isClosed) {
                val socket = runCatching { github.accept() }.getOrNull() ?: break
                socket.use {
                    val reader = it.getInputStream().bufferedReader()
                    while (reader.readLine().orEmpty().isNotEmpty()) Unit
                    it.getOutputStream().apply {
                        write("HTTP/1.1 $status\r\nContent-Length: ${apk.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(sent)
                        flush()
                    }
                }
            }
        }
    }

    @After
    fun stop() = github.close()

    private fun download(into: File, onProgress: (Float) -> Unit = {}) =
        downloadApk("http://127.0.0.1:${github.localPort}/releases/smart-tv-0.4.0.apk", into, onProgress)

    @Test
    fun `the whole APK is downloaded, telling how far it is up to the end`() {
        val file = folder.newFile()
        val progress = mutableListOf<Float>()

        download(file) { progress += it }

        assertArrayEquals(apk, file.readBytes())
        assertEquals(1f, progress.last())
        assertTrue(progress == progress.distinct().sorted())
    }

    @Test
    fun `an APK cut short, or an error, is a failure`() {
        sent = apk.copyOf(1_000)
        assertThrows(IOException::class.java) { download(folder.newFile()) }

        sent = apk
        status = "404 Not Found"
        assertThrows(IOException::class.java) { download(folder.newFile()) }
    }

    private fun apkWith(vararg entries: Pair<String, String>): File = folder.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (name, content) -> zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray()); zip.closeEntry() }
        }
    }

    @Test
    fun `the APK's baseline profile is what the TV is given to compile it by`() {
        val dm = dexMetadata(apkWith("classes.dex" to "dex", "assets/dexopt/baseline.prof" to "profile"))!!

        val entries = ZipInputStream(ByteArrayInputStream(dm)).use { zip ->
            generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes().decodeToString() }
        }
        assertEquals(mapOf("primary.prof" to "profile"), entries)
        assertNull(dexMetadata(apkWith("classes.dex" to "dex")))
    }

    @Test
    fun `saying no to the TV leaves the update waiting, and any other refusal is a failure`() {
        assertEquals(UpdateStatus.Idle, updateRefused(PackageInstaller.STATUS_FAILURE_ABORTED))
        assertEquals(UpdateStatus.Failed("The TV is out of space"), updateRefused(PackageInstaller.STATUS_FAILURE_STORAGE))
        assertEquals(UpdateStatus.Failed("The TV couldn't install it"), updateRefused(PackageInstaller.STATUS_FAILURE))
    }
}
