package com.kiite.player.playback

/**
 * 播放服务对外部事件的策略（D3 / D4）：全部是纯逻辑，方便 JVM 单测；
 * 真正的音频焦点/设备断开处理由 ExoPlayer（`handleAudioFocus` / `handleAudioBecomingNoisy`）
 * 与 [PlaybackService] 里的设备回调共同执行。
 *
 * 既定策略（验收口径）：
 *  - 短暂打断（来电/导航播报/其他应用临时抢占）：暂停，打断结束后若之前确实在播则恢复；
 *  - 永久失去焦点 / 拔出耳机 / 蓝牙断开 / 输出设备移除：暂停，**不自动恢复**，等用户点播放；
 *  - 输出设备接入/重连：不自动恢复（避免在用户预期之外突然出声）；
 *  - 所有事件只产生一次暂停/降音，不会造成重复播放。
 */
enum class AudioOutputKind {
    BUILTIN_SPEAKER,
    BUILTIN_EARPIECE,
    WIRED,
    BLUETOOTH,
    USB,
    OTHER,
}

enum class AudioInterrupt {
    /** 永久失去音频焦点（其他应用开始长期播放、通话占满）。 */
    FOCUS_LOSS,
    /** 短暂失去焦点（来电、语音助手等），结束后可恢复。 */
    FOCUS_LOSS_TRANSIENT,
    /** 临时降音（导航播报等），不暂停。 */
    FOCUS_LOSS_TRANSIENT_CAN_DUCK,
    /** 耳机拔出 / 蓝牙断开（AUDIO_BECOMING_NOISY）。 */
    BECOMING_NOISY,
    PHONE_CALL_STARTED,
    PHONE_CALL_ENDED,
    OUTPUT_DEVICE_REMOVED,
    OUTPUT_DEVICE_ADDED,
}

data class InterruptDecision(
    val pause: Boolean = false,
    val duck: Boolean = false,
    val resume: Boolean = false,
    /** 记住「打断前在播」，供短暂打断结束时决定是否恢复。 */
    val rememberForResume: Boolean = false,
    val message: String? = null,
)

object PlaybackPolicy {

    /** 降音时的目标音量（0..1）。 */
    const val DUCK_VOLUME = 0.2f

    fun decide(
        event: AudioInterrupt,
        isPlaying: Boolean,
        interruptedWhilePlaying: Boolean = false,
    ): InterruptDecision = when (event) {
        AudioInterrupt.FOCUS_LOSS -> if (isPlaying) {
            InterruptDecision(pause = true, message = "音频焦点被其他应用占用，已暂停")
        } else {
            InterruptDecision()
        }
        AudioInterrupt.FOCUS_LOSS_TRANSIENT,
        AudioInterrupt.PHONE_CALL_STARTED,
        -> if (isPlaying) {
            InterruptDecision(
                pause = true,
                rememberForResume = true,
                message = "被通话或其他应用短暂打断，已暂停；结束后会自动恢复",
            )
        } else {
            InterruptDecision()
        }
        AudioInterrupt.FOCUS_LOSS_TRANSIENT_CAN_DUCK -> if (isPlaying) {
            InterruptDecision(duck = true)
        } else {
            InterruptDecision()
        }
        AudioInterrupt.BECOMING_NOISY -> if (isPlaying) {
            InterruptDecision(pause = true, message = "耳机或蓝牙已断开，已暂停播放")
        } else {
            InterruptDecision()
        }
        AudioInterrupt.PHONE_CALL_ENDED -> if (interruptedWhilePlaying) {
            InterruptDecision(resume = true)
        } else {
            InterruptDecision()
        }
        AudioInterrupt.OUTPUT_DEVICE_REMOVED -> if (isPlaying) {
            InterruptDecision(pause = true, message = "音频输出设备已断开，已暂停播放")
        } else {
            InterruptDecision()
        }
        // 设备接入/重连不自动恢复，等用户自己点播放
        AudioInterrupt.OUTPUT_DEVICE_ADDED -> InterruptDecision()
    }

    /**
     * 输出设备被移除时是否需要暂停：只在正在播放、且移除的不是内置扬声器/听筒时暂停。
     * （内置设备切换由系统处理，不该因为路由变化打断听感。）
     */
    fun shouldPauseOnDeviceRemoved(
        removed: Set<AudioOutputKind>,
        isPlaying: Boolean,
    ): Boolean = isPlaying && removed.any {
        it != AudioOutputKind.BUILTIN_SPEAKER && it != AudioOutputKind.BUILTIN_EARPIECE
    }

    /** 从最近任务划掉应用时是否结束服务：没在播或队列为空才停，否则继续后台播放。 */
    fun shouldStopOnTaskRemoved(playWhenReady: Boolean, mediaItemCount: Int): Boolean =
        !playWhenReady || mediaItemCount == 0
}

/**
 * 媒体按键去抖（D4）：同一次耳机/蓝牙按键常被系统与蓝牙栈重复上报两次，
 * 不去抖会出现「按一下暂停又立刻播放」的重复触发。只对播放/暂停类按键在窗口内去重；
 * 上一首/下一首/快进快退不参与去抖（快按两下切两首是正常操作）。
 */
class MediaKeyGate(private val windowMs: Long = WINDOW_MS) {

    private var lastCode: Int = -1
    private var lastAtMs: Long = Long.MIN_VALUE

    fun shouldAccept(keyCode: Int, nowMs: Long): Boolean {
        if (keyCode !in TOGGLE_KEYS) return true
        val dt = nowMs - lastAtMs
        // 时间倒退（时钟异常）也当作同一次重复，宁可少切一次也不重复触发
        if (keyCode == lastCode && dt < windowMs) return false
        lastCode = keyCode
        lastAtMs = nowMs
        return true
    }

    companion object {
        /** 去抖窗口：蓝牙按键重复上报通常在几十到两百毫秒内。 */
        const val WINDOW_MS = 350L

        /** KEYCODE_MEDIA_PLAY_PAUSE / PLAY / PAUSE / HEADSET_HOOK。 */
        val TOGGLE_KEYS = setOf(85, 126, 127, 79)
    }
}
