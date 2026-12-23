package lab.shell.home

import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** One request a [FakeServer] got. */
class FakeRequest(val query: String, val headers: Map<String, String>, val body: String)

/** An HTTP server on this machine, answering each `METHOD /path` in [answers] with a status and a body, and any other with a 404. */
class FakeServer : AutoCloseable {
    val answers = HashMap<String, (FakeRequest) -> Pair<Int, String>>()

    /** Each request as `METHOD /path?query`, in the order they came. */
    val requests = CopyOnWriteArrayList<String>()

    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    val url = "http://127.0.0.1:${server.localPort}"

    init {
        thread(isDaemon = true) {
            while (true) {
                val socket = try { server.accept() } catch (e: SocketException) { break }
                socket.use {
                    val from = it.getInputStream().bufferedReader()
                    val (method, target) = (from.readLine() ?: return@use).split(' ')
                    val headers = generateSequence { from.readLine().takeIf(String::isNotEmpty) }
                        .associate { line -> line.substringBefore(": ").lowercase() to line.substringAfter(": ") }
                    val body = CharArray(headers["content-length"]?.toInt() ?: 0).also { chars -> from.read(chars) }.concatToString()
                    requests += "$method $target"
                    val request = FakeRequest(target.substringAfter('?', ""), headers, body)
                    val (status, answer) = answers["$method ${target.substringBefore('?')}"]?.invoke(request) ?: (404 to "")
                    val bytes = answer.toByteArray()
                    it.getOutputStream().apply {
                        write("HTTP/1.1 $status -\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes)
                        flush()
                    }
                }
            }
        }
    }

    override fun close() = server.close()
}
