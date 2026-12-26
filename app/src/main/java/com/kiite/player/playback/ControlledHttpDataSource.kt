package com.kiite.player.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.kiite.player.data.HttpRedirects
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 远端播放专用的受控 HTTP 数据源：
 * - 不读取任何 Cookie，也拒绝 Cookie 请求头；只允许 User-Agent / Range / Authorization / Referer / Origin；
 * - 手动跟随重定向（最多 5 次），跨域跳转剥离 Authorization / Cookie，拒绝 https 降级到 http；
 * - 支持 Range 偏移与长度（ExoPlayer seek 用），不启用透明 gzip 以免破坏字节偏移。
 */
class ControlledHttpDataSource(
    private val userAgent: String = "KiitePlayer",
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 20_000,
) : BaseDataSource(/* isNetwork = */ true) {

    private var connection: HttpURLConnection? = null
    private var inputStream: InputStream? = null
    private var currentUri: Uri? = null
    private var responseHeaders: Map<String, List<String>> = emptyMap()
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        var targetUri = dataSpec.uri
        var headers = sanitizeHeaders(dataSpec.httpRequestHeaders)
        var redirects = 0
        while (true) {
            val target = targetUri.toString()
            if (!target.startsWith("https://", ignoreCase = true) && !target.startsWith("http://", ignoreCase = true)) {
                throw IOException("不支持的远端播放地址")
            }
            val conn = (URL(target).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                useCaches = false
                requestMethod = "GET"
            }
            val position = dataSpec.position.coerceAtLeast(0L)
            val length = dataSpec.length
            var requestHeaders = LinkedHashMap<String, String>()
            requestHeaders["User-Agent"] = userAgent
            requestHeaders["Accept-Encoding"] = "identity"
            if (position > 0 || length != C.LENGTH_UNSET.toLong()) {
                val end = if (length != C.LENGTH_UNSET.toLong() && length >= 0) position + length - 1 else -1L
                requestHeaders["Range"] = "bytes=" + position + "-" + if (end >= 0) end.toString() else ""
            }
            requestHeaders.putAll(headers)
            requestHeaders.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            val code = conn.responseCode
            if (code in 300..399 || code == 307 || code == 308) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) throw IOException("远端重定向缺少 Location")
                val nextUrl = URL(URL(target), location).toString()
                if (target.startsWith("https://", ignoreCase = true) &&
                    !nextUrl.startsWith("https://", ignoreCase = true)
                ) {
                    throw IOException("拒绝从 HTTPS 降级重定向")
                }
                if (!HttpRedirects.sameOrigin(target, nextUrl)) {
                    headers = stripCredentials(headers)
                }
                targetUri = Uri.parse(nextUrl)
                redirects++
                if (redirects > 5) throw IOException("远端重定向次数过多")
                continue
            }
            if (code != 200 && code != 206) {
                conn.disconnect()
                throw IOException("HTTP $code")
            }
            val contentLength = conn.contentLengthLong
            val stream = conn.inputStream
            val skip = if (code == 200 && position > 0) position else 0L
            if (skip > 0) skipFully(stream, skip)
            this.connection = conn
            this.inputStream = stream
            this.currentUri = targetUri
            this.bytesRemaining = when {
                length != C.LENGTH_UNSET.toLong() && length >= 0 -> length
                contentLength >= 0 -> (contentLength - skip).coerceAtLeast(0L)
                else -> C.LENGTH_UNSET.toLong()
            }
            val map = LinkedHashMap<String, List<String>>()
            conn.headerFields.forEach { (k, v) -> if (k != null && v != null) map[k] = v }
            this.responseHeaders = map
            this.opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }
        val stream = inputStream ?: return C.RESULT_END_OF_INPUT
        val read = stream.read(buffer, offset, toRead)
        if (read == -1) return C.RESULT_END_OF_INPUT
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = currentUri

    override fun getResponseHeaders(): Map<String, List<String>> = responseHeaders

    override fun close() {
        val stream = inputStream
        val conn = connection
        inputStream = null
        connection = null
        currentUri = null
        responseHeaders = emptyMap()
        try {
            stream?.close()
        } finally {
            conn?.disconnect()
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    private fun skipFully(stream: InputStream, bytes: Long) {
        var left = bytes
        val scratch = ByteArray(8192)
        while (left > 0) {
            val n = stream.read(scratch, 0, minOf(scratch.size.toLong(), left).toInt())
            if (n < 0) throw IOException("读取 Range 偏移失败")
            left -= n
        }
    }

    private fun sanitizeHeaders(input: Map<String, String>): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((k, v) in input) {
            if (!isAllowedHeader(k)) continue
            out[k] = v
        }
        return out
    }

    private fun stripCredentials(input: Map<String, String>): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((k, v) in input) {
            if (!k.equals("Authorization", ignoreCase = true) && !k.equals("Cookie", ignoreCase = true)) {
                out[k] = v
            }
        }
        return out
    }

    class Factory(
        private val userAgent: String = "KiitePlayer",
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = ControlledHttpDataSource(userAgent)
    }

    companion object {
        private val ALLOWED_HEADERS = setOf("authorization", "referer", "origin")

        fun isAllowedHeader(name: String): Boolean {
            val lower = name.lowercase()
            if (lower == "cookie" || lower == "set-cookie" || lower == "proxy-authorization") return false
            return lower == "user-agent" || lower == "range" || lower in ALLOWED_HEADERS
        }
    }
}
