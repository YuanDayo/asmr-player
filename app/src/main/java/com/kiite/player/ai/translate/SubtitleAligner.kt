package com.kiite.player.ai.translate

/**
 * 分隔符协议解析器：输入 `␟序号␟原文`，要求输出严格同序号、同数量、无多余杂行。
 *
 * 严禁按行号 zip 硬对齐——模型少翻/多翻一行时宁可整批判失败走拆半重试。
 */
object SubtitleAligner {

    private val MARKER = Regex("␟\\s*(\\d+)\\s*␟")
    private val CODE_FENCE = Regex("^```[a-zA-Z]*\\s*$")

    data class Parsed(
        /** 序号 -> 译文（trim 后非空）。 */
        val translations: Map<Int, String>,
        /** 为 null 表示整批严格对齐；否则是失败原因（可读）。 */
        val error: String?,
    ) {
        val ok: Boolean get() = error == null
    }

    fun formatInput(lines: List<TranslationLine>): String =
        lines.joinToString("\n") { "␟${it.index}␟${it.text}" }

    fun parse(raw: String, expectedIndices: Collection<Int>): Parsed {
        val cleaned = stripCodeFences(raw).trim()
        if (cleaned.isEmpty()) return Parsed(emptyMap(), "模型输出为空")
        val matches = MARKER.findAll(cleaned).toList()
        if (matches.isEmpty()) return Parsed(emptyMap(), "输出中没有分隔符标记（可能被拒答或模型未遵守格式）")

        val before = cleaned.substring(0, matches.first().range.first).trim()
        if (before.isNotEmpty()) return Parsed(emptyMap(), "第一个标记前存在多余内容")

        val map = LinkedHashMap<Int, String>()
        for ((i, m) in matches.withIndex()) {
            val index = m.groupValues[1].toIntOrNull()
                ?: return Parsed(emptyMap(), "标记序号非法")
            val contentStart = m.range.last + 1
            val contentEnd = if (i + 1 < matches.size) matches[i + 1].range.first else cleaned.length
            val text = cleaned.substring(contentStart, contentEnd).trim()
            if (text.isEmpty()) return Parsed(emptyMap(), "第 $index 行译文为空")
            if (map.containsKey(index)) return Parsed(emptyMap(), "序号 $index 重复出现")
            map[index] = text
        }

        val expected = expectedIndices.toSet()
        val got = map.keys
        if (got != expected) {
            val missing = expected - got
            val extra = got - expected
            val parts = ArrayList<String>()
            if (missing.isNotEmpty()) parts.add("缺少序号 ${missing.sorted()}")
            if (extra.isNotEmpty()) parts.add("多出序号 ${extra.sorted()}")
            return Parsed(emptyMap(), "序号与请求不一致：${parts.joinToString("，")}")
        }
        return Parsed(map, null)
    }

    /** 转成严格顺序的 [TranslationLine] 列表；不通过时抛 [AlignmentException]。 */
    fun toLines(raw: String, request: List<TranslationLine>): List<TranslationLine> {
        val parsed = parse(raw, request.map { it.index })
        if (!parsed.ok) throw AlignmentException(parsed.error ?: "对齐失败")
        return request.map { TranslationLine(it.index, parsed.translations.getValue(it.index)) }
    }

    private fun stripCodeFences(raw: String): String {
        val lines = raw.lines()
        val kept = lines.filterNot { CODE_FENCE.matches(it.trim()) }
        return kept.joinToString("\n")
    }

    private val REFUSAL_PATTERNS = listOf(
        "抱歉", "很抱歉", "无法翻译", "不能翻译", "无法提供", "作为人工智能", "作为AI", "作为一个AI",
        "I'm sorry", "I am sorry", "I can't help", "I cannot", "As an AI",
    )

    /** 粗判拒答文案（不含任何分隔符且出现典型拒答句式）；只用于给失败行更好的提示文案。 */
    fun looksLikeRefusal(raw: String): Boolean {
        val t = raw.trim()
        if (t.isEmpty() || MARKER.containsMatchIn(t)) return false
        return REFUSAL_PATTERNS.any { t.contains(it, ignoreCase = true) }
    }
}
