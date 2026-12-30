package com.kiite.player.domain.ai

import com.kiite.player.ai.asr.AudioPcmDecoder
import com.kiite.player.ai.asr.AudioSegmenter
import com.kiite.player.ai.asr.AsrConfig
import com.kiite.player.ai.asr.AsrEngine
import com.kiite.player.ai.asr.AsrTextPostProcessor
import com.kiite.player.ai.asr.SherpaAsrEngine
import com.kiite.player.ai.asr.VadSegment
import com.kiite.player.ai.asr.VadSegmenter
import com.kiite.player.ai.translate.TranslationLine
import com.kiite.player.ai.translate.TranslationPipeline
import com.kiite.player.ai.translate.TranslationProvider
import com.kiite.player.ai.translate.MtOptions
import com.kiite.player.data.ai.AiAsrCheckpoint
import com.kiite.player.data.ai.AiAsrMeta
import com.kiite.player.data.ai.AiSubtitleDoc
import com.kiite.player.data.ai.AiSubtitleLine
import com.kiite.player.data.ai.AiSubtitleStore
import com.kiite.player.data.ai.AiTranslationMeta
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * AI 字幕任务编排（ASR → 翻译两阶段，计划书 §6.3 / §11）。
 *
 * - **ASR**：流式解码 → VAD 分段（每个语音段产出后立刻识别、写断点）→ 完成后原子写
 *   canonical JSON + 派生 SRT，并清除断点；进程被杀后重跑会按已处理段序号跳过已完成段。
 * - **翻译**：交给 [TranslationPipeline]（分批 / 拆半 / 单句重试 / 失败行标记），每批完成即
 *   原子保存文档，`userEdited` 行默认受保护，`onlyFailed` 可只重试失败行。
 *
 * 引擎/解码器默认真实实现，单测可注入假实现（JVM 上不触碰 native）。
 */
class AiSubtitleTaskRunner(
    private val store: AiSubtitleStore,
    private val decode: (File, (FloatArray) -> Unit) -> Long = { file, onPcm -> AudioPcmDecoder().decode(file, onPcm) },
    private val segmenterFactory: (File) -> AudioSegmenter = { vad -> VadSegmenter(vad) },
    private val asrFactory: () -> AsrEngine = { SherpaAsrEngine() },
) {

    suspend fun transcribe(
        trackKey: String,
        trackPath: String,
        mediaFile: File,
        senseVoiceDir: File,
        vadModelFile: File,
        asrConfig: AsrConfig,
        modelId: String,
        modelRevision: String = "",
        sourceLang: String = "auto",
        showEventTags: Boolean = true,
        onProgress: (stage: String, done: Long, total: Long) -> Unit = { _, _, _ -> },
        onDocUpdated: (AiSubtitleDoc) -> Unit = {},
    ): AiSubtitleDoc {
        val docId = store.docIdFor(trackKey)
        val inputVersion = "${mediaFile.length()}:${mediaFile.lastModified()}:$modelId:$modelRevision:$sourceLang:$showEventTags"
        val checkpoint = store.loadCheckpoint(docId)?.takeIf {
            it.trackKey == trackKey && (it.inputVersion == null || it.inputVersion == inputVersion)
        }
        val lines = ArrayList<AiSubtitleLine>(checkpoint?.lines.orEmpty())
        val createdAt = checkpoint?.createdAtEpochMs?.takeIf { it > 0 } ?: System.currentTimeMillis()
        val resumeAfter = checkpoint?.processedSegments ?: 0
        var processed = 0
        val asrMeta = AiAsrMeta(
            modelId = modelId,
            modelRevision = modelRevision,
            sourceLang = sourceLang,
            channelMode = "mix",
        )

        fun buildDoc(): AiSubtitleDoc = AiSubtitleDoc(
            docId = docId,
            trackKey = trackKey,
            trackPathAtCreation = trackPath,
            sourceKind = AiSubtitleDoc.SOURCE_ASR,
            createdAtEpochMs = createdAt,
            asr = asrMeta,
            lines = lines.toList(),
        )

        val engine = asrFactory()
        val segmenter = segmenterFactory(vadModelFile)
        try {
            engine.load(asrConfig.copy(modelDir = senseVoiceDir))
            onProgress("decoding", 0, 0)
            fun consume(segments: List<VadSegment>) {
                for (seg in segments) {
                    if (processed < resumeAfter) {
                        processed++
                        continue
                    }
                    val result = engine.transcribe(seg.samples, seg.startMs)
                    processed++
                    if (result != null && result.text.isNotBlank()) {
                        val text = AsrTextPostProcessor.withEventTag(result.text, result.event, showEventTags)
                        lines.add(AiSubtitleLine(startMs = seg.startMs, endMs = seg.endMs, source = text))
                    }
                    if (!store.saveCheckpoint(
                        docId,
                        AiAsrCheckpoint(
                            trackKey = trackKey,
                            processedSegments = processed,
                            inputVersion = inputVersion,
                            createdAtEpochMs = createdAt,
                            lines = lines.toList(),
                        ),
                    )) throw java.io.IOException("识别进度保存失败")
                    onProgress("transcribing", lines.size.toLong(), 0)
                    onDocUpdated(buildDoc())
                }
            }

            runInterruptible(Dispatchers.IO) {
                decode(mediaFile) { chunk ->
                    val segments = segmenter.accept(chunk)
                    if (segments.isNotEmpty()) consume(segments)
                }
            }
            consume(segmenter.finish())

            val doc = buildDoc()
            if (doc.lines.none { it.source.isNotBlank() }) {
                store.clearCheckpoint(docId)
                throw java.io.IOException("未识别到语音，请检查音轨或更换识别模型")
            }
            if (!store.save(doc)) throw java.io.IOException("AI 字幕写入失败")
            store.clearCheckpoint(docId)
            onProgress("done", lines.size.toLong(), lines.size.toLong())
            onDocUpdated(doc)
            return doc
        } finally {
            runCatching { engine.close() }
            runCatching { segmenter.close() }
        }
    }

    suspend fun translate(
        doc: AiSubtitleDoc,
        provider: TranslationProvider,
        targetLang: String,
        sourceLang: String = "auto",
        options: MtOptions = MtOptions(),
        providerKind: String = "local",
        modelOrApiFingerprint: String = "",
        promptVersion: Int = 1,
        glossaryHash: String = "",
        onlyFailed: Boolean = false,
        overwriteUserEdited: Boolean = false,
        pipeline: TranslationPipeline = TranslationPipeline(),
        onProgress: (stage: String, done: Long, total: Long) -> Unit = { _, _, _ -> },
        onDocUpdated: (AiSubtitleDoc) -> Unit = {},
    ): AiSubtitleDoc = withContext(Dispatchers.IO) {
        val input = if (doc.translation == null && doc.lines.any { it.userEdited }) doc else doc.forTarget(targetLang)
        val mutable = input.lines.toMutableList()
        val indices = input.lines.indices.filter { i ->
            val line = mutable[i]
            when {
                line.source.isBlank() -> false
                line.userEdited && !overwriteUserEdited -> false
                onlyFailed -> line.status == AiSubtitleLine.STATUS_FAILED
                else -> overwriteUserEdited || line.status != AiSubtitleLine.STATUS_DONE || line.translated.isNullOrBlank()
            }
        }
        if (indices.isEmpty()) {
            onProgress("done", 0, 0)
            return@withContext input
        }
        val translationMeta = AiTranslationMeta(
            providerKind = providerKind,
            modelOrApiFingerprint = modelOrApiFingerprint,
            targetLang = targetLang,
            promptVersion = promptVersion,
            glossaryHash = glossaryHash,
        )
        fun snapshot(): AiSubtitleDoc = input.copy(translation = translationMeta, lines = mutable.toList())
        fun persist() {
            val next = snapshot()
            if (!store.save(next)) throw java.io.IOException("翻译进度保存失败")
            onDocUpdated(next)
        }

        val request = indices.map { i -> TranslationLine(i + 1, doc.lines[i].source) }
        var doneCount = 0
        val outcome = pipeline.translateAll(
            provider = provider,
            lines = request,
            sourceLang = sourceLang,
            targetLang = targetLang,
            options = options,
            onLinesTranslated = { out ->
                for (line in out) {
                    val pos = line.index - 1
                    if (pos in mutable.indices) {
                        mutable[pos] = mutable[pos].copy(
                            translated = line.text,
                            status = AiSubtitleLine.STATUS_DONE,
                        )
                    }
                }
                doneCount += out.size
                persist()
                onProgress("translating", doneCount.toLong(), request.size.toLong())
            },
        )
        for ((index, _) in outcome.failed) {
            val pos = index - 1
            if (pos in mutable.indices) {
                mutable[pos] = mutable[pos].copy(
                    status = AiSubtitleLine.STATUS_FAILED,
                )
            }
        }
        val finalDoc = snapshot()
        if (!store.save(finalDoc)) throw java.io.IOException("AI 字幕保存失败")
        store.clearCheckpoint(doc.docId)
        onProgress("done", doneCount.toLong(), request.size.toLong())
        onDocUpdated(finalDoc)
        finalDoc
    }
}
