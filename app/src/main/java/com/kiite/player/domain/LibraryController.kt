package com.kiite.player.domain

import com.kiite.player.core.ArchiveEntry
import com.kiite.player.core.ChapterEntry
import com.kiite.player.core.ManualLinks
import com.kiite.player.core.ProjectEntry
import com.kiite.player.core.ProjectGrouper
import com.kiite.player.core.ScanCancelledException
import com.kiite.player.core.ScanProgress
import com.kiite.player.core.ScanResult
import com.kiite.player.core.TrackEntry
import com.kiite.player.data.AppLog
import com.kiite.player.data.AppSettings
import com.kiite.player.data.LibraryDataSource
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 批量移除里单个作品失败的原因（界面用来给部分失败报告）。 */
data class BatchDeleteFailure(val path: String, val name: String, val reason: String)

/**
 * 曲库：扫描、手动指定台本的覆盖层、各种按作品/章节取曲目的查询。
 *
 * 这三样是同一坨状态，必须一起搬：
 * - `rawScan` 是扫描的**原始结果**，永远不会被手动指定污染；
 * - `manualLinks` 是「这一集用这个台本文件」的覆盖层；
 * - 界面看到的 `scan` 永远是「原始结果 + 覆盖层」重算出来的那份。
 *
 * 所以清除手动指定时能正确回落到自动匹配的结果，而不是回落到「上一次重算后的结果」。
 *
 * 与其它块的边界：扫描完成后要不要恢复播放现场、要不要自动写标签，都由 [onScanReady] 回调交出去，
 * 曲库自己不碰播放器，也不碰标签。
 */
class LibraryController(
    private val repo: LibraryDataSource,
    private val scope: CoroutineScope,
    private val settings: () -> AppSettings,
    private val notify: (String) -> Unit,
    private val setBusy: (String, String?) -> Unit,
    /** 扫描成功后回调（恢复播放现场、按需自动写入标签）。 */
    private val onScanReady: (ScanResult) -> Unit,
) {
    private val _scan = MutableStateFlow<ScanResult?>(null)
    val scan: StateFlow<ScanResult?> = _scan.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _scanProgress = MutableStateFlow<ScanProgress?>(null)
    val scanProgress: StateFlow<ScanProgress?> = _scanProgress.asStateFlow()

    /** 上一次扫描失败的原因（取消不算失败）；成功后清空。界面据此给可见的失败报告与重试入口。 */
    private val _scanError = MutableStateFlow<String?>(null)
    val scanError: StateFlow<String?> = _scanError.asStateFlow()

    /** 上次扫描有、这次按原路径没见到的作品（路径变化/缺失的报告；只提示，不删任何数据）。 */
    private val _presence = MutableStateFlow<com.kiite.player.core.PresenceReport>(com.kiite.player.core.PresenceReport())
    val presence: StateFlow<com.kiite.player.core.PresenceReport> = _presence.asStateFlow()

    /** 用户主动删除文件的路径：下一次扫描不要把它们误报成「缺失」。 */
    private val expectedGone = java.util.Collections.synchronizedSet(HashSet<String>())

    private val _selectedProject = MutableStateFlow<String?>(null)
    val selectedProject: StateFlow<String?> = _selectedProject.asStateFlow()

    private val _manualLinks = MutableStateFlow<Map<String, String>>(emptyMap())
    val manualLinks: StateFlow<Map<String, String>> = _manualLinks.asStateFlow()

    /** 自动匹配的原始结果；手动指定始终在它之上重算，清除后能正确回落。 */
    private var rawScan: ScanResult? = null
    private var tracksByProject: Map<String, List<TrackEntry>> = emptyMap()

    private fun publishScan(result: ScanResult) {
        tracksByProject = result.tracks.groupBy { ProjectGrouper.projectRootOf(result.rootPath, it.folderPath) }
        _scan.value = result
    }

    /**
     * 已从曲库移除的作品目录。只从展示里过滤，磁盘文件仍在时也不会被重扫复活；
     * 设置里可以一键恢复。删除本地文件时不留这条记录（文件本身已经没了）。
     */
    private val _hidden = MutableStateFlow<Set<String>>(emptySet())
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    /** 匹配报告里被忽略（标记「无台本」）的曲目路径：只影响报告，不改曲库。 */
    private val _ignoredScriptTracks = MutableStateFlow<Set<String>>(emptySet())
    val ignoredScriptTracks: StateFlow<Set<String>> = _ignoredScriptTracks.asStateFlow()

    private var scanJob: Job? = null

    // ---------- 根目录 / 扫描 ----------

    /** 清空曲库（换根目录到空值时用）。 */
    fun clear() {
        _scan.value = null
        rawScan = null
        tracksByProject = emptyMap()
        _selectedProject.value = null
        _presence.value = com.kiite.player.core.PresenceReport()
        expectedGone.clear()
    }

    fun rescan() {
        val root = settings().rootPath?.let(::File) ?: return
        if (!root.isDirectory) {
            notify("根目录不存在或不可读")
            return
        }
        runScan(root)
    }

    private fun runScan(root: File) {
        scanJob?.cancel()
        scanJob = scope.launch {
            _scanning.value = true
            _scanProgress.value = null
            _scanError.value = null
            setBusy("scan", "正在扫描…")
            var lastEmit = 0L
            val onProgress: (ScanProgress) -> Unit = { p ->
                // 节流：最多 ~8 次/秒刷新进度文案
                val now = System.currentTimeMillis()
                if (now - lastEmit > 120) {
                    lastEmit = now
                    _scanProgress.value = p
                    setBusy("scan", "正在扫描… 已发现 ${p.tracks} 首音频")
                }
            }
            // 失败自动重试一次：SD 卡短暂挂载不稳 / IO 抖动很常见，
            // 用户手动点「重新扫描」和自动重试走同一条路；取消不重试
            var outcome = runCatching {
                repo.scan(root, isCancelled = { scanJob?.isActive == false }, onProgress = onProgress)
            }
            if (outcome.isFailure && scanJob?.isActive == true &&
                outcome.exceptionOrNull() !is ScanCancelledException &&
                outcome.exceptionOrNull() !is CancellationException
            ) {
                AppLog.log("扫描失败，自动重试一次：" + outcome.exceptionOrNull()?.message)
                outcome = runCatching {
                    repo.scan(root, isCancelled = { scanJob?.isActive == false }, onProgress = onProgress)
                }
            }
            _scanning.value = false
            _scanProgress.value = null
            setBusy("scan", null)
            outcome
                .onSuccess { result ->
                    _scanError.value = null
                    // 对比上一轮与本次扫描：报告缺失/疑似移动的作品（不修改任何数据）
                    val prev = rawScan
                    _presence.value = if (prev != null && prev.rootPath == result.rootPath) {
                        val before = prev.projects.map { com.kiite.player.core.ProjectRef(it.path, it.name, it.code) }
                        val after = result.projects.map { com.kiite.player.core.ProjectRef(it.path, it.name, it.code) }
                        val raw = com.kiite.player.core.LibraryPresence.compare(before, after)
                        val gone = expectedGone.toSet()
                        expectedGone.removeAll(gone)
                        com.kiite.player.core.PresenceReport(
                            missing = raw.missing.filterNot { it.path in gone },
                            moved = raw.moved.filterNot { it.previous.path in gone },
                        )
                    } else {
                        expectedGone.clear()
                        com.kiite.player.core.PresenceReport()
                    }
                    rawScan = result
                    val merged = withManualLinks(result, _manualLinks.value)
                    publishScan(merged)
                    AppLog.log(
                        "扫描完成：项目 " + merged.projectCount + "，音频 " + merged.trackCount +
                            "，已配台本 " + merged.withScriptCount + "，压缩包 " + merged.archiveCount,
                    )
                    // 扫描完成的提示改由 AppRoot 的「可操作状态条」承担（可点进匹配向导），不再弹一条会消失的 toast
                    onScanReady(merged)
                }
                .onFailure {
                    when (it) {
                        is ScanCancelledException, is CancellationException -> {
                            _scanError.value = null
                            notify("扫描已取消，已有曲库保持不变")
                        }
                        else -> {
                            val message = it.message?.takeIf { m -> m.isNotBlank() } ?: "未知错误"
                            _scanError.value = message
                            AppLog.log("扫描失败：" + message)
                            notify("扫描失败：$message")
                        }
                    }
                }
        }
    }

    /** 取消进行中的扫描：已扫描到的部分丢弃，原有曲库保持不变。 */
    fun cancelScan() {
        scanJob?.cancel()
    }

    fun selectProject(path: String?) {
        _selectedProject.value = path
    }

    // ---------- 手动指定台本 ----------

    fun loadManualLinks() {
        scope.launch { _manualLinks.value = repo.loadManualLinks() }
    }

    fun loadHiddenProjects() {
        scope.launch {
            _hidden.value = repo.loadHiddenProjects()
            reapply()
        }
    }

    fun loadIgnoredScriptTracks() {
        scope.launch { _ignoredScriptTracks.value = repo.loadIgnoredScriptTracks() }
    }

    /** 标记 / 取消「这首无台本」：只写忽略清单，不修改音频与台本文件。 */
    fun setIgnoredScriptTrack(trackPath: String, ignored: Boolean) {
        scope.launch {
            val next = if (ignored) _ignoredScriptTracks.value + trackPath else _ignoredScriptTracks.value - trackPath
            repo.saveIgnoredScriptTracks(next)
            _ignoredScriptTracks.value = next
        }
    }

    /**
     * 从曲库移除一部作品。[deleteFiles] 为 true 时连本地目录一起删（不可恢复）；
     * 为 false 只加隐藏标记，文件还在，设置里能恢复。
     *
     * 只允许删曲库根目录下的一级/多级作品目录：根目录本身、根目录之外的路径一律拒绝，
     * 免得一次误点把整个音乐库抹掉。
     */
    fun deleteProject(path: String, deleteFiles: Boolean, onDone: (Boolean) -> Unit = {}) {
        scope.launch {
            val root = settings().rootPath?.let { runCatching { File(it).canonicalFile }.getOrNull() }
            val target = runCatching { File(path).canonicalFile }.getOrNull()
            if (root == null || target == null || !target.isDirectory ||
                target == root || !target.path.startsWith(root.path + File.separator)
            ) {
                notify("只能移除曲库目录内的作品文件夹")
                onDone(false)
                return@launch
            }
            if (deleteFiles) {
                // 同上（见 deleteProjects）：仓库层已经切了 IO，这里不再重复切
                val deleted = repo.deleteProjectFiles(target.path)
                if (!deleted) {
                    notify("删除失败：文件可能被占用或没有写入权限")
                    onDone(false)
                    return@launch
                }
                expectedGone.add(target.path)
                if (target.path in _hidden.value) {
                    repo.saveHiddenProjects(_hidden.value - target.path)
                    _hidden.value = _hidden.value - target.path
                }
            } else {
                val next = _hidden.value + target.path
                repo.saveHiddenProjects(next)
                _hidden.value = next
            }
            refreshRemoved(deleteFiles)
            if (_selectedProject.value == target.path) _selectedProject.value = null
            notify(
                if (deleteFiles) "已删除作品和本地文件，正在刷新曲库"
                else "已从曲库移除，本地文件保留（设置里可恢复）",
            )
            onDone(true)
        }
    }

    /**
     * 批量移除作品。逐条的判定与 [deleteProject] 完全一致（同一套根目录边界校验），
     * 区别只在收尾：**只重算一次曲库、只弹一条提示**。
     *
     * 逐个调用 [deleteProject] 会把全库重算 N 遍 —— 几十部作品时每删一个就重建一次
     * 索引与会话，批量删除会变成「点一下卡十秒」。所以这里自己攒 `hidden`，
     * 最后统一落盘 + reapply。
     */
    fun deleteProjects(
        paths: Collection<String>,
        deleteFiles: Boolean,
        onDone: (Set<String>) -> Unit = {},
        onFailed: (List<BatchDeleteFailure>) -> Unit = {},
    ) {
        scope.launch {
            val root = settings().rootPath?.let { runCatching { File(it).canonicalFile }.getOrNull() }
            val removed = LinkedHashSet<String>()
            val failures = ArrayList<BatchDeleteFailure>()
            var hidden = _hidden.value
            for (raw in paths) {
                val target = runCatching { File(raw).canonicalFile }.getOrNull()
                if (root == null || target == null || !target.isDirectory || target == root ||
                    !target.path.startsWith(root.path + File.separator)
                ) {
                    failures.add(BatchDeleteFailure(raw, File(raw).name.ifBlank { raw }, "不在曲库目录内或不是作品目录"))
                    continue
                }
                if (deleteFiles) {
                    // 不要再包一层 withContext(Dispatchers.IO)：仓库层的
                    // deleteProjectFiles 自己就切了 IO（LibraryRepository 里那层），
                    // 这里再切一次等于多一跳，而且这一跳会让单测的虚拟时间推不动它
                    // —— LibraryDeleteTest 因此在 CI（Linux release 变体）上偶发失败过。
                    if (!repo.deleteProjectFiles(target.path)) {
                        failures.add(BatchDeleteFailure(target.path, target.name, "删除文件失败（文件可能被占用或没有写入权限）"))
                        continue
                    }
                    expectedGone.add(target.path)
                    // 文件都没了，隐藏标记留着没有意义（重扫也不会再出现）
                    hidden = hidden - target.path
                } else {
                    hidden = hidden + target.path
                }
                removed += target.path
            }
            if (removed.isEmpty()) {
                onFailed(failures)
                notify(
                    if (failures.isNotEmpty()) "没有可移除的作品（" + failures.size + " 部未处理）"
                    else "没有选中可移除的作品",
                )
                onDone(emptySet())
                return@launch
            }
            if (hidden != _hidden.value) {
                repo.saveHiddenProjects(hidden)
                _hidden.value = hidden
            }
            refreshRemoved(deleteFiles)
            if (_selectedProject.value in removed) _selectedProject.value = null
            onFailed(failures)
            val tail = if (failures.isNotEmpty()) "（" + failures.size + " 部失败）" else ""
            notify(
                if (deleteFiles) {
                    "已删除 " + removed.size + " 部作品和本地文件" + tail
                } else {
                    "已从曲库移除 " + removed.size + " 部，本地文件保留（设置里可恢复）" + tail
                },
            )
            onDone(removed)
        }
    }

    /**
     * 批量放回曲库（只移出索引的批量删除可一键撤销）。
     * 只改一次隐藏集合、只重算一次曲库。
     */
    fun restoreProjects(paths: Collection<String>) {
        if (paths.isEmpty()) return
        scope.launch {
            val next = _hidden.value - paths.toSet()
            if (next == _hidden.value) return@launch
            repo.saveHiddenProjects(next)
            _hidden.value = next
            reapply()
            notify("已恢复 " + paths.size + " 部作品到曲库")
        }
    }

    /** 把「只移除索引」的作品放回曲库。 */
    fun restoreProject(path: String) {
        scope.launch {
            val next = _hidden.value - path
            repo.saveHiddenProjects(next)
            _hidden.value = next
            reapply()
            notify("已恢复到曲库")
        }
    }

    /**
     * 指定「这一集用这个台本文件」，并立刻重算曲库快照。
     *
     * [onApplied] 在快照重算**之后**回调：曲目对象是重算时新建的，
     * 调用方要拿新对象（它带着台本附件）而不是旧的。
     */
    fun setManualLink(trackPath: String, scriptPath: String, onApplied: () -> Unit = {}) {
        scope.launch {
            repo.saveManualLink(trackPath, scriptPath)
            _manualLinks.value = _manualLinks.value + (trackPath to scriptPath)
            reapply()
            onApplied()
        }
    }

    /**
     * 一次写入多条手动指定（匹配向导的「本作品剩余音频套用同规则」）。
     * 顺序落盘后只重算一次曲库，避免逐条 reapply 产生 N 次全库重建。
     */
    fun setManualLinks(links: Map<String, String>, onApplied: () -> Unit = {}) {
        if (links.isEmpty()) return
        scope.launch {
            links.forEach { (trackPath, scriptPath) -> repo.saveManualLink(trackPath, scriptPath) }
            _manualLinks.value = _manualLinks.value + links
            reapply()
            onApplied()
        }
    }

    /** 取消手动指定，回落到自动匹配的结果。 */
    fun clearManualLink(trackPath: String, onApplied: () -> Unit = {}) {
        scope.launch {
            repo.clearManualLink(trackPath)
            _manualLinks.value = _manualLinks.value - trackPath
            reapply()
            onApplied()
        }
    }

    /**
     * B3：ViewModel 已把重新定位后的手动指定落盘，这里只刷新内存 + 重算曲库快照。
     * 不再次写盘（避免覆盖调用方刚写好的内容 / 重复备份）。
     */
    fun onManualLinksReplaced(links: Map<String, String>) {
        _manualLinks.value = links
        reapply()
    }

    private fun withManualLinks(scan: ScanResult, links: Map<String, String>): ScanResult {
        val hidden = _hidden.value + expectedGone
        fun hiddenFolder(folderPath: String): Boolean {
            val root = ProjectGrouper.projectRootOf(scan.rootPath, folderPath)
            return hidden.any { root == it || root.startsWith(it + File.separator) }
        }
        // 先过滤曲目/压缩包，再按剩下的重新分组，项目数、集数才不会算进已移除的作品。
        val tracks = ManualLinks.apply(scan.tracks, links).filterNot { hiddenFolder(it.folderPath) }
        val archives = scan.archives.filterNot { hiddenFolder(it.folderPath) }
        // 重算头图时优先复用上轮结果：改一条手动台本/隐藏一部作品不该把每个作品目录都重新扫一遍。
        val knownCovers = scan.projects.associate { it.path to it.coverPath }
        return scan.copy(
            tracks = tracks,
            archives = archives,
            projects = ProjectGrouper.group(scan.rootPath, tracks, archives) { path ->
                knownCovers[path]
            },
        )
    }

    private fun refreshRemoved(deleteFiles: Boolean) {
        reapply()
        if (deleteFiles) rescan()
    }

    private fun reapply() {
        val raw = rawScan ?: return
        publishScan(withManualLinks(raw, _manualLinks.value))
    }

    // ---------- 查询 ----------

    fun trackOf(path: String): TrackEntry? = _scan.value?.tracks?.firstOrNull { it.path == path }

    fun projectOf(path: String): ProjectEntry? = _scan.value?.projects?.firstOrNull { it.path == path }

    fun tracksOf(folderPath: String?): List<TrackEntry> {
        val tracks = _scan.value?.tracks ?: return emptyList()
        return if (folderPath == null) tracks else tracks.filter { it.folderPath == folderPath }
    }

    fun tracksOfProject(projectPath: String): List<TrackEntry> = tracksByProject[projectPath].orEmpty()

    /** 某个总项目里未解压的压缩包。 */
    fun archivesOfProject(projectPath: String): List<ArchiveEntry> {
        val scan = _scan.value ?: return emptyList()
        return scan.archives.filter {
            ProjectGrouper.projectRootOf(scan.rootPath, it.folderPath) == projectPath
        }
    }

    /** 项目内的章节分组：章节 → 该章节的曲目。 */
    fun chaptersOf(project: ProjectEntry): List<Pair<ChapterEntry, List<TrackEntry>>> {
        val all = tracksOfProject(project.path)
        return project.chapters
            .map { ch -> ch to all.filter { it.folderPath == ch.path } }
            .filter { it.second.isNotEmpty() }
    }

    /** 解压 zip 并重新扫描。 */
    fun extractArchive(archivePath: String) {
        scope.launch {
            setBusy("extract", "正在解压…")
            val outcome = runCatching { repo.extractZip(archivePath) }
            setBusy("extract", null)
            outcome
                .onSuccess { n ->
                    notify("已解压 " + n + " 个文件，正在重新扫描…")
                    rescan()
                }
                .onFailure { notify("解压失败：" + it.message) }
        }
    }

    /** 曲库文件数（根目录下），用于「统计」类提示。 */
    fun countAudio(dir: File) = scope.launch {
        val n = repo.countAudioFiles(dir)
        notify("该文件夹及其子目录共有 $n 首音频")
    }

    /**
     * 曲库里是否还有这一集。
     * 扫描还没完成（曲目表为空）时一律当作「有」，否则会把整张历史列表误标成失效。
     */
    fun isTrackAvailable(path: String): Boolean {
        val scan = _scan.value ?: return true
        if (scan.tracks.isEmpty()) return true
        return scan.tracks.any { it.path == path }
    }

    /**
     * 批量判断哪些路径已经不在曲库里。
     *
     * 列表里逐行调 [isTrackAvailable] 是 O(记录数 × 曲目数)，两千首曲库下每行都要扫一遍；
     * 这里一次建集合，整张历史只扫一遍。
     */
    fun unavailablePaths(paths: Collection<String>): Set<String> {
        val scan = _scan.value ?: return emptySet()
        if (scan.tracks.isEmpty()) return emptySet()
        val known = scan.tracks.mapTo(HashSet(scan.tracks.size)) { it.path }
        return paths.filterNotTo(HashSet()) { it in known }
    }
}
