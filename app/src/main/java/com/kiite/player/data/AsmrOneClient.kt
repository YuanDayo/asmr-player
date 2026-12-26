package com.kiite.player.data

import com.kiite.player.core.AsmrOneSearchResponse
import com.kiite.player.core.AsmrOneTreeNode
import com.kiite.player.core.AsmrOneTree
import com.kiite.player.core.AsmrOneWork
import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

/**
 * asmr.one 搜索 / 登录 / 文件树的既有同步入口（给下载链路与现有 UI 复用）。
 *
 * 镜像池与同源 Bearer 规则在 [AsmrOneApi]；这里只保留同步外观与既有行为，
 * 下载 / 播放等新代码应直接用 [AsmrOneApi]。
 */
object AsmrOneClient {

    private val api = AsmrOneApi()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** 登录成功时记住可用的 API 域名，后续请求直接用它。 */
    val activeBase: String
        get() = api.activeBase ?: api.configuredBases().first()

    /** 作品页（网页端是 SPA，供 WebView 打开后手动挑选文件下载）。 */
    fun workPageUrl(work: AsmrOneWork): String = "https://www.asmr.one/work/" + work.id

    /** 目标 URL 与当前镜像同源时才返回 Authorization 头；跨域媒体地址绝不带 token。 */
    fun authHeaderFor(url: String, token: String?): String? =
        api.authHeadersFor(url, activeBase, token)["Authorization"]

    fun isSameOrigin(url: String, base: String = activeBase): Boolean = HttpRedirects.sameOrigin(url, base)

    fun search(keyword: String, page: Int = 1): Result<Pair<List<AsmrOneWork>, Int>> = runCatching {
        val kw = keyword.trim()
        require(kw.isNotEmpty()) { "关键词为空" }
        val (resp, _) = runBlocking { api.search(kw, page) }
        resp.works to (resp.pagination?.totalCount ?: resp.works.size)
    }

    /**
     * 访客登录拿 Bearer token（guest/guest，免费站的公开约定）。
     * 依次尝试各官方域名，成功的那个记进 [activeBase]。
     */
    fun login(name: String = "guest", password: String = "guest"): Result<Pair<String, String>> = runCatching {
        require(name == "guest" && password == "guest") { "AsmrOneClient 仅支持 guest 登录；正式账号走 AsmrOneApi" }
        runBlocking {
            var last: Throwable? = null
            val bases = listOfNotNull(api.activeBase) + api.configuredBases().filter { it != api.activeBase }
            for (base in bases) {
                val outcome = runCatching { api.loginGuest(base) }
                outcome.onSuccess { return@runBlocking it.first to base }
                last = outcome.exceptionOrNull()
            }
            throw last ?: IOException("所有 asmr.one 域名都登录失败")
        }
    }

    /** 拉作品文件树（需 Bearer token），端点 `/api/tracks/{id}`。 */
    fun tree(workId: Long, token: String): Result<AsmrOneTreeNode> = runCatching {
        val (raw, _) = runBlocking { api.tracksRaw(workId, token) }
        lastTreeRaw = raw
        AsmrOneTree.parseRoot(raw, json)
    }

    /** 最近一次 /api/tracks 的原始响应（选择页「原始数据」用来排查字段差异）。 */
    @Volatile
    var lastTreeRaw: String = ""
        private set

    /**
     * 把节点里的 source（[AsmrOneTree.normalize] 归一化后的下载说明）变成完整 URL。
     */
    fun urlFor(workId: Long, source: String): String = when {
        source.startsWith("http://") || source.startsWith("https://") -> source
        source.startsWith("/") -> activeBase + source
        source.startsWith(AsmrOneTree.HASH_TAG) ->
            activeBase + "/api/media/download/" + source.removePrefix(AsmrOneTree.HASH_TAG)
        else -> mediaUrl(workId, source)
    }

    /** 媒体下载直链：/api/media/{workId}/{相对路径}（路径按段 URL 编码，保留 /）。 */
    fun mediaUrl(workId: Long, source: String): String =
        activeBase + "/api/media/" + workId + "/" +
            source.trim('/').split('/').joinToString("/") {
                URLEncoder.encode(it, "UTF-8").replace("+", "%20")
            }

    fun totalFromContentRange(header: String?): Long? =
        header?.substringAfterLast('/', "")
            ?.trim()
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
}
