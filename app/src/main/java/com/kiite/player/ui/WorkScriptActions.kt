package com.kiite.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.core.SizeFormat
import com.kiite.player.core.TrackEntry
import com.kiite.player.data.ai.AiDisplayModes
import com.kiite.player.data.ai.AiModelEntry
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
    var picked by remember(title) { mutableStateOf(emptySet<String>()) }
    var dependency by remember(title) { mutableStateOf<List<Pair<TrackEntry, ScriptCoverage>>?>(null) }
    var showOriginal by remember(title) { mutableStateOf(false) }
    var history by remember(title) { mutableStateOf(false) }
    var viewer by remember(title) { mutableStateOf<TrackEntry?>(null) }
    val active = queue.filter { it.isActive }.associateBy { it.trackKey }

    fun busyKeys(): Set<String> = active.keys + listOfNotNull(task.takeIf { it.running }?.trackKey)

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

    /** 打开音轨选择：每次重新开始勾选，避免沿用上一次的批量选择。 */
    fun openPicker() {
        picked = emptySet()
        picker = true
    }

    /** 单轨快捷处理（播放入口 / 曲目行按钮）：沿用原有单轨确认流程。 */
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
            dependency = listOf(track to state)
        } else vm.processScript(track, state)
    }

    /** 需要下载模型或补全翻译配置时，先进入依赖确认；否则直接把所选音轨加入串行队列。 */
    fun confirmBatch() {
        val effective = WorkScriptBatch.effectiveSelection(tracks, states, busyKeys(), picked)
        if (effective.isEmpty()) return
        picked = emptySet()
        picker = false
        val needTranslate = effective.any { it.second.available }
        val needGenerate = effective.any { !it.second.available }
        val models = buildList {
            if (needTranslate) addAll(vm.aiModelsForTranslation())
            if (needGenerate) addAll(vm.aiModelsForGenerate())
        }.distinctBy { it.modelId }
        val missingConfig = needTranslate && !vm.aiTranslationConfigured()
        if (models.isNotEmpty() || missingConfig) dependency = effective else vm.processScripts(effective)
    }

    val target = tracks.singleOrNull() ?: tracks.firstOrNull { it.path == selected }
    if (picker) AppBottomSheet(onDismissRequest = { picker = false }, title = "选择音轨处理（可多选）", scrollable = false) {
        val busy = busyKeys()
        val selectableStates = tracks.mapNotNull { states[it.path]?.takeIf { s -> WorkScriptBatch.selectable(s, it.path in busy) } }
        val chosenStates = WorkScriptBatch.effectiveSelection(tracks, states, busy, picked).map { it.second }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = Containers.scrollMaxHeight)) {
            items(tracks, key = { it.path }) { track ->
                val state = states[track.path]
                val canPick = WorkScriptBatch.selectable(state, track.path in busy)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = TouchTarget.min)
                        .clickable(enabled = canPick) { picked = WorkScriptBatch.toggle(picked, track.path, canPick) }
                        .padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = track.path in picked,
                        onCheckedChange = { picked = WorkScriptBatch.toggle(picked, track.path, canPick) },
                        enabled = canPick,
                    )
                    Column(Modifier.padding(start = Spacing.xs)) {
                        Text(
                            track.baseName,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (canPick) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            label(track),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            TextAction(
                text = "全选可处理（${selectableStates.size}）",
                enabled = selectableStates.isNotEmpty() && picked.size != selectableStates.size,
                onClick = {
                    picked = WorkScriptBatch.selectablePaths(tracks, states, busy).toSet()
                },
            )
            TextAction(text = "清空", enabled = picked.isNotEmpty(), onClick = { picked = emptySet() })
        }
        PrimaryAction(
            text = WorkScriptBatch.actionLabel(chosenStates),
            enabled = chosenStates.isNotEmpty(),
            onClick = { confirmBatch() },
            modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.min),
        )
        if (chosenStates.isNotEmpty()) {
            Text(
                "按顺序逐首处理，可在「设置 → 字幕与 AI」查看进度与取消。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    dependency?.let { items ->
        val translate = items.any { it.second.available }
        val generate = items.any { !it.second.available }
        val action = WorkScriptBatch.actionName(items.map { it.second })
        val models = buildList {
            if (translate) addAll(vm.aiModelsForTranslation())
            if (generate) addAll(vm.aiModelsForGenerate())
        }.distinctBy { it.modelId }
        val ids = models.mapNotNull { model -> downloads.firstOrNull { it.active && (it.spec as? com.kiite.player.core.DownloadJobSpec.Model)?.id == model.modelId }?.id }
        val heading = items.singleOrNull()?.let { "AI $action · ${it.first.baseName}" }
            ?: "AI $action · ${items.size} 首"
        AppBottomSheet(onDismissRequest = { dependency = null }, title = heading) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (items.size > 1) Text("已选 ${items.size} 首，按顺序逐首处理。", style = MaterialTheme.typography.bodySmall)
            else Text(items.first().first.baseName, style = MaterialTheme.typography.bodySmall)
            if (translate) Text("目标语言：${vm.aiTargetLabel()}")
            models.forEach { model ->
                Text("${model.displayName} · ${SizeFormat.text(model.sizeBytes)} · " +
                    (vm.modelTask(model.modelId)?.let { com.kiite.player.core.DownloadTaskUi.statusLabel(it) } ?: "未安装"))
            }
            if (models.isNotEmpty()) {
                PrimaryAction(text = "下载并$action", onClick = {
                    dependency = null
                    vm.processScripts(items, models.map { it.modelId })
                })
                TextAction(text = "仅下载模型", onClick = { dependency = null; models.forEach { vm.aiDownloadModel(it.modelId) } })
                if (ids.isNotEmpty()) TextAction(text = "查看下载", onClick = { dependency = null; vm.openDownloads(ids.first()) })
            } else if (translate && !vm.aiTranslationConfigured()) {
                Text("请先配置所选云端翻译服务的地址、模型和 API Key。")
            } else PrimaryAction(text = "开始$action", onClick = { dependency = null; vm.processScripts(items) })
            if (!translate && items.size == 1) {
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
                    if (vm.aiTranslationConfigured()) vm.processScript(track, state) else dependency = listOf(track to state)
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
                onClick = { if (target == null) openPicker() else run(target) }, modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.min))
            if (target != null) {
                if (tracks.size > 1) TextAction(text = "选择音轨（可多选）", onClick = { openPicker() })
                if (target.path in waits) TextAction(text = "取消等待", onClick = { vm.cancelAiWait(target.path) })
                if (states[target.path]?.history == true) TextAction(text = "查看历史稿", onClick = { history = true; showOriginal = false; viewer = target })
            }
        }
    }, label = ::label, invoke = ::run, states = states)
}
