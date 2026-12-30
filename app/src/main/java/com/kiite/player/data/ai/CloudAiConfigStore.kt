package com.kiite.player.data.ai

import com.kiite.player.data.AtomicFiles
import com.kiite.player.data.SecretCipher
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 一个云端翻译配置档案（不含 API Key；Key 密文单独存 `ai-credentials/<id>.enc`）。 */
@Serializable
data class CloudAiProfile(
    val id: String,
    val name: String,
    val presetId: String = "custom",
    val baseUrl: String,
    val model: String,
    val temperature: Float = 0.3f,
    val maxTokens: Int? = null,
)

@Serializable
data class CloudAiConfig(
    val activeProfileId: String? = null,
    val profiles: List<CloudAiProfile> = emptyList(),
)

/** 云端预设（都允许用户改 Base URL 与模型名）。 */
data class CloudAiPreset(val id: String, val name: String, val baseUrl: String, val defaultModel: String)

object CloudAiPresets {
    val ALL: List<CloudAiPreset> = listOf(
        CloudAiPreset("deepseek", "DeepSeek", "https://api.deepseek.com", "deepseek-chat"),
        CloudAiPreset("dashscope", "阿里云百炼（通义千问兼容模式）", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
        CloudAiPreset("siliconflow", "硅基流动", "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-7B-Instruct"),
        CloudAiPreset("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", ""),
        CloudAiPreset("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
        CloudAiPreset("custom", "自定义 / 局域网（Ollama、LM Studio 等）", "", ""),
    )
}

/**
 * 云端翻译配置与 API Key 存储。
 *
 * - 非敏感字段写 `files/ai-cloud-config.json`（原子写；不进备份 / 换机，换机后重新填写）；
 * - API Key 用 [SecretCipher] 加密后写 `files/ai-credentials/<profileId>.enc`（绝不进备份/换机，日志不打印明文）；
 * - 删除 profile 时先删 `.enc` 再删配置。
 */
class CloudAiConfigStore(
    private val filesDir: File,
    private val cipher: SecretCipher,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private val configFile = File(filesDir, CONFIG_FILE)
    private val credentialsDir = File(filesDir, CREDENTIALS_DIR)

    fun load(): CloudAiConfig {
        val raw = AtomicFiles.readOrQuarantine(configFile) { json.decodeFromString(CloudAiConfig.serializer(), it) }
        return raw ?: CloudAiConfig()
    }

    fun save(config: CloudAiConfig): Boolean =
        AtomicFiles.writeText(configFile, json.encodeToString(CloudAiConfig.serializer(), config))

    fun activeProfile(): CloudAiProfile? {
        val cfg = load()
        return cfg.profiles.firstOrNull { it.id == cfg.activeProfileId }
    }

    fun upsertProfile(profile: CloudAiProfile): Boolean {
        require(isSafeProfileId(profile.id)) { "非法 profileId: ${profile.id}" }
        val cfg = load()
        val list = cfg.profiles.filterNot { it.id == profile.id } + profile
        val active = cfg.activeProfileId ?: profile.id
        return save(cfg.copy(profiles = list, activeProfileId = active))
    }

    fun setActive(profileId: String?): Boolean {
        val cfg = load()
        if (profileId != null && cfg.profiles.none { it.id == profileId }) return false
        return save(cfg.copy(activeProfileId = profileId))
    }

    fun removeProfile(profileId: String): Boolean {
        if (!isSafeProfileId(profileId)) return false
        deleteApiKey(profileId)
        val cfg = load()
        val remaining = cfg.profiles.filterNot { it.id == profileId }
        val active = if (cfg.activeProfileId == profileId) remaining.firstOrNull()?.id else cfg.activeProfileId
        return save(cfg.copy(profiles = remaining, activeProfileId = active))
    }

    fun saveApiKey(profileId: String, apiKey: String): Boolean {
        if (!isSafeProfileId(profileId)) return false
        val encrypted = cipher.encrypt(apiKey.toByteArray(Charsets.UTF_8))
        return AtomicFiles.writeBytes(credentialFile(profileId), encrypted)
    }

    fun loadApiKey(profileId: String): String? {
        if (!isSafeProfileId(profileId)) return null
        val f = credentialFile(profileId)
        if (!f.isFile) return null
        return runCatching { String(cipher.decrypt(f.readBytes()), Charsets.UTF_8) }.getOrNull()
    }

    fun deleteApiKey(profileId: String) {
        if (!isSafeProfileId(profileId)) return
        val f = credentialFile(profileId)
        if (f.exists()) f.delete()
    }

    fun credentialFile(profileId: String): File = File(credentialsDir, "$profileId.enc")

    companion object {
        const val CONFIG_FILE = "ai-cloud-config.json"
        const val CREDENTIALS_DIR = "ai-credentials"
        private val ID_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{0,63}$")

        fun isSafeProfileId(id: String): Boolean = ID_REGEX.matches(id)

        /** 日志 / 错误文案用的掩码（只露末 4 位）。 */
        fun maskKey(key: String?): String {
            val k = key?.trim().orEmpty()
            if (k.length <= 4) return if (k.isEmpty()) "" else "****"
            return "****" + k.takeLast(4)
        }
    }
}
