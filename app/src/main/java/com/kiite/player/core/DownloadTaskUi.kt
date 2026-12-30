package com.kiite.player.core

/**
 * 下载任务 → 界面文案与可用操作的纯映射（C1）。
 * 作品下载页、asmr.one 文件选择页、设置里的已购列表与下载管理共用同一套口径，
 * 不再从旧的 `dlsiteDownload` / `asmrDownload` 单任务状态各拼一套。
 */
object DownloadTaskUi {

    const val QUEUED_HINT = "排队中 · 等待前一个任务完成"

    /** 按 DLsite 编号找当前任务：优先 `dlsite:<code>` 去重键，网页捕获的直链任务按 spec.code 兜底。 */
    fun findDlsiteTask(tasks: List<DownloadTask>, code: String): DownloadTask? {
        val key = code.trim().uppercase()
        return tasks.firstOrNull { it.kind == DownloadTaskKind.DLSITE && it.dedupeKey == "dlsite:" + key }
            ?: tasks.firstOrNull {
                it.kind == DownloadTaskKind.DLSITE &&
                    (it.spec as? DownloadJobSpec.DlsiteDirect)?.code?.trim()?.uppercase() == key
            }
    }

    fun findAsmrTask(tasks: List<DownloadTask>, workId: Long): DownloadTask? =
        tasks.filter { it.kind == DownloadTaskKind.ASMRONE && (it.dedupeKey == "asmrone:$workId" || it.dedupeKey.startsWith("asmrone:$workId:")) }
            .let { matches -> matches.firstOrNull { it.active } ?: matches.firstOrNull() }

    /** 当前正在运行的那条任务（通知栏暂停/取消时按类型定位看板任务）。 */
    fun findRunning(tasks: List<DownloadTask>, kind: DownloadTaskKind): DownloadTask? =
        tasks.firstOrNull { it.kind == kind && it.status == DownloadTaskStatus.RUNNING }

    fun percent(task: DownloadTask): Int =
        if (task.totalBytes > 0L) {
            ((task.doneBytes.toFloat() / task.totalBytes.toFloat()) * 100f).toInt().coerceIn(0, 100)
        } else {
            0
        }

    /** 已知总长时返回 0..1，未知总长返回 null（界面画不确定进度）。 */
    fun progress(task: DownloadTask): Float? =
        if (task.totalBytes > 0L) {
            (task.doneBytes.toFloat() / task.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

    fun statusLabel(statusName: String): String = when (statusName) {
        "QUEUED" -> "排队中"
        "RUNNING" -> "下载中"
        "PAUSED" -> "已暂停"
        "COMPLETED" -> "已完成"
        "FAILED" -> "失败"
        "CANCELLED" -> "已取消"
        else -> statusName
    }

    fun statusLabel(task: DownloadTask): String = when (task.status) {
        DownloadTaskStatus.QUEUED -> "排队中"
        DownloadTaskStatus.RUNNING -> if (task.fileName.startsWith("校验")) "校验中" else "下载中"
        DownloadTaskStatus.PAUSED -> if (task.interrupted) "已中断（可继续）" else "已暂停"
        DownloadTaskStatus.COMPLETED -> if (task.imported) "已完成 · 已导入" else "已完成"
        DownloadTaskStatus.FAILED -> "失败 · " + (task.errorKind?.label ?: "未知错误")
        DownloadTaskStatus.CANCELLED -> "已取消"
    }

    /** 任务主状态行。排队时明确写出原因，运行中给百分比。 */
    fun headline(task: DownloadTask): String = when (task.status) {
        DownloadTaskStatus.QUEUED -> QUEUED_HINT
        DownloadTaskStatus.RUNNING ->
            if (task.totalBytes > 0L) statusLabel(task) + " " + percent(task) + "%" else statusLabel(task)
        DownloadTaskStatus.PAUSED ->
            if (task.interrupted) "已中断，可继续下载" else "已暂停，已保留下载的部分"
        DownloadTaskStatus.COMPLETED ->
            if (task.savedPaths.size > 1) "下载完成（" + task.savedPaths.size + " 个文件）" else "下载完成"
        DownloadTaskStatus.FAILED -> "失败 · " + (task.errorKind?.label ?: "未知错误")
        DownloadTaskStatus.CANCELLED -> "已取消"
    }

    /** 次行明细：文件序号、文件名、字节进度与速度（有才显示）。 */
    fun detail(task: DownloadTask): String? {
        val parts = ArrayList<String>(4)
        if (task.fileCount > 0 && task.fileIndex > 0) {
            parts.add("第 " + task.fileIndex + "/" + task.fileCount + " 个文件")
        }
        task.fileName.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        if (task.status == DownloadTaskStatus.RUNNING) {
            if (task.totalBytes > 0L) {
                parts.add(SizeFormat.text(task.doneBytes) + " / " + SizeFormat.text(task.totalBytes))
            } else if (task.doneBytes > 0L) {
                parts.add(SizeFormat.text(task.doneBytes))
            }
            if (task.speedBps > 0L) parts.add(SizeFormat.text(task.speedBps) + "/s")
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    data class ActionUi(val label: String, val enabled: Boolean)

    /**
     * 提交按钮文案与可点击性：同一任务排队 / 下载中时只显示状态；
     * 暂停 / 失败 / 取消后可再次提交（暂停由队列续传，失败与取消由队列重试）。
     */
    fun submitButton(task: DownloadTask?, idleLabel: String): ActionUi = when (task?.status) {
        DownloadTaskStatus.QUEUED -> ActionUi("已排队", false)
        DownloadTaskStatus.RUNNING -> ActionUi("下载中", false)
        DownloadTaskStatus.PAUSED -> ActionUi("继续下载", true)
        DownloadTaskStatus.FAILED, DownloadTaskStatus.CANCELLED -> ActionUi("重试", true)
        DownloadTaskStatus.COMPLETED -> ActionUi("已下载", false)
        null -> ActionUi(idleLabel, true)
    }

    /** 设置 → DLsite 已购列表的按钮：比提交按钮更短的文案。 */
    fun purchaseButton(task: DownloadTask?): ActionUi =
        if (task?.status == DownloadTaskStatus.PAUSED) ActionUi("继续", true) else submitButton(task, "下载")
}
