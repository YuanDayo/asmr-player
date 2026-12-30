package com.kiite.player.data.ai

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 应用内按需下载的 AI 模型目录（APK 内置的信任根，`assets/ai_models_catalog.json`）。
 *
 * 目录里写死了每个模型文件的精确字节数与 SHA-256，下载 / 导入 / 校验都以这里为准；
 * 模型权重本身不进 APK、不进仓库，缺失时由 `AiModelDownloader` 或 SAF 导入补齐。
 */
@Serializable
data class AiModelCatalog(
    val schemaVersion: Int = 1,
    val models: List<AiModelEntry> = emptyList(),
) {
    fun find(modelId: String): AiModelEntry? = models.firstOrNull { it.modelId == modelId }

    fun require(modelId: String): AiModelEntry =
        find(modelId) ?: throw IllegalArgumentException("未知的 AI 模型: $modelId")

    /** 推荐组合（含依赖），例如 ASR + VAD + 本地翻译 = 约 1.6 GB。 */
    fun recommended(): List<AiModelEntry> {
        val out = LinkedHashSet<String>()
        fun add(entry: AiModelEntry) {
            if (!out.add(entry.modelId)) return
            entry.dependsOn.mapNotNull { find(it) }.forEach(::add)
        }
        models.filter { it.recommended }.forEach(::add)
        return models.filter { it.modelId in out }
    }
}

@Serializable
data class AiModelEntry(
    val modelId: String,
    val displayName: String,
    /** `asr` / `vad` / `mt`。 */
    val kind: String,
    val versionTag: String = "",
    /** 所有文件字节数之和，解析时校验必须与 [files] 一致。 */
    val sizeBytes: Long,
    val licenseId: String,
    /** 相对 APK `assets/` 的许可文本路径。 */
    val licenseTextAsset: String,
    val attribution: String = "",
    val sourceCommit: String = "",
    val recommended: Boolean = false,
    /** 依赖的其它 modelId（例如 SenseVoice 依赖 Silero VAD）。 */
    val dependsOn: List<String> = emptyList(),
    val files: List<AiModelFile> = emptyList(),
) {
    val totalBytes: Long get() = files.sumOf { it.sizeBytes }
}

@Serializable
data class AiModelFile(
    /** 相对模型目录的文件名（白名单，禁止路径分隔符之外的任何越界写法）。 */
    val path: String,
    val sizeBytes: Long,
    /** 64 位小写十六进制 SHA-256。 */
    val sha256: String,
    /** 有序下载源；续传必须重新从规范源发起（ModelScope 的 CDN 签名会过期）。 */
    val urls: List<String> = emptyList(),
)

object AiModelKinds {
    const val ASR = "asr"
    const val VAD = "vad"
    const val MT = "mt"
    val ALL = setOf(ASR, VAD, MT)
}

object AiModelCatalogLoader {
    const val ASSET_PATH = "ai_models_catalog.json"
    const val ASSET_DIR = "ai"

    private val json = Json { ignoreUnknownKeys = false }
    private val idRegex = Regex("^[a-z0-9][a-z0-9._-]{0,63}$")
    private val shaRegex = Regex("^[0-9a-f]{64}$")

    fun parse(text: String): AiModelCatalog {
        val catalog = json.decodeFromString(AiModelCatalog.serializer(), text)
        validate(catalog)
        return catalog
    }

    fun load(context: Context, assetPath: String = ASSET_PATH): AiModelCatalog {
        val text = context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parse(text)
    }

    /** 严格校验目录：任何一项不合法都拒绝整份目录，避免半信半疑的信任根。 */
    fun validate(catalog: AiModelCatalog) {
        require(catalog.schemaVersion == 1) { "不支持的模型目录版本: ${catalog.schemaVersion}" }
        require(catalog.models.isNotEmpty()) { "模型目录为空" }
        val seenIds = HashSet<String>()
        for (m in catalog.models) {
            require(idRegex.matches(m.modelId)) { "非法 modelId: ${m.modelId}" }
            require(seenIds.add(m.modelId)) { "重复的 modelId: ${m.modelId}" }
            require(m.kind in AiModelKinds.ALL) { "非法模型类型: ${m.modelId} -> ${m.kind}" }
            require(m.displayName.isNotBlank()) { "缺少 displayName: ${m.modelId}" }
            require(m.licenseId.isNotBlank()) { "缺少 licenseId: ${m.modelId}" }
            require(isSafeRelativePath(m.licenseTextAsset)) { "非法许可文本路径: ${m.licenseTextAsset}" }
            require(m.files.isNotEmpty()) { "模型没有任何文件: ${m.modelId}" }
            require(m.sizeBytes == m.files.sumOf { it.sizeBytes }) {
                "sizeBytes 与文件大小之和不一致: ${m.modelId}"
            }
            val seenPaths = HashSet<String>()
            for (f in m.files) {
                require(isSafeRelativePath(f.path)) { "非法文件路径: ${m.modelId}/${f.path}" }
                require(seenPaths.add(f.path)) { "重复的文件路径: ${m.modelId}/${f.path}" }
                require(f.sizeBytes > 0) { "文件大小非法: ${m.modelId}/${f.path}" }
                require(shaRegex.matches(f.sha256)) { "SHA-256 格式非法: ${m.modelId}/${f.path}" }
                require(f.urls.isNotEmpty()) { "缺少下载地址: ${m.modelId}/${f.path}" }
                for (u in f.urls) {
                    require(u.startsWith("https://") && u.length > "https://".length) {
                        "模型下载地址必须为 HTTPS: ${m.modelId}/${f.path} -> $u"
                    }
                }
            }
        }
        val ids = catalog.models.map { it.modelId }.toSet()
        for (m in catalog.models) {
            for (dep in m.dependsOn) {
                require(dep in ids) { "依赖了不存在的模型: ${m.modelId} -> $dep" }
                require(dep != m.modelId) { "模型不能依赖自己: ${m.modelId}" }
            }
        }
    }

    fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path.length > 128) return false
        if (path.startsWith("/") || path.startsWith("\\")) return false
        if (path.contains('\\') || path.contains('\u0000') || path.contains(':')) return false
        return path.split('/').all { it.isNotEmpty() && it != "." && it != ".." }
    }

    /** 供测试与运行时直接判断资源是否存在。 */
    fun licenseAssetName(model: AiModelEntry): String = model.licenseTextAsset
}
