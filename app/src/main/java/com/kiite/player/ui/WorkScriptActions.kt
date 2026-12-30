package com.kiite.player.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.core.SizeFormat
import com.kiite.player.core.TrackEntry
import com.kiite.player.data.ai.AiDisplayModes
import com.kiite.player.data.ai.AiSubtitleDoc
import com.kiite.player.data.ai.AiSubtitleRenderer
import com.kiite.player.domain.ai.ScriptCoverage
import com.kiite.player.ui.components.AppBottomSheet
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.Containers
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.TouchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class WorkActions(
    val header: @Composable () -> Unit,
    val label: (TrackEntry) -> String,
    val invoke: (TrackEntry) -> Unit,
    val states: Map<String, ScriptCoverage>,
)

@Composable
internal fun workActions(vm: MainViewModel, title: String, tracks: List<TrackEntry>, player: Boolean = false, pickScript: (() -> Unit)? = null): WorkActions {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val coverage by vm.coverage.collectAsStateWithLifecycle()
    val queue by vm.aiQueue.collectAsStateWithLifecycle()
    val task by vm.aiTask.collectAsStateWithLifecycle()
    val waits by vm.aiWaits.collectAsStateWithLifecycle()
    val downloads by vm.downloadTasks.collectAsStateWithLifecycle()
    val states = remember(coverage, settings.aiTranslateTargetLang, tracks) {
        coverage.filterValues { it.language == settings.aiTranslateTargetLang }
    }
    var selected by rememberSaveable(title) { mutableStateOf<String?>(null) }
    var picker by rememberSaveable(title) { mutableStateOf(false) }
    var dependency by remember(title) { mutableStateOf<Pair<TrackEntry, ScriptCoverage>?>(null) }
    var showOriginal by remember(title) { mutableStateOf(false) }
    var history by remember(title) { mutableStateOf(false) }
    var viewer by remember(title) { mutableStateOf<TrackEntry?>(null) }
    val active = queue.filter { it.isActive }.associateBy { it.trackKey }
    fun label(track: TrackEntry): String {
        val key = track.path
        val state = states[key] ?: return "查询中…"
        return when {
            waits.containsKey(key) -> "查看下载"
            active[key]?.state == "queued" -> "排队中"
            task.running && task.trackKey == key -> task.stageLabel + (task.percent?.let { " $it%" } ?: "")
            key in active -> "处理中"
            state.error != null -> "读取失败 · 重试"
            state.complete -> "查看译文"
            state.originalMatches && state.done == 0 && state.failed == 0 -> "查看台本"
            state.failed > 0 || state.done > 0 -> "继续翻译 ${state.done}/${state.total}"
            state.available -> "一键翻译"
            else -> "一键识别台本"
        }
    }
    fun run(track: TrackEntry) {
        selected = track.path
        val state = states[track.path] ?: return
        waits[track.path]?.firstOrNull()?.let { vm.openDownloads(it); return }
        if (track.path in active) { vm.requestOpenAiSettings(); return }
        if (state.error != null) { vm.retryCoverage(track.path); vm.say(state.error); return }
        history = false
        showOriginal = state.originalMatches && !state.complete && state.done == 0 && state.failed == 0
        if (state.complete || showOriginal) { viewer = track; return }
        val missing = if (state.available) vm.aiModelsForTranslation() else vm.aiModelsForGenerate()
        if (missing.isNotEmpty() || state.available && !vm.aiTranslationConfigured() || player && !state.available) {
            dependency = track to state
        } else vm.processScript(track, state)
    }
    val target = tracks.singleOrNull() ?: tracks.firstOrNull { it.path == selected }
    if (picker) AppBottomSheet(onDismissRequest = { picker = false }, title = "选择音轨处理", scrollable = false) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = Containers.scrollMaxHeight)) {
            items(tracks, key = { it.path }) { track ->
                TextAction(text = "${track.baseName} · ${label(track)}", onClick = { picker = false; run(track) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.min))
            }
        }
    }
    dependency?.let { (track, state) ->
        val translate = state.available
        val action = if (translate) "翻译" else "识别"
        val models = if (translate) vm.aiModelsForTranslation() else vm.aiModelsForGenerate()
        val ids = models.mapNotNull { model -> downloads.firstOrNull { it.active && (it.spec as? com.kiite.player.core.DownloadJobSpec.Model)?.id == model.modelId }?.id }
        AppBottomSheet(onDismissRequest = { dependency = null }, title = "AI $action · ${track.baseName}") {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (translate) Text("目标语言：${vm.aiTargetLabel()}")
            models.forEach { model ->
                Text("${model.displayName} · ${SizeFormat.text(model.sizeBytes)} · " +
                    (vm.modelTask(model.modelId)?.let { com.kiite.player.core.DownloadTaskUi.statusLabel(it) } ?: "未安装"))
            }
            if (models.isNotEmpty()) {
                PrimaryAction(text = "下载并$action", onClick = {
                    dependency = null
                    vm.processScript(track, state, models.map { it.modelId })
                })
                TextAction(text = "仅下载模型", onClick = { dependency = null; models.forEach { vm.aiDownloadModel(it.modelId) } })
                if (ids.isNotEmpty()) TextAction(text = "查看下载", onClick = { dependency = null; vm.openDownloads(ids.first()) })
            } else if (translate && !vm.aiTranslationConfigured()) {
                Text("请先配置所选云端翻译服务的地址、模型和 API Key。")
            } else PrimaryAction(text = "开始$action", onClick = { dependency = null; vm.processScript(track, state) })
            if (!translate) {
                if (pickScript != null) TextAction(text = "选择已有台本", onClick = { dependency = null; pickScript() })
                vm.aiModels.filter { it.kind == com.kiite.player.data.ai.AiModelKinds.ASR && it.modelId != settings.aiAsrModelId }.forEach { model ->
                    TextAction(text = "改用 ${model.displayName} · ${SizeFormat.text(model.sizeBytes)}", onClick = { vm.setAiAsrModelId(model.modelId) })
                }
            }
            TextAction(text = "前往 AI 配置", onClick = { dependency = null; vm.requestOpenAiSettings() })
            TextAction(text = "取消", onClick = { dependency = null })
        }
    }
    viewer?.takeIf { showOriginal }?.let { track ->
        val body by produceState("正在读取…", track.path) {
            value = withContext(Dispatchers.IO) {
                runCatching { vm.parseScriptForTrack(track)?.second?.let { parsed ->
                    parsed.plainText.ifBlank { parsed.timedLines.joinToString("\n") { it.text } }
                } }.getOrNull() ?: "台本读取失败，请重试"
            }
        }
        AppBottomSheet(onDismissRequest = { viewer = null }, title = "台本 · ${track.baseName}") {
            TextAction(text = "仍要翻译为${vm.aiTargetLabel()}", onClick = {
                viewer = null
                states[track.path]?.let { state ->
                    if (vm.aiTranslationConfigured()) vm.processScript(track, state) else dependency = track to state
                }
            })
            Text(body)
        }
    }
    viewer?.takeUnless { showOriginal }?.let { track ->
        val doc by produceState<AiSubtitleDoc?>(null, track.path, states[track.path]) {
            value = withContext(Dispatchers.IO) { vm.aiDocumentFor(track.path) }
        }
        val original = doc
        var language by remember(track.path, original) { mutableStateOf(if (history) original?.translation?.targetLang.orEmpty() else settings.aiTranslateTargetLang) }
        val draft = remember(original, language) { original?.forTarget(language) }
        AppBottomSheet(onDismissRequest = { viewer = null }, title = "台本 · ${track.baseName}", scrollable = false) {
            if (original != null) {
                val languages = original.translations.keys + original.translation?.targetLang.orEmpty()
                for (lang in languages) TextAction(text = lang.ifEmpty { "历史稿 · 语言未知" }, onClick = { language = lang })
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = Containers.scrollMaxHeight)) {
                    items(draft?.lines.orEmpty()) { line ->
                        Text(AiSubtitleRenderer.textOf(line, AiDisplayModes.BILINGUAL, settings.aiBilingualTranslatedFirst),
                            Modifier.fillMaxWidth().padding(vertical = Spacing.xs))
                        if (line.status == "failed") Text("本句翻译失败", color = MaterialTheme.colorScheme.error)
                    }
                }
            } else Text("正在读取台本…")
        }
    }
    return WorkActions(header = {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            val loaded = tracks.mapNotNull { states[it.path] }
            Text("台本与 AI · ${vm.aiTargetLabel()}", style = MaterialTheme.typography.titleSmall)
            Text(if (loaded.size < tracks.size) "正在读取台本状态…" else
                "已有台本 ${loaded.count { it.available }}/${tracks.size} 轨 · 已译 ${loaded.count { it.complete }}/${tracks.size} 轨",
                style = MaterialTheme.typography.bodySmall)
            target?.let { track ->
                Text(track.baseName + " · " + (states[track.path]?.summary ?: "查询中"))
                queue.lastOrNull { it.trackKey == track.path }?.takeIf { it.state == "failed" }?.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            PrimaryAction(text = target?.let(::label) ?: "选择音轨处理", enabled = tracks.isNotEmpty() && (target == null || target.path in states),
                onClick = { if (target == null) picker = true else run(target) }, modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.min))
            if (target != null) {
                if (tracks.size > 1) TextAction(text = "更换音轨", onClick = { picker = true })
                if (target.path in waits) TextAction(text = "取消等待", onClick = { vm.cancelAiWait(target.path) })
                if (states[target.path]?.history == true) TextAction(text = "查看历史稿", onClick = { history = true; showOriginal = false; viewer = target })
            }
        }
    }, label = ::label, invoke = ::run, states = states)
}
