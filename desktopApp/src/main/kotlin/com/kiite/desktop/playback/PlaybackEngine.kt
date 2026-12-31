package com.kiite.desktop.playback

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.kiite.desktop.platform.AppLogger
import java.io.File

enum class EngineState { IDLE, BUFFERING, PLAYING, PAUSED, STOPPED, ENDED, ERROR }

data class AudioOutputDevice(val id: String, val name: String, val module: String? = null)

/** 播放引擎抽象：业务层只依赖此接口，测试用 Fake 实现，V1 生产实现为 libvlc。 */
interface PlaybackEngine {
    val state: EngineState
    val positionMs: Long
    val durationMs: Long

    /** 打开本地文件（仅内部适配层可传入绝对路径），不自动播放。 */
    fun open(absMediaPath: String, startPositionMs: Long = 0L, rate: Float = 1.0f): Result<Unit>
    fun play(): Result<Unit>
    fun pause(): Unit
    fun stop(): Unit
    fun seekTo(positionMs: Long): Unit
    fun setRate(rate: Float): Unit
    fun getRate(): Float
    fun setVolume(volume: Int): Unit // 0..100
    fun getVolume(): Int
    fun setHwnd(hwnd: Long?): Unit // Windows 视频画面句柄（SwingPanel 承载）
    fun listAudioOutputs(): List<AudioOutputDevice>
    fun selectAudioOutput(device: AudioOutputDevice?): Unit
    fun release(): Unit
}

/**
 * 基于薄 JNA 直连 libvlc 的播放引擎。
 *
 * 进程级约束：libvlc 3.0 模块库不支持同一进程内销毁后再次 `libvlc_new`（实测二次实例化触发原生访问冲突
 * `0xC0000005`）。因此宿主应用必须为整个进程生命周期只创建一个本引擎实例（播放出错时复用同一实例重新 `open`），
 * 仅在应用退出前调用一次 [release]。
 */
class LibVlcPlaybackEngine(
    private val api: LibVlcNative,
    private val offlineArgs: Array<String>,
    private val logger: AppLogger? = null,
) : PlaybackEngine {

    constructor(
        loaded: Pair<LibVlcNative, Array<String>>,
        logger: AppLogger? = null,
    ) : this(loaded.first, loaded.second, logger)

    constructor(
        libVlcDir: File = LibVlcRuntimeLoader.locateLibVlcDir()
            ?: throw IllegalStateException("未找到捆绑的 libvlc 运行库"),
        logger: AppLogger? = null,
    ) : this(LibVlcRuntimeLoader.load(libVlcDir), logger)

    private val lock = Any()
    private var instance: Pointer? = null
    private var player: Pointer? = null
    private var currentMedia: Pointer? = null
    private var currentRate: Float = 1.0f
    private var requestedVolume: Int = 80
    private var currentHwnd: Long? = null
    private var stateAfterSeekStartMs: Long = 0L
    private var currentMediaIsVideo: Boolean = false
    private var pendingVideoPlay: Boolean = false

    /** 测试/无窗口场景显式指定 dummy 视频输出时不需要原生画布句柄，视频可直接起播。 */
    private val headlessVideoOutput: Boolean =
        offlineArgs.contains("--no-video") || offlineArgs.any { it.startsWith("--vout=") && it.contains("dummy") }

    init {
        // libvlc_new 期望 C 风格的 char**（每个元素以 NUL 结尾的内存块）；保持 Java 强引用直至调用返回
        val backingMemories = ArrayList<Memory>()
        val argv = PointerArrayBuilder.fromStrings(offlineArgs, backingMemories)
        val inst = api.libvlc_new(offlineArgs.size, argv)
            ?: throw IllegalStateException("libvlc_new 初始化失败")
        instance = inst
        val p = api.libvlc_media_player_new(inst) ?: throw IllegalStateException("libvlc_media_player_new 失败")
        player = p
        api.libvlc_audio_set_volume(p, requestedVolume)
    }

    override val state: EngineState
        get() = synchronized(lock) {
            val p = player ?: return@synchronized EngineState.IDLE
            when (api.libvlc_media_player_get_state(p)) {
                1, 2 -> EngineState.BUFFERING
                3 -> EngineState.PLAYING
                4 -> EngineState.PAUSED
                5 -> EngineState.STOPPED
                6 -> EngineState.ENDED
                7 -> EngineState.ERROR
                else -> EngineState.IDLE
            }
        }

    override val positionMs: Long
        get() = synchronized(lock) { player?.let { api.libvlc_media_player_get_time(it).coerceAtLeast(0L) } ?: 0L }

    override val durationMs: Long
        get() = synchronized(lock) { player?.let { api.libvlc_media_player_get_length(it).coerceAtLeast(0L) } ?: 0L }

    override fun open(absMediaPath: String, startPositionMs: Long, rate: Float): Result<Unit> = synchronized(lock) {
        val inst = instance ?: return@synchronized Result.failure(IllegalStateException("引擎已释放"))
        val p = player ?: return@synchronized Result.failure(IllegalStateException("播放器已释放"))
        val f = File(absMediaPath)
        if (!f.isFile) return@synchronized Result.failure(java.io.FileNotFoundException("媒体文件不存在"))

        api.libvlc_media_player_stop(p)
        pendingVideoPlay = false
        currentMedia?.let { api.libvlc_media_release(it) }
        currentMedia = null

        // 使用百分号编码的 UTF-8 file:/// URI 避免非 ASCII（日文/中文/emoji）路径经 ANSI 代码页损坏
        val uriString = f.toPath().toAbsolutePath().normalize().toUri().toASCIIString()
        val media = api.libvlc_media_new_location(inst, uriString)
            ?: return@synchronized Result.failure(IllegalStateException("libvlc 无法打开该文件（${libvlcErr()}）"))
        currentMedia = media
        api.libvlc_media_player_set_media(p, media)
        currentMediaIsVideo = com.kiite.player.core.isVideoPath(absMediaPath)
        if (currentHwnd != null) api.libvlc_media_player_set_hwnd(p, currentHwnd?.let(::Pointer))
        currentRate = rate.coerceIn(0.25f, 4.0f)
        api.libvlc_media_player_set_rate(p, currentRate)
        stateAfterSeekStartMs = startPositionMs
        Result.success(Unit)
    }

    override fun play(): Result<Unit> = synchronized(lock) {
        val p = player ?: return@synchronized Result.failure(IllegalStateException("播放器已释放"))
        // 视频曲目在尚未拿到原生画布句柄前先挂起：libvlc 一旦起播就会自建独立 VLC 顶层窗口，之后再 set_hwnd 无法收回。
        // 句柄由常驻视频宿主在窗口创建后立即下发（见 VideoHostOverlay），届时 setHwnd 触发真正起播。
        if (currentMediaIsVideo && !headlessVideoOutput && currentHwnd == null) {
            pendingVideoPlay = true
            return@synchronized Result.success(Unit)
        }
        startPlaybackLocked(p)
    }

    private fun startPlaybackLocked(p: Pointer): Result<Unit> {
        val rc = api.libvlc_media_player_play(p)
        if (rc != 0) {
            return Result.failure(IllegalStateException("播放启动失败：${libvlcErr()}"))
        }
        api.libvlc_media_player_set_rate(p, currentRate)
        api.libvlc_audio_set_volume(p, requestedVolume)
        val pendingSeek = stateAfterSeekStartMs
        if (pendingSeek > 0L) {
            // 待 libvlc 进入 Playing/Buffering 后再 seek 才能生效（最多等 3 秒）
            val deadline = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < deadline) {
                val st = api.libvlc_media_player_get_state(p)
                if (st == 3 || st == 2) {
                    api.libvlc_media_player_set_time(p, pendingSeek)
                    break
                }
                if (st == 6 || st == 7 || st == 5) break
                Thread.sleep(30L)
            }
            stateAfterSeekStartMs = 0L
        }
        return Result.success(Unit)
    }

    override fun pause(): Unit = synchronized(lock) {
        pendingVideoPlay = false
        player?.let { api.libvlc_media_player_set_pause(it, 1) }
        Unit
    }

    override fun stop(): Unit = synchronized(lock) {
        pendingVideoPlay = false
        player?.let { api.libvlc_media_player_stop(it) }
        Unit
    }

    override fun seekTo(positionMs: Long): Unit = synchronized(lock) {
        player?.let { api.libvlc_media_player_set_time(it, positionMs.coerceAtLeast(0L)) }
        Unit
    }

    override fun setRate(rate: Float): Unit = synchronized(lock) {
        currentRate = rate.coerceIn(0.25f, 4.0f)
        player?.let { api.libvlc_media_player_set_rate(it, currentRate) }
        Unit
    }

    override fun getRate(): Float = synchronized(lock) { currentRate }

    override fun setVolume(volume: Int): Unit = synchronized(lock) {
        requestedVolume = volume.coerceIn(0, 100)
        player?.let { api.libvlc_audio_set_volume(it, requestedVolume) }
        Unit
    }

    override fun getVolume(): Int = requestedVolume

    override fun setHwnd(hwnd: Long?): Unit = synchronized(lock) {
        currentHwnd = hwnd
        val p = player
        if (p != null) {
            if (hwnd != null) api.libvlc_media_player_set_hwnd(p, Pointer(hwnd)) else api.libvlc_media_player_set_hwnd(p, null)
        }
        if (hwnd != null && pendingVideoPlay && p != null) {
            pendingVideoPlay = false
            startPlaybackLocked(p)
        }
        Unit
    }

    override fun listAudioOutputs(): List<AudioOutputDevice> = synchronized(lock) {
        val inst = instance ?: return emptyList()
        // libvlc 3.0 Windows 下 aout 参数传 null 返回空表；显式传 mmdevice（首选）并回退 wasapi/directsound
        for (moduleName in listOf("mmdevice", "wasapi", "directsound")) {
            val listPtr = api.libvlc_audio_output_device_list_get(inst, moduleName) ?: continue
            val out = ArrayList<AudioOutputDevice>()
            try {
                var cur: Pointer? = listPtr
                val ps = Native.POINTER_SIZE
                while (cur != null) {
                    val nextPtr = cur.getPointer(0)
                    val devPtr = cur.getPointer(ps.toLong())
                    val descPtr = cur.getPointer((2L * ps))
                    val id = devPtr?.getString(0, Charsets.UTF_8.name()) ?: ""
                    val name = descPtr?.getString(0, Charsets.UTF_8.name()) ?: id
                    if (id.isNotBlank()) out.add(AudioOutputDevice(id = id, name = name, module = moduleName))
                    cur = nextPtr
                }
            } finally {
                api.libvlc_audio_output_device_list_release(listPtr)
            }
            val distinct = out.distinctBy { it.id }
            if (distinct.isNotEmpty()) return@synchronized distinct
        }
        emptyList()
    }

    override fun selectAudioOutput(device: AudioOutputDevice?): Unit = synchronized(lock) {
        player?.let { p ->
            if (device == null) {
                api.libvlc_audio_output_device_set(p, null, null)
            } else {
                api.libvlc_audio_output_device_set(p, device.module ?: "mmdevice", device.id)
            }
        }
        Unit
    }

    override fun release(): Unit = synchronized(lock) {
        val inst = instance ?: return
        player?.let {
            runCatching { api.libvlc_media_player_stop(it) }
            runCatching { api.libvlc_media_player_release(it) }
        }
        player = null
        currentMedia?.let { runCatching { api.libvlc_media_release(it) } }
        currentMedia = null
        runCatching { api.libvlc_release(inst) }
        instance = null
    }

    private fun libvlcErr(): String {
        return runCatching { api.libvlc_errmsg()?.getString(0, Charsets.UTF_8.name()) }.getOrNull() ?: "未知错误"
    }
}

/** 将 JVM 字符串编码为 NUL 结尾的 UTF-8 C 字符串数组（argv 形式）。 */
internal object PointerArrayBuilder {
    fun fromStrings(values: Array<String>, keepAlive: MutableList<Memory>): Pointer {
        val pointers = values.map { raw ->
            val bytes = raw.toByteArray(Charsets.UTF_8)
            Memory(bytes.size.toLong() + 1L).also { mem ->
                mem.write(0, bytes, 0, bytes.size)
                mem.setByte(bytes.size.toLong(), 0)
                keepAlive.add(mem)
            }
        }
        val arr = Memory((Native.POINTER_SIZE * (pointers.size + 1)).toLong())
        keepAlive.add(arr)
        pointers.forEachIndexed { idx, mem -> arr.setPointer((idx * Native.POINTER_SIZE).toLong(), mem) }
        arr.setPointer((pointers.size * Native.POINTER_SIZE).toLong(), null)
        return arr
    }
}
