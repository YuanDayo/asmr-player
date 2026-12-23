package com.kiite.player.core

import java.io.File

/**
 * 下载落盘的通用规则（D2）：不覆盖已有文件、写前空间预检、写入失败的可读归类。
 *
 * 全部是不碰 Android API 的纯函数/文件操作，可直接 JVM 单测。
 */
object DownloadFiles {

    /** 除本次要写的字节外，还要给系统留的余量，避免把存储写满。 */
    const val RESERVE_BYTES = 16L * 1024L * 1024L

    data class SpaceCheck(val ok: Boolean, val message: String? = null)

    /**
     * 空间预检：可用空间扣除余量后还要放得下本次需要写的字节。
     * 空间未知（<=0）时按不足处理，调用方应给出可读原因而不是硬写。
     */
    fun checkSpace(
        usableBytes: Long,
        needBytes: Long,
        reserveBytes: Long = RESERVE_BYTES,
    ): SpaceCheck {
        if (needBytes <= 0L) return SpaceCheck(true)
        if (usableBytes <= 0L) {
            return SpaceCheck(false, "存储空间不足：无法读取可用空间，下载可能需要 " + SizeFormat.text(needBytes))
        }
        val ok = usableBytes >= reserveBytes && usableBytes - reserveBytes >= needBytes
        if (ok) return SpaceCheck(true)
        val availableForFile = (usableBytes - reserveBytes).coerceAtLeast(0L)
        return SpaceCheck(
            false,
            "存储空间不足：还需要 " + SizeFormat.text(needBytes) +
                "，当前可用 " + SizeFormat.text(availableForFile) +
                (if (reserveBytes > 0L) "（已为系统预留 " + SizeFormat.text(reserveBytes) + "）" else ""),
        )
    }

    fun hasEnoughSpace(
        usableBytes: Long,
        needBytes: Long,
        reserveBytes: Long = RESERVE_BYTES,
    ): Boolean = checkSpace(usableBytes, needBytes, reserveBytes).ok

    /**
     * 在 [dir] 里为 [desiredName] 找一个不会被覆盖的文件名：
     * 名字空着就用原名；已存在（文件或目录都算）就在扩展名前加 ` (2)`、` (3)`……
     */
    fun uniqueFile(
        dir: File,
        desiredName: String,
        exists: (File) -> Boolean = { it.exists() },
    ): File {
        val safe = desiredName.trim().ifBlank { "download" }
        val first = File(dir, safe)
        if (!exists(first)) return first
        val dot = safe.lastIndexOf('.')
        val base = if (dot > 0) safe.substring(0, dot) else safe
        val ext = if (dot > 0) safe.substring(dot) else ""
        for (i in 2..999) {
            val candidate = File(dir, base + " (" + i + ")" + ext)
            if (!exists(candidate)) return candidate
        }
        return File(dir, base + " (" + System.currentTimeMillis() + ")" + ext)
    }

    /** 文件名是否已经在目录里存在（是否重名）。 */
    fun hasNameConflict(dir: File, desiredName: String): Boolean = File(dir, desiredName).exists()

    /** 写入失败时按异常归类：空间不足 / 没有权限 / 其他（返回 null）。 */
    fun classifyWriteFailure(error: Throwable?): DownloadErrorKind? {
        val text = ((error?.message ?: "") + " " + (error?.cause?.message ?: "")).lowercase()
        val names = error?.javaClass?.simpleName?.lowercase().orEmpty()
        val combined = text + " " + names
        return when {
            listOf(
                "no space", "enospc", "disk full", "insufficient storage", "存储空间不足", "空间不足",
            ).any { combined.contains(it) } -> DownloadErrorKind.DISK_FULL
            error is SecurityException || listOf(
                "permission denied", "eacces", "eperm", "read-only file system", "no write permission",
                "accessdeniedexception", "没有写入权限", "无法写入",
            ).any { combined.contains(it) } -> DownloadErrorKind.PERMISSION
            else -> null
        }
    }

    /** 把写入异常转成可读的一句话（保留原始信息，便于定位）。 */
    fun describeWriteFailure(error: Throwable?): String? {
        val raw = error?.message?.trim().orEmpty().ifBlank { error?.javaClass?.simpleName.orEmpty() }
        return when (classifyWriteFailure(error)) {
            DownloadErrorKind.DISK_FULL -> "存储空间不足" + (if (raw.isNotBlank()) "：" + raw else "")
            DownloadErrorKind.PERMISSION -> "没有写入权限，无法保存文件" + (if (raw.isNotBlank()) "：" + raw else "")
            else -> null
        }
    }
}
