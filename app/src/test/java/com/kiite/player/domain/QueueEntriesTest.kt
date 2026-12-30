package com.kiite.player.domain

import com.kiite.player.core.TrackEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueEntriesTest {
    @Test fun mixedQueueKeepsPositionsAndUndoOnlyRemovesTheMovedBatch() {
        val b = TrackEntry("B", "local", "", "", 0, 0, altPaths = listOf("alt"))
        val local = mapOf("B" to b, "alt" to b)
        val queue = listOf("A", "B", "C", "alt", "D").mapIndexed { i, key ->
            QueueEntries.resolve("id$i", key, null, local) { if (it == "A") b.copy(path = it) else null }
        }.toMutableList()
        assertEquals(listOf("A", "B", "C", "B", "D"), queue.map { it.path })
        assertEquals("不可用曲目", queue[2].name)
        queue.add(0, queue.removeAt(3))
        QueueEntries.undoIndices(queue.map { it.queueId }, setOf("id3", "id4")).forEach { queue.removeAt(it) }
        assertEquals(listOf("id0", "id1", "id2"), queue.map { it.queueId })
        queue.removeAt(1)
        assertEquals(listOf("A", "C"), queue.map { it.path })
    }
}
