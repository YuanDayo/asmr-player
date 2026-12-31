package com.kiite.player.core

/**
 * 图文并行阅读的纯逻辑（B5）：分栏比例夹取、拖动换算、图片切换序号。
 * 不依赖 Compose，边界用 JVM 单测钉死。
 */
object ParallelLayout {

    /** 图片区域最少 / 最多占内容区高度的比例：两头都留出可读区域。 */
    const val MIN_RATIO = 0.20f
    const val MAX_RATIO = 0.70f
    const val DEFAULT_RATIO = 0.42f

    fun clampRatio(value: Float): Float =
        if (value.isNaN()) DEFAULT_RATIO else value.coerceIn(MIN_RATIO, MAX_RATIO)

    fun scriptWeight(ratio: Float): Float = 1f - clampRatio(ratio)

    fun imageWeight(ratio: Float): Float = clampRatio(ratio)

    /** 拖动分隔条：向下拖增大图片占比；总高度未知（<=0）时保持原比例。 */
    fun resizedRatio(startRatio: Float, dragPx: Float, totalPx: Float): Float {
        if (totalPx <= 0f || dragPx.isNaN()) return clampRatio(startRatio)
        return clampRatio(startRatio + dragPx / totalPx)
    }

    /** 首尾循环的图片序号；数量为 0 时返回 0。 */
    fun stepIndex(index: Int, delta: Int, count: Int): Int {
        if (count <= 0) return 0
        return ((index + delta) % count + count) % count
    }

    fun clampIndex(index: Int, count: Int): Int =
        if (count <= 0) 0 else index.coerceIn(0, count - 1)

    fun counter(index: Int, count: Int): String {
        if (count <= 0) return "0 / 0"
        return (clampIndex(index, count) + 1).toString() + " / " + count
    }
}
