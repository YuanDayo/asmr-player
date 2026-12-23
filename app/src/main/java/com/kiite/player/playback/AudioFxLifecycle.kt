package com.kiite.player.playback

import androidx.media3.common.Player

/**
 * D6：音效处理资源的持有判定（纯逻辑）。
 *
 * 口径：开关开 + 有有效音频会话 + 播放活跃（缓冲/可播放）才持有 Equalizer 等处理对象；
 * 播放进入空闲（停止）或放完（ENDED）时释放，暂停时保持现状（避免恢复播放时重建效果器产生爆音）。
 */
object AudioFxLifecycle {

    fun shouldHold(enabled: Boolean, sessionId: Int, playbackActive: Boolean): Boolean =
        enabled && sessionId != 0 && playbackActive

    /**
     * 播放状态对应的「活跃」判断：
     *  - 空闲 / 放完 → false（释放资源）
     *  - 缓冲中 / 可播放 → true（持有资源）
     *  - 其它未知状态 → null（不改变现状）
     */
    fun isPlaybackActiveForState(playbackState: Int): Boolean? = when (playbackState) {
        Player.STATE_IDLE, Player.STATE_ENDED -> false
        Player.STATE_BUFFERING, Player.STATE_READY -> true
        else -> null
    }
}
