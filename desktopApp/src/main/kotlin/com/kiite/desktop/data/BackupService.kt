package com.kiite.desktop.data

import com.kiite.desktop.platform.AppLogger
import java.io.File
import java.security.MessageDigest
import java.sql.DriverManager
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

@Serializable
data class ManifestFileEntry(
    val name: String,
    val size: Long,
    val sha256: String,
)

@Serializable
data class BackupManifest(
    val formatVersion: Int = 1,
    val schemaVersion: Int,
    val appVersion: String,
    val createdAtMs: Long,
    val deviceId: String,
    val unencrypted: Boolean = true,
    val containsLocalPaths: Boolean = true,
    val files: List<ManifestFileEntry>,
)

data class BackupPreview(
    val token: String,
    val createdAtMs: Long,
    val appVersion: String,
    val schemaVersion: Int,
    val currentSchemaVersion: Int,
    val counts: Map<String, Long>,
    val warnings: List<String>,
    val containsLocalPaths: Boolean = true,
)

data class RestoreOutcome(
    val success: Boolean,
    val rolledBack: Boolean,
    val message: String,
    val requiresRootRebind: Boolean = false,
    val rebindHintCount: Int = 0,
)

/**
 * 单文件 `.zip` 备份与「整机覆盖恢复 + 恢复前快照回滚」（计划书 3.4 / 7.5）。
 * 模式 V1 唯一：覆盖恢复，不做跨机字段级合并。绝不写入源媒体文件。
 */
class BackupService(
    private val db: Database,
    private val settings: SettingsStore,
    private val backupWorkDir: File,
    private val appVersion: String,
    private val log: AppLogger? = null,
) {
    private val json = Json { encodeDefaults = true; prettyPrint = true; ignoreUnknownKeys = false }
    private val previewCache = LinkedHashMap<String, File>()

    @Volatile
    var writePaused: Boolean = false
        private set

    fun exportBackup(targetZip: File): File {
        require(targetZip.extension.equals("zip", ignoreCase = true)) { "备份目标必须是 .zip 文件" }
        require(!targetZip.isDirectory) { "备份目标是文件不是目录" }
        synchronized(db.lock) {
            check(!writePaused) { "已有备份/恢复任务进行中" }
            writePaused = true
            val tmpDir = File(backupWorkDir, "export-" + UUID.randomUUID().toString()).apply { mkdirs() }
            try {
                db.checkpointFull()
                val snapshot = File(tmpDir, "snapshot.db")
                db.vacuumInto(snapshot)
                val settingsObj = settings.toBackupJsonObject()
                val settingsText = json.encodeToString(JsonObject.serializer(), settingsObj)
                val settingsFile = File(tmpDir, "settings.json").apply { writeText(settingsText, Charsets.UTF_8) }

                val files = listOf(snapshot, settingsFile).map { f ->
                    ManifestFileEntry(f.name, f.length(), sha256(f))
                }
                val manifest = BackupManifest(
                    schemaVersion = db.schemaVersion(),
                    appVersion = appVersion,
                    createdAtMs = System.currentTimeMillis(),
                    deviceId = readDeviceId(),
                    files = files,
                )
                val manifestFile = File(tmpDir, "manifest.json").apply {
                    writeText(json.encodeToString(BackupManifest.serializer(), manifest), Charsets.UTF_8)
                }

                targetZip.parentFile?.mkdirs()
                val tmpZip = File(targetZip.parentFile, targetZip.name + ".partial")
                if (tmpZip.exists()) tmpZip.delete()
                ZipOutputStream(tmpZip.outputStream().buffered()).use { zos ->
                    for (f in listOf(manifestFile, snapshot, settingsFile)) {
                        zos.putNextEntry(ZipEntry(f.name))
                        f.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
                if (targetZip.exists()) targetZip.delete()
                if (!tmpZip.renameTo(targetZip)) {
                    java.nio.file.Files.move(tmpZip.toPath(), targetZip.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                }
                // 旁车 SHA-256 方便用户在 Releases/本地核对备份包完整性
                File(targetZip.absolutePath + ".sha256").writeText("${sha256(targetZip)}  ${targetZip.name}\n", Charsets.UTF_8)
                log?.info("Backup", "导出备份完成 size=${targetZip.length()}")
                return targetZip
            } finally {
                tmpDir.deleteRecursively()
                writePaused = false
            }
        }
    }

    /** 校验 zip 与逐文件 SHA-256、schema 兼容性、SQLite 完整性与设置白名单，返回预览（含覆盖与非合并警告）。 */
    fun preview(sourceZip: File): BackupPreview {
        val staged = stageAndVerify(sourceZip)
        previewCache.values.removeIf { it.isFile && !it.exists() }
        synchronized(previewCache) {
            if (previewCache.size > 4) {
                val first = previewCache.keys.first()
                previewCache.remove(first)?.delete()
            }
            val token = UUID.randomUUID().toString()
            previewCache[token] = staged
            val manifest = readManifest(staged)
            val snapDb = File(staged, "snapshot.db")
            val counts = readSnapshotCounts(snapDb)
            val settingsObj = readSettingsObject(staged)
            settings.checkWhitelist(settingsObj)
            return BackupPreview(
                token = token,
                createdAtMs = manifest.createdAtMs,
                appVersion = manifest.appVersion,
                schemaVersion = manifest.schemaVersion,
                currentSchemaVersion = db.currentSchemaVersion,
                counts = counts,
                warnings = listOf(
                    "本备份未加密，包含本机曲库路径映射（绝对路径只用于同机恢复）。",
                    "恢复模式为「整机覆盖恢复」：当前本地索引、进度、书签、标签、收藏规则将被备份内容覆盖，不做字段级合并。",
                    "若备份记录的本机曲库路径在当前机器已不存在（换机或盘符变化），恢复后需重新指定根目录并重定位，绝不直接套用旧绝对路径。",
                ),
            )
        }
    }

    fun consumePreview(token: String): File? {
        synchronized(previewCache) { return previewCache.remove(token) }
    }

    /**
     * 覆盖恢复：执行前再次校验预览文件 → `VACUUM INTO` 恢复前快照 → 关闭连接替换 DB → 重开完整性/条数校验 → 失败回滚。
     * [failureInjector] 仅供故障注入测试在 `"afterReplace"` / `"beforeVerify"` 等阶段抛异常验证回滚。
     */
    fun restoreByToken(token: String, failureInjector: ((String) -> Unit)? = null): RestoreOutcome {
        val staged = consumePreview(token) ?: return RestoreOutcome(false, false, "备份预览已过期，请重新选择备份文件校验。")
        return try {
            restoreStaged(staged, failureInjector)
        } finally {
            staged.deleteRecursively()
        }
    }

    fun restoreDirect(sourceZip: File, failureInjector: ((String) -> Unit)? = null): RestoreOutcome {
        val staged = stageAndVerify(sourceZip)
        return try {
            restoreStaged(staged, failureInjector)
        } finally {
            staged.deleteRecursively()
        }
    }

    private fun restoreStaged(staged: File, failureInjector: ((String) -> Unit)?): RestoreOutcome {
        val manifest = readManifest(staged)
        require(manifest.schemaVersion <= db.currentSchemaVersion) { "备份 schema 过新" }
        val snapDb = File(staged, "snapshot.db")
        val expectedCounts = readSnapshotCounts(snapDb)
        val settingsObj = readSettingsObject(staged)
        settings.checkWhitelist(settingsObj)

        val currentCounts = currentCounts()
        val preSnapshotDir = File(backupWorkDir, "restore-rollback-" + System.currentTimeMillis()).apply { mkdirs() }
        val preSnapshot = File(preSnapshotDir, "pre-restore.db")
        val settingsBefore = settings.toBackupJsonObject()

        synchronized(db.lock) {
            db.checkpointFull()
            db.vacuumInto(preSnapshot)
        }

        val dbPath = db.dbFile
        writePaused = true
        var replaced = false
        try {
            // 关闭旧连接（含可能残留 WAL），原子替换数据库文件
            synchronized(db.lock) { db.close() }
            clearWalAndShm(dbPath)
            val incomingTmp = File(dbPath.parentFile, dbPath.name + ".restore-in")
            snapDb.copyTo(incomingTmp, overwrite = true)
            java.nio.file.Files.move(
                incomingTmp.toPath(), dbPath.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            )
            replaced = true
            failureInjector?.invoke("afterReplace")

            db.open()
            failureInjector?.invoke("beforeVerify")
            val integrity = db.integrityCheck()
            check(integrity == "ok") { "恢复后数据库完整性检查失败：$integrity" }
            val afterCounts = currentCounts()
            check(afterCounts["works"] == expectedCounts["works"] && afterCounts["tracks"] == expectedCounts["tracks"]) {
                "恢复后记录条数与备份预览不一致"
            }
            settings.applyBackupJsonObject(settingsObj)
            settings.update { it.copy(rootId = db.queryFirstOrNull("SELECT root_id FROM roots ORDER BY created_at_ms LIMIT 1")?.str("root_id")) }

            val offlineRoots = db.queryRows("SELECT root_id FROM roots").count { r ->
                val abs = rootAbsFromDb(r.str("root_id"))
                abs == null || !File(abs).isDirectory
            }
            return RestoreOutcome(
                success = true,
                rolledBack = false,
                message = if (offlineRoots > 0) "已覆盖恢复备份数据；检测到原曲库根路径在本机不存在，需重新指定根目录后再扫描。"
                    else "已覆盖恢复备份数据（同机路径映射保持有效）。",
                requiresRootRebind = offlineRoots > 0,
                rebindHintCount = offlineRoots,
            )
        } catch (t: Throwable) {
            log?.error("Backup", "恢复失败，执行快照回滚", t)
            var rolledBack = false
            try {
                synchronized(db.lock) { db.close() }
                clearWalAndShm(dbPath)
                File(preSnapshot.parentFile, preSnapshot.name).copyTo(dbPath, overwrite = true)
                db.open()
                check(db.integrityCheck() == "ok")
                settings.applyBackupJsonObject(settingsBefore)
                rolledBack = true
            } catch (rbErr: Throwable) {
                log?.error("Backup", "回滚亦失败", rbErr)
            }
            return RestoreOutcome(
                success = false,
                rolledBack = rolledBack,
                message = if (rolledBack) "恢复失败已自动回滚到恢复前状态：${t.message ?: t.javaClass.simpleName}"
                    else "恢复失败且自动回滚异常，请用恢复前快照手动恢复：${preSnapshot.absolutePath}",
            )
        } finally {
            writePaused = false
            preSnapshotDir.deleteRecursively()
        }
    }

    private fun rootAbsFromDb(rootId: String): String? =
        db.queryFirstOrNull("SELECT abs_path FROM path_map WHERE root_id=?", rootId)?.str("abs_path")

    private fun clearWalAndShm(dbPath: File) {
        File(dbPath.absolutePath + "-wal").delete()
        File(dbPath.absolutePath + "-shm").delete()
    }

    private fun stageAndVerify(sourceZip: File): File {
        require(sourceZip.isFile && sourceZip.name.endsWith(".zip", ignoreCase = true)) { "不是有效的 .zip 备份文件" }
        val staged = File(backupWorkDir, "stage-" + UUID.randomUUID().toString()).apply { mkdirs() }
        try {
            val manifestBytes = ZipFile(sourceZip).use { zip ->
                val names = zip.entries().toList().map { it.name }
                require(names.toSet().containsAll(ALLOWED_ENTRIES)) { "备份缺少必要文件：${ALLOWED_ENTRIES - names.toSet()}" }
                require(names.size == ALLOWED_ENTRIES.size && names.toSet() == ALLOWED_ENTRIES) {
                    "备份包含未声明或多余文件条目"
                }
                for (n in names) {
                    require(n in ALLOWED_ENTRIES && !n.contains('\\') && !n.contains("..")) { "非法备份条目路径：$n" }
                }
                zip.getInputStream(zip.getEntry("manifest.json")).use { it.readBytes() }
            }
            File(staged, "manifest.json").writeBytes(manifestBytes)
            val manifest = json.decodeFromString(BackupManifest.serializer(), manifestBytes.toString(Charsets.UTF_8))
            require(manifest.formatVersion == 1) { "不支持的备份格式版本 ${manifest.formatVersion}" }
            require(manifest.schemaVersion <= db.currentSchemaVersion) { "备份 schema 版本 ${manifest.schemaVersion} 高于当前应用支持的 ${db.currentSchemaVersion}，请先升级 Kiite" }
            require(manifest.files.map { it.name }.toSet() == setOf("snapshot.db", "settings.json") && manifest.files.size == 2) {
                "manifest 文件清单不合法"
            }

            ZipFile(sourceZip).use { zip ->
                for (mf in manifest.files) {
                    val entry = zip.getEntry(mf.name) ?: error("缺少条目 ${mf.name}")
                    val out = File(staged, mf.name)
                    zip.getInputStream(entry).use { input -> out.outputStream().use { output -> input.copyTo(output) } }
                    require(out.length() == mf.size) { "${mf.name} 文件大小与 manifest 不符（文件被截断或篡改）" }
                    require(sha256(out) == mf.sha256) { "${mf.name} SHA-256 校验失败（文件已损坏或被篡改）" }
                }
            }

            // 深度校验 snapshot.db 的 schemaVersion 与 manifest 一致 + integrity_check + 表结构可读
            val snapDb = File(staged, "snapshot.db")
            openReadOnlyDb(snapDb).use { conn ->
                conn.createStatement().use { st ->
                    st.executeQuery("PRAGMA user_version").use { rs ->
                        rs.next()
                        require(rs.getInt(1) == manifest.schemaVersion) { "snapshot.db 版本与 manifest 声明不一致" }
                    }
                    st.executeQuery("PRAGMA integrity_check").use { rs ->
                        require(rs.next() && rs.getString(1) == "ok") { "备份内数据库文件已损坏" }
                    }
                }
            }
            readSnapshotCounts(snapDb)
            settings.checkWhitelist(readSettingsObject(staged))
            return staged
        } catch (t: Throwable) {
            staged.deleteRecursively()
            throw IllegalArgumentException("备份校验未通过：${t.message ?: t.javaClass.simpleName}", t)
        }
    }

    private fun readManifest(staged: File): BackupManifest =
        json.decodeFromString(BackupManifest.serializer(), File(staged, "manifest.json").readText(Charsets.UTF_8))

    private fun readSettingsObject(staged: File): JsonObject {
        val el = json.parseToJsonElement(File(staged, "settings.json").readText(Charsets.UTF_8))
        return el as? JsonObject ?: throw IllegalArgumentException("settings.json 不是 JSON 对象")
    }

    private fun readSnapshotCounts(snapDb: File): Map<String, Long> {
        return openReadOnlyDb(snapDb).use { conn ->
            val tables = listOf("works", "tracks", "bookmarks", "reading_positions", "calibration", "history", "smart_collections")
            val out = LinkedHashMap<String, Long>()
            for (t in tables) {
                conn.createStatement().use { st ->
                    st.executeQuery("SELECT COUNT(*) FROM $t").use { rs ->
                        out[t] = if (rs.next()) rs.getLong(1) else 0L
                    }
                }
            }
            out
        }
    }

    private fun currentCounts(): Map<String, Long> {
        val tables = listOf("works", "tracks", "bookmarks", "reading_positions", "calibration", "history", "smart_collections")
        return tables.associateWith { t -> db.tableCount(t) }
    }

    private fun openReadOnlyDb(file: File): java.sql.Connection {
        val conn = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath.replace('\\', '/')}")
        conn.createStatement().use { it.execute("PRAGMA query_only=ON") }
        return conn
    }

    private fun readDeviceId(): String {
        val f = File(db.snapshotDir, "device.id")
        if (f.isFile) return f.readText(Charsets.UTF_8).trim()
        val id = UUID.randomUUID().toString()
        AtomicTextFile.write(f, id)
        return id
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { ins ->
            val buf = ByteArray(65536)
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        val ALLOWED_ENTRIES = setOf("manifest.json", "snapshot.db", "settings.json")
    }
}

