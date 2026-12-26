package com.kiite.player.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.kiite.player.MainActivity
import com.kiite.player.core.AudioFxSettings
import com.kiite.player.data.AppLog
import com.kiite.player.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 后台播放 + 通知栏控制；点通知回到应用。
 *
 * 播放器实例只存在于服务里，**不挂在任何页面或 ViewModel 上**。
 * 睡眠定时器和 A-B 循环都在这里运行，所以退到后台、旋转屏幕、页面销毁都不会让它们失效。
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var countdownJob: Job? = null
    private var abJob: Job? = null

    /** 音效（EQ / 低音 / 环绕 / 响度）：挂在 ExoPlayer 的 audioSessionId 上，只影响输出。 */
    private val audioFx = AudioFxEngine()

    /** 播完这一首就停（按 mediaId 记，队列被改动也不会串位）。 */
    private var stopAtMediaId: String? = null

    /** 睡眠定时规则仲裁（D6）：代际号防止旧倒计时/旧「播完停」收尾覆盖新规则。 */
    private val sleepArbiter = SleepArbiter()
    private var stopAtGeneration: Int = 0

    /** 上次 A-B 跳回的时间，用于 seek 冷却。 */
    private var lastAbSeekAt = 0L

    /** 耳机/蓝牙按键去抖（D4）：同一次按压被重复上报时不重复切换播放/暂停。 */
    private val mediaKeyGate = MediaKeyGate()

    private var audioManager: AudioManager? = null

    /**
     * 音频输出设备变化（D4）：蓝牙断连/耳机拔出/设备移除时若正在播放就暂停一次，不自动恢复；
     * 设备接入/重连只记日志，不擅自继续播放。
     */
    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (addedDevices.isNullOrEmpty()) return
            AppLog.log("音频输出设备接入，不自动恢复播放：" + addedDevices.joinToString { it.type.toString() })
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (removedDevices.isNullOrEmpty()) return
            val kinds = removedDevices.map { kindOf(it.type) }.toSet()
            val playing = exoPlayer?.isPlaying == true
            if (PlaybackPolicy.shouldPauseOnDeviceRemoved(kinds, playing)) {
                runCatching { exoPlayer?.pause() }
                postNotice("音频输出设备已断开，已暂停播放")
                AppLog.log("音频输出设备移除，已暂停：" + kinds.joinToString())
            } else {
                AppLog.log("音频输出设备移除（未播放或仅内置设备），不干预：" + kinds.joinToString())
            }
        }
    }

    private fun kindOf(type: Int): AudioOutputKind = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioOutputKind.BUILTIN_SPEAKER
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> AudioOutputKind.BUILTIN_EARPIECE
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> AudioOutputKind.WIRED
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> AudioOutputKind.BLUETOOTH
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> AudioOutputKind.USB
        else -> AudioOutputKind.OTHER
    }

    override fun onCreate() {
        super.onCreate()
        val attrs = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()
        RemotePlaybackRuntime.ensureConfigured()
        val controlledHttp = ControlledHttpDataSource.Factory("KiitePlayer")
        val upstreamFactory = androidx.media3.datasource.DefaultDataSource.Factory(this, controlledHttp)
        val dataSourceFactory = androidx.media3.datasource.ResolvingDataSource.Factory(upstreamFactory) { dataSpec ->
            val key = com.kiite.player.core.CloudKeys.decodeRemoteUri(dataSpec.uri.toString())
            if (key == null) {
                dataSpec
            } else {
                val resolved = try {
                    RemotePlaybackRuntime.requireResolver().resolveBlocking(key)
                } catch (e: Exception) {
                    throw java.io.IOException(e.message ?: "无法解析远端播放地址", e)
                }
                dataSpec.buildUpon()
                    .setUri(android.net.Uri.parse(resolved.url))
                    .setHttpRequestHeaders(resolved.headers)
                    .build()
            }
        }
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setMediaSourceFactory(
                androidx.media3.exoplayer.source.DefaultMediaSourceFactory(this).setDataSourceFactory(dataSourceFactory),
            )
            .build()
        exoPlayer = player
        player.addListener(playerListener)
        audioFx.attach(player.audioSessionId)

        // 「允许多应用同时播放」：跟随设置实时切换是否申请音频焦点。
        // handleAudioFocus = false 时本播放器不抢焦点，其他应用的声音不会被暂停/压低，两者可同时出声。
        var focusAllowed = true
        scope.launch {
            runCatching {
                SettingsStore(this@PlaybackService).settings
                    .map { !it.multiAppPlayback }
                    .distinctUntilChanged()
                    .collect { allow ->
                        if (allow == focusAllowed) return@collect
                        focusAllowed = allow
                        runCatching { player.setAudioAttributes(attrs, allow) }
                            .onFailure { AppLog.log("切换音频焦点策略失败：" + it.message) }
                    }
            }.onFailure { AppLog.log("监听多应用播放设置失败：" + it.message) }
        }

        // 启动时把上次保存的音效设置装回来（UI 运行中改设置会直接推过来，两路都收敛到一份持久化）
        scope.launch {
            runCatching { SettingsStore(this@PlaybackService).settings.first() }.getOrNull()?.let { s ->
                val fx = AudioFxSettings(
                    enabled = s.eqEnabled,
                    gains = com.kiite.player.core.AudioFx.decodeGains(s.eqGains),
                    bassBoost = s.eqBass,
                    virtualizer = s.eqVirtualizer,
                    loudnessGainMb = s.eqLoudness,
                )
                _audioFx.value = fx
                audioFx.apply(fx)
            }
        }

        // 点击系统播放通知 / 锁屏卡片时回到 MainActivity
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setCallback(object : MediaSession.Callback {
                override fun onMediaButtonEvent(
                    mediaSession: MediaSession,
                    controllerInfo: MediaSession.ControllerInfo,
                    intent: Intent,
                ): Boolean {
                    // 同一次耳机/蓝牙按键被重复上报时吞掉多余的 ACTION_DOWN
                    val event = androidx.core.content.IntentCompat.getParcelableExtra(
                        intent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java,
                    )
                    if (event != null && event.action == KeyEvent.ACTION_DOWN &&
                        !mediaKeyGate.shouldAccept(event.keyCode, SystemClock.elapsedRealtime())
                    ) {
                        AppLog.log("忽略重复的媒体按键：" + event.keyCode)
                        return true
                    }
                    return super.onMediaButtonEvent(mediaSession, controllerInfo, intent)
                }
            })
            .build()

        // 通知副标题后面挂定时说明（没有定时时文案与原来完全一致）
        setMediaNotificationProvider(SleepNotificationProvider(this))

        // 输出设备变化监听（D4）：设备断开时兜底暂停，避免声音突然切到扬声器
        runCatching {
            val am = getSystemService(AudioManager::class.java)
            if (am != null) {
                am.registerAudioDeviceCallback(audioDeviceCallback, null)
                audioManager = am
            }
        }.onFailure { AppLog.log("注册音频设备回调失败：" + it.message) }

        instance = this
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null ||
            PlaybackPolicy.shouldStopOnTaskRemoved(player.playWhenReady, player.mediaItemCount)
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        runCatching { audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback) }
        audioManager = null
        countdownJob?.cancel()
        countdownJob = null
        abJob?.cancel()
        abJob = null
        exoPlayer?.let {
            runCatching { it.volume = 1f }
            it.removeListener(playerListener)
        }
        exoPlayer = null
        // 进程内状态随服务一起消失：不做跨进程恢复。
        // 理由是「渐停到一半」「A-B 循环到哪儿」都没有可恢复的语义。
        _sleep.value = SleepState.IDLE
        _ab.value = AbState.IDLE
        audioFx.release()
        instance = null
        scope.cancel()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    // ---------- 播放器事件 ----------

    private val playerListener = object : Player.Listener {

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            // 输出设备切换等场景会话会换：效果器要跟着迁到新会话，否则静音失效
            audioFx.attach(audioSessionId)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // A-B 是「一首曲目内」的时间区间，换曲目后 A/B 的秒数没有意义，必须清掉。
            // 否则会出现「跳到下一首却还在按上一首的时间段反复横跳」这种诡异行为。
            if (_ab.value.startMs != null) {
                _ab.value = AbState.IDLE
                cancelAbJob()
                postNotice("已切换曲目，A-B 循环已清除")
                AppLog.log("A-B 循环：曲目切换，已清除")
            }
            if (stopAtMediaId != null) {
                if (_sleep.value.mode == SleepStopMode.END_OF_TRACK) {
                    // 「播完本章停」跟着当前曲目走：手动切歌、重新点歌、队列被替换都算换了一章。
                    // 真正的「播完停住」由 pauseAtEndOfMediaItems 完成，走不到这里。
                    stopAtMediaId = mediaItem?.mediaId
                    if (stopAtMediaId == null) {
                        _sleep.value = SleepState.IDLE
                        return
                    }
                }
                syncPauseAtEnd()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            // 只在真正播放时才跑 A-B 轮询，暂停就停掉，别每 50ms 白醒一次
            if (isPlaying) ensureAbJob() else cancelAbJob()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            // 兜底：万一末尾的 playWhenReady 回调没按预期来（不同厂商 ROM 上出现过），
            // 队列放到底时也要把定时状态清掉、音量恢复，不能让下一次播放还是小声。
            if (playbackState == Player.STATE_ENDED && stopAtMediaId != null) {
                finishStopAtItem()
            }
            // D6：停止/放完后把不再使用的音效处理资源释放掉；重新开始播放时再按原设置挂回
            when (playbackState) {
                Player.STATE_IDLE, Player.STATE_ENDED -> audioFx.setPlaybackActive(false)
                Player.STATE_BUFFERING, Player.STATE_READY -> audioFx.setPlaybackActive(true)
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // ExoPlayer 在曲目末尾把我们停住了，说明「播完就停」已经生效
            if (!playWhenReady &&
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM &&
                stopAtMediaId != null
            ) {
                val label = if (_sleep.value.mode == SleepStopMode.END_OF_WORK) "本作品" else "本章"
                finishStopAtItem()
                postNotice("已播完$label，按定时停止")
                AppLog.log("睡眠定时：$label 已播完，已暂停播放")
                return
            }
            // D3：音频焦点被抢占 / 耳机蓝牙断开时记录原因并给用户一句提示；
            // 短暂打断由 ExoPlayer 在焦点恢复后自动继续，永久丢失与拔出设备保持暂停。
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                postNotice("被其他应用或通话抢占，已暂停；短暂打断结束后会自动恢复")
                AppLog.log("播放被音频焦点打断，已暂停")
            } else if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) {
                postNotice("耳机或蓝牙已断开，已暂停播放")
                AppLog.log("耳机/蓝牙断开（becoming noisy），已暂停")
            }
        }
    }

    // ---------- 睡眠定时 ----------

    /**
     * 催 Media3 重建通知。
     *
     * Media3 只在播放器事件（播放/暂停、切歌、进度）发生时重建通知，
     * 倒计时这种「没有任何播放器事件却在变」的状态它不会自己刷新，得每秒催一次。
     * 失败不抛出：通知刷不出来不该影响停止逻辑本身。
     */
    private fun refreshNotification() {
        val session = mediaSession ?: return
        runCatching { onUpdateNotification(session, false) }
            .onFailure { AppLog.log("刷新播放通知失败：" + it.message) }
    }

    /** 让 ExoPlayer 在目标曲目末尾自己停住，避免「下一首开头漏出半秒」的经典问题。 */
    private fun syncPauseAtEnd() {
        val player = exoPlayer ?: return
        val shouldPause = stopAtMediaId != null && player.currentMediaItem?.mediaId == stopAtMediaId
        if (player.pauseAtEndOfMediaItems != shouldPause) {
            player.pauseAtEndOfMediaItems = shouldPause
        }
    }

    private fun finishStopAtItem() {
        // 已被新的定时规则取代：只清掉旧的 stopAt 目标，不能动音量/睡眠状态（D6）
        if (!sleepArbiter.finish(stopAtGeneration)) {
            stopAtMediaId = null
            return
        }
        stopAtMediaId = null
        exoPlayer?.let {
            it.pauseAtEndOfMediaItems = false
            runCatching { it.volume = 1f }
        }
        _sleep.value = SleepState.IDLE
        refreshNotification()
    }

    private fun armDuration(totalMs: Long, fadeMs: Long) {
        cancelCountdown()
        stopAtMediaId = null
        exoPlayer?.let {
            it.pauseAtEndOfMediaItems = false
            runCatching { it.volume = 1f }
        }
        val player = exoPlayer ?: return
        val generation = sleepArbiter.armDuration(totalMs, fadeMs)
        _sleep.value = SleepState(
            mode = SleepStopMode.DURATION,
            remainingMs = totalMs,
            totalMs = totalMs,
            fadeMs = fadeMs,
        )
        refreshNotification()
        countdownJob = scope.launch {
            var remaining = totalMs
            // 通知正文只显示到秒：同一秒内不重复重建，省得每秒做好几次通知布局
            var lastNotifiedSecond = -1L
            while (remaining > 0L) {
                // D6：渐停区用更细的 tick（50ms），音量台阶更小、渐弱更平顺
                val tick = SleepMath.tickIntervalMs(remaining, fadeMs)
                delay(tick)
                val step = SleepMath.step(remaining, tick, fadeMs)
                remaining = step.remainingMs
                // 期间规则被替换/清除：旧协程安静退出，别改动新规则的状态与音量
                if (sleepArbiter.current.generation != generation) return@launch
                // 暂停期间不压低音量（否则用户中途恢复播放会先听到一小段极小声）
                if (player.isPlaying) {
                    runCatching { player.volume = step.volume }
                } else if (player.volume != 1f) {
                    runCatching { player.volume = 1f }
                }
                _sleep.value = SleepState(
                    mode = SleepStopMode.DURATION,
                    remainingMs = remaining,
                    totalMs = totalMs,
                    fadeMs = fadeMs,
                )
                val second = (remaining + 999L) / 1_000L
                if (second != lastNotifiedSecond) {
                    lastNotifiedSecond = second
                    refreshNotification()
                }
                if (step.done) break
            }
            // 只有当前规则还是这一代时才允许收尾；否则说明用户已经设了新的定时
            if (!sleepArbiter.finish(generation)) return@launch
            // 先把音量收到 0 再暂停，避免在非零音量上硬停产生「啪」声；暂停后再恢复满音量
            runCatching { player.volume = 0f }
            runCatching { player.pause() }
            runCatching { player.volume = 1f }
            _sleep.value = SleepState.IDLE
            // 定时结束后把「· 定时 0:00」从通知里摘掉
            refreshNotification()
            val hint = if (fadeMs > 0L) "定时结束，已渐停并暂停" else "定时结束，已暂停播放"
            postNotice(hint)
            AppLog.log(hint)
        }
    }

    private fun armStopAtItem(mediaId: String?, mode: SleepStopMode): Boolean {
        cancelCountdown()
        val player = exoPlayer ?: return false
        val target = mediaId ?: player.currentMediaItem?.mediaId ?: return false
        // 「播完就停」和 A-B 循环互斥：A-B 会一直往回跳，那个「播完」永远等不到。
        // 与其让用户以为设了两件事，不如只留他要的那件。
        if (_ab.value.active) {
            _ab.value = _ab.value.copy(enabled = false)
            cancelAbJob()
            postNotice("「播完就停」与 A-B 循环冲突，已暂停 A-B")
            AppLog.log("A-B 循环因设置播完停止而暂停")
        }
        stopAtGeneration = sleepArbiter.armStopAtItem(mode)
        stopAtMediaId = target
        _sleep.value = SleepState(mode = mode)
        syncPauseAtEnd()
        refreshNotification()
        AppLog.log(
            "睡眠定时：播完" +
                (if (mode == SleepStopMode.END_OF_WORK) "本作品" else "本章") +
                "后停止，目标=" + target.substringAfterLast('/'),
        )
        return true
    }

    private fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        exoPlayer?.let { runCatching { it.volume = 1f } }
    }

    private fun clearSleep() {
        cancelCountdown()
        sleepArbiter.clear()
        stopAtMediaId = null
        exoPlayer?.pauseAtEndOfMediaItems = false
        _sleep.value = SleepState.IDLE
        refreshNotification()
    }

    // ---------- A-B 区间循环 ----------

    private fun ensureAbJob() {
        if (abJob?.isActive == true) return
        if (!_ab.value.active) return
        // 暂停时不挂轮询，等 onIsPlayingChanged 再来叫醒
        if (exoPlayer?.isPlaying != true) return
        abJob = scope.launch {
            while (isActive) {
                delay(AbLoopMath.POLL_MS)
                val player = exoPlayer ?: break
                val range = _ab.value.range ?: break
                if (!_ab.value.active || !player.isPlaying) continue
                val now = SystemClock.elapsedRealtime()
                // 播放器的位置回报有延迟，刚 seek 完可能还报旧位置，会触发第二轮 seek
                if (now - lastAbSeekAt < AbLoopMath.SEEK_COOLDOWN_MS) continue
                if (AbLoopMath.shouldJumpBack(player.currentPosition, range)) {
                    lastAbSeekAt = now
                    runCatching { player.seekTo(range.startMs) }
                }
            }
            abJob = null
        }
    }

    private fun cancelAbJob() {
        abJob?.cancel()
        abJob = null
    }

    private fun syncAbJob() {
        if (_ab.value.active) ensureAbJob() else cancelAbJob()
    }

    /** A-B 与睡眠定时的互斥处理：循环开始就别再等「播完」了。 */
    private fun dropConflictingSleep() {
        val mode = _sleep.value.mode
        if (mode == SleepStopMode.END_OF_TRACK || mode == SleepStopMode.END_OF_WORK) {
            clearSleep()
            postNotice("已取消「播完就停」定时，改为 A-B 循环")
            AppLog.log("睡眠定时因 A-B 循环被取消")
        }
    }

    private fun abSetStart(): Boolean {
        val player = exoPlayer ?: return false
        _ab.value = AbLoopMath.setStart(_ab.value, player.currentPosition, player.duration)
        syncAbJob()
        return true
    }

    private fun abSetEnd(): Boolean {
        val player = exoPlayer ?: return false
        val next = AbLoopMath.setEnd(_ab.value, player.currentPosition, player.duration)
        if (next == null) {
            postNotice(
                if (_ab.value.startMs == null) "请先设 A 点"
                else "B 点要在 A 点之后（至少间隔 ${AbLoopMath.MIN_GAP_MS / 1000.0} 秒）",
            )
            return false
        }
        _ab.value = next
        dropConflictingSleep()
        syncAbJob()
        return true
    }

    private fun abNudgeStart(deltaMs: Long) {
        _ab.value = AbLoopMath.nudgeStart(_ab.value, deltaMs)
    }

    private fun abNudgeEnd(deltaMs: Long) {
        val duration = exoPlayer?.duration ?: 0L
        _ab.value = AbLoopMath.nudgeEnd(_ab.value, deltaMs, duration)
    }

    private fun abToggle(): Boolean {
        val state = _ab.value
        if (!state.complete) return false
        val next = state.copy(enabled = !state.enabled)
        _ab.value = next
        if (next.enabled) dropConflictingSleep()
        syncAbJob()
        return true
    }

    private fun abClear() {
        _ab.value = AbState.IDLE
        cancelAbJob()
    }

    private fun postNotice(text: String) {
        notice = text
    }

    companion object {
        private const val TICK_MS = 200L

        @Volatile
        private var instance: PlaybackService? = null

        private val _sleep = MutableStateFlow(SleepState.IDLE)

        /** 定时状态。服务没起来时是 [SleepState.IDLE]。 */
        val sleepState: StateFlow<SleepState> = _sleep.asStateFlow()

        private val _ab = MutableStateFlow(AbState.IDLE)

        /** A-B 循环状态。 */
        val abState: StateFlow<AbState> = _ab.asStateFlow()

        private val _audioFx = MutableStateFlow(AudioFxSettings.DEFAULT)

        /** 当前音效设置（服务未启动时也保留最后一份，UI 以自己的持久化状态为准）。 */
        val audioFxState: StateFlow<AudioFxSettings> = _audioFx.asStateFlow()

        /**
         * 应用一份音效设置（UI → 服务）。
         * @return false 表示播放服务尚未启动；设置已记录，服务起来后会从持久化里装回来。
         */
        fun applyAudioFx(settings: AudioFxSettings): Boolean {
            _audioFx.value = settings
            val service = instance ?: return false
            service.audioFx.apply(settings)
            return true
        }

        /** 播放服务要告诉用户的一句话（定时到点、循环被清掉等），界面取走后清空。 */
        @Volatile
        private var notice: String? = null

        fun consumeNotice(): String? {
            val text = notice ?: return null
            notice = null
            return text
        }

        /**
         * 按分钟倒计时停止。
         * @param fadeMs 结束前的渐停时长，0 表示硬停。
         * @return false 表示播放服务尚未启动（此时设置定时没有意义）。
         */
        fun armDuration(totalMs: Long, fadeMs: Long): Boolean {
            val service = instance ?: return false
            if (totalMs <= 0L) {
                service.clearSleep()
                return true
            }
            service.armDuration(totalMs, fadeMs)
            return true
        }

        /**
         * 播完指定曲目后停止。
         * @param mediaId 目标曲目路径；null 时取当前曲目。
         */
        fun armStopAtItem(mediaId: String?, mode: SleepStopMode): Boolean {
            if (mode != SleepStopMode.END_OF_TRACK && mode != SleepStopMode.END_OF_WORK) return false
            val service = instance ?: return false
            return service.armStopAtItem(mediaId, mode)
        }

        /** 取消定时，并把音量恢复正常。 */
        fun clear(): Boolean {
            val service = instance ?: return false
            service.clearSleep()
            return true
        }

        /**
         * 队列变化后刷新「播完本作品停」的目标曲目。
         * 例如用户在中途删掉了队列里最后几首，作品边界会变。
         */
        fun retargetStopAtItem(mediaId: String?) {
            val service = instance ?: return
            if (_sleep.value.mode != SleepStopMode.END_OF_WORK) return
            service.stopAtMediaId = mediaId
            service.syncPauseAtEnd()
        }

        // ---------- A-B 循环命令 ----------

        /** 把 A 点设到当前位置。 */
        fun abSetStart(): Boolean = instance?.abSetStart() ?: false

        /** 把 B 点设到当前位置；B 不合法时会写一条提示。 */
        fun abSetEnd(): Boolean = instance?.abSetEnd() ?: false

        fun abNudgeStart(deltaMs: Long): Boolean {
            val service = instance ?: return false
            service.abNudgeStart(deltaMs)
            return true
        }

        fun abNudgeEnd(deltaMs: Long): Boolean {
            val service = instance ?: return false
            service.abNudgeEnd(deltaMs)
            return true
        }

        /** 在「循环中 / 已暂停」之间切换。 */
        fun abToggle(): Boolean = instance?.abToggle() ?: false

        fun abClear(): Boolean {
            val service = instance ?: return false
            service.abClear()
            return true
        }

        /** 播放服务是否已就绪。界面用它决定「定时」按钮是否可点。 */
        fun isReady(): Boolean = instance != null
    }
}
