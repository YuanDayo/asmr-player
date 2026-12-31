package com.kiite.player.core

import kotlinx.serialization.Serializable

/**
 * 台本阅读位置（B4）。
 *
 * 键是「曲目路径 + 台本来源」——换曲目、换台本、切回内嵌台本都不会串到别的集。
 * [fingerprint] 是台本内容指纹：同一路径下台本被替换/改脏后，旧行号不再可信，
 * 这时宁可回到当前播放句，也不把用户丢到错误的位置。
 */
@Serializable
data class ReadingPosition(
    val key: String = "",
    /** 台本内容指纹：有时间轴按「行数 + 起点 + 文本」，纯文本按正文。 */
    val fingerprint: String = "",
    val lineCount: Int = 0,
    /** 有时间轴：首个可见句下标与像素偏移。 */
    val lineIndex: Int = 0,
    val lineOffset: Int = 0,
    /** 纯文本：滚动比例 0..1。 */
    val ratio: Float = 0f,
    /** 是否手动离开当前进度（恢复时保持暂停自动跟随，不被立刻拉回当前句）。 */
    val manual: Boolean = false,
    val updatedAt: Long = 0L,
)

/**
 * 阅读状态的纯逻辑：键构造、指纹、恢复校验、有条数上限的合并。
 * 不碰磁盘、不依赖 Android，便于 JVM 单测钉死边界。
 */
object ReadingState {

    /** 最多记这么多条（按最近更新保留），避免几百集听下来 JSON 无限膨胀。 */
    const val MAX_ENTRIES = 300
    const val EMBEDDED = "__embedded__"
    const val NONE = "__none__"

    /** 台本来源标识：文件路径 > 内嵌标记 > 无台本占位。 */
    fun scriptRef(scriptPath: String?, fromEmbedded: Boolean): String = when {
        !scriptPath.isNullOrBlank() -> scriptPath
        fromEmbedded -> EMBEDDED
        else -> NONE
    }

    /** 阅读位置键 = 曲目路径 + 台本来源（用 NUL 分隔，普通路径里不会出现）。 */
    fun key(trackPath: String, scriptPath: String?, fromEmbedded: Boolean): String =
        trackPath + "\u0000" + scriptRef(scriptPath, fromEmbedded)

    /** 时间轴台本指纹：行数 + 每句起点和文本。 */
    fun fingerprintTimed(lines: List<TimedLine>): String {
        val sb = StringBuilder()
        sb.append(lines.size).append('|')
        for (line in lines) {
            sb.append(line.startMs).append(':').append(line.text).append('\n')
        }
        return fnv1a64(sb.toString())
    }

    /** 纯文本台本指纹：长度 + 正文。 */
    fun fingerprintPlain(text: String): String = text.length.toString() + "|" + fnv1a64(text)

    /** 校验保存的时间轴位置是否还能用；内容变了 / 行号越界返回 null（回到当前句）。 */
    fun validTimed(saved: ReadingPosition?, lineCount: Int, fingerprint: String): ReadingPosition? {
        if (saved == null || lineCount <= 0) return null
        if (saved.fingerprint != fingerprint) return null
        if (saved.lineIndex !in 0 until lineCount) return null
        return saved.copy(lineOffset = saved.lineOffset.coerceAtLeast(0))
    }

    /** 校验纯文本阅读比例是否还能用。 */
    fun validPlain(saved: ReadingPosition?, fingerprint: String): ReadingPosition? {
        if (saved == null || saved.fingerprint != fingerprint) return null
        return saved.copy(ratio = saved.ratio.coerceIn(0f, 1f))
    }

    /** 合并一条新位置；超过 [maxEntries] 时按 updatedAt 丢弃最旧的。 */
    fun put(
        existing: Map<String, ReadingPosition>,
        position: ReadingPosition,
        maxEntries: Int = MAX_ENTRIES,
    ): Map<String, ReadingPosition> {
        val next = existing + (position.key to position)
        if (next.size <= maxEntries) return next
        return next.values
            .sortedByDescending { it.updatedAt }
            .take(maxEntries.coerceAtLeast(1))
            .associateBy { it.key }
    }

    private fun fnv1a64(s: String): String {
        var h = -0x340d631b7bdddcdbL // 0xcbf29ce484222325 的有符号表示
        for (ch in s) {
            h = h xor ch.code.toLong()
            h *= 0x100000001b3L
        }
        return java.lang.Long.toHexString(h)
    }
}
