package com.kiite.player.ui

import com.kiite.player.core.TrackEntry
import com.kiite.player.domain.ai.ScriptCoverage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkScriptBatchTest {

    private fun track(path: String) = TrackEntry(
        path = path,
        name = path.substringAfterLast('/'),
        folderPath = path.substringBeforeLast('/'),
        folderName = "work",
        sizeBytes = 1L,
        modifiedMs = 1L,
    )

    private fun coverage(
        total: Int = 3,
        done: Int = 0,
        failed: Int = 0,
        error: String? = null,
        language: String = "zh-CN",
    ) = ScriptCoverage(
        language = language,
        version = "v",
        source = if (total > 0) "srt" else null,
        total = total,
        done = done,
        failed = failed,
        error = error,
    )

    @Test
    fun onlyPendingTracksAreSelectable() {
        assertTrue(WorkScriptBatch.selectable(coverage(total = 3, done = 1), busy = false))
        assertTrue(WorkScriptBatch.selectable(coverage(total = 0), busy = false))
        assertFalse("已完成不能再批量勾选", WorkScriptBatch.selectable(coverage(total = 3, done = 3), busy = false))
        assertFalse("报错需先重试，不参与批量", WorkScriptBatch.selectable(coverage(error = "读取失败"), busy = false))
        assertFalse("正在排队 / 运行不可勾选", WorkScriptBatch.selectable(coverage(total = 3), busy = true))
        assertFalse("尚未查询到状态不可勾选", WorkScriptBatch.selectable(null, busy = false))
    }

    @Test
    fun toggleRespectsSelectableFlag() {
        assertEquals(setOf("a"), WorkScriptBatch.toggle(emptySet(), "a", selectable = true))
        assertEquals(emptySet<String>(), WorkScriptBatch.toggle(setOf("a"), "a", selectable = true))
        assertEquals(setOf("a"), WorkScriptBatch.toggle(setOf("a"), "b", selectable = false))
    }

    @Test
    fun busyCheckCombinesQueueAndRunningTask() {
        assertTrue(WorkScriptBatch.isBusy("a", setOf("a"), null))
        assertTrue(WorkScriptBatch.isBusy("b", emptySet(), "b"))
        assertFalse(WorkScriptBatch.isBusy("c", setOf("a"), "b"))
    }

    @Test
    fun selectablePathsAndEffectiveSelectionSkipBusyOrDone() {
        val tracks = listOf(track("w/1.mp3"), track("w/2.mp3"), track("w/3.mp3"), track("w/4.mp3"))
        val states = mapOf(
            "w/1.mp3" to coverage(total = 3, done = 1),
            "w/2.mp3" to coverage(total = 3, done = 3),
            "w/3.mp3" to coverage(total = 0),
            "w/4.mp3" to coverage(error = "读取失败"),
        )
        val busy = setOf("w/1.mp3")
        assertEquals(listOf("w/3.mp3"), WorkScriptBatch.selectablePaths(tracks, states, busy))

        val picked = setOf("w/1.mp3", "w/2.mp3", "w/3.mp3", "w/4.mp3", "w/missing.mp3")
        val effective = WorkScriptBatch.effectiveSelection(tracks, states, busy, picked)
        assertEquals(listOf("w/3.mp3"), effective.map { it.first.path })
        assertEquals(0, effective.single().second.total)
    }

    @Test
    fun actionLabelDistinguishesTranslateRecognizeAndMixed() {
        val translateReady = coverage(total = 2)
        val translatePending = coverage(total = 3, done = 1)
        val recognize = coverage(total = 0)

        assertEquals("选择要处理的音轨", WorkScriptBatch.actionLabel(emptyList()))
        assertEquals("翻译所选（2）", WorkScriptBatch.actionLabel(listOf(translateReady, translatePending)))
        assertEquals("识别所选（1）", WorkScriptBatch.actionLabel(listOf(recognize)))
        assertEquals("处理所选（2）", WorkScriptBatch.actionLabel(listOf(translateReady, recognize)))

        assertEquals("翻译", WorkScriptBatch.actionName(listOf(translateReady)))
        assertEquals("识别", WorkScriptBatch.actionName(listOf(recognize)))
        assertEquals("处理", WorkScriptBatch.actionName(listOf(translateReady, recognize)))
    }
}
