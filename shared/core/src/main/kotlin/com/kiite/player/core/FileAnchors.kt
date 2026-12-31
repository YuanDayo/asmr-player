package com.kiite.player.core

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlinx.serialization.Serializable

/** 一个文件在曲库里的身份快照：相对根目录的路径 + 大小 + 内容指纹。 */
@Serializable
data class FileAnchor(
    val rootPath: String = "",
    val relPath: String = "",
    val name: String = "",
    val sizeBytes: Long = 0L,
    val fingerprint: String = "",
    /** 记录锚点时的 lastModified：变了说明文件被改写，下次对账时重算指纹。 */
    val modifiedMs: Long = 0L,
)

/** 由路径键派生出来的锚点表：键是「当前已知路径」，值用于路径变化后重新找回同一文件。 */
@Serializable
data class RelationAnchors(
    val version: Int = 1,
    val tracks: Map<String, FileAnchor> = emptyMap(),
    val scripts: Map<String, FileAnchor> = emptyMap(),
)

/**
 * 文件身份锚点：重命名 / 移动 / 换根目录后，靠「相对路径 + 内容指纹」认回同一份文件。
 *
 * 指纹 = 文件大小 + 头尾各 64KiB 的 SHA-256：
 *  - 台本 / 音频改个文件名、挪个目录，内容不变 → 指纹不变；
 *  - 同大小但内容不同 → 指纹不同，不会误认；
 *  - 只读首尾，避免大音频整文件哈希拖慢扫描。
 */
object FileAnchors {
    const val SAMPLE_BYTES = 64 * 1024

    /** 相对曲库根目录的路径；不在根目录下（例如应用内部导入的台本）返回空串。 */
    fun relPath(rootPath: String, path: String): String {
        val root = rootPath.trimEnd(File.separatorChar)
        if (root.isEmpty()) return ""
        val prefix = root + File.separator
        return if (path.startsWith(prefix)) path.substring(prefix.length) else ""
    }

    fun fingerprint(file: File): String? {
        if (!file.isFile) return null
        val length = file.length()
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(("size:" + length + "\u0000").toByteArray(Charsets.UTF_8))
            RandomAccessFile(file, "r").use { raf ->
                val headLen = minOf(SAMPLE_BYTES.toLong(), length).toInt()
                val head = ByteArray(headLen)
                raf.readFully(head)
                md.update(head)
                if (length > SAMPLE_BYTES) {
                    val tailLen = minOf(SAMPLE_BYTES.toLong(), length - SAMPLE_BYTES).toInt()
                    val tail = ByteArray(tailLen)
                    raf.seek(length - tailLen)
                    raf.readFully(tail)
                    md.update(tail)
                }
            }
            toHex(md.digest())
        }.getOrNull()
    }

    fun capture(path: String, rootPath: String): FileAnchor? {
        val f = File(path)
        if (!f.isFile) return null
        return FileAnchor(
            rootPath = rootPath,
            relPath = relPath(rootPath, path),
            name = f.name,
            sizeBytes = f.length(),
            fingerprint = fingerprint(f).orEmpty(),
            modifiedMs = f.lastModified(),
        )
    }

    /** 目标路径是否存在且内容与锚点一致（先比大小快速排除，再比指纹）。 */
    fun matches(path: String, anchor: FileAnchor): Boolean {
        if (anchor.fingerprint.isEmpty()) return false
        val f = File(path)
        if (!f.isFile) return false
        if (anchor.sizeBytes > 0L && f.length() != anchor.sizeBytes) return false
        return fingerprint(f) == anchor.fingerprint
    }

    private fun toHex(bytes: ByteArray): String {
        val chars = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = chars[v ushr 4]
            out[i * 2 + 1] = chars[v and 0x0F]
        }
        return String(out)
    }
}
