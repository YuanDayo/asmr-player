package com.kiite.player.core

import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** D2：落盘通用规则（重名不覆盖 / 空间预检 / 写入失败分类）。 */
class DownloadFilesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `重名时自动改用未占用的副本名 不覆盖已有文件`() {
        val dir = tmp.newFolder("dl")
        assertEquals("RJ001.zip", DownloadFiles.uniqueFile(dir, "RJ001.zip").name)

        File(dir, "RJ001.zip").writeText("old")
        assertEquals("RJ001 (2).zip", DownloadFiles.uniqueFile(dir, "RJ001.zip").name)

        File(dir, "RJ001 (2).zip").writeText("old2")
        assertEquals("RJ001 (3).zip", DownloadFiles.uniqueFile(dir, "RJ001.zip").name)

        assertTrue(File(dir, "RJ001.zip").readText() == "old")
        assertTrue(File(dir, "RJ001 (2).zip").readText() == "old2")
    }

    @Test
    fun `无扩展名与多段扩展名仍能生成副本名`() {
        val dir = tmp.newFolder("dl2")
        File(dir, "README").writeText("x")
        assertEquals("README (2)", DownloadFiles.uniqueFile(dir, "README").name)
        File(dir, "a.tar.gz").writeText("x")
        assertEquals("a.tar (2).gz", DownloadFiles.uniqueFile(dir, "a.tar.gz").name)
    }

    @Test
    fun `空间预检在预留余量后仍够才通过`() {
        val reserve = 10L
        assertTrue(DownloadFiles.checkSpace(usableBytes = 110L, needBytes = 100L, reserveBytes = reserve).ok)
        // 刚好少 1 字节就不行
        val bad = DownloadFiles.checkSpace(usableBytes = 109L, needBytes = 100L, reserveBytes = reserve)
        assertFalse(bad.ok)
        assertTrue(bad.message!!.contains("存储空间不足"))
        assertTrue(bad.message!!.contains("还需要"))
    }

    @Test
    fun `空间未知或读不到可用空间时按不足处理`() {
        val unknown = DownloadFiles.checkSpace(usableBytes = 0L, needBytes = 100L)
        assertFalse(unknown.ok)
        assertTrue(unknown.message!!.contains("存储空间不足"))
        // 不需要写的任务（need=0）不算空间不足
        assertTrue(DownloadFiles.checkSpace(usableBytes = 0L, needBytes = 0L).ok)
        assertFalse(DownloadFiles.hasEnoughSpace(usableBytes = 100L, needBytes = 1L, reserveBytes = 200L))
    }

    @Test
    fun `写入失败按空间不足与权限问题分类并可读描述`() {
        assertEquals(
            DownloadErrorKind.DISK_FULL,
            DownloadFiles.classifyWriteFailure(IOException("write failed: No space left on device")),
        )
        assertEquals(
            DownloadErrorKind.PERMISSION,
            DownloadFiles.classifyWriteFailure(IOException("EACCES (Permission denied)")),
        )
        assertEquals(
            DownloadErrorKind.PERMISSION,
            DownloadFiles.classifyWriteFailure(AccessDeniedException("/storage/a.zip")),
        )
        assertNull(DownloadFiles.classifyWriteFailure(IOException("connection reset")))
        assertTrue(DownloadFiles.describeWriteFailure(IOException("No space left on device"))!!.startsWith("存储空间不足"))
        assertTrue(DownloadFiles.describeWriteFailure(IOException("Permission denied"))!!.startsWith("没有写入权限"))
    }
}
