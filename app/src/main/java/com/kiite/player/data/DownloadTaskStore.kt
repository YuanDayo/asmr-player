package com.kiite.player.data

import com.kiite.player.core.DownloadTask
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class DownloadTaskFile(
    val version: Int = 1,
    val tasks: List<DownloadTask> = emptyList(),
)

/**
 * download_tasks.json：下载任务队列（D1）。
 *
 * 只保存任务状态与恢复所需的最小信息（不保存 Cookie 等敏感数据）；
 * 写入同样用「临时文件 + 原子替换」，文件损坏时回退空列表而不是让启动失败。
 */
class DownloadTaskStore(private val file: File) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun load(): List<DownloadTask> = runCatching {
        if (!file.isFile) emptyList() else json.decodeFromString<DownloadTaskFile>(file.readText()).tasks
    }.getOrDefault(emptyList())

    fun save(tasks: List<DownloadTask>) {
        runCatching {
            if (tasks.isEmpty()) {
                if (file.isFile) file.delete()
                return
            }
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(DownloadTaskFile(tasks = tasks)))
            try {
                Files.move(
                    tmp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            if (tmp.isFile) tmp.delete()
        }
    }
}
