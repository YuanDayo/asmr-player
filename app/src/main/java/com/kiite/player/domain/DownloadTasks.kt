package com.kiite.player.domain

import android.app.Application
import com.kiite.player.core.DownloadError
import com.kiite.player.core.DownloadJobSpec
import com.kiite.player.core.DownloadTask
import com.kiite.player.core.DownloadTaskKind
import com.kiite.player.core.DownloadTaskMachine
import com.kiite.player.core.SubmitOutcome
import com.kiite.player.core.SubmitResult
import com.kiite.player.data.DownloadTaskStore
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 下载任务看板（D1）：持有任务列表并落盘，本身不发起网络请求。
 *
 * 调度由 `MainViewModel` 负责（按队列顺序一次只启动一个任务，执行仍交给
 * [DlsiteDownloader] / [AsmrOneController]）；这里只保证状态迁移与持久化正确：
 *  - 重复提交同一任务会被拦下（见 [DownloadTaskMachine.enqueue]）；
 *  - 进度只更新内存里的 RUNNING 任务（不频繁写盘），状态变化才落盘；
 *  - 应用重启后 [restore] 把上次 RUNNING 的任务恢复成「已暂停（被中断）」。
 */
class DownloadTaskBoard(
    private val store: DownloadTaskStore? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val seq = AtomicInteger(0)
    private var restored = false

    private val sessionJobs = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    @Synchronized
    fun startSession(kind: DownloadTaskKind, title: String, key: String, job: kotlinx.coroutines.Job): String {
        require(kind.sessionOnly)
        val result = submit(kind, title, key, null)
        check(result.added) { "该资源正在接收" }
        val id = result.task.id
        start(id)
        sessionJobs[id] = job
        job.invokeOnCompletion { cause ->
            sessionJobs.remove(id, job)
            if (cause != null) cancel(id)
        }
        return id
    }

    @Synchronized
    fun restore(): Int {
        if (restored) return 0
        restored = true
        val loaded = runCatching { store?.load().orEmpty() }.getOrDefault(emptyList())
        if (loaded.isEmpty()) return 0
        val now = clock()
        val recovered = DownloadTaskMachine.restore(loaded, now).map { task ->
            if (task.active && (task.kind.sessionOnly || task.spec is DownloadJobSpec.DlsiteDirect)) {
                task.copy(status = com.kiite.player.core.DownloadTaskStatus.FAILED, error = "会话已结束，请从来源重新发起", interrupted = true)
            } else if (task.status == com.kiite.player.core.DownloadTaskStatus.COMPLETED && missing(task)) {
                task.copy(status = com.kiite.player.core.DownloadTaskStatus.FAILED, error = "已保存的文件缺失或大小不符，请重新下载",
                    errorKind = com.kiite.player.core.DownloadErrorKind.CORRUPT)
            } else task
        }
        _tasks.value = recovered
        if (recovered != loaded) persist(recovered)
        return recovered.count { it.interrupted }
    }

    private fun missing(task: DownloadTask): Boolean = !task.imported && task.savedPaths.withIndex().any { (index, path) ->
        val f = File(path)
        val expected = task.savedSizes.getOrNull(index)
        !f.exists() || f.isFile && (f.length() == 0L || expected != null && expected > 0 && expected != f.length())
    }

    /** 提交一个新任务（同去重键的活动/已完成任务会被拦下，不重复下载）。 */
    @Synchronized
    fun submit(
        kind: DownloadTaskKind,
        title: String,
        dedupeKey: String,
        spec: DownloadJobSpec?,
    ): SubmitResult {
        val now = clock()
        val draft = DownloadTask(
            id = kind.name.lowercase() + "-" + now + "-" + seq.incrementAndGet(),
            kind = kind,
            title = title,
            dedupeKey = dedupeKey,
            spec = spec,
            createdAtMs = now,
            updatedAtMs = now,
        )
        val valid = _tasks.value.filterNot { old ->
            old.dedupeKey == dedupeKey && old.status == com.kiite.player.core.DownloadTaskStatus.COMPLETED &&
                (kind.sessionOnly || kind == DownloadTaskKind.UPDATE || kind == DownloadTaskKind.MODEL ||
                    missing(old))
        }
        val result = DownloadTaskMachine.enqueue(valid, draft, now)
        if (result.added) update(result.tasks, persist = true)
        return SubmitResult(result.task, result.outcome)
    }

    fun start(id: String) = mutate { DownloadTaskMachine.start(it, id, clock()) }

    @Synchronized
    fun progress(
        id: String,
        doneBytes: Long = 0L,
        totalBytes: Long = -1L,
        fileIndex: Int = 0,
        fileCount: Int = 0,
        fileName: String = "",
        speedBps: Long = 0L,
    ) {
        // 进度每 ~200ms 一次：平时只更新内存，最多每 2 秒落一次盘
        // （进程被杀后重启能显示大致进度，又不至于高频写盘）
        val ts = clock()
        val next = DownloadTaskMachine.progress(
            _tasks.value, id, doneBytes, totalBytes, fileIndex, fileCount, fileName, speedBps, ts,
        )
        if (next != _tasks.value) {
            _tasks.value = next
            if (ts - lastPersistMs >= PROGRESS_PERSIST_MS) {
                persist(next)
            }
        }
    }

    fun pause(id: String) = mutate(persist = true) { DownloadTaskMachine.pause(it, id, clock()) }

    fun resume(id: String) = mutate(persist = true) { DownloadTaskMachine.resume(it, id, clock()) }

    fun cancel(id: String) {
        mutate { DownloadTaskMachine.cancel(it, id, clock()) }
        sessionJobs.remove(id)?.cancel()
    }

    fun retry(id: String) = mutate(persist = true) { DownloadTaskMachine.retry(it, id, clock()) }

    fun complete(id: String, savedPaths: List<String>) =
        mutate(persist = true) { tasks ->
            if (tasks.none { it.id == id && it.running }) return@mutate tasks
            DownloadTaskMachine.complete(tasks, id, savedPaths, clock()).map { task ->
                if (task.id == id) task.copy(savedSizes = savedPaths.map { File(it).length() }) else task
            }
        }

    fun fail(id: String, error: DownloadError) =
        mutate(persist = true) { DownloadTaskMachine.fail(it, id, error, clock()) }

    fun markImported(id: String) = mutate(persist = true) { DownloadTaskMachine.markImported(it, id, clock()) }

    fun remove(id: String) = mutate(persist = true) { DownloadTaskMachine.remove(it, id) }

    fun find(id: String): DownloadTask? = _tasks.value.firstOrNull { it.id == id }

    fun nextQueued(): DownloadTask? = DownloadTaskMachine.nextQueued(_tasks.value)

    /** 供测试/特殊场景整体写回（例如导入旧数据）；生产路径不直接调。 */
    fun replaceAll(tasks: List<DownloadTask>, persist: Boolean = true) = update(tasks, persist)

    @Synchronized
    private fun mutate(persist: Boolean = true, change: (List<DownloadTask>) -> List<DownloadTask>) {
        val old = _tasks.value
        val next = change(old)
        if (next != old) update(next, persist)
    }

    private fun update(next: List<DownloadTask>, persist: Boolean) {
        _tasks.value = next
        if (persist) persist(next)
    }

    private fun persist(tasks: List<DownloadTask>) {
        lastPersistMs = clock()
        runCatching { store?.save(tasks) }
    }

    private var lastPersistMs = 0L

    private companion object {
        /** 运行中进度最多每 2 秒落一次盘。 */
        const val PROGRESS_PERSIST_MS = 2_000L
    }
}

/** 应用级单例：下载任务看板必须活得比 ViewModel 长。 */
object DownloadTasks {

    @Volatile
    private var boardRef: DownloadTaskBoard? = null

    /** 由 [com.kiite.player.AsmrApplication] 在进程启动时调用。 */
    fun init(app: Application) {
        if (boardRef != null) return
        synchronized(this) {
            if (boardRef != null) return
            val board = DownloadTaskBoard(
                store = DownloadTaskStore(File(app.filesDir, "download_tasks.json")),
            )
            runCatching { board.restore() }
            boardRef = board
        }
    }

    fun get(): DownloadTaskBoard = boardRef ?: error("DownloadTasks 未初始化")

    fun getOrNull(): DownloadTaskBoard? = boardRef
}
