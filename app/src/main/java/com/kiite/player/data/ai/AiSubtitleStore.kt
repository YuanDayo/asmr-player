package com.kiite.player.data.ai

import com.kiite.player.core.ParsedScript
import com.kiite.player.core.ScriptFormat
import com.kiite.player.core.TimedLine
import com.kiite.player.data.AtomicFiles
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AiSubtitleLine(
    val startMs: Long,
    val endMs: Long,
    /** 原文（ASR 识别或人工台本行）。 */
    val source: String,
    val translated: String? = null,
    /** `done` / `failed` / `untranslated`。 */
    val status: String = STATUS_UNTRANSLATED,
    val userEdited: Boolean = false,
) {
    companion object {
        const val STATUS_DONE = "done"
        const val STATUS_FAILED = "failed"
        const val STATUS_UNTRANSLATED = "untranslated"
    }
}

/** ASR 断点：已处理的 VAD 段数 + 已产出的行（重跑时按段序号跳过，不持久化 PCM）。 */
@Serializable
data class AiAsrCheckpoint(
    val trackKey: String,
    val processedSegments: Int = 0,
    val inputVersion: String? = null,
    val createdAtEpochMs: Long = 0L,
    val lines: List<AiSubtitleLine> = emptyList(),
)

@Serializable
data class AiAsrMeta(
    val modelId: String = "",
    val modelRevision: String = "",
    val sourceLang: String = "auto",
    val channelMode: String = "mix",
)

@Serializable
data class AiTranslationMeta(
    val providerKind: String = "",
    val modelOrApiFingerprint: String = "",
    val targetLang: String = "zh-CN",
    val promptVersion: Int = 1,
    val glossaryHash: String = "",
)

/** Canonical AI 字幕文档（`files/ai-subtitles/docs/<docId>.json`，真相源；派生 `.srt` 由它生成）。 */
@Serializable
data class AiSubtitleDoc(
    val schemaVersion: Int = 1,
    val docId: String,
    /** 曲目稳定键（当前用曲目路径；换机重写时按指纹重新匹配）。 */
    val trackKey: String,
    val trackPathAtCreation: String = "",
    /** `asr` 或 `existing`（已有台本直接翻译）。 */
    val sourceKind: String = SOURCE_ASR,
    val sourceScriptFingerprint: String? = null,
    val createdAtEpochMs: Long = 0L,
    val asr: AiAsrMeta? = null,
    val translation: AiTranslationMeta? = null,
    val lines: List<AiSubtitleLine> = emptyList(),
    val untimed: Boolean = false,
    val translations: Map<String, TranslationDraft> = emptyMap(),
) {
    @Serializable
    data class TranslationDraft(val meta: AiTranslationMeta?, val lines: List<AiSubtitleLine>)

    fun forTarget(target: String): AiSubtitleDoc {
        val previous = translation?.targetLang
        if (previous.orEmpty() == target || previous == null && !hasTranslation && target !in translations) return this
        val saved = translations[target]
        return copy(
            translations = if (previous == null && !hasTranslation) translations - target
                else (translations - target) + (previous.orEmpty() to TranslationDraft(translation, lines)),
            translation = saved?.meta,
            lines = saved?.lines ?: lines.map {
                it.copy(translated = null, status = AiSubtitleLine.STATUS_UNTRANSLATED, userEdited = false)
            },
        )
    }

    val hasTranslation: Boolean
        get() = lines.any { it.status == AiSubtitleLine.STATUS_DONE && !it.translated.isNullOrBlank() }

    companion object {
        const val SOURCE_ASR = "asr"
        const val SOURCE_EXISTING = "existing"
    }
}

@Serializable
data class AiSourcePrefs(
    val previousSourceKey: Map<String, String> = emptyMap(),
    val lockedSourceKey: Map<String, String> = emptyMap(),
)

/** AI 字幕的显示 / 导出模式。 */
object AiDisplayModes {
    const val ORIGINAL = "original"
    const val TRANSLATED = "translated"
    const val BILINGUAL = "bilingual"
    val ALL = setOf(ORIGINAL, TRANSLATED, BILINGUAL)
}

/** 把 canonical 文档渲染成 Kiite 现有台本消费的 `TimedLine` / `ParsedScript` / SRT 文本。 */
object AiSubtitleRenderer {

    fun hasTranslated(line: AiSubtitleLine): Boolean =
        !line.translated.isNullOrBlank()

    fun textOf(line: AiSubtitleLine, mode: String, translatedFirst: Boolean = true): String {
        val translated = if (hasTranslated(line)) line.translated!!.trim() else null
        return when (mode) {
            AiDisplayModes.TRANSLATED -> translated ?: line.source
            AiDisplayModes.BILINGUAL -> when {
                translated == null -> line.source
                translatedFirst -> translated + "\n" + line.source
                else -> line.source + "\n" + translated
            }
            else -> line.source
        }
    }

    fun timedLines(doc: AiSubtitleDoc, mode: String = AiDisplayModes.ORIGINAL, translatedFirst: Boolean = true): List<TimedLine> =
        doc.lines.map { line ->
            TimedLine(startMs = line.startMs, endMs = line.endMs, text = textOf(line, mode, translatedFirst))
        }

    fun toParsedScript(
        doc: AiSubtitleDoc,
        mode: String = AiDisplayModes.ORIGINAL,
        translatedFirst: Boolean = true,
    ): ParsedScript {
        if (doc.untimed) return ParsedScript(
            format = ScriptFormat.TXT,
            plainText = doc.lines.joinToString("\n") { textOf(it, mode, translatedFirst) },
            timedLines = emptyList(), title = null, warning = null,
        )
        val lines = timedLines(doc, mode, translatedFirst)
        return ParsedScript(
            format = ScriptFormat.SRT,
            plainText = lines.joinToString("\n") { it.text },
            timedLines = lines,
            title = null,
            warning = null,
        )
    }

    fun renderSrt(
        doc: AiSubtitleDoc,
        mode: String = AiDisplayModes.BILINGUAL,
        translatedFirst: Boolean = true,
    ): String {
        if (doc.untimed) return toParsedScript(doc, mode, translatedFirst).plainText
        val sb = StringBuilder()
        var seq = 0
        for (line in doc.lines) {
            val text = textOf(line, mode, translatedFirst)
            if (text.isBlank()) continue
            seq++
            val end = if (line.endMs > line.startMs) line.endMs else line.startMs + 100L
            sb.append(seq).append('\n')
            sb.append(formatTimestamp(line.startMs)).append(" --> ").append(formatTimestamp(end)).append('\n')
            sb.append(text).append("\n\n")
        }
        return sb.toString()
    }

    /** 导出 WebVTT（与 SRT 同模式：原文 / 译文 / 双语）。 */
    fun renderVtt(
        doc: AiSubtitleDoc,
        mode: String = AiDisplayModes.BILINGUAL,
        translatedFirst: Boolean = true,
    ): String {
        if (doc.untimed) return toParsedScript(doc, mode, translatedFirst).plainText
        val sb = StringBuilder("WEBVTT\n\n")
        var seq = 0
        for (line in doc.lines) {
            val text = textOf(line, mode, translatedFirst)
            if (text.isBlank()) continue
            seq++
            val end = if (line.endMs > line.startMs) line.endMs else line.startMs + 100L
            sb.append(seq).append('\n')
            sb.append(formatVttTimestamp(line.startMs)).append(" --> ").append(formatVttTimestamp(end)).append('\n')
            sb.append(text).append("\n\n")
        }
        return sb.toString()
    }

    fun formatVttTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val total = safe / 1000L
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        val milli = safe % 1000
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", h, m, s, milli)
    }

    fun formatTimestamp(ms: Long): String {
        val total = (ms.coerceAtLeast(0L)) / 1000L
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        val milli = ms.coerceAtLeast(0L) % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, milli)
    }
}

/**
 * AI 字幕文档的落盘存储：
 * - 真相源 `files/ai-subtitles/docs/<docId>.json`（原子写）；
 * - 派生 `files/ai-subtitles/srt/<docId>.srt`（双语，供 `ScriptParser` / 导出）；
 * - 断点 `files/ai-subtitles/checkpoints/<docId>.json`（完成/取消即删）；
 * - 每曲来源偏好 `files/ai-subtitles/source-prefs.json`。
 */
class AiSubtitleStore(filesDir: File) {

    private val root = File(filesDir, DIR)
    private val docsDir = File(root, DOCS_DIR)
    private val srtDir = File(root, SRT_DIR)
    private val checkpointsDir = File(root, CHECKPOINTS_DIR)
    private val prefsFile = File(root, PREFS_FILE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    val rootDir: File get() = root
    val docsRoot: File get() = docsDir

    fun docIdFor(trackKey: String): String = sha256Hex(trackKey.toByteArray(Charsets.UTF_8)).take(24)

    fun docFile(docId: String): File = File(docsDir, "$docId.json")
    fun srtFile(docId: String): File = File(srtDir, "$docId.srt")
    fun checkpointFile(docId: String): File = File(checkpointsDir, "$docId.json")

    fun load(docId: String): AiSubtitleDoc? {
        if (!isSafeDocId(docId)) return null
        return AtomicFiles.readOrQuarantine(docFile(docId)) {
            json.decodeFromString(AiSubtitleDoc.serializer(), it)
        }
    }

    fun loadForTrack(trackKey: String): AiSubtitleDoc? =
        load(docIdFor(trackKey))?.takeIf { it.trackKey == trackKey }

    /** 保存文档并同步写出派生双语 SRT（两个文件都原子写）。 */
    fun save(doc: AiSubtitleDoc, srtMode: String = AiDisplayModes.BILINGUAL, translatedFirst: Boolean = true): Boolean {
        if (!isSafeDocId(doc.docId)) return false
        val ok = AtomicFiles.writeText(docFile(doc.docId), json.encodeToString(AiSubtitleDoc.serializer(), doc))
        if (!ok) return false
        val derived = if (doc.untimed) File(srtDir, "${doc.docId}.txt") else srtFile(doc.docId)
        return AtomicFiles.writeText(derived, AiSubtitleRenderer.renderSrt(doc, srtMode, translatedFirst))
    }

    fun delete(docId: String): Boolean {
        if (!isSafeDocId(docId)) return false
        var ok = true
        for (f in listOf(docFile(docId), srtFile(docId), File(srtDir, "$docId.txt"), checkpointFile(docId))) {
            if (f.exists() && !f.delete()) ok = false
        }
        return ok
    }

    fun saveCheckpoint(docId: String, checkpoint: AiAsrCheckpoint): Boolean {
        if (!isSafeDocId(docId)) return false
        return AtomicFiles.writeText(checkpointFile(docId), json.encodeToString(AiAsrCheckpoint.serializer(), checkpoint))
    }

    fun loadCheckpoint(docId: String): AiAsrCheckpoint? {
        if (!isSafeDocId(docId)) return null
        return AtomicFiles.readOrQuarantine(checkpointFile(docId)) {
            json.decodeFromString(AiAsrCheckpoint.serializer(), it)
        }
    }

    fun clearCheckpoint(docId: String) {
        if (!isSafeDocId(docId)) return
        val f = checkpointFile(docId)
        if (f.exists()) f.delete()
    }

    fun loadSourcePrefs(): AiSourcePrefs {
        val raw = AtomicFiles.readOrQuarantine(prefsFile) { json.decodeFromString(AiSourcePrefs.serializer(), it) }
        return raw ?: AiSourcePrefs()
    }

    fun saveSourcePrefs(prefs: AiSourcePrefs): Boolean =
        AtomicFiles.writeText(prefsFile, json.encodeToString(AiSourcePrefs.serializer(), prefs))

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        const val DIR = "ai-subtitles"
        const val DOCS_DIR = "docs"
        const val SRT_DIR = "srt"
        const val CHECKPOINTS_DIR = "checkpoints"
        const val PREFS_FILE = "source-prefs.json"
        private val DOC_ID_REGEX = Regex("^[0-9a-f]{8,64}$")

        fun isSafeDocId(id: String): Boolean = DOC_ID_REGEX.matches(id)
    }
}
