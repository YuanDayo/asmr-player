package com.kiite.player.data

import com.kiite.player.AppInfo
import com.kiite.player.core.SemVer
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * 一条更新提示。
 *
 * [url] 是给人看的 Release 页面；[apkUrl] 只在能确认是真实 Release 资产时才有值
 * （GitHub API 的 asset 列表 / version.json 显式声明），不允许拼接猜测。
 * [sha256] 是 **APK 文件摘要**，用来校验下载完整性，跟签名证书指纹不是一回事。
 */
@Serializable
data class UpdateInfo(
    val tag: String,
    val url: String,
    val notes: String = "",
    val apkUrl: String? = null,
    val sha256: String? = null,
    val prerelease: Boolean = false,
)

/**
 * 检查新版本。
 *
 * 以前的做法是「按来源顺序逐个试，任意一个**成功返回**就结束」：正式版用户没问题
 * （`version.json` 就是正式通道），但测试版用户在 `version.json` 里永远看到旧正式版
 * —— 第一条源正常返回「无需更新」后就停了，GitHub API / 网页源根本走不到，
 * 于是「应用内下载更新」对 beta 用户形同不存在。
 *
 * 现在四个来源**全部**查一遍，把各自给出的候选版本合并后用
 * [pickBest] 选出版本最高、且信息最全（带 APK 地址与 SHA-256）的那一个：
 *  1. jsDelivr CDN 上的 version.json（正式通道，国内可达性最好）
 *  2. raw.githubusercontent.com 上的 version.json
 *  3. GitHub Releases API 的版本列表（**含预发布**，测试版用户靠它拿到 beta 包；
 *     能顺带拿到 APK 直链与 GitHub 资产 `digest`，缺失时再读同 Release 的 sha256.txt）
 *  4. GitHub Releases 网页的 302 跳转（只识正式版；仅作最后的版本提示，无直链）
 *
 * 版本比较走 [SemVer]；正式版用户不会收到 beta/alpha/rc，预发布用户可升到更高的
 * beta 或正式版。只有所有来源都失败才报错；有一个来源成功但没有新版本 → 已是最新。
 */
object UpdateChecker {
    private val json = Json { ignoreUnknownKeys = true }
    private const val REPO = "YuanDayo/asmr-player"
    private const val FALLBACK_URL = "https://github.com/YuanDayo/asmr-player/releases/latest"

    data class Result(val info: UpdateInfo?, val error: String?)

    @Serializable
    private data class Asset(
        val name: String = "",
        val browser_download_url: String = "",
        val digest: String = "",
    )

    @Serializable
    private data class Release(
        val tag_name: String = "",
        val html_url: String = "",
        val body: String = "",
        val prerelease: Boolean = false,
        val draft: Boolean = false,
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    private data class VersionFile(
        val version: String = "",
        val versionCode: Int = 0,
        val url: String = "",
        val notes: String = "",
        val apkUrl: String = "",
        val sha256: String = "",
    )

    /**
     * 一个来源给出的候选版本（纯数据，[pickBest] 可 JVM 单测）：
     * [tag] 已规范化（无 `v` 前缀），[versionCode] 只有 version.json 能给出（GitHub API 没有）。
     */
    internal data class Candidate(
        val tag: String,
        val versionCode: Int,
        val info: UpdateInfo,
    )

    fun check(): UpdateInfo? = checkVerbose().info

    fun checkVerbose(): Result {
        val errors = mutableListOf<String>()
        var okSources = 0
        val candidates = mutableListOf<Candidate>()
        val sources: List<Pair<String, () -> List<Candidate>>> = listOf(
            "jsDelivr" to { listOfNotNull(fromVersionFile("https://cdn.jsdelivr.net/gh/" + REPO + "@main/version.json")) },
            "raw.github" to { listOfNotNull(fromVersionFile("https://raw.githubusercontent.com/" + REPO + "/main/version.json")) },
            "api" to { fromApiList() },
            "web" to { listOfNotNull(fromWeb()) },
        )
        for ((name, src) in sources) {
            try {
                candidates += src()
                okSources++
            } catch (t: Throwable) {
                errors += name + ": " + (t.message ?: t.javaClass.simpleName)
            }
        }
        val best = pickBest(candidates, AppInfo.VERSION_NAME, AppInfo.VERSION_CODE)
        if (best != null) return Result(best.info, null)
        if (okSources > 0) return Result(null, null)
        return Result(null, errors.joinToString(" / ").take(220))
    }

    /**
     * 从所有来源的候选里选最终提示的版本：先按「是否真的更新」（通道策略 + 版本比较），
     * 再在合格的里面取版本最高者；同一版本多个来源都有时取信息最全的（有 APK 直链、有摘要）。
     */
    internal fun pickBest(candidates: List<Candidate>, current: String, currentCode: Int): Candidate? {
        val allowed = candidates.filter { c ->
            c.tag.isNotBlank() && shouldUpdate(c.tag, c.versionCode, c.info.prerelease, current, currentCode)
        }
        return allowed.reduceOrNull { a, b -> if (better(b, a)) b else a }
    }

    private fun better(a: Candidate, b: Candidate): Boolean {
        if (a.versionCode > 0 && b.versionCode > 0 && a.versionCode != b.versionCode) {
            return a.versionCode > b.versionCode
        }
        val cmp = SemVer.compare(a.tag, b.tag)
        if (cmp != 0) return cmp > 0
        return richness(a.info) > richness(b.info)
    }

    /** 同版本候选里，能应用内下载（直链 + 摘要齐全）的来源优先。 */
    private fun richness(info: UpdateInfo): Int =
        (if (!info.apkUrl.isNullOrBlank()) 2 else 0) + (if (UpdateCoreLike.shaOk(info.sha256)) 1 else 0)

    /**
     * 摘要是否至少是「64 位十六进制（可带 sha256: 前缀）」的合格形态。
     * 这里不直接依赖 update 包的 UpdateCore，避免 data → update 的反向耦合；规则保持同步。
     */
    private object UpdateCoreLike {
        fun shaOk(raw: String?): Boolean {
            val s = raw?.trim()?.lowercase()?.removePrefix("sha256:")?.trim() ?: return false
            return s.length == 64 && s.all { it in '0'..'9' || it in 'a'..'f' }
        }
    }

    private fun http(url: String, accept: String? = null, follow: Boolean = true): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 12_000
            instanceFollowRedirects = follow
            setRequestProperty("User-Agent", "kiite-player")
            if (accept != null) setRequestProperty("Accept", accept)
        }
        try {
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 是否应该提示更新。
     *
     * - 正在用正式版的人不接收预发布包（beta/alpha/rc），避免普通用户被推到测试版；
     * - 正在用预发布的人可以升到正式版，也可以升到更高的 beta；
     * - 两个来源都有 versionCode 时以它为准，否则退回 SemVer 比较。
     */
    internal fun shouldUpdate(
        latest: String,
        latestCode: Int,
        prereleaseFlag: Boolean,
        current: String = AppInfo.VERSION_NAME,
        currentCode: Int = AppInfo.VERSION_CODE,
    ): Boolean {
        val candidateIsPre = prereleaseFlag || SemVer.isPrerelease(latest)
        if (candidateIsPre && !SemVer.isPrerelease(current)) return false
        if (latestCode > 0) return latestCode > currentCode
        return SemVer.compare(latest, current) > 0
    }

    private fun buildCandidate(
        rawTag: String,
        pageUrl: String,
        notes: String,
        apkUrl: String? = null,
        sha256: String? = null,
        versionCode: Int = 0,
        prereleaseFlag: Boolean = false,
    ): Candidate? {
        val latest = SemVer.normalize(rawTag)
        if (latest.isBlank()) throw IllegalStateException("版本号为空")
        return Candidate(
            tag = latest,
            versionCode = versionCode,
            info = UpdateInfo(
                tag = "v" + latest,
                url = pageUrl.ifBlank { FALLBACK_URL },
                notes = notes,
                apkUrl = apkUrl?.takeIf { it.isNotBlank() },
                sha256 = sha256?.takeIf { it.isNotBlank() },
                prerelease = prereleaseFlag || SemVer.isPrerelease(latest),
            ),
        )
    }

    private fun fromVersionFile(url: String): Candidate? {
        val vf = json.decodeFromString(VersionFile.serializer(), http(url))
        return buildCandidate(
            rawTag = vf.version,
            pageUrl = vf.url,
            notes = vf.notes,
            apkUrl = vf.apkUrl,
            sha256 = vf.sha256,
            versionCode = vf.versionCode,
        )
    }

    /**
     * 拉最近 20 条 Release（含预发布与历史版本），逐条转候选。
     * 摘要优先取资产自带的 `digest`（`sha256:...`），没有就下载同 Release 的小文本
     * `*sha256.txt` 解析出对应 APK 的哈希；两者都没有时该条仍可提示更新，只是只能去发布页下载。
     */
    private fun fromApiList(): List<Candidate> {
        val text = http(
            "https://api.github.com/repos/" + REPO + "/releases?per_page=20",
            accept = "application/vnd.github+json",
        )
        val rels = json.decodeFromString(ListSerializer(Release.serializer()), text)
        return rels.filter { !it.draft && it.tag_name.isNotBlank() }.mapNotNull { rel ->
            val apk = rel.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            var sha = apk?.digest?.removePrefix("sha256:")?.trim()?.takeIf { it.isNotEmpty() }
            if (sha == null && apk != null) {
                val shaAsset = rel.assets.firstOrNull {
                    it.name.contains("sha256", ignoreCase = true) && it.browser_download_url.startsWith("https://")
                }
                if (shaAsset != null) {
                    sha = runCatching { parseShaFile(http(shaAsset.browser_download_url), apk.name) }.getOrNull()
                }
            }
            buildCandidate(
                rawTag = rel.tag_name,
                pageUrl = rel.html_url,
                notes = rel.body.take(500),
                apkUrl = apk?.browser_download_url,
                sha256 = sha,
                prereleaseFlag = rel.prerelease,
            )
        }
    }

    /**
     * 解析 Release 里的 `*-sha256.txt`（形如 `<64位hex>  ./com.kiite.player-xxx.apk`），
     * 只认 [apkName] 对应那一行；格式不符返回 null。
     */
    internal fun parseShaFile(text: String, apkName: String): String? {
        for (line in text.lineSequence()) {
            val parts = line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (parts.isEmpty()) continue
            val raw = parts[0].lowercase().removePrefix("sha256:")
            if (raw.length != 64 || raw.any { it !in '0'..'9' && it !in 'a'..'f' }) continue
            if (parts.size == 1) return raw
            val name = parts.drop(1).joinToString(" ").trim().trimStart('*')
                .substringAfterLast('/').substringAfterLast('\\')
            if (name == apkName) return raw
        }
        return null
    }

    /** 不跟随跳转，直接从 302 的 Location 取 tag（网页版比 API 更容易连通；只反映正式版）。 */
    private fun fromWeb(): Candidate? {
        val conn = (URL(FALLBACK_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 12_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "kiite-player")
        }
        val tag = try {
            val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("无跳转")
            loc.substringAfterLast("/tag/", "").trim()
        } finally {
            conn.disconnect()
        }
        return buildCandidate(rawTag = tag, pageUrl = FALLBACK_URL, notes = "")
    }

    /** 纯版本比较（不含更新通道策略）；a 比 b 新返回 true。 */
    fun isNewer(a: String, b: String): Boolean = SemVer.compare(a, b) > 0
}
