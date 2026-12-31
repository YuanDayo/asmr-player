package com.kiite.desktop.playback

enum class QueuePlayMode(val persisted: String, val label: String) {
    SEQUENCE("sequence", "顺序播放"),
    LOOP("loop", "列表循环"),
    SHUFFLE("shuffle", "随机播放"),
    REPEAT_ONE("repeat_one", "单曲循环");

    companion object {
        fun fromPersisted(v: String): QueuePlayMode = values().firstOrNull { it.persisted == v } ?: SEQUENCE
    }
}

data class QueueSnapshot(
    val items: List<String>,
    val currentIndex: Int,
    val currentTrackId: String?,
)

/** 队列顺序 / 列表循环 / 随机 / 单曲循环纯状态机。A-B 循环只改曲目内位置，与本状态机互不干扰。 */
class QueueController(
    private val random: java.util.Random = java.util.Random(),
) {
    var items: List<String> = emptyList()
        private set
    var currentIndex: Int = -1
        private set
    var mode: QueuePlayMode = QueuePlayMode.SEQUENCE

    val currentTrackId: String? get() = items.getOrNull(currentIndex)

    fun setQueue(newItems: List<String>, startIndex: Int = 0): String? {
        items = newItems.distinct()
        if (items.isEmpty()) {
            currentIndex = -1
            return null
        }
        currentIndex = startIndex.coerceIn(0, items.lastIndex)
        return currentTrackId
    }

    /** 追加曲目到队尾；若队列为空则立即可播。 */
    fun append(trackIds: List<String>) {
        val filtered = trackIds.filter { it !in items }
        if (filtered.isEmpty()) return
        items = items + filtered
        if (currentIndex < 0) currentIndex = 0
    }

    fun skipTo(trackId: String): String? {
        val idx = items.indexOf(trackId)
        if (idx < 0) return null
        currentIndex = idx
        return trackId
    }

    /** 播放完毕后取下一首；返回 null 表示队列播放结束。 */
    fun advanceOnEnded(): String? = when (mode) {
        QueuePlayMode.REPEAT_ONE -> currentTrackId
        QueuePlayMode.SHUFFLE -> pickShuffleNext()
        QueuePlayMode.LOOP -> {
            if (items.isEmpty()) null else {
                currentIndex = (currentIndex + 1) % items.size
                currentTrackId
            }
        }
        QueuePlayMode.SEQUENCE -> {
            if (currentIndex + 1 < items.size) {
                currentIndex += 1
                currentTrackId
            } else null
        }
    }

    fun nextManual(): String? {
        if (mode == QueuePlayMode.SHUFFLE) return pickShuffleNext()
        if (items.isEmpty()) return null
        currentIndex = if (currentIndex + 1 < items.size) currentIndex + 1 else 0
        return currentTrackId
    }

    fun previousManual(): String? {
        if (items.isEmpty()) return null
        currentIndex = if (currentIndex - 1 >= 0) currentIndex - 1 else items.lastIndex
        return currentTrackId
    }

    /** 移除某首曲目（用于队列编辑与撤销测试），返回删除后的快照。 */
    fun removeAt(index: Int): QueueSnapshot? {
        if (index !in items.indices) return null
        val before = snapshot()
        val mutable = items.toMutableList()
        mutable.removeAt(index)
        items = mutable
        currentIndex = when {
            items.isEmpty() -> -1
            index < currentIndex -> currentIndex - 1
            currentIndex >= items.size -> items.lastIndex
            else -> currentIndex
        }
        return before
    }

    fun move(fromIndex: Int, toIndex: Int): QueueSnapshot? {
        if (fromIndex !in items.indices || toIndex !in items.indices) return null
        val before = snapshot()
        val current = currentTrackId
        val mutable = items.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        items = mutable
        currentIndex = items.indexOf(current).coerceAtLeast(0)
        return before
    }

    fun restore(snap: QueueSnapshot) {
        items = snap.items
        currentIndex = snap.currentIndex
    }

    fun snapshot(): QueueSnapshot = QueueSnapshot(items, currentIndex, currentTrackId)

    private fun pickShuffleNext(): String? {
        if (items.isEmpty()) return null
        if (items.size == 1) {
            currentIndex = 0
            return currentTrackId
        }
        var nextIdx = currentIndex
        var guard = 0
        while (nextIdx == currentIndex && guard++ < 20) {
            nextIdx = random.nextInt(items.size)
        }
        currentIndex = nextIdx
        return currentTrackId
    }
}
