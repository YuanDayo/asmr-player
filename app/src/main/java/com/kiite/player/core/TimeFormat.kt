package com.kiite.player.core

import java.util.Locale

/**
 * 时间与倍率的统一显示口径（F：从 PlayerScreen / LibraryScreen / ScriptController 抽出的纯函数）。
 *
 * 此前页面各自手写 `"%d:%02d".format(...)` 与倍率分支，同一个时长在播放页、台本页、
 * 作品详情里可能格式化出不同结果；集中在这里后可以直接用 JVM 单测钉住输出。
 */
object TimeFormat {

    /** `m:ss`（超过一小时也按总分钟显示，例如 `75:30`）。负数按 0 处理。 */
    fun clock(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
    }

    /** 长时长：`h:mm:ss`，不足一小时就是 `mm:ss`。负数按 0 处理。 */
    fun duration(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = total % 3600 / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }

    /** 倍率显示：精确命中常见档位时保留一位小数，其它值保留两位。 */
    fun speed(v: Float): String = when (v) {
        0.5f -> "0.5"
        0.75f -> "0.75"
        1.0f -> "1.0"
        1.25f -> "1.25"
        1.5f -> "1.5"
        1.75f -> "1.75"
        2.0f -> "2.0"
        2.5f -> "2.5"
        3.0f -> "3.0"
        else -> String.format(Locale.US, "%.2f", v)
    }
}
