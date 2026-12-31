package com.kiite.desktop.data

import com.kiite.desktop.platform.VolumeInfo
import com.kiite.desktop.platform.VolumeProbe
import com.kiite.desktop.platform.WinPath
import java.util.UUID

/**
 * 本地路径映射表与 `core` 防腐边界（计划书 3.4）：
 * 唯一持久化 `RootId ↔ 本机绝对 Win32 路径` 的地方。
 * 其他业务 Repository 与对外模型只拿 `RootId`/`instanceId`/`TrackId` + 相对路径。
 *
 * 注意：标记 `internal` 的方法只供本进程内 Library / Script / Playback / Backup 的适配边界调用，
 * 绝不传入 UI State、日志或任何未来契约 DTO。
 */
class PathMappingStore(private val db: Database) {

    fun upsertRoot(rootId: String, rootAbsWin: String, volume: VolumeInfo, nowMs: Long = System.currentTimeMillis()): RootRecord {
        val norm = WinPath.normalizeWin32(rootAbsWin)
        val displayName = java.io.File(norm.trimEnd('\\')).name.ifBlank { volume.label.ifBlank { "曲库" } }
        db.inTransaction {
            db.execute("INSERT OR IGNORE INTO roots(root_id, display_name, volume_serial, volume_type, created_at_ms) VALUES(?,?,?,?,?)",
                rootId, displayName, volume.serialNumber, volume.driveType, nowMs)
            db.execute("UPDATE roots SET display_name=?, volume_serial=?, volume_type=? WHERE root_id=?",
                displayName, volume.serialNumber, volume.driveType, rootId)
            db.execute("INSERT OR REPLACE INTO path_map(root_id, abs_path, abs_key) VALUES(?,?,?)",
                rootId, norm, WinPath.caseFoldKey(norm))
        }
        return RootRecord(rootId, displayName, volume.serialNumber, volume.driveType, nowMs)
    }

    fun getRoot(rootId: String): RootRecord? {
        return db.queryFirstOrNull("SELECT * FROM roots WHERE root_id=?", rootId)?.let(::mapRoot)
    }

    fun listRoots(): List<RootRecord> = db.queryRows("SELECT * FROM roots ORDER BY created_at_ms").map(::mapRoot)

    internal fun internalAbsRoot(rootId: String): String? =
        db.queryFirstOrNull("SELECT abs_path FROM path_map WHERE root_id=?", rootId)?.str("abs_path")

    internal fun internalAbsPath(rootId: String, relPath: String): String =
        WinPath.resolveWin(internalAbsRoot(rootId) ?: error("曲库根未登记"), relPath)

    internal fun internalAbsTrackPath(trackId: String): String? {
        val row = db.queryFirstOrNull(
            "SELECT r.root_id AS root_id, t.rel_path AS rel_path FROM tracks t JOIN path_map r ON r.root_id=t.root_id WHERE t.track_id=?",
            trackId,
        ) ?: return null
        return internalAbsPath(row.str("root_id"), row.str("rel_path"))
    }

    internal fun internalAbsInstanceDir(instanceId: String): String? {
        val row = db.queryFirstOrNull(
            "SELECT r.root_id AS root_id, w.rel_dir AS rel_dir FROM works w JOIN path_map r ON r.root_id=w.root_id WHERE w.instance_id=?",
            instanceId,
        ) ?: return null
        return internalAbsPath(row.str("root_id"), row.str("rel_dir"))
    }

    internal fun internalAbsRelDirAbsRoot(rootId: String): String? = internalAbsRoot(rootId)

    fun findRootByAbsPath(rootAbsWin: String): RootRecord? {
        val key = WinPath.caseFoldKey(WinPath.normalizeWin32(rootAbsWin))
        val id = db.queryFirstOrNull("SELECT root_id FROM path_map WHERE abs_key=?", key)?.str("root_id")
            ?: return null
        return getRoot(id)
    }

    fun recordPathConflict(rootId: String, firstRel: String, secondRel: String, absKey: String) {
        val first = WinPath.validateRelPath(firstRel)
        val second = WinPath.validateRelPath(secondRel)
        // 双向去重检查
        val existing = db.queryFirstOrNull(
            "SELECT conflict_id FROM path_conflicts WHERE root_id=? AND abs_key=? AND ((first_rel=? AND second_rel=?) OR (first_rel=? AND second_rel=?))",
            rootId, absKey, first, second, second, first,
        )
        if (existing == null) {
            db.execute(
                "INSERT INTO path_conflicts(conflict_id, root_id, abs_key, first_rel, second_rel, detected_at_ms) VALUES(?,?,?,?,?,?)",
                UUID.randomUUID().toString(), rootId, absKey, first, second, System.currentTimeMillis(),
            )
        }
    }

    fun listPathConflicts(rootId: String): List<Triple<String, String, String>> =
        db.queryRows("SELECT first_rel, second_rel, conflict_id FROM path_conflicts WHERE root_id=? ORDER BY detected_at_ms", rootId)
            .map { Triple(it.str("conflict_id"), it.str("first_rel"), it.str("second_rel")) }

    fun updateRootPathForRebind(rootId: String, newAbsWin: String, volume: VolumeInfo) {
        val norm = WinPath.normalizeWin32(newAbsWin)
        db.inTransaction {
            db.execute("INSERT OR REPLACE INTO path_map(root_id, abs_path, abs_key) VALUES(?,?,?)",
                rootId, norm, WinPath.caseFoldKey(norm))
            val name = java.io.File(norm.trimEnd('\\')).name.ifBlank { volume.label }
            db.execute("UPDATE roots SET display_name=?, volume_serial=?, volume_type=? WHERE root_id=?",
                name, volume.serialNumber, volume.driveType, rootId)
        }
    }

    private fun mapRoot(r: ResultSetRow) = RootRecord(
        rootId = r.str("root_id"),
        displayName = r.str("display_name"),
        volumeSerial = r.strOrNull("volume_serial"),
        volumeType = r.str("volume_type"),
        createdAtMs = r.long("created_at_ms"),
    )
}
