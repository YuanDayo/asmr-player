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
