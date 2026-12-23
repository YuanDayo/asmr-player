package com.kiite.player.data

import android.content.Context
import java.io.File

/** 用户手动指定的作品分级（编号 → 分级 id）。 */
class RatingStore(context: Context) {
    private val file = File(context.filesDir, "ratings.txt")

    fun load(): Map<String, String> =
        AtomicFiles.readOrQuarantine(file) { text ->
            val parsed = text.lines()
                .filter { it.isNotBlank() }
                .mapNotNull { line ->
                    val parts = line.split('=')
                    if (parts.size == 2 && parts[0].isNotBlank()) parts[0].trim() to parts[1].trim() else null
                }
                .toMap()
            // 非空文件却一行都解析不出来：视为损坏，隔离留证而不是当空表继续用
            if (text.isNotBlank() && parsed.isEmpty()) throw IllegalArgumentException("ratings.txt 内容无法解析")
            parsed
        } ?: emptyMap()

    fun save(map: Map<String, String>) {
        AtomicFiles.writeText(file, map.entries.joinToString("\n") { it.key + "=" + it.value })
    }
}
