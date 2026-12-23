package com.kiite.player.playback

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** D6：音效资源释放判定。 */
class AudioFxLifecycleTest {

    @Test
    fun `只有开关开 会话有效 播放活跃同时满足才持有处理资源`() {
        assertTrue(AudioFxLifecycle.shouldHold(enabled = true, sessionId = 7, playbackActive = true))
        assertFalse(AudioFxLifecycle.shouldHold(enabled = false, sessionId = 7, playbackActive = true))
        assertFalse(AudioFxLifecycle.shouldHold(enabled = true, sessionId = 0, playbackActive = true))
        assertFalse(AudioFxLifecycle.shouldHold(enabled = true, sessionId = 7, playbackActive = false))
    }

    @Test
    fun `停止或放完释放资源 缓冲和可播放时持有`() {
        assertEquals(false, AudioFxLifecycle.isPlaybackActiveForState(Player.STATE_IDLE))
        assertEquals(false, AudioFxLifecycle.isPlaybackActiveForState(Player.STATE_ENDED))
        assertEquals(true, AudioFxLifecycle.isPlaybackActiveForState(Player.STATE_BUFFERING))
        assertEquals(true, AudioFxLifecycle.isPlaybackActiveForState(Player.STATE_READY))
        // 未知状态不改变现状
        assertEquals(null, AudioFxLifecycle.isPlaybackActiveForState(-1))
    }

    @Test
    fun `一次播放到停止再恢复的持有状态序列`() {
        // 缓冲/可播放 → 持有；停止 → 释放；再次缓冲 → 重新持有；放完 → 释放
        val states = listOf(
            Player.STATE_BUFFERING,
            Player.STATE_READY,
            Player.STATE_IDLE,
            Player.STATE_BUFFERING,
            Player.STATE_ENDED,
        )
        val held = states.map { st ->
            val active = AudioFxLifecycle.isPlaybackActiveForState(st) ?: true
            AudioFxLifecycle.shouldHold(enabled = true, sessionId = 3, playbackActive = active)
        }
        assertEquals(listOf(true, true, false, true, false), held)
    }
}
