package com.kiite.player.data

import com.kiite.player.core.DlsitePurchase
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 备份里一个数据文件的清单项（E2）：相对路径、大小、SHA-256、类别。 */
@Serializable
data class BackupManifestEntry(
    val path: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val kind: String = "appData",
)

/** 版本化清单：生成时间、数据版本、是否含登录凭证、逐文件校验值。 */
@Serializable
data class BackupManifest(
    val generatedAt: Long = 0L,
    val appVersion: String = "",
    val dataVersion: Int = BackupStore.CURRENT_FORMAT,
    val includesCredentials: Boolean = false,
    val entries: List<BackupManifestEntry> = emptyList(),
)

/** 备份校验结果。 */
data class BackupValidation(
    val compatible: Boolean,
    val format: Int,
    val dataVersion: Int,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val verifiedEntries: Int = 0,
    val includesCredentials: Boolean = false,
)

/**
 * 备份 / 恢复的本地文件格式。
 *
 * v1（旧版）：设置 + 头像 + DLsite Cookie + 已购清单 + 作品清单。
 * v2（批次 7）：在上面的字段之外新增 `appData`（播放历史 / 书签 / 进度 / 标签 / 作品元数据 /
 * 台本校准 / 阅读位置 / 搜索历史 / 智能集合 / 手动台本 / 隐藏作品 / 忽略台本 / 自定义封面映射 /
 * DLsite 缓存 / 下载任务等本地数据文件的原文）与 `manifest`（逐文件大小 + SHA-256、数据版本、
 * 生成时间、是否含登录凭证）。
 *
 * 登录 Cookie 默认**不**写入普通备份；用户明确勾选后才带上，并在恢复时默认不写回（需再次确认）。
 * 旧版 v1 备份仍可读取、校验（提示无逐文件校验值）与恢复。
 */
@Serializable
data class BackupFile(
    /** 格式版本：2 起带 manifest 与 appData；读取时兼容 1。 */
    val format: Int = BackupStore.CURRENT_FORMAT,
    val exportedAt: Long = 0L,
    val appVersion: String = "",
    val settings: AppSettings = AppSettings(),
    /** 自定义头像的 base64（JPEG），随备份一起走；没有则为 null。 */
    val avatarBase64: String? = null,
    /** URL → 该站点下的 Cookie 头（仅 DLsite 及其子域）。仅当用户明确选择包含登录状态时才非空。 */
    val dlsiteCookies: Map<String, String> = emptyMap(),
    /** DLsite 已购作品清单。 */
    val dlsitePurchases: List<DlsitePurchase> = emptyList(),
    /** 之前有的作品（用于换机后批量补下）。 */
    val works: List<BackupWork> = emptyList(),
    /** v2：本地数据文件相对 filesDir 的路径 → UTF-8 原文（只含白名单数据，不含 Cookie/设置）。 */
    val appData: Map<String, String> = emptyMap(),
    /** v2：版本化清单（逐文件大小 + SHA-256）。 */
    val manifest: BackupManifest = BackupManifest(),
)

/** 一条「之前有的作品」：source 只取 "dlsite" / "asmr.one"。 */
@Serializable
data class BackupWork(
    val source: String,
    val code: String,
    val title: String = "",
    /** asmr.one 的作品 id（记录过才有）；DLsite 作品为 null。 */
    val workId: Long? = null,
)

/**
 * 纳入普通备份的本地数据白名单（E2 数据资产清单中的「作品索引 / 元数据 / 历史 / 收藏 / 书签 /
 * 台本匹配 / 个性化设置」里的文件类部分）。登录态（dlsite-cookies.json）与设置 / 已购 / 头像
 * 各自有独立字段，不在这里重复。
 */
object AppDataAssets {

    data class Spec(val name: String, val label: String)

    val FILES = listOf(
        Spec("history.json", "播放历史"),
        Spec("bookmarks.json", "书签"),
        Spec("progress.json", "续播进度"),
        Spec("reading_positions.json", "台本阅读位置"),
        Spec("ratings.txt", "作品分级"),
        Spec("tags.json", "自定义标签"),
        Spec("work-meta.json", "作品标题与简介"),
        Spec("script_calibration.json", "台本校准"),
        Spec("script_relation_anchors.json", "台本文件锚点"),
        Spec("manual-links.json", "手动指定台本"),
        Spec("hidden-projects.json", "隐藏作品"),
        Spec("ignored-script-tracks.json", "忽略的台本提醒"),
        Spec("custom-covers.json", "自定义封面映射"),
        Spec("search_history.json", "搜索历史"),
        Spec("smart-collections.json", "智能集合"),
        Spec("dlsite-works.json", "DLsite 元数据缓存"),
        Spec("dlsite-title-links.json", "DLsite 标题识别映射"),
        Spec("downloaded-codes.txt", "已下载编号"),
        Spec("download_tasks.json", "下载任务"),
        Spec("cloud-local-favorites.json", "本机云端收藏"),
    )

    private val labels = FILES.associate { it.name to it.label }

    fun labelOf(name: String): String = labels[name] ?: name

    fun allowed(name: String): Boolean = labels.containsKey(name)

    /** 采集白名单内存在的文本数据文件（按白名单顺序）；单文件上限 8MB，读失败直接跳过。 */
    fun collect(filesDir: File, maxBytes: Long = 8L * 1024 * 1024): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (spec in FILES) {
            val file = File(filesDir, spec.name)
            if (!file.isFile || file.length() > maxBytes) continue
            val text = runCatching { file.readText() }.getOrNull() ?: continue
            out[spec.name] = text
        }
        return out
    }
}

object BackupStore {

    const val CURRENT_FORMAT = 2
    const val MIN_FORMAT = 1

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    fun decode(text: String): BackupFile = json.decodeFromString(BackupFile.serializer(), text)

    fun sha256(text: String): String = sha256(text.toByteArray(Charsets.UTF_8))

    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** 依据 appData 生成 v2 清单。 */
    fun buildManifest(
        appData: Map<String, String>,
        includesCredentials: Boolean,
        appVersion: String,
        generatedAt: Long = System.currentTimeMillis(),
        dataVersion: Int = CURRENT_FORMAT,
    ): BackupManifest = BackupManifest(
        generatedAt = generatedAt,
        appVersion = appVersion,
        dataVersion = dataVersion,
        includesCredentials = includesCredentials,
        entries = appData.map { (path, text) ->
            val bytes = text.toByteArray(Charsets.UTF_8)
            BackupManifestEntry(path = path, sizeBytes = bytes.size.toLong(), sha256 = sha256(bytes))
        },
    )

    /** 组装一份 v2 备份；Cookie 仅在 [includesCredentials] 为 true 时保留。 */
    fun buildV2(
        exportedAt: Long,
        appVersion: String,
        settings: AppSettings,
        avatarBase64: String?,
        dlsiteCookies: Map<String, String>,
        includesCredentials: Boolean,
        dlsitePurchases: List<DlsitePurchase>,
        works: List<BackupWork>,
        appData: Map<String, String>,
    ): BackupFile = BackupFile(
        format = CURRENT_FORMAT,
        exportedAt = exportedAt,
        appVersion = appVersion,
        settings = settings,
        avatarBase64 = avatarBase64,
        dlsiteCookies = if (includesCredentials) dlsiteCookies else emptyMap(),
        dlsitePurchases = dlsitePurchases,
        works = works,
        appData = appData,
        manifest = buildManifest(
            appData = appData,
            includesCredentials = includesCredentials && dlsiteCookies.isNotEmpty(),
            appVersion = appVersion,
            generatedAt = exportedAt,
        ),
    )

    /**
     * 校验备份：格式兼容性 + v2 清单逐文件大小/SHA-256；v1 只给出兼容性提示。
     * 任何一项校验失败都使 `compatible` 为 false 并写进 `errors`，恢复流程必须拦截。
     */
    fun validate(backup: BackupFile): BackupValidation {
        val errors = ArrayList<String>()
        val warnings = ArrayList<String>()
        if (backup.format < MIN_FORMAT || backup.format > CURRENT_FORMAT) {
            errors.add(
                "备份格式版本为 " + backup.format + "，当前版本仅支持 " + MIN_FORMAT + "–" + CURRENT_FORMAT +
                    "；请升级应用后再恢复",
            )
            return BackupValidation(
                compatible = false,
                format = backup.format,
                dataVersion = backup.manifest.dataVersion,
                errors = errors,
                warnings = warnings,
                includesCredentials = backup.dlsiteCookies.isNotEmpty(),
            )
        }
        if (backup.format == 1) {
            warnings.add("这是旧版备份：只含设置、登录状态、已购与作品清单，不含历史、书签、校准等本地数据")
            return BackupValidation(
                compatible = true,
                format = backup.format,
                dataVersion = 1,
                errors = errors,
                warnings = warnings,
                verifiedEntries = 0,
                includesCredentials = backup.dlsiteCookies.isNotEmpty(),
            )
        }
        val manifest = backup.manifest
        if (manifest.dataVersion > CURRENT_FORMAT) {
            warnings.add("清单数据版本为 " + manifest.dataVersion + "，可能有当前版本不认识的字段（已忽略）")
        }
        var verified = 0
        val declared = LinkedHashMap<String, BackupManifestEntry>()
        for (entry in manifest.entries) {
            if (entry.path.isBlank() || !AppDataAssets.allowed(entry.path)) {
                errors.add("清单包含不支持的数据文件：" + entry.path.ifBlank { "（空路径）" })
                continue
            }
            if (entry.path in declared) {
                errors.add("清单里重复声明了同一个文件：" + entry.path)
                continue
            }
            declared[entry.path] = entry
        }
        for ((path, text) in backup.appData) {
            if (!AppDataAssets.allowed(path)) {
                warnings.add("备份里包含未知数据文件，已忽略：" + path)
                continue
            }
            val entry = declared[path]
            if (entry == null) {
                errors.add("数据文件缺少清单校验项：" + path)
                continue
            }
            val bytes = text.toByteArray(Charsets.UTF_8)
            if (bytes.size.toLong() != entry.sizeBytes) {
                errors.add("数据文件大小与清单不一致：" + path)
                continue
            }
            if (sha256(bytes) != entry.sha256) {
                errors.add("数据文件校验值不匹配：" + path + "（备份可能被修改或损坏）")
                continue
            }
            verified++
        }
        for (entry in manifest.entries) {
            if (entry.path.isNotBlank() && AppDataAssets.allowed(entry.path) && entry.path !in backup.appData) {
                errors.add("清单声明的数据文件在备份里缺失：" + entry.path)
            }
        }
        val cookiesPresent = backup.dlsiteCookies.isNotEmpty()
        if (cookiesPresent && !manifest.includesCredentials) {
            warnings.add("备份含有登录状态，但清单未标记为含凭证：恢复时默认不会写回")
        }
        if (manifest.includesCredentials && !cookiesPresent) {
            warnings.add("清单标记含登录凭证，但备份里没有 Cookie 数据")
        }
        return BackupValidation(
            compatible = errors.isEmpty(),
            format = backup.format,
            dataVersion = manifest.dataVersion,
            errors = errors,
            warnings = warnings,
            verifiedEntries = verified,
            includesCredentials = cookiesPresent,
        )
    }
}
