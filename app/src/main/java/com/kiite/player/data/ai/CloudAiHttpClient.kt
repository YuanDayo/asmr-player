package com.kiite.player.data.ai

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** 云端请求错误分类（重试策略与 UI 文案依据）。 */
class CloudAiHttpException(
    val statusCode: Int,
    override val message: String,
    val retryable: Boolean,
    val authError: Boolean = false,
    val refused: Boolean = false,
) : IOException(message)

/**
 * 云端 OpenAI 兼容接口的最小 HTTP 客户端：
 * - 每一跳（含重定向目标）都过 [CloudHttpGate]，HTTPS 302 跳到未授权 HTTP 会被拦截；
 * - 跨 origin 重定向剥离 `Authorization`（不把 Key 带给第三方）；
 * - 响应体硬上限 [maxResponseBytes]（默认 2 MB），流式读取防内存被拖爆；
 * - 连接超时 15s、读取超时默认 120s；429/5xx 标记 [CloudAiHttpException.retryable]。
 */
class CloudAiHttpClient(
    private val gate: CloudHttpGate,
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 120_000,
    private val maxRedirects: Int = 5,
    private val maxResponseBytes: Int = 2 * 1024 * 1024,
) {

    /** POST JSON（`/chat/completions` 等），返回响应体文本。 */
    fun postJson(url: String, apiKey: String, body: String): String =
        request("POST", url, apiKey, body)

    /** GET JSON（`/models` 等），返回响应体文本。 */
    fun getJson(url: String, apiKey: String): String =
        request("GET", url, apiKey, null)

    private fun request(method: String, rawUrl: String, apiKey: String, body: String?): String {
        var current = rawUrl.trim()
        val initialOrigin = originOf(current)
        var hops = 0
        while (true) {
            when (val decision = gate.check(current)) {
                is HttpGateDecision.Denied -> throw CloudAiHttpException(0, decision.reason, retryable = false)
                HttpGateDecision.Allowed -> Unit
            }
            val url = URL(current)
            if (url.protocol.lowercase() != "https" && url.protocol.lowercase() != "http") {
                throw CloudAiHttpException(0, "仅支持 http / https 协议", retryable = false)
            }
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Accept", "application/json")
                if (body != null) setRequestProperty("Content-Type", "application/json; charset=utf-8")
                // 只在同 origin（或最初的规范地址）带 Key；跨 origin 不泄漏凭据
                if (apiKey.isNotBlank() && originOf(current) == initialOrigin) {
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
            }
            try {
                if (body != null) {
                    val bytes = body.toByteArray(Charsets.UTF_8)
                    conn.doOutput = true
                    conn.setFixedLengthStreamingMode(bytes.size)
                    conn.outputStream.use { it.write(bytes) }
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    if (location.isNullOrBlank()) throw CloudAiHttpException(code, "重定向缺少 Location", retryable = false)
                    if (method != "GET") {
                        throw CloudAiHttpException(
                            code,
                            "接口发生 HTTP $code 重定向，已中止；请检查 Base URL 是否正确",
                            retryable = false,
                        )
                    }
                    if (hops >= maxRedirects) throw CloudAiHttpException(code, "重定向次数过多", retryable = false)
                    hops++
                    current = URL(URL(current), location).toString()
                    continue
                }
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.use { readLimited(it) }.orEmpty()
                if (code !in 200..299) throw mapHttpError(code, text)
                return text
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun readLimited(stream: java.io.InputStream): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            total += n
            if (total > maxResponseBytes) {
                throw CloudAiHttpException(0, "云端响应超过 ${maxResponseBytes / (1024 * 1024)} MB 上限", retryable = false)
            }
            out.write(buf, 0, n)
        }
        return out.toString("UTF-8")
    }

    private fun mapHttpError(code: Int, text: String): CloudAiHttpException {
        val retryable = code == 429 || code in 500..599
        val authError = code == 401 || code == 403
        val refusal = code == 400 && (text.contains("content_filter") || text.contains("content_policy"))
        val msg = when {
            authError -> "API Key 无效或权限不足（HTTP $code）"
            refusal -> "该批被云端服务内容审核拒绝，可切换本地模型（HTTP $code）"
            code == 429 -> "云端触发限流（HTTP 429），稍后自动重试"
            retryable -> "云端服务暂时不可用（HTTP $code）"
            else -> "云端请求失败（HTTP $code）"
        }
        return CloudAiHttpException(code, msg, retryable, authError, refusal)
    }

    private fun originOf(raw: String): String {
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return raw.trim()
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val port = if (uri.port > 0) uri.port else if (scheme == "https") 443 else 80
        return "$scheme://$host:$port"
    }
}
