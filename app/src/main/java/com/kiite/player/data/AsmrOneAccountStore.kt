package com.kiite.player.data

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AsmrAccountRecord(
    val token: String? = null,
    val userId: String? = null,
    val name: String? = null,
    val email: String? = null,
    val recommenderUuid: String? = null,
)

/**
 * asmr.one 正式账号凭据的加密存储。
 *
 * 只保存正式 JWT 与展示用账号信息；guest token 永不落盘，只留在内存。
 * 解密失败（Keystore 密钥被清、密文损坏）时直接删除坏文件并返回 null，绝不回退明文。
 */
class AsmrOneAccountStore(
    private val file: File,
    private val cipher: SecretCipher,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): AsmrAccountRecord? {
        if (!file.isFile) return null
        return try {
            val plain = cipher.decrypt(file.readBytes())
            json.decodeFromString(AsmrAccountRecord.serializer(), plain.toString(Charsets.UTF_8))
        } catch (_: Exception) {
            runCatching { file.delete() }
            null
        }
    }

    fun save(record: AsmrAccountRecord): Boolean {
        return try {
            val plain = json.encodeToString(AsmrAccountRecord.serializer(), record).toByteArray(Charsets.UTF_8)
            AtomicFiles.writeBytes(file, cipher.encrypt(plain))
        } catch (_: Exception) {
            false
        }
    }

    /** 401 时只清 token、保留账号显示信息，提示重新登录。 */
    fun dropToken(): AsmrAccountRecord? {
        val current = load() ?: return null
        val next = current.copy(token = null)
        save(next)
        return next
    }

    fun clear() {
        runCatching { file.delete() }
    }

    fun hasToken(): Boolean = !load()?.token.isNullOrBlank()

    companion object {
        const val FILE_NAME = "asmr-account-credentials.enc"
        const val KEY_ALIAS = "kiite_asmr_account_v1"
    }
}
