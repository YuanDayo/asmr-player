package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** B5：图文并行分栏与图片切换的纯逻辑。 */
class ParallelLayoutTest {

    @Test
    fun `比例夹在可读范围内`() {
        assertEquals(ParallelLayout.MIN_RATIO, ParallelLayout.clampRatio(-1f), 0.0001f)
        assertEquals(ParallelLayout.MIN_RATIO, ParallelLayout.clampRatio(0f), 0.0001f)
        assertEquals(ParallelLayout.MAX_RATIO, ParallelLayout.clampRatio(9f), 0.0001f)
        assertEquals(0.5f, ParallelLayout.clampRatio(0.5f), 0.0001f)
        assertEquals(ParallelLayout.DEFAULT_RATIO, ParallelLayout.clampRatio(Float.NaN), 0.0001f)
    }

    @Test
    fun `台本与图片权重之和恒为一`() {
        for (r in listOf(-1f, 0f, 0.2f, 0.42f, 0.7f, 2f)) {
            val s = ParallelLayout.scriptWeight(r)
            val i = ParallelLayout.imageWeight(r)
            assertEquals(1f, s + i, 0.0001f)
            assertTrue(s > 0f && i > 0f)
        }
    }

    @Test
    fun `向下拖分隔条增大图片占比`() {
        // 内容区高 1000px，向下拖 100px -> 比例 +0.1
        assertEquals(0.52f, ParallelLayout.resizedRatio(0.42f, 100f, 1000f), 0.0001f)
        assertEquals(0.32f, ParallelLayout.resizedRatio(0.42f, -100f, 1000f), 0.0001f)
    }

    @Test
    fun `拖到边界后夹住，总高度未知保持不变`() {
        assertEquals(ParallelLayout.MAX_RATIO, ParallelLayout.resizedRatio(0.65f, 500f, 1000f), 0.0001f)
        assertEquals(ParallelLayout.MIN_RATIO, ParallelLayout.resizedRatio(0.25f, -500f, 1000f), 0.0001f)
        assertEquals(0.42f, ParallelLayout.resizedRatio(0.42f, 100f, 0f), 0.0001f)
        assertEquals(0.42f, ParallelLayout.resizedRatio(0.42f, Float.NaN, 1000f), 0.0001f)
    }

    @Test
    fun `图片序号首尾循环`() {
        assertEquals(1, ParallelLayout.stepIndex(0, 1, 3))
        assertEquals(0, ParallelLayout.stepIndex(2, 1, 3))
        assertEquals(2, ParallelLayout.stepIndex(0, -1, 3))
        assertEquals(0, ParallelLayout.stepIndex(0, 1, 0))
        assertEquals(0, ParallelLayout.stepIndex(5, 1, 1))
    }

    @Test
    fun `索引与计数夹取不越界`() {
        assertEquals(0, ParallelLayout.clampIndex(5, 0))
        assertEquals(9, ParallelLayout.clampIndex(99, 10))
        assertEquals(0, ParallelLayout.clampIndex(-2, 10))
        assertEquals("5 / 10", ParallelLayout.counter(4, 10))
        assertEquals("0 / 0", ParallelLayout.counter(0, 0))
    }
}
