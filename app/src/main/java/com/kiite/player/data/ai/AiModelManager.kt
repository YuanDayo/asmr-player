package com.kiite.player.data.ai

import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** SAF 手动导入单文件的结果。 */
enum class AiImportOutcome { OK, SIZE_MISMATCH, HASH_MISMATCH }

@Serializable
data class AiModelManifest(
    val modelId: String,
    val versionTag: String = "",
    val installedAtEpochMs: Long = 0L,
    val files: List<String> = emptyList(),
)

/**
 * 模型文件的落盘管理：正式目录 `files/ai-models/<modelId>/`，下载/导入临时目录
 * `files/ai-models/.download/<modelId>/`。正式目录里只会出现目录登记过的文件
 * （下载或 SAF 导入都先写临时文件，整文件校验通过后才原子移动）。
 */
class AiModelManager(val rootDir: File) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun modelDir(model: AiModelEntry): File = File(rootDir, model.modelId)

    fun fileOf(model: AiModelEntry, file: AiModelFile): File = File(modelDir(model), file.path)

    fun partFile(model: AiModelEntry, file: AiModelFile): File = File(tempDir(model), file.path + ".part")

    fun tempDir(model: AiModelEntry): File = File(File(rootDir, DOWNLOAD_TMP_DIR), model.modelId)

    fun manifestFile(model: AiModelEntry): File = File(modelDir(model), MANIFEST_NAME)

    fun ensureDirs(model: AiModelEntry) {
        modelDir(model).mkdirs()
        tempDir(model).mkdirs()
    }

    /** 只按大小判断是否就绪（启动/列表刷新时的快速判定，不重复哈希 1.35GB 文件）。 */
    fun isFileReady(model: AiModelEntry, file: AiModelFile): Boolean {
        val f = fileOf(model, file)
        return f.isFile && f.length() == file.sizeBytes
    }

    fun isReady(model: AiModelEntry): Boolean = model.files.all { isFileReady(model, it) }

    fun missingBytes(model: AiModelEntry): Long =
        model.files.filter { !isFileReady(model, it) }.sumOf { it.sizeBytes }

    /** 显式全量校验（设置页「校验完整性」用）；逐个文件重算 SHA-256。 */
    fun verifyInstalled(model: AiModelEntry, onProgress: (Long, Long) -> Unit = { _, _ -> }): Boolean {
        val total = model.files.sumOf { it.sizeBytes }
        var done = 0L
        for (f in model.files) {
            val target = fileOf(model, f)
            if (!target.isFile || target.length() != f.sizeBytes) return false
            if (sha256Hex(target) != f.sha256) return false
            done += f.sizeBytes
            onProgress(done, total)
        }
        return true
    }

    fun usedBytes(model: AiModelEntry): Long =
        model.files.filter { isFileReady(model, it) }.sumOf { it.sizeBytes }

    /**
     * 把已验证的临时文件原子移动到正式位置。
     * 临时文件与正式目录同在 `files/ai-models` 下，正常走同分区原子移动。
     */
    fun activate(model: AiModelEntry, file: AiModelFile, part: File): Boolean {
        val target = fileOf(model, file)
        val parent = target.parentFile
        if (parent != null && !parent.isDirectory) parent.mkdirs()
        if (!part.isFile) return false
        if (target.exists()) target.delete()
        return try {
            Files.move(
                part.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
            true
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun writeManifest(model: AiModelEntry) {
        ensureDirs(model)
        val manifest = AiModelManifest(
            modelId = model.modelId,
            versionTag = model.versionTag,
            installedAtEpochMs = System.currentTimeMillis(),
            files = model.files.map { it.path },
        )
        com.kiite.player.data.AtomicFiles.writeText(
            manifestFile(model),
            json.encodeToString(AiModelManifest.serializer(), manifest),
        )
    }

    fun readManifest(model: AiModelEntry): AiModelManifest? {
        val f = manifestFile(model)
        if (!f.isFile) return null
        return runCatching { json.decodeFromString(AiModelManifest.serializer(), f.readText()) }.getOrNull()
    }

    /**
     * SAF 手动导入单个模型文件：流式写入临时文件并累计 SHA-256，
     * 大小与哈希都与目录一致才原子移动到正式目录；任何不符合都删掉临时文件。
     */
    fun importFile(
        model: AiModelEntry,
        file: AiModelFile,
        input: InputStream,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): AiImportOutcome {
        ensureDirs(model)
        val temp = File(tempDir(model), file.path + ".importing")
        temp.parentFile?.let { if (!it.isDirectory) it.mkdirs() }
        if (temp.exists()) temp.delete()
        val digest = MessageDigest.getInstance("SHA-256")
        var written = 0L
        try {
            temp.outputStream().use { out ->
                val buf = ByteArray(1 shl 20)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n == 0) continue
                    written += n
                    if (written > file.sizeBytes) {
                        temp.delete()
                        return AiImportOutcome.SIZE_MISMATCH
                    }
                    digest.update(buf, 0, n)
                    out.write(buf, 0, n)
                    onProgress(written, file.sizeBytes)
                }
                runCatching { out.fd.sync() }
            }
            if (written != file.sizeBytes) {
                temp.delete()
                return AiImportOutcome.SIZE_MISMATCH
            }
            val actual = digest.digest().toHex()
            if (actual != file.sha256) {
                temp.delete()
                return AiImportOutcome.HASH_MISMATCH
            }
            if (!activate(model, file, temp)) {
                temp.delete()
                throw java.io.IOException("无法写入模型正式目录")
            }
            return AiImportOutcome.OK
        } catch (t: Throwable) {
            runCatching { temp.delete() }
            throw t
        }
    }

    /** 删除模型：只删目录登记过的文件、manifest 与临时文件，不碰正式目录以外的任何东西。 */
    fun deleteModel(model: AiModelEntry): Boolean {
        var ok = true
        for (f in model.files) {
            val target = fileOf(model, f)
            if (target.exists() && !target.delete()) ok = false
        }
        manifestFile(model).let { if (it.exists() && !it.delete()) ok = false }
        tempDir(model).let { if (it.exists() && !it.deleteRecursively()) ok = false }
        val dir = modelDir(model)
        if (dir.isDirectory) {
            val leftovers = dir.listFiles()?.filter { it.name != MANIFEST_NAME } ?: emptyList()
            if (leftovers.isEmpty()) dir.delete()
        }
        return ok
    }

    /** 删除遗留的下载临时目录（下载取消 / 用户清理时用）。 */
    fun deleteTempFiles(model: AiModelEntry) {
        tempDir(model).deleteRecursively()
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String {
        val chars = "0123456789abcdef"
        val sb = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xFF
            sb.append(chars[v ushr 4]).append(chars[v and 0x0F])
        }
        return sb.toString()
    }

    companion object {
        const val DOWNLOAD_TMP_DIR = ".download"
        const val MANIFEST_NAME = "manifest.json"
        const val AI_MODELS_DIR = "ai-models"
    }
}
