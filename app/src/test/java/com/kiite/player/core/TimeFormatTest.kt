package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** F：播放页/台本页/作品详情共用的时长与倍率格式化口径。 */
class TimeFormatTest {

    @Test
    fun `clock 输出 m ss 且负数按零处理`() {
        assertEquals("0:00", TimeFormat.clock(0L))
        assertEquals("0:00", TimeFormat.clock(-5_000L))
        assertEquals("0:01", TimeFormat.clock(1_999L))
        assertEquals("1:05", TimeFormat.clock(65_000L))
        assertEquals("75:30", TimeFormat.clock(75L * 60_000L + 30_000L))
    }

    @Test
    fun `duration 不足一小时为 mm ss 超过则带小时`() {
        assertEquals("0:00", TimeFormat.duration(0L))
        assertEquals("0:00", TimeFormat.duration(-1L))
        assertEquals("5:09", TimeFormat.duration(5 * 60_000L + 9_000L))
        assertEquals("1:02:03", TimeFormat.duration(3_600_000L + 2 * 60_000L + 3_000L))
        assertEquals("10:00:00", TimeFormat.duration(10 * 3_600_000L))
    }

    @Test
    fun `speed 常见档位保留一位小数其它两位`() {
        assertEquals("0.5", TimeFormat.speed(0.5f))
        assertEquals("0.75", TimeFormat.speed(0.75f))
        assertEquals("1.0", TimeFormat.speed(1.0f))
        assertEquals("1.25", TimeFormat.speed(1.25f))
        assertEquals("1.5", TimeFormat.speed(1.5f))
        assertEquals("1.75", TimeFormat.speed(1.75f))
        assertEquals("2.0", TimeFormat.speed(2.0f))
        assertEquals("2.5", TimeFormat.speed(2.5f))
        assertEquals("3.0", TimeFormat.speed(3.0f))
        assertEquals("1.12", TimeFormat.speed(1.123f))
    }
}
