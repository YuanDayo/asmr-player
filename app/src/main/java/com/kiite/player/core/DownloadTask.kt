package com.kiite.player.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class DownloadTaskKind {
    DLSITE,
    ASMRONE,
    MODEL,
    UPDATE,
    SUBTITLE,
    COVER,
    TRANSFER;

    val sessionOnly get() = this == SUBTITLE || this == TRANSFER || this == COVER
    val label get() = when (this) {
        DLSITE -> "DLsite"
        ASMRONE -> "asmr.one"
        MODEL -> "AI 模型"
        UPDATE -> "应用更新"
        SUBTITLE -> "在线字幕"
        COVER -> "作品封面"
        TRANSFER -> "换机接收"
    }
}

enum class DownloadTaskStatus {
    /** 已提交、等待前面的任务结束。 */
    QUEUED,
    RUNNING,
    /** 用户暂停 / 进程重启被打断：保留已下载的部分，可继续。 */
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

/** 失败原因分类：界面按它给出「能不能重试、该去做什么」。 */
enum class DownloadErrorKind(val label: String) {
    NETWORK("网络异常"),
    AUTH("登录失效或链接过期"),
    NOT_PURCHASED("未购买或无权限"),
    NOT_FOUND("资源不存在"),
    RATE_LIMITED("请求过于频繁"),
    DISK_FULL("存储空间不足"),
    PERMISSION("没有写入权限"),
    CORRUPT("文件损坏"),
    INTERRUPTED("上次被中断"),
    UNKNOWN("未知错误"),
}

/** 一次失败的可读定位结果。 */
data class DownloadError(
    val kind: DownloadErrorKind,
    /** 原始/整理后的失败原因（界面直接显示）。 */
    val message: String,
    /** 用户下一步可以做什么。 */
    val hint: String,
    val retryable: Boolean,
)

object DownloadErrors {

    /**
     * 把下载器/解压器抛出的一句话归到明确的类别。
     *
     * 先看异常类型与 HTTP 状态，再看关键字；顺序很重要——「HTTP 403（直链已过期）」要算登录/链接失效，
     * 不能因为句子里有「下载失败」就被归到普通网络错误。
     */
    fun classify(
        message: String?,
        httpCode: Int? = null,
        error: Throwable? = null,
    ): DownloadError {
        val raw = message?.trim().orEmpty().ifBlank { error?.message?.trim().orEmpty() }.ifBlank { "下载失败" }
        val cleaned = raw.removePrefix("下载失败：").removePrefix("下载失败:").trim().ifBlank { raw }
        val text = cleaned.lowercase()
        val names = error?.javaClass?.simpleName?.lowercase().orEmpty()
        val combined = text + " " + names

        fun result(kind: DownloadErrorKind, hint: String, retryable: Boolean = kind != DownloadErrorKind.AUTH &&
            kind != DownloadErrorKind.NOT_PURCHASED && kind != DownloadErrorKind.NOT_FOUND &&
            kind != DownloadErrorKind.PERMISSION && kind != DownloadErrorKind.CORRUPT) =
            DownloadError(kind, cleaned, hint, retryable)

        httpCode?.let { code ->
            when {
                code == 401 || code == 403 -> return result(
                    DownloadErrorKind.AUTH,
                    "请重新登录 DLsite；网页抓取的直链有时效，回下载页重新点一次下载",
                )
                code == 404 -> return result(DownloadErrorKind.NOT_FOUND, "这个编号在站点上没有对应资源")
                code == 429 -> return result(DownloadErrorKind.RATE_LIMITED, "等几分钟后再点重试，不要连续点")
                code in 500..599 -> return result(DownloadErrorKind.NETWORK, "站点暂时不可用，稍后重试")
            }
        }
        return when {
            containsAny(combined, "no space", "enospc", "disk full", "存储空间不足", "空间不足", "insufficient storage") ->
                result(DownloadErrorKind.DISK_FULL, "清理出足够空间后点重试；已下载的部分会保留")
            containsAny(combined, "permission denied", "eacces", "eperm", "securityexception", "没有写入权限", "无权限写入", "写入失败") ->
                result(DownloadErrorKind.PERMISSION, "检查存储权限，或在设置里重新选择可写的下载目录")
            containsAny(combined, "未购买", "没有购买", "not purchased", "purchase required") ->
                result(DownloadErrorKind.NOT_PURCHASED, "先在 DLsite 购买这部作品；未购作品可从网页查看")
            containsAny(combined, "http 401", "http 403", "直链已过期", "令牌", "登录", "未登录", "登录失效", "cookie") ->
                result(DownloadErrorKind.AUTH, "请重新登录 DLsite；网页抓取的直链有时效，回下载页重新点一次下载")
            containsAny(combined, "http 404", "404", "不存在", "没有该编号", "媒体不存在") ->
                result(DownloadErrorKind.NOT_FOUND, "确认编号/作品是否仍在该站点上")
            containsAny(combined, "429", "风控", "验证码", "限流", "请求过于频繁", "too many requests") ->
                result(DownloadErrorKind.RATE_LIMITED, "等几分钟后再点重试，不要连续点")
            containsAny(combined, "zip", "解压", "压缩包", "crc", "损坏", "corrupt") ->
                result(DownloadErrorKind.CORRUPT, "原文件已保留；可尝试重新下载，或用外部解压工具检查")
            containsAny(
                combined, "网络", "timeout", "timed out", "connect", "unknownhost", "sockettimeout",
                "connection", "eof", "中断", "http 5", "服务器错误", "unreachable", "reset",
            ) -> result(DownloadErrorKind.NETWORK, "检查网络后点重试；已下载的部分会保留")
            else -> result(DownloadErrorKind.UNKNOWN, "可点重试；多次失败请查看调试日志")
        }
    }

    private fun containsAny(text: String, vararg keys: String): Boolean = keys.any { text.contains(it) }
}

/** 下载任务从哪来：持久化时只记必要信息，不保存 Cookie 等敏感数据。 */
@Serializable
sealed interface DownloadJobSpec {
    @Serializable
    @SerialName("model")
    data class Model(val id: String, val revision: String) : DownloadJobSpec

    @Serializable
    @SerialName("update")
    data class Update(val tag: String, val sha256: String) : DownloadJobSpec

    /** DLsite 已购作品（按编号重新解析直链）。 */
    @Serializable
    @SerialName("dlsite_owned")
    data class DlsiteOwned(val code: String) : DownloadJobSpec

    /** 从下载页 WebView 捕获到的直链（链接有时效；Cookie 不落盘）。 */
    @Serializable
    @SerialName("dlsite_direct")
    data class DlsiteDirect(
        val url: String,
        val code: String? = null,
        val userAgent: String? = null,
        val contentDisposition: String? = null,
        val referer: String? = null,
    ) : DownloadJobSpec

    /** asmr.one 作品下载（勾选过的文件列表一起保存，继续时不需要重新勾选）。 */
    @Serializable
    @SerialName("asmrone")
    data class AsmrOne(
        val work: AsmrOneWork,
        val files: List<AsmrOneTreeNode>? = null,
        val rootName: String? = null,
    ) : DownloadJobSpec
}

@Serializable
data class DownloadTask(
    val id: String,
    val kind: DownloadTaskKind,
    val title: String,
    val dedupeKey: String,
    val spec: DownloadJobSpec? = null,
    val status: DownloadTaskStatus = DownloadTaskStatus.QUEUED,
    val doneBytes: Long = 0L,
    /** -1 表示服务端没给总长。 */
    val totalBytes: Long = -1L,
    val fileIndex: Int = 0,
    val fileCount: Int = 0,
    val fileName: String = "",
    val speedBps: Long = 0L,
    /** 第几次尝试（每次开始 +1）。 */
    val attempt: Int = 0,
    val errorKind: DownloadErrorKind? = null,
    val error: String? = null,
    val errorHint: String? = null,
    val savedPaths: List<String> = emptyList(),
    val savedSizes: List<Long> = emptyList(),
    /** 解压入库是否已经完成（完成后只导入一次）。 */
    val imported: Boolean = false,
    val importedAtMs: Long? = null,
    /** 进程被杀/应用重启时正在跑，恢复后停在 PAUSED。 */
    val interrupted: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val startedAtMs: Long? = null,
    val finishedAtMs: Long? = null,
) {
    /** 还没结束（排队/进行中/暂停）。 */
    val active: Boolean
        get() = status == DownloadTaskStatus.QUEUED || status == DownloadTaskStatus.RUNNING ||
            status == DownloadTaskStatus.PAUSED

    val running: Boolean get() = status == DownloadTaskStatus.RUNNING

    val terminal: Boolean get() = !active

    /** 可以继续（暂停/被中断）；排队与失败的不算。 */
    val resumable: Boolean get() = status == DownloadTaskStatus.PAUSED

    val retryable: Boolean get() = status == DownloadTaskStatus.FAILED || status == DownloadTaskStatus.CANCELLED

    val progress: Float
        get() = when {
            status == DownloadTaskStatus.COMPLETED -> 1f
            totalBytes > 0L -> (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
            else -> 0f
        }

    val percent: Int get() = (progress * 100).toInt().coerceIn(0, 100)

    val hasTotal: Boolean get() = totalBytes > 0L
}

/** 提交结果：加入队列，或因为重复触发被拦下。 */
enum class SubmitOutcome {
    ADDED,
    /** 同一任务正在排队/下载/暂停中——不重复下载。 */
    DUPLICATE_ACTIVE,
    /** 同一任务已经下载完成——不重复下载。 */
    DUPLICATE_COMPLETED,
}

data class SubmitResult(
    val task: DownloadTask,
    val outcome: SubmitOutcome,
) {
    val added: Boolean get() = outcome == SubmitOutcome.ADDED

    /** 给用户看的一句提示。 */
    val message: String
        get() = when (outcome) {
            SubmitOutcome.ADDED -> "已加入下载队列：" + task.title
            SubmitOutcome.DUPLICATE_ACTIVE -> when (task.status) {
                DownloadTaskStatus.QUEUED -> "已在下载队列中：" + task.title
                DownloadTaskStatus.PAUSED -> "这个任务之前已暂停，可在「设置 → 下载管理」里点继续"
                else -> "这个任务正在下载中，不重复添加"
            }
            SubmitOutcome.DUPLICATE_COMPLETED -> "这个作品已下载完成；需要重下请先在下载管理里移除旧任务"
        }
}

/** [DownloadTaskMachine.enqueue] 的结果：新列表 + 本次提交的任务 + 是否真的加入队列。 */
data class EnqueueResult(
    val tasks: List<DownloadTask>,
    val task: DownloadTask,
    val outcome: SubmitOutcome,
) {
    val added: Boolean get() = outcome == SubmitOutcome.ADDED

    val message: String get() = SubmitResult(task, outcome).message
}

/**
 * 下载任务状态机：全部是纯函数，方便 JVM 单测锁住「重复触发不重复下载、暂停可继续、
 * 取消不可续、失败可重试、重启后停在可继续态」这些边界。
 */
object DownloadTaskMachine {

    /** 最多保留多少条任务记录（活动任务永远保留；终态任务按时间丢弃最旧的）。 */
    const val MAX_TASKS = 40

    /** 提交一个新任务：同 [DownloadTask.dedupeKey] 的活动/已完成任务会拦下重复触发。 */
    fun enqueue(
        tasks: List<DownloadTask>,
        draft: DownloadTask,
        nowMs: Long,
    ): EnqueueResult {
        val sameKey = tasks.filter { it.dedupeKey == draft.dedupeKey }
        sameKey.firstOrNull { it.status == DownloadTaskStatus.RUNNING || it.status == DownloadTaskStatus.QUEUED }?.let {
            return EnqueueResult(tasks, it, SubmitOutcome.DUPLICATE_ACTIVE)
        }
        sameKey.firstOrNull { it.status == DownloadTaskStatus.PAUSED }?.let {
            return EnqueueResult(tasks, it, SubmitOutcome.DUPLICATE_ACTIVE)
        }
        sameKey.firstOrNull { it.status == DownloadTaskStatus.COMPLETED }?.let {
            return EnqueueResult(tasks, it, SubmitOutcome.DUPLICATE_COMPLETED)
        }
        // 失败/取消的旧记录由新任务替代，避免同一作品堆一排失败记录
        val base = tasks.filterNot { it.dedupeKey == draft.dedupeKey && it.terminal }
        val added = draft.copy(
            status = DownloadTaskStatus.QUEUED,
            errorKind = null,
            error = null,
            errorHint = null,
            interrupted = false,
            attempt = 0,
            createdAtMs = draft.createdAtMs.takeIf { it > 0L } ?: nowMs,
            updatedAtMs = nowMs,
            finishedAtMs = null,
        )
        return EnqueueResult(prune(listOf(added) + base), added, SubmitOutcome.ADDED)
    }

    /** 开始执行：只接受 QUEUED；再次开始时 attempt +1，并清掉上次的错误。 */
    fun start(tasks: List<DownloadTask>, id: String, nowMs: Long): List<DownloadTask> = tasks.map {
        if (it.id == id && it.status == DownloadTaskStatus.QUEUED) {
            it.copy(
                status = DownloadTaskStatus.RUNNING,
                attempt = it.attempt + 1,
                errorKind = null,
                error = null,
                errorHint = null,
                interrupted = false,
                startedAtMs = nowMs,
                updatedAtMs = nowMs,
            )
        } else {
            it
        }
    }

    /** 进度更新：只更新 RUNNING 任务；不改任务状态，避免迟到的进度把已暂停/已完成的任务写活。 */
    fun progress(
        tasks: List<DownloadTask>,
        id: String,
        doneBytes: Long = 0L,
        totalBytes: Long = -1L,
        fileIndex: Int = 0,
        fileCount: Int = 0,
        fileName: String = "",
        speedBps: Long = 0L,
        nowMs: Long,
    ): List<DownloadTask> = tasks.map {
        if (it.id == id && it.status == DownloadTaskStatus.RUNNING) {
            it.copy(
                doneBytes = doneBytes.coerceAtLeast(0L),
                totalBytes = totalBytes,
                fileIndex = fileIndex,
                fileCount = fileCount,
                fileName = fileName,
                speedBps = speedBps.coerceAtLeast(0L),
                updatedAtMs = nowMs,
            )
        } else {
            it
        }
    }

    /** 暂停：RUNNING → PAUSED，保留进度，可继续。 */
    fun pause(tasks: List<DownloadTask>, id: String, nowMs: Long): List<DownloadTask> = tasks.map {
        if (it.id == id && it.status == DownloadTaskStatus.RUNNING) {
            it.copy(
                status = DownloadTaskStatus.PAUSED,
                speedBps = 0L,
                errorKind = null,
                error = null,
                errorHint = null,
                updatedAtMs = nowMs,
            )
        } else {
            it
        }
    }

    /** 继续：PAUSED → QUEUED（等调度器重新启动）。 */
    fun resume(tasks: List<DownloadTask>, id: String, nowMs: Long): List<DownloadTask> = tasks.map {
        if (it.id == id && it.status == DownloadTaskStatus.PAUSED) {
            it.copy(
                status = DownloadTaskStatus.QUEUED,
                speedBps = 0L,
                interrupted = false,
                errorKind = null,
                error = null,
                errorHint = null,
                updatedAtMs = nowMs,
            )
        } else {
            it
        }
    }

    /** 取消：排队/进行中/暂停都能取消；取消后不再自动继续（要重下走重试或重新提交）。 */
    fun cancel(tasks: List<DownloadTask>, id: String, nowMs: Long): List<DownloadTask> = tasks.map {
        if (it.id == id && it.active) {
            it.copy(
                status = DownloadTaskStatus.CANCELLED,
                speedBps = 0L,
                errorKind = null,
                error = null,
                errorHint = null,
                finishedAtMs = nowMs,
                updatedAtMs = nowMs,
            )
        } else {
            it
        }
    }

    /** 重试：FAILED / CANCELLED → QUEUED，清掉错误信息。 */
    fun retry(tasks: List<DownloadTask>, id: String, nowMs: Long): List<DownloadTask> = tasks.map {
        if (it.id == id && (it.status == DownloadTaskStatus.FAILED || it.status == DownloadTaskStatus.CANCELLED)) {
            it.copy(
                status = DownloadTaskStatus.QUEUED,
                errorKind = null,
                error = null,
                errorHint = null,
                interrupted = false,
                finishedAtMs = null,
                updatedAtMs = nowMs,
            )
        } else {
            it
        }
    }

    /** 完成：RUNNING → COMPLETED，保存落盘路径。 */
    fun complete(
        tasks: List<DownloadTask>,
        id: String,
        savedPaths: List<String>,
        nowMs: Long,
    ): List<DownloadTask> = tasks.map {
        if (it.id == id && it.status == DownloadTaskStatus.RUNNING) {
            it.copy(
                status = DownloadTaskStatus.COMPLETED,
                doneBytes = if (it.totalBytes > 0L) it.totalBytes else it.doneBytes,
                speedBps = 0L,
                savedPaths = savedPaths,
                errorKind = null,
                error = null,
                errorHint = null,
                interrupted = false,
                imported = false,
                importedAtMs = null,
                finishedAtMs = nowMs,
                updatedAtMs = nowMs,
            )
        } else {
            it
        }
    }

    /** 失败：RUNNING → FAILED，保留已下载信息与分类好的原因。 */
    fun fail(tasks: List<DownloadTask>, id: String, error: DownloadError, nowMs: Long): List<DownloadTask> = tasks.map {
        if (it.id == id && it.status == DownloadTaskStatus.RUNNING) {
            it.copy(
                status = DownloadTaskStatus.FAILED,
                speedBps = 0L,
                errorKind = error.kind,
                error = error.message,
                errorHint = error.hint,
                finishedAtMs = nowMs,
                updatedAtMs = nowMs,
            )
        } else {
            it
        }
    }

    /** 标记已导入曲库（完成后只导入一次：重复调用不再改变时间）。 */
    fun markImported(tasks: List<DownloadTask>, id: String, nowMs: Long): List<DownloadTask> = tasks.map {
        if (it.id == id && it.status == DownloadTaskStatus.COMPLETED && !it.imported) {
            it.copy(imported = true, importedAtMs = nowMs, updatedAtMs = nowMs)
        } else {
            it
        }
    }

    /** 移除任务记录：正在跑的不能移除（先暂停/取消）；其余直接删。 */
    fun remove(tasks: List<DownloadTask>, id: String): List<DownloadTask> = tasks.filterNot {
        it.id == id && it.status != DownloadTaskStatus.RUNNING
    }

    /**
     * 应用重启后恢复：上次处于 RUNNING 的任务改成 PAUSED（标记 interrupted，告诉用户「可继续」）；
     * QUEUED / PAUSED 保持原样，已完成/失败/取消的原样保留。
     */
    fun restore(tasks: List<DownloadTask>, nowMs: Long): List<DownloadTask> = prune(tasks.map {
        if (it.status == DownloadTaskStatus.RUNNING) {
            it.copy(
                status = DownloadTaskStatus.PAUSED,
                speedBps = 0L,
                interrupted = true,
                errorKind = DownloadErrorKind.INTERRUPTED,
                error = "上次下载在应用退出时被中断，可点继续",
                errorHint = "已下载的部分会保留，继续时从断点接着下",
                updatedAtMs = nowMs,
            )
        } else {
            it
        }
    })

    /**
     * 下一个应当启动的任务：队列按先进先出。
     * 列表按「新在前」存放，所以最早的 QUEUED 是最后一个。
     */
    fun nextQueued(tasks: List<DownloadTask>): DownloadTask? =
        tasks.lastOrNull { it.status == DownloadTaskStatus.QUEUED }

    /** 是否有任务正在跑。 */
    fun hasRunning(tasks: List<DownloadTask>): Boolean = tasks.any { it.status == DownloadTaskStatus.RUNNING }

    /** 当前活动任务（排队/进行中/暂停）数量。 */
    fun activeCount(tasks: List<DownloadTask>): Int = tasks.count { it.active }

    /**
     * 清理历史：活动任务全部保留；终态任务只保留最新的若干条，总条目不超过 [maxTasks]。
     * 输入按「新在前」排序，保持相对顺序。
     */
    fun prune(tasks: List<DownloadTask>, maxTasks: Int = MAX_TASKS): List<DownloadTask> {
        if (tasks.size <= maxTasks) return tasks
        val keep = HashSet<String>()
        tasks.filter { it.active }.forEach { keep.add(it.id) }
        for (t in tasks.sortedByDescending { it.updatedAtMs }) {
            if (keep.size >= maxTasks) break
            if (t.terminal) keep.add(t.id)
        }
        return tasks.filter { it.id in keep }
    }
}
