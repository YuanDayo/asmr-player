package com.kiite.player.core

/**
 * 顶栏主题按钮的三态循环：跟随系统 → 浅色 → 深色 → 跟随系统。
 * 以前一键只在浅/深之间翻转，会把「跟随系统」静默改掉；现在三态都可达。
 */
object ThemeCycle {

    const val SYSTEM = "system"
    const val LIGHT = "light"
    const val DARK = "dark"

    fun next(currentId: String?): String = when (currentId) {
        SYSTEM -> LIGHT
        LIGHT -> DARK
        DARK -> SYSTEM
        else -> LIGHT
    }

    fun label(id: String?): String = when (id) {
        SYSTEM -> "跟随系统"
        LIGHT -> "浅色"
        DARK -> "深色"
        else -> "跟随系统"
    }
}
