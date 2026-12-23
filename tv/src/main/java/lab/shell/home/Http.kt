package lab.shell.home

import lab.shell.document.HttpGet
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import kotlin.time.Duration
import kotlin.time.TimeSource

/** An answer other than a 200, or the 201 of a POST that made something. */
class HttpStatusException(val status: Int, message: String) : IOException(message)

/**
 * A request to [url] whose whole answer must come within [timeout], or it's an [IOException]: with [body], a POST of that,
 * which is of type [bodyType], and otherwise a GET. It blocks.
 */
internal fun httpRequest(
    url: String, timeout: Duration, headers: List<Pair<String, String>> = emptyList(), body: String? = null, bodyType: String = "application/json",
): ByteArray {
    val started = TimeSource.Monotonic.markNow()
    // Without its query, which may name the viewer.
    val named = url.substringBefore('?')
    val connection = try {
        URL(url).openConnection() as? HttpURLConnection ?: throw IOException("$named isn't an http address")
    } catch (e: IllegalArgumentException) {
        throw IOException("$named isn't an address", e)
    }
    connection.connectTimeout = timeout.inWholeMilliseconds.toInt()
    connection.readTimeout = timeout.inWholeMilliseconds.toInt()
    try {
        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
        if (body != null) {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", bodyType)
            connection.outputStream.use { it.write(body.toByteArray()) }
        }
        val status = connection.responseCode
        if (status != HttpURLConnection.HTTP_OK && status != HttpURLConnection.HTTP_CREATED) throw HttpStatusException(status, "$named answered $status")
        val out = java.io.ByteArrayOutputStream()
        connection.inputStream.use { from ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = from.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                if (started.elapsedNow() > timeout) throw SocketTimeoutException("$named didn't answer in full within $timeout")
            }
        }
        return out.toByteArray()
    } finally {
        connection.disconnect()
    }
}

/** GETs from the server at [baseUrl], each within [timeout]. */
internal class AndroidHttpGet(private val baseUrl: String, private val timeout: Duration) : HttpGet {
    override fun getBytes(pathAndQuery: String, vararg headers: Pair<String, String>): ByteArray =
        httpRequest(baseUrl.trimEnd('/') + pathAndQuery, timeout, headers.toList())
}
