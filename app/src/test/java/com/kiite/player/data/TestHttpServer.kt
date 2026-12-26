package com.kiite.player.data

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import kotlin.concurrent.thread

internal data class TestRequest(
    val method: String,
    val path: String,
    val headers: Map<String, String>,
    val body: String,
)

internal data class TestResponse(
    val status: Int = 200,
    val body: String = "",
    val headers: List<Pair<String, String>> = emptyList(),
)

/** 测试用最小 HTTP/1.1 服务（ServerSocket），记录收到的每个请求。 */
internal class TestHttpServer(
    private val handler: (TestRequest) -> TestResponse,
) : AutoCloseable {
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val requests: MutableList<TestRequest> = Collections.synchronizedList(mutableListOf())
    val port: Int get() = server.localPort
    val base: String get() = "http://127.0.0.1:$port"

    init {
        thread(isDaemon = true, name = "test-http-accept") {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true, name = "test-http-conn") { runCatching { handle(socket) } }
            }
        }
    }

    private fun handle(socket: Socket) {
        socket.use { s ->
            val input = BufferedInputStream(s.getInputStream())
            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val headers = LinkedHashMap<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val idx = line.indexOf(':')
                if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
            val length = headers["content-length"]?.toIntOrNull() ?: 0
            val bodyBytes = ByteArray(length)
            var read = 0
            while (read < length) {
                val n = input.read(bodyBytes, read, length - read)
                if (n <= 0) break
                read += n
            }
            val req = TestRequest(parts[0], parts[1], headers, bodyBytes.toString(Charsets.UTF_8))
            requests.add(req)
            val resp = handler(req)
            val out = BufferedOutputStream(s.getOutputStream())
            val sb = StringBuilder()
            sb.append("HTTP/1.1 ").append(resp.status).append(' ').append(reason(resp.status)).append("\r\n")
            resp.headers.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
            val bytes = resp.body.toByteArray(Charsets.UTF_8)
            sb.append("Content-Length: ").append(bytes.size).append("\r\n")
            sb.append("Connection: close\r\n\r\n")
            out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
            out.write(bytes)
            out.flush()
        }
    }

    private fun readLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
        }
    }

    private fun reason(status: Int): String = when (status) {
        200 -> "OK"
        206 -> "Partial Content"
        302 -> "Found"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        500 -> "Internal Server Error"
        503 -> "Service Unavailable"
        else -> "Status"
    }

    override fun close() {
        runCatching { server.close() }
    }
}
