package com.kiite.desktop.library

import com.kiite.desktop.data.Database
import com.kiite.desktop.data.IdentityIds
import com.kiite.desktop.data.LibraryQuery
import com.kiite.desktop.data.PathMappingStore
import com.kiite.desktop.data.RecordMappers
import com.kiite.desktop.data.ResultSetRow
import com.kiite.desktop.data.RootRecord
import com.kiite.desktop.data.SettingsStore
import com.kiite.desktop.data.TrackSummary
import com.kiite.desktop.data.WorkSummary
import com.kiite.desktop.platform.AppLogger
import com.kiite.desktop.platform.VolumeInfo
import com.kiite.desktop.platform.VolumeProbe
import com.kiite.desktop.platform.WinPath
import com.kiite.player.core.ChapterEntry
import com.kiite.player.core.FileAnchors
import com.kiite.player.core.LibraryScanner
import com.kiite.player.core.ManualLinks
import com.kiite.player.core.NaturalOrder
import com.kiite.player.core.ProjectEntry
import com.kiite.player.core.ProjectGrouper
import com.kiite.player.core.ScanCancelledException
import com.kiite.player.core.ScanProgress
import com.kiite.player.core.ScanResult
import com.kiite.player.core.ScanSnapshotItem
import com.kiite.player.core.ScriptAttachment
import com.kiite.player.core.ScriptFormat
import com.kiite.player.core.ScriptRef
import com.kiite.player.core.TrackEntry
import java.io.File
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

enum class RootHealth { ONLINE, OFFLINE, VOLUME_MISMATCH, UNREGISTERED }

data class RootStatusSnapshot(
    val rootId: String?,
    val displayName: String?,
    val health: RootHealth,
    val message: String?,
)

data class ScanOutcome(
    val started: Boolean,
    val completed: Boolean,
    val cancelled: Boolean = false,
    val offlineSkipped: Boolean = false,
    val message: String = "",
    val workCount: Int = 0,
    val trackCount: Int = 0,
    val missingCount: Int = 0,
    val conflictCount: Int = 0,
    val reusedPrevious: Boolean = false,
    val elapsedMs: Long = 0L,
)

interface CoreScanner {
    fun scan(
        root: File,
        isCancelled: () -> Boolean = { false },
        onProgress: ((ScanProgress) -> Unit)? = null,
        previous: ScanResult? = null,
    ): ScanResult
}

class DefaultCoreScanner : CoreScanner {
    private val delegate = LibraryScanner()

    /**
     * `core.LibraryScanner` 面向多平台保持纯 JVM，目录枚举使用 `File.listFiles()`，在 Windows 上会跟随 junction/符号链接。
     * 桌面适配边界在此剔除任何路径链含重解析点或真实路径逃逸出根目录的曲目/台本/封面/快照，
     * 防止根内 junction 指向根外目录导致越界索引。未发生剔除时原样返回，保留增量复用的 tracks 引用相等快路径。
     */
    override fun scan(
        root: File,
        isCancelled: () -> Boolean,
        onProgress: ((ScanProgress) -> Unit)?,
        previous: ScanResult?,
    ): ScanResult {
        val raw = delegate.scan(root, isCancelled, onProgress, previous)
        val rootAbs = WinPath.normalizeWin32(root.absolutePath)
        val dirSafeCache = HashMap<String, Boolean>()

        fun safePath(absPath: String): Boolean {
            val rel = runCatching { WinPath.relativeTo(rootAbs, WinPath.normalizeWin32(absPath)) }.getOrNull() ?: return false
            if (rel.isEmpty()) return true
            val segs = rel.split('/')
            val sb = StringBuilder(rootAbs.length + rel.length + 2).append(rootAbs)
            for (i in 0 until segs.size - 1) {
                sb.append('\\').append(segs[i])
                val dirAbs = sb.toString()
                val dirOk = dirSafeCache[dirAbs] ?: WinPath.isSafelyInsideRoot(rootAbs, dirAbs).also { dirSafeCache[dirAbs] = it }
                if (!dirOk) return false
            }
            return runCatching { !WinPath.hasReparseInChain(rootAbs, rel) }.getOrDefault(false)
        }

        val safeTracks = ArrayList<TrackEntry>(raw.tracks.size)
        for (t in raw.tracks) {
            if (!safePath(t.path)) continue
            val safeAlts = t.altPaths.filter { safePath(it) }
            val safeScripts = t.scripts.filter { safePath(it.scriptPath) }
            safeTracks.add(
                if (safeAlts.size == t.altPaths.size && safeScripts.size == t.scripts.size) t
                else t.copy(altPaths = safeAlts, scripts = safeScripts)
            )
        }
        val safeArchives = raw.archives.filter { safePath(it.path) }
        val safeOrphans = raw.orphanScripts.filter { safePath(it.path) }
        val safeSnapshot = raw.snapshot.filter { safePath(it.path) }
        val keptFolders = safeTracks.map { WinPath.caseFoldKey(it.folderPath) }.toSet()
        val safeFolders = raw.folders.filter { WinPath.caseFoldKey(it.path) in keptFolders && safePath(it.path) }
        val keptProjects = safeTracks.map { WinPath.caseFoldKey(ProjectGrouper.projectRootOf(rootAbs, it.folderPath)) }.toSet()
        val safeProjects = raw.projects.mapNotNull { p ->
            val cover = p.coverPath
            when {
                WinPath.caseFoldKey(p.path) !in keptProjects || !safePath(p.path) -> null
                cover != null && !safePath(cover) -> p.copy(coverPath = null)
                else -> p
            }
        }

        val unchanged = safeTracks.indices.all { i -> safeTracks[i] === raw.tracks[i] } &&
            safeTracks.size == raw.tracks.size &&
            safeArchives.size == raw.archives.size &&
            safeOrphans.size == raw.orphanScripts.size &&
            safeSnapshot.size == raw.snapshot.size &&
            safeFolders.size == raw.folders.size &&
            safeProjects.size == raw.projects.size
        if (unchanged) return raw

        return raw.copy(
            folders = safeFolders,
            tracks = safeTracks,
            projects = safeProjects,
            orphanScripts = safeOrphans,
            archives = safeArchives,
            snapshot = safeSnapshot,
        )
    }
}

/**
 * 曲库扫描、索引、ID↔路径防腐与根离线保护。
 *
 * 铁律：
 * - `core` 的 `LibraryScanner` / `ManualLinks` 拿到的 `path` 只来自本类临时规范化路径，返回后立即转 `TrackId`/`ScriptId` 落库；
 * - 压缩包只出现在 `core` 文件枚举快照（供跨重启增量 diff），绝不写入 `works`/`tracks`，绝不调用 `ZipImporter`；
 * - 根离线 / 卷标识漂移未确认时，冻结一切扫描写入、失效标记与自动重定位；
 * - 用户标签/评分/标题/简介/隐藏/移出/进度/书签/校准不在扫描 UPSERT 中覆盖。
 */
class LibraryService(
    private val db: Database,
    private val settings: SettingsStore,
    private val mappings: PathMappingStore,
    private val probe: VolumeProbe = com.kiite.desktop.platform.JnaVolumeProbe(),
    private val scanner: CoreScanner = DefaultCoreScanner(),
    private val mappers: RecordMappers = RecordMappers(db),
    private val logger: AppLogger? = null,
    private val isWritePaused: () -> Boolean = { false },
    private val metadataPool: ExecutorService = Executors.newFixedThreadPool(4),
) {
    @Volatile
    var lastScanElapsedMs: Long = 0L
        private set

    fun close() {
        metadataPool.shutdownNow()
    }

    @Volatile
    var scanProgress: ScanProgress? = null
        private set

    @Volatile
    var isScanning: Boolean = false
        private set

    // ── 根目录登记、重绑定与健康状态 ─────────────────────────────────────────

    fun registerRoot(rootAbsWin: String): RootRecord {
        val norm = WinPath.normalizeWin32(rootAbsWin)
        val vol = probe.probe(norm)
        require(vol.online) { "所选目录当前不可访问（不存在、离线或无权限），未登记曲库根。" }
        val rootId = IdentityIds.newRootId()
        val record = mappings.upsertRoot(rootId, norm, vol)
        clearOtherRoots(rootId)
        settings.update { it.copy(rootId = rootId) }
        return record
    }

    fun rebindRoot(newRootAbsWin: String): RootRecord {
        val activeRootId = settings.current.rootId ?: db.queryFirstOrNull("SELECT root_id FROM roots LIMIT 1")?.str("root_id")
            ?: error("当前没有已登记的曲库根可重绑定，请先选择曲库根目录")
        val norm = WinPath.normalizeWin32(newRootAbsWin)
        val vol = probe.probe(norm)
        require(vol.online) { "重新指定的目录当前不可访问，未更新曲库根。" }
        mappings.updateRootPathForRebind(activeRootId, norm, vol)
        clearOtherRoots(activeRootId)
        settings.update { it.copy(rootId = activeRootId) }
        return mappings.getRoot(activeRootId) ?: error("根记录丢失")
    }

    fun confirmVolumeDrift(): RootRecord? {
        val rootId = settings.current.rootId ?: return null
        val abs = mappings.internalAbsRoot(rootId) ?: return null
        val vol = probe.probe(abs)
        require(vol.online) { "根目录仍然离线，无法确认卷变更" }
        mappings.upsertRoot(rootId, abs, vol)
        return mappings.getRoot(rootId)
    }

    fun activeRootStatus(): RootStatusSnapshot {
        val rootId = settings.current.rootId ?: db.queryFirstOrNull("SELECT root_id FROM roots LIMIT 1")?.str("root_id")
            ?: return RootStatusSnapshot(null, null, RootHealth.UNREGISTERED, null)
        val root = mappings.getRoot(rootId) ?: return RootStatusSnapshot(null, null, RootHealth.UNREGISTERED, null)
        val abs = mappings.internalAbsRoot(rootId)
            ?: return RootStatusSnapshot(rootId, root.displayName, RootHealth.OFFLINE, "缺少本机路径映射，请重新指定曲库根目录")
        val vol = probe.probe(abs)
        val health = when {
            !vol.online -> RootHealth.OFFLINE
            root.volumeSerial != null && vol.serialNumber != null && root.volumeSerial != vol.serialNumber -> RootHealth.VOLUME_MISMATCH
            else -> RootHealth.ONLINE
        }
        val msg = when (health) {
            RootHealth.ONLINE -> null
            RootHealth.OFFLINE -> "曲库根目录离线（移动硬盘未连接、共享目录断连或目录无权限）。当前仅可只读浏览已有索引；已暂停扫描、失效清理、自动重定位与文件删除。"
            RootHealth.VOLUME_MISMATCH -> "曲库根目录所在磁盘卷标识与上次登记不一致（可能发生了盘符漂移）。已暂停自动扫描与重定位，请确认这是原曲库卷或重新指定根目录。"
            RootHealth.UNREGISTERED -> null
        }
        return RootStatusSnapshot(rootId, root.displayName, health, msg)
    }

    /** 指定根是否可执行文件删除（根离线/卷漂移时冻结删除）。 */
    fun canModifyFiles(rootId: String): Pair<Boolean, String?> {
        val root = mappings.getRoot(rootId) ?: return false to "曲库根不存在"
        val abs = mappings.internalAbsRoot(rootId) ?: return false to "根路径映射缺失"
        val vol = probe.probe(abs)
        if (!vol.online) return false to "曲库根离线，禁止文件删除操作"
        if (root.volumeSerial != null && vol.serialNumber != null && root.volumeSerial != vol.serialNumber) {
            return false to "磁盘卷标识不一致，禁止文件删除操作"
        }
        return true to null
    }

    // ── 扫描与持久化 ─────────────────────────────────────────────────────────

    fun scan(fullRescan: Boolean = false, isCancelled: () -> Boolean = { false }): ScanOutcome {
        val t0 = System.currentTimeMillis()
        scanProgress = null
        val status = activeRootStatus()
        if (isWritePaused()) {
            return ScanOutcome(false, false, message = "备份或恢复任务进行中，扫描暂停。")
        }
        if (status.rootId == null) {
            return ScanOutcome(false, false, message = "尚未选择曲库根目录。")
        }
        if (status.health != RootHealth.ONLINE) {
            return ScanOutcome(false, false, offlineSkipped = true, message = status.message ?: "根目录当前不可扫描，已冻结索引写入。")
        }
        val rootId = status.rootId
        val rootAbs = mappings.internalAbsRoot(rootId)!!
        val rootFile = File(rootAbs)
        if (isScanning) return ScanOutcome(false, false, message = "已有扫描任务正在进行中。")
        isScanning = true
        return try {
            scanInternal(rootId, rootAbs, rootFile, fullRescan, isCancelled, t0)
        } finally {
            isScanning = false
        }
    }

    private fun scanInternal(
        rootId: String,
        rootAbs: String,
        rootFile: File,
        fullRescan: Boolean,
        isCancelled: () -> Boolean,
        t0: Long,
    ): ScanOutcome {

        val previous: ScanResult? = if (fullRescan) null else rebuildPreviousScanResult(rootId, rootAbs)
        val scanResult: ScanResult = try {
            scanner.scan(
                rootFile,
                isCancelled = isCancelled,
                onProgress = { p -> scanProgress = p },
                previous = previous,
            )
        } catch (e: ScanCancelledException) {
            logger?.info("Library", "扫描被取消，索引保持上一轮一致状态")
            return ScanOutcome(true, false, cancelled = true, message = "扫描已取消，保留上一次完整索引。")
        } catch (e: Exception) {
            logger?.error("Library", "扫描异常", e)
            return ScanOutcome(true, false, message = "扫描失败：${e.message ?: e.javaClass.simpleName}")
        }
        // 若在枚举结束后收到取消请求且磁盘已离线，不写库
        if (isCancelled()) {
            return ScanOutcome(true, false, cancelled = true, message = "扫描已取消，未写入本轮变更。")
        }
        if (!probe.probe(rootAbs).online) {
            return ScanOutcome(true, false, offlineSkipped = true, message = "扫描结束时根目录变为离线，已放弃本轮写入以保护索引与进度。")
        }

        // 事务外并发预读未缓存曲目的时长、内嵌歌词与文件锚点指纹（不持有数据库写锁）
        val existingMeta = db.queryRows("SELECT rel_path, size_bytes, modified_ms, duration_ms, embedded_lyrics, anchor_fp FROM tracks WHERE root_id=?", rootId)
            .associateBy { it.str("rel_path") }

        val metadataJobs: List<Pair<TrackEntry, CompletableFuture<Triple<Long?, String?, String?>>>> = scanResult.tracks.map { t ->
            val rel = WinPath.relativeTo(rootAbs, t.path)
            val cached = rel?.let { existingMeta[it] }
            val cachedFp = cached?.strOrNull("anchor_fp").orEmpty()
            val reuse = cached != null && cached.long("size_bytes") == t.sizeBytes && cached.long("modified_ms") == t.modifiedMs
            val fut: CompletableFuture<Triple<Long?, String?, String?>> = if (reuse) {
                CompletableFuture.completedFuture(Triple(cached!!.longOrNull("duration_ms"), cached.strOrNull("embedded_lyrics"), cachedFp.ifBlank { null }))
            } else {
                CompletableFuture.supplyAsync({
                    val meta = MediaMetadataReader.readLyricsAndDuration(File(t.path))
                    Triple(meta.first, meta.second, runCatching { FileAnchors.fingerprint(File(t.path)) }.getOrNull())
                }, metadataPool)
            }
            t to fut
        }
        val metaByTrackAbs = HashMap<String, Pair<Long?, String?>>()
        val anchorByTrackAbs = HashMap<String, String?>()
        for ((t, fut) in metadataJobs) {
            val res = runCatching { fut.get() }.getOrNull()
            metaByTrackAbs[t.path] = (res?.first to res?.second)
            anchorByTrackAbs[t.path] = res?.third
        }

        // 台本内容指纹（用于 ScriptId）也在事务外并行/批量算好
        val allScriptAbs = scanResult.tracks.flatMap { t -> t.scripts.map { it.scriptPath } }.distinct()
        val scriptShaPool = Executors.newFixedThreadPool(4)
        try {
            val scriptFuts = allScriptAbs.map { abs ->
                abs to CompletableFuture.supplyAsync({
                    val f = File(abs)
                    if (!f.isFile) null else {
                        val sha = IdentityIds.sha256Hex(f.readBytes())
                        abs to sha
                    }
                }, scriptShaPool)
            }
            val scriptShaMap = scriptFuts.mapNotNull { (abs, fut) -> runCatching { fut.get()?.second?.let { abs to it } }.getOrNull() }.toMap()

            val reusedPrev = previous != null && scanResult.tracks === previous.tracks
            val persistSummary = persistScanResult(rootId, rootAbs, scanResult, metaByTrackAbs, anchorByTrackAbs, scriptShaMap, reusedPrev)
            lastScanElapsedMs = System.currentTimeMillis() - t0
            logger?.info("Library", "扫描完成 tracks=${persistSummary.trackCount} works=${persistSummary.workCount} elapsedMs=${lastScanElapsedMs}")
            return ScanOutcome(
                started = true,
                completed = true,
                message = if (persistSummary.reusedPrevious) "增量扫描完成（文件快照未变化，复用上一轮匹配结果）。" else "扫描完成。",
                workCount = persistSummary.workCount,
                trackCount = persistSummary.trackCount,
                missingCount = persistSummary.missingCount,
                conflictCount = persistSummary.conflictCount,
                reusedPrevious = persistSummary.reusedPrevious,
                elapsedMs = lastScanElapsedMs,
            )
        } finally {
            scriptShaPool.shutdown()
            scanProgress = null
        }
    }

    private data class WorkKeyInfo(val instanceId: String, val workId: String, val relDir: String)

    private fun persistScanResult(
        rootId: String,
        rootAbs: String,
        scan: ScanResult,
        metaByTrackAbs: Map<String, Pair<Long?, String?>>,
        anchorByTrackAbs: Map<String, String?>,
        scriptShaMap: Map<String, String>,
        reusedPrevious: Boolean,
    ): ScanPersistStats {
        val now = System.currentTimeMillis()
        var conflictCount = 0

        // 载入扫描前旧作品与旧曲目，用于 instanceId 保持与文件改名锚点回挂
        val oldWorks = db.queryRows("SELECT * FROM works WHERE root_id=?", rootId)
        val oldWorkByRelDir = oldWorks.associateBy { it.str("rel_dir").lowercase(java.util.Locale.ROOT) }.toMutableMap()
        val oldTracksByInstance = db.queryRows("SELECT * FROM tracks WHERE root_id=?", rootId)
            .groupBy { it.str("instance_id") }.mapValues { it.value.toMutableList() }

        var matchedPrevious = false

        val workInfoByProjectAbs = HashMap<String, WorkKeyInfo>()
        val claimedInstanceIds = HashSet<String>()
        val presentTrackIds = HashSet<String>()
        val handledOldTrackIds = HashSet<String>()
        val consumedAnchorOldTrackIds = HashSet<String>()

        db.inTransaction {
            // 1. 作品 / instance 解析（目录改名保持 instanceId；WorkId 变更写别名链）
            for (p in scan.projects) {
                val relDir = WinPath.relativeTo(rootAbs, p.path)?.let { WinPath.validateRelPath(it) } ?: continue
                val existing = oldWorkByRelDir[relDir.lowercase(java.util.Locale.ROOT)]
                val projectTracks = scan.tracks.filter { ProjectGrouper.projectRootOf(rootAbs, it.folderPath).equals(p.path, ignoreCase = true) }
                val relTrackPathsInWork = projectTracks.mapNotNull { WinPath.relativeTo(rootAbs, it.path) }
                val workId = IdentityIds.workIdForCode(p.code)
                    ?: IdentityIds.workIdForStructure(projectTracks.firstOrNull()?.let { File(it.path) }, relTrackPathsInWork)

                val instanceId: String
                if (existing != null && existing.str("instance_id") !in claimedInstanceIds) {
                    instanceId = existing.str("instance_id")
                } else {
                    // 找目录已不存在的同 workId 旧作品（目录改名候选），唯一时才回挂 instanceId
                    val candidates = oldWorks.filter { old ->
                        val oldAbs = WinPath.resolveWin(rootAbs, old.str("rel_dir"))
                        !File(oldAbs).exists() && old.str("instance_id") !in claimedInstanceIds &&
                            workIdCandidateMatches(old, rootAbs, workId)
                    }
                    instanceId = if (candidates.size == 1) candidates.first().str("instance_id") else IdentityIds.newInstanceId()
                }
                claimedInstanceIds.add(instanceId)
                val oldWorkIdForInstance = db.queryFirstOrNull("SELECT work_id FROM works WHERE instance_id=?", instanceId)?.str("work_id")
                if (oldWorkIdForInstance != null && oldWorkIdForInstance != workId) {
                    db.execute("INSERT OR IGNORE INTO entity_aliases(alias_type, old_id, new_id, created_at_ms) VALUES('work',?,?,?)",
                        oldWorkIdForInstance, workId, now)
                }
                val coverRel = p.coverPath?.let { WinPath.relativeTo(rootAbs, it) }?.let { runCatching { WinPath.validateRelPath(it) }.getOrNull() }
                db.execute(
                    """INSERT INTO works(instance_id, work_id, root_id, rel_dir, code, cover_rel, folder_name, revision, updated_at_ms)
                       VALUES(?,?,?,?,?,?,?,1,?)
                       ON CONFLICT(instance_id) DO UPDATE SET
                         work_id=excluded.work_id, rel_dir=excluded.rel_dir,
                         code=COALESCE(excluded.code, works.code),
                         cover_rel=COALESCE(excluded.cover_rel, works.cover_rel),
                         folder_name=excluded.folder_name""",
                    instanceId, workId, rootId, relDir, p.code, coverRel, p.name, now,
                )
                workInfoByProjectAbs[p.path.lowercase(java.util.Locale.ROOT)] = WorkKeyInfo(instanceId, workId, relDir)
                // 防 rel_dir 与 instance_id 双 UNIQUE 冲突（大小写差异已合并到同一 instanceId）
            }

            // 2. 文件快照记录（仅用于跨重启增量 diff，压缩包不入 tracks）
            db.execute("DELETE FROM file_snapshots WHERE root_id=?", rootId)
            for (item in scan.snapshot) {
                val rel = WinPath.relativeTo(rootAbs, item.path) ?: continue
                db.execute("INSERT OR REPLACE INTO file_snapshots(root_id, rel_path, kind, size_bytes, modified_ms) VALUES(?,?,?,?,?)",
                    rootId, rel, item.kind, item.sizeBytes, item.modifiedMs)
            }

            // 3. 曲目写入、台本关联转换、TrackId 锚点别名与业务数据迁移
            val caseFoldSeen = HashMap<String, String>() // caseFoldAbs -> firstRelPath
            val manualRelByTrackId = HashMap<String, String?>()
            for (row in db.queryRows("SELECT track_id, script_rel, cleared FROM track_manual_script")) {
                if (!row.bool("cleared")) manualRelByTrackId[row.str("track_id")] = row.strOrNull("script_rel")
            }

            for (t in scan.tracks) {
                val relPathRaw = WinPath.relativeTo(rootAbs, t.path) ?: continue
                val relPath = try { WinPath.validateRelPath(relPathRaw) } catch (_: Exception) { continue }
                val cfKey = WinPath.caseFoldKey(WinPath.resolveWin(rootAbs, relPath))
                val firstRel = caseFoldSeen.putIfAbsent(cfKey, relPath)
                if (firstRel != null && firstRel != relPath) {
                    // 仅大小写冲突：标记冲突记录，不合并、不覆盖映射
                    mappings.recordPathConflict(rootId, firstRel, relPath, cfKey)
                    conflictCount++
                    continue
                }

                val projAbs = ProjectGrouper.projectRootOf(rootAbs, t.folderPath)
                val workKey = workInfoByProjectAbs[projAbs.lowercase(java.util.Locale.ROOT)]
                    ?: workInfoByProjectAbs.values.firstOrNull { relPath.startsWith(it.relDir + "/") || it.relDir.isEmpty() }
                    ?: continue
                val instanceId = workKey.instanceId

                // 既有同路径行优先复用原 TrackId（避免相对路径写法微调导致进度脱钩）
                val existingSameRel = oldTracksByInstance[instanceId]?.firstOrNull {
                    it.str("rel_path").equals(relPath, ignoreCase = true)
                }
                var trackId = existingSameRel?.str("track_id") ?: IdentityIds.trackId(instanceId, relPath)

                // 新出现的路径：在同 instanceId 下找未匹配旧曲目做 FileAnchors 唯一锚点匹配
                if (existingSameRel == null) {
                    val unmatchedOld = (oldTracksByInstance[instanceId] ?: emptyList()).filter { old ->
                        val oid = old.str("track_id")
                        oid !in handledOldTrackIds && oid !in consumedAnchorOldTrackIds &&
                            !File(WinPath.resolveWin(rootAbs, old.str("rel_path"))).exists()
                    }
                    val curAnchor = anchorByTrackAbs[t.path]
                    if (!curAnchor.isNullOrBlank() && unmatchedOld.isNotEmpty()) {
                        val matched = unmatchedOld.filter { old ->
                            val oldFp = runCatching { old.str("anchor_fp") }.getOrDefault("")
                            oldFp.isNotBlank() && oldFp == curAnchor
                        }
                        if (matched.size == 1) {
                            val oldId = matched.first().str("track_id")
                            migrateTrackIdInTransaction(oldId, trackId, now)
                            handledOldTrackIds.add(oldId)
                            consumedAnchorOldTrackIds.add(oldId)
                            matchedPrevious = true
                        }
                    }
                }

                val meta = metaByTrackAbs[t.path] ?: (null to null)
                val ext = t.name.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT)
                val chapterRel = WinPath.relativeTo(rootAbs, t.folderPath) ?: workKey.relDir

                val altRels = t.altPaths.mapNotNull { altAbs ->
                    WinPath.relativeTo(rootAbs, altAbs)?.let { runCatching { WinPath.validateRelPath(it) }.getOrNull() }
                }.filter { it != relPath }.distinct().sorted()
                db.execute(
                    """INSERT INTO tracks(track_id, instance_id, root_id, rel_path, name, ext, duration_ms, size_bytes, modified_ms, embedded_lyrics, chapter_rel, missing, anchor_fp, alt_paths_json)
                       VALUES(?,?,?,?,?,?,?,?,?,?,?,0,?,?)
                       ON CONFLICT(track_id) DO UPDATE SET
                         instance_id=excluded.instance_id, rel_path=excluded.rel_path, name=excluded.name,
                         ext=excluded.ext, duration_ms=COALESCE(excluded.duration_ms, tracks.duration_ms),
                         size_bytes=excluded.size_bytes, modified_ms=excluded.modified_ms,
                         embedded_lyrics=COALESCE(excluded.embedded_lyrics, tracks.embedded_lyrics),
                         chapter_rel=excluded.chapter_rel, missing=0, anchor_fp=excluded.anchor_fp, alt_paths_json=excluded.alt_paths_json""",
                    trackId, instanceId, rootId, relPath, t.name, ext, meta.first, t.sizeBytes, t.modifiedMs, meta.second, chapterRel,
                    anchorByTrackAbs[t.path], RecordMappers.writeStrings(altRels),
                )

                // 手动指定通过 core ManualLinks 规则置顶，然后立刻把路径反查回 ScriptId/相对路径落库
                val manualRel = manualRelByTrackId[trackId]
                val manualAbs = manualRel?.let { WinPath.resolveWin(rootAbs, it) }
                val linksMap = if (manualAbs != null) mapOf(t.path to manualAbs) else emptyMap()
                val withManual = ManualLinks.apply(listOf(t), linksMap).first()

                // 脚本关联以规范化相对路径去重（ScriptId = s:<instanceScope>:<内容SHA256>）
                val attachmentsByRel = LinkedHashMap<String, ScriptAttachment>()
                for (sa in withManual.scripts) {
                    val sAbs = WinPath.normalizeWin32(sa.scriptPath)
                    val sRel = WinPath.relativeTo(rootAbs, sAbs) ?: continue
                    attachmentsByRel[sRel] = sa
                }
                db.execute("DELETE FROM track_scripts WHERE track_id=?", trackId)
                var ordinal = 0
                for ((sRel, sa) in attachmentsByRel) {
                    val sAbs = WinPath.resolveWin(rootAbs, sRel)
                    val sha = scriptShaMap[sAbs] ?: runCatching {
                        val f = File(sAbs)
                        if (f.isFile) IdentityIds.sha256Hex(f.readBytes()) else null
                    }.getOrNull()
                    if (sha != null) {
                        val sid = IdentityIds.scriptIdFromShaHex(instanceId, sha)
                        db.execute(
                            "INSERT OR REPLACE INTO track_scripts(track_id, script_id, rel_path, format, score, reason, manual, ambiguous, ordinal) VALUES(?,?,?,?,?,?,?,?,?)",
                            trackId, sid, sRel, sa.format.name, sa.score, sa.reason, sa.manual, sa.ambiguous, ordinal++,
                        )
                    }
                }
                presentTrackIds.add(trackId)
            }

            // 4. 根在线且完整扫描成功后才允许标失效；用户进度/书签/历史/标签绝不清理
            val staleOld = oldTracksByInstance.values.flatten().filter { it.str("track_id") !in presentTrackIds }
            for (old in staleOld) {
                db.execute("UPDATE tracks SET missing=1 WHERE track_id=?", old.str("track_id"))
            }

            // 5. 回写作品聚合列（格式/台本/计数）
            for (info in workInfoByProjectAbs.values) {
                val tRows = db.queryRows("SELECT ext, track_id FROM tracks WHERE instance_id=? AND missing=0 ORDER BY rel_path", info.instanceId)
                val formats = tRows.map { it.str("ext") }.filter { it !in setOf("mp4", "mkv", "webm", "mov", "m4v", "ts") }.distinct()
                val scriptCount = db.queryFirstOrNull("SELECT COUNT(DISTINCT script_id) AS c FROM track_scripts WHERE track_id IN (SELECT track_id FROM tracks WHERE instance_id=? AND missing=0)", info.instanceId)?.int("c") ?: 0
                db.execute("UPDATE works SET track_count=?, script_count=?, has_script=?, formats_json=? WHERE instance_id=?",
                    tRows.size, scriptCount, if (scriptCount > 0) 1 else 0, RecordMappers.writeStrings(formats), info.instanceId)
            }
            // 清理已不在本轮作品映射中的旧作品目录索引行（仅当扫描完整成功且目录仍在线但作品文件全部移走时；保留隐藏/移出等空作品）
            val keepInstanceIds = claimedInstanceIds.toList()
            if (keepInstanceIds.isNotEmpty()) {
                val placeholders = keepInstanceIds.joinToString(",") { "?" }
                val paramList = ArrayList<Any>(1 + keepInstanceIds.size).apply { add(rootId); addAll(keepInstanceIds) }
                val params: Array<out Any?> = paramList.toTypedArray()
                // 不删除仍有进度或书签的旧作品行，避免用户数据丢失；只删完全无用户数据的空壳
                db.queryRows("SELECT instance_id FROM works WHERE root_id=? AND instance_id NOT IN ($placeholders)", *params).forEach { row ->
                    val iid = row.str("instance_id")
                    val hasUserData = (db.queryFirstOrNull("SELECT 1 AS x FROM bookmarks WHERE track_id IN (SELECT track_id FROM tracks WHERE instance_id=?) LIMIT 1", iid) != null) ||
                        (db.queryFirstOrNull("SELECT 1 AS x FROM progress WHERE track_id IN (SELECT track_id FROM tracks WHERE instance_id=?) LIMIT 1", iid) != null)
                    if (!hasUserData) {
                        db.execute("DELETE FROM track_scripts WHERE track_id IN (SELECT track_id FROM tracks WHERE instance_id=?)", iid)
                        db.execute("DELETE FROM tracks WHERE instance_id=? AND missing=1", iid)
                        db.execute("DELETE FROM works WHERE instance_id=?", iid)
                    }
                }
            }

            db.execute("DELETE FROM scan_meta WHERE root_id=?", rootId)
            db.execute("INSERT INTO scan_meta(root_id, last_scan_ms, order_version) VALUES(?,?,?)", rootId, scan.scannedAtMs, scan.orderVersion)
        }

        val totalWorks = db.queryFirstOrNull("SELECT COUNT(*) AS c FROM works WHERE root_id=?", rootId)?.long("c")?.toInt() ?: 0
        val totalTracks = db.queryFirstOrNull("SELECT COUNT(*) AS c FROM tracks WHERE root_id=?", rootId)?.long("c")?.toInt() ?: 0
        val missingCount = db.queryFirstOrNull("SELECT COUNT(*) AS c FROM tracks WHERE root_id=? AND missing=1", rootId)?.long("c")?.toInt() ?: 0
        return ScanPersistStats(totalWorks, totalTracks, reusedPrevious, missingCount, conflictCount)
    }

    private fun workIdCandidateMatches(oldRow: ResultSetRow, rootAbs: String, candidateWorkId: String): Boolean {
        val existingWorkId = oldRow.str("work_id")
        if (existingWorkId == candidateWorkId) return true
        // 无编号 -> 补编号导致 WorkId 从 w:fp 变 w:code 时，用其仍存在文件锚点做保守候选匹配
        return false
    }

    private fun migrateTrackIdInTransaction(oldId: String, newId: String, now: Long) {
        if (oldId == newId) return
        db.execute("INSERT OR IGNORE INTO entity_aliases(alias_type, old_id, new_id, created_at_ms) VALUES('track',?,?,?)", oldId, newId, now)

        // progress：同一曲目合并时保留 updated_at_ms 较新的记录（计划书 3.4）
        db.execute(
            """INSERT INTO progress(track_id, position_ms, duration_ms, updated_at_ms)
               SELECT ?, position_ms, duration_ms, updated_at_ms FROM progress WHERE track_id=?
               ON CONFLICT(track_id) DO UPDATE SET
                 position_ms = CASE WHEN excluded.updated_at_ms >= progress.updated_at_ms THEN excluded.position_ms ELSE progress.position_ms END,
                 duration_ms = CASE WHEN excluded.updated_at_ms >= progress.updated_at_ms THEN excluded.duration_ms ELSE progress.duration_ms END,
                 updated_at_ms = MAX(excluded.updated_at_ms, progress.updated_at_ms)""",
            newId, oldId,
        )
        db.execute("DELETE FROM progress WHERE track_id=?", oldId)

        // history：保留较新的播放时间与较大的播放次数
        db.execute(
            """INSERT INTO history(track_id, position_ms, duration_ms, last_played_at_ms, played_count, finished_at_ms)
               SELECT ?, position_ms, duration_ms, last_played_at_ms, played_count, finished_at_ms FROM history WHERE track_id=?
               ON CONFLICT(track_id) DO UPDATE SET
                 position_ms = CASE WHEN excluded.last_played_at_ms >= history.last_played_at_ms THEN excluded.position_ms ELSE history.position_ms END,
                 duration_ms = MAX(excluded.duration_ms, history.duration_ms),
                 last_played_at_ms = MAX(excluded.last_played_at_ms, history.last_played_at_ms),
                 played_count = MAX(excluded.played_count, history.played_count),
                 finished_at_ms = MAX(excluded.finished_at_ms, history.finished_at_ms)""",
            newId, oldId,
        )
        db.execute("DELETE FROM history WHERE track_id=?", oldId)

        db.execute("UPDATE bookmarks SET track_id=? WHERE track_id=?", newId, oldId)
        db.execute("INSERT OR IGNORE INTO reading_positions(track_id, script_id, fingerprint, line_count, line_index, line_offset, ratio, manual, updated_at_ms) SELECT ?, script_id, fingerprint, line_count, line_index, line_offset, ratio, manual, updated_at_ms FROM reading_positions WHERE track_id=?", newId, oldId)
        db.execute("DELETE FROM reading_positions WHERE track_id=?", oldId)
        db.execute("INSERT OR IGNORE INTO calibration(track_id, script_id, offset_ms, line_count, lines_json, updated_at_ms) SELECT ?, script_id, offset_ms, line_count, lines_json, updated_at_ms FROM calibration WHERE track_id=?", newId, oldId)
        db.execute("DELETE FROM calibration WHERE track_id=?", oldId)
        db.execute("UPDATE OR IGNORE track_manual_script SET track_id=? WHERE track_id=?", newId, oldId)
        db.execute("DELETE FROM track_manual_script WHERE track_id=?", oldId)
        db.execute("DELETE FROM track_scripts WHERE track_id=?", oldId)
        // 删除旧 tracks 行；如果新 track_id 尚未插入，则更新旧行的 PK 迁移
        val newExists = db.queryFirstOrNull("SELECT 1 AS x FROM tracks WHERE track_id=?", newId) != null
        if (newExists) {
            db.execute("DELETE FROM tracks WHERE track_id=?", oldId)
        } else {
            db.execute("UPDATE tracks SET track_id=?, modified_ms=modified_ms WHERE track_id=?", newId, oldId)
        }
    }

    private fun rebuildPreviousScanResult(rootId: String, rootAbs: String): ScanResult? {
        val meta = db.queryFirstOrNull("SELECT last_scan_ms, order_version FROM scan_meta WHERE root_id=?", rootId) ?: return null
        val snapshots = db.queryRows("SELECT * FROM file_snapshots WHERE root_id=?", rootId).mapNotNull { r ->
            try {
                ScanSnapshotItem(WinPath.resolveWin(rootAbs, r.str("rel_path")), r.str("kind"), r.long("size_bytes"), r.long("modified_ms"))
            } catch (_: Exception) { null }
        }
        if (snapshots.isEmpty()) return null

        val tracks = db.queryRows("SELECT * FROM tracks WHERE root_id=? AND missing=0 ORDER BY rel_path", rootId).map { r ->
            val rel = r.str("rel_path")
            val abs = WinPath.resolveWin(rootAbs, rel)
            val folderAbs = File(abs).parent ?: rootAbs
            val scriptAtts = mappers.loadTrackScripts(r.str("track_id")).map { sa ->
                val sAbs = WinPath.resolveWin(rootAbs, sa.relPath)
                ScriptAttachment(
                    scriptPath = sAbs,
                    scriptName = File(sAbs).name,
                    format = runCatching { ScriptFormat.valueOf(sa.format) }.getOrDefault(ScriptFormat.TXT),
                    score = sa.score,
                    reason = sa.reason,
                    manual = sa.manual,
                    ambiguous = sa.ambiguous,
                )
            }
            TrackEntry(
                path = abs,
                name = r.str("name"),
                folderPath = folderAbs,
                folderName = File(folderAbs).name,
                sizeBytes = r.long("size_bytes"),
                modifiedMs = r.long("modified_ms"),
                durationMs = r.longOrNull("duration_ms"),
                embeddedLyrics = r.strOrNull("embedded_lyrics"),
                scripts = scriptAtts,
                altPaths = emptyList(),
            )
        }
        val projects = db.queryRows("SELECT * FROM works WHERE root_id=? ORDER BY rel_dir", rootId).map { w ->
            val absDir = WinPath.resolveWin(rootAbs, w.str("rel_dir"))
            val pTracks = tracks.filter { ProjectGrouper.projectRootOf(rootAbs, it.folderPath).equals(absDir, ignoreCase = true) }
            val chapters = pTracks.map { it.folderPath }.distinct().map { chAbs ->
                ChapterEntry(chAbs, File(chAbs).name, pTracks.count { it.folderPath == chAbs })
            }
            ProjectEntry(
                path = absDir,
                name = w.str("folder_name").ifBlank { File(absDir).name },
                code = w.strOrNull("code"),
                trackCount = pTracks.size,
                scriptCount = w.int("script_count"),
                coverPath = w.strOrNull("cover_rel")?.let { WinPath.resolveWin(rootAbs, it) },
                chapters = chapters,
                archiveCount = 0,
            )
        }
        return ScanResult(
            rootPath = rootAbs,
            scannedAtMs = meta.long("last_scan_ms"),
            tracks = tracks,
            projects = projects,
            snapshot = snapshots,
            orderVersion = meta.int("order_version"),
        )
    }

    /** 内部适配边界：文件操作/解析前按 RootId 取本机规范化根路径（UI 绝不调用）。 */
    internal fun rootAbsForInternalCheck(rootId: String): String? = mappings.internalAbsRoot(rootId)

    // ── 查询（只输出 ID + 相对路径 + 展示元数据） ─────────────────────────────

    fun listWorks(query: LibraryQuery = LibraryQuery()): List<WorkSummary> {
        val where = StringBuilder("1=1")
        val args = ArrayList<Any>()
        if (!query.showRemoved) where.append(" AND removed=0")
        if (!query.showHidden) where.append(" AND hidden=0")
        if (query.search.isNotBlank()) {
            val like = "%" + escapeLike(query.search.trim()) + "%"
            where.append(" AND (folder_name LIKE ? ESCAPE '\\' OR COALESCE(custom_title,'') LIKE ? ESCAPE '\\' OR COALESCE(code,'') LIKE ? ESCAPE '\\' OR intro LIKE ? ESCAPE '\\')")
            args.add(like); args.add(like); args.add(like); args.add(like)
        }
        if (query.minRating != null) {
            where.append(" AND rating>=?"); args.add(query.minRating)
        }
        if (query.hasCode == true) where.append(" AND code IS NOT NULL AND code!=''")
        if (query.hasCode == false) where.append(" AND (code IS NULL OR code='')")
        if (query.hasScript == true) where.append(" AND has_script=1")
        if (query.hasScript == false) where.append(" AND has_script=0")
        if (query.tag != null) {
            where.append(" AND tags_json LIKE ? ESCAPE '\\'")
            args.add("%\"" + escapeLike(query.tag) + "\"%")
        }
        if (query.format != null) {
            where.append(" AND EXISTS (SELECT 1 FROM tracks t WHERE t.instance_id=works.instance_id AND t.ext=?)")
            args.add(query.format.lowercase(java.util.Locale.ROOT))
        }
        val sql = "SELECT * FROM works WHERE $where"
        var list = db.queryRows(sql, *args.toTypedArray()).map { mappers.mapWork(it) }
        if (query.tag != null) list = list.filter { query.tag in it.tags } // 精确标签二次核对，防子串误配

        list = when (query.sortBy) {
            LibraryQuery.SortOrder.NATURAL -> list.sortedWith { a, b -> NaturalOrder.compare(a.title, b.title) }
            LibraryQuery.SortOrder.TITLE -> list.sortedWith { a, b -> NaturalOrder.compare(a.title, b.title) }
            LibraryQuery.SortOrder.RATING_DESC -> list.sortedWith(compareByDescending<WorkSummary> { it.rating }.thenBy { it.title })
            LibraryQuery.SortOrder.RECENT_ADDED -> list.sortedByDescending { it.updatedAtMs }
            LibraryQuery.SortOrder.CODE -> list.sortedWith(compareBy({ it.code == null }, { it.code ?: "" }))
        }
        return list
    }

    fun getWork(instanceId: String): WorkSummary? =
        db.queryFirstOrNull("SELECT * FROM works WHERE instance_id=?", instanceId)?.let { mappers.mapWork(it) }

    fun listTracks(instanceId: String): List<TrackSummary> = mappers.listTracksOfInstance(instanceId)

    fun allTags(): List<String> {
        val tags = LinkedHashSet<String>()
        for (r in db.queryRows("SELECT tags_json FROM works")) tags.addAll(mappers.readStrings(r.str("tags_json")))
        return tags.sorted()
    }

    fun allFormats(): List<String> =
        db.queryRows("SELECT DISTINCT ext FROM tracks WHERE missing=0 ORDER BY ext").map { it.str("ext") }

    fun recentHistory(limit: Int = 20): List<com.kiite.desktop.data.HistoryItem> =
        db.queryRows(
            """SELECT h.*, t.name AS track_name, t.instance_id AS instance_id FROM history h
               JOIN tracks t ON t.track_id=h.track_id ORDER BY h.last_played_at_ms DESC LIMIT ?""",
            limit,
        ).map { r ->
            com.kiite.desktop.data.HistoryItem(
                trackId = r.str("track_id"), title = r.str("track_name"), instanceId = r.str("instance_id"),
                positionMs = r.long("position_ms"), durationMs = r.long("duration_ms"),
                lastPlayedAtMs = r.long("last_played_at_ms"), playedCount = r.int("played_count"), finishedAtMs = r.long("finished_at_ms"),
            )
        }

    fun listMissingTracks(rootId: String? = settings.current.rootId): List<TrackSummary> {
        val rid = rootId ?: return emptyList()
        return db.queryRows("SELECT t.*, 0 AS position_ms FROM tracks t WHERE t.root_id=? AND t.missing=1 ORDER BY t.rel_path", rid).map { mappers.mapTrack(it) }
    }

    /** 手动确认重定位失效曲目：保持原 TrackId，进度/书签/历史全部回挂。 */
    fun relocateTrackManually(trackId: String, newAbsFileWin: String): Result<TrackSummary> {
        val rootId = db.queryFirstOrNull("SELECT root_id FROM tracks WHERE track_id=?", trackId)?.str("root_id")
            ?: return Result.failure(IllegalArgumentException("曲目不存在"))
        val rootAbsForCheck = mappings.internalAbsRoot(rootId)
        if (rootAbsForCheck == null || !probe.probe(rootAbsForCheck).online) {
            return Result.failure(IllegalStateException("曲库根不在线，禁止自动重定位；请待根恢复连接后再试"))
        }
        val abs = WinPath.normalizeWin32(newAbsFileWin)
        val rel = WinPath.relativeTo(mappings.internalAbsRoot(rootId)!!, abs)
            ?: return Result.failure(IllegalArgumentException("所选文件不在当前曲库根目录内"))
        val cleanRel = WinPath.validateRelPath(rel)
        val f = File(abs)
        if (!f.isFile) return Result.failure(IllegalArgumentException("所选文件不存在"))
        val rootAbsForRelocate = mappings.internalAbsRoot(rootId)!!
        val newInstance = db.queryFirstOrNull("SELECT instance_id FROM works WHERE root_id=? AND (LOWER(rel_dir)=LOWER(?) OR LOWER(?) LIKE LOWER(rel_dir)||'/%') ORDER BY LENGTH(rel_dir) DESC LIMIT 1",
            rootId, WinPath.relativeTo(rootAbsForRelocate, f.parent ?: rootAbsForRelocate) ?: "", cleanRel)?.str("instance_id")
            ?: db.queryFirstOrNull("SELECT instance_id FROM tracks WHERE track_id=?", trackId)!!.str("instance_id")
        val name = f.name
        val ext = f.extension.lowercase(java.util.Locale.ROOT)
        val dur = MediaMetadataReader.readDurationMs(f)
        db.inTransaction {
            db.execute("UPDATE tracks SET rel_path=?, name=?, ext=?, instance_id=?, duration_ms=COALESCE(?, duration_ms), missing=0 WHERE track_id=?",
                cleanRel, name, ext, newInstance, dur, trackId)
        }
        return Result.success(mappers.mapTrackById(trackId)!!)
    }

    private fun clearOtherRoots(keepRootId: String) {
        val others = db.queryRows("SELECT root_id FROM roots WHERE root_id!=?", keepRootId).map { it.str("root_id") }
        for (rid in others) {
            db.inTransaction {
                db.execute("DELETE FROM track_scripts WHERE track_id IN (SELECT track_id FROM tracks WHERE root_id=?)", rid)
                db.execute("DELETE FROM tracks WHERE root_id=?", rid)
                db.execute("DELETE FROM works WHERE root_id=?", rid)
                db.execute("DELETE FROM file_snapshots WHERE root_id=?", rid)
                db.execute("DELETE FROM scan_meta WHERE root_id=?", rid)
                db.execute("DELETE FROM path_conflicts WHERE root_id=?", rid)
                db.execute("DELETE FROM path_map WHERE root_id=?", rid)
                db.execute("DELETE FROM roots WHERE root_id=?", rid)
            }
        }
    }

    private fun escapeLike(raw: String): String = raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private data class ScanPersistStats(
        val workCount: Int,
        val trackCount: Int,
        val reusedPrevious: Boolean,
        val missingCount: Int,
        val conflictCount: Int,
    )
}
