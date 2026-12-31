package com.kiite.player.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D3 / D4：播放服务外部事件策略的纯逻辑测试。
 * 真机上的音频焦点与蓝牙按键仍以设备回归为准，这里锁住「哪种打断暂停、哪种能恢复、不重复触发」。
 */
class PlaybackPolicyTest {

    @Test
    fun `短暂打断暂停并记住待恢复 结束后恢复`() {
        val d = PlaybackPolicy.decide(AudioInterrupt.FOCUS_LOSS_TRANSIENT, isPlaying = true)
        assertTrue(d.pause)
        assertTrue(d.rememberForResume)
        assertNotNull(d.message)

        val end = PlaybackPolicy.decide(
            AudioInterrupt.PHONE_CALL_ENDED,
            isPlaying = false,
            interruptedWhilePlaying = true,
        )
        assertTrue(end.resume)
        assertFalse(end.pause)

        // 打断前本来就没在播：通话结束不能自己响起来
        val endNotPlaying = PlaybackPolicy.decide(
            AudioInterrupt.PHONE_CALL_ENDED,
            isPlaying = false,
            interruptedWhilePlaying = false,
        )
        assertFalse(endNotPlaying.resume)
    }

    @Test
    fun `永久失去焦点只暂停 不自动恢复`() {
        val d = PlaybackPolicy.decide(AudioInterrupt.FOCUS_LOSS, isPlaying = true)
        assertTrue(d.pause)
        assertFalse(d.rememberForResume)
        assertFalse(d.resume)
        // 没在播时收到打断事件：不重复动作
        assertFalse(PlaybackPolicy.decide(AudioInterrupt.FOCUS_LOSS, isPlaying = false).pause)
    }

    @Test
    fun `临时降音只降不暂停`() {
        val d = PlaybackPolicy.decide(AudioInterrupt.FOCUS_LOSS_TRANSIENT_CAN_DUCK, isPlaying = true)
        assertTrue(d.duck)
        assertFalse(d.pause)
        assertTrue(PlaybackPolicy.DUCK_VOLUME in 0f..1f)
        assertFalse(PlaybackPolicy.decide(AudioInterrupt.FOCUS_LOSS_TRANSIENT_CAN_DUCK, isPlaying = false).duck)
    }

    @Test
    fun `耳机拔出与设备移除暂停且不恢复 设备接入也不自动播`() {
        val noisy = PlaybackPolicy.decide(AudioInterrupt.BECOMING_NOISY, isPlaying = true)
        assertTrue(noisy.pause)
        assertFalse(noisy.rememberForResume)
        assertNotNull(noisy.message)

        val removed = PlaybackPolicy.decide(AudioInterrupt.OUTPUT_DEVICE_REMOVED, isPlaying = true)
        assertTrue(removed.pause)
        assertFalse(removed.rememberForResume)

        val added = PlaybackPolicy.decide(AudioInterrupt.OUTPUT_DEVICE_ADDED, isPlaying = false)
        assertFalse(added.resume)
        assertFalse(added.pause)
        assertNull(added.message)
    }

    @Test
    fun `只在播放中移除非内置输出设备时才暂停`() {
        val bt = setOf(AudioOutputKind.BLUETOOTH)
        assertTrue(PlaybackPolicy.shouldPauseOnDeviceRemoved(bt, isPlaying = true))
        assertFalse(PlaybackPolicy.shouldPauseOnDeviceRemoved(bt, isPlaying = false))

        // 内置扬声器/听筒的路由切换不暂停
        assertFalse(
            PlaybackPolicy.shouldPauseOnDeviceRemoved(
                setOf(AudioOutputKind.BUILTIN_SPEAKER, AudioOutputKind.BUILTIN_EARPIECE),
                isPlaying = true,
            ),
        )
        // 混合移除：只要包含非内置设备就暂停
        assertTrue(
            PlaybackPolicy.shouldPauseOnDeviceRemoved(
                setOf(AudioOutputKind.BUILTIN_SPEAKER, AudioOutputKind.WIRED),
                isPlaying = true,
            ),
        )
        assertTrue(PlaybackPolicy.shouldPauseOnDeviceRemoved(setOf(AudioOutputKind.USB), isPlaying = true))
    }

    @Test
    fun `划掉任务仅在没在播或空队列时结束服务`() {
        assertFalse(PlaybackPolicy.shouldStopOnTaskRemoved(playWhenReady = true, mediaItemCount = 3))
        assertTrue(PlaybackPolicy.shouldStopOnTaskRemoved(playWhenReady = false, mediaItemCount = 3))
        assertTrue(PlaybackPolicy.shouldStopOnTaskRemoved(playWhenReady = true, mediaItemCount = 0))
    }

    @Test
    fun `耳机按键重复上报在窗口内只接受一次`() {
        val gate = MediaKeyGate(windowMs = 350L)
        assertTrue(gate.shouldAccept(85, 1_000L))
        // 同一次按压的重复上报（120ms 后）被忽略，不会暂停又播放
        assertFalse(gate.shouldAccept(85, 1_120L))
        assertFalse(gate.shouldAccept(85, 1_340L))
        // 超过窗口后重新接受
        assertTrue(gate.shouldAccept(85, 1_360L))
        // 时间倒退（异常时钟）当作同一次重复，别误触发
        assertFalse(gate.shouldAccept(85, 1_300L))
    }

    @Test
    fun `切歌键不去抖 播放与暂停不同键码也不互吞`() {
        val gate = MediaKeyGate()
        // 上一首/下一首可以连按
        assertTrue(gate.shouldAccept(87, 1_000L))
        assertTrue(gate.shouldAccept(87, 1_050L))
        // 播放/暂停切换：不同键码（126/127）不当作重复
        assertTrue(gate.shouldAccept(126, 1_100L))
        assertTrue(gate.shouldAccept(127, 1_150L))
        // 其他任意键码不拦截
        assertTrue(gate.shouldAccept(4, 1_160L))
        assertTrue(gate.shouldAccept(4, 1_170L))
    }
}
