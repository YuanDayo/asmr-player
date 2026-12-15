package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** 音效面板 2D 调音垫：横轴环绕宽度、纵轴低频量。 */
class AudioFxPadTest {

    @Test
    fun `边界值与钳制`() {
        assertEquals(0, AudioFxPad.virtualizerOf(-1f))
        assertEquals(AudioFx.STRENGTH_MAX, AudioFxPad.virtualizerOf(2f))
        assertEquals(0, AudioFxPad.bassOf(1f))
        assertEquals(AudioFx.STRENGTH_MAX, AudioFxPad.bassOf(0f))
    }

    @Test
    fun `应用坐标后反算回同一位置`() {
        val fx = AudioFxPad.apply(AudioFxSettings(), 0.25f, 0.7f)
        val (x, y) = AudioFxPad.pointOf(fx)
        assertEquals(0.25f, x, 0.01f)
        assertEquals(0.7f, y, 0.01f)
    }

    @Test
    fun `只改两轴，其它音效参数原样保留`() {
        val base = AudioFxSettings(
            enabled = true,
            gains = listOf(-2, 1, 3, 0, -1),
            bassBoost = 2,
            virtualizer = 3,
            loudnessGainMb = 1500,
        )
        val next = AudioFxPad.apply(base, 0.8f, 0.1f)
        assertEquals(base.enabled, next.enabled)
        assertEquals(base.gains, next.gains)
        assertEquals(base.loudnessGainMb, next.loudnessGainMb)
        assertEquals(AudioFxPad.virtualizerOf(0.8f), next.virtualizer)
        assertEquals(AudioFxPad.bassOf(0.1f), next.bassBoost)
    }
}
