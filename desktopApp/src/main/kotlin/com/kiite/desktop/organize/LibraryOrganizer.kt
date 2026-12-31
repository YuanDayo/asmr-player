package com.kiite.desktop.organize

import com.kiite.desktop.data.Database
import com.kiite.desktop.data.RecordMappers
import com.kiite.desktop.data.SettingsStore
import com.kiite.desktop.data.SmartCollection
import com.kiite.desktop.data.SmartFilter
import com.kiite.desktop.data.WorkSummary
import com.kiite.desktop.library.LibraryService
import com.kiite.desktop.platform.RecycleBinExecutor
import com.kiite.desktop.platform.WinPath
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.UUID
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RevisionConflictException(val expected: Long, val actual: Long) :
    IllegalStateException("作品资料已被其他操作更新（当前版本 $actual，编辑基于版本 $expected），请刷新后重试")

/**
 * 批量操作类型级白名单：编译期就不存在「批量删除文件」类型。
 * 只允许标签增删、评分、隐藏、移出曲库（可恢复）。
 */
sealed interface BatchOperation {
    data class AddTags(val tags: List<String>) : BatchOperation
    data class RemoveTags(val tags: List<String>) : BatchOperation
    data class SetRating(val rating: Int) : BatchOperation
    data class SetHidden(val hidden: Boolean) : BatchOperation
    object MoveOutOfLibrary : BatchOperation
    object RestoreToLibrary : BatchOperation
}

data class BatchPreview(
    val previewToken: String,
    val operationLabel: String,
    val targets: List<WorkSummary>,
    val skippedCount: Int,
)

data class BatchItemOutcome(
    val instanceId: String,
    val title: String,
    val success: Boolean,
    val message: String,
)

data class BatchResult(
    val total: Int,
    val successCount: Int,
    val failureCount: Int,
    val items: List<BatchItemOutcome>,
)

data class NonWhitelistFile(val relPath: String, val sizeBytes: Long)

data class RecycleDeletePreview(
    val instanceId: String,
    val workTitle: String,
    val revision: Long,
    val relDir: String,
    val fileCount: Int,
    val totalBytes: Long,
    val nonWhitelistFiles: List<NonWhitelistFile>,
    val requiresExtraConfirmation: Boolean,
    val canProceed: Boolean,
    val blockedReason: String?,
)

data class RecycleDeleteResult(
    val success: Boolean,
    val message: String,
    val indexRemoved: Boolean,
    val recycled: Boolean,
)

/**
 * 作品整理、智能集合、类型级批量白名单与单作品回收站删除策略（计划书 3.5 / 4.4）。
 *
 * 红线：
 * - 除单作品显式确认的回收站删除外，绝不修改源目录中的任何文件；所有整理操作只写 SQLite；
 * - 批量操作仅接受 [BatchOperation] 子类型，先 preview 拿 token，再按 token 逐项执行并逐项汇报；
 * - 单作品删除只在回收站 API 确认成功且目录已移走后，才在事务内清理索引；任何失败/取消保持索引不变。
 */
class LibraryOrganizer(
    private val db: Database,
    private val library: LibraryService,
    private val mappers: RecordMappers = RecordMappers(db),
    private val isTrackPlaying: (trackId: String) -> Boolean = { false },
    private val isInstancePlaying: (instanceId: String) -> Boolean = { false },
) {
    private val json = Json { ignoreUnknownKeys = false; encodeDefaults = true }
    private val batchTokens = LinkedHashMap<String, Pair<String, List<String>>>()

    // ── 作品元数据编辑（乐观锁 revision） ───────────────────────────────────────

    fun updateWorkMetadata(
        instanceId: String,
        expectedRevision: Long,
        customTitle: String? = null,
        clearCustomTitle: Boolean = false,
        intro: String? = null,
        rating: Int? = null,
        tags: List<String>? = null,
        hidden: Boolean? = null,
        removed: Boolean? = null,
    ): Result<WorkSummary> {
        val validatedTitle: Result<String>? = customTitle?.let { validateTitle(it) }
        if (validatedTitle != null && validatedTitle.isFailure) return Result.failure(validatedTitle.exceptionOrNull()!!)
        if (intro != null && intro.length > MAX_INTRO_LEN) return Result.failure(IllegalArgumentException("简介长度不能超过 $MAX_INTRO_LEN 字符"))
        if (intro != null && intro.any { it.code in 0..8 || it.code == 11 || it.code == 12 }) {
            return Result.failure(IllegalArgumentException("简介包含不允许的控制字符"))
        }
        if (rating != null && rating !in 0..5) return Result.failure(IllegalArgumentException("评分需在 0~5 星之间"))
        val cleanTags: List<String>? = tags?.let {
            val r = normalizeTags(it)
            if (r.isFailure) return Result.failure(r.exceptionOrNull()!!)
            r.getOrThrow()
        }

        val row = db.queryFirstOrNull("SELECT revision FROM works WHERE instance_id=?", instanceId)
            ?: return Result.failure(IllegalArgumentException("作品不存在"))
        val actualRev = row.long("revision")
        if (actualRev != expectedRevision) return Result.failure(RevisionConflictException(expectedRevision, actualRev))

        val now = System.currentTimeMillis()
        db.inTransaction {
            val titleValue: Any? = when {
                clearCustomTitle -> null
                validatedTitle != null -> validatedTitle.getOrThrow()
                else -> db.queryFirstOrNull("SELECT custom_title FROM works WHERE instance_id=?", instanceId)?.strOrNull("custom_title")
            }
            val cur = db.queryFirstOrNull("SELECT * FROM works WHERE instance_id=?", instanceId)!!
            db.execute(
                """UPDATE works SET custom_title=?, intro=?, rating=?, tags_json=?, hidden=?, removed=?, revision=revision+1, updated_at_ms=?
                   WHERE instance_id=? AND revision=?""",
                titleValue,
                intro ?: cur.str("intro"),
                rating ?: cur.int("rating"),
                if (cleanTags != null) RecordMappers.writeStrings(cleanTags) else cur.str("tags_json"),
                if (hidden != null) (if (hidden) 1 else 0) else cur.int("hidden"),
                if (removed != null) (if (removed) 1 else 0) else cur.int("removed"),
                now, instanceId, expectedRevision,
            )
        }
        return Result.success(library.getWork(instanceId)!!)
    }

    fun addTags(instanceId: String, tagsToAdd: List<String>): Result<WorkSummary> {
        val w = library.getWork(instanceId) ?: return Result.failure(IllegalArgumentException("作品不存在"))
        return updateWorkMetadata(instanceId, w.revision, tags = (w.tags + tagsToAdd))
    }

    fun removeTags(instanceId: String, tagsToRemove: List<String>): Result<WorkSummary> {
        val w = library.getWork(instanceId) ?: return Result.failure(IllegalArgumentException("作品不存在"))
        val removeSet = tagsToRemove.map { it.trim() }.toSet()
        return updateWorkMetadata(instanceId, w.revision, tags = w.tags.filter { it !in removeSet })
    }

    fun setRating(instanceId: String, rating: Int): Result<WorkSummary> {
        val w = library.getWork(instanceId) ?: return Result.failure(IllegalArgumentException("作品不存在"))
        return updateWorkMetadata(instanceId, w.revision, rating = rating)
    }

    fun setHidden(instanceId: String, hidden: Boolean): Result<WorkSummary> {
        val w = library.getWork(instanceId) ?: return Result.failure(IllegalArgumentException("作品不存在"))
        return updateWorkMetadata(instanceId, w.revision, hidden = hidden)
    }

    fun moveOutOfLibrary(instanceId: String): Result<WorkSummary> = setRemoved(instanceId, true)
    fun restoreToLibrary(instanceId: String): Result<WorkSummary> = setRemoved(instanceId, false)

    private fun setRemoved(instanceId: String, removed: Boolean): Result<WorkSummary> {
        val w = library.getWork(instanceId) ?: return Result.failure(IllegalArgumentException("作品不存在"))
        return updateWorkMetadata(instanceId, w.revision, removed = removed)
    }

    private fun validateTitle(raw: String): Result<String> {
        val t = raw.trim()
        if (t.isEmpty()) return Result.failure(IllegalArgumentException("标题不能为空（如需恢复默认目录名请清除自定义标题）"))
        if (t.length > MAX_TITLE_LEN) return Result.failure(IllegalArgumentException("标题长度不能超过 $MAX_TITLE_LEN 字符"))
        if (t.any { Character.isISOControl(it) }) return Result.failure(IllegalArgumentException("标题不能包含控制字符"))
        return Result.success(t)
    }

    private fun normalizeTags(raw: List<String>): Result<List<String>> {
        val cleaned = raw.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.size > MAX_TAGS) return Result.failure(IllegalArgumentException("标签数量不能超过 $MAX_TAGS 个"))
        for (t in cleaned) {
            if (t.length > MAX_TAG_LEN) return Result.failure(IllegalArgumentException("单个标签长度不能超过 $MAX_TAG_LEN 字符"))
            if (t.any { Character.isISOControl(it) }) return Result.failure(IllegalArgumentException("标签不能包含控制字符"))
        }
        return Result.success(cleaned)
    }

    // ── 智能集合（AND 语义、重启持久化） ─────────────────────────────────────────

    fun saveSmartCollection(name: String, filter: SmartFilter, collectionId: String? = null): Result<SmartCollection> {
        val cleanName = name.trim()
        if (cleanName.isBlank() || cleanName.length > 60) return Result.failure(IllegalArgumentException("集合名称需为 1~60 个字符"))
        filter.minRating?.let { if (it !in 0..5) return Result.failure(IllegalArgumentException("最低评分需在 0~5 之间")) }
        filter.maxRating?.let { if (it !in 0..5) return Result.failure(IllegalArgumentException("最高评分需在 0~5 之间")) }
        if (filter.minRating != null && filter.maxRating != null && filter.minRating > filter.maxRating) {
            return Result.failure(IllegalArgumentException("最低评分不能大于最高评分"))
        }
        val normalizedFilter = filter.copy(tags = normalizeTags(filter.tags).getOrThrow())
        val now = System.currentTimeMillis()
        if (collectionId == null) {
            val id = UUID.randomUUID().toString()
            db.execute(
                "INSERT INTO smart_collections(collection_id, name, rules_json, created_at_ms, updated_at_ms) VALUES(?,?,?,?,?)",
                id, cleanName, json.encodeToString(normalizedFilter), now, now,
            )
            return Result.success(SmartCollection(id, cleanName, normalizedFilter, now, now))
        } else {
            val exists = db.queryFirstOrNull("SELECT created_at_ms FROM smart_collections WHERE collection_id=?", collectionId)
                ?: return Result.failure(IllegalArgumentException("智能集合不存在"))
            db.execute(
                "UPDATE smart_collections SET name=?, rules_json=?, updated_at_ms=? WHERE collection_id=?",
                cleanName, json.encodeToString(normalizedFilter), now, collectionId,
            )
            return Result.success(SmartCollection(collectionId, cleanName, normalizedFilter, exists.long("created_at_ms"), now))
        }
    }

    fun listSmartCollections(): List<SmartCollection> =
        db.queryRows("SELECT * FROM smart_collections ORDER BY created_at_ms ASC").map { r ->
            val filter = json.decodeFromString(SmartFilter.serializer(), r.str("rules_json"))
            SmartCollection(r.str("collection_id"), r.str("name"), filter, r.long("created_at_ms"), r.long("updated_at_ms"))
        }

    fun deleteSmartCollection(collectionId: String) {
        db.execute("DELETE FROM smart_collections WHERE collection_id=?", collectionId)
    }

    fun querySmartCollection(collectionId: String): List<WorkSummary> {
        val c = listSmartCollections().firstOrNull { it.collectionId == collectionId } ?: return emptyList()
        return queryByFilter(c.filter)
    }

    /** AND 语义查询：参数化 SQL 粗筛 + Kotlin 精确核对标签集合，保证结果与 [matchesFilterInMemory] 一致。 */
    fun queryByFilter(filter: SmartFilter): List<WorkSummary> {
        val where = StringBuilder("1=1")
        val args = ArrayList<Any>()
        if (filter.hidden != null) {
            where.append(" AND hidden=?"); args.add(if (filter.hidden) 1 else 0)
        } else {
            where.append(" AND hidden=0")
        }
        if (!filter.includeRemoved) where.append(" AND removed=0")
        if (filter.minRating != null) { where.append(" AND rating>=?"); args.add(filter.minRating) }
        if (filter.maxRating != null) { where.append(" AND rating<=?"); args.add(filter.maxRating) }
        if (filter.hasCode == true) where.append(" AND code IS NOT NULL AND code!=''")
        if (filter.hasCode == false) where.append(" AND (code IS NULL OR code='')")
        if (filter.hasScript == true) where.append(" AND (has_script=1 OR script_count>0)")
        if (filter.hasScript == false) where.append(" AND has_script=0 AND script_count=0")
        if (filter.format != null) {
            where.append(" AND EXISTS (SELECT 1 FROM tracks t WHERE t.instance_id=works.instance_id AND t.ext=?)")
            args.add(filter.format.lowercase(java.util.Locale.ROOT))
        }
        // 标签用 LIKE 预筛缩小候选（转义 LIKE 通配符），随后 Kotlin 精确比对防止子串误配
        for (tag in filter.tags) {
            val esc = tag.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            where.append(" AND tags_json LIKE ? ESCAPE '\\'")
            args.add("%\"" + esc + "\"%")
        }
        val candidates = db.queryRows("SELECT * FROM works WHERE $where ORDER BY folder_name", *args.toTypedArray()).map { mappers.mapWork(it) }
        return candidates.filter { matchesFilterInMemory(it, filter) }
    }

    fun matchesFilterInMemory(w: WorkSummary, filter: SmartFilter): Boolean {
        if (!filter.includeRemoved && w.removed) return false
        if (filter.hidden == null && w.hidden) return false
        if (filter.hidden != null && w.hidden != filter.hidden) return false
        if (filter.minRating != null && w.rating < filter.minRating) return false
        if (filter.maxRating != null && w.rating > filter.maxRating) return false
        if (filter.hasCode == true && w.code.isNullOrBlank()) return false
        if (filter.hasCode == false && !w.code.isNullOrBlank()) return false
        if (filter.hasScript == true && !(w.hasScript || w.scriptCount > 0)) return false
        if (filter.hasScript == false && (w.hasScript || w.scriptCount > 0)) return false
        if (filter.format != null && filter.format.lowercase() !in w.formats.map { it.lowercase() }) return false
        if (!filter.tags.all { it in w.tags }) return false
        return true
    }

    // ── 批量白名单：先预览再逐项执行并报告逐项结果 ─────────────────────────────────

    fun previewBatch(instanceIds: List<String>, op: BatchOperation): BatchPreview {
        validateBatchOp(op)
        val distinctIds = instanceIds.distinct()
        val found = distinctIds.mapNotNull { library.getWork(it) }
        val label = batchLabel(op)
        val token = UUID.randomUUID().toString()
        synchronized(batchTokens) {
            if (batchTokens.size > 200) {
                val iter = batchTokens.entries.iterator()
                var toDrop = batchTokens.size - 200
                while (toDrop-- > 0 && iter.hasNext()) { iter.next(); iter.remove() }
            }
            batchTokens[token] = label to found.map { it.instanceId }
        }
        return BatchPreview(token, label, found, distinctIds.size - found.size)
    }

    fun executeBatch(
        previewToken: String,
        op: BatchOperation,
        failureInjector: ((String) -> Unit)? = null,
    ): Result<BatchResult> {
        validateBatchOp(op)
        val stored = synchronized(batchTokens) { batchTokens.remove(previewToken) }
            ?: return Result.failure(IllegalArgumentException("批量预览已过期或不存在，请重新预览确认"))
        if (stored.first != batchLabel(op)) {
            return Result.failure(IllegalArgumentException("执行操作与预览时不一致，已拒绝执行"))
        }
        val outcomes = ArrayList<BatchItemOutcome>()
        for (iid in stored.second) {
            val w = library.getWork(iid)
            val title = w?.title ?: iid
            try {
                failureInjector?.invoke(iid)
                val r = applySingleBatchOp(iid, op)
                if (r.isSuccess) {
                    outcomes.add(BatchItemOutcome(iid, title, true, "完成"))
                } else {
                    outcomes.add(BatchItemOutcome(iid, title, false, r.exceptionOrNull()?.message ?: "失败"))
                }
            } catch (t: Throwable) {
                outcomes.add(BatchItemOutcome(iid, title, false, t.message ?: "异常"))
            }
        }
        val okCount = outcomes.count { it.success }
        return Result.success(BatchResult(outcomes.size, okCount, outcomes.size - okCount, outcomes))
    }

    private fun applySingleBatchOp(instanceId: String, op: BatchOperation): Result<WorkSummary> = when (op) {
        is BatchOperation.AddTags -> addTags(instanceId, op.tags)
        is BatchOperation.RemoveTags -> removeTags(instanceId, op.tags)
        is BatchOperation.SetRating -> setRating(instanceId, op.rating)
        is BatchOperation.SetHidden -> setHidden(instanceId, op.hidden)
        BatchOperation.MoveOutOfLibrary -> moveOutOfLibrary(instanceId)
        BatchOperation.RestoreToLibrary -> restoreToLibrary(instanceId)
    }

    private fun validateBatchOp(op: BatchOperation) {
        when (op) {
            is BatchOperation.AddTags -> require(normalizeTags(op.tags).isSuccess) { "标签参数不合法" }
            is BatchOperation.RemoveTags -> require(normalizeTags(op.tags).isSuccess) { "标签参数不合法" }
            is BatchOperation.SetRating -> require(op.rating in 0..5) { "评分需在 0~5 之间" }
            is BatchOperation.SetHidden, BatchOperation.MoveOutOfLibrary, BatchOperation.RestoreToLibrary -> Unit
        }
    }

    private fun batchLabel(op: BatchOperation): String = when (op) {
        is BatchOperation.AddTags -> "添加标签(${op.tags.joinToString(",")})"
        is BatchOperation.RemoveTags -> "移除标签(${op.tags.joinToString(",")})"
        is BatchOperation.SetRating -> "设置评分为 ${op.rating} 星"
        is BatchOperation.SetHidden -> if (op.hidden) "隐藏作品" else "取消隐藏"
        BatchOperation.MoveOutOfLibrary -> "移出曲库（可恢复，不删除文件）"
        BatchOperation.RestoreToLibrary -> "恢复到曲库"
    }

    // ── 单作品回收站删除（唯一改动用户源文件的操作） ─────────────────────────────

    fun previewDeleteToRecycleBin(instanceId: String): RecycleDeletePreview {
        val w = library.getWork(instanceId)
        if (w == null) {
            return RecycleDeletePreview(instanceId, "", 0L, "", 0, 0L, emptyList(), false, false, "作品不存在")
        }
        val rootId = w.rootId
        val relDir = w.relDir.replace('\\', '/').trim('/')
        var fileCount = 0
        var totalBytes = 0L
        val nonWhitelist = ArrayList<NonWhitelistFile>()

        var blocked: String? = null
        val mod = library.canModifyFiles(rootId)
        if (!mod.first) blocked = mod.second ?: "当前禁止文件操作"
        if (blocked == null && library.isScanning) blocked = "扫描正在进行中，请等待扫描结束后再删除"
        if (blocked == null && isInstancePlaying(instanceId)) blocked = "该作品正在播放中，请先停止或切换播放其他作品"
        if (blocked == null) {
            val playingTrack = library.listTracks(instanceId).firstOrNull { isTrackPlaying(it.trackId) }
            if (playingTrack != null) blocked = "该作品有曲目正在播放中，请先暂停或切换播放"
        }
        if (relDir.isBlank()) {
            blocked = "作品目录与曲库根目录重合，拒绝删除曲库根本身；请仅删除具体作品子目录"
        }

        val rootAbs = library.rootAbsForInternalCheck(rootId)
        val workAbs = rootAbs?.let { WinPath.resolveWin(it, relDir) }

        if (blocked == null && rootAbs != null && workAbs != null) {
            if (!WinPath.isSafelyInsideRoot(rootAbs, workAbs, allowRootItself = false)) {
                blocked = "目标目录不在曲库根之内，拒绝删除"
            } else {
                val rootPath = Paths.get(rootAbs)
                val workPath = Paths.get(workAbs)
                if (WinPath.isReparsePoint(workPath) || WinPath.hasReparseInChain(rootAbs, relDir)) {
                    blocked = "目录链包含符号链接/重解析点（Junction），为避免误删链接目标已拒绝删除"
                } else if (!File(workAbs).isDirectory) {
                    blocked = "作品目录当前不存在或不可访问"
                } else {
                    // 嵌套其他 instanceId 目录检测（双向祖先/子孙重叠均拒绝，避免误伤其它已索引作品）
                    val overlap = db.queryFirstOrNull(
                        """SELECT instance_id, rel_dir FROM works
                           WHERE root_id=? AND instance_id!=?
                             AND (LOWER(rel_dir)=LOWER(?) OR LOWER(rel_dir) LIKE LOWER(?) || '/%' OR LOWER(?) LIKE LOWER(rel_dir) || '/%')
                           LIMIT 1""",
                        rootId, instanceId, relDir, relDir, relDir,
                    )
                    if (overlap != null) {
                        blocked = "该目录与另一已索引作品（${overlap.str("rel_dir")}）存在嵌套重叠，为保护其他作品数据已拒绝整目录删除；请使用「移出曲库」"
                    }
                }
            }
        }

        if (blocked == null && workAbs != null && File(workAbs).isDirectory) {
            try {
                val workRootPath = Paths.get(workAbs)
                var reparseInside = false
                Files.walkFileTree(workRootPath, object : java.nio.file.SimpleFileVisitor<Path>() {
                    override fun preVisitDirectory(dir: Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                        if (dir != workRootPath && WinPath.isReparsePoint(dir)) {
                            reparseInside = true
                            return java.nio.file.FileVisitResult.TERMINATE
                        }
                        return java.nio.file.FileVisitResult.CONTINUE
                    }
                    override fun visitFile(file: Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                        if (WinPath.isReparsePoint(file)) {
                            reparseInside = true
                            return java.nio.file.FileVisitResult.TERMINATE
                        }
                        val name = file.fileName.toString()
                        val rel = (relDir + "/" + rootRelativeInsideWork(workRootPath, file)).replace('\\', '/')
                        val size = runCatching { attrs.size() }.getOrDefault(0L)
                        fileCount++
                        totalBytes += size
                        val ext = name.substringAfterLast('.', "").lowercase()
                        if (ext !in WORK_FILE_WHITELIST) {
                            nonWhitelist.add(NonWhitelistFile(rel, size))
                        }
                        return java.nio.file.FileVisitResult.CONTINUE
                    }
                })
                if (reparseInside && blocked == null) {
                    blocked = "作品目录内部包含重解析点/Junction，为防止删除链接目标已拒绝整目录删除"
                }
            } catch (e: Exception) {
                blocked = "遍历作品目录失败：${e.message}"
            }
        }

        val needExtra = nonWhitelist.isNotEmpty()
        return RecycleDeletePreview(
            instanceId = instanceId,
            workTitle = w.title,
            revision = w.revision,
            relDir = relDir,
            fileCount = fileCount,
            totalBytes = totalBytes,
            nonWhitelistFiles = nonWhitelist.sortedBy { it.relPath },
            requiresExtraConfirmation = needExtra,
            canProceed = blocked == null,
            blockedReason = blocked,
        )
    }

    fun executeRecycleDelete(
        preview: RecycleDeletePreview,
        extraConfirmed: Boolean,
        recycleBin: RecycleBinExecutor,
    ): RecycleDeleteResult {
        // 每次执行前重新实时预检，不信任过期快照
        val fresh = previewDeleteToRecycleBin(preview.instanceId)
        if (!fresh.canProceed) {
            return RecycleDeleteResult(false, fresh.blockedReason ?: "当前不允许删除", indexRemoved = false, recycled = false)
        }
        if (fresh.revision != preview.revision) {
            return RecycleDeleteResult(false, "作品资料或目录状态在预览后发生变化，请重新预览确认", indexRemoved = false, recycled = false)
        }
        if (fresh.requiresExtraConfirmation && !extraConfirmed) {
            return RecycleDeleteResult(false, "目录包含 ${fresh.nonWhitelistFiles.size} 个非媒体/台本白名单文件，需用户显式二次确认", indexRemoved = false, recycled = false)
        }
        val targetRootId = db.queryFirstOrNull("SELECT root_id FROM works WHERE instance_id=?", fresh.instanceId)?.str("root_id")
            ?: return RecycleDeleteResult(false, "作品已不在索引中", indexRemoved = false, recycled = false)
        val rootAbs = library.rootAbsForInternalCheck(targetRootId)
            ?: return RecycleDeleteResult(false, "根路径映射缺失", indexRemoved = false, recycled = false)
        val workAbs = WinPath.resolveWin(rootAbs, fresh.relDir)
        if (!WinPath.isSafelyInsideRoot(rootAbs, workAbs, allowRootItself = false)) {
            return RecycleDeleteResult(false, "目标目录越界，已拒绝", indexRemoved = false, recycled = false)
        }

        val outcome = recycleBin.moveToRecycleBin(Paths.get(workAbs))
        if (!outcome.success) {
            // 绝不回退永久删除，绝不修改索引
            return RecycleDeleteResult(false, "移入回收站未完成，文件与索引均未变动：${outcome.message}", indexRemoved = false, recycled = false)
        }
        if (File(workAbs).exists()) {
            return RecycleDeleteResult(false, "回收站接口返回成功但源目录仍存在，已保留索引以防数据不一致", indexRemoved = false, recycled = false)
        }

        val now = System.currentTimeMillis()
        db.inTransaction {
            val tids = db.queryRows("SELECT track_id FROM tracks WHERE instance_id=?", fresh.instanceId).map { it.str("track_id") }
            for (tid in tids) {
                db.execute("DELETE FROM track_scripts WHERE track_id=?", tid)
                db.execute("DELETE FROM track_manual_script WHERE track_id=?", tid)
                db.execute("DELETE FROM progress WHERE track_id=?", tid)
                db.execute("DELETE FROM reading_positions WHERE track_id=?", tid)
                db.execute("DELETE FROM calibration WHERE track_id=?", tid)
                db.execute("DELETE FROM bookmarks WHERE track_id=?", tid)
            }
            db.execute("DELETE FROM tracks WHERE instance_id=?", fresh.instanceId)
            db.execute("DELETE FROM works WHERE instance_id=?", fresh.instanceId)
            db.execute("DELETE FROM file_snapshots WHERE root_id=? AND LOWER(rel_path) LIKE LOWER(?) || '/%'", targetRootId, fresh.relDir)
        }
        return RecycleDeleteResult(true, "已将作品目录移入回收站并更新索引（如需找回可在 Windows 回收站还原后重新扫描）", indexRemoved = true, recycled = true)
    }

    private fun rootRelativeInsideWork(workRoot: Path, file: Path): String {
        return workRoot.relativize(file).toString().replace('\\', '/')
    }

    companion object {
        const val MAX_TITLE_LEN = 120
        const val MAX_INTRO_LEN = 4000
        const val MAX_TAGS = 30
        const val MAX_TAG_LEN = 24

        /** 媒体音轨、视频容器、8 种台本与封面图片扩展名白名单；其余扩展名必须列入非白名单预览。 */
        val WORK_FILE_WHITELIST: Set<String> = setOf(
            "mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "wma", "ape",
            "mp4", "mkv", "webm", "mov", "m4v", "ts",
            "txt", "md", "lrc", "srt", "vtt", "ass", "docx", "pdf",
            "jpg", "jpeg", "png", "webp", "bmp",
        )
    }
}
