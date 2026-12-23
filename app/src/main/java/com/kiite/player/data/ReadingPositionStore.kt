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

    fun load(): Map<String, ReadingPosition> =
        AtomicFiles.readOrQuarantine(file) {
            json.decodeFromString<ReadingPositionFile>(it).positions
                .mapValues { (key, value) -> value.copy(key = key) }
        } ?: emptyMap()

    fun save(positions: Map<String, ReadingPosition>) {
        if (positions.isEmpty()) {
            runCatching { if (file.isFile) file.delete() }
            return
        }
        AtomicFiles.writeText(file, json.encodeToString(ReadingPositionFile(positions)))
    }
}
