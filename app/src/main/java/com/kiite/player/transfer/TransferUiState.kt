package com.kiite.player.transfer

/**
 * 一键换机在界面上的阶段与进度（由 ViewModel 暴露，页面只读）。
 *
 * 「有线 / 无线」在状态里不分叉：两者都是同一条 IP 链路，发送端只是把各网卡地址
 * 按「有线 / 无线」标好给用户选（见 [TransferAddress.label]）。
 */
sealed interface TransferUiState {
    /** 空闲：选择旧手机（发送）/ 新手机（接收）。 */
    data object Idle : TransferUiState

    /**
     * 旧手机：正在整理文件（code 为空）或已就绪等待新手机接入（code 为 6 位配对码）。
     */
    data class SendingReady(
        val code: String = "",
        val addresses: List<TransferAddress> = emptyList(),
        val deviceName: String = "",
        val fileCount: Int = 0,
        val bytesTotal: Long = 0L,
        val includeFiles: Boolean = true,
    ) : TransferUiState

    /** 新手机：正在监听发现广播，[devices] 是当前已发现的旧手机；[scanning] 表示监听仍在进行。 */
    data class Discovering(
        val devices: List<TransferDevice> = emptyList(),
        val scanning: Boolean = true,
    ) : TransferUiState

    /** 已连接，正在发送（[sending] = true）或接收（false）。 */
    data class Running(
        val sending: Boolean,
        val peerName: String,
        val progress: TransferProgress,
    ) : TransferUiState

    /** 旧手机：发送完成。 */
    data class Sent(
        val peerName: String,
        val files: Int,
        val bytes: Long,
    ) : TransferUiState

    /** 新手机：接收并恢复完成，等待用户重启应用使全部数据生效。 */
    data class Received(
        val peerName: String,
        val filesWritten: Int,
        val skipped: Int,
        val bytes: Long,
        val works: Int,
        val targetRoot: String,
        /** 设置恢复未完成时的提示（例如旧机备份校验不通过，只保留了曲库目录与本机设置）。 */
        val warning: String = "",
    ) : TransferUiState

    /** 出错；[sending] 标明是哪一端的失败，界面给出重试入口。 */
    data class Failed(
        val sending: Boolean,
        val message: String,
    ) : TransferUiState
}
