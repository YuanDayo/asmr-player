package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 播放队列跟手拖拽的两个纯规则：
 * 1）位移换位（[QueueDragMath.consumeSlots]）——换位后卡片视觉上必须还在手指下，且不越界；
 * 2）边缘自动滚动（[QueueDragMath.edgeScrollSpeed]）——中间不滚、越靠边越快、贴边最快。
 */
class QueueDragMathTest {

    private val row = 100f

    // ---------- 位移换位 ----------

    @Test
    fun `位移不足半行不换位`() {
        val (idx, off) = QueueDragMath.consumeSlots(49f, row, index = 2, count = 5)
        assertEquals(2, idx)
        assertEquals(49f, off, 0.001f)
    }

    @Test
    fun `位移正好半行留在原位不抖动`() {
        // 阈值用严格大于：±半行是边界，停在这里不算换位；再挪一点才换（否则会在两格之间来回跳）
        val (idx, off) = QueueDragMath.consumeSlots(50f, row, index = 2, count = 5)
        assertEquals(2, idx)
        assertEquals(50f, off, 0.001f)
        val (idxNeg, offNeg) = QueueDragMath.consumeSlots(-50f, row, index = 2, count = 5)
        assertEquals(2, idxNeg)
        assertEquals(-50f, offNeg, 0.001f)
    }

    @Test
    fun `刚越过半行就换到下一位并抵消一行`() {
        // 视觉连续性：原槽位 +0.51 行 == 新槽位（+1 行）-0.49 行
        val (idx, off) = QueueDragMath.consumeSlots(51f, row, index = 2, count = 5)
        assertEquals(3, idx)
        assertEquals(-49f, off, 0.001f)
    }

    @Test
    fun `向下拖过一行多换一位并剩正偏移`() {
        // 起点槽位 1（视觉 y = 100），拖到 230：落在槽位 2（y = 200）下方 30px
        val (idx, off) = QueueDragMath.consumeSlots(130f, row, index = 1, count = 5)
        assertEquals(2, idx)
        assertEquals(30f, off, 0.001f)
    }

    @Test
    fun `向上拖过一行多换一位并剩负偏移`() {
        // 起点槽位 3（视觉 y = 300），拖到 170：落在槽位 2（y = 200）上方 30px
        val (idx, off) = QueueDragMath.consumeSlots(-130f, row, index = 3, count = 5)
        assertEquals(2, idx)
        assertEquals(-30f, off, 0.001f)
    }

    @Test
    fun `一次快速甩动的多行位移逐个换位`() {
        // 拖 260px：过了 50 / 150 / 250 三道半行线 → 槽位 3（中心 300），剩 -40
        val (idx, off) = QueueDragMath.consumeSlots(260f, row, index = 0, count = 6)
        assertEquals(3, idx)
        assertEquals(-40f, off, 0.001f)
    }

    @Test
    fun `队尾继续往下拖不移出列表`() {
        val (idx, off) = QueueDragMath.consumeSlots(999f, row, index = 4, count = 5)
        assertEquals(4, idx)
        assertEquals(50f, off, 0.001f)
    }

    @Test
    fun `队首继续往上拖不移出列表`() {
        val (idx, off) = QueueDragMath.consumeSlots(-999f, row, index = 0, count = 5)
        assertEquals(0, idx)
        assertEquals(-50f, off, 0.001f)
    }

    @Test
    fun `单行队列怎么拖都不动`() {
        val (idx, off) = QueueDragMath.consumeSlots(400f, row, index = 0, count = 1)
        assertEquals(0, idx)
        assertEquals(50f, off, 0.001f)
    }

    @Test
    fun `非法下标被收进队列范围`() {
        val (idxHigh, _) = QueueDragMath.consumeSlots(0f, row, index = 99, count = 4)
        assertEquals(3, idxHigh)
        val (idxLow, _) = QueueDragMath.consumeSlots(0f, row, index = -5, count = 4)
        assertEquals(0, idxLow)
    }

    @Test
    fun `槽高非法或空队列时原样返回`() {
        assertEquals(2 to 0f, QueueDragMath.consumeSlots(500f, 0f, index = 2, count = 5))
        assertEquals(2 to 0f, QueueDragMath.consumeSlots(500f, -10f, index = 2, count = 5))
        assertEquals(2 to 0f, QueueDragMath.consumeSlots(500f, row, index = 2, count = 0))
    }

    @Test
    fun `连续换位保持视觉位置连续`() {
        // 模拟逐步拖动：初始槽位 y=300（index 3），卡片视觉 y 应始终 = 槽位 y + 剩余偏移
        var idx = 3
        var off = 0f
        var slotY = 300f + idx * row
        val step = 7f
        for (i in 1..40) {
            val (ni, no) = QueueDragMath.consumeSlots(off + step, row, idx, count = 8)
            val before = slotY + off + step
            idx = ni
            off = no
            slotY = 300f + idx * row
            assertEquals(before, slotY + off, 0.001f)
        }
        // 40 * 7 = 280px = 2.8 行：越过 50 / 150 / 250 三道线 → 槽位 6，余 -20
        assertEquals(6, idx)
        assertEquals(-20f, off, 0.001f)
    }

    // ---------- 边缘自动滚动 ----------

    // 视口 y ∈ [0, 1000]，热区 120px，最大速度 10px/帧
    private fun speed(y: Float) = QueueDragMath.edgeScrollSpeed(
        pointerY = y,
        viewportStart = 0f,
        viewportEnd = 1000f,
        edgeZonePx = 120f,
        maxStepPx = 10f,
    )

    @Test
    fun `中间安全区不滚动`() {
        assertEquals(0f, speed(500f), 0.001f)
        assertEquals(0f, speed(120f), 0.001f)      // 刚好在热区边界
        assertEquals(0f, speed(880f), 0.001f)
    }

    @Test
    fun `上边缘向前滚且越靠上越快`() {
        val far = speed(60f)     // 热区一半：t = 0.5
        val near = speed(12f)    // 贴边：t = 0.9
        val edge = speed(0f)
        assertTrue(far < 0f && near < 0f && edge < 0f)
        assertTrue("越靠边越快（$near 应快于 $far）", near < far)
        assertEquals(-5f, far, 0.001f)
        assertEquals(-9f, near, 0.001f)
        assertEquals(-10f, edge, 0.001f)
    }

    @Test
    fun `下边缘向后滚且方向相反`() {
        assertEquals(5f, speed(940f), 0.001f)
        assertEquals(9f, speed(988f), 0.001f)
        assertEquals(10f, speed(1000f), 0.001f)
    }

    @Test
    fun `刚进热区也有最小速度不卡住`() {
        // t 很小（0.1px）：线性速度 10 * 0.00083 ≈ 0.008，被抬到 1px/帧
        val s = speed(119.9f)
        assertTrue("刚进热区应至少 1px/帧，实际 $s", s <= -1f)
    }

    @Test
    fun `手指拖出视口外按贴边处理`() {
        assertEquals(-10f, speed(-200f), 0.001f)
        assertEquals(10f, speed(1400f), 0.001f)
    }

    @Test
    fun `视口很矮时热区收窄避免上下重叠`() {
        // 高 60，热区 120 → 实际热区 20。y=30 在正中间，不能滚
        val mid = QueueDragMath.edgeScrollSpeed(30f, 0f, 60f, 120f, 10f)
        assertEquals(0f, mid, 0.001f)
        val top = QueueDragMath.edgeScrollSpeed(0f, 0f, 60f, 120f, 10f)
        assertEquals(-10f, top, 0.001f)
    }

    @Test
    fun `非法视口或参数返回 0`() {
        assertEquals(0f, QueueDragMath.edgeScrollSpeed(10f, 0f, 0f, 100f, 10f), 0.001f)
        assertEquals(0f, QueueDragMath.edgeScrollSpeed(10f, 0f, 500f, 0f, 10f), 0.001f)
        assertEquals(0f, QueueDragMath.edgeScrollSpeed(10f, 0f, 500f, 100f, 0f), 0.001f)
        assertEquals(0f, QueueDragMath.edgeScrollSpeed(Float.NaN, 0f, 500f, 100f, 10f), 0.001f)
    }
}
