package com.kiite.player.core

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D1：下载任务状态机与失败分类的纯逻辑测试。
 *
 * 锁住计划书点名的边界：重复触发不重复下载、暂停可继续、取消不可直接继续、
 * 失败可重试且原因可定位、应用重启后停在「被中断（可继续）」。
 */
class DownloadTaskTest {

    private var now = 1_000L
    private fun tick(): Long { now += 100; return now }

    private fun draft(
        id: String = "t1",
        kind: DownloadTaskKind = DownloadTaskKind.DLSITE,
        key: String = "dlsite:RJ001",
        title: String = "RJ001 测试作品",
        spec: DownloadJobSpec? = DownloadJobSpec.DlsiteOwned("RJ001"),
    ) = DownloadTask(id = id, kind = kind, title = title, dedupeKey = key, spec = spec, createdAtMs = now)

    private fun add(
        tasks: List<DownloadTask>,
        id: String = "t1",
        key: String = "dlsite:RJ001",
        kind: DownloadTaskKind = DownloadTaskKind.DLSITE,
    ): EnqueueResult = DownloadTaskMachine.enqueue(tasks, draft(id = id, key = key, kind = kind), tick())

    private fun started(): Pair<List<DownloadTask>, String> {
        val r = add(emptyList())
        return DownloadTaskMachine.start(r.tasks, r.task.id, tick()) to r.task.id
    }

    // ---------- 排队与重复触发 ----------

    @Test
    fun `新任务进入队列且默认排队态`() {
        val r = add(emptyList())
        assertTrue(r.added)
        assertEquals(1, r.tasks.size)
        assertEquals(DownloadTaskStatus.QUEUED, r.task.status)
        assertEquals(0, r.task.attempt)
        assertEquals("已加入下载队列：RJ001 测试作品", r.message)
    }

    @Test
    fun `重复提交同一任务不会重复下载`() {
        val first = add(emptyList())
        // 还在排队
        val dupQueued = add(first.tasks)
        assertFalse(dupQueued.added)
        assertEquals(SubmitOutcome.DUPLICATE_ACTIVE, dupQueued.outcome)
        assertEquals(first.task.id, dupQueued.task.id)
        assertEquals(1, dupQueued.tasks.size)

        // 正在下载
        val running = DownloadTaskMachine.start(first.tasks, first.task.id, tick())
        val dupRunning = add(running)
        assertFalse(dupRunning.added)
        assertEquals(SubmitOutcome.DUPLICATE_ACTIVE, dupRunning.outcome)
        assertEquals(1, dupRunning.tasks.size)

        // 暂停中
        val paused = DownloadTaskMachine.pause(running, first.task.id, tick())
        val dupPaused = add(paused)
        assertFalse(dupPaused.added)
        assertEquals(DownloadTaskStatus.PAUSED, dupPaused.task.status)
        assertEquals(1, dupPaused.tasks.size)
    }

    @Test
    fun `已完成的任务再次触发不会重新下载`() {
        val (running, id) = started()
        val done = DownloadTaskMachine.complete(running, id, listOf("/tmp/a.zip"), tick())
        val again = add(done)
        assertFalse(again.added)
        assertEquals(SubmitOutcome.DUPLICATE_COMPLETED, again.outcome)
        assertEquals(DownloadTaskStatus.COMPLETED, again.task.status)
        assertTrue(again.message.contains("已下载完成"))
    }

    @Test
    fun `失败或取消后重新提交会替换旧记录而不是堆一排`() {
        val (running, id) = started()
        val failed = DownloadTaskMachine.fail(running, id, DownloadErrors.classify("HTTP 500"), tick())
        val again = add(failed, id = "t2")
        assertTrue(again.added)
        assertEquals(1, again.tasks.size)
        assertEquals("t2", again.tasks.single().id)
        assertEquals(DownloadTaskStatus.QUEUED, again.tasks.single().status)

        val cancelled = DownloadTaskMachine.cancel(again.tasks, "t2", tick())
        val third = add(cancelled, id = "t3")
        assertTrue(third.added)
        assertEquals(1, third.tasks.size)
        assertEquals("t3", third.tasks.single().id)
    }

    @Test
    fun `多个任务按提交先后排队`() {
        val a = add(emptyList(), id = "a", key = "dlsite:RJ001")
        val b = add(a.tasks, id = "b", key = "dlsite:RJ002", kind = DownloadTaskKind.ASMRONE)
        assertEquals(2, b.tasks.size)
        // 列表新在前：先提交的 a 是队首
        assertEquals("a", DownloadTaskMachine.nextQueued(b.tasks)?.id)
        // a 开始后（或取消），队首轮到 b
        val aRunning = DownloadTaskMachine.start(b.tasks, "a", tick())
        assertEquals("b", DownloadTaskMachine.nextQueued(aRunning)?.id)
        val aCancelled = DownloadTaskMachine.cancel(aRunning, "a", tick())
        assertEquals("b", DownloadTaskMachine.nextQueued(aCancelled)?.id)
    }

    // ---------- 开始 / 进度 ----------

    @Test
    fun `开始任务时尝试次数加一并清理上次错误`() {
        val (running, id) = started()
        val task = running.single()
        assertEquals(DownloadTaskStatus.RUNNING, task.status)
        assertEquals(1, task.attempt)
        assertNotNull(task.startedAtMs)

        // 只有 QUEUED 才能开始；对 RUNNING 再 start 不改变
        val again = DownloadTaskMachine.start(running, id, tick())
        assertEquals(1, again.single().attempt)
    }

    @Test
    fun `进度只更新正在运行的任务`() {
        val (running, id) = started()
        val p = DownloadTaskMachine.progress(
            running, id, doneBytes = 500, totalBytes = 1000, fileIndex = 2, fileCount = 3,
            fileName = "02.zip", speedBps = 1024, nowMs = tick(),
        )
        val t = p.single()
        assertEquals(500L, t.doneBytes)
        assertEquals(1000L, t.totalBytes)
        assertEquals(50, t.percent)
        assertEquals(0.5f, t.progress, 0.001f)
        assertEquals("02.zip", t.fileName)
        assertEquals(1024L, t.speedBps)

        // 暂停后迟到的进度上报被忽略（不能把暂停的任务写回 RUNNING 或改数字）
        val paused = DownloadTaskMachine.pause(p, id, tick())
        val late = DownloadTaskMachine.progress(paused, id, doneBytes = 999, totalBytes = 1000, nowMs = tick())
        assertEquals(500L, late.single().doneBytes)
        assertEquals(DownloadTaskStatus.PAUSED, late.single().status)
    }

    // ---------- 暂停 / 继续 / 取消 / 重试 ----------

    @Test
    fun `暂停保留进度并可继续`() {
        val (running, id) = started()
        val progressed = DownloadTaskMachine.progress(running, id, doneBytes = 400, totalBytes = 1000, nowMs = tick())
        val paused = DownloadTaskMachine.pause(progressed, id, tick()).single()
        assertEquals(DownloadTaskStatus.PAUSED, paused.status)
        assertTrue(paused.resumable)
        assertEquals(400L, paused.doneBytes)
        assertEquals(0L, paused.speedBps)

        val resumed = DownloadTaskMachine.resume(listOf(paused), id, tick()).single()
        assertEquals(DownloadTaskStatus.QUEUED, resumed.status)
        assertEquals(400L, resumed.doneBytes)
        // 恢复后重新开始，尝试次数继续累加
        val restarted = DownloadTaskMachine.start(listOf(resumed), id, tick()).single()
        assertEquals(2, restarted.attempt)
        assertEquals(400L, restarted.doneBytes)
    }

    @Test
    fun `暂停只对运行中的任务有效`() {
        val queued = add(emptyList()).tasks
        assertEquals(DownloadTaskStatus.QUEUED, DownloadTaskMachine.pause(queued, "t1", tick()).single().status)
        val (running, id) = started()
        val done = DownloadTaskMachine.complete(running, id, listOf("/x"), tick())
        assertEquals(DownloadTaskStatus.COMPLETED, DownloadTaskMachine.pause(done, id, tick()).single().status)
    }

    @Test
    fun `取消会终结任务且不能被继续`() {
        val (running, id) = started()
        val cancelled = DownloadTaskMachine.cancel(running, id, tick()).single()
        assertEquals(DownloadTaskStatus.CANCELLED, cancelled.status)
        assertNotNull(cancelled.finishedAtMs)
        // 取消后 resume 无效（要重下只能重试/重新提交）
        assertEquals(DownloadTaskStatus.CANCELLED, DownloadTaskMachine.resume(listOf(cancelled), id, tick()).single().status)
        // 取消排队中的任务也成立
        val queued = add(emptyList()).tasks
        assertEquals(DownloadTaskStatus.CANCELLED, DownloadTaskMachine.cancel(queued, "t1", tick()).single().status)
    }

    @Test
    fun `失败后可重试回到排队态`() {
        val (running, id) = started()
        val failed = DownloadTaskMachine.fail(
            running, id, DownloadError(DownloadErrorKind.NETWORK, "网络中断", "检查网络后重试", true), tick(),
        ).single()
        assertEquals(DownloadTaskStatus.FAILED, failed.status)
        assertEquals(DownloadErrorKind.NETWORK, failed.errorKind)
        assertEquals("网络中断", failed.error)
        assertTrue(failed.retryable)
        assertEquals(1, failed.attempt)

        val retried = DownloadTaskMachine.retry(listOf(failed), id, tick()).single()
        assertEquals(DownloadTaskStatus.QUEUED, retried.status)
        assertNull(retried.errorKind)
        assertNull(retried.error)
        assertEquals(1, retried.attempt)
        // 重试后可再次开始：第 2 次尝试
        assertEquals(2, DownloadTaskMachine.start(listOf(retried), id, tick()).single().attempt)
    }

    @Test
    fun `取消的任务也可以重试`() {
        val (running, id) = started()
        val cancelled = DownloadTaskMachine.cancel(running, id, tick())
        val retried = DownloadTaskMachine.retry(cancelled, id, tick()).single()
        assertEquals(DownloadTaskStatus.QUEUED, retried.status)
    }

    // ---------- 完成 / 导入 ----------

    @Test
    fun `完成保存落盘路径且只导入一次`() {
        val (running, id) = started()
        val done = DownloadTaskMachine.complete(running, id, listOf("/dl/RJ001.zip"), 5_000L).single()
        assertEquals(DownloadTaskStatus.COMPLETED, done.status)
        assertEquals(listOf("/dl/RJ001.zip"), done.savedPaths)
        assertEquals(100, done.percent)
        assertFalse(done.imported)

        val imported = DownloadTaskMachine.markImported(listOf(done), id, 6_000L).single()
        assertTrue(imported.imported)
        assertEquals(6_000L, imported.importedAtMs)
        // 再标记一次不改变时间（只导入一次）
        val twice = DownloadTaskMachine.markImported(listOf(imported), id, 9_000L).single()
        assertEquals(6_000L, twice.importedAtMs)
        // 未完成的任务不能被标记导入
        val stillRunning = DownloadTaskMachine.markImported(running, id, 6_000L).single()
        assertFalse(stillRunning.imported)
    }

    @Test
    fun `非线性状态的任务不接受完成或失败`() {
        val queued = add(emptyList()).tasks
        assertEquals(DownloadTaskStatus.QUEUED, DownloadTaskMachine.complete(queued, "t1", listOf("/x"), tick()).single().status)
        assertEquals(
            DownloadTaskStatus.QUEUED,
            DownloadTaskMachine.fail(queued, "t1", DownloadErrors.classify("x"), tick()).single().status,
        )
    }

    // ---------- 重启恢复 ----------

    @Test
    fun `应用重启把上次运行中的任务恢复为被中断可继续`() {
        val r1 = add(emptyList(), id = "a", key = "dlsite:RJ001")
        val r2 = add(r1.tasks, id = "b", key = "dlsite:RJ002")
        val r3 = add(r2.tasks, id = "c", key = "dlsite:RJ003")
        // a 运行中（有进度），b 排队，c 已完成
        var tasks = DownloadTaskMachine.start(r3.tasks, "a", tick())
        tasks = DownloadTaskMachine.progress(tasks, "a", doneBytes = 700, totalBytes = 1000, nowMs = tick())
        tasks = DownloadTaskMachine.start(tasks, "c", tick())
        tasks = DownloadTaskMachine.complete(tasks, "c", listOf("/dl/RJ003.zip"), tick())

        val restored = DownloadTaskMachine.restore(tasks, tick()).associateBy { it.id }
        val a = restored.getValue("a")
        assertEquals(DownloadTaskStatus.PAUSED, a.status)
        assertTrue(a.interrupted)
        assertEquals(DownloadErrorKind.INTERRUPTED, a.errorKind)
        assertTrue(a.errorHint!!.contains("继续"))
        assertEquals(700L, a.doneBytes) // 进度保留，供继续/提示使用
        assertEquals(DownloadTaskStatus.QUEUED, restored.getValue("b").status)
        assertEquals(DownloadTaskStatus.COMPLETED, restored.getValue("c").status)
        assertEquals(listOf("/dl/RJ003.zip"), restored.getValue("c").savedPaths)
    }

    @Test
    fun `清理历史时活动任务永远保留终态任务只留最新`() {
        var tasks = emptyList<DownloadTask>()
        // 1 个老的活动任务 + 一堆终态任务
        val active = DownloadTaskMachine.enqueue(tasks, draft(id = "active", key = "k-active"), 10L)
        tasks = active.tasks
        for (i in 1..10) {
            val r = DownloadTaskMachine.enqueue(tasks, draft(id = "done$i", key = "k$i"), 10L + i)
            tasks = r.tasks
            val started = DownloadTaskMachine.start(tasks, "done$i", 10L + i)
            tasks = DownloadTaskMachine.complete(started, "done$i", listOf("/x$i"), 100L + i)
        }
        val pruned = DownloadTaskMachine.prune(tasks, maxTasks = 5)
        assertEquals(5, pruned.size)
        assertTrue(pruned.any { it.id == "active" })
        // 终态只保留最新的 4 个（done10..done7）
        val doneIds = pruned.filter { it.id != "active" }.map { it.id }.sorted()
        assertEquals(listOf("done10", "done7", "done8", "done9"), doneIds)
    }

    @Test
    fun `移除任务只删非运行中的`() {
        val (running, id) = started()
        // 运行中不能直接移除
        assertEquals(1, DownloadTaskMachine.remove(running, id).size)
        val paused = DownloadTaskMachine.pause(running, id, tick())
        assertEquals(0, DownloadTaskMachine.remove(paused, id).size)
    }

    // ---------- 失败分类 ----------

    @Test
    fun `失败分类覆盖登录失效 不存在 限流 空间不足 权限 网络`() {
        assertEquals(DownloadErrorKind.AUTH, DownloadErrors.classify("HTTP 403（直链已过期或缺少下载令牌）").kind)
        assertEquals(DownloadErrorKind.AUTH, DownloadErrors.classify(null, httpCode = 401).kind)
        assertEquals(DownloadErrorKind.NOT_FOUND, DownloadErrors.classify("HTTP 404（下载链接可能已过期）").kind)
        assertEquals(DownloadErrorKind.NOT_FOUND, DownloadErrors.classify(null, httpCode = 404).kind)
        assertEquals(DownloadErrorKind.RATE_LIMITED, DownloadErrors.classify(null, httpCode = 429).kind)
        assertEquals(DownloadErrorKind.DISK_FULL, DownloadErrors.classify("存储空间不足：还需要 1.0 GB").kind)
        assertEquals(DownloadErrorKind.DISK_FULL, DownloadErrors.classify("write failed: No space left on device").kind)
        assertEquals(DownloadErrorKind.PERMISSION, DownloadErrors.classify("保存失败：Permission denied").kind)
        assertEquals(DownloadErrorKind.CORRUPT, DownloadErrors.classify("解压失败：压缩包损坏（CRC error）").kind)
        assertEquals(DownloadErrorKind.NETWORK, DownloadErrors.classify("网络中断，正在重试…").kind)
        assertEquals(DownloadErrorKind.NETWORK, DownloadErrors.classify("HTTP 500（下载链接可能已过期）").kind)
        assertEquals(DownloadErrorKind.UNKNOWN, DownloadErrors.classify("something odd").kind)
    }

    @Test
    fun `失败分类给出可照做的提示与是否可重试`() {
        val auth = DownloadErrors.classify("HTTP 403（直链已过期或缺少下载令牌）")
        assertFalse("登录/直链过期重试前要先解决登录或重取地址", auth.retryable)
        assertTrue(auth.hint.contains("重新登录") || auth.hint.contains("重新点"))
        // 去掉「下载失败：」前缀
        val net = DownloadErrors.classify("下载失败：网络中断")
        assertEquals("网络中断", net.message)
        assertTrue(net.retryable)
        assertTrue(net.hint.contains("重试"))
        // 未知错误也给出可执行建议
        val odd = DownloadErrors.classify("???")
        assertTrue(odd.message.isNotBlank())
        assertTrue(odd.retryable)
    }

    @Test
    fun `任务记录可序列化往返且不保存 Cookie`() {
        val spec: DownloadJobSpec = DownloadJobSpec.DlsiteDirect(
            url = "https://example.com/dl/RJ001.zip",
            code = "RJ001",
            userAgent = "UA",
            contentDisposition = "attachment; filename=\"RJ001.zip\"",
            referer = "https://example.com",
        )
        val task = downloadTask(id = "x1").copy(spec = spec, status = DownloadTaskStatus.PAUSED, doneBytes = 123, totalBytes = 456)
        val json = Json { encodeDefaults = true; classDiscriminator = "type"; ignoreUnknownKeys = true }
        val text = json.encodeToString(task)
        val back = json.decodeFromString<DownloadTask>(text)
        assertEquals(task, back)
        assertFalse("Cookie 不应进入持久化 spec", text.contains("cookie", ignoreCase = true))

        val asmrSpec = DownloadJobSpec.AsmrOne(
            work = AsmrOneWork(id = 7L, title = "作品", sourceId = "RJ999999"),
            files = listOf(AsmrOneTreeNode(title = "01.mp3", type = "audio", source = "@hash:7/0", relPath = "mp3/01.mp3")),
            rootName = "作品",
        )
        val back2 = json.decodeFromString<DownloadJobSpec>(json.encodeToString<DownloadJobSpec>(asmrSpec))
        assertEquals(asmrSpec, back2)
    }

    private fun downloadTask(id: String) = DownloadTask(
        id = id,
        kind = DownloadTaskKind.DLSITE,
        title = "RJ001",
        dedupeKey = "dlsite:RJ001",
        createdAtMs = 1L,
        updatedAtMs = 1L,
    )
}
