package com.kiite.desktop

import com.kiite.desktop.data.RecordMappers
import com.kiite.desktop.playback.AudioOutputDevice
import com.kiite.desktop.playback.EngineState
import com.kiite.desktop.playback.PlaybackEngine
import com.kiite.desktop.playback.PlayerController
import com.kiite.desktop.playback.QueueController
import com.kiite.desktop.playback.QueuePlayMode
import java.io.File
import java.nio.file.Files
import java.util.Random
import org.junit.Assert.*
import org.junit.Test

class FakePlaybackEngine : PlaybackEngine {
    var curState: EngineState = EngineState.IDLE
    var pos: Long = 0L
    var dur: Long = 120_000L
    var curRate: Float = 1.0f
    var curVol: Int = 80
    var lastOpened: String? = null
    override val state: EngineState get() = curState
    override val positionMs: Long get() = pos
    override val durationMs: Long get() = dur
    override fun open(absMediaPath: String, startPositionMs: Long, rate: Float): Result<Unit> {
        lastOpened = absMediaPath
        pos = startPositionMs
        this.curRate = rate
        curState = EngineState.STOPPED
        return Result.success(Unit)
    }
    override fun play(): Result<Unit> { curState = EngineState.PLAYING; return Result.success(Unit) }
    override fun pause() { curState = EngineState.PAUSED }
    override fun stop() { curState = EngineState.STOPPED; pos = 0 }
    override fun seekTo(positionMs: Long) { pos = positionMs }
    override fun setRate(rate: Float) { this.curRate = rate }
    override fun getRate(): Float = curRate
    override fun setVolume(volume: Int) { curVol = volume }
    override fun getVolume(): Int = curVol
    override fun setHwnd(hwnd: Long?) {}
    override fun listAudioOutputs(): List<AudioOutputDevice> = listOf(AudioOutputDevice("default", "扬声器"), AudioOutputDevice("usb", "USB DAC"))
    override fun selectAudioOutput(device: AudioOutputDevice?) {}
    override fun release() { curState = EngineState.IDLE }
}

class PlaybackServiceTest {

    private class Fixture(
        val env: TestEnv,
        val engine: FakePlaybackEngine,
        val pc: PlayerController,
        val root: File,
        val envDir: File,
        val nowRef: LongArray,
        val mappers: RecordMappers,
    ) {
        fun close() {
            pc.release()
            env.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }

    private fun setupPlayer(vararg relFiles: String): Fixture {
        val root = Files.createTempDirectory("kiite-proot-").toFile()
        val envDir = Files.createTempDirectory("kiite-penv-").toFile()
        val env = TestEnv(File(envDir, "env"))
        for (rel in relFiles) TestEnv.writeWav(File(root, rel), 60.0)
        env.library.registerRoot(root.absolutePath)
        assertTrue(env.library.scan().completed)
        val engine = FakePlaybackEngine()
        val nowRef = longArrayOf(1_700_000_000_000L)
        val mappers = RecordMappers(env.db)
        val pc = PlayerController(
            engine = engine,
            db = env.db,
            settings = env.settings,
            trackLookup = { mappers.mapTrackById(it) },
            trackAbsPath = { tid ->
                env.db.queryFirstOrNull("SELECT rel_path FROM tracks WHERE track_id=?", tid)?.let { File(root, it.str("rel_path")).absolutePath }
            },
            clockMs = { nowRef[0] },
            autoTick = false,
            altAbsPath = { _, rel -> File(root, rel).absolutePath },
        )
        return Fixture(env, engine, pc, root, envDir, nowRef, mappers)
    }

    private fun advance(f: Fixture, ms: Long) {
        f.nowRef[0] += ms
        f.pc.tick(ms)
    }

    @Test
    fun queue_modes_sequence_loop_shuffle_repeatone_and_undo() {
        val seq = QueueController(Random(42)).apply { setQueue(listOf("t1", "t2", "t3"), 0); mode = QueuePlayMode.SEQUENCE }
        assertEquals("t2", seq.advanceOnEnded())
        assertEquals("t3", seq.advanceOnEnded())
        assertNull(seq.advanceOnEnded())

        val loop = QueueController(Random(42)).apply { setQueue(listOf("t1", "t2", "t3"), 0); mode = QueuePlayMode.LOOP }
        assertEquals("t2", loop.advanceOnEnded())
        assertEquals("t3", loop.advanceOnEnded())
        assertEquals("t1", loop.advanceOnEnded())

        val rep = QueueController(Random(42)).apply { setQueue(listOf("t1", "t2", "t3"), 0); mode = QueuePlayMode.REPEAT_ONE }
        assertEquals("t1", rep.advanceOnEnded())
        assertEquals(0, rep.currentIndex)

        val shuf = QueueController(Random(42)).apply { setQueue(listOf("t1", "t2", "t3"), 0); mode = QueuePlayMode.SHUFFLE }
        val seen = mutableSetOf<String?>()
        repeat(12) { seen.add(shuf.advanceOnEnded()) }
        assertTrue(seen.size >= 2)

        val before = seq.snapshot()
        seq.removeAt(0)
        assertEquals(2, seq.items.size)
        seq.restore(before)
        assertEquals(listOf("t1", "t2", "t3"), seq.items)
        assertEquals("t3", seq.snapshot().currentTrackId)
        assertNull(seq.removeAt(99))
    }

    @Test
    fun progress_history_abLoop_sleepFade_and_endOfWork() {
        val f = setupPlayer("RJ0123001/a1.wav", "RJ0123001/a2.wav", "RJ0123002/b1.wav")
        try {
            val tids = f.env.db.queryRows("SELECT track_id FROM tracks ORDER BY rel_path").map { it.str("track_id") }
            assertEquals(3, tids.size)
            val work1Tracks = tids.take(2)
            assertTrue(f.pc.playQueue(work1Tracks, 0).isSuccess)

            // 续播位置：20s 保存后，再次播放应自动续播到 20s（<3s 或距末尾<15s 不续播）
            f.engine.pos = 20_000L
            advance(f, 6000)
            assertEquals(20_000L, f.env.db.queryFirstOrNull("SELECT position_ms FROM progress WHERE track_id=?", work1Tracks[0])!!.long("position_ms"))
            assertEquals(6000L, f.pc.listeningStats().todayMs)
            f.pc.pause()
            assertTrue(f.pc.playQueue(listOf(work1Tracks[0]), 0).isSuccess)
            assertEquals(20_000L, f.engine.pos)

            // A-B 区间：A=20000，B=21500，超过 B 跳回 A；间隔 <300ms 拒绝设 B
            assertTrue(f.pc.abSetPoint().isSuccess)
            f.engine.pos = 21_500L
            assertTrue(f.pc.abSetPoint().isSuccess)
            f.engine.pos = 23_000L
            advance(f, 50)
            assertEquals("越过 B 点应跳回 A=20000", 20_000L, f.engine.pos)
            // 清除后重设：A=30000，B=30100（<300ms）失败
            f.pc.abClear()
            f.engine.pos = 30_000L
            assertTrue(f.pc.abSetPoint().isSuccess)
            f.engine.pos = 30_100L
            assertTrue(f.pc.abSetPoint().isFailure)
            f.pc.abClear()

            // 睡眠渐停：60s 定时，fade 20s，推进到剩 10s 时音量介于 0..用户音量，耗尽后暂停并恢复音量
            val userVol = f.pc.snapshot().volume
            assertTrue(f.pc.sleepSetMinutes(1, fadeMs = 20_000L).isSuccess)
            advance(f, 50_000L)
            assertTrue("剩余 10s/20s fade 时音量应为一半左右：${f.engine.curVol}", f.engine.curVol in (userVol * 0.4).toInt()..(userVol * 0.6).toInt())
            advance(f, 10_100L)
            assertEquals(EngineState.PAUSED, f.engine.state)
            assertEquals(userVol, f.engine.getVolume())
            assertFalse(f.pc.snapshot().sleepState.active)

            // END_OF_WORK：队列 [a1, a2, b1]，当前播 a2（index=1），a2 播完不进入 b1
            assertTrue(f.pc.playQueue(listOf(work1Tracks[0], work1Tracks[1], tids[2]), 1).isSuccess)
            f.pc.sleepEndOfWork()
            f.engine.curState = EngineState.ENDED
            advance(f, 100)
            assertEquals("本作品后停不应进入下一作品", work1Tracks[1], f.pc.currentTrackId)
            assertFalse(f.pc.snapshot().sleepState.active)

            // 输出设备与音量/倍速持久化
            f.pc.refreshAudioOutputs()
            assertEquals(2, f.pc.snapshot().audioOutputs.size)
            f.pc.setRate(1.25f)
            assertEquals(1.25f, f.env.settings.current.playbackSpeed)
        } finally {
            f.close()
        }
    }

    @Test
    fun alternateFormatSwitch_preservesPosition() {
        val f = setupPlayer("RJ0123999/mp3/01 曲.mp3", "RJ0123999/flac/01 曲.flac")
        try {
            val work = f.env.library.listWorks().single()
            val allTracks = f.env.library.listTracks(work.instanceId)
            val primary = allTracks.firstOrNull { it.altRelPaths.isNotEmpty() }
                ?: allTracks.first { it.ext == "mp3" || it.ext == "flac" }
            if (primary.altRelPaths.isEmpty()) {
                // 若 scanner 未合并同名（两首独立曲目），则验证同 instance 内的另一格式 relPath 也能切换
                val other = allTracks.first { it.trackId != primary.trackId }
                assertTrue(f.pc.playQueue(listOf(primary.trackId), 0).isSuccess)
                f.engine.pos = 4321L
                val res = f.pc.switchAlternativeFormat(other.relPath)
                assertTrue("备选格式切换失败：${res.exceptionOrNull()?.message}", res.isSuccess)
                assertEquals(4321L, f.engine.pos)
                assertEquals(other.relPath, f.pc.snapshot().currentRelPath)
            } else {
                assertTrue(f.pc.playQueue(listOf(primary.trackId), 0).isSuccess)
                f.engine.pos = 4321L
                val targetAlt = primary.altRelPaths.first()
                val res = f.pc.switchAlternativeFormat(targetAlt)
                assertTrue("备选格式切换失败：${res.exceptionOrNull()?.message}", res.isSuccess)
                assertEquals(4321L, f.engine.pos)
                assertEquals(targetAlt, f.pc.snapshot().currentRelPath)
            }
        } finally {
            f.close()
        }
    }
}
