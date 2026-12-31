package com.kiite.player.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** D6：渐停平滑度（细粒度 tick）与睡眠规则代际防串扰。 */
class SleepRuleTest {

    @Test
    fun `渐停区用更细的 tick 非渐停区保持 200ms`() {
        // 还剩 60 秒、渐停 10 秒：不在渐停区
        assertEquals(SleepMath.TICK_MS, SleepMath.tickIntervalMs(60_000L, 10_000L))
        // 正好进入渐停区
        assertEquals(SleepMath.FADE_TICK_MS, SleepMath.tickIntervalMs(10_000L, 10_000L))
        assertEquals(SleepMath.FADE_TICK_MS, SleepMath.tickIntervalMs(5_000L, 10_000L))
        // 不渐停时永远走普通 tick
        assertEquals(SleepMath.TICK_MS, SleepMath.tickIntervalMs(1_000L, 0L))
    }

    @Test
    fun `最小渐停档位下每步音量变化不超过 0_02 且能平滑降到零`() {
        val fade = SleepMath.MIN_FADE_FOR_SMOOTHNESS_MS
        val step = SleepMath.maxVolumeStep(fade, SleepMath.FADE_TICK_MS)
        assertTrue("单步变化应足够小，实际 $step", step > 0f && step <= 0.02f)

        // 用 50ms tick 走完 5 秒渐停：音量单调下降、最大相邻差值 <= 0.02、末尾精确为 0
        var remaining = fade
        var prev = SleepMath.volumeAt(remaining, fade)
        var maxDelta = 0f
        var ticks = 0
        while (remaining > 0L) {
            assertTrue("渐停区应使用细 tick", SleepMath.tickIntervalMs(remaining, fade) == SleepMath.FADE_TICK_MS)
            val next = SleepMath.step(remaining, SleepMath.FADE_TICK_MS, fade)
            val delta = kotlin.math.abs(prev - next.volume)
            if (delta > maxDelta) maxDelta = delta
            assertTrue("音量必须单调不增", next.volume <= prev)
            assertTrue("音量必须在 0..1", next.volume in 0f..1f)
            prev = next.volume
            remaining = next.remainingMs
            ticks++
            if (ticks > 1000) break
        }
        assertEquals(0f, prev, 0f)
        assertTrue("最大步进 $maxDelta 应 <= 0.02", maxDelta <= 0.02f)
        assertEquals("5 秒 / 50ms = 100 步", 100, ticks)
    }

    @Test
    fun `最后一步先把音量收到零再由服务暂停`() {
        val last = SleepMath.step(30L, SleepMath.FADE_TICK_MS, 10_000L)
        assertTrue(last.done)
        assertEquals(0L, last.remainingMs)
        assertEquals(0f, last.volume, 0f)
    }

    @Test
    fun `不同停止规则互不覆盖 旧规则完成时不能清掉新规则`() {
        val arbiter = SleepArbiter()
        assertEquals(SleepStopMode.OFF, arbiter.current.mode)

        // 先设定时倒计时（第 1 代）
        val duration = arbiter.armDuration(60_000L, 10_000L)
        assertEquals(SleepStopMode.DURATION, arbiter.current.mode)
        assertEquals(duration, arbiter.current.generation)

        // 中途改成「播完本章停」（第 2 代）
        val trackEnd = arbiter.armStopAtItem(SleepStopMode.END_OF_TRACK)
        assertEquals(SleepStopMode.END_OF_TRACK, arbiter.current.mode)
        assertTrue(trackEnd != duration)

        // 旧倒计时此时走到最后一步：finish 必须被拒绝，新规则不受影响
        assertFalse(arbiter.finish(duration))
        assertEquals(SleepStopMode.END_OF_TRACK, arbiter.current.mode)
        assertEquals(trackEnd, arbiter.current.generation)

        // 真正的新规则完成时才清空
        assertTrue(arbiter.finish(trackEnd))
        assertEquals(SleepStopMode.OFF, arbiter.current.mode)
        // 重复完成不会再清一次
        assertFalse(arbiter.finish(trackEnd))
    }

    @Test
    fun `清除定时后迟到的完成回调不生效`() {
        val arbiter = SleepArbiter()
        val gen = arbiter.armDuration(5_000L, 0L)
        arbiter.clear()
        assertEquals(SleepStopMode.OFF, arbiter.current.mode)
        assertFalse(arbiter.finish(gen))
        assertEquals(SleepStopMode.OFF, arbiter.current.mode)
    }

    @Test
    fun `总时长为零按关闭处理 且新倒计时会顶替旧倒计时`() {
        val arbiter = SleepArbiter()
        val zero = arbiter.armDuration(0L, 5_000L)
        assertEquals(SleepStopMode.OFF, arbiter.current.mode)
        assertFalse(arbiter.finish(zero))

        val first = arbiter.armDuration(10_000L, 0L)
        val second = arbiter.armDuration(20_000L, 5_000L)
        assertFalse("第一代倒计时被第二代替换后不能收尾", arbiter.finish(first))
        assertEquals(second, arbiter.current.generation)
        assertTrue(arbiter.finish(second))
    }
}
