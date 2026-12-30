package com.kiite.player.domain.ai

import com.kiite.player.core.ParsedScript
import com.kiite.player.core.ReadingState
import com.kiite.player.data.ai.AiSubtitleDoc
import com.kiite.player.data.ai.AiSubtitleLine

fun ParsedScript.sourceVersion(): String = if (timedLines.isEmpty()) ReadingState.fingerprintPlain(plainText)
    else ReadingState.fingerprintTimed(timedLines)

data class ScriptCoverage(
    val language: String,
    val version: String?,
    val source: String?,
    val total: Int = 0,
    val done: Int = 0,
    val failed: Int = 0,
    val history: Boolean = false,
    val error: String? = null,
    val originalMatches: Boolean = false,
) {
    val available get() = total > 0
    val complete get() = available && done == total
    val missing get() = error == null && !available
    val summary get() = when {
        error != null -> error
        complete -> "已翻译 · $done 句"
        done > 0 || failed > 0 -> "已译 $done/$total 句" + if (failed > 0) " · 失败 $failed 句" else ""
        available -> "$source · $total 句"
        else -> "无台本"
    }

    companion object {
        private fun matches(text: String, target: String): Boolean {
            val letters = text.take(1500).filter { it.isLetter() }
            if (letters.length < 4) return false
            val kana = letters.count { it in 'ぁ'..'ヿ' }
            val han = letters.count { it in '一'..'鿿' }
            return when (target) {
                "ja" -> kana > 1 && (kana + han) * 2 >= letters.length
                "ko" -> letters.count { it in '가'..'힣' } * 2 > letters.length
                "zh-CN", "zh-TW" -> kana == 0 && han * 2 > letters.length
                "en" -> letters.all { it in 'a'..'z' || it in 'A'..'Z' } && text.contains(' ')
                else -> false
            }
        }

        fun from(target: String, original: Pair<String, ParsedScript>?, doc: AiSubtitleDoc?): ScriptCoverage {
            val parsed = original?.second
            val version = parsed?.sourceVersion()
            val current = doc?.takeIf { parsed == null || it.sourceScriptFingerprint == version }?.forTarget(target)
            val lines = current?.lines.orEmpty().filter { it.source.isNotBlank() }
            val total = when {
                parsed == null -> lines.size
                parsed.timedLines.isNotEmpty() -> parsed.timedLines.count { it.text.isNotBlank() }
                else -> parsed.plainText.lineSequence().count { it.isNotBlank() }
            }
            val translated = lines.takeIf { current?.translation?.targetLang == target && it.size == total }.orEmpty()
            return ScriptCoverage(
                target, version ?: doc?.let { "${it.docId}:${it.createdAtEpochMs}:${it.lines.hashCode()}" },
                when {
                    original?.first?.startsWith("embedded://") == true -> "内嵌台本"
                    parsed != null -> parsed.format.name
                    doc != null -> "AI 台本"
                    else -> null
                }, total,
                translated.count { it.status == AiSubtitleLine.STATUS_DONE && !it.translated.isNullOrBlank() },
                translated.count { it.status == AiSubtitleLine.STATUS_FAILED },
                doc != null && (doc.hasTranslation || doc.translations.isNotEmpty() || current == null),
                if (original != null && total == 0) parsed?.warning ?: "无法读取台本文字" else null,
                parsed != null && matches(parsed.plainText.ifBlank { parsed.timedLines.joinToString(" ") { it.text } }, target),
            )
        }
    }
}
