package com.kiite.player.ai.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrTextPostProcessorTest {

    @Test
    fun stripsSenseVoiceControlTags() {
        assertEquals("こんにちは", AsrTextPostProcessor.stripControlTags("<|ja|><|HAPPY|>こんにちは<|Speech|>"))
        assertEquals("", AsrTextPostProcessor.stripControlTags("<|nospeech|>"))
    }

    @Test
    fun normalizesTagFields() {
        assertEquals("ja", AsrTextPostProcessor.normalizeTag("<|ja|>"))
        assertEquals("Speech", AsrTextPostProcessor.normalizeTag("<|Speech|>"))
        assertNull(AsrTextPostProcessor.normalizeTag("<|EMO_UNKNOWN|>"))
        assertNull(AsrTextPostProcessor.normalizeTag(""))
        assertNull(AsrTextPostProcessor.normalizeTag(null))
    }

    @Test
    fun meaningfulFiltersEmptyAndPunctuationOnly() {
        assertTrue(AsrTextPostProcessor.isMeaningful("おやすみ"))
        assertTrue(AsrTextPostProcessor.isMeaningful("嗯"))
        assertTrue(AsrTextPostProcessor.isMeaningful("42"))
        assertFalse(AsrTextPostProcessor.isMeaningful(""))
        assertFalse(AsrTextPostProcessor.isMeaningful("   "))
        assertFalse(AsrTextPostProcessor.isMeaningful("。"))
        assertFalse(AsrTextPostProcessor.isMeaningful("……！？"))
    }

    @Test
    fun eventTagRendering() {
        assertEquals("こんにちは（Laughter）", AsrTextPostProcessor.withEventTag("こんにちは", "<|Laughter|>", true))
        assertEquals("こんにちは", AsrTextPostProcessor.withEventTag("こんにちは", "<|Laughter|>", false))
        assertEquals("こんにちは", AsrTextPostProcessor.withEventTag("こんにちは", "<|Speech|>", true))
    }

    @Test
    fun collapsesConsecutiveRepeatsBeyondMax() {
        val items = listOf("あ", "あ", "あ", "あ", "あ", "い", "い", "い", "い")
        val collapsed = AsrTextPostProcessor.collapseConsecutiveRepeats(items, { it }, maxRepeat = 3)
        assertEquals(listOf("あ", "あ", "あ", "い", "い", "い"), collapsed)
    }

    @Test
    fun doesNotCollapseNonConsecutiveDuplicates() {
        val items = listOf("あ", "い", "あ", "い", "あ", "い", "あ")
        val collapsed = AsrTextPostProcessor.collapseConsecutiveRepeats(items, { it }, maxRepeat = 3)
        assertEquals(items, collapsed)
    }
}
