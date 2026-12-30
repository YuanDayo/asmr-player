package com.kiite.player.ai.translate

import com.kiite.player.data.ai.CloudAiHttpException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TranslationPipelineTest {

    private class FakeProvider(
        private val handler: (List<TranslationLine>) -> List<TranslationLine>,
    ) : TranslationProvider {
        override val id: String = "fake"
        var calls = 0
        val requestedSizes = mutableListOf<Int>()
        override suspend fun translateBatch(
            lines: List<TranslationLine>,
            sourceLang: String,
            targetLang: String,
            options: MtOptions,
        ): List<TranslationLine> {
            calls++
            requestedSizes.add(lines.size)
            return handler(lines)
        }
    }

    private fun echoTranslate(lines: List<TranslationLine>) = lines.map { TranslationLine(it.index, "译:${it.text}") }

    @Test
    fun translatesInBatches() = runBlocking {
        val lines = (1..20).map { TranslationLine(it, "line$it") }
        val provider = FakeProvider { echoTranslate(it) }
        val pipeline = TranslationPipeline(maxLines = 8, retryBaseDelayMs = 0)
        val out = pipeline.translateAll(provider, lines, "ja", "zh-CN")
        assertEquals(listOf(4, 8, 8), provider.requestedSizes.sorted())
        assertEquals(3, provider.calls)
        assertTrue(out.failed.isEmpty())
        assertEquals(20, out.translations.size)
        assertEquals("译:line20", out.translations[20])
    }

    @Test
    fun failedBatchIsSplitIntoHalves() = runBlocking {
        val lines = (1..4).map { TranslationLine(it, "line$it") }
        val provider = FakeProvider { batch ->
            if (batch.size > 2) throw AlignmentException("序号与请求不一致")
            echoTranslate(batch)
        }
        val pipeline = TranslationPipeline(maxLines = 8, retryBaseDelayMs = 0)
        val out = pipeline.translateAll(provider, lines, "ja", "zh-CN")
        assertTrue("应通过拆半成功：${out.failed}", out.failed.isEmpty())
        assertEquals(4, out.translations.size)
        // 4 句整批失败 1 次 + 两个子批各 1 次
        assertEquals(listOf(4, 2, 2), provider.requestedSizes)
    }

    @Test
    fun badLineFallsBackToSingleRetriesAndIsMarkedFailed() = runBlocking {
        val lines = listOf(
            TranslationLine(1, "ok1"),
            TranslationLine(2, "ok2"),
            TranslationLine(3, "bad"),
        )
        val provider = FakeProvider { batch ->
            if (batch.any { it.text == "bad" }) throw AlignmentException("对齐失败")
            echoTranslate(batch)
        }
        val pipeline = TranslationPipeline(maxLines = 8, retryBaseDelayMs = 0)
        val out = pipeline.translateAll(provider, lines, "ja", "zh-CN")
        // 整批失败 → 拆半 [1,2] 成功、[3] 失败 → 第 3 行单句重试 2 次仍失败
        assertEquals(setOf(1, 2), out.translations.keys)
        assertEquals(setOf(3), out.failed.keys)
        assertTrue(out.failed.getValue(3).isNotBlank())
        // 请求：整批(3) → 半(2) 成功 → 半(1) 失败 → 单句重试(1) x2
        assertEquals(listOf(3, 2, 1, 1), provider.requestedSizes)
    }

    @Test
    fun retryableHttpErrorIsRetriedWithBackoff() = runBlocking {
        val lines = listOf(TranslationLine(1, "a"))
        var first = true
        val provider = FakeProvider { batch ->
            if (first) {
                first = false
                throw CloudAiHttpException(429, "限流", retryable = true)
            }
            echoTranslate(batch)
        }
        val pipeline = TranslationPipeline(maxLines = 8, retryBaseDelayMs = 0)
        val out = pipeline.translateAll(provider, lines, "ja", "zh-CN")
        assertTrue(out.failed.isEmpty())
        assertEquals("译:a", out.translations[1])
        assertEquals(2, provider.calls)
    }

    @Test
    fun authErrorAbortsWholeTask() = runBlocking {
        val lines = (1..2).map { TranslationLine(it, "x$it") }
        val provider = FakeProvider { throw CloudAiHttpException(401, "API Key 无效", retryable = false, authError = true) }
        val pipeline = TranslationPipeline(maxLines = 8, retryBaseDelayMs = 0)
        try {
            pipeline.translateAll(provider, lines, "ja", "zh-CN")
            fail("401 应中止任务")
        } catch (e: CloudAiHttpException) {
            assertTrue(e.authError)
            assertEquals(1, provider.calls)
        }
    }

    @Test
    fun misalignedProviderOutputIsRejected() = runBlocking {
        val lines = listOf(TranslationLine(1, "a"), TranslationLine(2, "b"))
        val provider = FakeProvider { batch -> batch.reversed().map { TranslationLine(it.index + 10, "x") } }
        val pipeline = TranslationPipeline(maxLines = 8, retryBaseDelayMs = 0)
        val out = pipeline.translateAll(provider, lines, "ja", "zh-CN")
        assertTrue(out.translations.isEmpty())
        assertEquals(setOf(1, 2), out.failed.keys)
    }
}
