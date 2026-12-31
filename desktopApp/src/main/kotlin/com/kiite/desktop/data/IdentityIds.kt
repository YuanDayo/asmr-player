package com.kiite.desktop.data

import com.kiite.player.core.FileAnchors
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/** 身份模型与稳定 ID 生成（计划书 3.4）：所有 ID 不含绝对路径、盘符或 Windows 用户名。 */
object IdentityIds {

    fun newRootId(): String = UUID.randomUUID().toString()
    fun newInstanceId(): String = UUID.randomUUID().toString()
    fun newBookmarkId(): String = UUID.randomUUID().toString()

    fun workIdForCode(code: String?): String? {
        val c = code?.trim()?.uppercase(java.util.Locale.ROOT)?.replace("-", "")
        return if (!c.isNullOrBlank()) "w:code:$c" else null
    }

    /**
     * 无编号作品 WorkId：`w:fp:<主音频文件锚点摘要 + 章节曲目相对结构摘要>`。
     * 不含目录名本身：无编号作品目录改名后 WorkId 保持不变。
     */
    fun workIdForStructure(
        firstTrackFile: File?,
        relativeTrackPathsInWork: List<String>,
    ): String {
        val anchor = firstTrackFile?.let { runCatching { FileAnchors.fingerprint(it) }.getOrNull() }
            ?: ("size0:" + (relativeTrackPathsInWork.firstOrNull()?.hashCode() ?: 0))
        // 结构指纹只取作品内相对路径（首级目录名是作品目录本身，去掉首段以排除作品目录改名）
        val relStructure = relativeTrackPathsInWork.map { rel ->
            val parts = rel.split('/').filter { it.isNotBlank() }
            if (parts.size > 1) parts.drop(1).joinToString("/") else parts.lastOrNull().orEmpty()
        }.sorted().joinToString("|")
        return "w:fp:" + sha256(anchor + "#" + relStructure).take(24)
    }

    fun trackId(instanceId: String, relPathFromRoot: String): String {
        val instanceScope = sha256(instanceId).take(12)
        val rel = relPathFromRoot.replace('\\', '/').trim('/')
        return "t:$instanceScope:${sha256(rel.lowercase(java.util.Locale.ROOT)).take(16)}"
    }

    fun scriptId(instanceId: String, scriptFile: File): String {
        val bytes = scriptFile.readBytes()
        val instanceScope = sha256(instanceId).take(12)
        return "s:$instanceScope:${sha256(bytes)}"
    }

    fun scriptIdFromBytes(instanceId: String, bytes: ByteArray): String {
        val instanceScope = sha256(instanceId).take(12)
        return "s:$instanceScope:${sha256(bytes)}"
    }

    fun scriptIdFromShaHex(instanceId: String, shaHex: String): String {
        val instanceScope = sha256(instanceId).take(12)
        return "s:$instanceScope:$shaHex"
    }

    fun sha256Hex(bytes: ByteArray): String = sha256(bytes)

    private fun sha256(raw: String): String = sha256(raw.toByteArray(Charsets.UTF_8))

    private fun sha256(bytes: ByteArray): String {
        val d = MessageDigest.getInstance("SHA-256").digest(bytes)
        return d.joinToString("") { "%02x".format(it) }
    }
}
