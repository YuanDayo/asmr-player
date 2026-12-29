package com.kiite.player.data

import com.kiite.player.core.AsmrOneAuthResponse
import com.kiite.player.core.AsmrOneCircleItem
import com.kiite.player.core.AsmrOneSearchResponse
import com.kiite.player.core.AsmrOneTagItem
import com.kiite.player.core.AsmrOneTreeNode
import com.kiite.player.core.AsmrOneTree
import com.kiite.player.core.AsmrOneVaItem
import com.kiite.player.core.AsmrOneWork
import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

class AsmrOneHttpException(val status: Int, val bodySnippet: String) :
    IOException("asmr.one HTTP $status" + if (bodySnippet.isBlank()) "" else "：$bodySnippet")

/**
 * asmr.one（Kikoeru）API：镜像池测活、guest / 正式 token 显式传入、同源才附 Bearer。
 *
 * 客户端不保存任何全局 token：guest token 由调用方（下载 controller / 播放 resolver）缓存，
 * 正式 token 由 [AsmrOneAccountStore] 加密存储，避免两种凭据混用。
 */
class AsmrOneApi(
    private val bases: List<String> = DEFAULT_BASES,
    private val transport: HttpTransport = UrlConnectionTransport(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val healthTtlMs: Long = 5 * 60_000L,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val lock = Any()
    private val healthyAt = LinkedHashMap<String, Long>()

    @Volatile
    var activeBase: String? = null
        private set

    fun configuredBases(): List<String> = bases

    fun isSameOrigin(url: String, base: String): Boolean = HttpRedirects.sameOrigin(url, base)

    /** 只有目标 URL 与当前镜像同源时才返回 Authorization 头。 */
    fun authHeadersFor(url: String, base: String, token: String?): Map<String, String> {
        if (token.isNullOrBlank() || !isSameOrigin(url, base)) return emptyMap()
        return mapOf("Authorization" to "Bearer $token")
    }

    suspend fun health(base: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resp = transport.execute(HttpRequest(url = base.trimEnd('/') + "/api/health"))
            if (resp.status == 200) {
                synchronized(lock) {
                    healthyAt[base] = clock()
                    if (activeBase == null) activeBase = base
                }
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    /** 选一个可用镜像：优先最近可用且未过期的；4xx 不当作镜像故障去盲目切换。 */
    suspend fun resolveBase(forceRefresh: Boolean = false): String {
        val now = clock()
        if (!forceRefresh) {
            val cached = activeBase
            if (cached != null && !isExpired(cached, now)) return cached
        }
        for (base in bases) {
            if (!forceRefresh && !isExpired(base, now) && isCachedHealthy(base)) {
                activeBase = base
                return base
            }
            if (health(base)) {
                activeBase = base
                return base
            }
        }
        throw IOException("所有 asmr.one 镜像当前都不可用")
    }

    private fun isCachedHealthy(base: String): Boolean =
        synchronized(lock) { healthyAt[base] != null }

    private fun isExpired(base: String, now: Long): Boolean =
        synchronized(lock) { healthyAt[base]?.let { now - it >= healthTtlMs } ?: true }

    suspend fun loginGuest(base: String? = null): Pair<String, AsmrOneAuthResponse> = withContext(Dispatchers.IO) {
        val target = base ?: resolveBase()
        val body = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put("name", kotlinx.serialization.json.JsonPrimitive("guest"))
                put("password", kotlinx.serialization.json.JsonPrimitive("guest"))
            },
        ).toByteArray(Charsets.UTF_8)
        val resp = transport.execute(
            HttpRequest(
                method = "POST",
                url = target.trimEnd('/') + "/api/auth/me",
                headers = mapOf("Content-Type" to "application/json", "Accept" to "application/json"),
                body = body,
            ),
        )
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        val parsed = json.decodeFromString(AsmrOneAuthResponse.serializer(), resp.text())
        val token = parsed.token?.takeIf { it.isNotBlank() }
            ?: throw IOException("登录响应里没有 token")
        activeBase = target
        token to parsed
    }

    /** 校验正式账号 token（GET /api/auth/me）。401/403 由调用方标记需重登。 */
    suspend fun validateToken(base: String, token: String): AsmrOneAuthResponse = withContext(Dispatchers.IO) {
        val resp = request(base, "/api/auth/me", "GET", token = token)
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        json.decodeFromString(AsmrOneAuthResponse.serializer(), resp.text())
    }

    suspend fun request(
        base: String,
        pathOrUrl: String,
        method: String = "GET",
        token: String? = null,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
    ): HttpResponse = withContext(Dispatchers.IO) {
        val url = if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) {
            pathOrUrl
        } else {
            base.trimEnd('/') + "/" + pathOrUrl.trimStart('/')
        }
        val merged = LinkedHashMap<String, String>()
        merged["Accept"] = "application/json"
        merged.putAll(authHeadersFor(url, base, token))
        merged.putAll(headers)
        val resp = HttpRedirects.executeFollowing(
            HttpRequest(
                method = method,
                url = url,
                headers = merged,
                body = body,
                connectTimeoutMs = 15_000,
                readTimeoutMs = 25_000,
            ),
            transport,
        )
        if (resp.status in 200..299) {
            if (base in bases) activeBase = base
            resp
        } else {
            resp
        }
    }

    suspend fun search(keyword: String, page: Int = 1, base: String? = null): Pair<AsmrOneSearchResponse, String> {
        val target = base ?: resolveBase()
        val kw = URLEncoder.encode(keyword.trim(), Charsets.UTF_8.name()).replace("+", "%20")
        val resp = request(target, "/api/search/$kw?order=dl_count&sort=desc&page=$page&subtitle=0")
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        return json.decodeFromString(AsmrOneSearchResponse.serializer(), resp.text()) to target
    }

    suspend fun tracksRaw(workId: Long, token: String, base: String? = null): Pair<String, String> {
        val target = base ?: resolveBase()
        val resp = request(target, "/api/tracks/$workId", token = token)
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        return resp.text() to target
    }

    suspend fun tracks(workId: Long, token: String, base: String? = null): AsmrOneTreeNode {
        val (raw, target) = tracksRaw(workId, token, base)
        activeBase = target
        return AsmrOneTree.parseRoot(raw, json)
    }

    suspend fun work(workId: Long, base: String? = null): AsmrOneWork {
        val target = base ?: resolveBase()
        val resp = request(target, "/api/work/$workId")
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        return json.decodeFromString(AsmrOneWork.serializer(), resp.text())
    }

    /** 正式账号登录（密码只在本次请求内存中使用，调用方不得落盘）。 */
    suspend fun loginUser(name: String, password: String, base: String? = null): Pair<String, AsmrOneAuthResponse> = withContext(Dispatchers.IO) {
        val target = base ?: resolveBase()
        val body = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put("name", kotlinx.serialization.json.JsonPrimitive(name))
                put("password", kotlinx.serialization.json.JsonPrimitive(password))
            },
        ).toByteArray(Charsets.UTF_8)
        val resp = transport.execute(
            HttpRequest(
                method = "POST",
                url = target.trimEnd('/') + "/api/auth/me",
                headers = mapOf("Content-Type" to "application/json", "Accept" to "application/json"),
                body = body,
            ),
        )
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        val parsed = json.decodeFromString(AsmrOneAuthResponse.serializer(), resp.text())
        val token = parsed.token?.takeIf { it.isNotBlank() } ?: throw IOException("登录响应里没有 token")
        activeBase = target
        token to parsed
    }

    suspend fun worksPage(
        page: Int = 1,
        pageSize: Int = 20,
        order: String = "dl_count",
        sort: String = "desc",
        subtitle: Int = 0,
        base: String? = null,
    ): AsmrOneSearchResponse {
        val target = base ?: resolveBase()
        val resp = request(
            target,
            "/api/works?page=$page&pageSize=$pageSize&order=$order&sort=$sort&subtitle=$subtitle",
        )
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        return json.decodeFromString(AsmrOneSearchResponse.serializer(), resp.text())
    }

    suspend fun searchPaged(
        keyword: String,
        page: Int = 1,
        pageSize: Int = 20,
        order: String = "dl_count",
        sort: String = "desc",
        subtitle: Int = 0,
        base: String? = null,
    ): AsmrOneSearchResponse {
        val target = base ?: resolveBase()
        val kw = URLEncoder.encode(keyword.trim(), Charsets.UTF_8.name()).replace("+", "%20")
        val resp = request(
            target,
            "/api/search/$kw?order=$order&sort=$sort&page=$page&pageSize=$pageSize&subtitle=$subtitle",
        )
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        return json.decodeFromString(AsmrOneSearchResponse.serializer(), resp.text())
    }

    /** 云端探索的分类候选：标签 / 社团 / 声优（公开接口，无需登录）。 */
    suspend fun tags(): List<AsmrOneTagItem> = requestList("/api/tags/", AsmrOneTagItem.serializer())

    suspend fun circles(): List<AsmrOneCircleItem> = requestList("/api/circles/", AsmrOneCircleItem.serializer())

    suspend fun vas(): List<AsmrOneVaItem> = requestList("/api/vas/", AsmrOneVaItem.serializer())

    private suspend fun <T> requestList(path: String, serializer: KSerializer<T>): List<T> {
        val resp = request(resolveBase(), path)
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        return json.decodeFromString(ListSerializer(serializer), resp.text())
    }

    /**
     * 按分类（tags / circles / vas）找作品：GET /api/{kind}/{id}/works。
     * 返回结构与 /api/works 一致（works + pagination）。
     */
    suspend fun facetWorks(
        kind: String,
        id: String,
        page: Int = 1,
        pageSize: Int = 20,
        order: String = "dl_count",
        sort: String = "desc",
        subtitle: Int = 0,
        keyword: String? = null,
    ): AsmrOneSearchResponse {
        val encId = URLEncoder.encode(id, Charsets.UTF_8.name()).replace("+", "%20")
        val kw = keyword?.trim().orEmpty()
        val path = buildString {
            append("/api/$kind/$encId/works?page=$page&pageSize=$pageSize&order=$order&sort=$sort&subtitle=$subtitle")
            if (kw.isNotEmpty()) {
                append("&keyword=" + URLEncoder.encode(kw, Charsets.UTF_8.name()).replace("+", "%20"))
            }
        }
        val resp = request(resolveBase(), path)
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        return json.decodeFromString(AsmrOneSearchResponse.serializer(), resp.text())
    }

    suspend fun playlistsPage(
        token: String,
        page: Int = 1,
        pageSize: Int = 100,
    ): com.kiite.player.core.AsmrPlaylistListResponse {
        val resp = request(
            resolveBase(),
            "/api/playlist/get-playlists?page=$page&pageSize=$pageSize&filterBy=all",
            token = token,
        )
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        return json.decodeFromString(com.kiite.player.core.AsmrPlaylistListResponse.serializer(), resp.text())
    }

    suspend fun playlists(token: String): List<com.kiite.player.core.AsmrPlaylist> =
        playlistsPage(token).playlists

    suspend fun playlistWorks(token: String, playlistId: String, page: Int = 1, pageSize: Int = 50): AsmrOneSearchResponse {
        val pid = URLEncoder.encode(playlistId, Charsets.UTF_8.name())
        val resp = request(resolveBase(), "/api/playlist/get-playlist-works?id=$pid&page=$page&pageSize=$pageSize", token = token)
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        return json.decodeFromString(AsmrOneSearchResponse.serializer(), resp.text())
    }

    suspend fun workExistStatus(token: String, workId: Long): List<com.kiite.player.core.AsmrPlaylist> {
        val resp = request(resolveBase(), "/api/playlist/get-work-exist-status-in-my-playlists?workID=$workId", token = token)
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        return json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(com.kiite.player.core.AsmrPlaylist.serializer()),
            resp.text(),
        )
    }

    suspend fun reviews(token: String, filter: String? = null, page: Int = 1, pageSize: Int = 20): AsmrOneSearchResponse {
        val f = if (filter.isNullOrBlank()) "" else "&filter=$filter"
        val resp = request(resolveBase(), "/api/review?page=$page&pageSize=$pageSize&order=updated_at&sort=desc$f", token = token)
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
        return json.decodeFromString(AsmrOneSearchResponse.serializer(), resp.text())
    }

    /** 打星：只提交 rating 单字段（不触碰 review_text）；null 表示清除评分。 */
    suspend fun putReviewRating(token: String, workId: Long, rating: Int?) {
        val body = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put("work_id", kotlinx.serialization.json.JsonPrimitive(workId))
                put(
                    "rating",
                    rating?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull,
                )
            },
        ).toByteArray(Charsets.UTF_8)
        val resp = request(
            resolveBase(),
            "/api/review?starOnly=true&progressOnly=false",
            method = "PUT",
            token = token,
            headers = mapOf("Content-Type" to "application/json"),
            body = body,
        )
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
    }

    /** 收听标记：只提交 progress 单字段；null 表示清除标记。 */
    suspend fun putReviewProgress(token: String, workId: Long, progress: com.kiite.player.core.AsmrProgress?) {
        val body = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put("work_id", kotlinx.serialization.json.JsonPrimitive(workId))
                put(
                    "progress",
                    progress?.let { kotlinx.serialization.json.JsonPrimitive(it.apiValue) } ?: kotlinx.serialization.json.JsonNull,
                )
            },
        ).toByteArray(Charsets.UTF_8)
        val resp = request(
            resolveBase(),
            "/api/review?starOnly=false&progressOnly=true",
            method = "PUT",
            token = token,
            headers = mapOf("Content-Type" to "application/json"),
            body = body,
        )
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
    }

    /** 加入歌单：works 必须是 RJ 字符串数组。 */
    suspend fun addToPlaylist(token: String, playlistId: String, workCodes: List<String>) {
        val body = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put("id", kotlinx.serialization.json.JsonPrimitive(playlistId))
                put(
                    "works",
                    kotlinx.serialization.json.JsonArray(workCodes.map { kotlinx.serialization.json.JsonPrimitive(it) }),
                )
            },
        ).toByteArray(Charsets.UTF_8)
        val resp = request(
            resolveBase(),
            "/api/playlist/add-works-to-playlist",
            method = "POST",
            token = token,
            headers = mapOf("Content-Type" to "application/json"),
            body = body,
        )
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
    }

    /** 从歌单移除：works 必须是数字 workId 数组（与加入接口类型不同）。 */
    suspend fun removeFromPlaylist(token: String, playlistId: String, workIds: List<Long>) {
        val body = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put("id", kotlinx.serialization.json.JsonPrimitive(playlistId))
                put(
                    "works",
                    kotlinx.serialization.json.JsonArray(workIds.map { kotlinx.serialization.json.JsonPrimitive(it) }),
                )
            },
        ).toByteArray(Charsets.UTF_8)
        val resp = request(
            resolveBase(),
            "/api/playlist/remove-works-from-playlist",
            method = "POST",
            token = token,
            headers = mapOf("Content-Type" to "application/json"),
            body = body,
        )
        if (resp.status !in 200..299) throw AsmrOneHttpException(resp.status, resp.text().take(120))
    }

    companion object {
        val DEFAULT_BASES = listOf(
            "https://api.asmr.one",
            "https://api.asmr-100.com",
            "https://api.asmr-200.com",
            "https://api.asmr-300.com",
        )
    }
}

/** guest token 的内存缓存：只活在进程内，不落盘、不与正式账号 token 混用。 */
class AsmrGuestTokenProvider(
    private val api: AsmrOneApi,
    private val preferredBase: () -> String? = { api.activeBase },
) {
    @Volatile
    private var token: String? = null
    private val lock = kotlinx.coroutines.sync.Mutex()

    suspend fun token(forceRefresh: Boolean): String {
        val cached = token
        if (!forceRefresh && !cached.isNullOrBlank()) return cached
        return lock.withLock {
            if (!forceRefresh) {
                val again = token
                if (!again.isNullOrBlank()) return@withLock again
            }
            val base = preferredBase() ?: api.resolveBase()
            val (fresh, _) = api.loginGuest(base)
            token = fresh
            fresh
        }
    }

    fun clear() {
        token = null
    }
}
