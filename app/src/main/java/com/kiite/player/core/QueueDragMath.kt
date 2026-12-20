package com.kiite.player.core

/**
 * 播放队列「跟手拖拽排序」的纯计算。
 *
 * 界面层只管把手指位移、槽位高度和列表视口喂进来；「位移跨过半行就该换位」
 * 「拖到上/下边缘时要滚多快」这些规则集中在这里，方便直接写 JVM 单测。
 */
object QueueDragMath {

    /**
     * 把累计拖动位移 [offsetPx]（相对当前槽位的额外位移，向下为正）换算成新的槽位下标
     * 与剩余偏移。
     *
     * 规则：每**越过**半个槽位才换一位（正好半个槽位时留在原槽，避免在边界上来回抖）；换位后剩余偏移减/加一个槽高，保证卡片在视觉上
     * 仍停在手指下面（槽位挪了一行，补偿位移也要挪一行）。
     * 到了队首 / 队尾还继续拖，或者传进来的槽高非法时，剩余偏移被夹在 ±半个槽位内，
     * 卡片不会飞出列表；下标不会越界。
     *
     * @return `first` = 应移动到的新下标；`second` = 换位后剩下的偏移（绝对值 ≤ rowHeightPx / 2）。
     */
    fun consumeSlots(offsetPx: Float, rowHeightPx: Float, index: Int, count: Int): Pair<Int, Float> {
        if (rowHeightPx <= 0f || rowHeightPx.isNaN() || count <= 0) return index to 0f
        val half = rowHeightPx / 2f
        var idx = index.coerceIn(0, count - 1)
        var off = if (offsetPx.isNaN()) 0f else offsetPx
        // 一次事件可能跨多行（快速甩动）：逐行换位，直到剩余位移不足半个槽位
        while (off > half && idx < count - 1) {
            idx++
            off -= rowHeightPx
        }
        while (off < -half && idx > 0) {
            idx--
            off += rowHeightPx
        }
        // 到头/到尾后继续拖、或单次位移超过整行：把剩余偏移收进半个槽位
        off = off.coerceIn(-half, half)
        return idx to off
    }

    /**
     * 拖动时靠近列表上/下边缘的自动滚动速度（像素 / 帧）。
     *
     * 约定：正数 = 列表向后续内容滚动（手指在下边缘），负数 = 向前滚动（手指在上边缘），
     * 0 = 手指在中间安全区，不滚动。
     *
     * - 热区是「视口两端的 [edgeZonePx]」；视口很矮时热区收缩到视口的 1/3，避免上下热区重叠。
     * - 速度在热区里线性加速：刚进热区至少 1px/帧（否则像卡住不动），越靠边越快，
     *   贴到边缘达到 [maxStepPx]；手指拖出视口外也按贴边处理。
     *
     * @param pointerY    拖拽卡片中心在视口坐标系里的 Y（像素）
     * @param viewportStart / [viewportEnd] 列表视口在滚动坐标系里的上下边界
     */
    fun edgeScrollSpeed(
        pointerY: Float,
        viewportStart: Float,
        viewportEnd: Float,
        edgeZonePx: Float,
        maxStepPx: Float,
    ): Float {
        val height = viewportEnd - viewportStart
        if (height <= 0f || maxStepPx <= 0f || edgeZonePx <= 0f ||
            pointerY.isNaN() || viewportStart.isNaN() || viewportEnd.isNaN()
        ) {
            return 0f
        }
        val zone = minOf(edgeZonePx, height / 3f)
        val topDist = pointerY - viewportStart
        val bottomDist = viewportEnd - pointerY
        val minStep = minOf(1f, maxStepPx)
        return when {
            topDist < zone -> {
                val t = ((zone - topDist) / zone).coerceIn(0f, 1f)
                -(maxStepPx * t).coerceAtLeast(minStep)
            }
            bottomDist < zone -> {
                val t = ((zone - bottomDist) / zone).coerceIn(0f, 1f)
                (maxStepPx * t).coerceAtLeast(minStep)
            }
            else -> 0f
        }
    }
}
