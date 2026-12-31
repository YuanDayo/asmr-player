package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** D4：顶栏主题按钮三态循环。 */
class ThemeCycleTest {

    @Test
    fun `三态按 跟随系统 浅色 深色 循环`() {
        assertEquals("light", ThemeCycle.next("system"))
        assertEquals("dark", ThemeCycle.next("light"))
        assertEquals("system", ThemeCycle.next("dark"))
    }

    @Test
    fun `未知或空值从浅色开始`() {
        assertEquals("light", ThemeCycle.next(null))
        assertEquals("light", ThemeCycle.next(""))
        assertEquals("light", ThemeCycle.next("unknown"))
    }

    @Test
    fun `三态都有用户可读标签`() {
        assertEquals("跟随系统", ThemeCycle.label("system"))
        assertEquals("浅色", ThemeCycle.label("light"))
        assertEquals("深色", ThemeCycle.label("dark"))
        assertEquals("跟随系统", ThemeCycle.label(null))
    }
}
