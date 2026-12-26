package com.kiite.player.data

import android.content.Context
import com.kiite.player.core.DlsitePurchase
import com.kiite.player.core.DlsiteWork
import java.io.File
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** 把抓到的 DLsite 作品信息缓存到本地，避免每次重扫都联网。 */
class DlsiteStore(context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val file = File(context.filesDir, "dlsite-works.json")
    private val purchasesFile = File(context.filesDir, "dlsite-purchases.json")
    private val titleLinksFile = File(context.filesDir, "dlsite-title-links.json")
    /** 旧版明文快照（只用于迁移读取，迁移成功后删除）。 */
    private val cookiesFile = File(context.filesDir, "dlsite-cookies.json")
    /** Keystore 加密后的登录态快照。 */
    private val cookiesEncFile = File(context.filesDir, "dlsite-cookies.enc")
    private val cookieCipher: SecretCipher = KeystoreSecretCipher("kiite_dlsite_cookies_v1")

    fun load(): Map<String, DlsiteWork> =
        AtomicFiles.readOrQuarantine(file) {
            json.decodeFromString(ListSerializer(DlsiteWork.serializer()), it).associateBy { w -> w.code }
        } ?: emptyMap()

    fun save(works: Map<String, DlsiteWork>) {
        AtomicFiles.writeText(
            file,
            json.encodeToString(ListSerializer(DlsiteWork.serializer()), works.values.toList()),
        )
    }

    /**
     * 「按标题识别」的映射：归一化标题 → 作品编号。
     *
     * 不记项目路径：用户整理文件夹时目录会移动/改名，只要文件夹标题还在就能继续认出来。
     */
    fun loadTitleLinks(): Map<String, String> =
        AtomicFiles.readOrQuarantine(titleLinksFile) {
            json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), it)
        } ?: emptyMap()

    fun saveTitleLinks(links: Map<String, String>) {
        AtomicFiles.writeText(
            titleLinksFile,
            json.encodeToString(MapSerializer(String.serializer(), String.serializer()), links),
        )
    }

    /** 已购列表持久化：重启后主页能直接显示「已购未下载」，不用每次手动同步。 */
    fun loadPurchases(): List<DlsitePurchase> =
        AtomicFiles.readOrQuarantine(purchasesFile) {
            json.decodeFromString(ListSerializer(DlsitePurchase.serializer()), it)
        } ?: emptyList()

    fun savePurchases(list: List<DlsitePurchase>) {
        AtomicFiles.writeText(
            purchasesFile,
            json.encodeToString(ListSerializer(DlsitePurchase.serializer()), list),
        )
    }

    fun clearPurchases() {
        runCatching { purchasesFile.delete() }
    }

    // ---------- 登录态快照 ----------

    /**
     * 上次登录有效时的 Cookie 快照（url → 原始 Cookie 头）。
     *
     * 为什么要自己存一份：登录态完全活在 WebView 的 `CookieManager` 里，而 DLsite 的
     * 会话 Cookie 很可能是 **session cookie**（没有过期时间）—— 系统清理 WebView 数据、
     * 部分机型重启后直接丢，表现就是「每次退出应用都要重新登录」。
     * 存到 filesDir 之后，启动时先写回 CookieManager 再联网验证，丢一次也能自己长回来。
     *
     * 只存 dlsite.com 及其子域的 Cookie，和备份导出用的是同一份结构。
     */
    fun loadCookies(): Map<String, String> {
        if (cookiesEncFile.isFile) {
            return try {
                val plain = cookieCipher.decrypt(cookiesEncFile.readBytes())
                json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), plain.toString(Charsets.UTF_8))
            } catch (_: Exception) {
                // 密钥不可用或密文损坏：清掉坏密文，绝不回退写明文
                runCatching { cookiesEncFile.delete() }
                emptyMap()
            }
        }
        if (!cookiesFile.isFile) return emptyMap()
        val legacy = AtomicFiles.readOrQuarantine(cookiesFile) {
            json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), it)
        } ?: return emptyMap()
        if (saveCookies(legacy)) runCatching { cookiesFile.delete() }
        return legacy
    }

    fun saveCookies(snapshot: Map<String, String>): Boolean {
        if (snapshot.isEmpty()) return true
        return try {
            val plain = json.encodeToString(MapSerializer(String.serializer(), String.serializer()), snapshot)
                .toByteArray(Charsets.UTF_8)
            val ok = AtomicFiles.writeBytes(cookiesEncFile, cookieCipher.encrypt(plain))
            if (ok) runCatching { cookiesFile.delete() }
            ok
        } catch (_: Exception) {
            false
        }
    }

    fun clearCookies() {
        runCatching { cookiesEncFile.delete() }
        runCatching { cookiesFile.delete() }
    }
}

/** WebView 登录后 Cookie 可能散落在这些子域上，收集时逐一查。 */
val DLsiteCookieUrls = listOf(
    "https://www.dlsite.com",
    "https://login.dlsite.com",
    "https://ssl.dlsite.com",
)

/**
 * 收集 DLsite 的 Cookie 头。
 * WebView 的 Cookie 存在系统的 CookieManager 里，HttpURLConnection 不会自动带上，必须手动转发；
 * 而且登录 Cookie 可能落在其它子域 / 路径上，只查 www 根路径经常取不到。
 */
fun dlsiteCookieHeader(): String? {
    val cm = android.webkit.CookieManager.getInstance()
    runCatching { cm.flush() }
    val pairs = LinkedHashMap<String, String>()
    for (u in DLsiteCookieUrls) {
        val raw = runCatching { cm.getCookie(u) }.getOrNull() ?: continue
        for (part in raw.split(";")) {
            val kv = part.trim()
            if (kv.isEmpty() || !kv.contains('=')) continue
            pairs[kv.substringBefore('=')] = kv
        }
    }
    return if (pairs.isEmpty()) null else pairs.values.joinToString("; ")
}

/** 诊断用：当前收集到多少个 Cookie。 */
fun dlsiteCookieCount(): Int =
    dlsiteCookieHeader()?.split(";")?.count { it.isNotBlank() } ?: 0

/** 退出登录：清掉所有 Cookie。 */
fun clearDlsiteSession() {
    android.webkit.CookieManager.getInstance().removeAllCookies(null)
    android.webkit.CookieManager.getInstance().flush()
}

/** 备份用：把 DLsite 各子域下的 Cookie 原样抓成 url → 头。 */
fun dlsiteCookiesSnapshot(): Map<String, String> {
    val cm = android.webkit.CookieManager.getInstance()
    runCatching { cm.flush() }
    val out = LinkedHashMap<String, String>()
    for (u in DLsiteCookieUrls) {
        val raw = runCatching { cm.getCookie(u) }.getOrNull()?.takeIf { it.isNotBlank() } ?: continue
        out[u] = raw
    }
    return out
}

/** 恢复用：把备份里的 Cookie 逐条写回 WebView 的 CookieManager。 */
fun restoreDlsiteCookies(snapshot: Map<String, String>) {
    val cm = android.webkit.CookieManager.getInstance()
    snapshot.forEach { (url, header) ->
        header.split(';').forEach { part ->
            val kv = part.trim()
            if (kv.isEmpty() || !kv.contains('=')) return@forEach
            runCatching { cm.setCookie(url, kv) }
        }
    }
    runCatching { cm.flush() }
}

/** 从 Cookie 头里按名字取单个值（纯函数，供 Play 会话提取与单测）。 */
fun cookieValueFrom(header: String?, name: String): String? {
    if (header.isNullOrBlank()) return null
    return header.split(';')
        .map { it.trim() }
        .firstOrNull { it.contains('=') && it.substringBefore('=').trim().equals(name, ignoreCase = true) }
        ?.substringAfter('=', "")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}

/** DLsite Play 会话标识 `__DLsite_SID` 的格式校验。 */
fun validDlsitePlaySid(raw: String?): String? {
    val value = raw?.trim().orEmpty()
    return value.takeIf { Regex("[A-Za-z0-9,_-]{16,256}").matches(it) }
}

/**
 * 从 WebView CookieManager 读取 `.dlsite.com` 域上的 `__DLsite_SID`，只用于发往 play.dlsite.com。
 * 不读取 / 不导出 `play.dlsite.com` 自己的 `play_session` 等会话。
 */
fun dlsitePlaySid(): String? {
    val cm = android.webkit.CookieManager.getInstance()
    runCatching { cm.flush() }
    for (url in listOf("https://www.dlsite.com", "https://play.dlsite.com")) {
        val raw = runCatching { cm.getCookie(url) }.getOrNull() ?: continue
        cookieValueFrom(raw, "__DLsite_SID")?.let { validDlsitePlaySid(it)?.let { sid -> return sid } }
    }
    return null
}
