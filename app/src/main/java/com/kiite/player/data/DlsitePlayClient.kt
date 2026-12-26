package com.kiite.player.data

import com.kiite.player.core.CloudKeys
import com.kiite.player.core.DlsitePlayAuthorize
import com.kiite.player.core.DlsitePlayCloudflareChallengeException
import com.kiite.player.core.DlsitePlayCount
import com.kiite.player.core.DlsitePlayException
import com.kiite.player.core.DlsitePlayGenresResponse
import com.kiite.player.core.DlsitePlayIgnore
import com.kiite.player.core.DlsitePlaySale
import com.kiite.player.core.DlsitePlaySign
import com.kiite.player.core.DlsitePlayUnauthorizedException
import com.kiite.player.core.DlsitePlayWork
import com.kiite.player.core.DlsitePlayWorksResponse
import com.kiite.player.core.DlsiteZipTree
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

data class DlsiteSignedStream(
    val url: String,
    val code: String,
    val expiresAtMs: Long,
)

/**
 * DLsite Play 客户端：api 域只带 `__DLsite_SID` 与 Play 会话 Cookie，媒体域（play.dl.dlsite.com）零 Cookie。
 *
 * 会话 Cookie（play_session / XSRF-TOKEN 等）只保存在这个实例的内存 CookieJar 里，
 * 不会写回 WebView / 商店下载用的 Cookie。签名按 workno 缓存，提前 120 秒视为过期，
 * 同一作品的并发签名请求由 Mutex 合并为一次。
 */
class DlsitePlayClient(
    private val transport: HttpTransport = UrlConnectionTransport(),
    private val apiBase: String = "https://play.dlsite.com",
    private val sidProvider: () -> String? = { null },
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jar = LinkedHashMap<String, String>()
    private val signCache = HashMap<String, CachedSign>()
    private val zipCache = HashMap<String, CachedZip>()
    private val signLock = Mutex()

    data class CachedSign(val baseUrl: String, val params: Map<String, String>, val expiresAtMs: Long)
    private data class CachedZip(val tree: DlsiteZipTree, val expiresAtMs: Long)

    private fun validSid(): String? {
        val raw = sidProvider()?.trim().orEmpty()
        return raw.takeIf { SID_PATTERN.matches(it) }
    }

    private fun cookieHeader(): String? {
        val parts = ArrayList<String>()
        validSid()?.let { parts.add("__DLsite_SID=$it") }
        synchronized(jar) {
            jar.forEach { (k, v) -> parts.add("$k=$v") }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString("; ")
    }

    private fun captureCookies(resp: HttpResponse) {
        for (setCookie in resp.headerValues("Set-Cookie")) {
            val first = setCookie.substringBefore(';')
            val name = first.substringBefore('=', "").trim()
            val value = first.substringAfter('=', "").trim()
            if (name.isEmpty() || name.equals("__DLsite_SID", ignoreCase = true)) continue
            synchronized(jar) { jar[name] = value }
        }
    }

    private fun checkCloudflare(resp: HttpResponse) {
        if (resp.header("cf-mitigated")?.contains("challenge", ignoreCase = true) == true) {
            throw DlsitePlayCloudflareChallengeException()
        }
    }

    private fun apiRequest(method: String, path: String, body: ByteArray? = null): HttpResponse {
        val headers = LinkedHashMap<String, String>()
        headers["Accept"] = "application/json"
        cookieHeader()?.let { headers["Cookie"] = it }
        if (method != "GET") {
            headers["Origin"] = apiBase
            headers["Referer"] = apiBase.trimEnd('/') + "/"
            headers["Content-Type"] = "application/json"
        }
        val resp = transport.execute(
            HttpRequest(
                method = method,
                url = apiBase.trimEnd('/') + path,
                headers = headers,
                body = body,
            ),
        )
        captureCookies(resp)
        checkCloudflare(resp)
        return resp
    }

    private fun requireOk(resp: HttpResponse, what: String): HttpResponse {
        if (resp.status == 401) throw DlsitePlayUnauthorizedException("DLsite Play 登录已失效（$what）")
        if (resp.status in 300..399) throw DlsitePlayException("$what 发生未预期重定向", resp.status)
        if (resp.status !in 200..299) throw DlsitePlayException("$what 失败：HTTP ${resp.status}", resp.status)
        return resp
    }

    suspend fun authorize(): DlsitePlayAuthorize = withContext(Dispatchers.IO) {
        val resp = apiRequest("GET", "/api/authorize")
        if (resp.status == 401) throw DlsitePlayUnauthorizedException()
        requireOk(resp, "authorize")
        val parsed = json.decodeFromString(DlsitePlayAuthorize.serializer(), resp.text())
        if (!parsed.isAuthorized) throw DlsitePlayUnauthorizedException("DLsite Play 未授权，请重新登录")
        parsed
    }

    suspend fun count(last: Int = 0): DlsitePlayCount = withContext(Dispatchers.IO) {
        val resp = requireOk(apiRequest("GET", "/api/v4/content/count?last=$last"), "count")
        json.decodeFromString(DlsitePlayCount.serializer(), resp.text())
    }

    suspend fun sales(last: Int = 0): List<DlsitePlaySale> = withContext(Dispatchers.IO) {
        val resp = requireOk(apiRequest("GET", "/api/v4/content/sales?last=$last"), "sales")
        json.decodeFromString(ListSerializer(DlsitePlaySale.serializer()), resp.text())
    }

    suspend fun works(codes: List<String>): List<DlsitePlayWork> = withContext(Dispatchers.IO) {
        val normalized = codes.mapNotNull { CloudKeys.normalizeDlsiteCode(it) }.distinct()
        if (normalized.isEmpty()) return@withContext emptyList()
        val body = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put(
                    "worknos",
                    kotlinx.serialization.json.JsonArray(
                        normalized.map { kotlinx.serialization.json.JsonPrimitive(it) },
                    ),
                )
            },
        ).toByteArray(Charsets.UTF_8)
        val resp = requireOk(apiRequest("POST", "/api/v4/content/works", body), "works")
        json.decodeFromString(DlsitePlayWorksResponse.serializer(), resp.text()).works
    }

    suspend fun ignore(): DlsitePlayIgnore = withContext(Dispatchers.IO) {
        val resp = requireOk(apiRequest("GET", "/api/ignore"), "ignore")
        json.decodeFromString(DlsitePlayIgnore.serializer(), resp.text())
    }

    suspend fun genres(ids: List<Int>): DlsitePlayGenresResponse = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext DlsitePlayGenresResponse()
        val body = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put(
                    "genre_ids",
                    kotlinx.serialization.json.JsonArray(ids.distinct().map { kotlinx.serialization.json.JsonPrimitive(it) }),
                )
            },
        ).toByteArray(Charsets.UTF_8)
        val resp = requireOk(apiRequest("POST", "/api/v3/genres", body), "genres")
        json.decodeFromString(DlsitePlayGenresResponse.serializer(), resp.text())
    }

    /** 获取（或复用未过期的）签名基础 URL；过期提前 120 秒，并发调用 single-flight。 */
    suspend fun sign(code: String): CachedSign = withContext(Dispatchers.IO) {
        val normalized = CloudKeys.normalizeDlsiteCode(code)
            ?: throw DlsitePlayException("非法 DLsite 作品编号：$code")
        signLock.withLock {
            val now = clock()
            val cached = signCache[normalized]
            if (cached != null && now < cached.expiresAtMs - EXPIRY_SKEW_MS) return@withLock cached
            val resp = requireOk(apiRequest("GET", "/api/v4/download/sign/url?workno=$normalized"), "sign/url")
            val sign = json.decodeFromString(DlsitePlaySign.serializer(), resp.text())
            val base = validateSignedUrl(sign.url, normalized)
            val expiresAt = parseExpiry(sign.expires, now)
            val entry = CachedSign(base, sign.params, expiresAt)
            signCache[normalized] = entry
            entry
        }
    }

    /** 拉取并缓存签名文件树；401/403 时作废签名、重签并重试一次。 */
    suspend fun ziptree(code: String): DlsiteZipTree = withContext(Dispatchers.IO) {
        val normalized = CloudKeys.normalizeDlsiteCode(code)
            ?: throw DlsitePlayException("非法 DLsite 作品编号：$code")
        for (attempt in 0..1) {
            val entry = sign(normalized)
            val now = clock()
            val cachedZip = zipCache[normalized]
            if (cachedZip != null && now < cachedZip.expiresAtMs - EXPIRY_SKEW_MS) return@withContext cachedZip.tree
            val url = entry.baseUrl + "ziptree.json?" + encodeParams(entry.params)
            val resp = mediaRequest(url)
            if (resp.status in 200..299) {
                val zip = json.decodeFromString(DlsiteZipTree.serializer(), resp.text())
                if (zip.workno.isNotBlank() && !zip.workno.equals(normalized, ignoreCase = true)) {
                    throw DlsitePlayException("签名文件树作品编号不匹配：${zip.workno}")
                }
                zipCache[normalized] = CachedZip(zip, entry.expiresAtMs)
                return@withContext zip
            }
            if (resp.status in setOf(401, 403) && attempt == 0) {
                invalidate(normalized)
                continue
            }
            throw DlsitePlayException("ziptree 请求失败：HTTP ${resp.status}", resp.status)
        }
        throw DlsitePlayException("ziptree 重签后仍失败")
    }

    /** 生成带 CloudFront 签名的 optimized 音频 / 字幕流地址；不附带任何 Cookie。 */
    suspend fun streamUrl(code: String, optimizedName: String): DlsiteSignedStream = withContext(Dispatchers.IO) {
        val normalized = CloudKeys.normalizeDlsiteCode(code)
            ?: throw DlsitePlayException("非法 DLsite 作品编号：$code")
        val zip = ziptree(normalized)
        val exists = zip.playfile.values.any { record ->
            record.audio?.optimized?.name == optimizedName ||
                record.text?.optimized?.name == optimizedName ||
                record.vtt?.optimized?.name == optimizedName
        }
        if (!exists) throw DlsitePlayException("文件不在 Play 清单中：$optimizedName")
        val entry = sign(normalized)
        val url = entry.baseUrl + "optimized/" + encodeSegment(optimizedName) +
            "?v=" + encodeSegment(zip.revision) +
            "&" + encodeParams(entry.params)
        DlsiteSignedStream(url, normalized, entry.expiresAtMs)
    }

    /** 当前 WebView 是否存有格式合法的 `__DLsite_SID`（仅判断本地会话，不代表已授权）。 */
    fun hasSession(): Boolean = validSid() != null

    /** 已购作品（sales 批次 → v4 详情），默认过滤用户在 Play 里隐藏的作品。 */
    suspend fun ownedWorks(): List<DlsitePlayWork> = withContext(Dispatchers.IO) {
        val sales = sales(0)
        if (sales.isEmpty()) return@withContext emptyList()
        val ignored = runCatching { ignore().works.map { it.uppercase() }.toSet() }.getOrDefault(emptySet())
        val codes = sales.map { it.workno }
            .filterNot { it.uppercase() in ignored }
            .mapNotNull { CloudKeys.normalizeDlsiteCode(it) }
            .distinct()
        if (codes.isEmpty()) emptyList() else works(codes)
    }

    fun invalidate(code: String) {
        val normalized = CloudKeys.normalizeDlsiteCode(code) ?: return
        signCache.remove(normalized)
        zipCache.remove(normalized)
    }

    /** 诊断用：内存 CookieJar 里的 Cookie 名（不含值）。 */
    fun sessionCookieNames(): Set<String> = synchronized(jar) { jar.keys.toSet() }

    private fun mediaRequest(url: String): HttpResponse = transport.execute(
        HttpRequest(
            method = "GET",
            url = url,
            headers = mapOf("Accept" to "application/json"),
        ),
    )

    private fun encodeParams(params: Map<String, String>): String =
        params.entries.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, Charsets.UTF_8.name()).replace("+", "%20") + "=" +
                URLEncoder.encode(v, Charsets.UTF_8.name()).replace("+", "%20")
        }

    private fun encodeSegment(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    companion object {
        const val EXPIRY_SKEW_MS = 120_000L
        const val SIGNED_MEDIA_HOST = "play.dl.dlsite.com"
        const val SIGNED_MEDIA_PREFIX = "https://play.dl.dlsite.com/content/work/"
        private val SID_PATTERN = Regex("[A-Za-z0-9,_-]{16,256}")

        /** 强校验签名 URL 必须指向本站媒体域且包含目标作品编号。 */
        fun validateSignedUrl(url: String, code: String): String {
            val normalized = CloudKeys.normalizeDlsiteCode(code)
                ?: throw DlsitePlayException("非法 DLsite 作品编号：$code")
            val trimmed = url.trim()
            if (!trimmed.startsWith(SIGNED_MEDIA_PREFIX)) {
                throw DlsitePlayException("签名 URL 前缀不合法")
            }
            val rest = trimmed.removePrefix(SIGNED_MEDIA_PREFIX)
            if (!rest.contains("/$normalized/", ignoreCase = true)) {
                throw DlsitePlayException("签名 URL 与作品编号不匹配")
            }
            if (trimmed.contains("?") || trimmed.contains("#")) throw DlsitePlayException("签名基础 URL 不应带查询串")
            if (trimmed.split('/').any { it == ".." || it == "." }) throw DlsitePlayException("签名基础 URL 不能包含路径穿越")
            return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        }

        /** 阶段 0 实测为带时区的 ISO 8601；同时容错 epoch 秒 / 毫秒 / 相对秒数。 */
        fun parseExpiry(raw: String, nowMs: Long): Long {
            val text = raw.trim()
            if (text.isEmpty()) throw DlsitePlayException("签名响应缺少 expires")
            runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()?.let { return it }
            runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()?.let { return it }
            val numeric = text.toDoubleOrNull() ?: throw DlsitePlayException("无法解析 expires：$text")
            return when {
                numeric > 1_000_000_000_000.0 -> numeric.toLong()
                numeric > 1_000_000_000.0 -> (numeric * 1000.0).toLong()
                else -> nowMs + (numeric * 1000.0).toLong()
            }
        }
    }
}
