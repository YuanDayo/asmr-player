package com.kiite.player.domain

import com.kiite.player.core.DownloadErrorKind
import com.kiite.player.core.DownloadJobSpec
import com.kiite.player.core.DownloadTaskKind
import com.kiite.player.core.DownloadTaskStatus
import com.kiite.player.core.SubmitOutcome
import com.kiite.player.core.DownloadErrors
import com.kiite.player.data.DownloadTaskStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** D1：任务看板的持久化与重启恢复（临时目录 + 假时钟，不依赖 Android）。 */
class DownloadTaskBoardTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private var now = 1_000L
    private fun clock(): Long { now += 10; return now }

    private fun board(file: File) = DownloadTaskBoard(DownloadTaskStore(file), ::clock)

    @Test
    fun concurrentModelRequestsShareOneAttemptAndRejectDamagedFiles() {
        val file = tmp.newFile("tasks.json")
        val b = board(file)
        val spec = DownloadJobSpec.Model("asr", "1")
        fun submit() = b.submit(DownloadTaskKind.MODEL, "ASR", "model:asr:1", spec)
        val calls = List(12) { java.util.concurrent.CompletableFuture.supplyAsync { submit() } }.map { it.get() }
        assertEquals(1, calls.count { it.added })
        val id = calls.map { it.task.id }.distinct().single()
        b.start(id)
        b.cancel(id)
        val model = tmp.newFile("model.bin").apply { writeText("abc") }
        b.complete(id, listOf(model.path))
        assertEquals(DownloadTaskStatus.CANCELLED, b.find(id)?.status)
        b.retry(id)
        b.start(id)
        b.complete(id, listOf(model.path))
        model.writeText("a")
        val restarted = board(file)
        restarted.restore()
        assertEquals(DownloadTaskStatus.FAILED, restarted.find(id)?.status)
        assertTrue(restarted.submit(DownloadTaskKind.MODEL, "ASR", "model:asr:1", spec).added)
    }

    @Test
    fun `提交 去重 与落盘往返`() {
        val file = File(tmp.root, "download_tasks.json")
        val b = board(file)
        val r = b.submit(DownloadTaskKind.DLSITE, "RJ001 作品", "dlsite:RJ001", DownloadJobSpec.DlsiteOwned("RJ001"))
        assertTrue(r.added)
        assertEquals(1, b.tasks.value.size)

        // 重复提交（排队中）被拦下，仍只有一条
        val dup = b.submit(DownloadTaskKind.DLSITE, "RJ001 作品", "dlsite:RJ001", DownloadJobSpec.DlsiteOwned("RJ001"))
        assertFalse(dup.added)
        assertEquals(SubmitOutcome.DUPLICATE_ACTIVE, dup.outcome)
        assertEquals(1, b.tasks.value.size)

        // 新看板从磁盘读回同样的任务
        val reopened = board(file)
        val interrupted = reopened.restore()
        assertEquals(0, interrupted)
        assertEquals(1, reopened.tasks.value.size)
        assertEquals("RJ001 作品", reopened.tasks.value.single().title)
        assertEquals(DownloadTaskStatus.QUEUED, reopened.tasks.value.single().status)
    }

    @Test
    fun `运行中进程被杀后重启恢复为暂停可继续`() {
        val file = File(tmp.root, "download_tasks.json")
        val b = board(file)
        val r = b.submit(DownloadTaskKind.DLSITE, "RJ001 作品", "dlsite:RJ001", DownloadJobSpec.DlsiteOwned("RJ001"))
        val id = r.task.id
        b.start(id)
        // 让假时钟走过进度落盘的 2 秒节流窗口
        now += 2_100
        b.progress(id, doneBytes = 512, totalBytes = 1024, fileIndex = 1, fileCount = 2, fileName = "RJ001 第1部分.zip")

        // 模拟进程重启：新看板从同一个文件恢复
        val restarted = board(file)
        assertEquals(1, restarted.restore())
        val task = restarted.tasks.value.single()
        assertEquals(DownloadTaskStatus.PAUSED, task.status)
        assertTrue(task.interrupted)
        assertEquals(DownloadErrorKind.INTERRUPTED, task.errorKind)
        assertEquals(512L, task.doneBytes)
        // 恢复后点继续：回到排队态，保留进度
        restarted.resume(id)
        assertEquals(DownloadTaskStatus.QUEUED, restarted.tasks.value.single().status)
        assertEquals(512L, restarted.tasks.value.single().doneBytes)
    }

    @Test
    fun `完成状态与已导入标记会落盘`() {
        val file = File(tmp.root, "download_tasks.json")
        val b = board(file)
        val r = b.submit(DownloadTaskKind.DLSITE, "RJ002 作品", "dlsite:RJ002", DownloadJobSpec.DlsiteOwned("RJ002"))
        val id = r.task.id
        b.start(id)
        b.complete(id, listOf("/dl/RJ002.zip"))
        b.markImported(id)

        val reopened = board(file)
        reopened.restore()
        val t = reopened.tasks.value.single()
        assertEquals(DownloadTaskStatus.COMPLETED, t.status)
        assertTrue(t.imported)
        assertEquals(listOf("/dl/RJ002.zip"), t.savedPaths)
        // 已完成再提交仍被拦下
        val again = reopened.submit(DownloadTaskKind.DLSITE, "RJ002 作品", "dlsite:RJ002", DownloadJobSpec.DlsiteOwned("RJ002"))
        assertFalse(again.added)
        assertEquals(SubmitOutcome.DUPLICATE_COMPLETED, again.outcome)
    }

    @Test
    fun `失败任务记录错误原因并可重试`() {
        val file = File(tmp.root, "download_tasks.json")
        val b = board(file)
        val r = b.submit(DownloadTaskKind.ASMRONE, "asmr 作品", "asmrone:9", null)
        b.start(r.task.id)
        b.fail(r.task.id, DownloadErrors.classify("HTTP 403（直链已过期或缺少下载令牌）"))
        val failed = b.find(r.task.id)!!
        assertEquals(DownloadTaskStatus.FAILED, failed.status)
        assertEquals(DownloadErrorKind.AUTH, failed.errorKind)
        assertTrue(failed.errorHint!!.isNotBlank())
        b.retry(r.task.id)
        assertEquals(DownloadTaskStatus.QUEUED, b.find(r.task.id)!!.status)
        assertEquals(DownloadTaskKind.ASMRONE, b.find(r.task.id)!!.kind)
    }

    @Test
    fun `暂停与移除 以及损坏文件容错`() {
        val file = File(tmp.root, "download_tasks.json")
        val b = board(file)
        val r = b.submit(DownloadTaskKind.DLSITE, "RJ003 作品", "dlsite:RJ003", null)
        b.start(r.task.id)
        b.pause(r.task.id)
        assertEquals(DownloadTaskStatus.PAUSED, b.find(r.task.id)!!.status)
        // 暂停时可移除；运行中不可移除
        b.resume(r.task.id)
        b.start(r.task.id)
        b.remove(r.task.id)
        assertNotNull(b.find(r.task.id))
        b.pause(r.task.id)
        b.remove(r.task.id)
        assertEquals(null, b.find(r.task.id))

        // 损坏的存档文件不会让启动失败
        file.writeText("{ not json")
        val reopened = board(file)
        assertEquals(0, reopened.restore())
        assertTrue(reopened.tasks.value.isEmpty())
    }
}
