package com.kiite.player.ai.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleBatcherAlignerTest {

    @Test
    fun batchesRespectLineAndCharLimits() {
        val lines = (1..25).map { TranslationLine(it, "x".repeat(100)) }
        val batches = SubtitleBatcher.batches(lines, maxLines = 10, maxChars = 1600)
        // 每批最多 10 行且最多 16 行 100 字 → 字符限制先生效：16 行/批？1600/100=16 → 受 maxLines=10 限制，每批 10 行
        assertEquals(listOf(10, 10, 5), batches.map { it.size })
        assertEquals((1..25).toList(), batches.flatten().map { it.index })

        val charLimited = SubtitleBatcher.batches(lines, maxLines = 100, maxChars = 250)
        assertEquals(listOf(2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1), charLimited.map { it.size })
    }

    @Test
    fun longSingleLineBecomesOwnBatch() {
        val lines = listOf(
            TranslationLine(1, "short"),
            TranslationLine(2, "长".repeat(5000)),
            TranslationLine(3, "short2"),
        )
        val batches = SubtitleBatcher.batches(lines, maxLines = 10, maxChars = 1600)
        assertEquals(listOf(1, 1, 1), batches.map { it.size })
        assertEquals(2, batches[1][0].index)
    }

    @Test
    fun emptyInputGivesNoBatches() {
        assertTrue(SubtitleBatcher.batches(emptyList()).isEmpty())
    }

    @Test
    fun splitHalfSplitsInTwoAndKeepsSingle() {
        val lines = (1..5).map { TranslationLine(it, "t$it") }
        val halves = SubtitleBatcher.splitHalf(lines)
        assertEquals(listOf(3, 2), halves.map { it.size })
        assertEquals(listOf(1), SubtitleBatcher.splitHalf(lines.take(1)).map { it.size })
    }

    @Test
    fun formatAndParseRoundTrip() {
        val lines = listOf(TranslationLine(1, "おやすみ"), TranslationLine(2, "また明日"))
        val input = SubtitleAligner.formatInput(lines)
        assertEquals("␟1␟おやすみ\n␟2␟また明日", input)
        val output = "␟1␟晚安\n␟2␟明天见"
        val parsed = SubtitleAligner.parse(output, listOf(1, 2))
        assertTrue(parsed.ok)
        assertEquals(mapOf(1 to "晚安", 2 to "明天见"), parsed.translations)
        val result = SubtitleAligner.toLines(output, lines)
        assertEquals(listOf(TranslationLine(1, "晚安"), TranslationLine(2, "明天见")), result)
    }

    @Test
    fun outOfOrderMarkersStillAlignByIndex() {
        val parsed = SubtitleAligner.parse("␟2␟B\n␟1␟A", listOf(1, 2))
        assertTrue(parsed.ok)
        assertEquals("A", parsed.translations[1])
        assertEquals("B", parsed.translations[2])
        val result = SubtitleAligner.toLines("␟2␟B\n␟1␟A", listOf(TranslationLine(1, "a"), TranslationLine(2, "b")))
        assertEquals(listOf(TranslationLine(1, "A"), TranslationLine(2, "B")), result)
    }

    @Test
    fun missingLineIsRejected() {
        val parsed = SubtitleAligner.parse("␟1␟A\n␟3␟C", listOf(1, 2, 3))
        assertFalse(parsed.ok)
        assertTrue(parsed.error!!.contains("缺少序号"))
        assertTrue(parsed.error!!.contains("2"))
    }

    @Test
    fun extraLineIsRejected() {
        val parsed = SubtitleAligner.parse("␟1␟A\n␟2␟B\n␟3␟C", listOf(1, 2))
        assertFalse(parsed.ok)
        assertTrue(parsed.error!!.contains("多出序号"))
    }

    @Test
    fun duplicateIndexIsRejected() {
        val parsed = SubtitleAligner.parse("␟1␟A\n␟1␟B", listOf(1))
        assertFalse(parsed.ok)
        assertTrue(parsed.error!!.contains("重复"))
    }

    @Test
    fun emptyTranslationIsRejected() {
        val parsed = SubtitleAligner.parse("␟1␟\n␟2␟B", listOf(1, 2))
        assertFalse(parsed.ok)
    }

    @Test
    fun leadingJunkIsRejected() {
        val parsed = SubtitleAligner.parse("以下是翻译：\n␟1␟A", listOf(1))
        assertFalse(parsed.ok)
        assertTrue(parsed.error!!.contains("多余内容"))
    }

    @Test
    fun codeFenceIsStripped() {
        val raw = "```text\n␟1␟A\n␟2␟B\n```"
        val parsed = SubtitleAligner.parse(raw, listOf(1, 2))
        assertTrue(parsed.ok)
        assertEquals("B", parsed.translations[2])
    }

    @Test
    fun multilineTranslationIsPreserved() {
        val parsed = SubtitleAligner.parse("␟1␟第一行\n第二行\n␟2␟B", listOf(1, 2))
        assertTrue(parsed.ok)
        assertEquals("第一行\n第二行", parsed.translations[1])
    }

    @Test
    fun parseEmptyOrNoMarkerFails() {
        assertNotNull(SubtitleAligner.parse("", listOf(1)).error)
        assertNotNull(SubtitleAligner.parse("抱歉，我无法翻译这段内容。", listOf(1)).error)
    }

    @Test
    fun refusalDetection() {
        assertTrue(SubtitleAligner.looksLikeRefusal("抱歉，我无法翻译这段内容。"))
        assertFalse(SubtitleAligner.looksLikeRefusal("␟1␟抱歉打扰了"))
        assertFalse(SubtitleAligner.looksLikeRefusal("随便一句话"))
        assertTrue(SubtitleAligner.looksLikeRefusal("I'm sorry, I can't help with that."))
    }

    @Test
    fun promptsIncludeGlossaryStyleAndLines() {
        val lines = listOf(TranslationLine(1, "お兄さん、おやすみ"), TranslationLine(2, "また明日"))
        val glossary = mapOf("お兄さん" to "哥哥", "未命中" to "xxx")
        val hits = TranslationPrompts.matchedGlossary(lines, glossary)
        assertEquals(mapOf("お兄さん" to "哥哥"), hits)
        val opts = MtOptions(glossary = glossary, style = "亲昵口语", contextLines = listOf("前一句"))
        val system = TranslationPrompts.systemPrompt("zh-CN", opts, hits)
        assertTrue(system.contains("简体中文"))
        assertTrue(system.contains("亲昵口语"))
        assertTrue(system.contains("「お兄さん」→「哥哥」"))
        assertTrue(system.contains("前一句"))
        assertFalse(system.contains("未命中"))
        val user = TranslationPrompts.userPrompt(lines)
        assertTrue(user.contains("␟1␟お兄さん、おやすみ"))
        val local = TranslationPrompts.localUserPrompt(lines, "zh-CN", opts, hits)
        assertTrue(local.contains("简体中文"))
        assertTrue(local.contains("␟2␟また明日"))
        assertTrue(local.contains("「お兄さん」→「哥哥」"))
    }

    @Test
    fun languageHelpers() {
        assertEquals("简体中文", AiLanguages.displayName("zh-CN"))
        assertEquals("日语", AiLanguages.displayName("ja"))
        assertTrue(AiLanguages.isValidTarget("zh-CN"))
        assertFalse(AiLanguages.isValidTarget(""))
        assertFalse(AiLanguages.isValidTarget("zh CN"))
    }
}
