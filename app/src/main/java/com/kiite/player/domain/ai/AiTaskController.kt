package com.kiite.player.domain.ai

import android.content.Context
import com.kiite.player.ai.asr.AsrConfig
import com.kiite.player.ai.translate.AiLanguages
import com.kiite.player.ai.translate.Glossary
import com.kiite.player.ai.translate.LlamaMtProvider
import com.kiite.player.ai.translate.MtOptions
import com.kiite.player.ai.translate.MtStyles
import com.kiite.player.ai.translate.OpenAiCompatibleMtProvider
import com.kiite.player.ai.translate.TranslationLine
import com.kiite.player.ai.translate.TranslationProvider
import com.kiite.player.data.AppSettings
import com.kiite.player.data.KeystoreSecretCipher
import com.kiite.player.data.ai.AiModelCatalog
import com.kiite.player.data.ai.AiModelCatalogLoader
import com.kiite.player.data.ai.AiModelDownloader
import com.kiite.player.data.ai.AiModelEntry
import com.kiite.player.data.ai.AiModelKinds
import com.kiite.player.data.ai.AiModelManager
import com.kiite.player.data.ai.AiSubtitleDoc
import com.kiite.player.data.ai.AiSubtitleLine
import com.kiite.player.data.ai.AiSubtitleStore
import com.kiite.player.data.ai.AiDownloadState
import com.kiite.player.data.ai.CleartextMode
import com.kiite.player.data.ai.CloudAiConfigStore
import com.kiite.player.data.ai.CloudAiHttpClient
import com.kiite.player.data.ai.CloudHttpGate
import com.kiite.player.download.AiTaskService
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 当前 AI 任务（ASR / 翻译）的界面状态。 */
data class AiTaskStatus(
    val running: Boolean = false,
    /** `asr` / `translate`。 */
    val kind: String = "",
    val trackKey: String? = null,
    val title: String = "",
    /** `decoding` / `transcribing` / `translating` / `done` / `failed` / `cancelled`。 */
    val stage: String = "",
    val done: Long = 0,
    val total: Long = 0,
    val error: String? = null,
    val message: String? = null,
    val finishedAtMs: Long = 0L,
) {
    val percent: Int?
        get() = if (total > 0L) ((done * 100L) / total).toInt().coerceIn(0, 100) else null

    val stageLabel: String
        get() = when (stage) {
            "decoding" -> "解码音频"
            "transcribing" -> "识别字幕"
            "translating" -> "翻译字幕"
            "done" -> "已完成"
            "failed" -> "失败"
            "cancelled" -> "已取消"
            else -> stage
        }
}

/** 排队项状态：`queued` / `running` / `done` / `failed` / `cancelled`。 */
data class AiQueueItem(
    val id: String,
    /** `generate` / `translate` / `translateFailed`。 */
    val kind: String,
    val trackKey: String,
    val mediaPath: String,
    val title: String,
    val state: String = "queued",
    val message: String? = null,
) {
    val isActive: Boolean get() = state == "queued" || state == "running"
}

data class AiQueueRequest(val trackKey: String, val mediaPath: String, val title: String)

/**
 * AI 字幕应用级控制器（单例见 [AiTasks]）：
 * - 模型目录 / 管理器 / 下载器 / 字幕存储 / 云端配置的应用级入口；
 * - 串行执行「ASR（+ 可选翻译）」与「翻译已有稿」，状态通过 [status] 暴露给 UI 与前台服务；
 * - 阶段间确定性释放模型（ASR recognizer 释放后再加载 Hy-MT3），避免两个大模型同时常驻。
 */
class AiTaskController(context: Context, private val scope: CoroutineScope) {

    private val app = context.applicationContext

    val catalog: AiModelCatalog = runCatching { AiModelCatalogLoader.load(app) }.getOrElse { AiModelCatalog() }
    val manager: AiModelManager = AiModelManager(File(app.filesDir, AiModelManager.AI_MODELS_DIR))
    val downloader: AiModelDownloader = AiModelDownloader(catalog, manager, scope)
    val store: AiSubtitleStore = AiSubtitleStore(app.filesDir)
    val cloudStore: CloudAiConfigStore = CloudAiConfigStore(app.filesDir, KeystoreSecretCipher("kiite_ai_cloud_key"))

    private val runner = AiSubtitleTaskRunner(store)
    private val lock = Any()
    private var job: Job? = null
    private var generation = 0
    private var localProvider: LlamaMtProvider? = null

    private val _status = MutableStateFlow(AiTaskStatus())
    val status: StateFlow<AiTaskStatus> = _status.asStateFlow()

    /** 多曲目串行队列（整批排队 / 单曲任务都从这里走）。 */
    private val _queue = MutableStateFlow<List<AiQueueItem>>(emptyList())
    val queue: StateFlow<List<AiQueueItem>> = _queue.asStateFlow()

    private val pendingDocs = HashMap<String, AiSubtitleDoc>()
    private val options = HashMap<String, AppSettings>()
    private var activeKey: String? = null
    private var activeLanguage: String? = null
    private val _changes = MutableStateFlow<Map<String, Long>>(emptyMap())
    val changes = _changes.asStateFlow()

    fun changed(key: String) = synchronized(lock) {
        _changes.value = _changes.value + (key to ((_changes.value[key] ?: 0L) + 1))
    }

    private val _activeDoc = MutableStateFlow<AiSubtitleDoc?>(null)
    val activeDoc: StateFlow<AiSubtitleDoc?> = _activeDoc.asStateFlow()

    fun findModel(modelId: String): AiModelEntry? = catalog.find(modelId)
    fun hasModel(modelId: String): Boolean = catalog.find(modelId)?.let { manager.isReady(it) } == true
    fun readyBytes(model: AiModelEntry): Long = manager.usedBytes(model)
    fun localMtModel(): AiModelEntry? = catalog.models.firstOrNull { it.kind == AiModelKinds.MT }

    // ── 模型下载 ───────────────────────────────────────────────────────────
    fun downloadModel(modelId: String) {
        downloader.start(modelId)
        AiTaskService.start(app)
    }

    fun cancelDownload(modelId: String) {
        downloader.cancel(modelId)
    }

    fun deleteModel(modelId: String): Boolean {
        if (_status.value.running) return false
        val model = catalog.find(modelId) ?: return false
        downloader.cancel(modelId)
        val ok = manager.deleteModel(model)
        downloader.clearState(modelId)
        return ok
    }

    // ── 任务控制（串行队列）───────────────────────────────────────────────
    fun cancelTask() {
        synchronized(lock) {
            runCatching { localProvider?.cancelCurrent() }
            job?.cancel()
            job = null
            generation++
            _queue.value = _queue.value.map {
                if (it.isActive) it.copy(state = "cancelled", message = "已取消") else it
            }
            pendingDocs.clear()
            options.clear()
            val cur = _status.value
            _status.value = AiTaskStatus(
                running = false,
                kind = cur.kind,
                trackKey = cur.trackKey,
                title = cur.title,
                stage = "cancelled",
                message = "AI 任务已取消",
                finishedAtMs = System.currentTimeMillis(),
            )
        }
    }

    /** 取消一切进行中的 AI 任务与模型下载（通知栏「取消」动作）。 */
    fun cancelAll() {
        cancelTask()
        for (model in catalog.models) downloader.cancel(model.modelId)
    }

    /** 移除队列里还没开始的任务（不打断正在运行的）。 */
    fun removeQueued(itemId: String) {
        synchronized(lock) {
            if (_queue.value.none { it.id == itemId && it.state == "queued" }) return
            _queue.value = _queue.value.filterNot { it.id == itemId }
            pendingDocs.remove(itemId)
            options.remove(itemId)
        }
    }

    /** 清掉已结束（完成/失败/取消）的队列记录。 */
    fun clearFinished() {
        synchronized(lock) {
            _queue.value = _queue.value.filter { it.isActive }
        }
    }

    /** 查找曲目已有的 AI 字幕稿。 */
    fun docFor(trackKey: String): AiSubtitleDoc? = store.loadForTrack(trackKey)

    /** 把一首或多首曲目加入「生成字幕」队列（已完成中的同曲目会被跳过，不重复排队）。 */
    fun enqueueGenerate(requests: List<AiQueueRequest>, settings: AppSettings) {
        if (requests.isEmpty()) return
        synchronized(lock) {
            val activeKeys = _queue.value.filter { it.isActive }.map { it.trackKey }.toSet()
            val add = requests.distinctBy { it.trackKey }.filter { it.trackKey !in activeKeys }
                .map { r ->
                    AiQueueItem(
                        id = java.util.UUID.randomUUID().toString(),
                        kind = "generate",
                        trackKey = r.trackKey,
                        mediaPath = r.mediaPath,
                        title = r.title,
                    )
                }
            if (add.isEmpty()) return
            add.forEach { options[it.id] = settings }
            _queue.value = _queue.value + add
            startWorkerLocked()
        }
    }

    /** 单曲生成（兼容入口，内部走队列）。 */
    fun generate(
        trackKey: String,
        mediaPath: String,
        title: String,
        settings: AppSettings,
        onFinished: (AiTaskStatus) -> Unit = {},
    ) {
        enqueueGenerate(listOf(AiQueueRequest(trackKey, mediaPath, title)), settings)
    }

    /** 翻译已有稿（AI 原稿或从人工/内嵌字幕转换来的 existing 稿）；[onlyFailed] 只重试失败行。 */
    fun translate(
        doc: AiSubtitleDoc,
        title: String,
        settings: AppSettings,
        onlyFailed: Boolean = false,
        onFinished: (AiTaskStatus) -> Unit = {},
    ) {
        synchronized(lock) {
            val activeSameKey = _queue.value.any { it.isActive && it.trackKey == doc.trackKey }
            if (activeSameKey) return
            val item = AiQueueItem(
                id = java.util.UUID.randomUUID().toString(),
                kind = if (onlyFailed) "translateFailed" else "translate",
                trackKey = doc.trackKey,
                mediaPath = doc.trackPathAtCreation,
                title = title,
            )
            pendingDocs[item.id] = doc.forTarget(settings.aiTranslateTargetLang)
            options[item.id] = settings
            _queue.value = _queue.value + item
            startWorkerLocked()
        }
    }

    private fun startWorkerLocked() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (true) {
                val (next, gen, settings) = synchronized(lock) {
                    if (job?.isCancelled == true || !coroutineContext[Job]!!.isActive) return@launch
                    val item = _queue.value.firstOrNull { it.state == "queued" } ?: run {
                        job = null
                        return@launch
                    }
                    updateItem(item.id) { it.copy(state = "running", message = null) }
                    Triple(item, ++generation, options.remove(item.id)!!)
                }
                try {
                    AiTaskService.start(app)
                    when (next.kind) {
                        "translate", "translateFailed" -> {
                            val onlyFailed = next.kind == "translateFailed"
                            val doc = synchronized(lock) { pendingDocs.remove(next.id) }
                                ?: store.loadForTrack(next.trackKey)
                            if (doc == null) {
                                fail(gen, "translate", next.trackKey, next.title, "找不到要翻译的字幕稿")
                            } else {
                                runTranslate(gen, doc, next.title, settings, onlyFailed)
                            }
                        }
                        else -> runGenerate(gen, next.trackKey, next.mediaPath, next.title, settings)
                    }
                } catch (e: CancellationException) {
                    changed(next.trackKey)
                    updateItem(next.id) { it.copy(state = "cancelled", message = "已取消") }
                    throw e
                } catch (t: Throwable) {
                    fail(gen, next.kind, next.trackKey, next.title, t.message?.takeIf { it.isNotBlank() } ?: "AI 任务失败")
                }
                if (synchronized(lock) { gen != generation }) return@launch
                changed(next.trackKey)
                val st = _status.value
                val ok = st.stage == "done"
                updateItem(next.id) {
                    it.copy(
                        state = if (ok) "done" else "failed",
                        message = st.error ?: st.message,
                    )
                }
            }
        }
    }

    private fun updateItem(id: String, transform: (AiQueueItem) -> AiQueueItem) {
        synchronized(lock) {
            _queue.value = _queue.value.map { if (it.id == id) transform(it) else it }
        }
    }

    private suspend fun runGenerate(gen: Int, trackKey: String, mediaPath: String, title: String, settings: AppSettings) {
        val asrModel = catalog.find(settings.aiAsrModelId)
            ?: catalog.models.firstOrNull { it.kind == AiModelKinds.ASR }
        val vadModel = catalog.models.firstOrNull { it.kind == AiModelKinds.VAD }
        if (asrModel == null || vadModel == null) {
            fail(gen, "asr", trackKey, title, "模型目录缺少语音识别或 VAD 组件")
            return
        }
        if (!manager.isReady(asrModel)) {
            fail(gen, "asr", trackKey, title, "缺少语音识别模型「${asrModel.displayName}」（约 ${AiModelDownloader.formatBytes(asrModel.sizeBytes)}），请先在「设置 → 字幕与 AI」下载或导入")
            return
        }
        if (!manager.isReady(vadModel)) {
            fail(gen, "asr", trackKey, title, "缺少公共组件「${vadModel.displayName}」（约 ${AiModelDownloader.formatBytes(vadModel.sizeBytes)}），请先在「设置 → 字幕与 AI」下载")
            return
        }
        val mediaFile = File(mediaPath)
        if (!mediaFile.isFile) {
            fail(gen, "asr", trackKey, title, "音频文件不存在：$mediaPath")
            return
        }
        val vadFile = manager.fileOf(vadModel, vadModel.files.first())
        setStatus(gen, AiTaskStatus(running = true, kind = "asr", trackKey = trackKey, title = title, stage = "decoding"))
        val doc = runner.transcribe(
            trackKey = trackKey,
            trackPath = mediaPath,
            mediaFile = mediaFile,
            senseVoiceDir = manager.modelDir(asrModel),
            vadModelFile = vadFile,
            asrConfig = AsrConfig(
                modelDir = manager.modelDir(asrModel),
                language = settings.aiAsrSourceLang.ifBlank { AiLanguages.AUTO },
                useItn = true,
                threads = 2,
                engine = if (asrModel.modelId.startsWith("qwen3")) {
                    AsrConfig.ENGINE_QWEN3
                } else {
                    AsrConfig.ENGINE_SENSEVOICE
                },
                hotwords = if (asrModel.modelId.startsWith("qwen3")) qwenHotwords(settings) else "",
            ),
            modelId = asrModel.modelId,
            modelRevision = asrModel.sourceCommit,
            sourceLang = settings.aiAsrSourceLang,
            showEventTags = settings.aiAsrShowEventTags,
            onProgress = { stage, done, total ->
                val cur = _status.value
                setStatus(gen, cur.copy(running = true, kind = "asr", stage = stage, done = done, total = total))
            },
            onDocUpdated = { d -> setActiveDoc(gen, d) },
        )
        setActiveDoc(gen, doc)
        if (doc.lines.isEmpty()) {
            succeed(gen, "asr", trackKey, title, "未识别到有效语音内容")
            return
        }
        var finalDoc = doc
        if (settings.aiAsrAutoTranslate) {
            val bundle = buildProvider(settings)
            if (bundle == null) {
                succeed(gen, "asr", trackKey, title, "AI 原文字幕已生成；未找到可用的翻译后端（请先下载本地翻译模型或配置云端 API）")
                return
            }
            localProvider = bundle.llama
            try {
                setStatus(gen, AiTaskStatus(running = true, kind = "translate", trackKey = trackKey, title = title, stage = "translating"))
                finalDoc = runner.translate(
                    doc = doc,
                    provider = bundle.provider,
                    targetLang = settings.aiTranslateTargetLang,
                    sourceLang = settings.aiAsrSourceLang,
                    providerKind = bundle.kind,
                    modelOrApiFingerprint = bundle.fingerprint,
                    options = mtOptions(settings),
                    glossaryHash = glossaryHash(settings),
                    onProgress = { stage, done, total ->
                        setStatus(gen, _status.value.copy(running = true, kind = "translate", stage = stage, done = done, total = total))
                    },
                    onDocUpdated = { d -> setActiveDoc(gen, d) },
                )
                setActiveDoc(gen, finalDoc)
            } catch (e: CancellationException) {
                setActiveDoc(gen, doc)
                throw e
            } catch (t: Throwable) {
                setActiveDoc(gen, doc)
                fail(gen, "translate", trackKey, title, "AI 原文字幕已生成；翻译失败：${t.message ?: "请检查翻译后端配置"}")
                return
            } finally {
                localProvider = null
                bundle.close()
            }
        }
        val failed = finalDoc.lines.count { it.status == AiSubtitleLine.STATUS_FAILED }
        if (failed > 0 && !finalDoc.hasTranslation) {
            fail(gen, "translate", trackKey, title, "识别原文已保留，全部翻译失败，请检查翻译配置后重试")
            return
        }
        val msg = buildString {
            append("AI 字幕已生成（共 ${finalDoc.lines.size} 句")
            if (finalDoc.hasTranslation) append("，已翻译")
            if (failed > 0) append("，$failed 句翻译失败")
            append("）")
        }
        succeed(gen, "translate".takeIf { finalDoc.hasTranslation } ?: "asr", trackKey, title, msg)
    }

    private suspend fun runTranslate(gen: Int, doc: AiSubtitleDoc, title: String, settings: AppSettings, onlyFailed: Boolean) {
        if (doc.lines.isEmpty()) {
            fail(gen, "translate", doc.trackKey, title, "没有可翻译的字幕行")
            return
        }
        val bundle = buildProvider(settings)
        if (bundle == null) {
            val localMissing = !hasModel(localMtModel()?.modelId.orEmpty())
            fail(
                gen, "translate", doc.trackKey, title,
                if (localMissing) "本地翻译模型未下载：请在「设置 → 字幕与 AI」下载 Hy-MT3 或改用云端翻译"
                else "未配置云端翻译 API：请在「设置 → 字幕与 AI」中填写 Base URL、模型与 API Key",
            )
            return
        }
        localProvider = bundle.llama
        try {
            val target = if (AiLanguages.isValidTarget(settings.aiTranslateTargetLang)) settings.aiTranslateTargetLang else AiLanguages.ZH_CN
            setStatus(gen, AiTaskStatus(running = true, kind = "translate", trackKey = doc.trackKey, title = title, stage = "translating"))
            val updated = runner.translate(
                doc = doc,
                provider = bundle.provider,
                targetLang = target,
                sourceLang = doc.asr?.sourceLang ?: AiLanguages.AUTO,
                providerKind = bundle.kind,
                modelOrApiFingerprint = bundle.fingerprint,
                options = mtOptions(settings),
                glossaryHash = glossaryHash(settings),
                onlyFailed = onlyFailed,
                onProgress = { stage, done, total ->
                    setStatus(gen, _status.value.copy(running = true, kind = "translate", stage = stage, done = done, total = total))
                },
                onDocUpdated = { d -> setActiveDoc(gen, d) },
            )
            setActiveDoc(gen, updated)
            val failed = updated.lines.count { it.status == AiSubtitleLine.STATUS_FAILED }
            if (!updated.hasTranslation || updated.translation?.targetLang != target) {
                fail(gen, "translate", doc.trackKey, title, "没有成功翻译的句子，请检查翻译配置后重试")
                return
            }
            val msg = if (failed > 0) "翻译完成，仍有 $failed 句失败（可切换本地模型或重试失败行）" else "字幕翻译完成"
            succeed(gen, "translate", doc.trackKey, title, msg)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            fail(gen, "translate", doc.trackKey, title, "翻译失败：${t.message ?: t.javaClass.simpleName}")
        } finally {
            localProvider = null
            bundle.close()
        }
    }

    /** 本地 / 云端共用的翻译选项：术语表 + 文风预设（见计划书 §9.2 / §9.4）。 */
    private fun mtOptions(settings: AppSettings): MtOptions {
        val glossary = Glossary.parse(settings.aiGlossary)
        return MtOptions(
            glossary = glossary,
            style = MtStyles.instruction(settings.aiMtStyle),
        )
    }

    private fun glossaryHash(settings: AppSettings): String = Glossary.hash(Glossary.parse(settings.aiGlossary))

    /** Qwen3-ASR 热词：设置里的显式热词 + 术语表原文（联动），统一成 ASCII 逗号分隔。 */
    private fun qwenHotwords(settings: AppSettings): String {
        val explicit = settings.aiAsrHotwords.split(',', '，', '\n', ';', '；')
        val terms = Glossary.parse(settings.aiGlossary).keys.toList()
        return (explicit + terms)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(",")
    }

    private data class ProviderBundle(
        val provider: TranslationProvider,
        val kind: String,
        val fingerprint: String,
        val llama: LlamaMtProvider?,
        val close: () -> Unit,
    )

    /** 按当前设置构建翻译后端；本地模型未就绪 / 云端配置缺失时返回 null。 */
    private fun buildProvider(settings: AppSettings): ProviderBundle? {
        val backend = settings.aiTranslateBackend
        if (backend.startsWith("cloud")) {
            val profileId = backend.removePrefix("cloud:").takeIf { it.isNotBlank() && backend.startsWith("cloud:") }
                ?: settings.aiCloudActiveProfile
            val cfg = cloudStore.load()
            val profile = cfg.profiles.firstOrNull { it.id == (profileId?.takeIf(String::isNotBlank) ?: cfg.activeProfileId) }
                ?: return null
            val origins = settings.aiCleartextOrigins.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val gate = CloudHttpGate(
                mode = if (settings.aiNetworkMode == "lan") CleartextMode.LAN else CleartextMode.SECURE,
                customCleartextOrigins = origins,
            )
            val provider = OpenAiCompatibleMtProvider(
                http = CloudAiHttpClient(gate),
                baseUrl = profile.baseUrl,
                model = profile.model,
                apiKeyProvider = { cloudStore.loadApiKey(profile.id) },
                temperature = profile.temperature,
                maxTokens = profile.maxTokens,
                id = "cloud:${profile.id}",
            )
            return ProviderBundle(provider, "cloud", "cloud:${profile.id}:${profile.model}", null, {})
        }
        val mt = localMtModel() ?: return null
        if (!manager.isReady(mt)) return null
        val gguf = mt.files.firstOrNull() ?: return null
        val llama = LlamaMtProvider(manager.fileOf(mt, gguf).absolutePath)
        return ProviderBundle(llama, "local", mt.modelId, llama) { llama.close() }
    }

    private fun fail(gen: Int, kind: String, trackKey: String, title: String, message: String) {
        setStatus(
            gen,
            AiTaskStatus(
                running = false, kind = kind, trackKey = trackKey, title = title,
                stage = "failed", error = message, message = message, finishedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun succeed(gen: Int, kind: String, trackKey: String, title: String, message: String) {
        setStatus(
            gen,
            AiTaskStatus(
                running = false, kind = kind, trackKey = trackKey, title = title,
                stage = "done", message = message, finishedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun setStatus(gen: Int, s: AiTaskStatus) {
        synchronized(lock) {
            if (gen == generation) _status.value = s
        }
    }

    private fun setActiveDoc(gen: Int, doc: AiSubtitleDoc?) {
        synchronized(lock) {
            if (gen == generation && doc != null && activeKey == doc.trackKey) {
                _activeDoc.value = activeLanguage?.let(doc::forTarget) ?: doc
            }
        }
    }

    /** 明确读盘加载某曲已有 AI 稿（换曲 / 接入显示）。 */
    fun loadDocIntoActive(trackKey: String, language: String? = null): AiSubtitleDoc? {
        synchronized(lock) {
            activeKey = trackKey
            activeLanguage = language
            val doc = store.loadForTrack(trackKey)
            return (if (language != null) doc?.forTarget(language) else doc).also { _activeDoc.value = it }
        }
    }

    fun clearActiveDoc() = synchronized(lock) {
        activeKey = null
        _activeDoc.value = null
    }

    fun saveEditedDoc(expected: AiSubtitleDoc, doc: AiSubtitleDoc): Boolean = synchronized(lock) {
        val stored = store.loadForTrack(expected.trackKey)
        val current = activeLanguage?.let { stored?.forTarget(it) } ?: stored
        if (activeKey != expected.trackKey || doc.trackKey != expected.trackKey || doc.docId != expected.docId ||
            _queue.value.any { it.isActive && it.trackKey == expected.trackKey } ||
            current != expected || !store.save(doc)
        ) return false
        _activeDoc.value = doc
        changed(doc.trackKey)
        true
    }

    /**
     * 云端 API「测试连接」：发 1 句固定日译中测试（极小消耗），返回延迟与返回样例或错误原因。
     * 走与真实翻译相同的 [CloudHttpGate]（网络模式 + 自定义 HTTP origin）与 2 MB 响应上限。
     */
    suspend fun testCloudConnection(
        baseUrl: String,
        model: String,
        apiKey: String,
        networkMode: String,
        customCleartextOrigins: List<String>,
    ): AiCloudTestResult {
        if (baseUrl.isBlank() || model.isBlank()) return AiCloudTestResult(false, "请先填写 Base URL 与模型名")
        return try {
            val gate = CloudHttpGate(
                mode = if (networkMode == "lan") CleartextMode.LAN else CleartextMode.SECURE,
                customCleartextOrigins = customCleartextOrigins,
            )
            val provider = OpenAiCompatibleMtProvider(
                http = CloudAiHttpClient(gate),
                baseUrl = baseUrl.trim(),
                model = model.trim(),
                apiKeyProvider = { apiKey.trim() },
                id = "cloud:test",
            )
            val started = System.currentTimeMillis()
            val out = kotlinx.coroutines.withContext(Dispatchers.IO) {
                provider.translateBatch(
                    lines = listOf(TranslationLine(1, "お兄さん、おやすみなさい")),
                    sourceLang = "ja",
                    targetLang = AiLanguages.ZH_CN,
                    options = MtOptions(),
                )
            }
            val ms = System.currentTimeMillis() - started
            val sample = out.firstOrNull()?.text?.take(60).orEmpty()
            AiCloudTestResult(true, "连接成功 · ${ms} ms · 示例译文：$sample")
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            AiCloudTestResult(false, "连接失败：" + (t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName))
        }
    }
}

/** 云端连接测试结果（延迟 / 示例译文或错误原因）。 */
data class AiCloudTestResult(val ok: Boolean, val message: String)

/** 应用级单例（与 UpdateDownloads / AsmrOneDownloads 同模式）。 */
object AiTasks {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var instance: AiTaskController? = null

    fun get(context: Context): AiTaskController {
        instance?.let { return it }
        synchronized(this) {
            return instance ?: AiTaskController(context.applicationContext, scope).also { instance = it }
        }
    }
}
