package com.kiite.player.domain

/**
 * 一条可撤销操作的凭据：AppRoot 底部弹出 SnackBar，点 [actionLabel] 执行 [action]。
 *
 * 默认是「撤销」（移出队列、删书签这类），但同一个通道也能承载别的补救动作 ——
 * 例如识别出成人作品后被「隐藏 R18」藏起来时，按钮写「暂时显示」。不新开一套
 * Snackbar 机制，是因为「一条提示 + 一个立刻能点的补救」本来就是同一件事。
 */
data class UndoRequest(
    val text: String,
    val actionLabel: String = "撤销",
    val action: () -> Unit,
)

/**
 * 「Hidden R18」提示的幂等守卫：同一作品短时间只提示一次。
 *
 * 下载完成后的扫描判定与 DLsite 识别完成（fetchOne）都会产生提示，两条链路共用同一个键
 * （DLsite 编号；没有编号时用曲库路径），避免同一部作品连着弹两条。
 */
object R18PromptGuard {
    /** 同一键在这个时间窗内只允许提示一次。 */
    private const val WINDOW_MS = 60_000L

    private val lastShown = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun tryClaim(key: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val k = key.trim().uppercase()
        if (k.isEmpty()) return false
        val prev = lastShown[k]
        if (prev != null && nowMs - prev in 0 until WINDOW_MS) return false
        lastShown[k] = nowMs
        return true
    }
}
