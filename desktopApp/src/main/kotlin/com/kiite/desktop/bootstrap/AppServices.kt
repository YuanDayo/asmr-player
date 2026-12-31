package com.kiite.desktop.bootstrap

import com.kiite.desktop.BuildInfo
import com.kiite.desktop.data.BackupService
import com.kiite.desktop.data.Database
import com.kiite.desktop.data.PathMappingStore
import com.kiite.desktop.data.RecordMappers
import com.kiite.desktop.data.SettingsStore
import com.kiite.desktop.library.LibraryService
import com.kiite.desktop.organize.LibraryOrganizer
import com.kiite.desktop.platform.AppLogger
import com.kiite.desktop.platform.GlobalMediaKeys
import com.kiite.desktop.platform.MediaKeyAction
import com.kiite.desktop.platform.NamedPipeSingleInstance
import com.kiite.desktop.platform.WinPath
import com.kiite.desktop.playback.AudioOutputDevice
import com.kiite.desktop.playback.EngineState
import com.kiite.desktop.playback.LibVlcPlaybackEngine
import com.kiite.desktop.playback.PlaybackEngine
import com.kiite.desktop.playback.PlayerController
import com.kiite.desktop.script.ScriptService
import java.io.File
import java.util.concurrent.Executors

/**
 * 整个桌面进程唯一的数据与服务装配点。
 *
 * 铁律落实：
 * - libvlc 引擎由 [LazyPlaybackEngine] 延迟装载，但整个进程最多实例化一次，退出前只 release 一次；
 * - 绝对路径只在本类内部通过 PathMappingStore 解析，作为回调交给 Library/Script/Player 适配边界；
 * - 默认数据目录为 %LOCALAPPDATA%\Kiite，测试与冒烟可通过系统属性 kiite.data.dir 或环境变量 KIITE_DATA_DIR 隔离。
 */
class AppServices private constructor(val dataDir: File) {
    val logDir = File(dataDir, "logs")
    val logger = AppLogger(logDir)

    val db = Database(File(dataDir, "kiite.db"), File(dataDir, "snapshots")).apply { open() }
    val settings = SettingsStore(File(dataDir, "settings.json"))
    val mappings = PathMappingStore(db)
    val mappers = RecordMappers(db)
    val backup = BackupService(db, settings, File(dataDir, "backup-work"), BuildInfo.VERSION_NAME, logger)
    val library = LibraryService(
        db = db,
        settings = settings,
        mappings = mappings,
        mappers = mappers,
        logger = logger,
        isWritePaused = { backup.writePaused },
    )
    val scriptService = ScriptService(
        db = db,
        absPathForRel = { rootId, relPath -> mappings.internalAbsPath(rootId, relPath) },
    )

    private val engine = LazyPlaybackEngine(logger)

    val player: PlayerController = PlayerController(
        engine = engine,
        db = db,
        settings = settings,
        trackLookup = { trackId -> mappers.mapTrackById(trackId) },
        trackAbsPath = { trackId -> mappings.internalAbsTrackPath(trackId) },
        altAbsPath = { instanceId, relPath ->
            val rootId = db.queryFirstOrNull("SELECT root_id FROM works WHERE instance_id=?", instanceId)?.str("root_id")
            rootId?.let { mappings.internalAbsPath(it, relPath) }
        },
    )

    val organizer = LibraryOrganizer(
        db = db,
        library = library,
        mappers = mappers,
        isTrackPlaying = { trackId -> player.currentTrackId == trackId && player.snapshot().isPlaying },
        isInstancePlaying = { instanceId -> player.isInstancePlaying(instanceId) },
    )

    val mediaKeys = GlobalMediaKeys(onKey = { action: MediaKeyAction ->
        val vk = when (action) {
            MediaKeyAction.PLAY_PAUSE -> GlobalMediaKeys.VK_MEDIA_PLAY_PAUSE
            MediaKeyAction.NEXT -> GlobalMediaKeys.VK_MEDIA_NEXT_TRACK
            MediaKeyAction.PREVIOUS -> GlobalMediaKeys.VK_MEDIA_PREVIOUS_TRACK
            MediaKeyAction.STOP -> GlobalMediaKeys.VK_MEDIA_STOP
        }
        player.onMediaKey(vk) {
            when (action) {
                MediaKeyAction.PLAY_PAUSE -> player.togglePlayPause()
                MediaKeyAction.NEXT -> player.next()
                MediaKeyAction.PREVIOUS -> player.previous()
                MediaKeyAction.STOP -> player.stop()
            }
        }
    })

    var singleInstance: NamedPipeSingleInstance? = null
        private set

    /** 启动命名管道单实例；若已有实例在运行则发聚焦请求并返回 false。 */
    fun acquireSingleInstance(onFocusRequested: () -> Unit): Boolean {
        val instance = NamedPipeSingleInstance(
            NamedPipeSingleInstance.pipeNameForKey(dataDir.canonicalPath),
            onFocusRequested,
        )
        return if (instance.acquireOrNotify()) {
            singleInstance = instance
            true
        } else {
            false
        }
    }

    fun startPlatformServices() {
        mediaKeys.start()
        player.refreshAudioOutputs()
    }

    fun setVideoHwnd(hwnd: Long?) = engine.setHwnd(hwnd)

    // ── 仅供 UI 渲染或文件选择器初始位置使用的内部边界辅助（不返回给跨模块模型） ──

    internal fun rootAbsForDialog(rootId: String? = settings.current.rootId): String? =
        rootId?.let { mappings.internalAbsRoot(it) }

    internal fun relPathInsideRoot(absFile: File): String? {
        val rootId = settings.current.rootId ?: return null
        val rootAbs = mappings.internalAbsRoot(rootId) ?: return null
        return runCatching { WinPath.relativeTo(rootAbs, WinPath.normalizeWin32(absFile.absolutePath)) }.getOrNull()
    }

    internal fun coverFile(workRootId: String, coverRel: String?): File? =
        coverRel?.let { safeImageFile(workRootId, it) }

    internal fun listWorkImageFiles(workRootId: String, instanceId: String): List<Pair<String, File>> {
        val dirAbs = mappings.internalAbsInstanceDir(instanceId) ?: return emptyList()
        val rootAbs = mappings.internalAbsRoot(workRootId) ?: return emptyList()
        if (runCatching { WinPath.hasReparseInChain(rootAbs, WinPath.relativeTo(rootAbs, dirAbs) ?: "") }.getOrDefault(true)) return emptyList()
        val exts = setOf("jpg", "jpeg", "png", "gif", "bmp", "webp")
        return runCatching {
            File(dirAbs).walkTopDown()
                .onEnter { d -> !WinPath.isReparsePoint(d.toPath()) }
                .maxDepth(3)
                .filter { it.isFile && !WinPath.isReparsePoint(it.toPath()) && it.extension.lowercase() in exts }
                .take(120)
                .sortedBy { it.name.lowercase() }
                .mapNotNull { f ->
                    val rel = WinPath.relativeTo(rootAbs, WinPath.normalizeWin32(f.absolutePath)) ?: return@mapNotNull null
                    if (WinPath.hasReparseInChain(rootAbs, rel)) null else rel to f
                }
                .toList()
        }.getOrDefault(emptyList())
    }

    internal fun imageFileForRel(workRootId: String, rel: String): File? = safeImageFile(workRootId, rel)

    private fun safeImageFile(workRootId: String, rel: String): File? = runCatching {
        val rootAbs = mappings.internalAbsRoot(workRootId) ?: return null
        val cleanRel = WinPath.validateRelPath(rel)
        if (WinPath.hasReparseInChain(rootAbs, cleanRel)) return null
        val f = File(mappings.internalAbsPath(workRootId, cleanRel))
        if (f.isFile && !WinPath.isReparsePoint(f.toPath())) f else null
    }.getOrNull()

    private val closedFlag = java.util.concurrent.atomic.AtomicBoolean(false)

    fun close() {
        if (!closedFlag.compareAndSet(false, true)) return
        runCatching { mediaKeys.stop() }
        runCatching { player.release() }
        runCatching { library.close() }
        runCatching { singleInstance?.close() }
        runCatching { db.close() }
        logger.info("bootstrap", "Kiite 桌面服务已关闭")
    }

    companion object {
        fun resolveDataDir(): File {
            System.getProperty("kiite.data.dir")?.takeIf { it.isNotBlank() }?.let { return File(it) }
            System.getenv("KIITE_DATA_DIR")?.takeIf { it.isNotBlank() }?.let { return File(it) }
            val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() } ?: System.getProperty("user.home")
            return File(localAppData, "Kiite")
        }

        fun create(dataDir: File = resolveDataDir()): AppServices {
            dataDir.mkdirs()
            return AppServices(dataDir)
        }
    }
}

/**
 * 把 libvlc 初始化推迟到第一次真正播放/查询输出设备时，并缓存初始化前的音量与 HWND 设置。
 * 保证单进程只有一个 LibVlcPlaybackEngine，也保证恢复/整理流程在没有媒体动作时无需加载原生库。
 */
private class LazyPlaybackEngine(private val logger: AppLogger) : PlaybackEngine {
    @Volatile private var cachedVolume: Int? = null
    @Volatile private var cachedHwnd: Long? = null

    private val delegate: PlaybackEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LibVlcPlaybackEngine(logger = logger).also { eng ->
            cachedVolume?.let { eng.setVolume(it) }
            cachedHwnd?.let { eng.setHwnd(it) }
        }
    }

    @Volatile private var initialized = false

    private fun real(): PlaybackEngine = delegate.also { initialized = true }

    override val state: EngineState get() = if (initialized) delegate.state else EngineState.IDLE
    override val positionMs: Long get() = if (initialized) delegate.positionMs else 0L
    override val durationMs: Long get() = if (initialized) delegate.durationMs else 0L

    override fun open(absMediaPath: String, startPositionMs: Long, rate: Float): Result<Unit> =
        real().open(absMediaPath, startPositionMs, rate)
    override fun play(): Result<Unit> = real().play()
    override fun pause() = real().pause()
    override fun stop() = real().stop()
    override fun seekTo(positionMs: Long) = real().seekTo(positionMs)
    override fun setRate(rate: Float) = real().setRate(rate)
    override fun getRate(): Float = if (initialized) delegate.getRate() else 1.0f
    override fun setVolume(volume: Int) {
        cachedVolume = volume
        if (initialized) delegate.setVolume(volume)
    }
    override fun getVolume(): Int = cachedVolume ?: if (initialized) delegate.getVolume() else 80
    override fun setHwnd(hwnd: Long?) {
        cachedHwnd = hwnd
        if (initialized) delegate.setHwnd(hwnd)
    }
    override fun listAudioOutputs(): List<AudioOutputDevice> = real().listAudioOutputs()
    override fun selectAudioOutput(device: AudioOutputDevice?) = real().selectAudioOutput(device)
    override fun release() {
        if (initialized) runCatching { delegate.release() }
    }
}
