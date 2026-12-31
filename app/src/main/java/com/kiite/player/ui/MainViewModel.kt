package com.kiite.player.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import com.kiite.player.AppInfo
import com.kiite.player.core.Bookmark
import com.kiite.player.core.ChapterEntry
import com.kiite.player.core.DownloadJobSpec
import com.kiite.player.core.DownloadTask
import com.kiite.player.core.DownloadTaskKind
import com.kiite.player.data.ai.AiDownloadState
import com.kiite.player.update.UpdateDownloadState
import kotlinx.coroutines.flow.first
import com.kiite.player.core.HistoryRecord
import com.kiite.player.core.toDisplayTrackEntry
import com.kiite.player.core.ParsedScript
import com.kiite.player.core.ProjectEntry
import com.kiite.player.core.ProjectGrouper
import com.kiite.player.core.DiagnosticReport
import com.kiite.player.core.EncodingDiagnostics
import com.kiite.player.core.FEATURE_TOUR_VERSION
import com.kiite.player.core.ReadingPosition
import com.kiite.player.core.ResourceDiagnostics
import com.kiite.player.core.ScriptInspect
import com.kiite.player.core.TrackProbe
import com.kiite.player.core.ReadingState
import com.kiite.player.core.ScanResult
import com.kiite.player.core.ScriptAttachment
import com.kiite.player.core.TagWriteResult
import com.kiite.player.core.TextUtils
import com.kiite.player.core.TrackEntry
import com.kiite.player.domain.UndoRequest
import com.kiite.player.domain.R18PromptGuard
import com.kiite.player.domain.PlayerUi
import com.kiite.player.domain.ScriptUi
import com.kiite.player.domain.BookmarkController
import com.kiite.player.domain.DlsiteController
import com.kiite.player.domain.HistoryController
import com.kiite.player.domain.LibraryController
import com.kiite.player.domain.PlaybackController
import com.kiite.player.domain.ScriptController
import com.kiite.player.domain.WorkMetaController
import com.kiite.player.data.AppSettings
import com.kiite.player.data.AppDataAssets
import com.kiite.player.data.AtomicFiles
import com.kiite.player.data.BackupFile
import com.kiite.player.data.BackupPreview
import com.kiite.player.data.BackupRestore
import com.kiite.player.data.BackupRestoreResult
import com.kiite.player.data.BackupStore
import com.kiite.player.data.BookmarkStore
import com.kiite.player.data.RestoreApplyResult
import com.kiite.player.data.RestoreMode
import com.kiite.player.data.clearDlsiteSession
import com.kiite.player.data.dlsiteCookiesSnapshot
import com.kiite.player.data.restoreDlsiteCookies
import com.kiite.player.data.CacheManager
import com.kiite.player.data.HistoryFile
import com.kiite.player.data.HistoryStore
import com.kiite.player.data.LibraryRepository
import com.kiite.player.data.PathRewriteContext
import com.kiite.player.data.ProgressStore
import com.kiite.player.data.UserDataPaths
import com.kiite.player.data.ReadingPositionStore
import com.kiite.player.data.SettingsStore
import com.kiite.player.playback.PlayerConnection
import com.kiite.player.transfer.TransferEngine
import com.kiite.player.transfer.TransferPayload
import com.kiite.player.transfer.TransferProgress
import com.kiite.player.transfer.TransferProtocol
import com.kiite.player.transfer.TransferUiState
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import com.kiite.player.domain.ai.ScriptCoverage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock


/** 一条可撤销的操作提示：snackbar 上点「撤销」时执行 [undo]。 */

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = LibraryRepository(app)
    private val settingsStore = SettingsStore(app)
    private val connection = PlayerConnection(app)

    // ── 字幕与 AI（P1，应用级单例）────────────────────────────────────────
    private val aiTasks: com.kiite.player.domain.ai.AiTaskController =
        com.kiite.player.domain.ai.AiTasks.get(app)

    /** B3：台本关系锚点（文件内容指纹 + 相对路径），路径变化后据它安全重定位。 */
    private val relationAnchorStore = com.kiite.player.data.RelationAnchorStore(app)
    private val anchorMutex = Mutex()

    /** B4：台本阅读位置（曲目 + 台本来源 -> 行号/比例）。文件很小，启动时同步读入。 */
    private val readingPositionStore = ReadingPositionStore(File(app.filesDir, "reading_positions.json"))
    private val readingPositions = MutableStateFlow(
        runCatching { readingPositionStore.load() }.getOrDefault(emptyMap()),
    )
    private var readingSaveJob: Job? = null
    private val readingSaveLock = Mutex()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    /**
     * 曲库：扫描 + 手动指定台本的覆盖层 + 各种按作品/章节的查询，全在 [LibraryController] 里。
     * 它持有 rawScan / manualLinks / scan 三者，重新计算时「原始结果 + 覆盖层」才不会丢。
     */
    private val library: LibraryController = LibraryController(
        repo = repo,
        scope = viewModelScope,
        settings = { _settings.value },
        notify = { say(it) },
        setBusy = { task, label -> setBusy(task, label) },
        onScanReady = { merged ->
            // 扫描完成后：把播放现场接回来、恢复上次队列、按设置自动写入标签
            playback.invalidateImages()
            playback.applyPendingRestore()
            playback.restoreQueueIfNeeded()
            if (_settings.value.embedOnImport && merged.withScriptCount > 0) {
                say("已开启自动写入，开始把台本写进音频标签…")
                embedAll()
            }
            // 扫描完成后先对一遍锚点：文件被移动/重命名时把手动指定与校准找回来
            reconcileScriptRelations(merged)
        },
    )

    val scan: StateFlow<ScanResult?> = library.scan
    val scanning: StateFlow<Boolean> = library.scanning
    val scanProgress: StateFlow<com.kiite.player.core.ScanProgress?> = library.scanProgress
    val scanError: StateFlow<String?> = library.scanError

    /** 上次扫描后未见到的作品 / 疑似移动（只提示，不删除数据）。 */
    val presence: StateFlow<com.kiite.player.core.PresenceReport> = library.presence
    val selectedProject: StateFlow<String?> = library.selectedProject
    val manualLinks: StateFlow<Map<String, String>> = library.manualLinks

    /** 匹配向导里被标记为「无台本」的曲目路径：只影响报告，不改任何文件。 */
    val ignoredScriptTracks: StateFlow<Set<String>> = library.ignoredScriptTracks

    /** 已从曲库移除但本地文件仍在的作品（设置里的「恢复」列表用）。 */
    val hiddenProjects: StateFlow<Set<String>> = library.hidden

    /**
     * 播放器 / 队列 / 播放模式 / 进度存档全在 [PlaybackController] 里。
     * 这里只做状态出口与转发，具体规则见那个类。
     */
    private val playback: PlaybackController = PlaybackController(
        scope = viewModelScope,
        progressStore = ProgressStore(app),
        connect = { connection.connect() },
        settings = { _settings.value },
        scan = { library.scan.value },
        saveSpeed = { speed -> viewModelScope.launch { settingsStore.setPlaybackSpeed(speed) } },
        savePlayMode = { mode -> viewModelScope.launch { settingsStore.setPlayMode(mode) } },
        saveQueueSettings = { paths, current ->
            viewModelScope.launch { settingsStore.setPlayQueue(paths, current) }
        },
        onTrackChanged = { track ->
            loadScriptFor(track)
            resolveCover(track)
        },
        historyStart = { track, at -> historyLog.recordStart(track, at) },
        historyFinished = { path -> historyLog.markFinished(path) },
        historySync = { track, pos, dur, now, finished ->
            historyLog.sync(track, pos, dur, now, finished)
        },
        historyListened = { ms -> historyLog.addListenedTime(ms) },
        onQueueChanged = { refreshSleepWorkBoundary() },
        notify = { say(it) },
        emitUndo = { req -> viewModelScope.launch { _undo.emit(req) } },
        cloudQueueStore = com.kiite.player.data.CloudQueueStore(File(app.filesDir, "cloud-play-queue.json")),
    )

    val player: StateFlow<PlayerUi> = playback.player
    val currentTrack: StateFlow<TrackEntry?> = playback.currentTrack
    val currentRemote: StateFlow<com.kiite.player.core.RemoteTrackDescriptor?> = playback.currentRemote
    val activePath: StateFlow<String?> = playback.activePath
    val progress: StateFlow<Map<String, Long>> = playback.progress
    val playMode: StateFlow<String> = playback.playMode
    val queueVersion: StateFlow<Int> = playback.queueVersion

    private val localFavoriteStore = com.kiite.player.data.LocalFavoriteStore(File(app.filesDir, "cloud-local-favorites.json"))
    private val _localFavorites = MutableStateFlow<List<com.kiite.player.data.LocalFavorite>>(
        runCatching { localFavoriteStore.load() }.getOrDefault(emptyList()),
    )
    val localFavorites: StateFlow<List<com.kiite.player.data.LocalFavorite>> = _localFavorites.asStateFlow()

    private val cloudCatalog: com.kiite.player.domain.CloudCatalogController = run {
        com.kiite.player.playback.RemotePlaybackRuntime.ensureConfigured()
        com.kiite.player.domain.CloudCatalogController(
            api = com.kiite.player.playback.RemotePlaybackRuntime.api!!,
            guestTokens = com.kiite.player.playback.RemotePlaybackRuntime.guestTokens!!,
            scope = viewModelScope,
            dlsiteFetcher = { code ->
                withContext(Dispatchers.IO) {
                    com.kiite.player.data.DlsiteClient.fetch(
                        code,
                        runCatching { com.kiite.player.data.dlsiteCookieHeader() }.getOrNull(),
                    ).getOrNull()
                }
            },
            dlsitePlay = com.kiite.player.playback.RemotePlaybackRuntime.dlsitePlay,
            dlsiteStore = com.kiite.player.data.DlsiteStoreClient(),
            hideR18 = { _settings.value.hideR18 },
        )
    }
    val cloudDetail: StateFlow<com.kiite.player.domain.CloudDetailState> = cloudCatalog.detail
    val cloudHomeFeed: StateFlow<com.kiite.player.domain.CloudHomeFeedState> = cloudCatalog.homeFeed
    val cloudExplore: StateFlow<com.kiite.player.domain.CloudExploreState> = cloudCatalog.explore
    val cloudExploreFacets: StateFlow<com.kiite.player.domain.CloudExploreFacetsState> = cloudCatalog.exploreFacets

    private val favoritesCacheStore = com.kiite.player.data.CloudFavoritesCacheStore(File(app.filesDir, "cloud-favorites-cache.json"))
    private val cloudFavorites: com.kiite.player.domain.CloudFavoritesController = com.kiite.player.domain.CloudFavoritesController(
        api = com.kiite.player.playback.RemotePlaybackRuntime.api!!,
        accountStore = com.kiite.player.data.AsmrOneAccountStore(
            File(app.filesDir, com.kiite.player.data.AsmrOneAccountStore.FILE_NAME),
            com.kiite.player.data.KeystoreSecretCipher(com.kiite.player.data.AsmrOneAccountStore.KEY_ALIAS),
        ),
        cacheStore = favoritesCacheStore,
        dlsiteWishlist = com.kiite.player.data.DlsiteWishlistClient(
            cookieProvider = { runCatching { com.kiite.player.data.dlsiteCookieHeader() }.getOrNull() },
        ),
        scope = viewModelScope,
        hideR18 = { _settings.value.hideR18 },
        notify = { say(it) },
    )
    val cloudFavoritesState: StateFlow<com.kiite.player.domain.CloudFavoritesUiState> = cloudFavorites.state

    private val cloudSubtitles: com.kiite.player.domain.CloudSubtitleController = run {
        val runtime = com.kiite.player.playback.RemotePlaybackRuntime
        com.kiite.player.domain.CloudSubtitleController(
            loader = com.kiite.player.data.RemoteSubtitleLoader(
                runtime.api!!,
                runtime.guestTokens!!,
                dlsitePlay = runtime.dlsitePlay,
                cacheDir = File(app.cacheDir, "remote-subtitles"),
            ),
            scope = viewModelScope,
            notify = { say(it) },
        )
    }
    val remoteSubtitle: StateFlow<com.kiite.player.domain.RemoteSubtitleUi> = cloudSubtitles.state

    /**
     * DLsite：识别、封面、登录态、已购、应用内下载。
     * 这一块与播放/台本/曲库结构无关，只对外部网络和几个回调负责，见 [DlsiteController]。
     */
    private val dlsiteBox: DlsiteController = DlsiteController(
        app = app,
        repo = repo,
        store = com.kiite.player.data.DlsiteStore(app),
        scope = viewModelScope,
        projects = { library.scan.value?.projects.orEmpty() },
        rootPath = { _settings.value.rootPath },
        downloadDir = { _settings.value.downloadDir },
        purchaseAsmrOnly = { _settings.value.purchaseAsmrOnly },
        hideR18 = { _settings.value.hideR18 },
        revealR18 = { code -> revealHiddenR18ByCode(code) },
        emitUndo = { req -> viewModelScope.launch { _undo.emit(req) } },
        rescan = { library.rescan() },
        notify = { say(it) },
        setBusy = { task, label -> setBusy(task, label) },
    )

    val dlsite: StateFlow<Map<String, com.kiite.player.core.DlsiteWork>> = dlsiteBox.works

    /**
     * 台本：加载、匹配状态、时间轴校准都在 [ScriptController] 里。
     * 这里只保留状态出口与转发，具体规则见那个类。
     */
    private val scripts: ScriptController = ScriptController(
        repo = repo,
        calibrationStore = com.kiite.player.data.ScriptCalibrationStore(app),
        scope = viewModelScope,
        currentTrack = { playback.currentTrack.value },
        livePosition = { playback.livePosition() },
        notify = { say(it) },
        onCalibrationSaved = { key -> recordCalibrationAnchor(key) },
    )
    val script: StateFlow<ScriptUi> = scripts.script

    /** 全部台本校准（键 = 台本路径/内嵌歌词音频路径），跨集复制偏移预览用。 */
    val scriptCalibrations: StateFlow<Map<String, com.kiite.player.core.ScriptCalibration>> = scripts.calibrations

    /** AI 字幕任务状态 / 模型下载状态 / 当前曲目的 AI 稿（UI 订阅）。 */
    val aiTask: StateFlow<com.kiite.player.domain.ai.AiTaskStatus> = aiTasks.status
    val aiDownloadStates: StateFlow<Map<String, com.kiite.player.data.ai.AiDownloadState>> = aiTasks.downloader.states
    val aiActiveDoc: StateFlow<com.kiite.player.data.ai.AiSubtitleDoc?> = aiTasks.activeDoc
    val aiModels: List<com.kiite.player.data.ai.AiModelEntry> get() = aiTasks.catalog.models
    val aiQueue: StateFlow<List<com.kiite.player.domain.ai.AiQueueItem>> = aiTasks.queue

    private val _aiRevision = MutableStateFlow(0)
    val aiRevision: StateFlow<Int> = _aiRevision.asStateFlow()

    private val _aiSettingsRequests = MutableStateFlow(0)
    val aiSettingsRequests: StateFlow<Int> = _aiSettingsRequests.asStateFlow()

    private val _aiCloudTest = MutableStateFlow<com.kiite.player.domain.ai.AiCloudTestResult?>(null)
    val aiCloudTest: StateFlow<com.kiite.player.domain.ai.AiCloudTestResult?> = _aiCloudTest.asStateFlow()

    /** 当前曲目的封面：优先项目文件夹里的封面图，其次音频内嵌封面。 */
    private val _currentCover = MutableStateFlow<String?>(null)
    val currentCover: StateFlow<String?> = _currentCover.asStateFlow()

    init {
        viewModelScope.launch {
            playback.currentRemote.collect { remote ->
                cloudSubtitles.onTrackChanged(remote?.stableKey)
                if (remote != null) _currentCover.value = remote.coverUrl
                else if (playback.currentTrack.value == null) _currentCover.value = null
            }
        }
    }

    private val _coverage = MutableStateFlow<Map<String, ScriptCoverage>>(emptyMap())
    val coverage = _coverage.asStateFlow()
    fun retryCoverage(path: String) {
        aiTasks.changed(path)
        playback.currentTrack.value?.takeIf { it.path == path && scripts.script.value.error != null }?.let(::loadScriptFor)
    }

    suspend fun inspectScript(track: TrackEntry, target: String): ScriptCoverage = withContext(Dispatchers.IO) {
        try {
            val file = aiTasks.store.docFile(aiTasks.store.docIdFor(track.path))
            val expected = file.exists()
            val doc = aiTasks.docFor(track.path)
            if (expected && doc == null) return@withContext ScriptCoverage(target, null, null, error = "AI 稿读取失败")
            ScriptCoverage.from(target, parseScriptForTrack(track), doc)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            ScriptCoverage(target, null, null, error = "台本读取失败")
        }
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            var lastScan: ScanResult? = null
            var revisions = emptyMap<String, Long>()
            combine(scan, aiTasks.changes, settings.map { it.aiTranslateTargetLang }.distinctUntilChanged()) { result, changes, lang ->
                Triple(result, changes, lang)
            }.collectLatest { (result, changes, lang) ->
                val previous = _coverage.value
                val states = LinkedHashMap<String, ScriptCoverage>()
                for (track in result?.tracks.orEmpty()) {
                    val path = track.path
                    val cached = previous[path]?.takeIf {
                        lastScan === result && it.language == lang && revisions[path] == changes[path]
                    }
                    states[path] = cached ?: inspectScript(track, lang)
                }
                _coverage.value = states
                lastScan = result
                revisions = changes
            }
        }
        viewModelScope.launch {
            settings.map { it.aiTranslateTargetLang }.distinctUntilChanged().collect { language ->
                playback.currentTrack.value?.let {
                    aiTasks.loadDocIntoActive(it.path, language)
                    reapplyAiDoc()
                }
            }
        }
        viewModelScope.launch {
            aiTasks.status.collect { st -> onAiTaskStatus(st) }
        }
    }


    /**
     * 封面色驱动的主题色：有在播作品（暂停也算）时是封面主色，没播时为 null。
     * UI 层拿它覆盖 primary，切歌时整页强调色跟着换。
     */
    private val _coverAccent = MutableStateFlow<androidx.compose.ui.graphics.Color?>(null)
    val coverAccent: StateFlow<androidx.compose.ui.graphics.Color?> = _coverAccent.asStateFlow()

    /**
     * 后台任务表（任务 id → 展示文案）。拆分成表是为了互不覆盖：
     * 扫描跑着的时候检查更新，两个进度都能同时看到。
     */
    private val _busyTasks = MutableStateFlow<Map<String, String>>(emptyMap())
    val busyTasks: StateFlow<Map<String, String>> = _busyTasks.asStateFlow()

    /** 写入或清除一个后台任务的进度文案（label 为 null 表示结束）。 */
    private fun setBusy(task: String, label: String?) {
        _busyTasks.value = if (label == null) _busyTasks.value - task else _busyTasks.value + (task to label)
    }

    /** 已自动备份的原始音频数量（写标签前备份）。 */
    private val _tagBackupCount = MutableStateFlow(0)
    val tagBackupCount: StateFlow<Int> = _tagBackupCount.asStateFlow()

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val message = _message.asSharedFlow()

    /** 可撤销操作的提示流（批量分级等）。 */
    private val _undo = MutableSharedFlow<UndoRequest>(extraBufferCapacity = 16)
    val undo = _undo.asSharedFlow()

    /** 台本悬浮窗（桌面歌词）：设置开启且播放器有媒体时挂载。 */
    private val lyricOverlay = com.kiite.player.playback.LyricOverlayController(app).apply {
        // 浮窗上的「只显示歌词」按钮 / 单击退出：统一走设置，保持单一数据源
        onLyricsOnlyToggle = { setLyricLyricsOnly(it) }
    }

    // 注意：init 块放在类体最后（文件末尾）。Kotlin 按声明顺序初始化属性，
    // 如果 init 写在这里，loadRatings() / 已下载标记 会访问到尚未初始化的
    // 属性而静默失败（表现就是：手动分级、已下载标记重启后丢失）。

    // ---------- DLsite ----------

    /** 项目对应的作品编号（RJ/VJ/BJ）。 */
    fun dlsiteCodeOf(project: ProjectEntry): String? = project.code ?: TextUtils.workCode(project.name)

    /**
     * 该项目的专辑封面：优先用 DLsite 抓到的封面，其次本地封面。
     *
     * 性能：这里原本是「线性扫全部项目 → 查表 → File.isFile（磁盘 stat）」，
     * 而它在列表项的 composable 里被调用，滚动时每帧重复执行 —— 是全库滚动掉帧的主因之一。
     * 现在：项目索引按扫描结果快照重建（O(1) 查 path），封面结果按 DLsite 快照缓存，
     * 命中时只是两次内存查表。
     */
    private var scanIndexSnapshot: ScanResult? = null
    private val projectByPath = HashMap<String, ProjectEntry>()

    private var coverCacheSnapshot: Map<String, com.kiite.player.core.DlsiteWork>? = null
    private var coverOverrideSnapshot: Map<String, String>? = null
    private val coverCache = HashMap<String, String?>()

    /** 用户自选头图：键见 [com.kiite.player.data.CoverOverrideStore.keyOf]。 */
    private val coverOverrideStore = com.kiite.player.data.CoverOverrideStore(app)
    private val _coverOverrides = MutableStateFlow(coverOverrideStore.load())
    val coverOverrides: StateFlow<Map<String, String>> = _coverOverrides.asStateFlow()

    private fun coverKeyOf(project: ProjectEntry): String? =
        com.kiite.player.data.CoverOverrideStore.keyOf(dlsiteCodeOf(project), project.path)

    /** 这个项目有没有自选头图（详情页菜单用来切换文案）。 */
    fun hasCustomCover(project: ProjectEntry): Boolean = coverKeyOf(project)?.let { _coverOverrides.value[it] } != null

    /**
     * 把相册里选的图片存成这部作品的头图。
     *
     * 只是复制一份进应用目录，**不动曲库里的原图**；编号稳定时移动目录也不会丢。
     */
    fun setCustomCoverFromUri(project: ProjectEntry, uri: android.net.Uri) {
        if (_restrictedMode.value) {
            restrictedHint()
            return
        }
        val key = coverKeyOf(project)
        if (key == null) {
            say("这个作品没有编号也没有路径，无法设置头图")
            return
        }
        viewModelScope.launch {
            val outcome = withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val ctx = getApplication<android.app.Application>()
                    val mime = ctx.contentResolver.getType(uri).orEmpty()
                    val ext = when {
                        mime.contains("png") -> "png"
                        mime.contains("webp") -> "webp"
                        else -> "jpg"
                    }
                    val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("读不到这张图片")
                    if (bytes.isEmpty()) error("这张图片是空的")
                    coverOverrideStore.importBytes(key, bytes, ext) ?: error("保存图片失败")
                }
            }
            outcome.fold(
                { path ->
                    val old = _coverOverrides.value[key]
                    coverOverrideStore.deleteFile(old)
                    val merged = _coverOverrides.value + (key to path)
                    _coverOverrides.value = merged
                    coverOverrideStore.save(merged)
                    say("头图已更新")
                },
                { say("设置头图失败：" + it.message) },
            )
        }
    }

    /**
     * 把一张图片保存到系统相册（`Pictures/Kiite`）。
     * 路径可以来自自选头图、DLsite 封面缓存，也可以是作品目录里的图。
     */
    fun saveImageToGallery(path: String, displayName: String) {
        if (_restrictedMode.value) {
            restrictedHint()
            return
        }
        viewModelScope.launch {
            val outcome = withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.kiite.player.util.GallerySave.save(getApplication(), java.io.File(path), displayName)
            }
            outcome.fold(
                { name -> say("已保存到相册 Pictures/Kiite/" + name) },
                { say("保存失败：" + it.message) },
            )
        }
    }

    /** 恢复默认：删掉自选头图，回到 DLsite 封面 / 作品目录里的图片。 */
    fun clearCustomCover(project: ProjectEntry) {
        val key = coverKeyOf(project) ?: return
        coverOverrideStore.deleteFile(_coverOverrides.value[key])
        val merged = _coverOverrides.value - key
        _coverOverrides.value = merged
        coverOverrideStore.save(merged)
        say("已恢复默认头图")
    }

    private fun projectOf(path: String): ProjectEntry? {
        val scan = library.scan.value ?: return null
        if (scan !== scanIndexSnapshot) {
            scanIndexSnapshot = scan
            projectByPath.clear()
            scan.projects.forEach { projectByPath[it.path] = it }
        }
        return projectByPath[path]
    }

    fun dlsiteCoverOf(projectPath: String): String? {
        val snapshot = dlsite.value
        val overrides = _coverOverrides.value
        if (snapshot !== coverCacheSnapshot || overrides !== coverOverrideSnapshot) {
            coverCacheSnapshot = snapshot
            coverOverrideSnapshot = overrides
            coverCache.clear()
        }
        if (coverCache.containsKey(projectPath)) return coverCache[projectPath]
        val project = projectOf(projectPath)
        // 自选头图优先，其次 DLsite 抓到的封面
        val custom = project?.let { p -> coverKeyOf(p)?.let { k -> overrides[k] } }
            ?.takeIf { java.io.File(it).isFile }
        // 编号来源必须和 `dlsiteOf` 一致：文件夹名里有编号就用它，没有就用「按标题识别」
        // 确认过的映射（codeByTitle）。之前这里只认文件夹名，于是按标题识别的作品
        // 作品信息出来了、头图却一直是空的 —— 「有没有信息」和「有没有封面」用了两套编号来源。
        val resolved = custom
            ?: dlsiteOfCode(projectPath)?.let { snapshot[it]?.coverLocalPath }
                ?.takeIf { java.io.File(it).isFile }
        coverCache[projectPath] = resolved
        return resolved
    }

    /** 重新抓取全部作品的 DLsite 信息与封面（修历史上被站内 banner 污染的头图）。 */
    fun refreshDlsiteCovers() = dlsiteBox.fetchAll(force = true) { dlsiteCodeFor(it.path) }

    /** 已有识别结果的项目数。 */
    val dlsiteCount: Int get() = dlsiteBox.count

    /** 批量识别：带 RJ 编号的项目 + 之前按标题确认过映射的项目。 */
    fun fetchDlsiteForAll() = dlsiteBox.fetchAll {
        dlsiteCodeOf(it)?.uppercase() ?: dlsiteBox.codeByTitle(it.name)
    }

    /** 按文件夹标题搜索 DLsite：搜索结果与选择入口走详情页的弹窗。 */
    val titleMatches: StateFlow<com.kiite.player.domain.DlsiteController.TitleMatches> =
        dlsiteBox.titleMatches

    fun searchDlsiteByTitle(projectPath: String) = dlsiteBox.searchByTitle(projectPath)

    fun chooseDlsiteTitleMatch(projectPath: String, code: String) =
        dlsiteBox.chooseTitleMatch(projectPath, code)

    fun dismissDlsiteTitleMatches() = dlsiteBox.dismissTitleMatches()

    fun dlsiteOf(projectPath: String): com.kiite.player.core.DlsiteWork? =
        dlsiteOfCode(projectPath)?.let { dlsite.value[it] }

    /**
     * 这个作品当前认得出来的 DLsite 编号：文件夹名里的优先，其次「按标题识别」确认过的映射。
     *
     * 详情页拿它判断「能不能识别 / 能不能在线播放 / 要不要显示更多」—— 之前用的是
     * [dlsiteCodeOf]（只认文件夹名），按标题识别成功后那两个入口仍然是灰的。
     */
    fun dlsiteCodeFor(projectPath: String): String? = dlsiteOfCode(projectPath)

    private fun dlsiteOfCode(projectPath: String): String? {
        val project = projectOf(projectPath) ?: return null
        // 名字里没编号时，用之前「按标题识别」确认过的映射；没有映射就认不出来
        return dlsiteCodeOf(project)?.uppercase() ?: dlsiteBox.codeByTitle(project.name)
    }

    val dlsiteLoginState: StateFlow<com.kiite.player.core.DlsiteLoginState> = dlsiteBox.loginState
    val purchases: StateFlow<List<com.kiite.player.core.DlsitePurchase>> = dlsiteBox.purchases
    // 注：「已下载」不再是对外的编号集合 —— 判定要落回磁盘（见 DownloadedLedger），
    // 界面只用 missingPurchases() 拿结果，避免有人拿编号自己算一套。setter 在 DlsiteController

    fun refreshDlsiteLogin() = dlsiteBox.refreshLogin()

    fun syncPurchases() = dlsiteBox.syncPurchases()

    /** 已购里、本地还没有的作品。 */
    fun missingPurchases(): List<com.kiite.player.core.DlsitePurchase> = dlsiteBox.missingPurchases()

    /** 某编号的 DLsite 作品是否已经在本机（曲库本地项目或下载台账仍在磁盘）。 */
    fun isDlsiteDownloaded(code: String): Boolean = dlsiteBox.isDownloaded(code)

    /** 已购里非音声的作品数量（用于提示被过滤掉多少）。 */
    fun skippedNonAsmr(): Int = dlsiteBox.skippedNonAsmr()

    /** 按作品编号取本地缓存的 DLsite 封面（主页「已购未下载」行用）。 */
    fun dlsiteCoverOfCode(code: String): String? =
        dlsite.value[code.uppercase()]?.coverLocalPath?.takeIf { java.io.File(it).isFile }

    // ---------- DLsite 在线搜索（曲库搜索第三个标签页） ----------

    val onlineSearch: StateFlow<DlsiteController.OnlineSearch> = dlsiteBox.onlineSearch

    fun searchOnline(keyword: String) = dlsiteBox.searchOnline(keyword)


    fun setPurchaseAsmrOnly(v: Boolean) = viewModelScope.launch { settingsStore.setPurchaseAsmrOnly(v) }

    // ---------- DLsite 应用内下载（转发到 DlsiteController / 应用级 DlsiteDownloader） ----------

    /** 当前 DLsite 下载状态（null = 空闲）；下载跑在应用级作用域，切页面/后台都不中断。 */
    val dlsiteDownload: StateFlow<com.kiite.player.domain.DlsiteDownloader.State?> = dlsiteBox.downloadState

    fun clearDownloadStatus() = dlsiteBox.clearStatus()

    /** 解压入库的进度 / 结果：下载管理页用它显示「正在解压…」和完成提示。 */
    val extractState: StateFlow<com.kiite.player.domain.ExtractState> = dlsiteBox.extract

    fun extractDownloaded(taskId: String? = null) {
        if (_restrictedMode.value) {
            restrictedHint()
            return
        }
        dlsiteBox.extractDownloaded(taskId)
    }

    fun dismissExtractStatus() = dlsiteBox.dismissExtractStatus()

    fun cancelDlsiteDownload() = dlsiteBox.cancelDownload()

    fun startDlsiteDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        code: String? = null,
        cookie: String? = null,
        referer: String? = null,
    ) {
        if (_restrictedMode.value) {
            restrictedHint()
            return
        }
        // 从网页捕获的直链各不相同（分卷作品可能连点几次），按 URL 去重；
        // Cookie/令牌不落盘，只在这里的临时表里等待调度器启动时取用。
        val key = code?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val urlKey = "dlsite:url:" + java.util.UUID.nameUUIDFromBytes("${settings.value.downloadDir}|$key|${url.substringBefore('?')}|$contentDisposition".toByteArray())
        val result = downloadBoard.submit(
            kind = DownloadTaskKind.DLSITE,
            title = "DLsite · " + (key ?: url.substringBefore('?').substringAfterLast('/').take(40)),
            dedupeKey = urlKey,
            spec = DownloadJobSpec.DlsiteDirect(
                url = url,
                code = key,
                userAgent = userAgent,
                contentDisposition = contentDisposition,
                referer = referer,
            ),
        )
        if (!result.added) {
            offerDownload(result)
            return
        }
        cookie?.takeIf { it.isNotBlank() }?.let { transientDirectCookies[result.task.id] = it }
        offerDownload(result)
    }

    /**
     * 已购作品：应用内直接下，不开网页。
     * 入口页会 302 到 CDN 并下发临时令牌，拿不到时状态里会给出可照做的原因。
     */
    fun downloadDlsiteOwned(code: String) {
        if (_restrictedMode.value) {
            restrictedHint()
            return
        }
        val key = code.trim().uppercase()
        if (dlsiteBox.isDownloaded(key)) {
            say("本地已有该作品（" + key + "），无需重复下载")
            return
        }
        val result = downloadBoard.submit(
            kind = DownloadTaskKind.DLSITE,
            title = "DLsite · " + key,
            dedupeKey = "dlsite:" + key,
            spec = DownloadJobSpec.DlsiteOwned(key),
        )
        offerDownload(result)
    }

    // ---------- 下载任务队列（D1：排队 / 暂停 / 继续 / 取消 / 重试 / 重启恢复） ----------

    internal val downloadBoard: com.kiite.player.domain.DownloadTaskBoard
        get() = com.kiite.player.domain.DownloadTasks.get()

    /** 任务列表（新任务在前）；应用重启后也能看到上次未完成的任务。 */
    val downloadTasks: StateFlow<List<com.kiite.player.core.DownloadTask>>
        get() = downloadBoard.tasks

    /** 当前正在执行的 DLsite / asmr.one 任务 id（下载器状态回写看板用）。 */
    private var activeDlsiteTaskId: String? = null
    internal var activeAsmrTaskId: String? = null

    /** 网页捕获的直链专用 Cookie：只在内存里等调度器取用，不写盘。 */
    private val transientDirectCookies = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** 调度循环：一次只跑一个任务，按提交先后（先进先出）启动下一个。 */
    private fun startDownloadScheduler() {
        viewModelScope.launch {
            while (true) {
                runCatching {
                    val board = com.kiite.player.domain.DownloadTasks.getOrNull()
                    if (board != null) {
                        val next = board.nextQueued()
                        val busy = resourceJob?.isActive == true || activeDlsiteTaskId != null || activeAsmrTaskId != null ||
                            dlsiteBox.downloadState.value?.running == true ||
                            asmrBox.state.value?.running == true ||
                            dlsiteBox.isBusy || asmrBox.isBusy ||
                            updateDownloader.state.value.running
                        if (next != null && !busy) launchDownloadTask(next)
                    }
                }
                delay(120)
            }
        }
    }

    private var resourceJob: kotlinx.coroutines.Job? = null

    private fun runResource(id: String, spec: DownloadJobSpec) {
        val board = downloadBoard
        val attempt = board.find(id)?.attempt ?: return
        fun current() = board.find(id)?.let { it.running && it.attempt == attempt } == true
        resourceJob = viewModelScope.launch {
            try {
                when (spec) {
                    is DownloadJobSpec.Model -> {
                        val model = aiTasks.findModel(spec.id)?.takeIf { it.versionTag == spec.revision }
                            ?: error("模型目录已更新，请重新选择")
                        aiTasks.downloadModel(model.modelId)
                        aiDownloadStates.first { states ->
                            if (!current()) return@first true
                            when (val st = states[model.modelId]) {
                                is AiDownloadState.Downloading -> {
                                    val i = model.files.indexOfFirst { it.path == st.fileName }.coerceAtLeast(0)
                                    board.progress(id, model.files.take(i).sumOf { it.sizeBytes } + st.bytes,
                                        model.totalBytes, i + 1, model.files.size, st.fileName, st.bytesPerSec)
                                }
                                is AiDownloadState.Verifying -> board.progress(id, fileName = "校验中 · ${st.fileName}")
                                is AiDownloadState.Paused -> board.pause(id)
                                is AiDownloadState.Failed -> error(st.reason)
                                is AiDownloadState.Done -> {
                                    check(aiTasks.manager.isReady(model)) { "模型校验未通过" }
                                    board.progress(id, model.totalBytes, model.totalBytes, model.files.size, model.files.size)
                                    board.complete(id, model.files.map { aiTasks.manager.fileOf(model, it).absolutePath })
                                    _aiRevision.value++
                                }
                                null -> error("模型下载中断")
                            }
                            !current()
                        }
                    }
                    is DownloadJobSpec.Update -> {
                        val info = updateCandidate?.takeIf { it.tag == spec.tag } ?: withContext(Dispatchers.IO) {
                            com.kiite.player.data.UpdateChecker.checkVerbose().info
                        }
                        check(info != null && info.tag == spec.tag && info.sha256 == spec.sha256) { "更新信息已变化，请重新检查更新" }
                        if (!current()) return@launch
                        updateCandidate = info
                        updateDownloader.start(info)
                        com.kiite.player.download.DownloadService.start(getApplication())
                        updateDownloader.state.first { st ->
                            if (!current()) return@first true
                            when (st) {
                                is UpdateDownloadState.Downloading -> board.progress(id, st.bytes, st.total, speedBps = st.bytesPerSec)
                                is UpdateDownloadState.Verifying -> board.progress(id, fileName = "校验安装包")
                                is UpdateDownloadState.Paused -> board.pause(id)
                                is UpdateDownloadState.Failed -> error(st.reason)
                                is UpdateDownloadState.Verified -> {
                                    check(st.tag == spec.tag && st.sha256.equals(spec.sha256, true)) { "更新校验失败" }
                                    board.progress(id, st.sizeBytes, st.sizeBytes)
                                    board.complete(id, listOf(st.path))
                                    _update.value = info
                                }
                                UpdateDownloadState.Idle -> error("更新下载中断")
                            }
                            !current()
                        }
                    }
                    else -> error("不支持的下载类型")
                }
            } catch (e: CancellationException) {
                if (current()) stopResource(id, spec, true)
                throw e
            } catch (e: Exception) {
                if (current()) board.fail(id, com.kiite.player.core.DownloadErrors.classify(e.message))
            }
        }
    }

    private fun stopResource(id: String, spec: DownloadJobSpec?, pause: Boolean) {
        when (spec) {
            is DownloadJobSpec.Model -> aiTasks.cancelDownload(spec.id)
            is DownloadJobSpec.Update -> updateDownloader.cancel()
            else -> return
        }
        if (pause) downloadBoard.pause(id) else downloadBoard.cancel(id)
        resourceJob?.cancel()
    }

    private fun launchDownloadTask(task: com.kiite.player.core.DownloadTask) {
        val board = downloadBoard
        board.start(task.id)
        when (val spec = task.spec) {
            is DownloadJobSpec.Model, is DownloadJobSpec.Update -> runResource(task.id, spec)
            is com.kiite.player.core.DownloadJobSpec.DlsiteOwned -> {
                activeDlsiteTaskId = task.id
                dlsiteBox.startPurchasedDownload(spec.code)
                if (dlsiteBox.downloadState.value?.running == true) {
                    runCatching { com.kiite.player.download.DownloadService.start(getApplication()) }
                } else {
                    // 下载器没接住（极少见：上一个任务还在收尾）：别让任务卡在 RUNNING
                    activeDlsiteTaskId = null
                    board.fail(task.id, com.kiite.player.core.DownloadErrors.classify("下载器正忙，请稍后重试"))
                }
            }
            is com.kiite.player.core.DownloadJobSpec.DlsiteDirect -> {
                activeDlsiteTaskId = task.id
                dlsiteBox.startDownload(
                    url = spec.url,
                    userAgent = spec.userAgent,
                    contentDisposition = spec.contentDisposition,
                    code = spec.code,
                    cookie = transientDirectCookies.remove(task.id),
                    referer = spec.referer,
                )
                if (dlsiteBox.downloadState.value?.running == true) {
                    runCatching { com.kiite.player.download.DownloadService.start(getApplication()) }
                } else {
                    activeDlsiteTaskId = null
                    board.fail(task.id, com.kiite.player.core.DownloadErrors.classify("下载器正忙，请稍后重试"))
                }
            }
            is com.kiite.player.core.DownloadJobSpec.AsmrOne -> {
                activeAsmrTaskId = task.id
                asmrBox.download(spec.work, spec.files, spec.rootName)
                if (asmrBox.running) {
                    runCatching { com.kiite.player.download.DownloadService.start(getApplication()) }
                } else {
                    activeAsmrTaskId = null
                    board.fail(task.id, com.kiite.player.core.DownloadErrors.classify("asmr.one 下载器正忙，请稍后重试"))
                }
            }
            null -> board.fail(task.id, com.kiite.player.core.DownloadErrors.classify("任务缺少执行信息"))
        }
    }

    /** 暂停：进行中的任务通知下载器保留半截材料；还没启动的排队任务直接改成暂停。 */
    fun pauseDownloadTask(id: String) {
        val task = downloadBoard.find(id) ?: return
        when {
            task.running && (task.kind == DownloadTaskKind.MODEL || task.kind == DownloadTaskKind.UPDATE) -> stopResource(id, task.spec, true)
            task.kind == DownloadTaskKind.DLSITE && activeDlsiteTaskId == id -> dlsiteBox.pauseDownload()
            task.kind == DownloadTaskKind.ASMRONE && activeAsmrTaskId == id -> asmrBox.pause()
            task.status == com.kiite.player.core.DownloadTaskStatus.QUEUED -> downloadBoard.pause(id)
        }
    }

    /** 继续 / 重试：把任务放回队列，由调度器在空闲时启动（从断点续传）。 */
    fun resumeDownloadTask(id: String) {
        val task = downloadBoard.find(id) ?: return
        when (task.status) {
            com.kiite.player.core.DownloadTaskStatus.PAUSED -> downloadBoard.resume(id)
            com.kiite.player.core.DownloadTaskStatus.FAILED,
            com.kiite.player.core.DownloadTaskStatus.CANCELLED,
            -> downloadBoard.retry(id)
            else -> {}
        }
    }

    /** 取消：进行中的任务断开连接并丢弃半截文件；其余排队/暂停任务直接取消。 */
    fun cancelDownloadTask(id: String) {
        val task = downloadBoard.find(id) ?: return
        when {
            task.running && (task.kind == DownloadTaskKind.MODEL || task.kind == DownloadTaskKind.UPDATE) -> stopResource(id, task.spec, false)
            task.kind == DownloadTaskKind.DLSITE && activeDlsiteTaskId == id -> dlsiteBox.cancelDownload()
            task.kind == DownloadTaskKind.ASMRONE && activeAsmrTaskId == id -> asmrBox.cancel()
            else -> downloadBoard.cancel(id)
        }
    }

    /** 移除任务记录（只允许移除已结束/暂停的任务；正在下载的先暂停或取消）。 */
    fun removeDownloadTask(id: String) {
        val task = downloadBoard.find(id) ?: return
        if (task.status == com.kiite.player.core.DownloadTaskStatus.RUNNING) {
            say("任务正在下载，先暂停或取消再移除")
            return
        }
        downloadBoard.remove(id)
    }

    /** 启动时是否有被上次退出打断/排队的任务（界面提示用）。 */
    fun interruptedDownloadCount(): Int = downloadBoard.tasks.value.count { it.interrupted }

    // ---------- 下载完成后被「隐藏 R18」屏蔽的作品提示 ----------

    private data class DownloadedWorkCheck(
        /** 去重键：DLsite 编号（大写）；没有编号时用落盘/项目路径。 */
        val key: String,
        val projectPath: String?,
        val code: String?,
        val title: String,
        val sourceR18: Boolean,
    )

    /**
     * 刚下载完成、等待「曲库扫描 + DLsite 元数据」确认是否被隐藏 R18 过滤的作品。
     * StateFlow 是为了让扫描结果或元数据一变化就重新判定。
     */
    private val pendingR18Checks = MutableStateFlow<List<DownloadedWorkCheck>>(emptyList())

    /** 记录一次下载完成；真正是否提示要等扫描入库并拿到分级后再判定。 */
    private fun noteDownloadedWork(
        projectPath: String?,
        code: String?,
        title: String,
        sourceR18: Boolean,
    ) {
        if (!_settings.value.hideR18) return
        val normCode = code?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val key = normCode ?: projectPath?.trimEnd('/', '\\')?.takeIf { it.isNotEmpty() } ?: return
        val check = DownloadedWorkCheck(
            key = key,
            projectPath = projectPath,
            code = normCode,
            title = title,
            sourceR18 = sourceR18,
        )
        pendingR18Checks.value = (pendingR18Checks.value.filterNot { it.key == key } + check).takeLast(20)
    }

    /**
     * 判定待确认的下载作品：找到对应曲库项目后，确实被「隐藏 R18」过滤就发一条可操作提示
     * （「暂时显示」= 复用现有 [revealHiddenR18]，只对本次运行生效）。
     *
     * - 作品还没入库 / 分级未知：继续等下一次扫描或元数据更新；
     * - 分级为全年龄、开关已关、用户已点过「暂时显示」：静默丢弃；
     * - 分级为 R18 且被隐藏：通过 [R18PromptGuard] 与 DLsite 识别提示共用幂等键，只弹一次。
     */
    private suspend fun evaluatePendingR18(
        scan: com.kiite.player.core.ScanResult?,
        settings: com.kiite.player.data.AppSettings,
        pending: List<DownloadedWorkCheck>,
    ) {
        if (pending.isEmpty()) return
        val projects = scan?.projects.orEmpty()
        var changed = false
        val remaining = ArrayList<DownloadedWorkCheck>()
        for (check in pending) {
            val project = findDownloadedProject(check, projects)
            if (project == null) {
                remaining.add(check)
                continue
            }
            if (!settings.hideR18) {
                changed = true
                continue
            }
            val rating = effectiveRatingOf(project)
            when (rating) {
                com.kiite.player.core.WorkRating.UNKNOWN -> {
                    // 分级可能等 DLsite 元数据补抓后才出来，继续挂起
                    remaining.add(check)
                }
                com.kiite.player.core.WorkRating.ALL -> {
                    changed = true
                }
                com.kiite.player.core.WorkRating.R18 -> {
                    changed = true
                    if (shouldHideR18(project)) {
                        val guardKey = check.code ?: project.path
                        if (R18PromptGuard.tryClaim(guardKey)) {
                            val name = workTitleOf(project)?.takeIf { it.isNotBlank() }
                                ?: dlsiteOf(project.path)?.title?.takeIf { it.isNotBlank() }
                                ?: project.name
                            _undo.emit(
                                UndoRequest(
                                    text = "已屏蔽 R18 作品「" + name + "」",
                                    actionLabel = "暂时显示",
                                    action = { revealHiddenR18(project) },
                                ),
                            )
                        }
                    }
                }
            }
        }
        if (changed) pendingR18Checks.value = remaining
    }

    /** 下载结果 → 曲库项目：先按落盘目录匹配，再按编号匹配（DLsite 解压后的文件夹名带编号）。 */
    private fun findDownloadedProject(
        check: DownloadedWorkCheck,
        projects: List<ProjectEntry>,
    ): ProjectEntry? {
        val dir = check.projectPath?.trimEnd('/', '\\')?.takeIf { it.isNotEmpty() }
        if (dir != null) {
            projects.firstOrNull {
                it.path.trimEnd('/', '\\').equals(dir, ignoreCase = true)
            }?.let { return it }
            projects.firstOrNull { p ->
                val pp = p.path.trimEnd('/', '\\')
                dir.startsWith(pp + java.io.File.separator, ignoreCase = true) ||
                    pp.startsWith(dir + java.io.File.separator, ignoreCase = true)
            }?.let { return it }
        }
        val code = check.code ?: return null
        return projects.firstOrNull { p ->
            dlsiteCodeOf(p)?.equals(code, ignoreCase = true) == true ||
                p.name.trim().uppercase().startsWith(code)
        }
    }


    // ---------- 社团 / 标签 / 声优 ----------

    /**
     * 「隐藏 R18」的**唯一**判定。
     *
     * 曲库列表、首页建议、随机播放、热门社团/声优都调它。以前这条判定只写在
     * 曲库列表的过滤里，首页那几处直接吃原始 `scan` 与原始 DLsite 元数据 ——
     * 于是「隐藏 R18」在首页等于没开。
     *
     * [forceShowR18] 给「用户主动筛成人」用：那是明确要看，不受开关限制。
     * 未分级（UNKNOWN）的作品不隐藏，保持原有语义。
     */
    fun shouldHideR18(project: ProjectEntry, forceShowR18: Boolean = false): Boolean =
        // 「暂时显示」是用户刚点过的补救动作，优先于设置；只活在本次运行，不落盘
        revealKeyOf(project) !in _revealedR18.value &&
            com.kiite.player.core.hidesR18(
                hideR18 = _settings.value.hideR18,
                rating = effectiveRatingOf(project),
                forceShowR18 = forceShowR18,
            )

    /**
     * 参与「隐藏 R18」判定的实际分级：手动分级 / DLsite 元数据优先；
     * 两者都没有（UNKNOWN）时，回查完成过的 asmr.one 下载任务里的来源成人标记。
     */
    private fun effectiveRatingOf(project: ProjectEntry): com.kiite.player.core.WorkRating {
        val rating = ratingOf(project)
        if (rating == com.kiite.player.core.WorkRating.UNKNOWN && asmrOneSourceR18(project)) {
            return com.kiite.player.core.WorkRating.R18
        }
        return rating
    }

    /** 曲库作品是否来自已完成的 asmr.one 下载任务，且该任务来源侧标记为成人作品。 */
    private fun asmrOneSourceR18(project: ProjectEntry): Boolean {
        val tasks = runCatching { downloadBoard.tasks.value }.getOrNull().orEmpty()
        if (tasks.isEmpty()) return false
        val projectPath = project.path.trimEnd('/', '\\')
        return tasks.any { t ->
            t.kind == com.kiite.player.core.DownloadTaskKind.ASMRONE &&
                t.status == com.kiite.player.core.DownloadTaskStatus.COMPLETED &&
                com.kiite.player.core.asmrOneLooksR18(
                    (t.spec as? com.kiite.player.core.DownloadJobSpec.AsmrOne)?.work?.ageCategory,
                ) &&
                t.savedPaths.any { p ->
                    val saved = p.trimEnd('/', '\\')
                    saved.equals(projectPath, ignoreCase = true) ||
                        saved.startsWith(projectPath + java.io.File.separator, ignoreCase = true) ||
                        projectPath.startsWith(saved + java.io.File.separator, ignoreCase = true)
                }
        }
    }

    /**
     * 用户点过「暂时显示」的 R18 作品。
     *
     * 键 = DLsite 编号（没有编号才退回项目路径）。用编号是因为识别流程在
     * [DlsiteController] 里只拿得到编号，拿不到项目路径。
     */
    private val _revealedR18 = MutableStateFlow<Set<String>>(emptySet())
    val revealedR18: StateFlow<Set<String>> = _revealedR18.asStateFlow()

    private fun revealKeyOf(project: ProjectEntry): String =
        dlsiteOfCode(project.path)?.uppercase() ?: project.path

    /** 详情页里点「暂时显示」：把这部作品从「隐藏 R18」的过滤里放出来，直到本次进程结束。 */
    fun revealHiddenR18(project: ProjectEntry) {
        _revealedR18.value = _revealedR18.value + revealKeyOf(project)
        say("已暂时显示；重启后仍按「隐藏 R18」设置隐藏")
    }

    /** 识别流程用编号回调（[DlsiteController] 只认编号）。 */
    fun revealHiddenR18ByCode(code: String) {
        _revealedR18.value = _revealedR18.value + code.uppercase()
        say("已暂时显示；重启后仍按「隐藏 R18」设置隐藏")
    }

    /** 当前该被隐藏的 R18 作品路径（曲库、首页、随机播放共用一份口径）。 */
    private fun hiddenR18Paths(): Set<String> {
        if (!_settings.value.hideR18) return emptySet()
        return library.scan.value?.projects.orEmpty()
            .filter { shouldHideR18(it) }
            .map { it.path }
            .toSet()
    }

    /**
     * 参与「社团 / 标签 / 声优」聚合的 DLsite 作品：隐藏 R18 时把成人作品排除。
     *
     * 判定两条都算：DLsite 页面自带 `r18` 标记，以及本地这条作品被分级/手动标成 R18。
     * 后者要按「作品 → 编号」反查 —— 元数据表的 key 是编号，不是项目路径。
     */
    private fun visibleDlsiteWorks(): Collection<com.kiite.player.core.DlsiteWork> {
        val all = dlsite.value.values
        if (!_settings.value.hideR18) return all
        val hiddenCodes = library.scan.value?.projects.orEmpty()
            .filter { shouldHideR18(it) }
            .mapNotNull { p -> dlsiteOf(p.path)?.code ?: p.code }
            .toSet()
        return all.filterNot { it.r18 || it.code in hiddenCodes }
    }

    fun knownCircles(): List<String> =
        visibleDlsiteWorks().mapNotNull { it.circle }.filter { it.isNotBlank() }.distinct().sorted()

    fun knownTags(): List<String> =
        visibleDlsiteWorks().flatMap { it.tags }.filter { it.isNotBlank() }.distinct().sorted()

    fun knownVoiceActors(): List<String> =
        visibleDlsiteWorks().flatMap { it.voiceActors }.filter { it.isNotBlank() }.distinct().sorted()

    fun setDownloadDir(path: String?) = viewModelScope.launch { settingsStore.setDownloadDir(path) }

    /** 首页「今日收听目标」的目标分钟数（5–720）。 */
    fun setDailyGoal(minutes: Int) = viewModelScope.launch { settingsStore.setDailyGoalMinutes(minutes) }

    /** 首页自定义昵称（空 = 显示「本地听众」）。 */
    fun setNickname(value: String) = viewModelScope.launch { settingsStore.setNickname(value) }

    /** 选一张本地图片当头像：缩小到 512px 内、转 JPEG 存到应用私有目录。 */
    fun setAvatar(uri: Uri) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    val dest = File(getApplication<Application>().filesDir, "avatar.jpg")
                    writeAvatar(uri, dest)
                    dest
                }.getOrNull()
            }
            if (file != null) {
                settingsStore.setAvatarPath(file.absolutePath)
                say("头像已更新")
            } else {
                say("头像读取失败，换一张试试")
            }
        }
    }

    /** 移除自定义头像，回到默认 logo。 */
    fun clearAvatar() = viewModelScope.launch {
        _settings.value.avatarPath?.let { runCatching { File(it).delete() } }
        settingsStore.setAvatarPath(null)
    }

    /** 读取 SAF 图片 → 缩小 → JPEG 写盘。 */
    private fun writeAvatar(uri: Uri, dest: File) {
        val resolver = getApplication<Application>().contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val max = 512
        var sample = 1
        while (bounds.outWidth / sample > max || bounds.outHeight / sample > max) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("无法读取图片")
        try {
            dest.outputStream().use { out ->
                if (!bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)) error("图片编码失败")
            }
        } finally {
            bmp.recycle()
        }
    }

    // ---------- 备份 / 恢复 ----------

    /** 导入备份后待恢复的作品清单（给界面展示并触发批量补下）。 */
    private val _restoredWorks = MutableStateFlow<List<com.kiite.player.data.BackupWork>>(emptyList())
    val restoredWorks: StateFlow<List<com.kiite.player.data.BackupWork>> = _restoredWorks.asStateFlow()

    /** E2/E3：已解析、待用户确认的备份预览（null = 没有待确认的导入）。 */
    private val _backupPreview = MutableStateFlow<BackupPreview?>(null)
    val backupPreview: StateFlow<BackupPreview?> = _backupPreview.asStateFlow()

    /** E3：最近一次恢复的结果（成功/失败、是否需要重启）。 */
    private val _backupRestoreResult = MutableStateFlow<BackupRestoreResult?>(null)
    val backupRestoreResult: StateFlow<BackupRestoreResult?> = _backupRestoreResult.asStateFlow()

    /** 当前预览对应的已解码备份，确认恢复时使用。 */
    private var pendingBackup: BackupFile? = null

    /**
     * 导出备份到用户选的 SAF 文件位置（E2）。
     *
     * 内容 = 设置 + 头像 + 已购清单 + 作品清单 + 白名单内的本地数据文件（历史/书签/校准/元数据等）；
     * DLsite 登录 Cookie **默认不写入**，只有用户明确勾选 [includeCredentials] 才带上。
     * 写入顺序：先在本地临时文件完整生成并回读校验，再写到用户选的位置，最后尽可能回读比对，
     * 避免半成品成为唯一备份。
     */
    fun exportBackup(uri: Uri, includeCredentials: Boolean = false) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val backup = buildBackupFile(
                        includeAppData = true,
                        includeCredentials = includeCredentials,
                    )
                    val validation = BackupStore.validate(backup)
                    if (!validation.compatible) {
                        error(validation.errors.firstOrNull() ?: "生成的备份未通过自校验")
                    }
                    val text = BackupStore.encode(backup)
                    val tmp = File(app.cacheDir, "kiite-backup-export.tmp")
                    try {
                        if (!AtomicFiles.writeText(tmp, text)) error("无法写入临时备份文件")
                        val recheck = BackupStore.validate(BackupStore.decode(tmp.readText()))
                        if (!recheck.compatible) error("临时备份回读校验失败")
                        val bytes = tmp.readBytes()
                        val resolver = app.contentResolver
                        val out = resolver.openOutputStream(uri) ?: error("无法写入所选位置")
                        out.use { it.write(bytes) }
                        // 回读比对：部分 provider 不支持重新打开输入流，此时以写入成功为准
                        val readBack = runCatching {
                            resolver.openInputStream(uri)?.use { it.readBytes() }
                        }.getOrNull()
                        if (readBack != null && !readBack.contentEquals(bytes)) {
                            error("写入后回读内容不一致，请重试")
                        }
                    } finally {
                        runCatching { tmp.delete() }
                    }
                    backup
                }
            }
            outcome.fold(
                { backup ->
                    val dataNote = if (backup.appData.isNotEmpty()) "、" + backup.appData.size + " 类本地数据" else ""
                    val credNote = if (backup.dlsiteCookies.isNotEmpty()) "、登录状态" else "（未含登录状态）"
                    val warnNote = if (backup.manifest.warnings.isNotEmpty()) {
                        "；提示：" + backup.manifest.warnings.joinToString("；")
                    } else {
                        ""
                    }
                    say("备份已导出：设置" + dataNote + credNote + "、" + backup.works.size + " 部作品清单" + warnNote)
                },
                { e -> say("导出失败：" + (e.message ?: "未知错误")) },
            )
        }
    }

    /**
     * 收集整份备份：设置 + 头像（base64）+ DLsite 登录 Cookie + 已购清单 + 作品清单。
     * 导出备份与「一键换机」共用同一份口径，避免两边字段慢慢跑偏；换机时应用数据文件由
     * 传输通道单独复制，所以那边不重复塞进 [BackupFile.appData]（[includeAppData] = false）。
     */
    private suspend fun buildBackupFile(
        includeAppData: Boolean = false,
        includeCredentials: Boolean = true,
    ): BackupFile = withContext(Dispatchers.IO) {
        runCatching {
            val projects = library.scan.value?.projects.orEmpty()
            val localCodes = projects.mapNotNull { dlsiteCodeOf(it)?.uppercase() }.toSet()
            val owned = dlsiteBox.purchases.value.map { it.code.uppercase() }.toSet()
            val downloaded = dlsiteBox.downloadedCodes().map { it.uppercase() }.toSet()
            val map = LinkedHashMap<String, com.kiite.player.data.BackupWork>()
            (owned + downloaded).forEach { c ->
                val title = dlsite.value[c]?.title
                    ?: dlsiteBox.purchases.value.firstOrNull { it.code.equals(c, true) }?.title
                    ?: ""
                map[c] = com.kiite.player.data.BackupWork("dlsite", c, title)
            }
            (localCodes - owned - downloaded).forEach { c ->
                val title = projects.firstOrNull { dlsiteCodeOf(it)?.equals(c, true) == true }?.name ?: ""
                map[c] = com.kiite.player.data.BackupWork("asmr.one", c, title)
            }
            val avatarBase64 = _settings.value.avatarPath?.let { p ->
                runCatching {
                    val f = File(p)
                    if (f.isFile) Base64.encodeToString(f.readBytes(), Base64.NO_WRAP) else null
                }.getOrNull()
            }
            val app = getApplication<Application>()
            val collected = if (includeAppData) {
                AppDataAssets.collectForBackup(app.filesDir)
            } else {
                AppDataAssets.Collected(emptyMap(), emptyList())
            }
            val cookies = if (includeCredentials) {
                runCatching { dlsiteCookiesSnapshot() }.getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
            BackupStore.buildV2(
                exportedAt = System.currentTimeMillis(),
                appVersion = AppInfo.VERSION_NAME,
                settings = _settings.value,
                avatarBase64 = avatarBase64,
                dlsiteCookies = cookies,
                includesCredentials = includeCredentials,
                dlsitePurchases = dlsiteBox.purchases.value,
                works = map.values.toList(),
                appData = collected.appData,
                warnings = collected.warnings,
            )
        }.getOrThrow()
    }

    /**
     * 选择备份文件后先解析、校验并生成预览（E3），不直接写任何本地数据。
     * 真正的恢复在用户确认 [applyBackupImport] 后执行。
     */
    fun prepareBackupImport(uri: Uri) {
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val text = app.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: error("无法读取所选文件")
                    val backup = BackupStore.decode(text)
                    val name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "备份文件"
                    backup to BackupRestore.preview(backup, app.filesDir).copy(sourceName = name)
                }
            }
            outcome.fold(
                { (backup, preview) ->
                    pendingBackup = backup
                    _backupRestoreResult.value = null
                    _backupPreview.value = preview
                },
                { e -> say("无法读取备份：" + (e.message ?: "不是有效的备份文件")) },
            )
        }
    }

    /** 关闭恢复预览（不写入任何数据）。 */
    fun dismissBackupImport() {
        pendingBackup = null
        _backupPreview.value = null
    }

    /** 关闭恢复结果提示。 */
    fun dismissBackupRestoreResult() {
        _backupRestoreResult.value = null
    }

    /**
     * 按预览确认执行恢复：默认 [RestoreMode.MERGE] 只补缺失数据，REPLACE 才覆盖；
     * 设置与头像由 [restoreSettings] 单独决定（合并默认关闭、覆盖默认开启）；
     * 登录 Cookie 默认不写回，只有用户单独确认 [restoreCredentials] 才恢复。
     * 本地数据文件、设置与头像在写入前自动快照，任何一步失败整体回滚。
     */
    fun applyBackupImport(
        mode: RestoreMode,
        restoreCredentials: Boolean,
        restoreSettings: Boolean = BackupRestore.defaultRestoreSettings(mode),
    ) {
        val backup = pendingBackup ?: return
        val preview = _backupPreview.value ?: return
        if (!preview.compatible) return
        pendingBackup = null
        _backupPreview.value = null
        viewModelScope.launch {
            val result = applyBackup(backup, mode, restoreCredentials, restoreSettings)
            _backupRestoreResult.value = result
            if (result.ok) {
                if (result.settingsRestored) _restoredWorks.value = backup.works
                val extra = buildString {
                    append(if (result.settingsRestored) "已恢复设置与 " else "已恢复 ")
                        .append(result.written).append(" 个本地数据文件")
                    if (result.credentialsRestored) append("、登录状态")
                    if (result.needsRestart) append("；重启应用后生效")
                }
                say(extra)
            } else {
                say("恢复失败，已回滚：" + (result.error ?: "未知错误"))
            }
        }
    }

    private suspend fun applyBackup(
        backup: BackupFile,
        mode: RestoreMode,
        restoreCredentials: Boolean,
        restoreSettings: Boolean,
    ): BackupRestoreResult {
        val app = getApplication<Application>()
        val filesDir = app.filesDir
        val oldSettings = _settings.value
        val oldPurchases = dlsiteBox.purchases.value
        val oldWorks = _restoredWorks.value
        val oldCookies = runCatching { dlsiteCookiesSnapshot() }.getOrDefault(emptyMap())
        val avatarFile = File(filesDir, "avatar.jpg")
        val oldAvatarBytes = withContext(Dispatchers.IO) {
            if (avatarFile.isFile) runCatching { avatarFile.readBytes() }.getOrNull() else null
        }
        val plan = withContext(Dispatchers.IO) { BackupRestore.plan(backup, filesDir, mode) }
        val rewriteContext = PathRewriteContext(
            oldRoot = backup.settings.rootPath,
            newRoot = if (restoreSettings) backup.settings.rootPath else oldSettings.rootPath,
            newFilesDir = filesDir.absolutePath,
        )
        val applied = withContext(Dispatchers.IO) {
            runCatching { BackupRestore.applyAppData(backup, filesDir, plan, rewriteContext) }
                .getOrElse { RestoreApplyResult(false, 0, plan.skipped, it.message ?: "写入本地数据失败") }
        }
        if (!applied.ok) {
            return BackupRestoreResult(
                ok = false,
                written = 0,
                skipped = applied.skipped,
                error = applied.error ?: "写入本地数据失败",
                snapshotDir = applied.snapshotDir,
                worksCount = oldWorks.size,
                warnings = applied.warnings + plan.warnings,
            )
        }
        val store = com.kiite.player.data.DlsiteStore(app)
        val snapshotDir = File(applied.snapshotDir ?: File(filesDir, BackupRestore.SNAPSHOT_DIR).absolutePath)
        var settingsSnapshotSaved = false
        try {
            if (restoreSettings) {
                val saved = withContext(Dispatchers.IO) {
                    BackupRestore.snapshotSettingsAndAvatar(filesDir, snapshotDir, oldSettings)
                }
                if (!saved) error("无法保存恢复前的设置与头像快照")
                settingsSnapshotSaved = true
                val restored = BackupRestore.applySettingsAndAvatar(backup, filesDir)
                settingsStore.overwriteAll(restored)
                _settings.value = restored
            }
            val restorePurchases = restoreSettings &&
                (backup.dlsitePurchases.isNotEmpty() || mode == RestoreMode.REPLACE)
            if (restorePurchases) dlsiteBox.restorePurchases(backup.dlsitePurchases)
            var creds = false
            if (restoreCredentials && backup.dlsiteCookies.isNotEmpty()) {
                restoreDlsiteCookies(backup.dlsiteCookies)
                store.saveCookies(backup.dlsiteCookies)
                creds = true
            }
            return BackupRestoreResult(
                ok = true,
                written = applied.written,
                skipped = applied.skipped,
                snapshotDir = applied.snapshotDir,
                settingsRestored = restoreSettings,
                credentialsRestored = creds,
                purchasesCount = if (restorePurchases) backup.dlsitePurchases.size else oldPurchases.size,
                worksCount = if (restoreSettings) backup.works.size else oldWorks.size,
                needsRestart = applied.written > 0,
                warnings = applied.warnings + plan.warnings,
            )
        } catch (e: Exception) {
            withContext(Dispatchers.IO) {
                runCatching { BackupRestore.rollbackAppData(filesDir, snapshotDir) }
            }
            val snapshotSettings = if (settingsSnapshotSaved) {
                withContext(Dispatchers.IO) { BackupRestore.restoreSettingsSnapshot(filesDir, snapshotDir) }
            } else {
                null
            }
            val rollbackSettings = snapshotSettings ?: oldSettings
            runCatching { settingsStore.overwriteAll(rollbackSettings) }
            _settings.value = rollbackSettings
            runCatching { dlsiteBox.restorePurchases(oldPurchases) }
            runCatching {
                clearDlsiteSession()
                restoreDlsiteCookies(oldCookies)
                if (oldCookies.isEmpty()) store.clearCookies() else store.saveCookies(oldCookies)
            }
            if (snapshotSettings == null) {
                runCatching {
                    if (oldAvatarBytes != null) {
                        AtomicFiles.writeBytes(avatarFile, oldAvatarBytes)
                    } else if (avatarFile.exists()) {
                        avatarFile.delete()
                    }
                }
                runCatching { settingsStore.setAvatarPath(oldSettings.avatarPath) }
            }
            return BackupRestoreResult(
                ok = false,
                written = 0,
                skipped = applied.skipped,
                error = e.message ?: "恢复失败",
                snapshotDir = applied.snapshotDir,
                worksCount = oldWorks.size,
                warnings = applied.warnings + plan.warnings,
            )
        }
    }

    // ---------- 一键换机（旧手机 → 新手机） ----------

    private val _transfer = MutableStateFlow<TransferUiState>(TransferUiState.Idle)
    val transfer: StateFlow<TransferUiState> = _transfer.asStateFlow()

    /** 新手机接收时曲库文件的落盘目录（未选时沿用当前曲库根目录）。 */
    private val _transferTarget = MutableStateFlow<String?>(null)
    val transferTarget: StateFlow<String?> = _transferTarget.asStateFlow()

    private var transferJob: Job? = null

    fun setTransferTarget(path: String) {
        _transferTarget.value = path
    }

    /**
     * 旧手机：整理「应用设置 + 内部数据 + 本地曲库文件」，显示配对码等新手机来连。
     *
     * 整个等待/发送都在 [transferJob] 里跑，离开换机页不会中断（可以返回桌面等新手机来连）。
     */
    fun startTransferSend(includeFiles: Boolean) {
        if (transferJob?.isActive == true) return
        val root = _settings.value.rootPath?.let { File(it) }?.takeIf { it.isDirectory }
        if (includeFiles && root == null) {
            say("还没有可用的曲库根目录，先在「曲库与扫描」里选好再换机")
            return
        }
        val app = getApplication<Application>()
        transferJob = viewModelScope.launch {
            // code 为空表示还在整理文件（界面显示「正在整理…」）
            _transfer.value = TransferUiState.SendingReady(
                deviceName = TransferEngine.deviceName(),
                includeFiles = includeFiles,
            )
            try {
                val payload = withContext(Dispatchers.IO) {
                    val backup = buildBackupFile()
                    val files = if (includeFiles) TransferEngine.collectLibraryFiles(root) else emptyList()
                    val appData = TransferEngine.collectAppData(app)
                    val manifest = TransferEngine.buildManifest(
                        backupJson = com.kiite.player.data.BackupStore.encode(backup),
                        deviceName = TransferEngine.deviceName(),
                        appVersion = AppInfo.VERSION_NAME,
                        libraryRoot = root,
                        includeFiles = includeFiles,
                        libraryFiles = files,
                        appData = appData,
                        context = app,
                    )
                    TransferPayload(manifest, files, appData)
                }
                val code = TransferProtocol.randomCode()
                val totalFiles = payload.manifest.files.size + payload.manifest.appData.size
                _transfer.value = TransferUiState.SendingReady(
                    code = code,
                    addresses = TransferEngine.addresses(),
                    deviceName = payload.manifest.deviceName,
                    fileCount = payload.manifest.files.size,
                    bytesTotal = payload.manifest.totalBytes,
                    includeFiles = includeFiles,
                )
                val peer = TransferEngine.serve(
                    payload = payload,
                    code = code,
                    onWaiting = { addrs ->
                        val cur = _transfer.value
                        if (cur is TransferUiState.SendingReady) _transfer.value = cur.copy(addresses = addrs)
                    },
                    onConnected = { name ->
                        _transfer.value = TransferUiState.Running(
                            sending = true,
                            peerName = name,
                            progress = TransferProgress(0L, payload.manifest.totalBytes, 0, totalFiles, ""),
                        )
                    },
                    onProgress = { p ->
                        val cur = _transfer.value
                        if (cur is TransferUiState.Running && cur.sending) _transfer.value = cur.copy(progress = p)
                    },
                )
                _transfer.value = TransferUiState.Sent(peer, totalFiles, payload.manifest.totalBytes)
            } catch (e: CancellationException) {
                _transfer.value = TransferUiState.Idle
                throw e
            } catch (e: Exception) {
                _transfer.value = TransferUiState.Failed(true, e.message ?: "发送失败")
            }
        }
    }

    /** 新手机：在局域网里查找正在等待发送的旧手机（同一 Wi-Fi / 热点 / USB 网络共享均可发现）。 */
    fun startTransferDiscovery() {
        transferJob?.cancel()
        _transfer.value = TransferUiState.Discovering()
        transferJob = viewModelScope.launch {
            try {
                TransferEngine.discover(onFound = { list ->
                    _transfer.value = TransferUiState.Discovering(list, scanning = true)
                })
                val cur = _transfer.value
                if (cur is TransferUiState.Discovering) _transfer.value = cur.copy(scanning = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _transfer.value = TransferUiState.Failed(false, e.message ?: "查找设备失败，可以直接输入地址连接")
            }
        }
    }

    /** 新手机：连接旧手机并接收整包，完成后恢复设置 / 登录态 / 已购 / 作品清单。 */
    fun startTransferReceive(host: String, port: Int, code: String, peerName: String = "旧手机") {
        if (transferJob?.isActive == true) return
        val targetPath = _transferTarget.value ?: _settings.value.rootPath
        val target = targetPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        if (target == null) {
            say("请先选好新手机上保存曲库文件的目录")
            return
        }
        val trimmedCode = code.trim()
        if (trimmedCode.isEmpty()) {
            say("请输入旧手机屏幕上显示的 6 位配对码")
            return
        }
        if (host.isBlank()) {
            say("请输入旧手机的地址")
            return
        }
        val app = getApplication<Application>()
        if (transferJob?.isActive == true) return
        transferJob = viewModelScope.launch {
            val id = downloadBoard.startSession(DownloadTaskKind.TRANSFER, "换机 · $peerName",
                "transfer:${java.util.UUID.randomUUID()}", coroutineContext[kotlinx.coroutines.Job]!!)
            _transfer.value = TransferUiState.Running(
                sending = false,
                peerName = peerName,
                progress = TransferProgress(0L, 0L, 0, 0, "正在连接…"),
            )
            try {
                val result = TransferEngine.receive(
                    host = host.trim(),
                    port = port,
                    code = trimmedCode,
                    deviceName = TransferEngine.deviceName(),
                    libraryRoot = target,
                    filesDir = app.filesDir,
                    onProgress = { p ->
                        val cur = _transfer.value
                        downloadBoard.progress(id, p.bytesDone, p.bytesTotal, p.filesDone, p.filesTotal, p.currentName)
                        if (cur is TransferUiState.Running && !cur.sending) _transfer.value = cur.copy(progress = p)
                    },
                )
                val decoded = withContext(Dispatchers.IO) {
                    if (result.manifest.backupJson.isBlank()) null
                    else runCatching { BackupStore.decode(result.manifest.backupJson) }.getOrNull()
                }
                val validation = decoded?.let { BackupStore.validate(it) }
                var warning = ""
                var restoredWorksCount = 0
                if (decoded != null && validation?.compatible == true) {
                    // 旧机的 rootPath / 头像路径是旧机上的绝对路径：在新机上换成新选的目录。
                    val oldSettings = _settings.value
                    val oldPurchases = dlsiteBox.purchases.value
                    val oldWorks = _restoredWorks.value
                    val oldCookies = runCatching { dlsiteCookiesSnapshot() }.getOrDefault(emptyMap())
                    val avatarFile = File(app.filesDir, "avatar.jpg")
                    val oldAvatar = withContext(Dispatchers.IO) {
                        if (avatarFile.isFile) runCatching { avatarFile.readBytes() }.getOrNull() else null
                    }
                    val store = com.kiite.player.data.DlsiteStore(app)
                    try {
                        val patched = UserDataPaths.rewriteSettings(
                            decoded.settings.copy(rootPath = target.absolutePath),
                            PathRewriteContext(
                                oldRoot = decoded.settings.rootPath,
                                newRoot = target.absolutePath,
                                newFilesDir = app.filesDir.absolutePath,
                            ),
                        )
                        settingsStore.overwriteAll(patched)
                        var restored = patched
                        decoded.avatarBase64?.let { b64 ->
                            val dest = File(app.filesDir, "avatar.jpg")
                            if (!AtomicFiles.writeBytes(dest, Base64.decode(b64, Base64.DEFAULT))) error("头像写入失败")
                            settingsStore.setAvatarPath(dest.absolutePath)
                            restored = restored.copy(avatarPath = dest.absolutePath)
                        }
                        _settings.value = restored
                        clearDlsiteSession()
                        restoreDlsiteCookies(decoded.dlsiteCookies)
                        if (decoded.dlsiteCookies.isEmpty()) store.clearCookies() else store.saveCookies(decoded.dlsiteCookies)
                        dlsiteBox.restorePurchases(decoded.dlsitePurchases)
                        _restoredWorks.value = decoded.works
                        restoredWorksCount = decoded.works.size
                        val rewriteWarnings = withContext(Dispatchers.IO) {
                            UserDataPaths.rewriteInstalledFiles(
                                app.filesDir,
                                PathRewriteContext(
                                    oldRoot = decoded.settings.rootPath,
                                    newRoot = target.absolutePath,
                                    newFilesDir = app.filesDir.absolutePath,
                                ),
                            )
                        }
                        if (rewriteWarnings.isNotEmpty()) warning = rewriteWarnings.joinToString("；")
                    } catch (e: Exception) {
                        // 恢复设置中途失败：本机原有设置 / 头像 / 登录态 / 已购全部回滚，只保留新曲库目录
                        runCatching { settingsStore.overwriteAll(oldSettings) }
                        runCatching { dlsiteBox.restorePurchases(oldPurchases) }
                        _restoredWorks.value = oldWorks
                        runCatching {
                            clearDlsiteSession()
                            restoreDlsiteCookies(oldCookies)
                            if (oldCookies.isEmpty()) store.clearCookies() else store.saveCookies(oldCookies)
                        }
                        runCatching {
                            if (oldAvatar != null) AtomicFiles.writeBytes(avatarFile, oldAvatar)
                            else if (avatarFile.exists()) avatarFile.delete()
                        }
                        runCatching { settingsStore.setAvatarPath(oldSettings.avatarPath) }
                        runCatching { settingsStore.setRootPath(target.absolutePath) }
                        _settings.value = oldSettings.copy(rootPath = target.absolutePath)
                        warning = "旧手机发来的设置恢复失败，已回滚本机设置与登录状态：" + (e.message ?: "未知错误")
                    }
                } else {
                    // 老版本旧机没带备份 JSON，或备份未通过校验：不覆盖本机设置，至少把曲库根目录指到新选的位置
                    settingsStore.setRootPath(target.absolutePath)
                    _settings.value = _settings.value.copy(rootPath = target.absolutePath)
                    warning = when {
                        decoded != null -> "旧手机发来的设置未通过校验（" +
                            (validation?.errors?.firstOrNull() ?: "格式不识别") +
                            "），已跳过设置恢复，仅保留本机设置并把曲库目录设为 " + target.absolutePath
                        result.manifest.backupJson.isNotBlank() -> "旧手机发来的设置无法解析，已跳过设置恢复，仅保留本机设置并把曲库目录设为 " + target.absolutePath
                        else -> ""
                    }
                }
                downloadBoard.complete(id, listOf(target.absolutePath))
                _transfer.value = TransferUiState.Received(
                    peerName = result.manifest.deviceName.ifBlank { peerName },
                    filesWritten = result.filesWritten,
                    skipped = result.skippedFiles,
                    bytes = result.bytesWritten,
                    works = restoredWorksCount,
                    targetRoot = target.absolutePath,
                    warning = warning,
                )
            } catch (e: CancellationException) {
                _transfer.value = TransferUiState.Idle
                throw e
            } catch (e: Exception) {
                downloadBoard.fail(id, com.kiite.player.core.DownloadErrors.classify(e.message))
                _transfer.value = TransferUiState.Failed(false, e.message ?: "接收失败")
            }
        }
    }

    /** 停止等待 / 停止查找 / 结束一次换机回到空闲。 */
    fun cancelTransfer() {
        transferJob?.cancel()
        transferJob = null
        _transfer.value = TransferUiState.Idle
    }

    /**
     * 接收完成后的「重启应用」：内部数据文件（书签/进度/历史/标签等）已经换成旧机的了，
     * 但内存里还是旧值，必须重启才会重新加载。先用 AlarmManager 排好启动 Intent 再杀进程。
     */
    fun restartApp() {
        val ctx = getApplication<Application>()
        val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: return
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val pi = android.app.PendingIntent.getActivity(
            ctx,
            20261218,
            intent,
            android.app.PendingIntent.FLAG_CANCEL_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val am = ctx.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager
        am.set(android.app.AlarmManager.ELAPSED_REALTIME, android.os.SystemClock.elapsedRealtime() + 700L, pi)
        android.os.Process.killProcess(android.os.Process.myPid())
    }

    /** 按导入的作品清单逐个补下（已在本机曲库里的跳过）。 */
    fun startRecoveryDownload() {
        if (_restrictedMode.value) {
            restrictedHint()
            return
        }
        val works = _restoredWorks.value
        if (works.isEmpty()) {
            say("没有可恢复的作品清单，请先导入备份")
            return
        }
        viewModelScope.launch {
            var done = 0
            var skipped = 0
            var failed = 0
            val local = library.scan.value?.projects.orEmpty()
                .mapNotNull { it.code?.uppercase() }
                .toSet()
            for (w in works) {
                val code = w.code.uppercase()
                if (code in local) {
                    skipped++
                    continue
                }
                setBusy("recover", "恢复下载：" + code)
                val ok = if (w.source == "dlsite") recoverDlsite(code) else recoverAsmrOne(code)
                if (ok) done++ else failed++
            }
            setBusy("recover", null)
            say("批量恢复完成：成功 " + done + "，跳过已有 " + skipped + "，失败 " + failed)
        }
    }

    /** 等 DLsite 单部作品下载结束；成功落盘才返回 true。 */
    private suspend fun recoverDlsite(code: String): Boolean {
        val key = code.trim().uppercase()
        val r = downloadBoard.submit(
            kind = DownloadTaskKind.DLSITE,
            title = "DLsite · " + key,
            dedupeKey = "dlsite:" + key,
            spec = DownloadJobSpec.DlsiteOwned(key),
        )
        return awaitTaskTerminal(r.task.id, r.added)
    }

    /** 用编号在 asmr.one 搜到作品后整部下载；成功才返回 true。 */
    private suspend fun recoverAsmrOne(code: String): Boolean {
        val work = withContext(Dispatchers.IO) {
            runCatching {
                com.kiite.player.data.AsmrOneClient.search(code).getOrThrow().first.firstOrNull()
            }.getOrNull()
        } ?: return false
        val title = work.title ?: work.sourceId ?: ("#" + work.id)
        val r = downloadBoard.submit(
            kind = DownloadTaskKind.ASMRONE,
            title = "asmr.one · " + title,
            dedupeKey = asmrTaskKey(work),
            spec = DownloadJobSpec.AsmrOne(work),
        )
        return awaitTaskTerminal(r.task.id, r.added)
    }

    /** 等任务到终态：完成 true；失败/取消/超时 false。重复提交时按已有任务状态判断。 */
    private suspend fun awaitTaskTerminal(taskId: String, added: Boolean): Boolean {
        if (!added) {
            // 已存在的任务（已完成/下载中/暂停）不再重复下载：批量恢复只把「已完成」算成功
            return downloadBoard.find(taskId)?.status == com.kiite.player.core.DownloadTaskStatus.COMPLETED
        }
        var guard = 0
        while (guard < 3600) {
            when (downloadBoard.find(taskId)?.status) {
                com.kiite.player.core.DownloadTaskStatus.COMPLETED -> return true
                com.kiite.player.core.DownloadTaskStatus.FAILED,
                com.kiite.player.core.DownloadTaskStatus.CANCELLED,
                null,
                -> return false
                else -> Unit
            }
            delay(500)
            guard++
        }
        return false
    }


    // ---------- 分级 / 自定义标签 / 作品元数据（WorkMetaController） ----------

    /**
     * 作品级手工数据全部交给 [WorkMetaController]：
     * 它们都以作品为键、存在 App 自己的 JSON 里，与播放状态和扫描结果无关。
     */
    private val works: WorkMetaController = WorkMetaController(
        app = app,
        dlsiteCodeOfProject = { dlsiteCodeOf(it) },
        dlsiteWorkOf = { code -> dlsite.value[code] },
        notify = { say(it) },
        emitUndo = { req -> viewModelScope.launch { _undo.emit(req) } },
    )

    val manualRatings: StateFlow<Map<String, String>> = works.manualRatings
    val manualTags: StateFlow<Map<String, List<String>>> = works.manualTags
    val workMeta: StateFlow<Map<String, com.kiite.player.data.WorkMeta>> = works.workMeta

    fun loadRatings() = works.loadRatings()

    fun ratingOf(project: ProjectEntry): com.kiite.player.core.WorkRating = works.ratingOf(project)

    fun setRating(project: ProjectEntry, rating: com.kiite.player.core.WorkRating) =
        works.setRating(project, rating)

    fun setRatingsBatch(targets: List<ProjectEntry>, rating: com.kiite.player.core.WorkRating) =
        works.setRatingsBatch(targets, rating)

    fun loadTags() = works.loadTags()

    fun tagsOf(project: ProjectEntry): List<String> = works.tagsOf(project)

    fun setTags(project: ProjectEntry, tags: List<String>) = works.setTags(project, tags)

    fun loadWorkMeta() = works.loadWorkMeta()

    fun workMetaOf(project: ProjectEntry): com.kiite.player.data.WorkMeta = works.workMetaOf(project)

    fun setWorkTitle(project: ProjectEntry, name: String) = works.setWorkTitle(project, name)

    /** 自定义作品名（null 表示没有自定义，按原规则显示）。 */
    fun workTitleOf(project: ProjectEntry): String? =
        works.workMetaOf(project).title.takeIf { it.isNotBlank() }
            ?: dlsiteOf(project.path)?.title?.takeIf { it.isNotBlank() }

    /**
     * 播放页曲目卡用：按曲目路径找到它所属的作品。
     *
     * 曲目卡的「爱心」是**作品级**收藏（和曲库里长按作品收藏的是同一份数据），
     * 所以这里必须拿到 [ProjectEntry]，只按曲目路径标记是没法复用那份收藏的。
     * 扫描还没完成时返回 null，界面就不画爱心（而不是画一个点了没反应的）。
     */
    fun projectOfTrackPath(track: TrackEntry): ProjectEntry? {
        val scan = library.scan.value ?: return null
        // 曲目可能在「作品/章节」的子目录里，直接按曲目路径查项目永远查不到，
        // 要先按目录层级回到项目根（曲库列表的归并逻辑也是这么算的）
        val root = com.kiite.player.core.ProjectGrouper.projectRootOf(scan.rootPath, track.folderPath)
        return projectOf(root) ?: projectOf(track.folderPath)
    }

    fun isFavorite(project: ProjectEntry): Boolean = works.isFavorite(project)

    fun setFavorite(project: ProjectEntry, favorite: Boolean) = works.setFavorite(project, favorite)

    /** 批量收藏（可整批撤销，见 WorkMetaController.setFavoritesBatch）。 */
    fun setFavoritesBatch(targets: List<ProjectEntry>, favorite: Boolean) =
        works.setFavoritesBatch(targets, favorite)

    fun setSynopsis(project: ProjectEntry, text: String) = works.setSynopsis(project, text)

    fun clearWorkTitle(project: ProjectEntry) = works.clearWorkTitle(project)

    fun clearSynopsis(project: ProjectEntry) = works.clearSynopsis(project)

    /**
     * 解析后的标题与来源：手动编辑 > DLsite 抓取 > 文件夹名。
     * 与 [MetadataPriority] 同一份规则，界面用它展示来源。
     */
    fun resolvedTitle(project: ProjectEntry): com.kiite.player.core.MetaField<String> =
        com.kiite.player.core.MetadataPriority.title(
            workMetaOf(project).title,
            dlsiteOf(project.path)?.title,
            project.name,
        )

    /** 解析后的简介与来源；手写与 DLsite 都为空时返回 null。 */
    fun resolvedSynopsis(project: ProjectEntry): com.kiite.player.core.MetaField<String>? =
        com.kiite.player.core.MetadataPriority.synopsis(
            workMetaOf(project).synopsis,
            dlsiteOf(project.path)?.synopsis,
        )

    // ---------- 系列（组曲） ----------

    fun seriesOf(project: ProjectEntry): String = works.seriesOf(project)

    fun setSeries(project: ProjectEntry, series: String) = works.setSeries(project, series)

    /** 全库用过的系列名，供筛选与按系列浏览。 */
    fun knownSeries(): List<String> = works.knownSeries()

    // ---------- 智能收藏（智能集合） ----------

    /** 把「关键词 + 标签 + 收藏 + 分级」的筛选组合存成命名集合，存的是条件不是作品清单。 */
    private val smartCollectionStore = com.kiite.player.data.SmartCollectionStore(app)
    private val _smartCollections =
        MutableStateFlow<List<com.kiite.player.data.SmartCollection>>(emptyList())
    val smartCollections: StateFlow<List<com.kiite.player.data.SmartCollection>> =
        _smartCollections.asStateFlow()

    fun loadSmartCollections() {
        _smartCollections.value = smartCollectionStore.load()
    }

    fun saveSmartCollection(
        name: String,
        query: String,
        tag: String?,
        onlyFavorite: Boolean,
        rating: Int?,
    ) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val entry = com.kiite.player.data.SmartCollection(
            id = java.util.UUID.randomUUID().toString(),
            name = clean,
            query = query.trim(),
            tag = tag?.takeIf { it.isNotBlank() },
            onlyFavorite = onlyFavorite,
            rating = rating,
            createdAtMs = System.currentTimeMillis(),
        )
        // 同名覆盖：改条件比留两份同名集合更符合直觉
        val list = _smartCollections.value.filterNot { it.name == clean } + entry
        _smartCollections.value = list.sortedBy { it.createdAtMs }
        smartCollectionStore.save(list)
        say("已保存智能收藏「" + clean + "」")
    }

    fun deleteSmartCollection(id: String) {
        val list = _smartCollections.value.filterNot { it.id == id }
        _smartCollections.value = list
        smartCollectionStore.save(list)
    }

    // ---------- 曲库搜索历史 ----------

    /**
     * 最近用过的搜索词（最近优先，最多 [searchHistoryMax] 条）。
     *
     * 只在「用户确实按了搜索 / 从搜索结果里打开了东西」时记录，不在每次 `onValueChange` 时记 ——
     * 否则输入「雨」到「雨音と珈琲」的每一个前缀都会进历史，列表立刻变成垃圾。
     */
    private val searchHistoryStore = com.kiite.player.data.SearchHistoryStore(app)
    /** 历史条数上限：多到不需要翻，少到不会淹掉搜索结果。 */
    private val searchHistoryMax = 20
    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    fun loadSearchHistory() {
        _searchHistory.value = searchHistoryStore.load()
    }

    /** 记一条搜索词：同词去重（忽略大小写与首尾空白），最近一次排最前，超上限截断。 */
    fun recordSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val list = (_searchHistory.value.filterNot { it.equals(clean, ignoreCase = true) } + clean)
        val capped = list.takeLast(searchHistoryMax).reversed()
        _searchHistory.value = capped
        searchHistoryStore.save(capped)
    }

    fun removeSearch(query: String) {
        val list = _searchHistory.value.filterNot { it.equals(query, ignoreCase = true) }
        _searchHistory.value = list
        searchHistoryStore.save(list)
    }

    fun clearSearchHistory() {
        _searchHistory.value = emptyList()
        searchHistoryStore.save(emptyList())
    }

    // ---------- 音效（EQ / 低音 / 环绕 / 响度） ----------

    private val _audioFx = MutableStateFlow(com.kiite.player.core.AudioFxSettings.DEFAULT)
    val audioFx: StateFlow<com.kiite.player.core.AudioFxSettings> = _audioFx.asStateFlow()

    /**
     * 应用音效：立即推给播放服务（挂在 audioSessionId 上，只影响输出），
     * 同时持久化；关掉总开关时服务会整体释放效果器，**源文件永远不被修改**。
     */
    fun applyAudioFx(fx: com.kiite.player.core.AudioFxSettings) {
        val s = com.kiite.player.core.AudioFx.sanitize(fx)
        _audioFx.value = s
        viewModelScope.launch {
            settingsStore.setEqEnabled(s.enabled)
            settingsStore.setEqGains(com.kiite.player.core.AudioFx.encodeGains(s.gains))
            settingsStore.setEqBass(s.bassBoost)
            settingsStore.setEqVirtualizer(s.virtualizer)
            settingsStore.setEqLoudness(s.loudnessGainMb)
        }
        com.kiite.player.playback.PlaybackService.applyAudioFx(s)
    }

    fun setEpisodeName(project: ProjectEntry, trackPath: String, name: String) =
        works.setEpisodeName(project, trackPath, name)

    fun toggleEpisodeHidden(project: ProjectEntry, trackPath: String) =
        works.toggleEpisodeHidden(project, trackPath)

    fun visibleEpisodes(project: ProjectEntry, tracks: List<TrackEntry>): List<TrackEntry> =
        works.visibleEpisodes(project, tracks)

    fun episodeTitle(project: ProjectEntry, track: TrackEntry): String =
        works.episodeTitle(project, track)

    /** 整章播放：把这一章（未隐藏的）曲目作为队列。 */
    fun playChapter(project: ProjectEntry, chapterPath: String) {
        val all = tracksOfProject(project.path)
        val eps = visibleEpisodes(project, all).filter { it.folderPath == chapterPath }
        eps.firstOrNull()?.let { playTrack(it, eps) }
            ?: say("这一章没有可播放的曲目")
    }

    /** 全库用过的自定义标签，供筛选与推荐。 */
    fun knownCustomTags(): List<String> = works.knownCustomTags()

    fun setSortMode(mode: String) = viewModelScope.launch { settingsStore.setSortMode(mode) }
    fun setSortAsc(asc: Boolean) = viewModelScope.launch { settingsStore.setSortAsc(asc) }

    // ---------- 首页 → 曲库的跨页意图 ----------

    private val _libraryIntent = MutableStateFlow<LibraryIntent?>(null)

    /**
     * 首页入口带过去的一次性条件（排序 / 搜索词 / 社团 / 声优 / 指定作品）。
     *
     * 曲库消费一次就清空：否则下次点底部「曲库」还会被上一轮的社团筛选套住，
     * 看起来就像「曲库里少了一半作品」。
     */
    val libraryIntent: StateFlow<LibraryIntent?> = _libraryIntent.asStateFlow()

    fun requestLibrary(intent: LibraryIntent = LibraryIntent()) {
        _libraryIntent.value = intent
    }

    fun consumeLibraryIntent() {
        _libraryIntent.value = null
    }

    /**
     * 只摘掉「打开某部作品」这一项。
     *
     * 打开详情发生在上层（LibraryContent），排序与筛选要等列表那层设置，
     * 若整条意图留到那时再消费，`projectPath` 会被重复执行一次 ——
     * 用户从详情返回列表，立刻又被弹回详情。
     */
    fun clearLibraryProjectIntent() {
        _libraryIntent.value = _libraryIntent.value?.copy(projectPath = null)
    }

    fun dlsiteLogout() = dlsiteBox.logout()

    /** 按项目识别一次 DLsite 信息。 */
    fun fetchDlsite(projectPath: String) {
        val code = dlsiteOfCode(projectPath) ?: run { say("这个项目没有识别到 RJ 编号"); return }
        dlsiteBox.fetchOne(code)
    }

    /** 只重新抓取封面（不覆盖已抓到的标题/标签/声优等信息）。 */
    fun retryDlsiteCover(projectPath: String) {
        val code = dlsiteOfCode(projectPath) ?: run { say("这个项目没有识别到 RJ 编号"); return }
        dlsiteBox.retryCover(code)
    }

    // ---------- 曲库（转发到 LibraryController） ----------

    /**
     * 受限模式：未授予「所有文件访问」时暂停本地扫描/选目录/下载落盘，在线与设置功能照常。
     * 初值直接按当前权限判定，避免冷启动时等 AppRoot 的 LaunchedEffect 晚一拍导致误触发扫描。
     */
    private val _restrictedMode = MutableStateFlow(
        !com.kiite.player.util.Permissions.hasAllFilesAccess(getApplication()),
    )
    val restrictedMode: StateFlow<Boolean> = _restrictedMode.asStateFlow()

    private fun restrictedHint() {
        say("受限模式：未授予「所有文件访问」，该操作需要授权；在线浏览、收藏、账号与设置仍可用")
    }

    fun setRestrictedMode(enabled: Boolean) {
        val was = _restrictedMode.value
        _restrictedMode.value = enabled
        if (enabled) {
            cancelScan()
        } else if (was) {
            // 授权后回到应用：本地扫描自动恢复
            val s = _settings.value
            if (s.rootPath != null) rescan()
        }
    }

    fun setRoot(path: String?) {
        if (_restrictedMode.value) {
            restrictedHint()
            return
        }
        viewModelScope.launch {
            settingsStore.setRootPath(path)
            if (path == null) library.clear() else library.rescan()
        }
    }

    fun rescan() {
        if (_restrictedMode.value || !com.kiite.player.util.Permissions.hasAllFilesAccess(getApplication())) {
            if (_restrictedMode.value) restrictedHint()
            return
        }
        library.rescan()
    }

    /** 取消进行中的扫描：已扫描到的部分丢弃，原有曲库保持不变。 */
    fun cancelScan() = library.cancelScan()

    fun selectProject(path: String?) = library.selectProject(path)

    fun tracksOf(folderPath: String?): List<TrackEntry> = library.tracksOf(folderPath)

    fun tracksOfProject(projectPath: String): List<TrackEntry> = library.tracksOfProject(projectPath)

    /**
     * 曲库移除作品。选了「删除本地文件」时顺带停掉正在播的这一部并摘掉队列条目，
     * 否则播放器会拿着已不存在的路径继续播。
     */
    fun deleteProject(projectPath: String, deleteFiles: Boolean) {
        val paths = projectMediaPaths(projectPath)
        library.deleteProject(projectPath, deleteFiles) { ok ->
            if (ok && deleteFiles) removeDeletedMedia(paths)
        }
    }

    private fun projectMediaPaths(path: String) = library.tracksOfProject(path).flatMap { it.altPaths + it.path }.toSet()

    private fun removeDeletedMedia(paths: Set<String>) {
        if (playback.currentTrack.value?.path in paths) stop()
        playback.queueRemovePaths(paths)
    }

    fun restoreProject(projectPath: String) = library.restoreProject(projectPath)

    /**
     * 曲库批量移除（批量栏的「删除」）。
     *
     * 和单条一样要顺带清理播放队列；区别是曲目清单**先算好**再动手 ——
     * 删除成功后 `tracksOfProject` 对已移除的作品已经返回空，事后再查就拿不到路径了。
     */
    fun deleteProjects(
        projectPaths: Collection<String>,
        deleteFiles: Boolean,
        onResult: (removed: Set<String>, failures: List<com.kiite.player.domain.BatchDeleteFailure>) -> Unit = { _, _ -> },
    ) {
        val tracksByProject = projectPaths.associateWith(::projectMediaPaths)
        var failures: List<com.kiite.player.domain.BatchDeleteFailure> = emptyList()
        library.deleteProjects(
            projectPaths.toSet(),
            deleteFiles,
            onDone = done@{ removed ->
                val gone = removed.flatMap { tracksByProject[it].orEmpty() }.toSet()
                if (deleteFiles && gone.isNotEmpty()) removeDeletedMedia(gone)
                // 只移出索引的批量删除可一键撤销（本地文件一直在）；删文件的不可撤销
                if (!deleteFiles && removed.isNotEmpty()) {
                    viewModelScope.launch {
                        _undo.emit(
                            UndoRequest("已从曲库移出 " + removed.size + " 部作品（本地文件保留）") {
                                library.restoreProjects(removed)
                            },
                        )
                    }
                }
                onResult(removed, failures)
            },
            onFailed = { list -> failures = list },
        )
    }

    /** 批量把选中的作品加入播放队列，并给一条「撤销」补救。 */
    fun addProjectsToQueue(projectPaths: Collection<String>) {
        val tracks = projectPaths.flatMap { library.tracksOfProject(it) }
        if (tracks.isEmpty()) {
            say("没有可加入队列的曲目")
            return
        }
        playback.queueAddAll(tracks)
    }

    /** 某个总项目里未解压的压缩包。 */
    fun archivesOfProject(projectPath: String): List<com.kiite.player.core.ArchiveEntry> =
        library.archivesOfProject(projectPath)

    /** 解压 zip 并重新扫描。 */
    fun extractArchive(archivePath: String) = library.extractArchive(archivePath)

    /** 项目内的章节分组：章节 → 该章节的曲目。 */
    fun chaptersOf(project: ProjectEntry): List<Pair<ChapterEntry, List<TrackEntry>>> =
        library.chaptersOf(project)

    // ---------- 播放（转发到 PlaybackController） ----------

    /**
     * 播放一首。
     * @param startAtMs 指定起始位置（书签跳转、历史续播用）；null 时回落到「上次看到哪儿」。
     */
    fun playTrack(track: TrackEntry, queue: List<TrackEntry> = emptyList(), startAtMs: Long? = null) =
        playback.playTrack(track, queue, startAtMs)

    /** 阶段 1 debug 入口：asmr.one 公开作品（guest 流）→ 选轨 → 远端队列播放。 */
    fun debugPlayAsmr(workId: Long) {
        viewModelScope.launch {
            val result = runCatching { com.kiite.player.playback.RemotePlaybackRuntime.buildAsmrQueue(workId) }
            result.onSuccess { descriptors ->
                if (descriptors.isEmpty()) {
                    say("asmr.one 作品 $workId 没有可选音频")
                } else {
                    playback.playRemote(descriptors, 0)
                    say("开始播放 asmr.one：${descriptors.first().title}（${descriptors.size} 首）")
                }
            }.onFailure { e ->
                say("asmr.one 播放准备失败：" + (e.message ?: e.javaClass.simpleName))
            }
        }
    }

    /** 阶段 1 debug 入口：DLsite 已购音声（需应用内登录 DLsite）→ 签名 ziptree → 选轨播放。 */
    fun debugPlayDlsiteFirst() {
        viewModelScope.launch {
            val result = runCatching { com.kiite.player.playback.RemotePlaybackRuntime.buildDlsiteQueue() }
            result.onSuccess { descriptors ->
                if (descriptors.isEmpty()) {
                    say("DLsite 已购音声里没有可选音频")
                } else {
                    playback.playRemote(descriptors, 0)
                    say("开始播放 DLsite Play：${descriptors.first().title}（${descriptors.size} 首，优化版音质）")
                }
            }.onFailure { e ->
                say("DLsite Play 播放准备失败：" + (e.message ?: e.javaClass.simpleName))
            }
        }
    }

    // ---------- 阶段 2：云端详情 / 本机收藏 / 在线播放 ----------

    // ---------- 阶段 4：云端发现 / 探索 / 统一收藏 ----------

    fun loadCloudHomeFeed() = cloudCatalog.loadHomeFeed()

    fun openCloudExplore(
        source: com.kiite.player.core.CloudSource,
        query: String = "",
        sort: String = "",
        subtitleOnly: Boolean = false,
        ascending: Boolean = false,
        tagId: Long? = null,
        circleId: Long? = null,
        vaId: String? = null,
        tagName: String? = null,
        circleName: String? = null,
        vaName: String? = null,
    ) = cloudCatalog.openExplore(
        source, query, sort, subtitleOnly, ascending, tagId, circleId, vaId, tagName, circleName, vaName,
    )

    fun loadMoreCloudExplore() = cloudCatalog.loadMoreExplore()

    fun loadCloudExploreFacets(force: Boolean = false) = cloudCatalog.loadExploreFacets(force)

    fun closeCloudExplore() {
        // 保持已加载列表，仅在下次打开时由 openCloudExplore 重置
    }

    fun refreshAsmrFavorites() = cloudFavorites.refreshAsmr()

    /** 曲库页的在线收藏静默刷新（asmr.one 喜欢歌单；无登录态时直接返回）。 */
    fun refreshCloudShelf() = cloudFavorites.refreshAsmr()

    fun loginAsmrAccount(name: String, password: String) = cloudFavorites.loginAsmr(name, password)

    fun logoutAsmrAccount() = cloudFavorites.logoutAsmr()

    fun selectAsmrPlaylist(playlistId: String) = cloudFavorites.selectAsmrPlaylist(playlistId)

    fun toggleAsmrLiked(work: com.kiite.player.core.CloudWork) = cloudFavorites.toggleLiked(work)

    fun setAsmrRating(work: com.kiite.player.core.CloudWork, rating: Int?) = cloudFavorites.setRating(work, rating)

    fun setAsmrProgress(work: com.kiite.player.core.CloudWork, progress: com.kiite.player.core.AsmrProgress?) =
        cloudFavorites.setProgress(work, progress)

    suspend fun asmrPlaylistsContaining(work: com.kiite.player.core.CloudWork): Set<String> =
        cloudFavorites.playlistsContaining(work)

    fun addAsmrToPlaylist(playlistId: String, work: com.kiite.player.core.CloudWork) =
        cloudFavorites.addToPlaylist(playlistId, work)

    fun removeAsmrFromPlaylist(playlistId: String, work: com.kiite.player.core.CloudWork) =
        cloudFavorites.removeFromPlaylist(playlistId, work)

    fun refreshDlsiteWishlist() = cloudFavorites.refreshDlsite()

    fun applyCloudR18Filter() {
        cloudFavorites.applyR18FilterToCached()
        cloudCatalog.loadHomeFeed()
    }

    fun openCloudDetail(source: com.kiite.player.core.CloudSource, id: String) {
        com.kiite.player.data.AppLog.log("打开云端详情：" + source.name + " " + id)
        when (source) {
            com.kiite.player.core.CloudSource.ASMR_ONE -> {
                // 详情页的音质开关每次打开都从「原流」开始
                com.kiite.player.playback.RemotePlaybackRuntime.lowQualityPreferred = false
                id.toLongOrNull()?.let { cloudCatalog.loadAsmr(it) }
            }
            com.kiite.player.core.CloudSource.DLSITE -> cloudCatalog.loadDlsite(id)
            com.kiite.player.core.CloudSource.LOCAL -> Unit
        }
    }

    /** 重新加载当前远端曲目的字幕。 */
    fun retryRemoteSubtitle() = cloudSubtitles.retry()

    fun retryCloudDetail(lowQuality: Boolean = false) {
        val current = cloudCatalog.detail.value
        when (current.source) {
            com.kiite.player.core.CloudSource.ASMR_ONE -> {
                com.kiite.player.playback.RemotePlaybackRuntime.lowQualityPreferred = lowQuality
                current.id?.toLongOrNull()?.let { cloudCatalog.loadAsmr(it, lowQuality, force = true) }
            }
            com.kiite.player.core.CloudSource.DLSITE -> current.id?.let { cloudCatalog.loadDlsite(it, force = true) }
            else -> Unit
        }
    }

    /** 切换 asmr.one 播放音质：只改变播放解析时用 lowStreamUrl 还是 streamUrl，不重选音轨、不重载详情。 */
    fun setAsmrLowQuality(lowQuality: Boolean) {
        com.kiite.player.data.AppLog.log("切换 asmr.one 音质：" + if (lowQuality) "省流优先" else "原始音质")
        com.kiite.player.playback.RemotePlaybackRuntime.lowQualityPreferred = lowQuality
    }

    fun reloadAsmrDetail(lowQuality: Boolean) {
        setAsmrLowQuality(lowQuality)
        cloudCatalog.detail.value.id?.toLongOrNull()?.let { cloudCatalog.loadAsmr(it, lowQuality) }
    }

    fun toggleLocalFavorite(work: com.kiite.player.core.CloudWork) {
        val (next, added) = runCatching { localFavoriteStore.toggle(work) }.getOrElse { e ->
            say("本机收藏保存失败：" + (e.message ?: e.javaClass.simpleName))
            return
        }
        _localFavorites.value = next
        say(if (added) "已加入本机收藏" else "已取消本机收藏")
    }

    /** 云端作品封面兜底：网络封面 → 本地曲库项目封面/自选头图 → DLsite 封面缓存。 */
    fun resolveCloudWorkCover(work: com.kiite.player.core.CloudWork): String? {
        work.coverUrl?.takeIf { it.isNotBlank() }?.let { return it }
        val code = work.sourceId.trim().uppercase()
        if (code.isNotEmpty()) {
            val project = library.scan.value?.projects?.firstOrNull { p ->
                val localCode = (p.code ?: dlsiteCodeOf(p) ?: dlsiteCodeFor(p.path))?.trim()?.uppercase()
                localCode == code
            }
            if (project != null) {
                dlsiteCoverOf(project.path)?.takeIf { java.io.File(it).isFile }?.let { return it }
                project.coverPath?.takeIf { java.io.File(it).isFile }?.let { return it }
            }
            if (work.source == com.kiite.player.core.CloudSource.DLSITE) {
                dlsiteCoverOfCode(code)?.let { return it }
            }
        }
        return null
    }

    /** 云端作品在本地曲库已有同编号作品时返回（本地项目 + 可播放曲目），否则 null。 */
    /** 从已加载的收藏 / 发现 / 搜索缓存里反查作品，详情页可先渲染默认页面不必干等网络。 */
    fun knownCloudWork(source: com.kiite.player.core.CloudSource, id: String): com.kiite.player.core.CloudWork? {
        val key = id.trim()
        val norm = if (source == com.kiite.player.core.CloudSource.DLSITE) {
            com.kiite.player.core.CloudKeys.normalizeDlsiteCode(key) ?: key.uppercase()
        } else key
        fun match(w: com.kiite.player.core.CloudWork): Boolean = w.source == source && (
            w.sourceId.equals(norm, ignoreCase = true) ||
                (source == com.kiite.player.core.CloudSource.ASMR_ONE && w.numericId?.toString() == norm)
            )
        fun find(list: List<com.kiite.player.core.CloudWork>): com.kiite.player.core.CloudWork? = list.firstOrNull(::match)
        val fav = cloudFavoritesState.value
        val resolved = find(fav.asmrFavoriteWorks)
            ?: find(fav.asmrWorks)
            ?: find(localFavorites.value.map { it.work })
            ?: find(fav.dlsiteWorks.map { it.work })
            ?: find(cloudHomeFeed.value.asmr)
            ?: find(cloudHomeFeed.value.dlsite)
            ?: find(cloudExplore.value.items)
        return resolved
    }

    fun localProjectForCloudWork(work: com.kiite.player.core.CloudWork): Pair<ProjectEntry, List<TrackEntry>>? {
        val code = work.sourceId.trim().uppercase().takeIf { it.isNotEmpty() } ?: return null
        val result = library.scan.value ?: return null
        val project = result.projects.firstOrNull { p ->
            val localCode = (dlsiteCodeOf(p) ?: dlsiteCodeFor(p.path))?.trim()?.uppercase()
            localCode == code
        } ?: return null
        val all = library.tracksOfProject(project.path)
        val visible = visibleEpisodes(project, all).ifEmpty { all }
        return if (visible.isEmpty()) null else project to visible
    }

    private fun cloudLocalTitleMatches(localTitle: String, cloudTitle: String): Boolean {
        val a = localTitle.trim().lowercase()
        val b = cloudTitle.trim().lowercase()
        if (a.isEmpty() || b.isEmpty()) return false
        return a == b || a.contains(b) || b.contains(a)
    }

    /**
     * 云端详情 / 在线收藏点播放：本地已有同编号作品时直接播放本地资源，不再走在线流。
     * [indexFallback] 为 false 时用于特典单曲：本地找不到同名曲目就回退到在线流。
     */
    fun playCloudOrLocal(
        work: com.kiite.player.core.CloudWork,
        tracks: List<com.kiite.player.core.CloudTrack>,
        startIndex: Int = 0,
        lowQuality: Boolean = false,
        indexFallback: Boolean = true,
    ) {
        val localTracks = localProjectForCloudWork(work)?.second.orEmpty()
        if (localTracks.isNotEmpty()) {
            val cloudTrack = tracks.getOrNull(startIndex)
            val matched = cloudTrack?.let { ct ->
                localTracks.indexOfFirst { lt -> cloudLocalTitleMatches(lt.baseName, ct.title) }
            } ?: -1
            val idx = when {
                matched >= 0 -> matched
                indexFallback -> startIndex.coerceIn(0, localTracks.lastIndex)
                else -> -1
            }
            if (idx >= 0) {
                com.kiite.player.data.AppLog.log("云端作品本地已有，改播本地：" + work.title + " → " + localTracks[idx].baseName)
                val queue = if (!indexFallback) listOf(localTracks[idx]) else localTracks
                playTrack(localTracks[idx], queue)
                say("本地已有该作品，正在播放本地版本")
                return
            }
            // 作品已在本地，但这一首（通常是特典单曲）没有匹配到本地文件
            say("本地已有该作品，但未找到对应的特典曲目")
            return
        }
        say("该作品尚未下载到本机，下载并解压入库后才能播放")
    }

    fun playCloudTracks(
        work: com.kiite.player.core.CloudWork,
        tracks: List<com.kiite.player.core.CloudTrack>,
        startIndex: Int = 0,
        lowQuality: Boolean = false,
    ) {
        // 真实播放由 RemoteStreamResolver 重新拉树并选择 streamUrl / lowStreamUrl，
        // 这里把详情页当前的省流开关同步过去，否则播放器永远按原流解析。
        com.kiite.player.playback.RemotePlaybackRuntime.lowQualityPreferred = lowQuality
        com.kiite.player.data.AppLog.log(
            "在线播放：" + work.title + " · " + tracks.size + " 首 · 起始 " + startIndex +
                " · 音质=" + if (lowQuality) "省流优先" else "原流",
        )
        val descriptors = com.kiite.player.playback.RemotePlaybackRuntime.descriptorsFor(work, tracks)
        if (descriptors.isEmpty()) {
            say("没有可播放的云端曲目")
            return
        }
        cloudSubtitles.setRefs(
            tracks.mapNotNull { track -> track.subtitleRef?.let { ref -> track.stableKey to ref } }.toMap(),
        )
        playback.playRemote(descriptors, startIndex.coerceIn(0, descriptors.size - 1))
    }

    /** 云端作品只播放已下载到本机的版本；未下载时给出明确下载提示。 */
    fun quickPlayCloudWork(work: com.kiite.player.core.CloudWork) {
        val local = localProjectForCloudWork(work)
        if (local != null && local.second.isNotEmpty()) {
            playTrack(local.second.first(), local.second)
            say("本地已有该作品，正在播放本地版本")
            return
        }
        say("该作品尚未下载到本机，下载并解压入库后才能播放")
    }

    fun playPause() = playback.playPause()

    /** 首页「随机播放」：从曲库随机挑一首开播，队列 = 全部曲目洗牌。 */
    fun playRandom() {
        val scan = library.scan.value
        val tracks = scan?.tracks.orEmpty()
        if (tracks.isEmpty()) {
            say("曲库里还没有音频")
            return
        }
        // 「隐藏 R18」同样管这里：随机播放不该把成人作品翻出来。
        // 曲目没有 projectPath，用分组器把目录归到作品上（与列表分组同一套规则）。
        val hidden = hiddenR18Paths()
        val visible = if (hidden.isEmpty() || scan == null) {
            tracks
        } else {
            tracks.filter {
                com.kiite.player.core.ProjectGrouper.projectRootOf(scan.rootPath, it.folderPath) !in hidden
            }
        }
        if (visible.isEmpty()) {
            say("曲库里没有可播放的音频（成人内容已隐藏）")
            return
        }
        val shuffled = visible.shuffled()
        playTrack(shuffled.first(), queue = shuffled)
        say("随机播放：" + shuffled.first().baseName)
    }

    fun next() = playback.next()

    fun previous() = playback.previous()

    fun seekBy(deltaMs: Long) = playback.seekBy(deltaMs)

    fun seekTo(positionMs: Long) = playback.seekTo(positionMs)

    fun stop() = playback.stop {
        scripts.clear()
        _currentCover.value = null
    }

    /** 播放倍数：0.5x – 3.0x，立即生效并持久化。 */
    fun setSpeed(speed: Float) = playback.setSpeed(speed)

    /** 在 顺序 → 列表循环 → 随机 之间轮转。 */
    fun cyclePlayMode() = playback.cyclePlayMode()

    // ---------- 封面 ----------

    private fun resolveCover(track: TrackEntry?) {
        if (track == null) {
            _currentCover.value = null
            return
        }
        val scan = library.scan.value
        val pp = scan?.let { s -> ProjectGrouper.projectRootOf(s.rootPath, track.folderPath) }
        // DLsite 封面优先（已下载到本地）
        val dlsiteCover = pp?.let { dlsiteCoverOf(it) }
        if (dlsiteCover != null) {
            _currentCover.value = dlsiteCover
            return
        }
        val projectCover = scan?.let { s ->
            s.projects.firstOrNull { it.path == pp }?.coverPath
        }
        if (projectCover != null) {
            _currentCover.value = projectCover
            return
        }
        viewModelScope.launch {
            _currentCover.value = repo.artworkFile(track.path)?.absolutePath
        }
    }

    companion object {
        const val MIN_SPEED = PlaybackController.MIN_SPEED
        const val MAX_SPEED = PlaybackController.MAX_SPEED

        /** 播放页可选的倍数档位。 */
        val SPEED_STEPS = PlaybackController.SPEED_STEPS
    }

    private val _videoFullscreen = MutableStateFlow(false)
    val videoFullscreen: StateFlow<Boolean> = _videoFullscreen.asStateFlow()

    fun setVideoFullscreen(v: Boolean) {
        _videoFullscreen.value = v
    }

    /** 全屏二级页（应用内下载 WebView 等）请求隐藏悬浮迷你播放器与底部导航胶囊。 */
    private val _chromeHidden = MutableStateFlow(false)
    val chromeHidden: StateFlow<Boolean> = _chromeHidden.asStateFlow()

    fun setChromeHidden(v: Boolean) {
        _chromeHidden.value = v
    }

    /**
     * 在线作品详情页专用：顶栏/导航胶囊仍按 chromeHidden 隐藏，
     * 但底部迷你播放条要在页面内继续可见（只出迷你条，不出导航胶囊）。
     */
    private val _miniBarOverlay = MutableStateFlow(false)
    val miniBarOverlay: StateFlow<Boolean> = _miniBarOverlay.asStateFlow()

    fun setMiniBarOverlay(v: Boolean) {
        _miniBarOverlay.value = v
    }

    /**
     * 本地作品详情页：底部只保留迷你播放条，隐藏页面切换胶囊（不隐藏顶栏、也不改变 chromeHidden）。
     */
    private val _miniBarOnly = MutableStateFlow(false)
    val miniBarOnly: StateFlow<Boolean> = _miniBarOnly.asStateFlow()

    fun setMiniBarOnly(v: Boolean) {
        _miniBarOnly.value = v
    }

    /**
     * 播放页的两档：`false` = 折叠（沉浸封面 + 底部卡片），`true` = 展开（完整布局）。
     *
     * 放 ViewModel 而不是 `remember`：切到曲库再回来要还是离开时那一档。
     * `remember` 在 `AnimatedContent` 里随页面一起被销毁，`rememberSaveable` 也留不住
     * —— 页面是被真正移出组合，不是简单的重组。
     */
    private val _playerExpanded = MutableStateFlow(false)
    val playerExpanded: StateFlow<Boolean> = _playerExpanded.asStateFlow()

    fun setPlayerExpanded(v: Boolean) {
        if (_playerExpanded.value != v) _playerExpanded.value = v
    }

    // ---------- 资源诊断（B6） ----------

    /**
     * 对当前作品做只读诊断：音频/台本是否存在、编码异常、解析警告、时间轴有效性、
     * 未匹配原因与并列候选。只读文件，不写音频、台本、匹配关系或校准。
     */
    suspend fun diagnoseCurrentWork(): DiagnosticReport = withContext(Dispatchers.IO) {
        val scan = library.scan.value
        val cur = playback.currentTrack.value
        if (scan == null || cur == null) return@withContext DiagnosticReport(0, emptyList())
        val root = scan.rootPath
        val projectRoot = ProjectGrouper.projectRootOf(root, cur.folderPath)
        val tracks = scan.tracks.filter { ProjectGrouper.projectRootOf(root, it.folderPath) == projectRoot }
        val allScripts = com.kiite.player.core.ScriptWizard.allScripts(tracks, scan.orphanScripts)
        val projectScriptCount = allScripts
            .filter { ProjectGrouper.projectRootOf(root, File(it.path).parent.orEmpty()) == projectRoot }
            .map { it.path }
            .distinct()
            .size
        val manual = library.manualLinks.value
        val ignored = library.ignoredScriptTracks.value
        val probes = tracks.map { t ->
            val primary = t.primaryScript
            val manualPath = manual[t.path]
            val inspect = primary?.let { att ->
                val f = File(att.scriptPath)
                val exists = f.isFile
                var parsed: ParsedScript? = null
                var encodingIssue: String? = null
                if (exists) {
                    encodingIssue = readHeadBytes(f)?.let { bytes ->
                        EncodingDiagnostics.inspect(bytes, truncated = f.length() > bytes.size.toLong())
                    }
                    parsed = runCatching { repo.parseScript(att.scriptPath) }.getOrNull()
                }
                ScriptInspect(
                    name = att.scriptName,
                    format = att.format,
                    exists = exists,
                    manual = att.manual,
                    ambiguous = att.ambiguous,
                    parseWarning = parsed?.warning,
                    timedLineCount = parsed?.timedLines?.size ?: 0,
                    plainChars = parsed?.plainText?.length ?: 0,
                    encodingIssue = encodingIssue,
                )
            }
            val isIgnored = t.path in ignored
            val embedded = if (primary == null && !isIgnored) {
                runCatching { repo.readEmbeddedLyrics(t.path) != null }.getOrDefault(false)
            } else {
                false
            }
            TrackProbe(
                trackPath = t.path,
                trackName = t.baseName,
                trackExists = File(t.path).isFile,
                projectScriptFiles = projectScriptCount,
                manualScriptPath = manualPath,
                manualScriptExists = manualPath?.let { File(it).isFile },
                ignoredScript = isIgnored,
                embeddedLyrics = embedded,
                primaryScript = inspect,
                fallbackScriptName = t.scripts.drop(1).firstOrNull { File(it.scriptPath).isFile }?.scriptName,
            )
        }
        ResourceDiagnostics.diagnose(probes)
    }

    /** 只读文件开头一段（最大 [EncodingDiagnostics.SAMPLE_BYTES]），编码检查用。 */
    private fun readHeadBytes(f: File): ByteArray? = runCatching {
        val want = f.length().coerceAtMost(EncodingDiagnostics.SAMPLE_BYTES.toLong()).toInt()
        if (want <= 0) {
            ByteArray(0)
        } else {
            java.io.FileInputStream(f).use { input ->
                val buf = ByteArray(want)
                var off = 0
                while (off < want) {
                    val n = input.read(buf, off, want - off)
                    if (n <= 0) break
                    off += n
                }
                if (off == want) buf else buf.copyOf(off)
            }
        }
    }.getOrNull()

    // ---------- 台本阅读位置（B4） ----------

    /** 当前键对应的上次阅读位置；找不到或尚未加载完成时返回 null。 */
    fun readingPosition(key: String): ReadingPosition? = readingPositions.value[key]

    /**
     * 记录阅读位置：内存立即生效（同一帧内重建的台本面板能马上恢复），
     * 磁盘延后合并写入，避免逐句跟随时频繁写文件。
     */
    fun saveReadingPosition(pos: ReadingPosition) {
        if (pos.key.isBlank()) return
        readingPositions.value = ReadingState.put(readingPositions.value, pos)
        readingSaveJob?.cancel()
        readingSaveJob = viewModelScope.launch {
            delay(800)
            flushReadingPositions()
        }
    }

    private suspend fun flushReadingPositions() {
        val snapshot = readingPositions.value
        readingSaveLock.withLock {
            withContext(Dispatchers.IO) { readingPositionStore.save(snapshot) }
        }
    }

    /** 台本全屏阅读中：这时顶部应该由阅读条自己管，AppRoot 那颗 ⌄ 要藏起来。 */
    private val _readerMode = MutableStateFlow(false)
    val readerMode: StateFlow<Boolean> = _readerMode.asStateFlow()

    fun setReaderMode(on: Boolean) {
        if (_readerMode.value != on) _readerMode.value = on
    }

    /** 播放页退出时的落点（1 半屏 / 2 全屏）。落盘，下次启动点迷你条还回那一档。 */
    fun setPlayerStop(value: Int) = viewModelScope.launch { settingsStore.setPlayerStop(value) }

    /**
     * 离开播放页这一层（滑走 / ⌄ / 返回键）时的统一收尾：只记落点。
     * 不在这里复位 `playerExpanded` —— 展开态留着，下次进来直接就是那一档，
     * 由页面自身的滑入转场补上视觉过渡。原先三个出口各写一份，容易漏。
     */
    fun leavePlayer(expanded: Boolean) {
        // 「全页大图」档视觉上就是全屏，但它不靠 expanded 这个开关（open 被 canCollapse
        // 顶着恒为 true），只按 expanded 记会把全屏记成半屏 —— 下次点迷你条就掉回卡片。
        val full = expanded || _settings.value.playerLayout == "big"
        setPlayerStop(if (full) 2 else 1)
    }

    // ---------- asmr.one 在线搜索 ----------
    //
    // 免费资源站，无需登录；结果直接给下载入口（打开作品页 WebView 挑文件，
    // 下载请求被拦截后复用 DLsite 的下载器保存到 曲库/DLsite/{RJ号}）。

    data class AsmrOneSearchState(
        val loading: Boolean = false,
        val hits: List<com.kiite.player.core.AsmrOneWork> = emptyList(),
        /** 搜索结果总条数（分页用）。 */
        val total: Int = 0,
        /** 已加载到的页码；0 = 尚未发起过搜索。 */
        val page: Int = 0,
        val error: String? = null,
    )

    private val _asmrSearch = MutableStateFlow(AsmrOneSearchState())
    val asmrSearch: StateFlow<AsmrOneSearchState> = _asmrSearch.asStateFlow()

    /** 搜索 / 加载下一页（page>1 时把结果追加到已有列表后面）。 */
    fun searchAsmrOne(query: String, page: Int = 1) {
        val q = query.trim()
        if (q.isEmpty()) return
        if (page > 1 && _asmrSearch.value.loading) return
        viewModelScope.launch {
            _asmrSearch.value = _asmrSearch.value.copy(loading = true, error = null)
            val outcome = withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.kiite.player.data.AsmrOneClient.search(q, page)
            }
            outcome
                .onSuccess { (hits, total) ->
                    val prev = _asmrSearch.value
                    // 加载更多时按 id 去重，避免翻页重叠出现重复行
                    val merged = if (page > 1) {
                        (prev.hits + hits).distinctBy { it.id }
                    } else {
                        hits
                    }
                    _asmrSearch.value = AsmrOneSearchState(
                        loading = false,
                        hits = merged,
                        total = total,
                        page = page,
                        error = if (merged.isEmpty()) "asmr.one 没有搜到相关作品" else null,
                    )
                }
                .onFailure {
                    _asmrSearch.value = _asmrSearch.value.copy(loading = false, error = "在线搜索失败：" + it.message)
                }
        }
    }

    fun resetAsmrSearch() {
        _asmrSearch.value = AsmrOneSearchState()
    }

    // asmr.one 原生下载转发已拆到 MainViewModelAsmrDownloads.kt（扩展函数，调用签名不变）。
    internal val asmrBox: com.kiite.player.domain.AsmrOneController =
        com.kiite.player.domain.AsmrOneDownloads.get(getApplication())

    // ---------- 定时停止播放 ----------
    //
    // 定时器本体在 PlaybackService 里跑（见 playback/SleepTimer.kt 的注释），
    // 这里只做两件事：把状态转发给界面，把用户操作转成服务命令。
    // ViewModel 被回收不影响已经设好的定时。

    val sleepState: StateFlow<com.kiite.player.playback.SleepState> =
        com.kiite.player.playback.PlaybackService.sleepState

    /** 渐停时长（毫秒）目前取的那个设置值。 */
    val sleepFadeMs: Long get() = _settings.value.sleepFadeMs

    fun setSleepFade(fadeMs: Long) = viewModelScope.launch { settingsStore.setSleepFadeMs(fadeMs) }

    /** 倒计时停止；seconds 为 null 或 <= 0 表示取消定时。 */
    fun setSleepDuration(seconds: Long?) {
        if (seconds == null || seconds <= 0L) {
            com.kiite.player.playback.PlaybackService.clear()
            return
        }
        val ok = com.kiite.player.playback.PlaybackService
            .armDuration(seconds * 1_000L, _settings.value.sleepFadeMs)
        if (!ok) say("播放服务还没起来，先放一首再设定时")
    }

    /** 播完当前章节（当前这一首）后停止。 */
    fun setSleepStopAtTrackEnd() {
        val ok = com.kiite.player.playback.PlaybackService
            .armStopAtItem(playback.currentMediaId(), com.kiite.player.playback.SleepStopMode.END_OF_TRACK)
        if (!ok) say("先放一首再设定时")
    }

    /**
     * 播完当前作品后停止。
     *
     * 作品边界取「播放队列里属于当前项目的最后一首」，而不是「项目里未隐藏的最后一首」：
     * 用户中途往队列里加了别的作品、或删掉了本作品最后几首时，停在队列里真实的那一首才符合预期。
     * 队列里一首本项目的都没有（例如曲库还没扫完）时，退回项目内未隐藏曲目的最后一首。
     */
    fun setSleepStopAtWorkEnd() {
        val ok = com.kiite.player.playback.PlaybackService
            .armStopAtItem(workBoundaryMediaId(), com.kiite.player.playback.SleepStopMode.END_OF_WORK)
        if (!ok) say("先放一首再设定时")
    }

    /** 队列里属于当前项目的最后一首；找不到时退回项目内未隐藏曲目的最后一首。 */
    private fun workBoundaryMediaId(): String? {
        val project = playback.currentProject()
        if (project != null) {
            val mine = playback.tracksOfProject(project.path)
                .flatMap { listOf(it.path) + it.altPaths }
                .toSet()
            playback.queueMediaIds().lastOrNull { it in mine }?.let { return it }
        }
        return project?.let { p ->
            visibleEpisodes(p, playback.tracksOfProject(p.path)).lastOrNull()?.path
        }
    }

    /** 队列被增删后，让「播完本作品停」的边界跟着更新。 */
    private fun refreshSleepWorkBoundary() {
        com.kiite.player.playback.PlaybackService.retargetStopAtItem(workBoundaryMediaId())
    }

    // ---------- A-B 区间循环 ----------
    //
    // 和定时器同理：判定逻辑在播放服务里（切换页面不会中断循环），
    // 位置一律由服务自己从播放器读，避免界面传过来的进度是 400ms 前的旧值。

    val abState: StateFlow<com.kiite.player.playback.AbState> =
        com.kiite.player.playback.PlaybackService.abState

    fun abSetStart() {
        if (!com.kiite.player.playback.PlaybackService.abSetStart()) say("先放一首再设 A-B")
    }

    fun abSetEnd() {
        com.kiite.player.playback.PlaybackService.abSetEnd()
    }

    fun abNudgeStart(deltaMs: Long) {
        com.kiite.player.playback.PlaybackService.abNudgeStart(deltaMs)
    }

    fun abNudgeEnd(deltaMs: Long) {
        com.kiite.player.playback.PlaybackService.abNudgeEnd(deltaMs)
    }

    fun abToggle() {
        if (!com.kiite.player.playback.PlaybackService.abToggle()) say("先设好 A/B 两点")
    }

    fun abClear() {
        com.kiite.player.playback.PlaybackService.abClear()
    }

    fun clearSleepTimer() {
        com.kiite.player.playback.PlaybackService.clear()
    }

    private val _update = MutableStateFlow<com.kiite.player.data.UpdateInfo?>(null)
    val update: StateFlow<com.kiite.player.data.UpdateInfo?> = _update.asStateFlow()

    /** 应用内更新下载器是应用级单例（DownloadService 也在用），这里只做转发与提示。 */
    private val updateDownloader = com.kiite.player.update.UpdateDownloads.get(getApplication())
    val updateDownload: StateFlow<com.kiite.player.update.UpdateDownloadState> = updateDownloader.state

    /** 最近一次发现的新版本；弹窗被「稍后」关掉后，下载完成仍能凭它把安装提示弹回来。 */
    private var updateCandidate: com.kiite.player.data.UpdateInfo? = null

    fun checkUpdate() {
        viewModelScope.launch {
            setBusy("update", "正在检查更新…")
            val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.kiite.player.data.UpdateChecker.checkVerbose()
            }
            setBusy("update", null)
            when {
                result.error != null -> say("检查更新失败：" + result.error)
                result.info == null -> say("已是最新版本 v" + com.kiite.player.AppInfo.VERSION_NAME)
                else -> {
                    val info = result.info
                    updateCandidate = info
                    // 换了目标版本：上一次的下载/校验结果不再适用
                    val cur = updateDownloader.state.value
                    if (cur.tagOrNull != null && cur.tagOrNull != info.tag) updateDownloader.reset()
                    _update.value = info
                }
            }
        }
    }

    fun dismissUpdate() { _update.value = null }

    /** 应用内下载更新包（.part 断点续传）并走前台下载服务通知。 */
    fun startUpdateDownload() {
        val info = updateCandidate ?: _update.value ?: return
        val digest = info.sha256 ?: return say("安装包缺少校验信息")
        val result = downloadBoard.submit(DownloadTaskKind.UPDATE, "Kiite ${info.tag}", "update:${info.tag}:$digest",
            DownloadJobSpec.Update(info.tag, digest))
        if (result.task.resumable) resumeDownloadTask(result.task.id)
        dismissUpdate()
        offerDownload(result)
    }

    fun pauseUpdateDownload() {
        downloadTasks.value.firstOrNull { it.kind == DownloadTaskKind.UPDATE && it.active }?.let { pauseDownloadTask(it.id) }
    }

    /** 只接受已通过 SHA-256 校验的包；未授权「安装未知应用」时先引导授权。 */
    fun installUpdate() {
        val st = updateDownloader.state.value as? com.kiite.player.update.UpdateDownloadState.Verified ?: return
        val app = getApplication<android.app.Application>()
        if (!com.kiite.player.update.UpdateInstaller.canRequestInstall(app)) {
            say("请先允许「安装未知应用」，授权后回到这里再点「安装更新」")
            if (!com.kiite.player.update.UpdateInstaller.openInstallSettings(app)) {
                say("无法打开安装权限设置")
            }
            return
        }
        if (!com.kiite.player.update.UpdateInstaller.install(app, st.path)) {
            say("无法拉起系统安装器")
        }
    }

    /** 供视频画面（PlayerView）挂载用。 */
    val playerForView: Player? get() = playback.playerForView()

    /** 当前在播的是不是视频。 */
    fun currentIsVideo(): Boolean = playback.currentIsVideo()

    /** 当前作品里的图片：曲目所在文件夹 + 作品根目录。 */
    suspend fun imagesFor(track: TrackEntry) = playback.imagesFor(track)

    fun variantsOfCurrent(): List<String> = playback.variantsOfCurrent()

    /**
     * 变体显示标签。分类名各不相同就带上分类（se无 · MP3），
     * 否则只显示格式（MP3），避免出现一堆无意义的「音频 · MP3」。
     */
    fun variantLabels(): List<Pair<String, String>> = playback.variantLabels()

    /** 同名不同格式之间切换，保持播放位置。 */
    fun switchVariant(path: String) = playback.switchVariant(path)

    fun setImmersive(value: Boolean) = viewModelScope.launch { settingsStore.setImmersive(value) }


    /** 曲库显示方式：直接指定 list / medium / large。 */
    fun setProjectLayout(value: String) {
        viewModelScope.launch { settingsStore.setProjectLayout(value) }
    }

    /** 曲库显示方式：list → medium → large 循环。 */
    fun cycleProjectLayout() {        val next = when (_settings.value.projectLayout) {
            "list" -> "medium"
            "medium" -> "large"
            else -> "list"
        }
        viewModelScope.launch { settingsStore.setProjectLayout(next) }
        say(
            when (next) {
                "medium" -> "中图标"
                "large" -> "大图标"
                else -> "列表"
            },
        )
    }

    // ---------- 播放进度记忆（转发到 PlaybackController） ----------

    fun loadProgress() = playback.loadProgress()

    /** 某个曲目上次播放到的位置（毫秒）。 */
    fun progressOf(path: String): Long = playback.progressOf(path)

    // ---------- 播放历史 / 书签 ----------

    /**
     * 历史与书签各自独立成控制器：它们只依赖「谁在放、放到哪、队列怎么建」这些回调，
     * 不反向依赖整个 ViewModel。具体规则见 HistoryController / BookmarkController。
     */
    private val historyLog: HistoryController = HistoryController(
        store = HistoryStore(app),
        scope = viewModelScope,
        projectOfTrack = { projectOf(it) },
        trackOf = { path -> library.trackOf(path) },
        queueFor = { track, projectPath -> queueAround(track, projectPath) },
        play = { track, queue, startAt -> playback.playTrack(track, queue, startAt) },
        mediaDuration = { playback.playerForView()?.duration ?: 0L },
        notify = { say(it) },
        emitUndo = { req -> viewModelScope.launch { _undo.emit(req) } },
        playRemote = { record -> playRemoteFromHistory(record) },
    )

    val history: StateFlow<HistoryFile> = historyLog.history

    private fun currentBookmarkTrack(): TrackEntry? =
        playback.currentTrack.value ?: playback.currentRemote.value?.toDisplayTrackEntry()

    private fun remoteBookmarkLines() =
        cloudSubtitles.state.value.parsed?.timedLines?.takeIf { it.isNotEmpty() }

    private val marks: BookmarkController = BookmarkController(
        store = BookmarkStore(app),
        currentTrack = { currentBookmarkTrack() },
        playbackPosition = { playback.positionOrNull() },
        projectOfTrack = { projectOf(it) },
        trackOf = { path -> library.trackOf(path) },
        queueFor = { track, projectPath -> queueAround(track, projectPath) },
        play = { track, queue, startAt -> playback.playTrack(track, queue, startAt) },
        seekTo = { playback.seekTo(it) },
        notify = { say(it) },
        emitUndo = { req -> viewModelScope.launch { _undo.emit(req) } },
        lineStartMs = { idx ->
            val remote = remoteBookmarkLines()
            if (remote != null) remote.getOrNull(idx)?.startMs else scripts.lineStartMs(idx)
        },
        lineText = { idx ->
            val remote = remoteBookmarkLines()
            if (remote != null) remote.getOrNull(idx)?.text.orEmpty() else scripts.lineText(idx)
        },
        scriptFingerprint = {
            val remote = remoteBookmarkLines()
            if (remote != null) {
                "remote:" + remote.size + ":" + remote.joinToString("|") { it.startMs.toString() + it.text.take(8) }.hashCode()
            } else {
                scripts.fingerprint()
            }
        },
        lineStarts = {
            val remote = remoteBookmarkLines()
            remote?.map { it.startMs } ?: scripts.lineStarts()
        },
        linePrevText = { idx ->
            val remote = remoteBookmarkLines()
            if (remote != null) remote.getOrNull(idx - 1)?.text.orEmpty() else scripts.linePrevText(idx)
        },
        lineNextText = { idx ->
            val remote = remoteBookmarkLines()
            if (remote != null) remote.getOrNull(idx + 1)?.text.orEmpty() else scripts.lineNextText(idx)
        },
        playRemote = { bm -> playRemoteBookmark(bm) },
    )

    val bookmarks: StateFlow<List<Bookmark>> = marks.bookmarks

    /** 云端历史 / 书签跳转：按 stableKey 重建远端曲目描述（队列恢复过则优先取已注册的）。 */
    private fun remoteDescriptorFor(
        stableKey: String,
        title: String,
        artist: String?,
        durationMs: Long?,
    ): com.kiite.player.core.RemoteTrackDescriptor? {
        com.kiite.player.playback.RemotePlaybackRuntime.registry.find(stableKey)?.let { return it }
        val parsed = com.kiite.player.core.CloudKeys.parseTrack(stableKey) ?: return null
        return com.kiite.player.core.RemoteTrackDescriptor(
            stableKey = stableKey,
            source = parsed.source,
            title = title.ifBlank { parsed.asmrFileId ?: parsed.dlsiteFileName ?: "云端曲目" },
            artist = artist?.takeIf { it.isNotBlank() && it != "云端作品" },
            workKey = parsed.workKey,
            coverUrl = null,
            durationHintMs = durationMs?.takeIf { it > 0L },
            credentialKind = if (parsed.source == com.kiite.player.core.CloudSource.ASMR_ONE) {
                com.kiite.player.core.CredentialKind.ASMR_GUEST_JWT
            } else {
                com.kiite.player.core.CredentialKind.DLSITE_SIGNED_URL
            },
            workCode = parsed.dlsiteCode,
            fileName = parsed.asmrFileId ?: parsed.dlsiteFileName,
        )
    }

    private fun playRemoteFromHistory(record: HistoryRecord): Boolean {
        val desc = remoteDescriptorFor(record.trackPath, record.trackName, record.projectName, record.durationMs) ?: return false
        cloudSubtitles.setRefs(emptyMap())
        playback.playRemote(listOf(desc), 0, startAtMs = com.kiite.player.core.HistoryMath.resumePositionOf(record))
        return true
    }

    private fun playRemoteBookmark(bm: Bookmark): Boolean {
        val desc = remoteDescriptorFor(bm.trackPath, bm.trackName, bm.projectName, null) ?: return false
        cloudSubtitles.setRefs(emptyMap())
        playback.playRemote(listOf(desc), 0, startAtMs = bm.positionMs)
        return true
    }

    /**
     * 曲目所属的总项目（路径 + 名称）。
     * 历史与书签里都冗余存一份：曲库还没扫完、或作品文件夹被改名之后，
     * 列表里仍然能显示「这是哪部作品的哪一集」。
     */
    private fun projectOf(track: TrackEntry): Pair<String, String> {
        if (track.path.startsWith("remote:")) {
            val parsed = com.kiite.player.core.CloudKeys.parseTrack(track.path)
            val name = track.folderName.takeIf { it.isNotBlank() && it != "云端曲目" } ?: "云端作品"
            return parsed?.workKey.orEmpty() to name
        }
        val scan = library.scan.value ?: return "" to ""
        val root = ProjectGrouper.projectRootOf(scan.rootPath, track.folderPath)
        val name = scan.projects.firstOrNull { it.path == root }?.name ?: track.folderName
        return root to name
    }


    /**
     * 从外面（历史、书签）跳过来播某一集时，用哪个队列。
     * 优先取所属作品的可见集数；这一集恰好被用户隐藏了，就单曲播——否则队列里没有它，
     * 播起来的是队列第一首，用户会以为点错了。
     */
    private fun queueAround(track: TrackEntry, projectPath: String): List<TrackEntry> {
        val pp = projectPath.ifBlank { projectOf(track).first }
        val project = library.projectOf(pp) ?: return emptyList()
        val list = visibleEpisodes(project, tracksOfProject(project.path))
        return if (list.any { it.path == track.path }) list else emptyList()
    }

    /** 从历史里继续播。文件已失效时给明确提示，而不是静默失败。 */
    fun continueFromHistory(record: HistoryRecord) = historyLog.continueFrom(record)

    fun removeHistoryRecord(trackPath: String) = historyLog.remove(trackPath)

    fun clearHistory() = historyLog.clear()

    /** 曲库里是否还有这一集（扫描未完成时一律当作「有」）。 */
    fun isTrackAvailable(path: String): Boolean = library.isTrackAvailable(path)

    /** 批量判断哪些路径已经不在曲库里（整张历史只扫一遍）；云端曲目不按本地文件判失效。 */
    fun unavailablePaths(paths: Collection<String>): Set<String> =
        library.unavailablePaths(paths.filterNot { it.startsWith("remote:") }).toSet()

    // ---------- 书签（转发到 BookmarkController） ----------

    /** 当前这一集的书签，按时间点升序。 */
    fun bookmarksOfCurrentTrack(): List<Bookmark> = marks.ofCurrentTrack()

    /** 当前这一集被标了书签的台本行号（播放页给行打亮用）。 */
    fun bookmarkedLinesOfCurrentTrack(): Set<Int> = marks.bookmarkedLines()

    /** 点亮/熄灭台本第 index 句的书签；返回 true 表示这次是「加上」。 */
    fun toggleLineBookmark(index: Int): Boolean? = marks.toggleLine(index)

    /** 当前台本的指纹：书签面板用它判断按行书签的行号还对不对得上。 */
    fun scriptFingerprint(): String = scripts.fingerprint()

    fun addBookmarkNow(note: String = ""): Bookmark? = marks.addNow(note)

    fun updateBookmarkNote(id: String, note: String) = marks.updateNote(id, note)

    /** 设置 / 清除书签的轻量标签（耳语 / 剧情 / 入睡点）。 */
    fun updateBookmarkTag(id: String, tag: String) = marks.setTag(id, tag)

    fun deleteBookmark(id: String) = marks.delete(id)

    /** 点书签：同一集就跳过去；别的集先切歌再定位到那个时间点。 */
    fun openBookmark(bm: Bookmark) = marks.open(bm)

    // ---------- 播放列表（转发到 PlaybackController） ----------

    /** 当前曲目所属的总项目。 */
    fun currentProject(): ProjectEntry? = playback.currentProject()

    /**
     * 播放列表 = 播放器里**真实的队列**（所以能增删）。
     * 从曲库重新点歌会整队重置成曲库的列表；播放器还没连上时回落到当前项目的音频。
     */
    fun currentPlaylist(): List<TrackEntry> = playback.currentPlaylist()

    fun currentPlaylistIndex(): Int = playback.currentPlaylistIndex()

    fun playFromPlaylist(entryId: String) = playback.playFromPlaylist(entryId)

    /** 启动时把上次的队列装回播放器（暂停状态，不自动播放）。 */
    fun restoreQueueIfNeeded() = playback.restoreQueueIfNeeded()

    /** 从播放队列里移除一首。 */
    fun queueRemove(entryId: String) = playback.queueRemove(entryId)

    /** 队列拖拽排序：把某首上移/下移一位（delta = ±1），按路径定位。 */
    fun queueMove(path: String, delta: Int): Boolean = playback.queueMove(path, delta)

    /** 跟手拖拽排序：把 [path] 移到队列下标 [to]。 */
    fun queueMoveTo(path: String, to: Int): Boolean = playback.queueMoveTo(path, to)

    /** 往播放队列末尾加一首。 */
    fun queueAdd(track: TrackEntry) = playback.queueAdd(track)

    /** 批量加入播放队列（曲库里多选后一次加进去）。 */
    fun queueAddAll(tracks: List<TrackEntry>) = playback.queueAddAll(tracks)

    /** 把队列恢复成当前项目的全部音频（从曲库重新点歌也会自动走到这个状态）。 */
    fun queueReset() = playback.queueReset()

    // ---------- 台本（转发到 ScriptController） ----------

    private fun loadScriptFor(track: TrackEntry) {
        val settings = _settings.value
        val doc = aiTasks.loadDocIntoActive(track.path, settings.aiTranslateTargetLang)
        val prefs = aiTasks.store.loadSourcePrefs()
        val locked = prefs.lockedSourceKey[track.path]
        val useAi = doc != null && doc.lines.isNotEmpty() && (
            locked == com.kiite.player.domain.ai.SubtitlePresentationResolver.KEY_AI ||
                (locked == null && settings.aiAutoSwitchAiScript && track.primaryScript == null)
            )
        if (useAi && doc != null) {
            val mode = resolvedAiMode(doc, settings.aiDisplayLanguage)
            scripts.loadGenerated(
                doc.docId,
                com.kiite.player.data.ai.AiSubtitleRenderer.toParsedScript(doc, mode, settings.aiBilingualTranslatedFirst),
                "AI 字幕",
            )
        } else {
            scripts.loadFor(track)
        }
    }

    fun loadAttachment(att: ScriptAttachment) = scripts.loadAttachment(att)

    fun loadEmbeddedLyrics() = scripts.loadEmbeddedLyrics()

    fun loadCalibrations() = scripts.loadCalibrations()

    fun nudgeScriptOffset(deltaMs: Long) = scripts.nudgeOffset(deltaMs)

    fun setScriptOffset(offsetMs: Long) = scripts.setOffset(offsetMs)

    fun resetScriptOffset() = scripts.resetOffset()

    fun resetScriptLines() = scripts.resetLines()

    fun resetScriptCalibration() = scripts.resetAll()

    fun alignScriptLineStart(index: Int) = scripts.alignLineStart(index)

    fun alignScriptLineEnd(index: Int) = scripts.alignLineEnd(index)

    fun nudgeScriptLineStart(index: Int, deltaMs: Long) = scripts.nudgeLineStart(index, deltaMs)

    fun nudgeScriptLineEnd(index: Int, deltaMs: Long) = scripts.nudgeLineEnd(index, deltaMs)

    fun resetScriptLine(index: Int) = scripts.resetLine(index)

    /** 批量校准：把 from–to 这些句子整段一起平移。 */
    fun shiftScriptLines(from: Int, to: Int, deltaMs: Long) = scripts.shiftLines(from, to, deltaMs)

    /** 批量校准：清掉 from–to 区间里的单句微调，区间外保留。 */
    fun resetScriptLinesRange(from: Int, to: Int) = scripts.resetLinesRange(from, to)

    // ---------- 跨集复用整体偏移（B2） ----------

    /**
     * 当前作品里其它「带时间轴台本」的集，作为复制偏移的目标。
     *
     * 只在同一个总项目内找目标（不跨作品）；已经用同一份台本的集、当前集本身都跳过。
     */
    fun scriptCopyTargets(): List<com.kiite.player.core.CalibrationCopyTarget> {
        val scan = library.scan.value ?: return emptyList()
        val cur = playback.currentTrack.value ?: return emptyList()
        val curKey = scripts.script.value.calibrationKey ?: cur.primaryScript?.scriptPath
        val workRoot = ProjectGrouper.projectRootOf(scan.rootPath, cur.folderPath)
        val cals = scripts.calibrations.value
        val out = LinkedHashMap<String, com.kiite.player.core.CalibrationCopyTarget>()
        for (t in scan.tracks) {
            if (t.path == cur.path) continue
            if (ProjectGrouper.projectRootOf(scan.rootPath, t.folderPath) != workRoot) continue
            val att = t.primaryScript ?: continue
            if (!att.format.isTimed) continue
            if (att.scriptPath == curKey) continue
            if (out.containsKey(att.scriptPath)) continue
            out[att.scriptPath] = com.kiite.player.core.CalibrationCopyTarget(
                key = att.scriptPath,
                title = t.baseName,
                scriptName = att.scriptName,
                current = cals[att.scriptPath] ?: com.kiite.player.core.ScriptCalibration(),
            )
        }
        return out.values.toList()
    }

    /**
     * 把当前集整体偏移复制到选中的集：只改目标集的 offsetMs，保留其原有单句微调。
     * 成功后弹出可撤销 Snackbar（恢复所有被改集的原校准）。返回实际改动集数。
     */
    fun applyScriptOffsetTo(targetKeys: Collection<String>): Int {
        val ui = scripts.script.value
        val srcKey = ui.calibrationKey ?: return 0
        val offset = ui.calibration.offsetMs
        val keys = targetKeys.filter { it != srcKey }
        if (keys.isEmpty()) return 0
        val applied = scripts.copyOffsetTo(keys, offset)
        if (applied.isEmpty()) return 0
        val n = applied.size
        val text = com.kiite.player.core.CalibrationMath.formatSignedSeconds(offset)
        viewModelScope.launch {
            _undo.emit(
                UndoRequest("已把整体偏移 $text 复制到 $n 集") { undoScriptOffsetCopy() },
            )
        }
        return n
    }

    fun undoScriptOffsetCopy() {
        val n = scripts.undoCopyOffset()
        if (n > 0) say("已撤销跨集复制，恢复 $n 集原有校准")
    }

    // ---------- 手动指定台本 ----------

    fun assignScript(trackPath: String, scriptPath: String) {
        // 回调在快照重算之后：那时才能拿到带新台本附件的曲目对象
        library.setManualLink(trackPath, scriptPath) {
            refreshCurrentTrackScript(trackPath)
            recordRelationAnchors(listOf(trackPath), listOf(scriptPath))
        }
    }

    fun clearScript(trackPath: String) {
        library.clearManualLink(trackPath) { refreshCurrentTrackScript(trackPath) }
    }

    /** 匹配向导：本作品其余音频按同一套规则一次性套用候选（只重算一次曲库）。 */
    fun assignScripts(links: Map<String, String>) {
        if (links.isEmpty()) return
        val current = playback.currentTrack.value?.path
        library.setManualLinks(links) {
            if (current != null && current in links) refreshCurrentTrackScript(current)
            recordRelationAnchors(links.keys, links.values)
        }
    }

    /** 匹配向导：把某条音频标记为「无台本」，报告里不再重复列出（不修改音频 / 台本文件）。 */
    fun setScriptIgnored(trackPath: String, ignored: Boolean) {
        library.setIgnoredScriptTrack(trackPath, ignored)
    }

    /** 匹配向导的候选首句预览：读台本首句（IO 线程），读不到返回 null。 */
    suspend fun previewScriptLine(scriptPath: String): String? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                com.kiite.player.core.ScriptWizard.firstLine(repo.parseScript(scriptPath))
            }.getOrNull()
        }

    /**
     * 手动指定/取消之后，如果改的正是当前在播的那一集，要把播放器里那份曲目对象也换掉
     * （它带着台本附件），否则播放页还显示旧的台本。
     */
    private fun refreshCurrentTrackScript(trackPath: String) {
        if (playback.currentTrack.value?.path != trackPath) return
        val updated = library.trackOf(trackPath) ?: return
        playback.replaceCurrentTrack(updated)
        loadScriptFor(updated)
    }

    // ---------- 台本关系锚点与路径重定位（B3） ----------

    /**
     * 记录手动指定涉及的文件身份（内容指纹 + 相对路径）。文件不在磁盘上就跳过（例如云盘 URI 导入前的占位）。
     * 锚点写入串行化，避免手动指派与校准写盘并发读改写互相覆盖。
     */
    private fun recordRelationAnchors(trackPaths: Collection<String>, scriptPaths: Collection<String>) {
        val root = library.scan.value?.rootPath ?: _settings.value.rootPath ?: return
        viewModelScope.launch {
            anchorMutex.withLock {
                withContext(Dispatchers.IO) {
                    val anchors = relationAnchorStore.load()
                    val tracks = anchors.tracks.toMutableMap()
                    val scripts = anchors.scripts.toMutableMap()
                    var changed = false
                    for (p in trackPaths) {
                        val a = com.kiite.player.core.FileAnchors.capture(p, root) ?: continue
                        if (tracks[p] != a) {
                            tracks[p] = a
                            changed = true
                        }
                    }
                    for (p in scriptPaths) {
                        val a = com.kiite.player.core.FileAnchors.capture(p, root) ?: continue
                        if (scripts[p] != a) {
                            scripts[p] = a
                            changed = true
                        }
                    }
                    if (changed) relationAnchorStore.save(anchors.copy(tracks = tracks, scripts = scripts))
                }
            }
        }
    }

    /** 校准写盘后记录其键的文件身份：内嵌歌词的键是音频路径（入 track 锚点），其余按台本入 script 锚点。 */
    private fun recordCalibrationAnchor(key: String) {
        val scan = library.scan.value
        val root = scan?.rootPath ?: _settings.value.rootPath ?: return
        viewModelScope.launch {
            anchorMutex.withLock {
                withContext(Dispatchers.IO) {
                    val anchors = relationAnchorStore.load()
                    val isTrack = scan?.tracks?.any { it.path == key || it.altPaths.contains(key) } == true ||
                        anchors.tracks.containsKey(key)
                    val anchor = com.kiite.player.core.FileAnchors.capture(key, root) ?: return@withContext
                    val next = if (isTrack) anchors.copy(tracks = anchors.tracks + (key to anchor))
                    else anchors.copy(scripts = anchors.scripts + (key to anchor))
                    if (next != anchors) relationAnchorStore.save(next)
                }
            }
        }
    }

    /**
     * 扫描完成后对账：文件被重命名 / 移动 / 换根目录时，按锚点把手动指定与校准平移到新路径。
     * 改写任何关系文件前都会先留 `.bak`；有歧义/冲突的条目保持原样并写日志，不静默覆盖。
     */
    private fun reconcileScriptRelations(scan: ScanResult) {
        viewModelScope.launch {
            anchorMutex.withLock {
                val anchors = withContext(Dispatchers.IO) { relationAnchorStore.load() }
                val links = library.manualLinks.value
                val cals = scripts.calibrations.value
                val result = withContext(Dispatchers.IO) {
                    val allScripts = com.kiite.player.core.ScriptWizard.allScripts(scan.tracks, scan.orphanScripts)
                    com.kiite.player.core.RelationRelocator.reconcile(
                        rootPath = scan.rootPath,
                        tracks = scan.tracks,
                        scripts = allScripts,
                        manualLinks = links,
                        calibrations = cals,
                        anchors = anchors,
                    )
                }
                if (result.manualLinksChanged) {
                    repo.replaceManualLinks(result.manualLinks)
                    library.onManualLinksReplaced(result.manualLinks)
                }
                if (result.calibrationsChanged) {
                    scripts.replaceCalibrations(result.calibrations, backupFirst = true)
                }
                if (result.anchors != anchors) {
                    withContext(Dispatchers.IO) { relationAnchorStore.save(result.anchors) }
                }
                if (result.relocated.isNotEmpty()) {
                    // 当前在播的那一集也可能换了台本路径：让播放页重新加载一次附件
                    playback.currentTrack.value?.let { refreshCurrentTrackScript(it.path) }
                    val text = "检测到文件移动或重命名，已重新定位 " + result.movedCount + " 处台本关联"
                    com.kiite.player.data.AppLog.log(
                        text + "：" + result.relocated.joinToString("; ") {
                            it.kind.name.lowercase() + ":" + it.oldPath + " -> " + it.newPath + "(" + it.how.label + ")"
                        },
                    )
                    say(text)
                }
                if (result.skipped.isNotEmpty()) {
                    com.kiite.player.data.AppLog.log(
                        "台本关系未自动重新定位：" + result.skipped.joinToString("; "),
                    )
                }
                // E4：同一轮扫描后顺带修正历史 / 书签 / 续播进度里的旧曲目路径
                relocatePlaybackPaths(scan)
            }
        }
    }

    /**
     * E4：曲库扫描完成后，按新扫描结果重定位历史 / 书签 / 续播进度里的旧曲目路径。
     * 对不上的旧记录保留原样（文件失效时界面已有「文件已失效」提示），不删除任何数据。
     */
    private suspend fun relocatePlaybackPaths(scan: ScanResult) {
        val newPaths = HashSet<String>()
        scan.tracks.forEach { t ->
            newPaths.add(t.path)
            newPaths.addAll(t.altPaths)
        }
        val requests = LinkedHashMap<String, String>()
        historyLog.history.value.records.forEach { r ->
            if (r.trackPath !in newPaths) requests.putIfAbsent(r.trackPath, r.projectPath)
        }
        marks.bookmarks.value.forEach { b ->
            if (b.trackPath !in newPaths) requests.putIfAbsent(b.trackPath, b.projectPath)
        }
        playback.progress.value.keys.forEach { p ->
            if (p !in newPaths) requests.putIfAbsent(p, "")
        }
        val stale = requests.filterKeys { !File(it).isFile }
        if (stale.isEmpty()) return
        val result = withContext(Dispatchers.IO) {
            com.kiite.player.core.TrackPathRelocator.plan(stale, scan)
        }
        if (result.isEmpty) return
        val movedHistory = historyLog.relocate(result.moves)
        val movedBookmarks = marks.relocate(result.moves)
        val movedProgress = playback.relocateProgress(result.moves)
        val text = "检测到文件移动或重命名，已重新定位 " + result.moves.size + " 首曲目的播放记录（历史 " +
            movedHistory + "、书签 " + movedBookmarks + "、续播进度 " + movedProgress + "）"
        com.kiite.player.data.AppLog.log(
            text + "：" + result.moves.values.joinToString("; ") { it.oldPath + " -> " + it.newPath },
        )
        say(text)
    }

    // ---------- 写入标签 ----------

    fun embedCurrent() {
        val track = playback.currentTrack.value ?: return
        val att = scripts.script.value.attachment ?: track.primaryScript
        viewModelScope.launch {
            setBusy("embed", "正在写入标签…")
            val result = if (att != null) {
                repo.embedFromScript(track.path, att.scriptPath)
            } else {
                val text = scripts.script.value.parsed?.plainText
                if (text.isNullOrBlank()) TagWriteResult.Failed("没有可写入的台本") else repo.embed(track.path, text)
            }
            setBusy("embed", null)
            refreshTagBackupCount()
            say(describe(result))
        }
    }

    fun embedProject(projectPath: String) {
        val tracks = tracksOfProject(projectPath).filter { it.hasScript }
        if (tracks.isEmpty()) {
            say("该项目没有可写入的台本")
            return
        }
        viewModelScope.launch {
            var ok = 0
            var skipped = 0
            var failed = 0
            tracks.forEachIndexed { i, track ->
                setBusy("embed", "写入标签 ${i + 1}/${tracks.size}…")
                val att = track.primaryScript
                if (att == null) { skipped++; return@forEachIndexed }
                when (repo.embedFromScript(track.path, att.scriptPath)) {
                    is TagWriteResult.Written -> ok++
                    is TagWriteResult.Unsupported -> skipped++
                    is TagWriteResult.Failed -> failed++
                }
            }
            setBusy("embed", null)
            refreshTagBackupCount()
            say("写入完成：成功 $ok，跳过 $skipped，失败 $failed")
        }
    }

    fun embedAll() {
        viewModelScope.launch {
            val tracks = (library.scan.value?.tracks ?: emptyList()).filter { it.hasScript }
            if (tracks.isEmpty()) { say("没有可写入的台本"); return@launch }
            var ok = 0; var skipped = 0; var failed = 0
            tracks.forEachIndexed { i, track ->
                setBusy("embed", "写入标签 ${i + 1}/${tracks.size}…")
                val att = track.primaryScript ?: run { skipped++; return@forEachIndexed }
                when (repo.embedFromScript(track.path, att.scriptPath)) {
                    is TagWriteResult.Written -> ok++
                    is TagWriteResult.Unsupported -> skipped++
                    is TagWriteResult.Failed -> failed++
                }
            }
            setBusy("embed", null)
            refreshTagBackupCount()
            say("全库写入完成：成功 $ok，跳过 $skipped，失败 $failed")
        }
    }

    private fun describe(result: TagWriteResult): String = when (result) {
        is TagWriteResult.Written -> "已写入 ${result.format} 标签"
        is TagWriteResult.Unsupported -> "该音频格式暂不支持写入标签（支持 mp3 / flac / m4a）"
        is TagWriteResult.Failed -> "写入失败：${result.message}"
    }

    // ---------- 设置 ----------

    fun setScanOnStart(v: Boolean) = viewModelScope.launch { settingsStore.setScanOnStart(v) }
    fun setEmbedOnImport(v: Boolean) = viewModelScope.launch { settingsStore.setEmbedOnImport(v) }
    fun setAutoScroll(v: Boolean) = viewModelScope.launch { settingsStore.setAutoScroll(v) }
    fun setScrollSpeed(v: Float) = viewModelScope.launch { settingsStore.setScrollSpeed(v) }
    fun setFontScale(v: Float) = viewModelScope.launch { settingsStore.setFontScale(v) }
    fun setThemeMode(v: String) = viewModelScope.launch { settingsStore.setThemeMode(v) }
    fun setDisplayMode(v: String) = viewModelScope.launch {
        settingsStore.setDisplayMode(com.kiite.player.core.DisplayMode.of(v).id)
    }
    fun setSkinStyle(v: String) = viewModelScope.launch { settingsStore.setSkinStyle(v) }
    fun setShowPlaylist(v: Boolean) = viewModelScope.launch { settingsStore.setShowPlaylist(v) }
    fun setNoUpdatePrompt(v: Boolean) = viewModelScope.launch { settingsStore.setNoUpdatePrompt(v) }
    fun setPlaylistAutoScroll(v: Boolean) = viewModelScope.launch { settingsStore.setPlaylistAutoScroll(v) }
    fun setMultiAppPlayback(v: Boolean) = viewModelScope.launch {
        settingsStore.setMultiAppPlayback(v)
        say(if (v) "已开启与其他应用同时播放" else "已关闭与其他应用同时播放")
    }
    fun setVideoGestureGuideSeen(v: Boolean) = viewModelScope.launch { settingsStore.setVideoGestureGuideSeen(v) }

    /** 重新统计已备份的原始文件数。 */
    private fun refreshTagBackupCount() = viewModelScope.launch {
        _tagBackupCount.value = repo.tagBackupCount()
    }

    /** 把写标签前的原始文件恢复回去（覆盖被改写的版本）。 */
    fun restoreTagBackups() {
        viewModelScope.launch {
            setBusy("restore", "正在恢复标签备份…")
            val n = withContext(kotlinx.coroutines.Dispatchers.IO) { repo.restoreTagBackups() }
            setBusy("restore", null)
            say(if (n > 0) "已恢复 $n 个原始音频文件" else "没有可恢复的备份（原始文件可能已被移动或删除）")
        }
    }

    fun setBackgroundImage(path: String?) = viewModelScope.launch {
        settingsStore.setBackgroundImage(path)
        say(if (path == null) "已清除自定义背景图" else "已设置自定义背景图")
    }

    fun setBackgroundPreset(id: String) = viewModelScope.launch { settingsStore.setBackgroundPreset(id) }
    fun setCardAlpha(v: Float) = viewModelScope.launch { settingsStore.setCardAlpha(v) }
    fun setBackgroundBlur(v: Float) = viewModelScope.launch { settingsStore.setBackgroundBlur(v) }
    fun setLiveBlur(v: Boolean) = viewModelScope.launch { settingsStore.setLiveBlur(v) }
    fun setGlassTier(v: String) = viewModelScope.launch { settingsStore.setGlassTier(v) }
    fun setReduceTransparency(v: Boolean) =
        viewModelScope.launch { settingsStore.setReduceTransparency(v) }
    fun setSimplifiedMotion(v: Boolean) = viewModelScope.launch { settingsStore.setSimplifiedMotion(v) }

    /** 主题色是否跟随封面。关掉时立刻回默认主题色，不用等下一次切歌。 */
    fun setThemeFromCover(v: Boolean) = viewModelScope.launch {
        settingsStore.setThemeFromCover(v)
        if (!v) _coverAccent.value = null
    }

    /** 桌面歌词「只显示歌词」模式：浮窗里的按钮调这里，落盘后由 setAppearance 生效。 */
    fun setLyricLyricsOnly(v: Boolean) = viewModelScope.launch {
        settingsStore.setLyricLyricsOnly(v)
    }
    fun setHideR18(v: Boolean) = viewModelScope.launch {
        settingsStore.setHideR18(v)
        applyCloudR18Filter()
    }
    fun setLyricOverlay(v: Boolean) = viewModelScope.launch { settingsStore.setLyricOverlay(v) }

    fun setLyricScale(v: Float) = viewModelScope.launch { settingsStore.setLyricScale(v) }

    fun setLyricSize(widthDp: Float, heightDp: Float) =
        viewModelScope.launch { settingsStore.setLyricSize(widthDp, heightDp) }

    fun setLyricCollapsed(v: Boolean) = viewModelScope.launch { settingsStore.setLyricCollapsed(v) }

    /**
     * 当前是不是深色：桌面歌词浮窗不在 Compose 里，拿不到 `isSystemInDarkTheme()`，
     * 只能照 `themeMode` 自己判一遍（「跟随系统」= 读系统的 night 配置）。
     */
    private fun isDarkTheme(s: AppSettings): Boolean =
        when (com.kiite.player.ui.theme.ThemeMode.of(s.themeMode)) {
            com.kiite.player.ui.theme.ThemeMode.SYSTEM ->
                (getApplication<Application>().resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
            com.kiite.player.ui.theme.ThemeMode.DARK -> true
            com.kiite.player.ui.theme.ThemeMode.LIGHT -> false
        }
    fun setAccentColor(v: String) = viewModelScope.launch { settingsStore.setAccentColor(v) }
    fun markVersionSeen(v: String) = viewModelScope.launch { settingsStore.setSeenVersion(v) }

    /**
     * 首启引导走完（勾选同意并点「同意并开始使用」）之后写一次盘，之后不再自动弹出。
     *
     * 同时记下内容是哪一版：只写「看过」的话，引导以后再加一步（比如这次的条款页）
     * 老用户就永远看不到了。
     *
     * 先改内存态再落盘：设置页的「已同意 / 未同意」读的是 `_settings`，等 DataStore
     * 写完再回灌会留一帧「刚同意完、进设置还是未同意」的窗口 —— 用户报的就是这个。
     * 两个字段一次给全，`onboardingTrigger` 不会看到「seen=true 但 version 还是 0」的中间态。
     */
    fun markOnboardingDone() {
        _settings.value = _settings.value.copy(
            onboardingSeen = true,
            onboardingVersion = ONBOARDING_GUIDE_VERSION,
            // 首启引导已经讲过基本能力：新装用户顺手把教程记成已看，不马上再弹一份教程
            featureTourSeen = maxOf(_settings.value.featureTourSeen, FEATURE_TOUR_VERSION),
        )
        viewModelScope.launch {
            settingsStore.setOnboardingDone(ONBOARDING_GUIDE_VERSION, FEATURE_TOUR_VERSION)
        }
    }

    /** 更新后的新功能教程走完：记下已看到哪一版（独立于首启引导版本）。 */
    fun markFeatureTourDone() {
        _settings.value = _settings.value.copy(
            featureTourSeen = maxOf(_settings.value.featureTourSeen, FEATURE_TOUR_VERSION),
        )
        viewModelScope.launch { settingsStore.setFeatureTourDone(FEATURE_TOUR_VERSION) }
    }

    // ---------- 缓存占用与清理 ----------

    private val _cacheBytes = MutableStateFlow(0L)

    /** 图片 / 封面缓存的总占用，给设置页「清理缓存」那行的副标题用。 */
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    /** 进设置页时算一次（读盘要遍历目录，不能放在组合里直接算）。 */
    fun refreshCacheSize() = viewModelScope.launch {
        _cacheBytes.value = CacheManager.sizeBytes(getApplication())
    }

    /**
     * 清缓存：只动 `cacheDir`（Coil 磁盘缓存 + 封面临时文件），
     * 曲库索引、历史、书签、已购台账、下载的音频都不碰 —— 见 [CacheManager]。
     */
    fun clearCache() = viewModelScope.launch {
        val freed = CacheManager.clear(getApplication())
        _cacheBytes.value = CacheManager.sizeBytes(getApplication())
        say("已清理缓存 " + CacheManager.format(freed) + "，曲库、历史、书签与已下载文件都没动")
    }

    /**
     * 手动重看引导（设置 → 关于 → 功能介绍）。
     *
     * 和 `libraryIntent` 同一套「请求 + 消费一次」的写法：引导是盖在全屏最上层的一层，
     * 只有 AppRoot 能画它，而入口在设置子页最深处，一层层传参会把三四个签名都污染掉。
     */
    private val _onboardingReplay = MutableStateFlow(false)
    val onboardingReplay: StateFlow<Boolean> = _onboardingReplay.asStateFlow()

    fun replayOnboarding() {
        _onboardingReplay.value = true
    }

    fun consumeOnboardingReplay() {
        _onboardingReplay.value = false
    }

    /** 手动重看「新功能教程」（设置 → 关于 → 新功能教程 / 更新日志弹窗）。 */
    private val _featureTourReplay = MutableStateFlow(false)
    val featureTourReplay: StateFlow<Boolean> = _featureTourReplay.asStateFlow()

    fun replayFeatureTour() {
        _featureTourReplay.value = true
    }

    fun consumeFeatureTourReplay() {
        _featureTourReplay.value = false
    }
    fun setBackgroundDim(v: Float) = viewModelScope.launch { settingsStore.setBackgroundDim(v) }
    fun setPlayerLayout(v: String) = viewModelScope.launch { settingsStore.setPlayerLayout(v) }
    fun setMiniBallEnabled(v: Boolean) = viewModelScope.launch { settingsStore.setMiniBallEnabled(v) }

    fun setScriptLineHeight(v: Float) = viewModelScope.launch { settingsStore.setScriptLineHeight(v) }
    fun setScriptFontFamily(v: String) = viewModelScope.launch { settingsStore.setScriptFontFamily(v) }
    fun setScriptTheme(v: String) = viewModelScope.launch { settingsStore.setScriptTheme(v) }

    fun setScriptImageParallel(v: Boolean) = viewModelScope.launch { settingsStore.setScriptImageParallel(v) }

    fun setScriptImageSplitRatio(v: Float) = viewModelScope.launch { settingsStore.setScriptImageSplitRatio(v) }

    /** 从系统选择器拿到的 Uri 直接复制进应用内部存储，不依赖路径还原。 */
    fun setBackgroundFromUri(uri: Uri) {
        viewModelScope.launch {
            val path = repo.saveBackgroundImage(uri)
            if (path != null) {
                settingsStore.setBackgroundImage(path)
                say("背景图已更换")
            } else {
                say("这张图片读不出来（可能不是图片），请换一张")
            }
        }
    }

    /** 云盘等无法还原成路径的台本，先复制进应用内部存储再指定。 */
    fun assignScriptFromUri(trackPath: String, uri: Uri) {
        viewModelScope.launch {
            val path = repo.importScript(uri)
            if (path != null) assignScript(trackPath, path) else say("这个文件读不出来，请换一个")
        }
    }

    fun countAudio(dir: File) = library.countAudio(dir)


    // ---------- 字幕与 AI（P1）----------
    /**
     * 曲目行的台本概要：把已生成的 AI 字幕稿一并纳入（与播放页按 track.path 读取同一份结果），
     * 避免详情页只认磁盘台本而误报「未匹配到台本」。已有磁盘台本时沿用原概要。
     */
    fun scriptSummaryOf(
        track: TrackEntry,
        aiDoc: com.kiite.player.data.ai.AiSubtitleDoc? =
            if (track.primaryScript == null) aiTasks.docFor(track.path) else null,
    ): String = com.kiite.player.core.ProjectTexts.scriptSummary(
        track,
        aiScriptLines = aiDoc?.lines?.size ?: 0,
        aiScriptTranslated = aiDoc?.hasTranslation == true,
    )

    private fun resolvedAiMode(doc: com.kiite.player.data.ai.AiSubtitleDoc, mode: String): String {
        val hasTr = doc.hasTranslation
        return when (mode) {
            com.kiite.player.data.ai.AiDisplayModes.TRANSLATED,
            com.kiite.player.data.ai.AiDisplayModes.BILINGUAL ->
                if (hasTr) mode else com.kiite.player.data.ai.AiDisplayModes.ORIGINAL
            else -> com.kiite.player.data.ai.AiDisplayModes.ORIGINAL
        }
    }

    fun aiDocumentFor(trackKey: String): com.kiite.player.data.ai.AiSubtitleDoc? = aiTasks.docFor(trackKey)

    fun aiModelsForGenerate(): List<com.kiite.player.data.ai.AiModelEntry> {
        val asr = aiTasks.catalog.find(_settings.value.aiAsrModelId)
            ?: aiTasks.catalog.models.firstOrNull { it.kind == com.kiite.player.data.ai.AiModelKinds.ASR }
        val required = asr?.let { listOf(it) + it.dependsOn.mapNotNull(aiTasks.catalog::find) }.orEmpty()
        return required.distinctBy { it.modelId }.filterNot { aiTasks.hasModel(it.modelId) }
    }

    fun aiModelsForTranslation(): List<com.kiite.player.data.ai.AiModelEntry> {
        if (_settings.value.aiTranslateBackend.startsWith("cloud")) return emptyList()
        return listOfNotNull(aiTasks.localMtModel()).filterNot { aiTasks.hasModel(it.modelId) }
    }

    fun aiTranslationConfigured(): Boolean {
        val settings = _settings.value
        if (!settings.aiTranslateBackend.startsWith("cloud")) return aiModelsForTranslation().isEmpty()
        val cfg = aiTasks.cloudStore.load()
        val profileId = settings.aiTranslateBackend.removePrefix("cloud:")
            .takeIf { it.isNotBlank() && settings.aiTranslateBackend.startsWith("cloud:") }
            ?: settings.aiCloudActiveProfile
        val profile = cfg.profiles.firstOrNull { it.id == (profileId?.takeIf(String::isNotBlank) ?: cfg.activeProfileId) }
            ?: return false
        return profile.baseUrl.isNotBlank() && profile.model.isNotBlank() &&
            aiTasks.cloudStore.loadApiKey(profile.id)?.isNotBlank() == true
    }

    fun aiFileReady(modelId: String, path: String): Boolean {
        val model = aiTasks.findModel(modelId) ?: return false
        val file = model.files.firstOrNull { it.path == path } ?: return false
        return aiTasks.manager.isFileReady(model, file)
    }
    fun aiModelReady(modelId: String): Boolean = aiTasks.hasModel(modelId)
    fun aiModelUsedBytes(modelId: String): Long = aiTasks.findModel(modelId)?.let { aiTasks.readyBytes(it) } ?: 0L
    fun modelTask(modelId: String) = downloadTasks.value.firstOrNull {
        it.active && (it.spec as? DownloadJobSpec.Model)?.id == modelId
    }

    fun aiDownloadModel(modelId: String): String? {
        val model = aiTasks.findModel(modelId) ?: return null
        if (aiTasks.hasModel(modelId)) return null
        val result = downloadBoard.submit(DownloadTaskKind.MODEL, model.displayName, "model:$modelId:${model.versionTag}",
            DownloadJobSpec.Model(modelId, model.versionTag))
        offerDownload(result)
        return result.task.id
    }
    fun aiDownloadRecommended() { aiTasks.catalog.recommended().forEach { aiDownloadModel(it.modelId) } }
    fun aiCancelDownload(modelId: String) { modelTask(modelId)?.let { pauseDownloadTask(it.id) } }
    fun aiDeleteModel(modelId: String): Boolean = modelTask(modelId) == null && aiTasks.deleteModel(modelId)
    fun aiTargetLabel(): String = com.kiite.player.ai.translate.AiLanguages.displayName(_settings.value.aiTranslateTargetLang)
    fun aiCloudConfig(): com.kiite.player.data.ai.CloudAiConfig = aiTasks.cloudStore.load()
    fun aiCloudApiKey(profileId: String): String = aiTasks.cloudStore.loadApiKey(profileId).orEmpty()

    private var cloudRevision = 0L

    fun aiSaveCloudProfile(profile: com.kiite.player.data.ai.CloudAiProfile, apiKey: String?) {
        cloudRevision++
        val ok = aiTasks.cloudStore.upsertProfile(profile)
        if (ok && !apiKey.isNullOrBlank()) aiTasks.cloudStore.saveApiKey(profile.id, apiKey.trim())
        if (ok) viewModelScope.launch { settingsStore.setAiCloudActiveProfile(profile.id) }
        say(if (ok) "云端 API 配置已保存" else "云端 API 配置保存失败")
    }

    fun aiDeleteCloudProfile(profileId: String) {
        cloudRevision++
        aiTasks.cloudStore.removeProfile(profileId)
        if (_settings.value.aiCloudActiveProfile == profileId) {
            viewModelScope.launch { settingsStore.setAiCloudActiveProfile(null) }
        }
    }

    fun setAiAsrModelId(v: String) = viewModelScope.launch { settingsStore.setAiAsrModelId(v) }
    fun setAiAsrSourceLang(v: String) = viewModelScope.launch { settingsStore.setAiAsrSourceLang(v) }
    fun setAiAsrShowEventTags(v: Boolean) = viewModelScope.launch { settingsStore.setAiAsrShowEventTags(v) }
    fun setAiAsrAutoTranslate(v: Boolean) = viewModelScope.launch { settingsStore.setAiAsrAutoTranslate(v) }
    fun setAiAsrHotwords(v: String) = viewModelScope.launch { settingsStore.setAiAsrHotwords(v) }
    fun setAiMtStyle(v: String) = viewModelScope.launch { settingsStore.setAiMtStyle(v) }
    fun setAiGlossary(v: String) = viewModelScope.launch { settingsStore.setAiGlossary(v) }
    fun setAiTranslateBackend(v: String) = viewModelScope.launch { settingsStore.setAiTranslateBackend(v) }
    fun setAiTranslateTargetLang(v: String) = viewModelScope.launch { settingsStore.setAiTranslateTargetLang(v) }
    fun setAiAutoSwitchAiScript(v: Boolean) = viewModelScope.launch { settingsStore.setAiAutoSwitchAiScript(v) }
    fun setAiNetworkMode(v: String) = viewModelScope.launch { settingsStore.setAiNetworkMode(v) }
    fun setAiCleartextOrigins(v: String) = viewModelScope.launch { settingsStore.setAiCleartextOrigins(v) }
    fun setAiDisplayLanguage(v: String) {
        viewModelScope.launch { settingsStore.setAiDisplayLanguage(v) }
        reapplyAiDoc(v)
    }
    fun setAiBilingualTranslatedFirst(v: Boolean) {
        viewModelScope.launch { settingsStore.setAiBilingualTranslatedFirst(v) }
        reapplyAiDoc()
    }

    private fun reapplyAiDoc(modeOverride: String? = null) {
        val path = playback.currentTrack.value?.path ?: return
        val doc = aiActiveDoc.value?.takeIf { it.trackKey == path } ?: aiTasks.docFor(path) ?: return
        if (scripts.script.value.attachment?.scriptPath != "ai://${doc.docId}") return
        val settings = _settings.value
        val mode = resolvedAiMode(doc, modeOverride ?: settings.aiDisplayLanguage)
        scripts.loadGenerated(
            doc.docId,
            com.kiite.player.data.ai.AiSubtitleRenderer.toParsedScript(doc, mode, settings.aiBilingualTranslatedFirst),
            "AI 字幕",
        )
    }

    private fun applyAiDocToDisplay(
        doc: com.kiite.player.data.ai.AiSubtitleDoc,
        recordPrevious: Boolean,
        modeOverride: String? = null,
    ) {
        val settings = _settings.value
        val resolver = com.kiite.player.domain.ai.SubtitlePresentationResolver
        val cur = scripts.script.value
        val prevKey = when {
            cur.attachment != null && !cur.fromEmbedded -> resolver.KEY_MANUAL
            cur.fromEmbedded || !cur.parsed?.plainText.isNullOrBlank() -> resolver.KEY_EMBEDDED
            remoteSubtitle.value.parsed != null -> resolver.KEY_REMOTE
            else -> null
        }
        if (recordPrevious && prevKey != null && prevKey != resolver.KEY_AI) {
            aiTasks.store.saveSourcePrefs(resolver.recordPrevious(aiTasks.store.loadSourcePrefs(), doc.trackKey, prevKey))
        }
        val display = aiTasks.loadDocIntoActive(doc.trackKey, settings.aiTranslateTargetLang) ?: return
        val mode = resolvedAiMode(display, modeOverride ?: settings.aiDisplayLanguage)
        scripts.loadGenerated(
            doc.docId,
            com.kiite.player.data.ai.AiSubtitleRenderer.toParsedScript(display, mode, settings.aiBilingualTranslatedFirst),
            "AI 字幕",
        )
        if (recordPrevious && prevKey != null && prevKey != resolver.KEY_AI) {
            say("已切换到 AI 生成字幕（共 ${doc.lines.size} 句）· 可在台本详情里切回" + resolver.label(prevKey))
        }
    }

    private fun onAiTaskStatus(st: com.kiite.player.domain.ai.AiTaskStatus) {
        if (st.running) return
        if (st.stage != "done" && st.stage != "failed" && st.stage != "cancelled") return
        val key = st.trackKey
        val track = playback.currentTrack.value
        if (key != null && track != null && track.path == key) {
            val doc = aiTasks.docFor(key)
            if (doc != null && doc.lines.isNotEmpty()) {
                val resolver = com.kiite.player.domain.ai.SubtitlePresentationResolver
                val prefs = aiTasks.store.loadSourcePrefs()
                val locked = prefs.lockedSourceKey[key]
                val settings = _settings.value
                val allow = locked == resolver.KEY_AI ||
                    (locked == null && settings.aiAutoSwitchAiScript && track.primaryScript == null)
                if (allow) applyAiDocToDisplay(doc, recordPrevious = st.stage == "done")
            }
        }
        val msg = if (st.stage == "failed") st.error else st.message
        if (!msg.isNullOrBlank()) say(msg)
    }

    private val pendingAiJobs = mutableMapOf<String, kotlinx.coroutines.Job>()
    private val _aiWaits = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val aiWaits = _aiWaits.asStateFlow()

    fun cancelAiWait(path: String) {
        pendingAiJobs[path]?.cancel()
        _aiWaits.value = _aiWaits.value - path
    }

    fun processScript(track: TrackEntry, state: ScriptCoverage, modelIds: List<String> = emptyList()) {
        val path = track.path
        if (pendingAiJobs[path]?.isActive == true || aiQueue.value.any { it.isActive && it.trackKey == path }) return
        fun dependencies(s: com.kiite.player.data.AppSettings) = buildList<Any?> {
            add(s.aiTranslateTargetLang)
            if (!state.available) addAll(listOf(s.aiAsrModelId, s.aiAsrSourceLang, s.aiAsrAutoTranslate, s.aiAsrHotwords, s.aiAsrShowEventTags))
            if (state.available || s.aiAsrAutoTranslate) {
                addAll(listOf(s.aiTranslateBackend, s.aiGlossary, s.aiMtStyle))
                if (s.aiTranslateBackend.startsWith("cloud")) addAll(listOf(cloudRevision, s.aiCloudActiveProfile, s.aiNetworkMode, s.aiCleartextOrigins))
            }
        }
        val config = settings.value
        val expected = dependencies(config)
        if (state.language != config.aiTranslateTargetLang || state.error != null || state.complete) return
        val ids = modelIds.mapNotNull(::aiDownloadModel)
        val attempts = ids.associateWith { id -> downloadBoard.find(id)?.let { if (it.running) it.attempt else it.attempt + 1 } }
        if (ids.isNotEmpty()) _aiWaits.value = _aiWaits.value + (path to ids)
        val job = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                if (ids.isNotEmpty()) {
                    val result = downloadTasks.first { tasks ->
                        val group = ids.map { id -> tasks.find { it.id == id } }
                        group.any { it == null || it.retryable || it.resumable } || group.all { it?.status == com.kiite.player.core.DownloadTaskStatus.COMPLETED }
                    }
                    if (ids.any { id -> result.none { it.id == id && it.status == com.kiite.player.core.DownloadTaskStatus.COMPLETED && it.attempt == attempts[id] } }) {
                        say("模型下载已暂停、重试或失败，请在下载管理检查后重新确认")
                        return@launch
                    }
                }
                val source = withContext(Dispatchers.IO) {
                    val media = File(path)
                    if (!media.isFile) error("音频不可用，请先下载或重新扫描")
                    if (media.length() != track.sizeBytes || media.lastModified() != track.modifiedMs) error("音频已变化，请重新扫描")
                    parseScriptForTrack(track)
                }
                val doc = withContext(Dispatchers.IO) { aiTasks.docFor(path) }
                if (dependencies(settings.value) != expected || library.trackOf(path) != track ||
                    ScriptCoverage.from(state.language, source, doc) != state || modelIds.any { !aiModelReady(it) }) {
                    retryCoverage(path)
                    say("音轨、台本、模型或设置已变化，请重新确认")
                    return@launch
                }
                if (state.available) {
                    if (!aiTranslationConfigured()) { say("请先检查翻译配置"); return@launch }
                    if (source != null) aiTranslateScript(track, source.first, source.second)
                    else aiTranslateDocument(track)
                } else aiGenerateForTrack(track)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say(e.message ?: "读取台本失败，请重试")
            } finally {
                if (pendingAiJobs[path] == coroutineContext[kotlinx.coroutines.Job]) {
                    pendingAiJobs.remove(path)
                    _aiWaits.value = _aiWaits.value - path
                }
            }
        }
        pendingAiJobs[path] = job
        job.start()
    }

    /**
     * 作品页多选后的批量处理：逐首复用 [processScript] 的校验、模型等待与入队逻辑。
     * 识别与翻译都通过 AiTaskController 的串行队列执行，这里只负责一次提交多首。
     */
    fun processScripts(items: List<Pair<TrackEntry, ScriptCoverage>>, modelIds: List<String> = emptyList()) {
        if (items.isEmpty()) return
        var accepted = 0
        for ((track, state) in items) {
            val before = pendingAiJobs.size + aiQueue.value.count { it.isActive }
            processScript(track, state, modelIds)
            val after = pendingAiJobs.size + aiQueue.value.count { it.isActive }
            if (after > before) accepted++
        }
        if (items.size > 1 && accepted > 0) say("已加入 AI 队列：$accepted 首（串行处理）")
    }

    fun aiGenerateForCurrent() {
        val track = playback.currentTrack.value ?: run { say("当前没有正在播放的本地曲目"); return }
        aiGenerateForTrack(track)
    }

    fun aiGenerateForTrack(track: TrackEntry) {
        val title = File(track.path).nameWithoutExtension
        val queued = aiTasks.queue.value.any { it.isActive && it.trackKey == track.path }
        if (queued) { say("该音轨已有 AI 任务，请稍候"); return }
        aiTasks.generate(track.path, track.path, title, _settings.value)
    }

    fun aiTranslateCurrentDoc(onlyFailed: Boolean = false) {
        val track = playback.currentTrack.value ?: run { say("当前没有正在播放的本地曲目"); return }
        aiTranslateDocument(track, onlyFailed)
    }

    fun aiTranslateDocument(track: TrackEntry, onlyFailed: Boolean = false) {
        val doc = aiTasks.docFor(track.path) ?: aiActiveDoc.value?.takeIf { it.trackKey == track.path }
        if (doc == null || doc.lines.isEmpty()) { say("当前没有可翻译的字幕"); return }
        if (onlyFailed && doc.lines.none { it.status == com.kiite.player.data.ai.AiSubtitleLine.STATUS_FAILED }) {
            say("没有失败的翻译行"); return
        }
        aiTasks.translate(doc, File(track.path).nameWithoutExtension, _settings.value, onlyFailed)
    }

    fun aiTranslateExistingScript() {
        val track = playback.currentTrack.value ?: run { say("当前没有正在播放的本地曲目"); return }
        val script = scripts.script.value
        val attachment = script.attachment ?: run { say("当前没有可翻译的台本"); return }
        val parsed = script.parsed ?: run { say("台本还没有读取完成"); return }
        aiTranslateScript(track, attachment.scriptPath, parsed)
    }

    fun aiTranslateScript(track: TrackEntry, scriptPath: String, parsed: ParsedScript) {
        if (parsed.isEmpty) { say("这份台本没有可翻译的文字"); return }
        val timed = parsed.timedLines
        val textLines = if (timed.isNotEmpty()) {
            timed.map { Triple(it.startMs, it.endMs, it.text) }
        } else {
            parsed.plainText.lines().map { Triple(0L, 0L, it) }
        }
        if (textLines.isEmpty()) { say("这份台本没有可翻译的文字"); return }
        val fingerprint = if (timed.isNotEmpty()) {
            com.kiite.player.core.ReadingState.fingerprintTimed(timed)
        } else {
            com.kiite.player.core.ReadingState.fingerprintPlain(parsed.plainText)
        }
        val existing = aiTasks.docFor(track.path)
        val doc = if (
            existing != null && existing.sourceKind == com.kiite.player.data.ai.AiSubtitleDoc.SOURCE_EXISTING &&
            existing.sourceScriptFingerprint == fingerprint && existing.lines.size == textLines.size
        ) {
            existing.copy(untimed = timed.isEmpty())
        } else {
            com.kiite.player.data.ai.AiSubtitleDoc(
                untimed = timed.isEmpty(),
                docId = aiTasks.store.docIdFor(track.path),
                trackKey = track.path,
                trackPathAtCreation = track.path,
                sourceKind = com.kiite.player.data.ai.AiSubtitleDoc.SOURCE_EXISTING,
                sourceScriptFingerprint = fingerprint,
                createdAtEpochMs = System.currentTimeMillis(),
                lines = textLines.map { (start, end, text) ->
                    com.kiite.player.data.ai.AiSubtitleLine(start, end ?: start, text)
                },
            )
        }
        val queued = aiTasks.queue.value.any { it.isActive && it.trackKey == track.path }
        if (queued) { say("该音轨已有 AI 任务，请稍候"); return }
        aiTasks.translate(doc, File(track.path).nameWithoutExtension, _settings.value)
    }

    suspend fun parseScriptForTrack(track: TrackEntry): Pair<String, ParsedScript>? {
        val attachment = track.primaryScript
        if (attachment != null) return attachment.scriptPath to repo.parseScript(attachment.scriptPath)
        val text = track.embeddedLyrics?.takeIf { it.isNotBlank() } ?: return null
        return "embedded://${track.path}" to com.kiite.player.core.ScriptParser().parseText("embedded.txt", text)
    }

    /** 从播放页台本框跳到「设置 → 字幕与 AI」页（AppRoot 监听并切页）。 */
    fun consumeAiSettingsRequest() { _aiSettingsRequests.value = 0 }

    fun requestOpenAiSettings() {
        _aiSettingsRequests.value = _aiSettingsRequests.value + 1
    }

    /** 当前是否已就绪「语音识别模型 + VAD」，可立即生成字幕。 */
    fun aiCanGenerate(): Boolean {
        val settings = _settings.value
        val asr = aiTasks.catalog.find(settings.aiAsrModelId)
            ?: aiTasks.catalog.models.firstOrNull { it.kind == com.kiite.player.data.ai.AiModelKinds.ASR }
            ?: return false
        val vad = aiTasks.catalog.models.firstOrNull { it.kind == com.kiite.player.data.ai.AiModelKinds.VAD }
            ?: return false
        return aiTasks.hasModel(asr.modelId) && aiTasks.hasModel(vad.modelId)
    }

    fun aiShowTranslation() {
        val track = playback.currentTrack.value ?: return
        val doc = aiTasks.loadDocIntoActive(track.path, settings.value.aiTranslateTargetLang) ?: return
        if (!doc.hasTranslation) {
            say("还没有${aiTargetLabel()}译文，请先翻译")
            return
        }
        val resolver = com.kiite.player.domain.ai.SubtitlePresentationResolver
        val prefs = aiTasks.store.loadSourcePrefs()
        aiTasks.store.saveSourcePrefs(resolver.userSelect(prefs, track.path, resolver.KEY_AI))
        val cur = _settings.value.aiDisplayLanguage
        val mode = if (cur == com.kiite.player.data.ai.AiDisplayModes.ORIGINAL) {
            com.kiite.player.data.ai.AiDisplayModes.BILINGUAL
        } else {
            cur
        }
        if (mode != cur) viewModelScope.launch { settingsStore.setAiDisplayLanguage(mode) }
        scripts.loadGenerated(
            doc.docId,
            com.kiite.player.data.ai.AiSubtitleRenderer.toParsedScript(doc, mode, _settings.value.aiBilingualTranslatedFirst),
            "AI 字幕",
        )
        say("已显示${aiTargetLabel()}译文")
    }

    fun aiCancelTask() = aiTasks.cancelTask()
    fun aiClearFinishedQueue() = aiTasks.clearFinished()
    fun aiRemoveQueued(itemId: String) = aiTasks.removeQueued(itemId)

    /** 云端 API 测试连接（用表单里的 Base URL / 模型 / Key 发 1 句固定日译中）。 */
    fun aiTestCloudConnection(baseUrl: String, model: String, apiKey: String) {
        val settings = _settings.value
        val origins = settings.aiCleartextOrigins.lines().map { it.trim() }.filter { it.isNotEmpty() }
        _aiCloudTest.value = null
        viewModelScope.launch {
            _aiCloudTest.value = com.kiite.player.domain.ai.AiCloudTestResult(false, "正在测试连接…")
            val result = aiTasks.testCloudConnection(
                baseUrl = baseUrl,
                model = model,
                apiKey = apiKey,
                networkMode = settings.aiNetworkMode,
                customCleartextOrigins = origins,
            )
            _aiCloudTest.value = result
            say(result.message)
        }
    }

    /** 逐句编辑 AI 译文（标记 userEdited，重翻默认保护；清空则恢复未翻译）。 */
    fun aiEditTranslation(doc: com.kiite.player.data.ai.AiSubtitleDoc, index: Int, text: String): Boolean {
        if (playback.currentTrack.value?.path != doc.trackKey || aiActiveDoc.value != doc) {
            say("音轨或台本已变化，请重新打开编辑器")
            return false
        }
        val edited = com.kiite.player.data.ai.AiTranslationEditor.editTranslation(doc, index, text) ?: return false
        if (!aiTasks.saveEditedDoc(doc, edited)) {
            say("保存失败，请等待该轨任务结束后重新打开编辑器")
            return false
        }
        if (scripts.script.value.attachment?.scriptPath == "ai://" + doc.docId) reapplyAiDoc()
        say("已保存第 ${index + 1} 句译文（重翻时默认保护手动修改）")
        return true
    }

    /** 删除当前曲目的 AI 字幕稿（文档 / 派生 SRT / 断点与来源偏好）；若正在显示 AI 稿则回到原台本。 */
    fun aiDeleteCurrentDoc(): Boolean {
        val track = playback.currentTrack.value ?: run { say("当前没有正在播放的本地曲目"); return false }
        if (aiQueue.value.any { it.isActive && it.trackKey == track.path }) { say("请先结束该轨的 AI 任务"); return false }
        val doc = aiTasks.docFor(track.path) ?: run { say("这首还没有 AI 字幕"); return false }
        val resolver = com.kiite.player.domain.ai.SubtitlePresentationResolver
        val prefs = aiTasks.store.loadSourcePrefs()
        aiTasks.store.saveSourcePrefs(
            com.kiite.player.data.ai.AiSourcePrefs(
                previousSourceKey = prefs.previousSourceKey - track.path,
                lockedSourceKey = prefs.lockedSourceKey - track.path,
            ),
        )
        val ok = aiTasks.store.delete(doc.docId)
        aiTasks.changed(track.path)
        if (aiActiveDoc.value?.trackKey == track.path || aiActiveDoc.value?.docId == doc.docId) {
            aiTasks.clearActiveDoc()
        }
        if (scripts.script.value.attachment?.scriptPath == "ai://" + doc.docId) scripts.loadFor(track)
        say(if (ok) "已删除该曲 AI 字幕" else "删除 AI 字幕时部分文件未能移除")
        return ok
    }

    /**
     * 把当前 AI 字幕导出为 SRT 到曲目所在目录（不覆盖任何已有文件，重名自动加序号），
     * 并通过显式手动关联设为该曲人工台本（只写 ManualLinks，不改原台本或音频）。
     */
    fun aiSetAsHumanScript(): Boolean {
        val track = playback.currentTrack.value ?: run { say("当前没有正在播放的本地曲目"); return false }
        val doc = aiTasks.docFor(track.path)
            ?: aiActiveDoc.value?.takeIf { it.trackKey == track.path }
            ?: run { say("还没有可设为台本的 AI 字幕"); return false }
        if (doc.lines.isEmpty()) { say("AI 字幕为空"); return false }
        val mode = if (doc.hasTranslation) {
            com.kiite.player.data.ai.AiDisplayModes.BILINGUAL
        } else {
            com.kiite.player.data.ai.AiDisplayModes.ORIGINAL
        }
        val content = com.kiite.player.data.ai.AiSubtitleRenderer.renderSrt(
            doc,
            mode,
            _settings.value.aiBilingualTranslatedFirst,
        )
        val audio = File(track.path)
        val dir = audio.parentFile ?: run { say("无法定位曲目所在目录"); return false }
        if (!dir.isDirectory) { say("曲目所在目录不可用"); return false }
        val rawBase = audio.nameWithoutExtension.ifBlank { "kiite-ai-subtitle" }
        val base = rawBase.replace(Regex("[\\/:*?\"<>|]"), "_")
        val extension = if (doc.untimed) "txt" else "srt"
        var target = File(dir, "$base.ai.$extension")
        var seq = 2
        while (target.exists()) {
            target = File(dir, "$base.ai ($seq).$extension")
            seq++
        }
        val written = runCatching { target.writeText(content, Charsets.UTF_8) }.isSuccess
        if (!written) { say("写入人工台本失败：无法写入曲目目录"); return false }
        val resolver = com.kiite.player.domain.ai.SubtitlePresentationResolver
        val prefs = aiTasks.store.loadSourcePrefs()
        if (prefs.lockedSourceKey[track.path] == resolver.KEY_AI) {
            aiTasks.store.saveSourcePrefs(
                prefs.copy(lockedSourceKey = prefs.lockedSourceKey - track.path),
            )
        }
        assignScript(track.path, target.absolutePath)
        say("已设为该曲人工台本：" + target.name)
        return true
    }

    /** 把当前作品（同目录曲目）尚未生成 AI 字幕的曲目整批排队（串行执行）。 */
    fun aiEnqueueFolder() {
        val track = playback.currentTrack.value ?: run { say("当前没有正在播放的本地曲目"); return }
        val tracks = tracksOfProject(track.folderPath)
        val targets = tracks.filter { aiTasks.docFor(it.path) == null }.ifEmpty { tracks }
        if (targets.isEmpty()) { say("当前作品没有可排队的曲目"); return }
        aiTasks.enqueueGenerate(
            targets.map {
                com.kiite.player.domain.ai.AiQueueRequest(it.path, it.path, File(it.path).nameWithoutExtension)
            },
            _settings.value,
        )
        say("已加入 AI 字幕队列：" + targets.size + " 首（串行执行）")
    }

    /** SAF 手动导入模型文件：按大小 + SHA-256 校验，匹配目录里缺失的文件。 */
    fun aiImportModel(modelId: String, uri: android.net.Uri): Boolean {
        val model = aiTasks.findModel(modelId) ?: return false
        val missing = model.files.filterNot { aiTasks.manager.isFileReady(model, it) }
        if (missing.isEmpty()) {
            say("该模型文件已齐全")
            return true
        }
        val resolver = getApplication<Application>().contentResolver
        for (file in missing) {
            val outcome = runCatching {
                resolver.openInputStream(uri)?.use { input ->
                    aiTasks.manager.importFile(model, file, input)
                } ?: throw java.io.IOException("无法读取所选文件")
            }.getOrNull()
            if (outcome == com.kiite.player.data.ai.AiImportOutcome.OK) {
                val nowReady = aiTasks.manager.isReady(model)
                if (nowReady) aiTasks.manager.writeManifest(model)
                _aiRevision.value = _aiRevision.value + 1
                say(
                    if (nowReady) "模型「${model.displayName}」导入完成"
                    else "已导入 ${file.path}，还需导入该模型的其余文件",
                )
                return true
            }
        }
        say("所选文件与「${model.displayName}」缺少的文件大小或 SHA-256 不匹配")
        return false
    }

    fun aiPreviousSourceKey(): String? {
        val track = playback.currentTrack.value ?: return null
        return aiTasks.store.loadSourcePrefs().previousSourceKey[track.path]
            ?.takeIf { it != com.kiite.player.domain.ai.SubtitlePresentationResolver.KEY_AI }
    }

    fun aiSelectSource(key: String) {
        val track = playback.currentTrack.value ?: run { say("当前没有正在播放的本地曲目"); return }
        val resolver = com.kiite.player.domain.ai.SubtitlePresentationResolver
        val prefs = aiTasks.store.loadSourcePrefs()
        if (key == resolver.KEY_AI) {
            val doc = aiTasks.docFor(track.path)
            if (doc == null || doc.lines.isEmpty()) { say("这首还没有 AI 字幕"); return }
            aiTasks.store.saveSourcePrefs(resolver.userSelect(prefs, track.path, key))
            applyAiDocToDisplay(doc, recordPrevious = false)
        } else {
            aiTasks.store.saveSourcePrefs(resolver.userSelect(prefs, track.path, key))
            scripts.loadFor(track)
        }
        say("已切换到" + resolver.label(key))
    }

    fun aiSwitchBackFromAi() {
        val track = playback.currentTrack.value ?: run { say("当前没有正在播放的本地曲目"); return }
        val resolver = com.kiite.player.domain.ai.SubtitlePresentationResolver
        val prefs = aiTasks.store.loadSourcePrefs()
        val (next, prev) = resolver.switchBack(prefs, track.path)
        val target = prev ?: run { say("没有可切回的来源"); return }
        aiTasks.store.saveSourcePrefs(next)
        scripts.loadFor(track)
        say("已切回" + resolver.label(target))
    }

    val downloadFocus = MutableStateFlow<String?>(null)
    val downloadOffers = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 8)
    fun openDownloads(taskId: String = "") { downloadFocus.value = taskId }
    internal fun offerDownload(result: com.kiite.player.core.SubmitResult) {
        downloadOffers.tryEmit((if (result.added) "已加入下载管理" else result.message) to result.task.id)
    }

    fun say(text: String) {
        viewModelScope.launch { _message.emit(text) }
    }

    override fun onCleared() {
        lyricOverlay.hide()
        connection.release()
        readingSaveJob?.cancel()
        runCatching { readingPositionStore.save(readingPositions.value) }
        super.onCleared()
    }

    // ---------- 初始化（必须放在类体最后，见上方注释） ----------

    init {
        com.kiite.player.data.AppLog.init(getApplication())
        com.kiite.player.data.AppLog.log("应用启动 v" + com.kiite.player.AppInfo.VERSION_NAME)
        viewModelScope.launch {
            settingsStore.settings.collect { s ->
                val first = _settings.value == AppSettings()
                _settings.value = s
                if (first) {
                    playback.setPlayMode(s.playMode)
                    // 音效设置从持久化装回来（服务启动时也会自己装，两边一致）
                    _audioFx.value = com.kiite.player.core.AudioFx.sanitize(
                        com.kiite.player.core.AudioFxSettings(
                            enabled = s.eqEnabled,
                            gains = com.kiite.player.core.AudioFx.decodeGains(s.eqGains),
                            bassBoost = s.eqBass,
                            virtualizer = s.eqVirtualizer,
                            loudnessGainMb = s.eqLoudness,
                        ),
                    )
                    loadSmartCollections()
                    loadSearchHistory()
                    if (s.scanOnStart && s.rootPath != null && !_restrictedMode.value) rescan()
                }
            }
        }
        viewModelScope.launch {
            runCatching { connection.connect() }
                .onSuccess { c ->
                    playback.attach(c)
                    playback.applyPlayMode(playback.playMode.value)
                    // 若后台播放服务还活着（界面被重建 / 从通知回来）：把「正在播放」还原到界面。
                    // 放在 restoreQueueIfNeeded 之前：服务里已有队列时它记下当前曲目，
                    // 后面的 restoreQueueIfNeeded 看到 mediaItemCount > 0 会直接跳过，不会重复播报一次换曲。
                    playback.restoreFromController(c)
                    playback.restoreQueueIfNeeded()
                }
                .onFailure { say("播放服务连接失败：${it.message}") }
        }
        viewModelScope.launch {
            while (true) {
                playback.tick()
                // 定时器 / A-B 循环在播放服务里跑，通知由它写进队列，这里取出来给用户看
                com.kiite.player.playback.PlaybackService.consumeNotice()?.let { say(it) }
                delay(400)
            }
        }
        // 台本悬浮窗：开关 × 有媒体 → 挂/摘；进度 tick 同步当前行（进程由前台播放服务保活）
        viewModelScope.launch {
            combine(_settings, playback.player) { s, p -> s to p.hasMedia }
                .collect { (s, hasMedia) ->
                    lyricOverlay.setAppearance(isDarkTheme(s), s.skinStyle, s.accentColor, s.lyricLyricsOnly)
                    lyricOverlay.setSize(s.lyricWidth, s.lyricHeight)
                    lyricOverlay.setScale(s.lyricScale)
                    lyricOverlay.setCollapsed(s.lyricCollapsed)
                    // 位置放在 show() 之前灌进去：窗口一挂上就该在用户上次放的地方，
                    // 而不是先闪一下默认位置再跳过去。没存过（-1）时 setPosition 会跳过。
                    lyricOverlay.setPosition(s.lyricPosX, s.lyricPosY)
                    if (s.lyricOverlay && hasMedia) lyricOverlay.show() else lyricOverlay.hide()
                }
        }
        // 浮窗上的「关闭」「字号」「拖拽缩放」「收成球」，写回设置后由上面的 collect 自然生效
        lyricOverlay.onRequestClose = {
            viewModelScope.launch {
                settingsStore.setLyricOverlay(false)
                _message.emit("已关闭桌面台本悬浮窗（播放页 / 设置里可重新开启）")
            }
        }
        lyricOverlay.onScaleChange = { v ->
            viewModelScope.launch { settingsStore.setLyricScale(v) }
        }
        lyricOverlay.onSizeChange = { w, h ->
            viewModelScope.launch { settingsStore.setLyricSize(w, h) }
        }
        lyricOverlay.onCollapsedChange = { collapsed ->
            viewModelScope.launch { settingsStore.setLyricCollapsed(collapsed) }
        }
        // 拖动松手才写盘：拖动过程中每帧都写 DataStore 会把它写成瓶颈
        lyricOverlay.onPositionChange = { x, y ->
            viewModelScope.launch { settingsStore.setLyricPosition(x, y) }
        }
        // 双击浮窗 / 控制条「回 App」= 把已经在跑的 Activity 提到前台。
        // singleTop + REORDER_TO_FRONT：不会新开一页，也不会丢播放状态。
        lyricOverlay.onRequestOpenApp = {
            runCatching {
                getApplication<Application>().startActivity(
                    android.content.Intent(
                        getApplication(),
                        com.kiite.player.MainActivity::class.java,
                    ).addFlags(
                        android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                            android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
                    ),
                )
            }
        }
        viewModelScope.launch {
            // 整个 PlayerState 带进来：浮窗右上角要显示「00:23 / 04:12」，光有 position 不够
            combine(scripts.script, playback.player) { s, p -> s.parsed to p }
                .collect { (parsed, state) ->
                    lyricOverlay.update(
                        parsed,
                        state.positionMs,
                        playback.currentTrack.value?.baseName,
                        state.durationMs,
                    )
                }
        }
        viewModelScope.launch {
            library.loadManualLinks()
            library.loadHiddenProjects()
            library.loadIgnoredScriptTracks()
        }
        // 主题色跟随封面：有在播作品（含暂停）时用封面主色，没播就回默认主题色。
        // 采样放在 IO 线程，颜色算完才发出去，避免在组合里同步解码 bitmap。
        viewModelScope.launch {
            combine(
                currentCover,
                settingsStore.settings.map { it.themeFromCover }.distinctUntilChanged(),
            ) { cover, fromCover -> cover to fromCover }
                .distinctUntilChanged()
                .collect { (cover, fromCover) ->
                    if (!fromCover || cover == null) {
                        _coverAccent.value = null
                        return@collect
                    }
                    val cached = com.kiite.player.ui.theme.CoverPalette.cached(cover)
                    _coverAccent.value = cached ?: withContext(Dispatchers.IO) {
                        com.kiite.player.ui.theme.CoverPalette.sample(cover)
                    }
                }
        }
        dlsiteBox.load()
        // 启动就把 DLsite 会话接回来并验证一次：以前只在进设置页时才验证，用户每次
        // 冷启动看到的都是「未登录 / 需要重新验证」，哪怕 Cookie 其实还在。
        dlsiteBox.restoreSession()
        loadRatings()
        loadTags()
        loadWorkMeta()
        loadProgress()
        historyLog.load()
        marks.load()
        loadCalibrations()
        // 历史写盘线程：挂在这个 scope 上，ViewModel 结束时会一起收掉
        historyLog.startWriter()
        dlsiteBox.loadDownloadedCodes()
        refreshTagBackupCount()
        // 启动后静默检查一次新版本
        viewModelScope.launch {
            kotlinx.coroutines.delay(4_000)
            val info = withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.kiite.player.data.UpdateChecker.check()
            }
            if (info != null) {
                com.kiite.player.data.AppLog.log("发现新版本 " + info.tag + "（弹窗已" + (if (_settings.value.noUpdatePrompt) "关闭" else "开启") + "）")
                updateCandidate = info
                if (!_settings.value.noUpdatePrompt) _update.value = info
            }
        }
        // 若后台播放服务还活着，重连后把「正在播放」的状态还原到界面
        // （已在上面同一次 connect 里完成；以前这里另起一个 collect 再连一次，
        //  两个协程同时建 MediaController，监听会挂两份）。
        // asmr.one 下载：控制器在应用级作用域里跑，这里只做「提示 + 完成后重扫」
        viewModelScope.launch {
            asmrBox.events.collect { say(it) }
        }
        viewModelScope.launch {
            var prevRunning = false
            asmrBox.state.collect { st ->
                val wasRunning = prevRunning
                prevRunning = st?.running == true
                // 下载刚结束（完成/失败/取消都算）→ 落盘的文件需要重新扫进曲库
                if (wasRunning && st?.running == false) {
                    if (st.completed) {
                        noteDownloadedWork(
                            projectPath = st.savedDir,
                            code = st.code,
                            title = st.title,
                            sourceR18 = st.sourceR18,
                        )
                    }
                    if (st.completed || st.okCount > 0) library.rescan()
                }
                // 把下载器状态回写到任务看板（D1）
                val board = com.kiite.player.domain.DownloadTasks.getOrNull()
                val taskId = activeAsmrTaskId
                if (board != null && taskId != null && st != null) {
                    when {
                        st.running -> board.progress(
                            id = taskId,
                            doneBytes = st.doneBytes + st.fileDoneBytes.coerceAtLeast(0L),
                            totalBytes = -1L,
                            fileIndex = st.index,
                            fileCount = st.total,
                            fileName = st.fileName,
                            speedBps = st.speedBps,
                        )
                        st.completed -> {
                            board.complete(taskId, st.savedFiles)
                            activeAsmrTaskId = null
                        }
                        st.paused -> {
                            board.pause(taskId)
                            activeAsmrTaskId = null
                        }
                        st.cancelled -> {
                            board.cancel(taskId)
                            activeAsmrTaskId = null
                        }
                        st.failed -> {
                            board.fail(taskId, com.kiite.player.core.DownloadErrors.classify(st.status))
                            activeAsmrTaskId = null
                        }
                    }
                }
            }
        }
        // DLsite 下载同理：跑在应用级作用域，这里只转发提示与（非压缩包的）重扫
        viewModelScope.launch {
            dlsiteBox.downloadEvents.collect { say(it) }
        }
        viewModelScope.launch {
            var prevRunning = false
            dlsiteBox.downloadState.collect { st ->
                val wasRunning = prevRunning
                prevRunning = st?.running == true
                if (wasRunning && st?.completed == true) {
                    val dlsiteCode = st.code?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
                    noteDownloadedWork(
                        projectPath = null,
                        code = dlsiteCode,
                        title = dlsiteCode?.let { dlsiteBox.works.value[it]?.title }.orEmpty(),
                        sourceR18 = dlsiteCode?.let { dlsiteBox.works.value[it]?.r18 } == true,
                    )
                    library.rescan()
                }
                val board = com.kiite.player.domain.DownloadTasks.getOrNull()
                val taskId = activeDlsiteTaskId
                if (board != null && taskId != null && st != null) {
                    when {
                        st.running -> board.progress(
                            id = taskId,
                            doneBytes = st.doneBytes,
                            totalBytes = st.totalBytes,
                            fileIndex = st.fileIndex,
                            fileCount = st.fileCount,
                            fileName = st.fileName,
                            speedBps = st.speedBps,
                        )
                        st.completed -> {
                            board.complete(
                                taskId,
                                st.savedPaths.ifEmpty { listOfNotNull(st.savedPath) },
                            )
                            activeDlsiteTaskId = null
                        }
                        st.paused -> {
                            board.pause(taskId)
                            activeDlsiteTaskId = null
                        }
                        st.cancelled -> {
                            board.cancel(taskId)
                            activeDlsiteTaskId = null
                        }
                        st.failed -> {
                            board.fail(taskId, com.kiite.player.core.DownloadErrors.classify(st.status))
                            activeDlsiteTaskId = null
                        }
                    }
                }
            }
        }
        // 任务队列调度：一次只跑一个任务，按提交顺序自动接着跑下一个
        startDownloadScheduler()
        // 下载完成后是否被「隐藏 R18」屏蔽：扫描结果、DLsite 元数据、设置变化时重新判定
        viewModelScope.launch {
            combine(
                library.scan,
                dlsiteBox.works,
                _settings,
                pendingR18Checks,
            ) { scan, _works, settings, pending -> Triple(scan, settings, pending) }
                .collect { (scan, settings, pending) ->
                    evaluatePendingR18(scan, settings, pending)
                }
        }
        // 更新包下载完成并通过 SHA-256 校验：若弹窗此前被「稍后」关掉，重新弹出来给安装入口
        viewModelScope.launch {
            var prev = updateDownloader.state.value
            updateDownloader.state.collect { st ->
                if (st is com.kiite.player.update.UpdateDownloadState.Verified &&
                    prev !is com.kiite.player.update.UpdateDownloadState.Verified
                ) {
                    val info = updateCandidate
                    if (info != null && info.tag == st.tag && _update.value == null) {
                        _update.value = info
                    }
                }
                prev = st
            }
        }
    }
}

/**
 * 首页某个入口 → 曲库的一次性条件。
 *
 * 这是纯 UI 层的「跳转参数」，不进 DataStore：只有首页点下去的那一下有意义，
 * 曲库消费完就丢。所有字段都可空，`null` 表示「这一项不动」。
 */
data class LibraryIntent(
    /** 排序方式：name / code / tracks / release / recent / played / plays。 */
    val sortMode: String? = null,
    /** 升降序；点「最近添加 / 最常播放」时必须把升序拨回降序，否则落到曲库是最旧/最少的那批。 */
    val asc: Boolean? = null,
    val query: String? = null,
    val circle: String? = null,
    val voiceActor: String? = null,
    val tag: String? = null,
    /** 直接打开某个作品的详情页（首页「最近在听」「建议」封面用）。 */
    val projectPath: String? = null,
    /** 进曲库时先把上一轮的筛选整体清掉，只留这次带的条件。 */
    val resetFilters: Boolean = false,
    /**
     * 在线来源：`"dlsite"` / `"asmrone"`，null = 不进在线搜索。
     *
     * 首页那两个入口只能「落到能搜的地方」：曲库消费后打开独立搜索页、把来源标签
     * 预选到对应站点。取值用字符串而不是枚举，是为了不把 UI 层的跳转参数
     * 变成需要跨层共享的类型（这一整个 data class 都留在 UI 层）。
     */
    val source: String? = null,
    /** 跨页打开云端作品详情：`"asmrone"` / `"dlsite"`，配合 [cloudId]。 */
    val cloudSource: String? = null,
    val cloudId: String? = null,
    /** 进曲库后直接打开统一收藏中心（本机收藏 / DLsite / kikoeru）。 */
    val openFavorites: Boolean = false,
)
