package com.kiite.player.data

import com.kiite.player.core.DlsitePlayException
import com.kiite.player.core.DlsiteSubtitleVtt
import com.kiite.player.core.ParsedScript
import com.kiite.player.core.RemoteSubtitleRef
import com.kiite.player.core.ScriptParser
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 远端字幕下载与解析：
 * - 大小上限 5MB（防异常大文件，失败只影响字幕不影响音频）；
 * - 仅当字幕 URL 与当前 asmr.one 镜像同源时附 Bearer，跨域不附凭证；
 * - 支持 `.vtt/.srt/.lrc/.ass/.txt`，以及 DLsite Play 的 WebVTT `.json` 包装。
 */
class RemoteSubtitleLoader(
    private val api: AsmrOneApi,
    private val guestTokens: AsmrGuestTokenProvider,
    private val transport: HttpTransport = UrlConnectionTransport(),
    private val maxBytes: Int = MAX_BYTES,
    private val dlsitePlay: DlsitePlayClient? = null,
) {
    suspend fun load(ref: RemoteSubtitleRef): ParsedScript = withContext(Dispatchers.IO) {
        if (!ref.dlsiteCode.isNullOrBlank() && !ref.optimizedName.isNullOrBlank()) {
            return@withContext loadDlsite(ref)
        }
        val raw = ref.url?.trim().orEmpty()
        if (raw.isEmpty()) throw IOException("字幕地址为空")
        val base = api.resolveBase()
        val absolute = when {
            raw.startsWith("https://", ignoreCase = true) || raw.startsWith("http://", ignoreCase = true) -> raw
            raw.startsWith("/") -> base.trimEnd('/') + raw
            else -> base.trimEnd('/') + "/" + raw.trimStart('/')
        }
        validateUrl(absolute)
        val token = if (HttpRedirects.sameOrigin(absolute, base)) guestTokens.token(false) else null
        val headers = LinkedHashMap<String, String>()
        headers["Accept"] = "*/*"
        headers.putAll(api.authHeadersFor(absolute, base, token))
        val resp = HttpRedirects.executeFollowing(
            HttpRequest(method = "GET", url = absolute, headers = headers, connectTimeoutMs = 12_000, readTimeoutMs = 20_000),
            transport,
        )
        if (resp.status !in 200..299) throw IOException("字幕 HTTP ${resp.status}")
        if (resp.body.size > maxBytes) throw IOException("字幕文件超过大小上限")
        val text = resp.body.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        val declaredName = ref.path?.substringAfterLast('/')?.takeIf { it.contains('.') }
        val formatName = when {
            declaredName != null -> declaredName
            absolute.substringBefore('?').endsWith(".json", ignoreCase = true) -> "subtitle.vtt"
            else -> absolute.substringBefore('?').substringAfterLast('/').ifBlank { "subtitle.vtt" }
        }
        val parser = ScriptParser()
        if (formatName.endsWith(".json", ignoreCase = true) || text.trimStart().startsWith("{")) {
            val vtt = DlsiteSubtitleVtt.fromJson(text)
            parser.parseText("subtitle.vtt", vtt)
        } else {
            parser.parseText(formatName, text)
        }
    }

    private suspend fun loadDlsite(ref: RemoteSubtitleRef): ParsedScript {
        val code = ref.dlsiteCode.orEmpty()
        val optimizedName = ref.optimizedName.orEmpty()
        val play = dlsitePlay ?: throw IOException("DLsite Play 客户端未初始化")
        var lastError: Throwable? = null
        for (attempt in 0..1) {
            try {
                val signed = play.streamUrl(code, optimizedName)
                val resp = HttpRedirects.executeFollowing(
                    HttpRequest(
                        method = "GET",
                        url = signed.url,
                        headers = mapOf("Accept" to "*/*"),
                        connectTimeoutMs = 12_000,
                        readTimeoutMs = 20_000,
                    ),
                    transport,
                )
                if (resp.status in setOf(401, 403) && attempt == 0) {
                    play.invalidate(code)
                    continue
                }
                if (resp.status !in 200..299) throw IOException("字幕 HTTP ${resp.status}")
                if (resp.body.size > maxBytes) throw IOException("字幕文件超过大小上限")
                val text = resp.body.toString(Charsets.UTF_8).removePrefix("\uFEFF")
                val parser = ScriptParser()
                val pathName = ref.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                return if (pathName?.endsWith(".json", true) == true || text.trimStart().startsWith("{")) {
                    parser.parseText("subtitle.vtt", DlsiteSubtitleVtt.fromJson(text))
                } else {
                    parser.parseText(pathName ?: "subtitle.vtt", text)
                }
            } catch (e: DlsitePlayException) {
                lastError = e
                throw e
            } catch (e: IOException) {
                lastError = e
                throw e
            }
        }
        throw IOException(lastError?.message ?: "DLsite 字幕加载失败")
    }

    private fun validateUrl(url: String) {
        val uri = runCatching { URI(url) }.getOrNull() ?: throw IOException("字幕地址不合法")
        val scheme = uri.scheme.orEmpty().lowercase()
        val host = uri.host.orEmpty().lowercase()
        val local = host == "127.0.0.1" || host == "localhost" || host == "::1"
        if (scheme != "https" && !(scheme == "http" && local)) throw IOException("字幕地址必须使用 HTTPS")
    }

    companion object {
        const val MAX_BYTES = 5 * 1024 * 1024
    }
}
