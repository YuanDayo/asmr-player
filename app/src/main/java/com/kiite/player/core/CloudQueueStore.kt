package com.kiite.player.core

import java.io.File
import kotlinx.serialization.Serializable

@Serializable
data class RemoteQueueEntry(
    val key: String,
    val isRemote: Boolean = false,
    val title: String = "",
    val artist: String? = null,
    val coverUrl: String? = null,
    val workKey: String? = null,
    val durationHintMs: Long? = null,
)

@Serializable
data class RemoteQueueSnapshot(
    val schemaVersion: Int = CURRENT_SCHEMA,
    val entries: List<RemoteQueueEntry> = emptyList(),
    val currentIndex: Int = 0,
) {
    companion object {
        const val CURRENT_SCHEMA = 1
    }
}

data class RestoredQueue(
    val entries: List<RemoteQueueEntry>,
    val currentIndex: Int,
    val skippedKeys: List<String>,
)

/**
 * 远端 / 混合播放队列的纯逻辑规则：
 * - 本地队列（全是本地路径）继续用旧的换行格式，向后兼容；
 * - 含远端 stableKey 的队列写独立快照，只存 key / 标题 / 艺术家 / 封面 / 作品号，不存 URL / 签名 / token；
 * - 恢复时跳过失效条目并按新下标重定位当前项。
 */
object CloudQueuePolicy {
    fun requiresCloudStore(keys: List<String>): Boolean = keys.any { CloudKeys.isRemoteTrackKey(it) }

    fun parseLegacyLocalQueue(raw: String, @Suppress("UNUSED_PARAMETER") current: String? = null): List<String> =
        raw.split("\n").filter { it.isNotBlank() }

    fun legacyCurrentIndex(keys: List<String>, current: String?): Int =
        keys.indexOfFirst { it == current }.coerceAtLeast(0)

    fun buildSnapshot(
        keys: List<String>,
        currentIndex: Int,
        metadata: (String) -> RemoteQueueEntry,
    ): RemoteQueueSnapshot = RemoteQueueSnapshot(
        schemaVersion = RemoteQueueSnapshot.CURRENT_SCHEMA,
        entries = keys.map { key ->
            val meta = metadata(key)
            meta.copy(key = key, isRemote = CloudKeys.isRemoteTrackKey(key))
        },
        currentIndex = currentIndex.coerceIn(0, maxOf(0, keys.size - 1)),
    )

    /**
     * 恢复计划：跳过空 key / 缺元数据条目；当前项若被跳过，取其后第一个有效项，
     * 没有则取前一个有效项。
     */
    fun planRestore(snapshot: RemoteQueueSnapshot, isAvailable: (RemoteQueueEntry) -> Boolean): RestoredQueue {
        val kept = ArrayList<RemoteQueueEntry>()
        val skipped = ArrayList<String>()
        var mappedIndex = -1
        snapshot.entries.forEachIndexed { index, entry ->
            val validKey = entry.key.isNotBlank() &&
                (!entry.isRemote || CloudKeys.isRemoteTrackKey(entry.key)) &&
                isAvailable(entry)
            if (!validKey) {
                skipped.add(entry.key)
                return@forEachIndexed
            }
            if (index == snapshot.currentIndex) mappedIndex = kept.size
            kept.add(entry)
        }
        if (kept.isEmpty()) return RestoredQueue(emptyList(), 0, skipped)
        val current = when {
            mappedIndex >= 0 -> mappedIndex
            else -> kept.indices.minByOrNull { kotlin.math.abs(it - snapshot.currentIndex) }
                ?.let { idx ->
                    // 被删掉的当前项：优先向后（原列表里它在被删项之后）
                    val after = snapshot.entries.drop(snapshot.currentIndex + 1)
                        .firstOrNull { e -> kept.any { it.key == e.key && it.isRemote == e.isRemote } }
                    if (after != null) kept.indexOfFirst { it.key == after.key && it.isRemote == after.isRemote } else idx
                } ?: 0
        }
        return RestoredQueue(kept, current, skipped)
    }
}
