package com.kiite.player.ui

import java.io.File

/**
 * 封面图片模型：本地路径走 File，http(s) 远端地址原样交给 Coil。
 *
 * 远端曲目的 currentCover 可能是 URL，之前各处统一按 File(cover) 构造模型，
 * 加载必然失败——播放页整屏底图就会变成透明，直接透出下层页面。
 */
internal fun coverModel(source: String?): Any? {
    val value = source?.trim().orEmpty()
    if (value.isBlank()) return null
    return when {
        value.startsWith("http://") || value.startsWith("https://") -> value
        value.startsWith("//") -> "https:$value"
        else -> File(value)
    }
}
