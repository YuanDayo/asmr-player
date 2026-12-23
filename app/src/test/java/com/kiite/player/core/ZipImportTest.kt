package com.kiite.player.core

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** D2：压缩包导入（不覆盖已有目录 / 临时目录原子替换 / 损坏包保留原件 / 空包与目录穿越）。 */
class ZipImportTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun makeZip(file: File, entries: Map<String, String>) {
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
        }
    }

    @Test
    fun `正常解压到指定目录并返回文件数`() {
        val work = tmp.newFolder("import-normal")
        val zip = File(work, "RJ001 作品.zip")
        makeZip(zip, mapOf("01.mp3" to "audio-1", "台本/01.txt" to "script-1"))
        val result = ZipImporter.extract(zip, File(work, "RJ001 作品"))
        assertEquals(2, result.filesWritten)
        assertEquals(0, result.skippedEntries)
        assertEquals("RJ001 作品", result.targetDir.name)
        assertEquals("audio-1", File(result.targetDir, "01.mp3").readText())
        assertEquals("script-1", File(result.targetDir, "台本/01.txt").readText())
        // 原压缩包保留
        assertTrue(zip.isFile)
        // 没有临时目录残留
        assertEquals(
            emptyList<String>(),
            work.listFiles().orEmpty().map { it.name }.filter { it.contains(".importing-") },
        )
    }

    @Test
    fun `目标目录已存在时不覆盖旧内容而是导入到副本目录`() {
        val work = tmp.newFolder("import-dup")
        val zip = File(work, "RJ002 作品.zip")
        makeZip(zip, mapOf("01.mp3" to "new-audio"))
        val existing = File(work, "RJ002 作品").apply { mkdirs() }
        File(existing, "01.mp3").writeText("old-audio")

        val result = ZipImporter.extract(zip, existing)
        assertEquals("RJ002 作品 (2)", result.targetDir.name)
        assertEquals("new-audio", File(result.targetDir, "01.mp3").readText())
        assertEquals("旧目录与旧文件保持原样", "old-audio", File(existing, "01.mp3").readText())
    }

    @Test
    fun `损坏或截断的压缩包报错 不留下半成品目录且保留原压缩包`() {
        val work = tmp.newFolder("import-corrupt")
        val zip = File(work, "RJ003 坏包.zip")
        // 造一个较大的条目，再截断后半段，模拟传输中断的文件
        val payload = ByteArray(60_000) { (it % 97).toByte() }
        ZipOutputStream(FileOutputStream(zip)).use { zos ->
            zos.putNextEntry(ZipEntry("01.mp3"))
            zos.write(payload)
            zos.closeEntry()
        }
        val bytes = zip.readBytes()
        FileOutputStream(zip).use { it.write(bytes, 0, bytes.size / 2) }
        val beforeSize = zip.length()

        try {
            ZipImporter.extract(zip, File(work, "RJ003 坏包"))
            fail("损坏的压缩包应当报错")
        } catch (e: IOException) {
            assertTrue("原因应可读：" + e.message, e.message!!.contains("原压缩包已保留") || e.message!!.contains("压缩包"))
        }
        assertTrue("原压缩包保留", zip.isFile)
        assertEquals(beforeSize, zip.length())
        assertFalse("不能留下看起来完整的目录", File(work, "RJ003 坏包").exists())
        assertEquals(
            emptyList<String>(),
            work.listFiles().orEmpty().map { it.name }.filter { it.contains(".importing-") },
        )
    }

    @Test
    fun `部分文件校验损坏时整体失败 不留半成品目录`() {
        val work = tmp.newFolder("import-crc")
        val zip = File(work, "RJ004 部分坏.zip")
        // STORED 条目，直接改坏第二个文件的字节，让 CRC 校验失败
        fun stored(zos: ZipOutputStream, name: String, content: ByteArray) {
            val crc = CRC32().apply { update(content) }
            val e = ZipEntry(name).apply {
                method = ZipEntry.STORED
                size = content.size.toLong()
                compressedSize = content.size.toLong()
                this.crc = crc.value
            }
            zos.putNextEntry(e)
            zos.write(content)
            zos.closeEntry()
        }
        val good = "GOOD-FILE".toByteArray()
        val bad = "BAD-FILE-CONTENT".toByteArray()
        ZipOutputStream(FileOutputStream(zip)).use { zos ->
            stored(zos, "good.txt", good)
            stored(zos, "bad.txt", bad)
        }
        // 改坏 bad.txt 的内容（仍是 STORED，长度不变，CRC 对不上）
        val raw = zip.readBytes()
        val idx = indexOf(raw, "BAD-FILE-CONTENT".toByteArray())
        assertTrue(idx > 0)
        raw[idx + 4] = 'X'.code.toByte()
        FileOutputStream(zip).use { it.write(raw) }

        try {
            ZipImporter.extract(zip, File(work, "RJ004 部分坏"))
            fail("CRC 不一致应当报错")
        } catch (e: IOException) {
            assertTrue("原因应可读：" + e.message, e.message!!.contains("解压失败"))
        }
        assertFalse("不能留下半成品目录", File(work, "RJ004 部分坏").exists())
        assertTrue("原压缩包保留", zip.isFile)
    }

    @Test
    fun `空压缩包报错而不是静默成功`() {
        val work = tmp.newFolder("import-empty")
        val zip = File(work, "空包.zip")
        ZipOutputStream(FileOutputStream(zip)).use { /* 不写任何条目 */ }
        try {
            ZipImporter.extract(zip, File(work, "空包"))
            fail("空包应当报错")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("压缩包是空的"))
        }
        assertFalse(File(work, "空包").exists())
    }

    @Test
    fun `目录穿越条目被跳过 不会写到目标目录外`() {
        val work = tmp.newFolder("import-slip")
        val zip = File(work, "RJ005.zip")
        makeZip(zip, mapOf("ok.txt" to "ok", "../evil.txt" to "evil", "sub/../../evil2.txt" to "evil2"))

        val result = ZipImporter.extract(zip, File(work, "RJ005"))
        assertEquals(1, result.filesWritten)
        assertEquals(2, result.skippedEntries)
        assertEquals("ok", File(result.targetDir, "ok.txt").readText())
        assertFalse(File(work, "evil.txt").exists())
        assertFalse(File(work.parentFile, "evil.txt").exists())
        assertFalse(File(work, "evil2.txt").exists())
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
