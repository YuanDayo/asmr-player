package com.kiite.player.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiTranslationEditorTest {

    private fun doc(lines: List<AiSubtitleLine>) = AiSubtitleDoc(
        docId = "0123456789abcdef01234567",
        trackKey = "track/a.mp3",
        trackPathAtCreation = "track/a.mp3",
        lines = lines,
    )

    @Test
    fun editingMarksUserEditedAndKeepsTimeline() {
        val base = doc(
            listOf(
                AiSubtitleLine(1000, 2000, "お兄さん", "哥哥", AiSubtitleLine.STATUS_DONE),
                AiSubtitleLine(2000, 3000, "おやすみ", null, AiSubtitleLine.STATUS_FAILED),
            ),
        )
        val edited = AiTranslationEditor.editTranslation(base, 1, " 晚安 ")!!
        val line = edited.lines[1]
        assertEquals("晚安", line.translated)
        assertEquals(AiSubtitleLine.STATUS_DONE, line.status)
        assertTrue(line.userEdited)
        assertEquals(base.lines[1].startMs, line.startMs)
        assertEquals(base.lines[1].endMs, line.endMs)
        assertEquals("おやすみ", line.source)
        // 原始文档不被原地修改
        assertEquals(null, base.lines[1].translated)
    }

    @Test
    fun clearingTranslationResetsToUntranslated() {
        val base = doc(
            listOf(AiSubtitleLine(0, 1000, "a", "甲", AiSubtitleLine.STATUS_DONE, userEdited = true)),
        )
        val edited = AiTranslationEditor.editTranslation(base, 0, "   ")!!
        assertNull(edited.lines[0].translated)
        assertEquals(AiSubtitleLine.STATUS_UNTRANSLATED, edited.lines[0].status)
        assertFalse(edited.lines[0].userEdited)
    }

    @Test
    fun unchangedOrOutOfRangeReturnsSameOrNull() {
        val base = doc(listOf(AiSubtitleLine(0, 1000, "a", "甲", AiSubtitleLine.STATUS_DONE)))
        assertEquals(base, AiTranslationEditor.editTranslation(base, 0, "甲"))
        assertNull(AiTranslationEditor.editTranslation(base, -1, "x"))
        assertNull(AiTranslationEditor.editTranslation(base, 1, "x"))
    }
}
