package com.kiite.player.domain

import com.kiite.player.core.TrackEntry

internal object QueueEntries {
    fun resolve(id: String, key: String, title: String?, local: Map<String, TrackEntry>, remote: (String) -> TrackEntry?): TrackEntry {
        val track = local[key] ?: remote(key) ?: TrackEntry(key, title ?: "不可用曲目", "", "来源不可用", 0L, 0L)
        return track.copy(queueId = id)
    }

    fun undoIndices(ids: List<String>, added: Set<String>): List<Int> =
        ids.indices.reversed().filter { ids[it] in added }
}
