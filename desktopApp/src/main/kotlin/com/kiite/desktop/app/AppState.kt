package com.kiite.desktop.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kiite.desktop.bootstrap.AppServices
import com.kiite.desktop.data.HistoryItem
import com.kiite.desktop.data.LibraryQuery
import com.kiite.desktop.data.SmartCollection
import com.kiite.desktop.data.TrackSummary
import com.kiite.desktop.data.WorkSummary
import com.kiite.desktop.library.RootHealth
import com.kiite.desktop.library.RootStatusSnapshot
import com.kiite.desktop.organize.BatchOperation
import com.kiite.desktop.organize.BatchPreview
import com.kiite.desktop.organize.BatchResult
import com.kiite.desktop.organize.RecycleDeletePreview
import com.kiite.desktop.organize.RecycleDeleteResult
import com.kiite.desktop.platform.WinRecycleBinExecutor
import com.kiite.desktop.playback.PlayerSnapshot
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

enum class NavDestination { HOME, LIBRARY, PLAYER, SETTINGS }

data class WorkFilterState(
    val search: String = "",
    val tag: String? = null,
    val minRating: Int? = null,
    val hasCode: Boolean? = null,
    val hasScript: Boolean? = null,
    val format: String? = null,
    val showHidden: Boolean = false,
    val showRemoved: Boolean = false,
    val sortBy: LibraryQuery.SortOrder = LibraryQuery.SortOrder.NATURAL,
    val activeCollectionId: String? = null,
)

/**
 * Compose 桌面状态与用例编排。所有阻塞 IO（扫描、备份、恢复、播放打开）均放到后台线程执行。
 * 状态中只持有 ID、相对路径与展示元数据。
 */
class AppState(val services: AppServices, private val scope: CoroutineScope) {
    var nav by mutableStateOf(NavDestination.HOME)
    var works by mutableStateOf<List<WorkSummary>>(emptyList())
    var recentWorks by mutableStateOf<List<WorkSummary>>(emptyList())
    var history by mutableStateOf<List<HistoryItem>>(emptyList())
    var allTags by mutableStateOf<List<String>>(emptyList())
    var allFormats by mutableStateOf<List<String>>(emptyList())
    var smartCollections by mutableStateOf<List<SmartCollection>>(emptyList())
    var rootStatus by mutableStateOf(services.library.activeRootStatus())

    var filter by mutableStateOf(WorkFilterState())
    var gridView by mutableStateOf(services.settings.current.gridView)
    var selectedWorkId by mutableStateOf<String?>(null)
    var detailTracks by mutableStateOf<List<TrackSummary>>(emptyList())
    var detailWork by mutableStateOf<WorkSummary?>(null)

    var isScanning by mutableStateOf(false)
    var scanStatusText by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    private val cancelScanFlag = AtomicBoolean(false)

    var selectionMode by mutableStateOf(false)
    var selectedIds by mutableStateOf<Set<String>>(emptySet())
    var batchPreview by mutableStateOf<BatchPreview?>(null)
    var pendingBatchOp by mutableStateOf<BatchOperation?>(null)
    var batchResult by mutableStateOf<BatchResult?>(null)

    var recyclePreview by mutableStateOf<RecycleDeletePreview?>(null)
    var recycleExtraChecked by mutableStateOf(false)
    var pendingRootPath by mutableStateOf<String?>(null) // 仅来自文件选择/拖入的待确认目录，不在 UI 展示完整路径
    var pendingRootIsRebind by mutableStateOf(false)

    var smartDialogOpen by mutableStateOf(false)
    var metadataEditWork by mutableStateOf<WorkSummary?>(null)
    var restorePreview by mutableStateOf<com.kiite.desktop.data.BackupPreview?>(null)

    /** 播放页视频窗格在窗口根坐标系中的像素矩形（由 VideoPanePlaceholder 上报，VideoHostOverlay 常驻画布据此定位）。 */
    var videoPaneBounds by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var restoreFile by mutableStateOf<File?>(null)
    var backupBusy by mutableStateOf(false)
    var restoreNotice by mutableStateOf<String?>(null)
    var logsPreviewText by mutableStateOf<String?>(null)
    var closeToTrayPrompt by mutableStateOf(false)

    val playerState = mutableStateOf(services.player.snapshot())

    fun refreshAll() {
        rootStatus = services.library.activeRootStatus()
        works = services.library.listWorks(toQuery(filter))
        recentWorks = services.library.listWorks(LibraryQuery(sortBy = LibraryQuery.SortOrder.RECENT_ADDED)).take(12)
        history = services.library.recentHistory(12)
        allTags = services.library.allTags()
        allFormats = services.library.allFormats()
        smartCollections = services.organizer.listSmartCollections()
        selectedWorkId?.let { loadDetail(it, navigate = false) }
    }

    private fun toQuery(f: WorkFilterState) = LibraryQuery(
        search = f.search,
        tag = f.tag,
        minRating = f.minRating,
        hasCode = f.hasCode,
        hasScript = f.hasScript,
        format = f.format,
        showHidden = f.showHidden,
        showRemoved = f.showRemoved,
        sortBy = f.sortBy,
    )

    fun applyFilter(next: WorkFilterState) {
        filter = next
        scope.launch(Dispatchers.IO) {
            val list = if (next.activeCollectionId != null) {
                services.organizer.querySmartCollection(next.activeCollectionId)
            } else {
                services.library.listWorks(toQuery(next))
            }
            works = list
        }
    }

    fun loadDetail(instanceId: String, navigate: Boolean = true) {
        scope.launch(Dispatchers.IO) {
            val w = services.library.getWork(instanceId)
            val tracks = services.library.listTracks(instanceId)
            detailWork = w
            detailTracks = tracks
            selectedWorkId = instanceId
            if (navigate) nav = NavDestination.LIBRARY
        }
    }

    fun clearDetail() {
        detailWork = null
        detailTracks = emptyList()
        selectedWorkId = null
    }

    fun refreshPlayerSnapshot(): PlayerSnapshot {
        val s = services.player.snapshot()
        playerState.value = s
        return s
    }

    fun playTracks(trackIds: List<String>, startIndex: Int = 0, openPlayerPage: Boolean = true) {
        if (trackIds.isEmpty()) {
            showNotice("该作品暂无可播放曲目")
            return
        }
        scope.launch(Dispatchers.IO) {
            val r = services.player.playQueue(trackIds, startIndex)
            if (r.isFailure) showNotice(r.exceptionOrNull()?.message ?: "播放失败")
            refreshPlayerSnapshot()
            if (r.isSuccess && openPlayerPage) nav = NavDestination.PLAYER
        }
    }

    fun playHistoryTrack(trackId: String) {
        val resume = services.player.savedResumeFor(trackId)
        scope.launch(Dispatchers.IO) {
            val r = services.player.playQueue(listOf(trackId), 0, resume)
            if (r.isFailure) showNotice(r.exceptionOrNull()?.message ?: "播放失败")
            refreshPlayerSnapshot()
            if (r.isSuccess) nav = NavDestination.PLAYER
        }
    }

    fun requestChooseRoot(isRebind: Boolean) {
        val chosen = FileDialogs.pickDirectory(services.rootAbsForDialog())
        if (chosen != null) {
            pendingRootIsRebind = isRebind
            pendingRootPath = chosen.absolutePath
        }
    }

    fun requestDropFolder(dir: File) {
        if (!dir.isDirectory) {
            showNotice("请拖入已解压的作品或曲库文件夹")
            return
        }
        pendingRootIsRebind = false
        pendingRootPath = dir.absolutePath
    }

    fun confirmPendingRoot() {
        val path = pendingRootPath ?: return
        val isRebind = pendingRootIsRebind
        pendingRootPath = null
        scope.launch(Dispatchers.IO) {
            runCatching {
                if (isRebind) services.library.rebindRoot(path) else services.library.registerRoot(path)
            }.onSuccess {
                clearDetail()
                refreshAll()
                showNotice(if (isRebind) "已重新绑定曲库根目录，正在刷新索引" else "已登记曲库根目录，开始扫描")
                startScan(fullRescan = false)
            }.onFailure {
                showNotice(it.message ?: "曲库根目录登记失败")
            }
        }
    }

    fun confirmVolumeDrift() {
        scope.launch(Dispatchers.IO) {
            runCatching { services.library.confirmVolumeDrift() }
                .onSuccess { showNotice("已确认当前磁盘卷为曲库根"); refreshAll() }
                .onFailure { showNotice(it.message ?: "卷标识确认失败") }
        }
    }

    fun startScan(fullRescan: Boolean) {
        if (isScanning) return
        isScanning = true
        cancelScanFlag.set(false)
        scanStatusText = "正在扫描曲库…"
        scope.launch(Dispatchers.IO) {
            try {
                val out = services.library.scan(fullRescan, isCancelled = { cancelScanFlag.get() })
                scanStatusText = out.message.ifBlank { if (out.cancelled) "扫描已取消" else "扫描完成" }
                showNotice(scanStatusText ?: "扫描完成")
            } catch (t: Throwable) {
                scanStatusText = "扫描失败：${t.message}"
                showNotice(scanStatusText)
            } finally {
                isScanning = false
                refreshAll()
            }
        }
    }

    fun cancelScan() {
        cancelScanFlag.set(true)
        scanStatusText = "正在取消扫描…"
    }

    // ── 批量白名单 ─────────────────────────────────────────────────────────

    fun previewBatch(op: BatchOperation) {
        if (selectedIds.isEmpty()) return
        batchPreview = services.organizer.previewBatch(selectedIds.toList(), op)
        pendingBatchOp = op
        batchResult = null
    }

    fun executePreviewedBatch() {
        val p = batchPreview ?: return
        val op = pendingBatchOp ?: return
        scope.launch(Dispatchers.IO) {
            val res = services.organizer.executeBatch(p.previewToken, op)
            batchResult = res.getOrElse { null }
            batchPreview = null
            pendingBatchOp = null
            if (batchResult == null) showNotice(res.exceptionOrNull()?.message ?: "批量操作失败")
            selectedIds = emptySet()
            selectionMode = false
            refreshAll()
        }
    }

    fun clearBatch() {
        batchPreview = null
        pendingBatchOp = null
        batchResult = null
    }

    // ── 单作品回收站删除 ───────────────────────────────────────────────────

    fun requestRecycleDelete(instanceId: String) {
        scope.launch(Dispatchers.IO) {
            val p = services.organizer.previewDeleteToRecycleBin(instanceId)
            recycleExtraChecked = false
            recyclePreview = p
        }
    }

    fun confirmRecycleDelete(onDeleted: () -> Unit = {}) {
        val p = recyclePreview ?: return
        scope.launch(Dispatchers.IO) {
            val res: RecycleDeleteResult = services.organizer.executeRecycleDelete(
                p,
                extraConfirmed = recycleExtraChecked,
                recycleBin = WinRecycleBinExecutor(),
            )
            recyclePreview = null
            recycleExtraChecked = false
            showNotice(res.message)
            if (res.success) {
                onDeleted()
                clearDetail()
            }
            refreshAll()
        }
    }

    fun exportBackupTo(target: File) {
        if (backupBusy) return
        backupBusy = true
        scope.launch(Dispatchers.IO) {
            runCatching { services.backup.exportBackup(target) }
                .onSuccess { showNotice("备份已导出（未加密，包含本机路径映射，请妥善保管）") }
                .onFailure { showNotice("备份导出失败：${it.message}") }
            backupBusy = false
        }
    }

    fun previewBackupFrom(source: File) {
        if (backupBusy) return
        backupBusy = true
        scope.launch(Dispatchers.IO) {
            runCatching { services.backup.preview(source) }
                .onSuccess {
                    restorePreview = it
                    restoreFile = source
                }
                .onFailure { showNotice("备份校验未通过：${it.message}") }
            backupBusy = false
        }
    }

    fun confirmRestore() {
        val preview = restorePreview ?: return
        scope.launch(Dispatchers.IO) {
            backupBusy = true
            val outcome = services.backup.restoreByToken(preview.token)
            restorePreview = null
            restoreFile = null
            restoreNotice = outcome.message + (if (outcome.requiresRootRebind) " 请重新指定曲库根目录。" else "")
            showNotice(restoreNotice)
            refreshAll()
            backupBusy = false
        }
    }

    fun showNotice(text: String?) {
        notice = text
    }

    fun consumeNotice() {
        notice = null
    }
}

fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** AWT 原生目录/文件对话框封装：返回本机 File 后立刻转成 ID/相对路径回调给业务层。 */
object FileDialogs {
    private fun initDirectory(initialAbs: String?): String? = initialAbs

    fun pickDirectory(initialAbs: String? = null): File? {
        val chooser = javax.swing.JFileChooser(initDirectory(initialAbs)).apply {
            fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY
            dialogTitle = "选择曲库文件夹"
        }
        return if (chooser.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }

    fun pickFile(title: String, extensions: List<String>? = null, initialAbs: String? = null): File? {
        val chooser = javax.swing.JFileChooser(initDirectory(initialAbs)).apply {
            dialogTitle = title
            fileSelectionMode = javax.swing.JFileChooser.FILES_ONLY
            if (!extensions.isNullOrEmpty()) {
                fileFilter = javax.swing.filechooser.FileNameExtensionFilter(title, *extensions.toTypedArray())
            }
        }
        return if (chooser.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }

    fun saveFile(title: String, suggestedName: String, defaultExt: String): File? {
        val chooser = javax.swing.JFileChooser().apply {
            dialogTitle = title
            selectedFile = File(suggestedName)
        }
        if (chooser.showSaveDialog(null) != javax.swing.JFileChooser.APPROVE_OPTION) return null
        var f = chooser.selectedFile
        if (f.extension.isBlank() && defaultExt.isNotBlank()) f = File(f.parentFile, f.name + "." + defaultExt)
        return f
    }
}

val RootStatusSnapshot.isOfflineLike: Boolean get() = health == RootHealth.OFFLINE || health == RootHealth.VOLUME_MISMATCH
