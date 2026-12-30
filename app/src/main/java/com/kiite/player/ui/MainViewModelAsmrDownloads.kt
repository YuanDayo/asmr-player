package com.kiite.player.ui

import com.kiite.player.core.AsmrOneTreeNode
import com.kiite.player.core.AsmrOneWork
import com.kiite.player.core.DownloadJobSpec
import com.kiite.player.core.DownloadTaskKind
import com.kiite.player.core.DownloadTaskStatus
import com.kiite.player.domain.AsmrOneController
import kotlinx.coroutines.flow.StateFlow

// asmr.one 原生下载转发（E1d：从 MainViewModel 拆出，调用签名不变，仍由 ui 层通过 MainViewModel 调用）。
//
// 网页里的下载按钮是 JS blob 流，WebView 拦不到；直接走它的公开 API
// （guest 登录 → /api/tree 列文件 → /api/media 逐个下），见 [AsmrOneController]。

/** 当前 asmr.one 下载状态（null = 空闲）；下载本身跑在应用级作用域，切页面/后台都不会断。 */
val MainViewModel.asmrDownload: StateFlow<AsmrOneController.DownloadState?>
    get() = asmrBox.state

/** 拉作品文件树（文件选择页用）。 */
suspend fun MainViewModel.fetchAsmrTree(work: AsmrOneWork): Result<AsmrOneTreeNode> =
    runCatching { asmrBox.fetchTree(work.id) }

/** 已探测到的文件体积（source → 字节），下载前估算容量用。 */
val MainViewModel.asmrSizes: StateFlow<Map<String, Long>>
    get() = asmrBox.sizes

/** 探测勾选文件的体积；已探测过的直接命中缓存，不会重复发请求。 */
suspend fun MainViewModel.probeAsmrSizes(workId: Long, sources: List<String>) {
    runCatching { asmrBox.probeSizes(workId, sources) }
}

/** 曲库根目录剩余可用空间（拿不到目录或异常时为 null，界面就不显示剩余空间）。 */
fun MainViewModel.asmrFreeBytes(): Long? {
    val root = settings.value.rootPath?.takeIf { it.isNotBlank() } ?: return null
    return runCatching { java.io.File(root).usableSpace }.getOrNull()?.takeIf { it > 0 }
}

internal fun MainViewModel.asmrTaskKey(work: AsmrOneWork, files: List<AsmrOneTreeNode>? = null, rootName: String? = null): String {
    val selection = files?.map { it.hash ?: it.source?.substringBefore('?') ?: it.title.orEmpty() }?.sorted()
    val location = settings.value.rootPath
    return "asmrone:${work.id}:" + java.util.UUID.nameUUIDFromBytes("$location|$rootName|$selection".toByteArray())
}

fun MainViewModel.downloadAsmrOne(
    work: AsmrOneWork,
    files: List<AsmrOneTreeNode>? = null,
    rootName: String? = null,
) {
    if (restrictedMode.value) {
        say("受限模式：未授予「所有文件访问」，下载落盘需要授权；在线浏览、收藏与账号仍可用")
        return
    }
    val title = work.title ?: work.sourceId ?: ("#" + work.id)
    val result = downloadBoard.submit(
        kind = DownloadTaskKind.ASMRONE,
        title = "asmr.one · " + title,
        dedupeKey = asmrTaskKey(work, files, rootName),
        spec = DownloadJobSpec.AsmrOne(work = work, files = files, rootName = rootName),
    )
    offerDownload(result)
}

fun MainViewModel.cancelAsmrDownload() {
    // 老页面上的「取消」：如果正在跑 asmr 任务，走任务队列取消；否则直接叫停下载器
    val active = activeAsmrTaskId
    if (active != null) cancelDownloadTask(active) else asmrBox.cancel()
}

fun MainViewModel.pauseAsmrDownload() {
    val active = activeAsmrTaskId
    if (active != null) pauseDownloadTask(active) else asmrBox.pause()
}

fun MainViewModel.clearAsmrDownload() = asmrBox.clear()
