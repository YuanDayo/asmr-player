package com.kiite.player.data

import android.content.Context
import com.kiite.player.core.RelationAnchors
import java.io.File
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * script_relation_anchors.json：由路径键派生出来的文件身份锚点（B3）。
 *
 * 这是**可重建的辅助数据**：丢了只是无法自动重新定位旧关系，不会影响
 * manual-links.json / script_calibration.json 里用户真正的关系与校准。
 * 每次覆盖前把上一版留成 `.bak`，方便排查。
 */
class RelationAnchorStore(context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val file = File(context.filesDir, "script_relation_anchors.json")

    fun load(): RelationAnchors = runCatching {
        if (!file.isFile) RelationAnchors()
        else json.decodeFromString<RelationAnchors>(file.readText())
    }.getOrDefault(RelationAnchors())

    fun save(anchors: RelationAnchors) {
        runCatching {
            val next = json.encodeToString(anchors)
            if (file.isFile) {
                val prev = file.readText()
                if (prev == next) return
                File(file.parentFile, file.name + ".bak").writeText(prev)
            } else {
                file.parentFile?.mkdirs()
            }
            file.writeText(next)
        }
    }
}
