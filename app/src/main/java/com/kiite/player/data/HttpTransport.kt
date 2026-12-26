package com.kiite.player.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** 一次 HTTP 请求（纯 JVM，data 层与单测共用；不依赖 Android / OkHttp）。 */
data class HttpRequest(
    val method: String = "GET",
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    val connectTimeoutMs: Int = 15_000,
    val readTimeoutMs: Int = 20_000,
)

data class HttpResponse(
    val status: Int,
    val headers: Map<String, List<String>>,
    val body: ByteArray,
) {
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()

    fun headerValues(name: String): List<String> =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value.orEmpty()

    fun text(): String = body.toString(Charsets.UTF_8)
}

fun interface HttpTransport {
    fun execute(request: HttpRequest): HttpResponse
}

/** 基于 HttpURLConnection 的传输：不自动跟随重定向，交由调用方按同源规则处理。 */
class UrlConnectionTransport : HttpTransport {
    override fun execute(request: HttpRequest): HttpResponse {
        val conn = (URL(request.url).openConnection() as HttpURLConnection).apply {
            requestMethod = request.method
            connectTimeout = request.connectTimeoutMs
            readTimeout = request.readTimeoutMs
            instanceFollowRedirects = false
            useCaches = false
            request.headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val body = request.body
            if (body != null) {
                conn.setDoOutput(true)
                conn.outputStream.use { it.write(body) }
            }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            val map = LinkedHashMap<String, MutableList<String>>()
            conn.headerFields.forEach { (k, v) ->
                if (k != null && v != null) map.getOrPut(k) { ArrayList() }.addAll(v)
            }
            return HttpResponse(status, map, bytes)
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}

object HttpRedirects {
    private val SENSITIVE_HEADERS = setOf("authorization", "cookie", "proxy-authorization")

    fun sameOrigin(a: String, b: String): Boolean {
        val ua = runCatching { URI(a) }.getOrNull() ?: return false
        val ub = runCatching { URI(b) }.getOrNull() ?: return false
        if (!ua.scheme.equals(ub.scheme, ignoreCase = true)) return false
        if (!ua.host.equals(ub.host, ignoreCase = true)) return false
        return effectivePort(ua) == effectivePort(ub)
    }

    private fun effectivePort(uri: URI): Int = when {
        uri.port > 0 -> uri.port
        uri.scheme.equals("https", ignoreCase = true) -> 443
        uri.scheme.equals("http", ignoreCase = true) -> 80
        else -> -1
    }

    /** 跨域跳转剥离凭证；同源保留。不修改调用方传入的 map。 */
    fun headersForRedirect(fromUrl: String, toUrl: String, headers: Map<String, String>): Map<String, String> {
        if (sameOrigin(fromUrl, toUrl)) return headers
        return headers.filterKeys { it.lowercase() !in SENSITIVE_HEADERS }
    }

    /**
     * 手动跟随最多 [maxRedirects] 次重定向：跨域去凭证、禁止 https 降级为 http。
     * 供 API 客户端与媒体探测共用；媒体数据源另有自己的重定向循环。
     */
    fun executeFollowing(request: HttpRequest, transport: HttpTransport, maxRedirects: Int = 3): HttpResponse {
        var current = request
        repeat(maxRedirects + 1) { step ->
            val resp = transport.execute(current)
            if (resp.status !in 300..399) return resp
            val location = resp.header("Location") ?: return resp
            if (step == maxRedirects) throw IOException("重定向次数过多")
            val nextUrl = URI(current.url).resolve(location).toString()
            if (current.url.startsWith("https://", ignoreCase = true) &&
                !nextUrl.startsWith("https://", ignoreCase = true)
            ) {
                throw IOException("拒绝降级到非 HTTPS 地址")
            }
            current = current.copy(
                url = nextUrl,
                headers = headersForRedirect(current.url, nextUrl, current.headers),
            )
        }
        return transport.execute(current)
    }
}
