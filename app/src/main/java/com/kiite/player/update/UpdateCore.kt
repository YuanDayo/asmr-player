package com.kiite.player.update

import com.kiite.player.core.SizeFormat
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * 应用内更新下载的纯逻辑部分（不碰 Android API，可直接 JVM 单测）。
 *
 * 校验口径：
 *  - 期望摘要只认 64 位十六进制（允许带 `sha256:` 前缀与大小写差异），缺失或不合法就拒绝应用内下载；
 *  - 下载完成后对整包算 SHA-256，不一致则**删除文件并拒绝安装**；
 *  - 安装包地址只接受 `https://`，不做任何「猜测拼接」。
 */
object UpdateCore {

    /** 当前应用内更新必须见过的校验值形态。 */
    const val SHA256_HEX_LEN = 64

    /** 除安装包本身外，下载前还要留出的余量，避免盘满把系统拖垮。 */
    const val RESERVE_BYTES = 32L * 1024L * 1024L

    private val hexChars = "0123456789abcdef".toCharArray()

    /**
     * 规范化 SHA-256：去空白、去 `sha256:` 前缀、转小写并校验格式。
     * 不合法（长度不对/含非十六进制字符/null）一律返回 null。
     */
    fun normalizeSha256(raw: String?): String? {
        if (raw == null) return null
        var s = raw.trim().lowercase(Locale.US)
        if (s.startsWith("sha256:")) s = s.removePrefix("sha256:").trim()
        if (s.length != SHA256_HEX_LEN) return null
        for (c in s) if (c !in '0'..'9' && c !in 'a'..'f') return null
        return s
    }

    /** 只允许 HTTPS 的绝对地址（应用内下载不接受明文或其它协议）。 */
    fun isHttpsUrl(url: String?): Boolean {
        val u = url?.trim() ?: return false
        if (!u.startsWith("https://", ignoreCase = true)) return false
        return u.length > "https://".length
    }

    /**
     * 把版本 tag 变成安全的文件名片段：只保留字母/数字/`. - _`，
     * 其余字符替换成 `_`，并切掉首尾的点与下划线，杜绝 `../` 之类的路径穿越。
     */
    fun sanitizeTag(tag: String): String {
        val mapped = buildString {
            for (c in tag.trim()) {
                append(if (c.isLetterOrDigit() || c == '.' || c == '-' || c == '_') c else '_')
            }
        }
        val safe = mapped.trim('.', '_').take(48)
        return safe.ifBlank { "update" }
    }

    fun apkFileName(tag: String): String = "kiite-player-" + sanitizeTag(tag) + ".apk"

    fun partFileName(tag: String): String = apkFileName(tag) + ".part"

    /**
     * 是否把本次响应续写到已有 `.part` 后面。
     * 只有「本地已有数据 + 服务端回 206 Partial Content」才是续传；
     * 服务端忽略 Range 回了 200，就必须从头覆盖，否则会把整包拼在半个文件后面。
     */
    fun shouldAppend(existingBytes: Long, httpCode: Int): Boolean =
        existingBytes > 0L && httpCode == 206

    /** 下载进度 0..1；总长未知时返回 0。 */
    fun progressFraction(bytes: Long, total: Long): Float {
        if (total <= 0L || bytes <= 0L) return 0f
        return (bytes.toDouble() / total.toDouble()).coerceIn(0.0, 1.0).toFloat()
    }

    /** 剩余可用空间是否够放下这次还要写的字节数（另留 [RESERVE_BYTES] 余量）。 */
    fun hasEnoughSpace(usableBytes: Long, needBytes: Long, reserveBytes: Long = RESERVE_BYTES): Boolean {
        if (usableBytes <= 0L || needBytes < 0L) return false
        // need + reserve 可能溢出（极端大数），用减法判断
        return usableBytes >= reserveBytes && usableBytes - reserveBytes >= needBytes
    }

    fun sha256Hex(input: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(input)
        return toHex(md.digest())
    }

    fun sha256Hex(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (n > 0) md.update(buf, 0, n)
        }
        return toHex(md.digest())
    }

    fun sha256Hex(file: File): String = file.inputStream().use { sha256Hex(it) }

    /** 摘要比对：双方都必须先通过 [normalizeSha256]，再用定长异或（不因前缀提前返回）。 */
    fun verify(actualHex: String?, expectedSha256: String?): Boolean {
        val a = normalizeSha256(actualHex) ?: return false
        val e = normalizeSha256(expectedSha256) ?: return false
        var diff = 0
        for (i in 0 until SHA256_HEX_LEN) diff = diff or (a[i].code xor e[i].code)
        return diff == 0
    }

    /** 下载速度文案（未知/0 返回空串）。 */
    fun speedText(bytesPerSec: Long): String =
        if (bytesPerSec <= 0L) "" else SizeFormat.text(bytesPerSec) + "/s"

    /** 预计剩余时间；速度未知或已下完返回 null。超过 99 小时按 99 小时封顶。 */
    fun etaText(remainingBytes: Long, bytesPerSec: Long): String? {
        if (remainingBytes <= 0L || bytesPerSec <= 0L) return null
        val seconds = ((remainingBytes + bytesPerSec - 1) / bytesPerSec).coerceAtMost(99L * 3600L)
        val h = seconds / 3600L
        val m = (seconds % 3600L) / 60L
        val s = seconds % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    private fun toHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }
}
