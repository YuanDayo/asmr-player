package com.kiite.player.ai.translate

/**
 * 把整篇字幕切成翻译批次：默认每批 ≤ 10 行且源文本总字符数 ≤ 1600 字；
 * 超长单行单独成批（不丢弃、不截断）。
 */
object SubtitleBatcher {

    const val DEFAULT_MAX_LINES = 10
    const val DEFAULT_MAX_CHARS = 1600

    fun batches(
        lines: List<TranslationLine>,
        maxLines: Int = DEFAULT_MAX_LINES,
        maxChars: Int = DEFAULT_MAX_CHARS,
    ): List<List<TranslationLine>> {
        require(maxLines >= 1) { "maxLines 必须 ≥ 1" }
        require(maxChars >= 1) { "maxChars 必须 ≥ 1" }
        if (lines.isEmpty()) return emptyList()
        val out = ArrayList<List<TranslationLine>>()
        var cur = ArrayList<TranslationLine>()
        var chars = 0
        for (line in lines) {
            val len = line.text.length
            val exceeds = cur.size >= maxLines || (cur.isNotEmpty() && chars + len > maxChars)
            if (exceeds) {
                out.add(cur)
                cur = ArrayList()
                chars = 0
            }
            cur.add(line)
            chars += len
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out
    }

    /** 把失败的一批对半拆成两批（单行不再拆）。 */
    fun splitHalf(batch: List<TranslationLine>): List<List<TranslationLine>> {
        if (batch.size <= 1) return listOf(batch)
        val mid = (batch.size + 1) / 2
        return listOf(batch.subList(0, mid).toList(), batch.subList(mid, batch.size).toList())
    }
}
