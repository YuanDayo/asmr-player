package com.kiite.player.ai.asr

/**
 * SenseVoice 输出的文本后处理：去掉控制 token、过滤纯标点/空行、折叠连续重复幻觉。
 */
object AsrTextPostProcessor {

    private val CONTROL_TAG = Regex("<\\|[^|]*\\|>")
    private val PUNCT_ONLY = Regex("^[\\s\\p{Punct}。、！？；：「」『』（）【】…ー〜～・，．]+$")

    /** 去掉 `<|zh|>`、`<|HAPPY|>` 等控制 token 并修剪空白。 */
    fun stripControlTags(raw: String): String = CONTROL_TAG.replace(raw, "").trim()

    /** 归一化 `lang` / `emotion` / `event` 标签字段：去掉 `<|...|>` 外壳取内部值，去掉未知占位。 */
    fun normalizeTag(raw: String?): String? {
        var v = raw?.trim().orEmpty()
        if (v.length >= 4 && v.startsWith("<|") && v.endsWith("|>")) {
            v = v.substring(2, v.length - 2).trim()
        }
        if (v.isEmpty()) return null
        if (v.equals("EMO_UNKNOWN", ignoreCase = true) || v.equals("unknown", ignoreCase = true)) return null
        return v
    }

    /** 有实际文字（含 CJK / 假名 / 字母 / 数字）才算有效行；纯标点或纯空白丢弃。 */
    fun isMeaningful(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        if (PUNCT_ONLY.matches(t)) return false
        return t.any { it.isLetterOrDigit() }
    }

    /** 可选的事件标签渲染：`（笑声）` 之类按设置保留或隐藏。 */
    fun withEventTag(text: String, event: String?, showEventTags: Boolean): String {
        if (!showEventTags) return text
        val e = normalizeTag(event) ?: return text
        if (e.equals("Speech", ignoreCase = true)) return text
        return "$text（$e）"
    }

    /**
     * 折叠连续重复的相同短句（长静音/BGM 幻觉常见）：同一文本连续出现超过 [maxRepeat] 次时，
     * 只保留前 [maxRepeat] 次，其余丢弃（返回保留下来的结果，保留原顺序）。
     */
    fun <T> collapseConsecutiveRepeats(items: List<T>, textOf: (T) -> String, maxRepeat: Int = 3): List<T> {
        if (maxRepeat < 1) return items
        val out = ArrayList<T>(items.size)
        var lastText: String? = null
        var count = 0
        for (item in items) {
            val key = textOf(item).trim()
            if (key.isNotEmpty() && key == lastText) {
                count++
                if (count > maxRepeat) continue
            } else {
                lastText = key
                count = 1
            }
            out.add(item)
        }
        return out
    }
}
