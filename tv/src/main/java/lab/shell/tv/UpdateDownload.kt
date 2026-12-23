package lab.shell.tv

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Downloads the APK at [url] into [file], telling [onProgress] how much of it has come,
 * from 0 to 1, at most once per percent. Throws an [IOException] unless all of it comes.
 */
fun downloadApk(url: String, file: File, onProgress: (Float) -> Unit) {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 5_000
    connection.readTimeout = 15_000
    try {
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("$url answered ${connection.responseCode}")
        val size = connection.contentLengthLong
        var received = 0L
        var percent = -1L
        connection.inputStream.use { from ->
            file.outputStream().use { to ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = from.read(buffer)
                    if (read < 0) break
                    to.write(buffer, 0, read)
                    received += read
                    if (size > 0 && received * 100 / size != percent) {
                        percent = received * 100 / size
                        onProgress(percent / 100f)
                    }
                }
            }
        }
        if (size >= 0 && received != size) throw IOException("Only $received of $size bytes of $url came")
    } finally {
        connection.disconnect()
    }
}

/**
 * The dex metadata to install beside [apk] on Android 9 to 11, or null if it has no profile: the APK's own baseline
 * profile, which those versions read in the very format the APK holds it in. With it the TV compiles the Shell ahead of
 * time as it installs it; without, a new Shell runs interpreted for days and misses the GPU budget on every focus move
 * (ADR-0004), which `cmd package compile` avoids when installing over ADB.
 */
fun dexMetadata(apk: File): ByteArray? = ZipFile(apk).use { zip ->
    val profile = zip.getEntry("assets/dexopt/baseline.prof") ?: return null
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { dm ->
        dm.putNextEntry(ZipEntry("primary.prof"))
        zip.getInputStream(profile).use { it.copyTo(dm) }
        dm.closeEntry()
    }
    out.toByteArray()
}
