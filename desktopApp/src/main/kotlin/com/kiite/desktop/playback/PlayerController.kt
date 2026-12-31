package com.kiite.desktop.playback

import com.kiite.desktop.data.Database
import com.kiite.desktop.data.SettingsStore
import com.kiite.desktop.data.TrackSummary
import com.kiite.player.playback.AbLoopMath
import com.kiite.player.playback.AbState
import com.kiite.player.playback.MediaKeyGate
import com.kiite.player.playback.SleepArbiter
import com.kiite.player.playback.SleepMath
import com.kiite.player.playback.SleepState
import com.kiite.player.playback.SleepStopMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/** 播放页对外快照：仅 ID、相对路径与播放状态，绝不含绝对路径。 */
data class PlayerSnapshot(
    val currentTrackId: String? = null,
    val currentInstanceId: String? = null,
    val currentRelPath: String? = null,
    val title: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val rate: Float = 1.0f,
    val volume: Int = 80,
    val playMode: QueuePlayMode = QueuePlayMode.SEQUENCE,
    val queueTrackIds: List<String> = emptyList(),
    val queueIndex: Int = -1,
    val abState: AbState = AbState.IDLE,
    val sleepState: SleepState = SleepState.IDLE,
    val currentAudioOutputId: String? = null,
    val audioOutputs: List<AudioOutputDevice> = emptyList(),
    val message: String? = null,
)

/**
 * 播放器业务编排：把 libvlc 引擎、队列、A-B 循环、睡眠渐停、续播进度/历史/收听统计、备用格式切换串联起来。
 * `tick(elapsedMs)` 由后台守护线程周期驱动，也可在单测中直接步进，避免真实等待。
 */
class PlayerController(
    private val engine: PlaybackEngine,
    private val db: Database,
    private val settings: SettingsStore,
    private val trackLookup: (String) -> TrackSummary?,
    private val trackAbsPath: (String) -> String?,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val autoTick: Boolean = true,
    private val altAbsPath: (instanceId: String, relPath: String) -> String? = { _, _ -> null },
) {
    private val lock = Any()
    private val queue = QueueController()
    private val sleepArbiter = SleepArbiter()
    private var sleepGeneration: Int = 0
    private val mediaKeyGate = MediaKeyGate()

    private var abState: AbState = AbState.IDLE
    private var sleepState: SleepState = SleepState.IDLE
    private var userVolume: Int = settings.current.volume.coerceIn(0, 100)
    private var rate: Float = settings.current.playbackSpeed.coerceIn(0.25f, 4.0f)
    private var currentAudioOutputId: String? = null
    private var cachedOutputs: List<AudioOutputDevice> = emptyList()
    private var lastAbSeekMs: Long = 0L
    private var lastProgressSaveMs: Long = 0L
    private var activeRelOverride: String? = null
    private var handledEndForTrack: String? = null
    private var message: String? = null

    private val tickerRunning = AtomicBoolean(false)
    private var tickerThread: Thread? = null

    init {
        queue.mode = QueuePlayMode.fromPersisted(settings.current.queuePlayMode)
        engine.setVolume(userVolume)
    }

    val currentTrackId: String? get() = synchronized(lock) { queue.currentTrackId }

    fun snapshot(): PlayerSnapshot = synchronized(lock) {
        val tid = queue.currentTrackId
        val t = tid?.let(trackLookup)
        val pos = runCatching { engine.positionMs }.getOrDefault(0L)
        val dur = runCatching { engine.durationMs }.getOrDefault(0L).takeIf { it > 0L } ?: t?.durationMs ?: 0L
        PlayerSnapshot(
            currentTrackId = tid,
            currentInstanceId = t?.instanceId,
            currentRelPath = activeRelOverride ?: t?.relPath,
            title = t?.name ?: "",
            isPlaying = engine.state == EngineState.PLAYING,
            positionMs = pos,
            durationMs = dur,
            rate = rate,
            volume = userVolume,
            playMode = queue.mode,
            queueTrackIds = queue.items,
            queueIndex = queue.currentIndex,
            abState = abState,
            sleepState = sleepState,
            currentAudioOutputId = currentAudioOutputId,
            audioOutputs = cachedOutputs,
            message = message,
        )
    }

    fun isInstancePlaying(instanceId: String): Boolean = synchronized(lock) {
        val tid = queue.currentTrackId ?: return@synchronized false
        engine.state == EngineState.PLAYING && trackLookup(tid)?.instanceId == instanceId
    }

    fun playQueue(trackIds: List<String>, startIndex: Int = 0, resumePositionMs: Long? = null): Result<Unit> = synchronized(lock) {
        val first = queue.setQueue(trackIds, startIndex) ?: return Result.failure(IllegalArgumentException("队列为空"))
        handledEndForTrack = null
        val pos = resumePositionMs ?: savedResumePosition(first)
        openAndPlay(first, pos).also {
            if (it.isSuccess) startTickerIfNeeded()
        }
    }

    fun appendToQueue(trackIds: List<String>) = synchronized(lock) { queue.append(trackIds) }

    private fun openAndPlay(trackId: String, startPositionMs: Long, relOverride: String? = null): Result<Unit> {
        val t = trackLookup(trackId) ?: return Result.failure(IllegalArgumentException("曲目不在索引中：$trackId"))
        val abs = if (relOverride != null) altAbsPath(t.instanceId, relOverride)
            else trackAbsPath(trackId)
        activeRelOverride = relOverride
        if (abs == null) return Result.failure(IllegalStateException("曲目缺少本机路径映射，请检查曲库根是否在线"))
        if (t.missing && relOverride == null) return Result.failure(IllegalStateException("曲目文件已失效，请先在曲库中重定位"))
        val openRes = engine.open(abs, startPositionMs, rate)
        if (openRes.isFailure) {
            message = openRes.exceptionOrNull()?.message ?: "打开媒体失败"
            return openRes
        }
        engine.setVolume(userVolume)
        val playRes = engine.play()
        if (playRes.isSuccess) {
            handledEndForTrack = null
            recordHistoryStart(trackId, startPositionMs, t.durationMs ?: 0L)
            lastProgressSaveMs = clockMs()
            message = null
        } else {
            message = playRes.exceptionOrNull()?.message
        }
        return playRes
    }

    fun togglePlayPause(): Unit = synchronized(lock) {
        if (engine.state == EngineState.PLAYING) {
            pauseInternal()
        } else {
            val tid = queue.currentTrackId ?: return
            val pos = engine.positionMs
            openAndPlay(tid, if (pos > 0L) pos else savedResumePosition(tid))
            startTickerIfNeeded()
        }
    }

    fun pause(): Unit = synchronized(lock) { pauseInternal() }

    private fun pauseInternal() {
        persistProgressNow()
        engine.pause()
    }

    fun stop(): Unit = synchronized(lock) {
        persistProgressNow()
        engine.stop()
        abState = AbState.IDLE
    }

    fun next(): Unit = synchronized(lock) {
        val nextId = queue.nextManual() ?: run { pauseInternal(); return }
        abState = AbState.IDLE
        openAndPlay(nextId, 0L)
        startTickerIfNeeded()
    }

    fun previous(): Unit = synchronized(lock) {
        val prevId = queue.previousManual() ?: return
        abState = AbState.IDLE
        openAndPlay(prevId, 0L)
        startTickerIfNeeded()
    }

    fun seekTo(positionMs: Long): Unit = synchronized(lock) {
        val dur = engine.durationMs.takeIf { it > 0L } ?: trackLookup(queue.currentTrackId ?: "")?.durationMs ?: Long.MAX_VALUE / 2
        engine.seekTo(positionMs.coerceIn(0L, dur.coerceAtLeast(0L)))
        handledEndForTrack = null
    }

    fun seekRelative(deltaMs: Long): Unit = synchronized(lock) {
        seekTo(engine.positionMs + deltaMs)
    }

    fun setRate(newRate: Float): Unit = synchronized(lock) {
        rate = newRate.coerceIn(0.25f, 4.0f)
        engine.setRate(rate)
        settings.update { it.copy(playbackSpeed = rate) }
    }

    fun setVolume(newVolume: Int): Unit = synchronized(lock) {
        userVolume = newVolume.coerceIn(0, 100)
        val effective = if (sleepState.active && sleepState.mode == SleepStopMode.DURATION) {
            (userVolume * SleepMath.volumeAt(sleepState.remainingMs, sleepState.fadeMs)).roundToInt()
        } else userVolume
        engine.setVolume(effective)
        settings.update { it.copy(volume = userVolume) }
    }

    fun setPlayMode(mode: QueuePlayMode): Unit = synchronized(lock) {
        queue.mode = mode
        settings.update { it.copy(queuePlayMode = mode.persisted) }
    }

    fun setQueueSnapshot(snap: QueueSnapshot) = synchronized(lock) {
        queue.restore(snap)
    }

    fun snapshotQueue(): QueueSnapshot = synchronized(lock) { queue.snapshot() }

    fun removeFromQueue(index: Int): QueueSnapshot? = synchronized(lock) {
        val before = queue.removeAt(index) ?: return null
        if (queue.items.isEmpty()) {
            engine.stop()
        } else if (before.currentIndex != queue.currentIndex || before.currentTrackId != queue.currentTrackId) {
            queue.currentTrackId?.let { openAndPlay(it, 0L) }
        }
        before
    }

    fun moveInQueue(fromIndex: Int, toIndex: Int): QueueSnapshot? = synchronized(lock) { queue.move(fromIndex, toIndex) }

    fun skipToTrackInQueue(trackId: String): Result<Unit> = synchronized(lock) {
        val ok = queue.skipTo(trackId) != null
        if (!ok) return Result.failure(IllegalArgumentException("曲目不在队列中"))
        abState = AbState.IDLE
        val pos = savedResumePosition(trackId)
        openAndPlay(trackId, pos).also { if (it.isSuccess) startTickerIfNeeded() }
    }

    // ── 备用格式切换 ──────────────────────────────────────────────────────────

    fun switchAlternativeFormat(altRelPath: String): Result<Unit> = synchronized(lock) {
        val current = queue.currentTrackId?.let(trackLookup) ?: return Result.failure(IllegalStateException("当前没有播放曲目"))
        val cleanRel = try { com.kiite.desktop.platform.WinPath.validateRelPath(altRelPath) } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("备用格式相对路径不合法"))
        }
        val row = db.queryFirstOrNull("SELECT track_id FROM tracks WHERE instance_id=? AND LOWER(rel_path)=LOWER(?) LIMIT 1", current.instanceId, cleanRel)
        // 若该格式已作为独立曲目在 tracks 中，则直接切到其 TrackId；否则作为当前曲目的备选路径播放，保留队列位置与 TrackId
        if (row != null) {
            val altTrackId = row.str("track_id")
            val pos = engine.positionMs
            val replacedItems = queue.items.mapIndexed { idx, id -> if (idx == queue.currentIndex) altTrackId else id }.distinct()
            queue.setQueue(replacedItems, replacedItems.indexOf(altTrackId).coerceAtLeast(0))
            handledEndForTrack = null
            return openAndPlay(altTrackId, pos)
        }
        val pos = engine.positionMs
        handledEndForTrack = null
        return openAndPlay(current.trackId, pos, relOverride = cleanRel)
    }

    // ── A-B 循环（使用 shared:core 的 AbLoopMath） ────────────────────────────────

    fun abSetPoint(): Result<String> = synchronized(lock) {
        val pos = engine.positionMs
        val dur = engine.durationMs.takeIf { it > 0L } ?: trackLookup(queue.currentTrackId ?: "")?.durationMs ?: 0L
        if (abState.startMs == null || !abState.waitingForEnd) {
            abState = AbLoopMath.setStart(abState, pos, dur)
            return Result.success(if (abState.waitingForEnd) "已设 A 点，请设置 B 点" else "已重设 A 点")
        }
        val next = AbLoopMath.setEnd(abState, pos, dur)
            ?: return Result.failure(IllegalArgumentException("B 点需位于 A 点之后至少 ${AbLoopMath.MIN_GAP_MS / 1000f} 秒"))
        abState = next
        return Result.success("A-B 区间循环已开启")
    }

    fun abToggleEnabled(): Unit = synchronized(lock) {
        if (abState.complete) abState = abState.copy(enabled = !abState.enabled)
    }

    fun abClear(): Unit = synchronized(lock) { abState = AbState.IDLE }

    fun abNudge(start: Boolean, deltaMs: Long): Unit = synchronized(lock) {
        val dur = engine.durationMs
        abState = if (start) AbLoopMath.nudgeStart(abState, deltaMs) else AbLoopMath.nudgeEnd(abState, deltaMs, dur)
    }

    // ── 睡眠定时（使用 shared:core 的 SleepMath / SleepArbiter） ───────────────────

    fun sleepSetMinutes(minutes: Int, fadeMs: Long = 10_000L): Result<Unit> = synchronized(lock) {
        require(minutes in SleepMath.CUSTOM_MIN_MINUTES..SleepMath.CUSTOM_MAX_MINUTES) { "定时分钟数需在 1~1440 之间" }
        val total = minutes * 60_000L
        sleepGeneration = sleepArbiter.armDuration(total, fadeMs.coerceIn(0L, total))
        sleepState = SleepState(SleepStopMode.DURATION, total, total, fadeMs.coerceIn(0L, total))
        engine.setVolume(userVolume)
        Result.success(Unit)
    }

    fun sleepEndOfTrack(): Unit = synchronized(lock) {
        sleepGeneration = sleepArbiter.armStopAtItem(SleepStopMode.END_OF_TRACK)
        sleepState = SleepState(SleepStopMode.END_OF_TRACK)
    }

    fun sleepEndOfWork(): Unit = synchronized(lock) {
        sleepGeneration = sleepArbiter.armStopAtItem(SleepStopMode.END_OF_WORK)
        sleepState = SleepState(SleepStopMode.END_OF_WORK)
    }

    fun sleepClear(): Unit = synchronized(lock) {
        sleepArbiter.clear()
        sleepState = SleepState.IDLE
        engine.setVolume(userVolume)
    }

    // ── 音频输出设备 ──────────────────────────────────────────────────────────

    fun refreshAudioOutputs() = synchronized(lock) { cachedOutputs = engine.listAudioOutputs() }

    fun selectAudioOutput(device: AudioOutputDevice?) = synchronized(lock) {
        engine.selectAudioOutput(device)
        currentAudioOutputId = device?.id
    }

    // ── 全局媒体键（带 MediaKeyGate 去抖） ────────────────────────────────────────

    fun onMediaKey(keyCode: Int, action: () -> Unit) {
        if (mediaKeyGate.shouldAccept(keyCode, clockMs())) action()
    }

    // ── 周期推进（测试可直接调用） ────────────────────────────────────────────────

    fun tick(elapsedMs: Long): Unit = synchronized(lock) {
        if (elapsedMs <= 0L) return
        val now = clockMs()
        val tid = queue.currentTrackId

        // 1. 睡眠倒计时（含渐停）
        if (sleepState.mode == SleepStopMode.DURATION) {
            val step = SleepMath.step(sleepState.remainingMs, elapsedMs, sleepState.fadeMs)
            sleepState = sleepState.copy(remainingMs = step.remainingMs)
            val targetVol = (userVolume * step.volume).roundToInt()
            engine.setVolume(targetVol)
            if (step.done) {
                if (sleepArbiter.finish(sleepGeneration)) {
                    pauseInternal()
                    sleepState = SleepState.IDLE
                    engine.setVolume(userVolume)
                    message = "睡眠定时结束，已停止播放并恢复音量"
                }
                return
            }
        }

        // 2. 播放状态与 A-B 循环、收听时长与进度落库
        val playing = engine.state == EngineState.PLAYING
        if (playing) {
            val pos = engine.positionMs
            val dur = engine.durationMs.takeIf { it > 0L } ?: trackLookup(tid ?: "")?.durationMs ?: 0L
            val range = if (abState.active) abState.range else null
            if (range != null && AbLoopMath.shouldJumpBack(pos, range) && now - lastAbSeekMs >= AbLoopMath.SEEK_COOLDOWN_MS) {
                engine.seekTo(range.startMs)
                lastAbSeekMs = now
            } else if (tid != null) {
                // 收听时长累计（按自然日与小时桶）
                accountListening(elapsedMs, now)
                if (now - lastProgressSaveMs >= 5_000L) {
                    persistProgressInternal(tid, pos, dur, now)
                    lastProgressSaveMs = now
                }
            }
        } else {
            // 暂停/停止时恢复用户设定音量（非渐停态）
            if (!sleepState.fading) engine.setVolume(userVolume)
        }

        // 3. 播放结束处理
        val ended = engine.state == EngineState.ENDED
        if (ended && tid != null && handledEndForTrack != tid) {
            handledEndForTrack = tid
            persistProgressInternal(tid, engine.durationMs.coerceAtLeast(engine.positionMs), engine.durationMs, now, finished = true)
            val durMs = engine.durationMs
            markFinishedInHistory(tid, durMs)

            val mode = sleepArbiter.current.mode
            if (mode == SleepStopMode.END_OF_TRACK || (mode == SleepStopMode.END_OF_WORK && isLastOfWorkInQueue(tid))) {
                if (sleepArbiter.finish(sleepGeneration)) {
                    engine.pause()
                    sleepState = SleepState.IDLE
                    engine.setVolume(userVolume)
                    abState = AbState.IDLE
                    message = if (mode == SleepStopMode.END_OF_TRACK) "本章播放完成，已停止" else "本作品播放完成，已停止"
                    return
                }
            }
            val nextId = queue.advanceOnEnded()
            if (nextId != null) {
                abState = AbState.IDLE
                val resume = if (queue.mode == QueuePlayMode.REPEAT_ONE) 0L else savedResumePosition(nextId)
                openAndPlay(nextId, if (queue.mode == QueuePlayMode.REPEAT_ONE) 0L else resume)
            } else {
                engine.pause()
                message = "列表播放完毕"
            }
        }
    }

    private fun isLastOfWorkInQueue(trackId: String): Boolean {
        val inst = trackLookup(trackId)?.instanceId ?: return true
        val idx = queue.currentIndex
        return queue.items.subList(idx + 1, queue.items.size).none { trackLookup(it)?.instanceId == inst }
    }

    // ── 持久化：progress / history / listening_daily / listening_hourly ─────────

    private fun savedResumePosition(trackId: String): Long {
        val p = db.queryFirstOrNull("SELECT position_ms, duration_ms FROM progress WHERE track_id=?", trackId) ?: return 0L
        val pos = p.long("position_ms")
        val dur = p.long("duration_ms")
        if (pos < 3_000L) return 0L
        if (dur > 0L && dur - pos < 15_000L) return 0L // 快播完的不续播，从头听
        return pos
    }

    private fun persistProgressNow() {
        val tid = queue.currentTrackId ?: return
        val dur = engine.durationMs.takeIf { it > 0L } ?: trackLookup(tid)?.durationMs ?: 0L
        persistProgressInternal(tid, engine.positionMs, dur, clockMs(), finished = false)
    }

    private fun persistProgressInternal(trackId: String, positionMs: Long, durationMs: Long, nowMs: Long, finished: Boolean = false) {
        val dur = durationMs.coerceAtLeast(0L)
        val pos = if (finished) dur else positionMs.coerceIn(0L, if (dur > 0L) dur else positionMs.coerceAtLeast(0L))
        db.inTransaction {
            db.execute(
                "INSERT INTO progress(track_id, position_ms, duration_ms, updated_at_ms) VALUES(?,?,?,?) ON CONFLICT(track_id) DO UPDATE SET position_ms=excluded.position_ms, duration_ms=excluded.duration_ms, updated_at_ms=excluded.updated_at_ms",
                trackId, pos, dur, nowMs,
            )
            db.execute(
                "INSERT INTO history(track_id, position_ms, duration_ms, last_played_at_ms, played_count, finished_at_ms) VALUES(?,?,?,?,0,?) ON CONFLICT(track_id) DO UPDATE SET position_ms=excluded.position_ms, duration_ms=excluded.duration_ms, last_played_at_ms=excluded.last_played_at_ms, finished_at_ms=CASE WHEN ? > 0 THEN ? ELSE history.finished_at_ms END",
                trackId, pos, dur, nowMs, if (finished) nowMs else 0L, if (finished) nowMs else 0L, if (finished) nowMs else 0L,
            )
        }
    }

    private fun recordHistoryStart(trackId: String, positionMs: Long, durationMs: Long) {
        val now = clockMs()
        db.inTransaction {
            db.execute(
                "INSERT INTO history(track_id, position_ms, duration_ms, last_played_at_ms, played_count, finished_at_ms) VALUES(?,?,?,?,1,0) ON CONFLICT(track_id) DO UPDATE SET last_played_at_ms=excluded.last_played_at_ms, played_count=history.played_count+1, position_ms=excluded.position_ms, duration_ms=CASE WHEN excluded.duration_ms>0 THEN excluded.duration_ms ELSE history.duration_ms END",
                trackId, positionMs.coerceAtLeast(0L), durationMs, now,
            )
        }
    }

    private fun markFinishedInHistory(trackId: String, durationMs: Long) {
        val now = clockMs()
        db.execute("UPDATE history SET finished_at_ms=?, position_ms=?, duration_ms=CASE WHEN ?>0 THEN ? ELSE duration_ms END WHERE track_id=?",
            now, durationMs.coerceAtLeast(0L), durationMs, durationMs, trackId)
    }

    private fun accountListening(deltaMs: Long, nowMs: Long) {
        val date = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().toString()
        val hour = Instant.ofEpochMilli(nowMs).atZone(zone).hour
        db.inTransaction {
            db.execute(
                "INSERT INTO listening_daily(day, ms) VALUES(?,?) ON CONFLICT(day) DO UPDATE SET ms=ms+excluded.ms",
                date, deltaMs,
            )
            db.execute(
                "INSERT INTO listening_hourly(hour, ms) VALUES(?,?) ON CONFLICT(hour) DO UPDATE SET ms=ms+excluded.ms",
                hour, deltaMs,
            )
        }
    }

    fun listeningStats(): com.kiite.desktop.data.ListeningStats {
        val now = Instant.ofEpochMilli(clockMs()).atZone(zone).toLocalDate()
        val todayKey = now.toString()
        val weekStart = now.minusDays(6).toString()
        val dailyRows = db.queryRows("SELECT day, ms FROM listening_daily")
        val todayMs = dailyRows.firstOrNull { it.str("day") == todayKey }?.long("ms") ?: 0L
        val weekMs = dailyRows.filter { it.str("day") >= weekStart && it.str("day") <= todayKey }.sumOf { it.long("ms") }
        val hourly = HashMap<Int, Long>()
        for (r in db.queryRows("SELECT hour, ms FROM listening_hourly")) hourly[r.int("hour")] = r.long("ms")
        return com.kiite.desktop.data.ListeningStats(
            todayMs = todayMs,
            weekMs = weekMs,
            totalMs = dailyRows.sumOf { it.long("ms") },
            daily = dailyRows.associate { it.str("day") to it.long("ms") },
            hourly = hourly,
            activeDays = dailyRows.count { it.long("ms") > 0L },
        )
    }

    fun startTickerIfNeeded() {
        if (!autoTick) return
        if (!tickerRunning.compareAndSet(false, true)) return
        val t = thread(start = true, isDaemon = true, name = "kiite-player-ticker") {
            var last = clockMs()
            while (tickerRunning.get()) {
                try {
                    Thread.sleep(100L)
                    val now = clockMs()
                    val elapsed = (now - last).coerceAtLeast(0L)
                    last = now
                    tick(elapsed)
                } catch (_: InterruptedException) {
                    break
                } catch (_: Throwable) {
                    // 守护线程绝不因单次异常退出
                }
            }
        }
        tickerThread = t
    }

    fun stopTicker() {
        tickerRunning.set(false)
        tickerThread?.interrupt()
    }

    fun release() {
        persistProgressNow()
        stopTicker()
        engine.release()
    }

    fun savedResumeFor(trackId: String): Long = savedResumePosition(trackId)

    fun recentHistory(limit: Int = 20) = db.queryRows(
        """SELECT h.*, t.name AS track_name, t.instance_id AS instance_id FROM history h
           JOIN tracks t ON t.track_id=h.track_id ORDER BY h.last_played_at_ms DESC LIMIT ?""", limit,
    )
}
