package com.kiite.player.data.ai

/**
 * 逐句编辑 AI 译文（P2-WP1）：
 * - 非空译文 → `status = done` 且 `userEdited = true`（之后重翻默认受保护，不覆盖）；
 * - 清空译文 → 回到未翻译状态（`userEdited = false`，允许重 Translate 补齐）；
 * - 时间轴与原文保持不变，只改译文列。
 */
object AiTranslationEditor {
    fun editTranslation(doc: AiSubtitleDoc, index: Int, text: String): AiSubtitleDoc? {
        if (index !in doc.lines.indices) return null
        val line = doc.lines[index]
        val clean = text.trim()
        if (clean.isNotEmpty() && clean == line.translated && line.status == AiSubtitleLine.STATUS_DONE) return doc
        val updated = if (clean.isEmpty()) {
            line.copy(translated = null, status = AiSubtitleLine.STATUS_UNTRANSLATED, userEdited = false)
        } else {
            line.copy(translated = clean, status = AiSubtitleLine.STATUS_DONE, userEdited = true)
        }
        if (updated == line) return doc
        return doc.copy(lines = doc.lines.toMutableList().also { it[index] = updated })
    }
}
