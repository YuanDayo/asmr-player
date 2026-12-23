package com.kiite.player.data

import com.kiite.player.core.ReadingPosition
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ReadingPositionFile(
    val positions: Map<String, ReadingPosition> = emptyMap(),
)

/**
 * reading_positions.json：台本阅读位置（B4）。
 *
 * 写入用「临时文件 + 原子替换」，读坏了最多丢阅读位置、不会影响台本/校准/播放；
 * 文件损坏时回退空表而不是抛异常。构造直接收 [File]，JVM 单测可用临时目录。
 */
class ReadingPositionStore(private val file: File) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): Map<String, ReadingPosition> = runCatching {
        if (!file.isFile) {
            emptyMap()
        } else {
            json.decodeFromString<ReadingPositionFile>(file.readText()).positions
                .mapValues { (key, value) -> value.copy(key = key) }
        }
    }.getOrDefault(emptyMap())

    fun save(positions: Map<String, ReadingPosition>) {
        runCatching {
            if (positions.isEmpty()) {
                if (file.isFile) file.delete()
                return
            }
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(ReadingPositionFile(positions)))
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
