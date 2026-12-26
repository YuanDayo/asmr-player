package com.kiite.player.data

import com.kiite.player.core.CloudKeys
import com.kiite.player.core.RemoteQueueEntry
import com.kiite.player.core.RemoteQueueSnapshot
import java.io.File
import kotlinx.serialization.json.Json

/**
 * 远端 / 混合播放队列快照（`cloud-play-queue.json`）。
 *
 * 只存放稳定 key 与展示元数据；MediaItem 的临时流地址、签名参数、JWT、Cookie 永远不落盘。
 */
class CloudQueueStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): RemoteQueueSnapshot? =
        AtomicFiles.readOrQuarantine(file) {
            json.decodeFromString(RemoteQueueSnapshot.serializer(), it)
        }

    fun save(snapshot: RemoteQueueSnapshot): Boolean {
        val clean = snapshot.copy(
            entries = snapshot.entries.filter { entry ->
                entry.key.isNotBlank() && (!entry.isRemote || CloudKeys.isRemoteTrackKey(entry.key))
            },
            currentIndex = snapshot.currentIndex.coerceAtLeast(0),
        )
        if (clean.entries.isEmpty()) {
            clear()
            return true
        }
        return AtomicFiles.writeText(file, json.encodeToString(RemoteQueueSnapshot.serializer(), clean))
    }

    fun clear() {
        runCatching { file.delete() }
    }
}
