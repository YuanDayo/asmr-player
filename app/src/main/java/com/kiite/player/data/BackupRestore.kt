package com.kiite.player.data

import java.io.File
import java.io.IOException

/** 恢复模式：默认只补充缺失项，不覆盖现有数据。 */
enum class RestoreMode { MERGE, REPLACE }

enum class RestoreAction { WRITE_NEW, REPLACE, SKIP_SAME, SKIP_EXISTS, SKIP_INVALID }

data class RestoreFilePlan(
    val path: String,
    val action: RestoreAction,
    val currentBytes: Long,
    val backupBytes: Long,
)

data class RestorePlan(
    val mode: RestoreMode,
    val files: List<RestoreFilePlan>,
    val warnings: List<String> = emptyList(),
) {
    val counts: Map<RestoreAction, Int> get() = files.groupingBy { it.action }.eachCount()
    val writes: Int get() = counts[RestoreAction.WRITE_NEW].orZero() + counts[RestoreAction.REPLACE].orZero()
    val skipped: Int get() = files.size - writes
    private fun Int?.orZero(): Int = this ?: 0
}

data class RestoreApplyResult(
    val ok: Boolean,
    val written: Int,
    val skipped: Int,
    val error: String? = null,
    /** 恢复前快照目录（`.restore-snapshot`）；失败回滚后仍保留，便于人工核查。 */
    val snapshotDir: String? = null,
)

/** 恢复执行结果（界面展示 + 是否建议重启）。 */
data class BackupRestoreResult(
    val ok: Boolean,
    val written: Int,
    val skipped: Int,
    val error: String? = null,
    val snapshotDir: String? = null,
    val settingsRestored: Boolean = false,
    val credentialsRestored: Boolean = false,
    val purchasesCount: Int = 0,
    val worksCount: Int = 0,
    /** 本地数据文件已被替换/新增，内存里的 Store 还是旧值，需要重启应用重新加载。 */
    val needsRestart: Boolean = false,
)

/** 恢复前预览：备份校验结果 + 两种模式各自的影响计划 + 目标目录。 */
data class BackupPreview(
    val validation: BackupValidation,
    val mergePlan: RestorePlan,
    val replacePlan: RestorePlan,
    val targetDir: String,
    /** 备份里的曲库根目录（可能在本机不存在，仅提示）。 */
    val backupRootPath: String? = null,
    val backupRootMissing: Boolean = false,
    /** 来源文件名（仅展示用）。 */
    val sourceName: String = "",
    val exportedAt: Long = 0L,
    val appVersion: String = "",
    val purchasesCount: Int = 0,
    val worksCount: Int = 0,
    val hasAvatar: Boolean = false,
    val dataFileCount: Int = 0,
) {
    val compatible: Boolean get() = validation.compatible
}

/**
 * 备份恢复的计划、应用与回滚（E3）。
 *
 * 约束：
 *  - 默认 [RestoreMode.MERGE] 只补充本地缺失的数据文件，已有文件原样保留；要覆盖必须显式选 REPLACE；
 *  - 只写 [AppDataAssets] 白名单里的文件名，备份里的其它路径一律忽略；
 *  - 应用前把将被覆盖 / 新增的文件放进 `.restore-snapshot` 并记 journal，任何一步写失败
 *    立即回滚：原有文件还原、本次新建的文件删除；
 *  - 内容与备份完全相同的文件直接跳过，重复导入幂等。
 */
object BackupRestore {

    const val SNAPSHOT_DIR = ".restore-snapshot"

    /** 生成恢复前预览：校验备份、分别算出「合并」「覆盖」两种模式会写/跳过哪些文件。 */
    fun preview(backup: BackupFile, filesDir: File): BackupPreview {
        val validation = BackupStore.validate(backup)
        val root = backup.settings.rootPath?.takeIf { it.isNotBlank() }
        return BackupPreview(
            validation = validation,
            mergePlan = plan(backup, filesDir, RestoreMode.MERGE),
            replacePlan = plan(backup, filesDir, RestoreMode.REPLACE),
            targetDir = filesDir.absolutePath,
            backupRootPath = root,
            backupRootMissing = root != null && !File(root).isDirectory,
            exportedAt = backup.exportedAt,
            appVersion = backup.appVersion,
            purchasesCount = backup.dlsitePurchases.size,
            worksCount = backup.works.size,
            hasAvatar = !backup.avatarBase64.isNullOrBlank(),
            dataFileCount = backup.appData.size,
        )
    }

    fun plan(backup: BackupFile, filesDir: File, mode: RestoreMode): RestorePlan {
        val warnings = ArrayList<String>()
        val files = ArrayList<RestoreFilePlan>()
        val ordered = AppDataAssets.FILES.mapNotNull { spec ->
            backup.appData[spec.name]?.let { spec.name to it }
        }
        val extra = backup.appData.keys.filterNot { AppDataAssets.allowed(it) }
        if (extra.isNotEmpty()) warnings.add("已忽略备份里的未知数据文件：" + extra.joinToString("、"))
        for ((name, text) in ordered) {
            val target = File(filesDir, name)
            val backupBytes = text.toByteArray(Charsets.UTF_8).size.toLong()
            if (!target.isFile) {
                files.add(RestoreFilePlan(name, RestoreAction.WRITE_NEW, 0L, backupBytes))
                continue
            }
            val current = target.length()
            val same = runCatching { target.readText() == text }.getOrDefault(false)
            val action = when {
                same -> RestoreAction.SKIP_SAME
                mode == RestoreMode.MERGE -> RestoreAction.SKIP_EXISTS
                else -> RestoreAction.REPLACE
            }
            files.add(RestoreFilePlan(name, action, current, backupBytes))
        }
        return RestorePlan(mode = mode, files = files, warnings = warnings)
    }

    /** 执行计划中的写入；全部成功保留快照，任何失败回滚后返回错误。 */
    fun applyAppData(backup: BackupFile, filesDir: File, plan: RestorePlan): RestoreApplyResult {
        val snapshotDir = File(filesDir, SNAPSHOT_DIR)
        runCatching { if (snapshotDir.exists()) snapshotDir.deleteRecursively() }
        if (!snapshotDir.mkdirs() && !snapshotDir.isDirectory) {
            return RestoreApplyResult(false, 0, plan.skipped, "无法创建恢复快照目录")
        }
        val journal = ArrayList<String>()
        var written = 0
        try {
            for (item in plan.files) {
                if (item.action != RestoreAction.WRITE_NEW && item.action != RestoreAction.REPLACE) continue
                val text = backup.appData[item.path] ?: continue
                if (!AppDataAssets.allowed(item.path)) continue
                val target = File(filesDir, item.path)
                // 目标位置被同名目录占用时直接失败（不要在它上面替换出半新半旧状态）
                if (target.exists() && !target.isFile) throw IOException("目标位置被目录占用：" + item.path)
                val existed = target.isFile
                if (existed) {
                    val snap = File(snapshotDir, item.path)
                    val bytes = target.readBytes()
                    if (!AtomicFiles.writeBytes(snap, bytes)) throw IOException("无法保存恢复前快照：" + item.path)
                }
                journal.add((if (existed) "E" else "N") + "\t" + item.path)
                // 先落 journal，保证写入中途进程被杀时仍可按 journal 人工回滚
                AtomicFiles.writeText(File(snapshotDir, "journal.txt"), journal.joinToString("\n"))
                if (!AtomicFiles.writeText(target, text)) throw IOException("写入失败：" + item.path)
                written++
            }
            return RestoreApplyResult(true, written, plan.skipped, null, snapshotDir.absolutePath)
        } catch (e: Exception) {
            rollbackAppData(filesDir, snapshotDir)
            return RestoreApplyResult(false, 0, plan.skipped, e.message ?: "恢复失败", snapshotDir.absolutePath)
        }
    }

    /** 按快照里的 journal 回滚：还原原有文件、删除本次新建的文件。 */
    fun rollbackAppData(filesDir: File, snapshotDir: File = File(filesDir, SNAPSHOT_DIR)): Boolean {
        val journalFile = File(snapshotDir, "journal.txt")
        if (!journalFile.isFile) return false
        var ok = true
        val lines = runCatching { journalFile.readLines() }.getOrDefault(emptyList())
        for (line in lines.asReversed()) {
            val parts = line.split('\t', limit = 2)
            if (parts.size != 2) continue
            val kind = parts[0]
            val name = parts[1]
            if (!AppDataAssets.allowed(name)) continue
            val target = File(filesDir, name)
            if (kind == "E") {
                val snap = File(snapshotDir, name)
                val bytes = runCatching { snap.readBytes() }.getOrNull()
                if (bytes == null || !AtomicFiles.writeBytes(target, bytes)) ok = false
            } else {
                runCatching { if (target.isFile) target.delete() }
            }
        }
        return ok
    }
}
