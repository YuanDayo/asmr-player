package com.kiite.player.data

import com.kiite.player.core.DlsitePurchase
import java.io.File
import java.security.MessageDigest
import java.util.Base64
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

/** 版本化清单：生成时间、数据版本、是否含登录凭证、逐文件校验值、导出时的提示。 */
@Serializable
data class BackupManifest(
    val generatedAt: Long = 0L,
    val appVersion: String = "",
    val dataVersion: Int = BackupStore.CURRENT_FORMAT,
    val includesCredentials: Boolean = false,
    val entries: List<BackupManifestEntry> = emptyList(),
    /** 导出时被跳过的数据（超大小上限等），导入预览里原样展示。 */
    val warnings: List<String> = emptyList(),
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
 * v3：`appData` 也能携带二进制资产（`custom-covers/` 图片、`custom-background.img`、
 * `imported-scripts/`），值为标准 Base64 文本；清单仍按存储文本计算大小与 SHA-256。
 * 资产范围与白名单统一由 [UserDataAssets] 描述。
 *
 * 登录 Cookie 默认**不**写入普通备份；用户明确勾选后才带上，并在恢复时默认不写回（需再次确认）。
 * 旧版 v1 / v2 备份仍可读取、校验与恢复。
 */
@Serializable
data class BackupFile(
    /** 格式版本：2 起带 manifest 与 appData，3 起 appData 可含 Base64 二进制资产；读取时兼容 1。 */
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
    /** v2 起：本地数据文件相对 filesDir 的路径 → 文本原文；v3 起二进制资产存标准 Base64。 */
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
 * 纳入普通备份的本地数据白名单：由 [UserDataAssets] 派生，不再单独手写。
 * 登录态（dlsite-cookies.json）与设置 / 已购 / 头像各自有独立字段，不在这里重复。
 */
object AppDataAssets {

    data class Spec(val name: String, val label: String)

    /** 采集结果：文本 + base64 二进制资产；超限 / 读取失败的文件进入 warnings。 */
    data class Collected(val appData: Map<String, String>, val warnings: List<String>)

    const val MAX_TEXT_FILE_BYTES = 8L * 1024 * 1024
    const val MAX_BINARY_FILE_BYTES = 16L * 1024 * 1024
    const val MAX_BINARY_TOTAL_BYTES = 32L * 1024 * 1024
    const val MAX_BINARY_FILES = 500

    /** 普通备份里的文本资产（保持旧 API：按清单顺序的 name/label）。 */
    val FILES: List<Spec> = UserDataAssets.ASSETS
        .filter { it.backup && !it.isDirectory && it.kind == UserDataAssets.Kind.APP_DATA }
        .map { Spec(it.path, it.label) }

    private val labels = UserDataAssets.ASSETS
        .filter { !it.isDirectory }
        .associate { it.path to it.label }

    fun labelOf(name: String): String = labels[name] ?: UserDataAssets.labelOf(name)

    fun allowed(name: String): Boolean = UserDataAssets.isBackupPath(name)

    /** 采集白名单内存在的文本数据文件（按白名单顺序）；单文件上限 8MB，读失败直接跳过。 */
    fun collect(filesDir: File, maxBytes: Long = MAX_TEXT_FILE_BYTES): Map<String, String> =
        collectText(filesDir, maxBytes, ArrayList())

    private fun collectText(
        filesDir: File,
        maxBytes: Long,
        warnings: MutableList<String>,
    ): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (spec in FILES) {
            val file = File(filesDir, spec.name)
            if (!file.isFile) continue
            if (file.length() > maxBytes) {
                warnings.add("「" + spec.label + "」超过 " + (maxBytes / (1024 * 1024)) + " MB，未包含在备份中")
                continue
            }
            val text = runCatching { file.readText() }.getOrNull()
            if (text == null) {
                warnings.add("「" + spec.label + "」读取失败，未包含在备份中")
                continue
            }
            out[spec.name] = text
        }
        return out
    }

    /**
     * 采集整份 JSON 备份数据：文本资产按原文，二进制资产（自定义封面图片、自定义背景、
     * 导入台本）按标准 Base64 编码。单文件 / 总大小 / 文件数超限时跳过并写入警告，不静默丢弃。
     */
    fun collectForBackup(
        filesDir: File,
        maxTextBytes: Long = MAX_TEXT_FILE_BYTES,
        maxBinaryFileBytes: Long = MAX_BINARY_FILE_BYTES,
        maxBinaryTotalBytes: Long = MAX_BINARY_TOTAL_BYTES,
        maxBinaryFiles: Int = MAX_BINARY_FILES,
    ): Collected {
        val warnings = ArrayList<String>()
        val out = LinkedHashMap(collectText(filesDir, maxTextBytes, warnings))
        var totalBinary = 0L
        var binaryCount = 0
        var limitNotified = false
        for (asset in UserDataAssets.ASSETS) {
            if (!asset.backup || asset.kind != UserDataAssets.Kind.BINARY) continue
            val files: List<Pair<String, File>> = if (asset.isDirectory) {
                val dir = File(filesDir, asset.path.removeSuffix("/"))
                if (!dir.isDirectory) continue
                dir.listFiles().orEmpty()
                    .filter { it.isFile && !it.name.startsWith(".") && !it.name.endsWith(".kiite-tmp") }
                    .sortedBy { it.name }
                    .map { asset.path + it.name to it }
            } else {
                val f = File(filesDir, asset.path)
                if (!f.isFile) continue
                listOf(asset.path to f)
            }
            for ((rel, file) in files) {
                if (binaryCount >= maxBinaryFiles) {
                    if (!limitNotified) {
                        warnings.add(asset.label + "数量超过 " + maxBinaryFiles + " 个，其余文件未包含在备份中")
                        limitNotified = true
                    }
                    break
                }
                val size = file.length()
                if (size > maxBinaryFileBytes) {
                    warnings.add(
                        asset.label + "「" + file.name + "」超过 " +
                            (maxBinaryFileBytes / (1024 * 1024)) + " MB，未包含在备份中",
                    )
                    continue
                }
                if (totalBinary + size > maxBinaryTotalBytes) {
                    if (!limitNotified) {
                        warnings.add(
                            asset.label + "合计超过 " + (maxBinaryTotalBytes / (1024 * 1024)) +
                                " MB，其余文件未包含在备份中",
                        )
                        limitNotified = true
                    }
                    break
                }
                val bytes = runCatching { file.readBytes() }.getOrNull()
                if (bytes == null) {
                    warnings.add(asset.label + "「" + file.name + "」读取失败，未包含在备份中")
                    continue
                }
                out[rel] = Base64.getEncoder().encodeToString(bytes)
                totalBinary += size
                binaryCount++
            }
        }
        return Collected(out, warnings)
    }

    /** 备份里存储的文本/Base64 → 实际文件字节；损坏时抛出异常。 */
    fun bytesOf(path: String, stored: String): ByteArray =
        if (UserDataAssets.isBinaryPath(path)) {
            Base64.getDecoder().decode(stored)
        } else {
            stored.toByteArray(Charsets.UTF_8)
        }
}

object BackupStore {

    const val CURRENT_FORMAT = 3
    const val MIN_FORMAT = 1

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val settingsJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    fun decode(text: String): BackupFile = json.decodeFromString(BackupFile.serializer(), text)

    /** 恢复前设置快照用：只编码设置本体（不含备份封装）。 */
    fun encodeSettings(settings: AppSettings): String =
        settingsJson.encodeToString(AppSettings.serializer(), settings)

    fun decodeSettings(text: String): AppSettings =
        settingsJson.decodeFromString(AppSettings.serializer(), text)

    /** 恢复预览里展示「勾选恢复设置与头像会替换成什么」的摘要行。 */
    fun settingsSummary(settings: AppSettings, hasAvatar: Boolean): List<String> {
        val theme = when (settings.themeMode) {
            "dark" -> "深色"
            "light" -> "浅色"
            else -> "跟随系统"
        }
        return buildList {
            add("主题：" + theme)
            if (settings.nickname.isNotBlank()) add("昵称：" + settings.nickname)
            add("曲库目录：" + (settings.rootPath?.takeIf { it.isNotBlank() } ?: "未设置"))
            add("下载目录：" + (settings.downloadDir?.takeIf { it.isNotBlank() } ?: "默认"))
            add(if (hasAvatar) "头像：备份中的自定义头像" else "头像：备份不含头像")
        }
    }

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
        warnings: List<String> = emptyList(),
    ): BackupManifest = BackupManifest(
        generatedAt = generatedAt,
        appVersion = appVersion,
        dataVersion = dataVersion,
        includesCredentials = includesCredentials,
        entries = appData.map { (path, text) ->
            val bytes = text.toByteArray(Charsets.UTF_8)
            BackupManifestEntry(path = path, sizeBytes = bytes.size.toLong(), sha256 = sha256(bytes))
        },
        warnings = warnings,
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
        warnings: List<String> = emptyList(),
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
            warnings = warnings,
        ),
    )

    /**
     * 校验备份：格式兼容性 + v2 清单逐文件大小/SHA-256；v1 只给出兼容性提示。
     * 任何一项校验失败都使 `compatible` 为 false 并写进 `errors`，恢复流程必须拦截。
     */
    fun validate(backup: BackupFile): BackupValidation {
        val errors = ArrayList<String>()
        val warnings = ArrayList<String>()
        if (backup.manifest.warnings.isNotEmpty()) warnings.addAll(backup.manifest.warnings)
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
            if (UserDataAssets.isBinaryPath(path)) {
                val decoded = runCatching { Base64.getDecoder().decode(text) }.getOrNull()
                if (decoded == null) {
                    errors.add("数据文件内容不是有效的 Base64 编码：" + path)
                    continue
                }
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
