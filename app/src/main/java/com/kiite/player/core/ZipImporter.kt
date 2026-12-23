package com.kiite.player.core

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream

/** 解压结果：最终落到的目录（重名时可能带 ` (2)` 后缀）与写出的文件数。 */
data class ZipImportResult(
    val targetDir: File,
    val filesWritten: Int,
    val skippedEntries: Int = 0,
)

/**
 * 压缩包导入的纯逻辑（D2），不碰 Android API，可直接 JVM 单测。
 *
 * 规则：
 *  - 不覆盖已有目录：目标已存在就换 `名字 (2)`、`名字 (3)`…；
 *  - 先解到同级的隐藏临时目录，全部成功后再整体改名；失败清理临时目录，**原压缩包不动**；
 *  - 空包 / 损坏包抛 [IOException]（消息可直接展示给用户），不会留下半成品目录；
 *  - 目录穿越条目（`../`、绝对路径）跳过。
 */
object ZipImporter {

    fun extract(src: File, desiredTarget: File): ZipImportResult {
        if (!src.isFile) throw IOException("压缩包不存在：" + src.name)
        val parent = desiredTarget.parentFile
            ?: src.parentFile
            ?: throw IOException("无法确定解压目录")
        if (!parent.exists() && !parent.mkdirs()) throw IOException("无法创建解压目录：" + parent.absolutePath)
        val target = uniqueDir(parent, desiredTarget.name)
        val staging = File(parent, "." + target.name + ".importing-" + System.nanoTime())
        if (!staging.mkdirs()) throw IOException("无法创建解压目录：" + parent.absolutePath)
        var count = 0
        var skipped = 0
        try {
            val rootCanonical = staging.canonicalPath + File.separator
            ZipInputStream(BufferedInputStream(FileInputStream(src))).use { zin ->
                while (true) {
                    val entry = zin.nextEntry ?: break
                    val out = File(staging, entry.name)
                    val canonical = out.canonicalPath
                    if (!canonical.startsWith(rootCanonical)) {
                        skipped++
                        zin.closeEntry()
                        continue
                    }
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { fos -> zin.copyTo(fos) }
                        count++
                    }
                    zin.closeEntry()
                }
            }
            if (count == 0) throw IOException("压缩包是空的或里面没有文件")
            if (!staging.renameTo(target)) {
                if (!moveDir(staging, target)) {
                    throw IOException("无法写入解压目录：" + target.absolutePath)
                }
            }
            return ZipImportResult(target, count, skipped)
        } catch (e: Exception) {
            runCatching { staging.deleteRecursively() }
            // target 是刚挑出的空目录：失败时把可能搬了一半的内容清掉，不留「看起来完整」的目录
            if (target.exists()) runCatching { target.deleteRecursively() }
            val msg = e.message.orEmpty()
            if (e is IOException && (msg.startsWith("压缩包") || msg.startsWith("无法"))) throw e
            throw IOException(
                "解压失败：压缩包可能损坏（" + (e.message ?: e.javaClass.simpleName) + "）；原压缩包已保留",
                e,
            )
        }
    }

    private fun uniqueDir(parent: File, name: String): File {
        val first = File(parent, name)
        if (!first.exists()) return first
        for (i in 2..999) {
            val c = File(parent, name + " (" + i + ")")
            if (!c.exists()) return c
        }
        return File(parent, name + " (" + System.currentTimeMillis() + ")")
    }

    /** renameTo 失败（跨分区/被占用）时逐文件搬运；不覆盖已有文件。 */
    private fun moveDir(src: File, dst: File): Boolean = runCatching {
        val files = src.walkTopDown().filter { it.isFile }.toList()
        if (files.isEmpty()) return false
        for (f in files) {
            val rel = f.relativeTo(src)
            val out = File(dst, rel.path)
            out.parentFile?.mkdirs()
            if (out.exists()) return false
            f.copyTo(out, overwrite = false)
        }
        src.deleteRecursively()
        true
    }.getOrDefault(false)
}
