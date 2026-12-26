package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** C1：任务状态 → 文案 / 按钮 / 进度的纯映射。 */
class DownloadTaskUiTest {

    private fun task(
        id: String = "t1",
        kind: DownloadTaskKind = DownloadTaskKind.DLSITE,
        dedupeKey: String = "dlsite:RJ123456",
        status: DownloadTaskStatus = DownloadTaskStatus.QUEUED,
        doneBytes: Long = 0L,
        totalBytes: Long = -1L,
        spec: DownloadJobSpec? = null,
        savedPaths: List<String> = emptyList(),
        interrupted: Boolean = false,
        errorKind: DownloadErrorKind? = null,
    ) = DownloadTask(
        id = id,
        kind = kind,
        title = "测试任务",
        dedupeKey = dedupeKey,
        spec = spec,
        status = status,
        doneBytes = doneBytes,
        totalBytes = totalBytes,
        savedPaths = savedPaths,
        interrupted = interrupted,
        errorKind = errorKind,
    )

    @Test
    fun `按编号与去重键查找当前任务`() {
        val owned = task(status = DownloadTaskStatus.RUNNING)
        val direct = task(
            id = "t2",
            dedupeKey = "dlsite:url:123",
            status = DownloadTaskStatus.QUEUED,
            spec = DownloadJobSpec.DlsiteDirect(url = "https://example.com/dl", code = "RJ999999"),
        )
        val tasks = listOf(direct, owned)
        assertEquals(owned, DownloadTaskUi.findDlsiteTask(tasks, "rj123456"))
        assertEquals(direct, DownloadTaskUi.findDlsiteTask(tasks, "RJ999999"))
        assertNull(DownloadTaskUi.findDlsiteTask(tasks, "RJ000000"))
    }

    @Test
    fun `asmr one 按作品 id 去重键查找`() {
        val t = task(kind = DownloadTaskKind.ASMRONE, dedupeKey = "asmrone:777")
        val tasks = listOf(task(id = "other", kind = DownloadTaskKind.ASMRONE, dedupeKey = "asmrone:1"), t)
        assertEquals(t, DownloadTaskUi.findAsmrTask(tasks, 777))
        assertNull(DownloadTaskUi.findAsmrTask(tasks, 778))
    }

    @Test
    fun `按类型查找正在运行的任务用于通知栏操作`() {
        val running = task(id = "r1", status = DownloadTaskStatus.RUNNING)
        val queued = task(id = "q1", status = DownloadTaskStatus.QUEUED)
        val asmrRunning = task(
            id = "a1",
            kind = DownloadTaskKind.ASMRONE,
            dedupeKey = "asmrone:9",
            status = DownloadTaskStatus.RUNNING,
        )
        val tasks = listOf(queued, running, asmrRunning)
        assertEquals(running, DownloadTaskUi.findRunning(tasks, DownloadTaskKind.DLSITE))
        assertEquals(asmrRunning, DownloadTaskUi.findRunning(tasks, DownloadTaskKind.ASMRONE))
        assertNull(DownloadTaskUi.findRunning(listOf(queued), DownloadTaskKind.DLSITE))
    }

    @Test
    fun `排队任务明确写出等待原因`() {
        val t = task(status = DownloadTaskStatus.QUEUED)
        assertEquals("排队中 · 等待前一个任务完成", DownloadTaskUi.headline(t))
        assertEquals("排队中", DownloadTaskUi.statusLabel(t))
        assertNull(DownloadTaskUi.progress(t))
        assertEquals(0, DownloadTaskUi.percent(t))
        val ui = DownloadTaskUi.submitButton(t, "下载所选")
        assertEquals("已排队", ui.label)
        assertFalse(ui.enabled)
    }

    @Test
    fun `运行中任务给出百分比与明细`() {
        val t = task(
            status = DownloadTaskStatus.RUNNING,
            doneBytes = 512,
            totalBytes = 1024,
            spec = null,
        ).copy(fileIndex = 2, fileCount = 5, fileName = "02.mp3", speedBps = 2048)
        assertEquals("下载中 50%", DownloadTaskUi.headline(t))
        assertEquals(50, DownloadTaskUi.percent(t))
        assertEquals(0.5f, DownloadTaskUi.progress(t) ?: -1f, 0.001f)
        val detail = DownloadTaskUi.detail(t).orEmpty()
        assertTrue(detail.contains("第 2/5 个文件"))
        assertTrue(detail.contains("02.mp3"))
        assertTrue(detail.contains("/s"))
        val ui = DownloadTaskUi.submitButton(t, "下载所选")
        assertEquals("下载中", ui.label)
        assertFalse(ui.enabled)
    }

    @Test
    fun `未知总长不显示百分比`() {
        val t = task(status = DownloadTaskStatus.RUNNING, doneBytes = 100, totalBytes = -1)
        assertEquals("下载中", DownloadTaskUi.headline(t))
        assertNull(DownloadTaskUi.progress(t))
        assertEquals(0, DownloadTaskUi.percent(t))
    }

    @Test
    fun `暂停失败取消与完成的状态映射`() {
        val paused = task(status = DownloadTaskStatus.PAUSED, doneBytes = 10, totalBytes = 100)
        assertEquals("已暂停，已保留下载的部分", DownloadTaskUi.headline(paused))
        assertEquals("已暂停", DownloadTaskUi.statusLabel(paused))
        assertEquals(DownloadTaskUi.ActionUi("继续下载", true), DownloadTaskUi.submitButton(paused, "下载所选"))
        assertEquals(DownloadTaskUi.ActionUi("继续", true), DownloadTaskUi.purchaseButton(paused))

        val interrupted = paused.copy(interrupted = true)
        assertEquals("已中断，可继续下载", DownloadTaskUi.headline(interrupted))
        assertEquals("已中断（可继续）", DownloadTaskUi.statusLabel(interrupted))

        val failed = task(status = DownloadTaskStatus.FAILED, errorKind = DownloadErrorKind.NETWORK)
        assertEquals("失败 · 网络异常", DownloadTaskUi.headline(failed))
        assertEquals(DownloadTaskUi.ActionUi("重试", true), DownloadTaskUi.submitButton(failed, "下载所选"))

        val cancelled = task(status = DownloadTaskStatus.CANCELLED)
        assertEquals("已取消", DownloadTaskUi.headline(cancelled))
        assertEquals(DownloadTaskUi.ActionUi("重试", true), DownloadTaskUi.submitButton(cancelled, "下载"))

        val done = task(status = DownloadTaskStatus.COMPLETED, savedPaths = listOf("/a.zip"))
        assertEquals("下载完成", DownloadTaskUi.headline(done))
        assertEquals(DownloadTaskUi.ActionUi("已下载", false), DownloadTaskUi.submitButton(done, "下载所选"))

        val doneMulti = done.copy(savedPaths = listOf("/a.zip", "/b.zip"), imported = true)
        assertEquals("下载完成（2 个文件）", DownloadTaskUi.headline(doneMulti))
        assertEquals("已完成 · 已导入", DownloadTaskUi.statusLabel(doneMulti))
    }

    @Test
    fun `没有任务时可提交且沿用入口文案`() {
        assertEquals(DownloadTaskUi.ActionUi("下载所选", true), DownloadTaskUi.submitButton(null, "下载所选"))
        assertEquals(DownloadTaskUi.ActionUi("下载", true), DownloadTaskUi.purchaseButton(null))
        val queued = task(status = DownloadTaskStatus.QUEUED)
        assertEquals(DownloadTaskUi.ActionUi("已排队", false), DownloadTaskUi.purchaseButton(queued))
    }
}
