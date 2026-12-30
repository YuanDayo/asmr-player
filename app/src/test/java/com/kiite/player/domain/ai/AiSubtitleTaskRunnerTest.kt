package com.kiite.player.domain.ai

import com.kiite.player.ai.asr.AudioSegmenter
import com.kiite.player.ai.asr.AsrConfig
import com.kiite.player.ai.asr.AsrEngine
import com.kiite.player.ai.asr.AsrSegment
import com.kiite.player.ai.asr.VadSegment
import com.kiite.player.ai.translate.AlignmentException
import com.kiite.player.ai.translate.TranslationLine
import com.kiite.player.ai.translate.TranslationPipeline
import com.kiite.player.ai.translate.TranslationProvider
import com.kiite.player.ai.translate.MtOptions
import com.kiite.player.data.ai.AiAsrCheckpoint
import com.kiite.player.data.ai.AiSubtitleDoc
import com.kiite.player.data.ai.AiSubtitleLine
import com.kiite.player.data.ai.AiSubtitleStore
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSubtitleTaskRunnerTest {

    private val tempDirs = mutableListOf<File>()

    private fun newStore(): AiSubtitleStore {
        val dir = Files.createTempDirectory("kiite-ai-runner-test").toFile()
        tempDirs.add(dir)
        return AiSubtitleStore(dir)
    }

    @After
    fun cleanup() {
        tempDirs.forEach { runCatching { it.deleteRecursively() } }
    }

    private class FakeSegmenter : AudioSegmenter {
        private var acc = FloatArray(0)
        private var posSamples = 0L
        var calls = 0
        var closed = false
        override fun accept(samples: FloatArray): List<VadSegment> {
            calls++
            acc += samples
            val out = ArrayList<VadSegment>()
            while (acc.size >= 4) {
                val start = posSamples * 10L
                posSamples += 4
                out.add(VadSegment(start, start + 900L, acc.copyOfRange(0, 4)))
                acc = acc.copyOfRange(4, acc.size)
            }
            return out
        }

        override fun finish(): List<VadSegment> = emptyList()
        override fun close() {
            closed = true
        }
    }

    private class FakeAsrEngine : AsrEngine {
        val offsets = mutableListOf<Long>()
        var loads = 0
        var closed = false
        override fun load(config: AsrConfig) {
            loads++
        }

        override fun transcribe(samples: FloatArray, offsetMs: Long): AsrSegment? {
            offsets.add(offsetMs)
            return AsrSegment(
                startMs = offsetMs,
                endMs = offsetMs + 900,
                text = "seg@$offsetMs",
                tokens = listOf("seg"),
                tokenTimestampsMs = listOf(offsetMs),
                language = "ja",
                event = "<|Laughter|>",
            )
        }

        override fun close() {
            closed = true
        }
    }

    private class FakeProvider(private val failTexts: Set<String> = emptySet()) : TranslationProvider {
        override val id: String = "fake"
        val requested = mutableListOf<List<TranslationLine>>()
        override suspend fun translateBatch(
            lines: List<TranslationLine>,
            sourceLang: String,
            targetLang: String,
            options: MtOptions,
        ): List<TranslationLine> {
            requested.add(lines)
            if (lines.any { it.text in failTexts }) throw AlignmentException("对齐失败")
            return lines.map { TranslationLine(it.index, "译:${it.text}") }
        }
    }

    private fun runTranscribe(
        store: AiSubtitleStore,
        engine: FakeAsrEngine,
        segmenter: FakeSegmenter,
        showEventTags: Boolean = true,
        trackKey: String = "/music/a.mp3",
    ): AiSubtitleDoc = runBlocking {
        val runner = AiSubtitleTaskRunner(
            store = store,
            decode = { _, onPcm ->
                onPcm(FloatArray(4))
                onPcm(FloatArray(4))
                2L
            },
            segmenterFactory = { segmenter },
            asrFactory = { engine },
        )
        runner.transcribe(
            trackKey = trackKey,
            trackPath = "a.mp3",
            mediaFile = File("unused.mp3"),
            senseVoiceDir = File("unused-sensevoice"),
            vadModelFile = File("unused-vad.onnx"),
            asrConfig = AsrConfig(modelDir = File("unused")),
            modelId = "sensevoice-small-int8-20240717",
            modelRevision = "abc",
            sourceLang = "ja",
            showEventTags = showEventTags,
        )
    }

    @Test
    fun transcribeWritesDocSrtAndClearsCheckpoint() {
        val store = newStore()
        val engine = FakeAsrEngine()
        val segmenter = FakeSegmenter()
        val doc = runTranscribe(store, engine, segmenter)
        assertEquals(2, doc.lines.size)
        assertEquals(2, engine.offsets.size)
        assertTrue(doc.lines[0].source.contains("（Laughter）"))
        assertEquals(AiSubtitleLine.STATUS_UNTRANSLATED, doc.lines[0].status)
        assertEquals("sensevoice-small-int8-20240717", doc.asr?.modelId)
        assertEquals("ja", doc.asr?.sourceLang)
        assertNotNull(store.loadForTrack("/music/a.mp3"))
        assertTrue(store.srtFile(doc.docId).isFile)
        assertFalse("完成后应清除断点", store.checkpointFile(doc.docId).exists())
        assertTrue(engine.closed)
        assertTrue(segmenter.closed)
    }

    @Test
    fun transcribeCanHideEventTags() {
        val store = newStore()
        val doc = runTranscribe(store, FakeAsrEngine(), FakeSegmenter(), showEventTags = false)
        assertFalse(doc.lines[0].source.contains("Laughter"))
    }

    @Test
    fun transcribeResumesFromCheckpointSkippingProcessedSegments() {
        val store = newStore()
        val trackKey = "/music/a.mp3"
        val docId = store.docIdFor(trackKey)
        val priorLine = AiSubtitleLine(0, 900, "seg@0（Laughter）")
        store.saveCheckpoint(
            docId,
            AiAsrCheckpoint(trackKey = trackKey, processedSegments = 1, createdAtEpochMs = 42L, lines = listOf(priorLine)),
        )
        val engine = FakeAsrEngine()
        val doc = runTranscribe(store, engine, FakeSegmenter(), trackKey = trackKey)
        // 第 1 段已处理 → 只识别第 2 段
        assertEquals(listOf(40L), engine.offsets)
        assertEquals(2, doc.lines.size)
        assertEquals(priorLine, doc.lines[0])
        assertEquals(42L, doc.createdAtEpochMs)
    }

    @Test
    fun resumeSkipsSuccessAndSwitchingLanguageDoesNotRelabelEdits() {
        val store = newStore()
        val doc = AiSubtitleDoc(
            docId = store.docIdFor("B"), trackKey = "B",
            translation = com.kiite.player.data.ai.AiTranslationMeta(targetLang = "zh-CN"),
            lines = listOf(
                AiSubtitleLine(0, 9, "a", "手改", "done", true),
                AiSubtitleLine(10, 19, "b", "已译", "done"),
                AiSubtitleLine(20, 29, "c"),
            ),
        )
        store.save(doc)
        val runner = AiSubtitleTaskRunner(store)
        val provider = FakeProvider()
        val resumed = runBlocking { runner.translate(doc, provider, "zh-CN") }
        assertEquals(listOf(3), provider.requested.flatten().map { it.index })
        val english = runBlocking { runner.translate(resumed, FakeProvider(), "en") }
        assertFalse(english.lines.first().userEdited)
        assertEquals("译:a", english.lines.first().translated)
    }

    @Test
    fun translateProtectsUserEditedLinesAndPersists() {
        val store = newStore()
        val docId = store.docIdFor("/music/a.mp3")
        val doc = AiSubtitleDoc(
            docId = docId,
            trackKey = "/music/a.mp3",
            lines = listOf(
                AiSubtitleLine(0, 1000, "a", "已有编辑", AiSubtitleLine.STATUS_DONE, userEdited = true),
                AiSubtitleLine(1000, 2000, "b"),
                AiSubtitleLine(2000, 3000, "c"),
            ),
        )
        store.save(doc)
        val provider = FakeProvider()
        val result = runBlocking {
            val runner = AiSubtitleTaskRunner(store)
            runner.translate(
                doc = doc,
                provider = provider,
                targetLang = "zh-CN",
                providerKind = "local",
                modelOrApiFingerprint = "hymt3-1.8b-q4km",
                pipeline = TranslationPipeline(maxLines = 8, retryBaseDelayMs = 0),
            )
        }
        assertEquals(1, provider.requested.size)
        assertEquals(listOf(2, 3), provider.requested[0].map { it.index })
        assertEquals("已有编辑", result.lines[0].translated)
        assertTrue(result.lines[0].userEdited)
        assertEquals("译:b", result.lines[1].translated)
        assertEquals(AiSubtitleLine.STATUS_DONE, result.lines[1].status)
        assertEquals("译:c", result.lines[2].translated)
        assertEquals("zh-CN", result.translation?.targetLang)
        assertEquals("hymt3-1.8b-q4km", result.translation?.modelOrApiFingerprint)
        assertEquals(result, store.load(docId))
    }

    @Test
    fun translateMarksFailedLineAndOnlyFailedRetriesIt() {
        val store = newStore()
        val docId = store.docIdFor("/music/a.mp3")
        val doc = AiSubtitleDoc(
            docId = docId,
            trackKey = "/music/a.mp3",
            lines = listOf(
                AiSubtitleLine(0, 1000, "ok"),
                AiSubtitleLine(1000, 2000, "bad"),
            ),
        )
        store.save(doc)
        val pipeline = TranslationPipeline(maxLines = 8, retryBaseDelayMs = 0)
        val first = runBlocking {
            AiSubtitleTaskRunner(store).translate(
                doc = doc,
                provider = FakeProvider(failTexts = setOf("bad")),
                targetLang = "zh-CN",
                pipeline = pipeline,
            )
        }
        assertEquals(AiSubtitleLine.STATUS_DONE, first.lines[0].status)
        assertEquals("译:ok", first.lines[0].translated)
        val progress = ScriptCoverage.from("zh-CN", null, first)
        assertEquals(1, progress.done)
        assertEquals(1, progress.failed)
        assertTrue(!progress.complete)
        assertEquals(0, ScriptCoverage.from("en", null, first).done)
        val plain = first.copy(untimed = true, lines = listOf(first.lines.first(), AiSubtitleLine(0, 0, ""), first.lines.last()))
        val rendered = com.kiite.player.data.ai.AiSubtitleRenderer.toParsedScript(plain)
        assertEquals("ok\n\nbad", rendered.plainText)
        assertTrue(rendered.timedLines.isEmpty())
        assertEquals(AiSubtitleLine.STATUS_FAILED, first.lines[1].status)
        assertNull(first.lines[1].translated)

        val provider2 = FakeProvider()
        val second = runBlocking {
            AiSubtitleTaskRunner(store).translate(
                doc = first,
                provider = provider2,
                targetLang = "zh-CN",
                onlyFailed = true,
                pipeline = pipeline,
            )
        }
        // 只重试失败行（序号保持原行号 2）
        assertEquals(1, provider2.requested.size)
        assertEquals(listOf(TranslationLine(2, "bad")), provider2.requested[0])
        assertEquals("译:bad", second.lines[1].translated)
        assertEquals(AiSubtitleLine.STATUS_DONE, second.lines[1].status)
    }

    @Test
    fun translateWithNothingToDoReturnsDocUnchanged() {
        val store = newStore()
        val doc = AiSubtitleDoc(
            docId = store.docIdFor("/a"),
            trackKey = "/a",
            lines = listOf(AiSubtitleLine(0, 1, "x", "y", AiSubtitleLine.STATUS_DONE, userEdited = true)),
        )
        val provider = FakeProvider()
        val out = runBlocking {
            AiSubtitleTaskRunner(store).translate(doc, provider, "zh-CN")
        }
        assertEquals(doc, out)
        assertTrue(provider.requested.isEmpty())
    }
}
