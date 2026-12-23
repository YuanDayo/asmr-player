package com.kiite.player.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 应用内部 JSON / 文本文件的原子读写（批次 7 E1）。
 *
 * 以前各 Store 都是 `file.writeText(...)` 直接覆盖：写到一半被杀或磁盘满会留下半截文件，
 * 下次 `load()` 解码失败被 `runCatching` 静默当成空集合，再保存一次就把用户的历史 / 书签 /
 * 校准清空了。这里统一做三件事：
 *
 * 1. 写入先写同目录临时文件 + fsync，再原子替换（不支持原子移动时退化为普通替换）；
 *    失败时原文件保持不动，临时文件清理掉；
 * 2. 读取解码失败时把坏文件改名为 `.corrupt-<时间>` 留证（而不是被下一次保存覆盖），
 *    调用方仍拿到空值，但至少原始数据有找回的机会；
 * 3. 小文本文件（原始文本）与 JSON 共用同一套实现。
 */
object AtomicFiles {

    /** 原子写入 UTF-8 文本；成功返回 true。失败不破坏原文件。 */
    fun writeText(file: File, text: String): Boolean =
        writeBytes(file, text.toByteArray(Charsets.UTF_8))

    /** 原子写入字节；成功返回 true。失败不破坏原文件。 */
    fun writeBytes(file: File, bytes: ByteArray): Boolean = runCatching {
        val parent = file.parentFile
        if (parent != null && !parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            throw IOException("无法创建目录：" + parent.absolutePath)
        }
        val tmp = File(parent, "." + file.name + "." + System.nanoTime() + ".tmp")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
                // 尽量把数据刷到存储；部分文件系统不支持 sync 时忽略
                runCatching { out.fd.sync() }
            }
            try {
                Files.move(
                    tmp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            true
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }.getOrDefault(false)

    /**
     * 读取并按 [decode] 解码；文件不存在返回 null，解码抛异常时隔离坏文件后返回 null。
     * 坏文件不会留成原文件名，所以后续保存不会把证据覆盖掉。
     */
    fun <T> readOrQuarantine(file: File, decode: (String) -> T): T? {
        if (!file.isFile) return null
        return try {
            decode(file.readText())
        } catch (_: Exception) {
            quarantine(file)
            null
        }
    }

    /** 把损坏文件改名留证（`名字.corrupt-<毫秒>`），返回隔离后的文件。 */
    fun quarantine(file: File): File? {
        val dir = file.parentFile ?: return null
        val base = File(dir, file.name + ".corrupt")
        val target = if (base.exists()) {
            File(dir, file.name + ".corrupt-" + System.currentTimeMillis())
        } else {
            base
        }
        return runCatching {
            if (!file.renameTo(target)) {
                file.copyTo(target, overwrite = false)
                file.delete()
            }
            target
        }.getOrNull()
    }
}
