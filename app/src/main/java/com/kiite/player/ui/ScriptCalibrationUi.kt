package com.kiite.player.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.core.CalibrationCopy
import com.kiite.player.core.CalibrationCopyPlan
import com.kiite.player.core.CalibrationCopyTarget
import com.kiite.player.core.CalibrationMath
import com.kiite.player.core.LineShift
import com.kiite.player.core.ScriptCalibration
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.Containers
import com.kiite.player.domain.ScriptUi
import com.kiite.player.core.CalibrationMath.MatchConfidence
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

/**
 * ScriptCalibrationUi 独有的控件尺寸。
 *
 * 这些不进全局令牌：它们是本页特有的控件大小（图标按钮、进度条、封面档位），
 * 同值不同义，硬塞进 Spacing / IconSize 会让令牌表变成一张数字表。
 * 集中在这里的目的是可搜、可一处改；真正的归一化（图标按钮统一到 48dp
 * 触控目标）留给单独一批，因为会改变布局。
 */
private object CalibrationDim {
    val width28 = 28.dp
    val icon14 = 14.dp
    val labelWidth = 72.dp
}


/**
 * 台本状态胶囊 + 可展开详情（放在播放页上方曲目卡底部）。
 *
 * 主卡片上只保留一句人话状态：已同步台本 / 纯文本台本 / 未匹配；
 * 点胶囊展开后才显示匹配来源、格式、可靠度、校准与更换台本入口——
 * 「WebVTT · 同编号 · 精确匹配」这类工程日志不再常驻。
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ScriptCalibrationStrip(
    ui: ScriptUi,
    vm: MainViewModel,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenBatch: () -> Unit = {},
    onPickScript: () -> Unit = {},
    onCopyOffset: () -> Unit = {},
) {
    val cal = ui.calibration
    val status = com.kiite.player.domain.ScriptStatus.of(ui)
    val aiTask by vm.aiTask.collectAsStateWithLifecycle()
    val warn = ui.confidence == MatchConfidence.LOOSE
    val scheme = MaterialTheme.colorScheme
    val pillBg = when (status.kind) {
        com.kiite.player.domain.ScriptSyncKind.SYNCED -> scheme.primary.copy(alpha = 0.12f)
        com.kiite.player.domain.ScriptSyncKind.PLAIN -> scheme.secondary.copy(alpha = 0.14f)
        com.kiite.player.domain.ScriptSyncKind.UNMATCHED -> scheme.surfaceVariant
    }
    val pillFg = when {
        warn -> scheme.tertiary
        status.kind == com.kiite.player.domain.ScriptSyncKind.SYNCED -> scheme.primary
        status.kind == com.kiite.player.domain.ScriptSyncKind.PLAIN -> scheme.secondary
        else -> scheme.onSurfaceVariant
    }
    Column(Modifier.fillMaxWidth().padding(top = Spacing.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .clip(asmrShape(Radius.pill))
                    .background(pillBg)
                    .clickable { onToggle() }
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    when (status.kind) {
                        com.kiite.player.domain.ScriptSyncKind.SYNCED -> Icons.Default.CheckCircle
                        com.kiite.player.domain.ScriptSyncKind.PLAIN -> Icons.Default.Description
                        com.kiite.player.domain.ScriptSyncKind.UNMATCHED -> Icons.Default.Info
                    },
                    null,
                    Modifier.size(CalibrationDim.icon14),
                    tint = pillFg,
                )
                Spacer(Modifier.width(Spacing.xs))
                Text(
                    status.kind.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = pillFg,
                    maxLines = 1,
                )
                Spacer(Modifier.width(Spacing.xxs))
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    if (expanded) "收起台本详情" else "展开台本详情",
                    Modifier.size(CalibrationDim.icon14),
                    tint = pillFg,
                )
            }
            if (!cal.isEmpty) {
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    CalibrationMath.describe(cal),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (aiTask.running) {
            Row(
                Modifier.fillMaxWidth().padding(top = Spacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "AI · " + aiTask.stageLabel + " · " + aiTask.title +
                        (aiTask.percent?.let { " · $it%" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextAction(text = "取消", onClick = { vm.aiCancelTask() })
            }
        }

        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(asmrShape(Radius.sm))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(Spacing.sm),
            ) {
                DetailRow("匹配来源", status.source)
                DetailRow("台本格式", status.format)
                DetailRow("匹配可靠度", status.confidenceText)
                if (cal.isEmpty) {
                    DetailRow("时间轴", if (ui.calibratable) "未校准" else "无可校准时间轴")
                } else {
                    DetailRow("时间轴", CalibrationMath.describe(cal))
                }
                status.hint?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.xxs),
                    )
                }
                if (ui.staleLines) {
                    Text(
                        "台本行数已变化，单句微调已失效（全局偏移仍生效）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalArrangement = Arrangement.Center,
                ) {
                    TextButton(
                        onClick = onPickScript,
                        contentPadding = PaddingValues(horizontal = Spacing.sm),
                    ) { Text("更换台本", style = MaterialTheme.typography.labelMedium) }
                    if (ui.calibratable) {
                        TextButton(
                            onClick = onOpenBatch,
                            contentPadding = PaddingValues(horizontal = Spacing.sm),
                        ) { Text("批量校准…", style = MaterialTheme.typography.labelMedium) }
                    }
                    if (ui.calibratable && cal.offsetMs != 0L) {
                        TextButton(
                            onClick = onCopyOffset,
                            contentPadding = PaddingValues(horizontal = Spacing.sm),
                        ) { Text("复制偏移到其他集…", style = MaterialTheme.typography.labelMedium) }
                    }
                }

                if (ui.calibratable) {
                    Text(
                        "整份偏移",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = Spacing.xxs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
                    ) {
                        CalibrationMath.OFFSET_STEPS.forEach { step ->
                            CalibrationChip(stepLabel(step)) { vm.nudgeScriptOffset(step) }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (cal.adjustedLineCount > 0) {
                                "长按任一句可单独校准 · 已微调 " + cal.adjustedLineCount + " 句"
                            } else {
                                "长按任一句可单独校准"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { vm.resetScriptOffset() },
                            enabled = cal.offsetMs != 0L,
                            contentPadding = PaddingValues(horizontal = Spacing.sm),
                        ) { Text("归零", style = MaterialTheme.typography.labelSmall) }
                        if (cal.adjustedLineCount > 0) {
                            TextButton(
                                onClick = { vm.resetScriptLines() },
                                contentPadding = PaddingValues(horizontal = Spacing.sm),
                            ) { Text("清除单句", style = MaterialTheme.typography.labelSmall) }
                        }
                        TextButton(
                            onClick = { vm.resetScriptCalibration() },
                            enabled = !cal.isEmpty,
                            contentPadding = PaddingValues(horizontal = Spacing.sm),
                        ) { Text("全部重置", style = MaterialTheme.typography.labelSmall) }
                    }
                }

                // ── AI 字幕（P1）─────────────────────────────────────────────
                val aiDoc by vm.aiActiveDoc.collectAsStateWithLifecycle()
                val guideUri = androidx.compose.ui.platform.LocalUriHandler.current
                val aiSettings by vm.settings.collectAsStateWithLifecycle()
                HorizontalDivider(Modifier.padding(vertical = Spacing.xs))
                Text(
                    "AI 字幕",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (aiTask.running) {
                    Text(
                        aiTask.stageLabel + "… " + aiTask.title +
                            (aiTask.percent?.let { " · $it%" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = Spacing.xxs),
                    )
                }
                val isAiScript = ui.attachment?.scriptPath?.startsWith("ai://") == true
                var editTranslationDoc by remember { mutableStateOf<com.kiite.player.data.ai.AiSubtitleDoc?>(null) }
                var confirmSetHuman by remember { mutableStateOf(false) }
                var confirmDeleteAi by remember { mutableStateOf(false) }
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = Spacing.xxs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (!isAiScript) {
                        TextAction(text = if (aiDoc == null) "AI 生成字幕" else "重新识别", onClick = { vm.aiGenerateForCurrent() }, enabled = !aiTask.running)
                        if (ui.calibratable) {
                            TextAction(text = "翻译为" + vm.aiTargetLabel(), onClick = { vm.aiTranslateExistingScript() }, enabled = !aiTask.running)
                        }
                    } else {
                        TextAction(text = "翻译为" + vm.aiTargetLabel(), onClick = { vm.aiTranslateCurrentDoc(onlyFailed = false) }, enabled = !aiTask.running)
                        if (aiDoc?.lines?.any { it.status == com.kiite.player.data.ai.AiSubtitleLine.STATUS_FAILED } == true) {
                            TextAction(text = "重试失败行", onClick = { vm.aiTranslateCurrentDoc(onlyFailed = true) }, enabled = !aiTask.running)
                        }
                    }
                    if (aiTask.running) {
                        TextAction(text = "取消任务", onClick = { vm.aiCancelTask() })
                    }
                    if (isAiScript) {
                        val prev = vm.aiPreviousSourceKey()
                        if (prev != null) {
                            TextAction(
                                text = "切回" + com.kiite.player.domain.ai.SubtitlePresentationResolver.label(prev),
                                onClick = { vm.aiSwitchBackFromAi() },
                            )
                        }
                    } else if (aiDoc != null && aiDoc!!.lines.isNotEmpty()) {
                        TextAction(text = "查看 AI 字幕", onClick = {
                                vm.aiSelectSource(com.kiite.player.domain.ai.SubtitlePresentationResolver.KEY_AI)
                            })
                    }
                    if (!isAiScript) {
                        TextAction(
                            text = "批量排队本作品",
                            onClick = { vm.aiEnqueueFolder() },
                            enabled = !aiTask.running,
                        )
                    }
                    TextAction(
                        text = "AI 使用说明",
                        onClick = { runCatching { guideUri.openUri(com.kiite.player.AppInfo.USER_GUIDE_URL) } },
                    )
                    if (aiDoc != null && aiDoc!!.lines.isNotEmpty()) {
                        val context = LocalContext.current
                        var exportDoc by remember { mutableStateOf<com.kiite.player.data.ai.AiSubtitleDoc?>(null) }
                        var pendingExport by remember { mutableStateOf<Pair<String, String>?>(null) }
                        val exportLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.CreateDocument("text/plain"),
                        ) { uri ->
                            val req = pendingExport
                            pendingExport = null
                            if (uri != null && req != null) {
                                val ok = runCatching {
                                    context.contentResolver.openOutputStream(uri)?.use { out ->
                                        out.write(req.second.toByteArray(Charsets.UTF_8))
                                    } ?: error("无法打开输出流")
                                }.isSuccess
                                vm.say(if (ok) "已导出 " + req.first else "导出失败，请重试")
                            }
                        }
                        TextAction(text = "导出字幕…", onClick = { exportDoc = aiDoc })
                        exportDoc?.let { doc ->
                            AppDialog(onDismissRequest = { exportDoc = null }, title = "导出 AI 字幕") {
                                val base = doc.trackKey.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
                                val options = listOf(
                                    Triple("原文 SRT", "original.srt", com.kiite.player.data.ai.AiDisplayModes.ORIGINAL to true),
                                    Triple("译文 SRT", "translated.srt", com.kiite.player.data.ai.AiDisplayModes.TRANSLATED to true),
                                    Triple("双语 SRT（译文在上）", "bilingual.srt", com.kiite.player.data.ai.AiDisplayModes.BILINGUAL to true),
                                    Triple("双语 SRT（原文在上）", "bilingual-original-first.srt", com.kiite.player.data.ai.AiDisplayModes.BILINGUAL to false),
                                    Triple("原文 VTT", "original.vtt", com.kiite.player.data.ai.AiDisplayModes.ORIGINAL to true),
                                    Triple("译文 VTT", "translated.vtt", com.kiite.player.data.ai.AiDisplayModes.TRANSLATED to true),
                                    Triple("双语 VTT", "bilingual.vtt", com.kiite.player.data.ai.AiDisplayModes.BILINGUAL to true),
                                )
                                Column {
                                    val formats = if (doc.untimed) options.filter { it.second.endsWith(".srt") }.map {
                                        Triple(it.first.replace("SRT", "TXT"), it.second.replace(".srt", ".txt"), it.third)
                                    } else options
                                    for ((label, suffix, cfg) in formats) {
                                        TextAction(text = label, onClick = {
                                            val vtt = suffix.endsWith(".vtt")
                                            val content = if (vtt) {
                                                com.kiite.player.data.ai.AiSubtitleRenderer.renderVtt(doc, cfg.first, translatedFirst = cfg.second)
                                            } else {
                                                com.kiite.player.data.ai.AiSubtitleRenderer.renderSrt(doc, cfg.first, translatedFirst = cfg.second)
                                            }
                                            val name = base + ".ai." + suffix
                                            exportDoc = null
                                            pendingExport = name to content
                                            exportLauncher.launch(name)
                                        })
                                    }
                                }
                            }
                        }
                        TextAction(text = "编辑译文…", onClick = { editTranslationDoc = aiDoc })
                        TextAction(text = "设为人工台本…", onClick = { confirmSetHuman = true })
                        TextAction(text = "删除 AI 字幕…", onClick = { confirmDeleteAi = true })
                    }
                }
                editTranslationDoc?.let { open ->
                    AiTranslationEditorDialog(
                        doc = open,
                        onDismiss = { editTranslationDoc = null },
                        onEdit = { index, text ->
                            vm.aiEditTranslation(open, index, text).also { saved ->
                                if (saved) editTranslationDoc = vm.aiActiveDoc.value
                            }
                        },
                    )
                }
                if (confirmSetHuman) {
                    AppDialog(onDismissRequest = { confirmSetHuman = false }, title = "设为该曲人工台本？") {
                        Text(
                            "会把当前 AI 字幕导出为 SRT 到曲目所在目录（同名文件存在时自动加序号，不覆盖原文件），" +
                                "并显式设为该曲人工台本；原台本文件与音频都不会被修改。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextAction(text = "取消", onClick = { confirmSetHuman = false })
                            TextAction(text = "设为人工台本", onClick = {
                                confirmSetHuman = false
                                vm.aiSetAsHumanScript()
                            })
                        }
                    }
                }
                if (confirmDeleteAi) {
                    AppDialog(onDismissRequest = { confirmDeleteAi = false }, title = "删除 AI 字幕？") {
                        Text(
                            "会删除该曲的 AI 字幕文档、派生 SRT 与断点；如果正在显示 AI 稿会回到原台本。此操作不可恢复。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextAction(text = "取消", onClick = { confirmDeleteAi = false })
                            TextAction(text = "删除", onClick = {
                                confirmDeleteAi = false
                                vm.aiDeleteCurrentDoc()
                            })
                        }
                    }
                }
                if (isAiScript && aiDoc?.hasTranslation == true) {
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = Spacing.xxs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
                    ) {
                        listOf(
                            com.kiite.player.data.ai.AiDisplayModes.ORIGINAL to "原文",
                            com.kiite.player.data.ai.AiDisplayModes.TRANSLATED to "译文",
                            com.kiite.player.data.ai.AiDisplayModes.BILINGUAL to "双语",
                        ).forEach { (id, label) ->
                            AsmrFilterChip(
                                selected = aiSettings.aiDisplayLanguage == id,
                                onClick = { vm.setAiDisplayLanguage(id) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 展开详情里的一行「标签 / 值」。 */
@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.xxs),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            Modifier.width(CalibrationDim.labelWidth),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 单句校准对话框：把某一句的起点/终点对齐到当前位置，或按步长微调。
 *
 * 里面放了个播放/暂停：最准的做法是「听着，到这一句时暂停，再点设到当前位置」，
 * 否则用户得先关掉对话框、去控制条暂停、再长按回来，中间位置早跑掉了。
 */
@Composable
fun ScriptLineCalibrationDialog(
    ui: ScriptUi,
    index: Int,
    playing: Boolean,
    onTogglePlay: () -> Unit,
    vm: MainViewModel,
    onDismiss: () -> Unit,
) {
    val lines = ui.parsed?.timedLines.orEmpty()
    val line = lines.getOrNull(index) ?: return
    val shift = ui.calibration.lines[index]
    AppDialog(scrollable = false, onDismissRequest = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("第 " + (index + 1) + " 句")
                Text(
                    if (shift == null || shift.isZero) {
                        "未单独微调"
                    } else {
                        "起点 " + CalibrationMath.formatSignedSeconds(shift.startDelta) +
                            "，终点 " + CalibrationMath.formatSignedSeconds(shift.endDelta)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            IconButton(onClick = onTogglePlay) {
                Icon(
                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (playing) "暂停" else "继续播放",
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                line.text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.md))
            LineSection(
                title = "起点 " + clock(line.startMs),
                onAlign = { vm.alignScriptLineStart(index) },
                onNudge = { vm.nudgeScriptLineStart(index, it) },
            )
            Spacer(Modifier.height(Spacing.gap10))
            LineSection(
                title = "终点 " + (line.endMs?.let { clock(it) } ?: "未标注"),
                onAlign = { vm.alignScriptLineEnd(index) },
                onNudge = { vm.nudgeScriptLineEnd(index, it) },
            )
            Spacer(Modifier.height(Spacing.md))
            Text(
                "到这一句时先暂停，再点「设到当前位置」——位置取的是播放器实时进度，比界面上的进度更准。" +
                    "手动调整会被夹在相邻两句之间，不会把顺序弄乱。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextAction(text = "重置本句", onClick = {
                    vm.resetScriptLine(index)
                    onDismiss()
                }, enabled = shift != null && !shift.isZero)
            TextAction(text = "完成", onClick = onDismiss)
        }
    }
}

@Composable
private fun LineSection(title: String, onAlign: () -> Unit, onNudge: (Long) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            TextAction(text = "设到当前位置", onClick = onAlign)
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            CalibrationMath.LINE_STEPS.forEach { step ->
                CalibrationChip(stepLabel(step)) { onNudge(step) }
            }
        }
    }
}

/** 小圆角按钮。TextButton 有 64dp 最小宽度，六个并排会把对话框撑破。 */
@Composable
private fun CalibrationChip(label: String, onClick: () -> Unit) {
    Text(
        label,
        Modifier
            .clip(asmrShape(Radius.xs))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.itemGap),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
    )
}

private fun stepLabel(ms: Long): String = when {
    ms % 1_000L == 0L -> if (ms > 0) "+" + (ms / 1000) + "s" else "−" + (-ms / 1000) + "s"
    else -> if (ms > 0) "+" + (ms / 100) / 10f + "s" else "−" + (-ms / 100) / 10f + "s"
}

private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * 批量校准：选一段（或全部）句子，整段一起平移。
 *
 * 为什么需要它：一集 200 句的台本，如果第 60 句那里漏标了一个 5 秒的停顿，
 * 后面 140 句全部晚 5 秒。逐句微调每句只能动一点点（被相邻句夹住），
 * 逐句点 140 次还追不上；整段平移一次就能对齐。
 *
 * 区间**在打开对话框时按当时的播放位置锁定**，之后平移不会让区间自己漂走——
 * 边听边调的时候，起点一直变会让人完全失去参照。
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ScriptBatchCalibrationDialog(
    ui: ScriptUi,
    vm: MainViewModel,
    onDismiss: () -> Unit,
) {
    val lines = ui.parsed?.timedLines.orEmpty()
    if (lines.isEmpty()) return
    val player by vm.player.collectAsStateWithLifecycle()
    val last = lines.size - 1
    val openedAt = remember { lineIndexAt(lines, player.positionMs) }
    var mode by remember { mutableIntStateOf(0) }
    var anchor by remember { mutableIntStateOf(openedAt) }
    var from by remember { mutableIntStateOf(openedAt) }
    var to by remember { mutableIntStateOf(last) }

    val range = when (mode) {
        0 -> 0..last
        1 -> CalibrationMath.normalizeRange(lines.size, anchor, last) ?: (0..last)
        else -> CalibrationMath.normalizeRange(lines.size, from, to) ?: (0..last)
    }
    val cal = ui.calibration
    val adjusted = CalibrationMath.adjustedInRange(cal, range)

    AppDialog(scrollable = false, onDismissRequest = onDismiss) {
        Column {
            Text("批量校准")
            Text(
                "整段一起平移，句与句之间的间隔保持不变",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.itemGap)) {
                AsmrFilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("全部") })
                AsmrFilterChip(
                    selected = mode == 1,
                    onClick = { mode = 1; anchor = lineIndexAt(lines, player.positionMs) },
                    label = { Text("当前句之后") },
                )
                AsmrFilterChip(selected = mode == 2, onClick = { mode = 2 }, label = { Text("自定义") })
            }
            Spacer(Modifier.height(Spacing.sm))

            if (mode == 2) {
                RangePicker(
                    value = from,
                    max = last,
                    onChange = { from = it },
                    label = "起",
                )
                RangePicker(
                    value = to,
                    max = last,
                    onChange = { to = it },
                    label = "止",
                )
                TextAction(text = "从当前句开始", onClick = {
                        val now = lineIndexAt(lines, player.positionMs)
                        from = now
                        to = last
                    })
                Spacer(Modifier.height(Spacing.xs))
            }
            if (mode == 1) {
                Text(
                    "起点锁定为打开面板时播到的那句（第 ${anchor + 1} 句）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.xs))
            }

            Text(
                "第 " + (range.first + 1) + "–" + (range.last + 1) + " 句 · 共 " +
                    range.count() + " 句" +
                    if (adjusted > 0) " · 其中 " + adjusted + " 句已单独微调" else "",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            Spacer(Modifier.height(Spacing.itemGap))

            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                CalibrationMath.RANGE_STEPS.forEach { step ->
                    CalibrationChip(stepLabel(step)) {
                        vm.shiftScriptLines(range.first, range.last, step)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = Spacing.sm), thickness = 1.dp)
            Text(
                "· 点一下整段就移动，句内长短不变，所以「对得上的那半段」不会散开；\n" +
                    "· 移动到相邻句的边界会停住，不会把这段挤进上一句或下一句；\n" +
                    "· 只想修一句时，长按台本那一句逐句校准更合适。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextAction(text = "清除本区间微调", onClick = { vm.resetScriptLinesRange(range.first, range.last) }, enabled = adjusted > 0)
            TextAction(text = "完成", onClick = onDismiss)
        }
    }
}

/** 起止行号选择：只给 ± 两个按钮，不做滑块——几百行的台本上滑块根本点不准。 */
@Composable
private fun RangePicker(label: String, value: Int, max: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(CalibrationDim.width28),
        )
        CalibrationChip("−") { onChange((value - 1).coerceAtLeast(0)) }
        Text(
            "第 " + (value + 1) + " 句",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = Spacing.sm),
        )
        CalibrationChip("＋") { onChange((value + 1).coerceAtMost(max)) }
        Spacer(Modifier.weight(1f))
        if (value != max) {
            TextAction(text = "末句", onClick = { onChange(max) })
        }
    }
}

/** 打开面板时锁定的「当前句」：最后一个起点不晚于播放位置的行。 */
private fun lineIndexAt(lines: List<com.kiite.player.core.TimedLine>, positionMs: Long): Int {
    var hit = 0
    for (i in lines.indices) {
        if (lines[i].startMs <= positionMs) hit = i else break
    }
    return hit
}

// ---------------- 跨集复制整体偏移（B2） ----------------

/**
 * 跨集复制整体偏移。
 *
 * 默认勾选「还没调过偏移」的集；已有非零偏移的集默认不勾，避免静默覆盖。
 * 应用前把「新增 / 覆盖 / 保留微调」都写在摘要里；应用后 Snackbar 可整批撤销。
 */
@Composable
fun ScriptOffsetCopyDialog(
    ui: ScriptUi,
    vm: MainViewModel,
    onDismiss: () -> Unit,
) {
    val sourceOffset = ui.calibration.offsetMs
    val calibrations by vm.scriptCalibrations.collectAsStateWithLifecycle()
    val targets = remember(ui.calibrationKey, calibrations) { vm.scriptCopyTargets() }
    val plan = remember(sourceOffset, targets) { CalibrationCopy.plan(sourceOffset, targets) }
    var selected by remember(targets, sourceOffset) {
        mutableStateOf(
            plan.rows.filter { it.offsetChanged && it.currentOffsetMs == 0L }.map { it.key }.toSet(),
        )
    }
    AppDialog(onDismissRequest = onDismiss, title = "复制偏移到其他集") {
        ScriptOffsetCopyContent(
            sourceOffsetMs = sourceOffset,
            plan = plan,
            selected = selected,
            onToggle = { key -> selected = if (key in selected) selected - key else selected + key },
            onCancel = onDismiss,
            onApply = {
                vm.applyScriptOffsetTo(selected)
                onDismiss()
            },
        )
    }
}

@Composable
private fun ScriptOffsetCopyContent(
    sourceOffsetMs: Long,
    plan: CalibrationCopyPlan,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
) {
    val changed = plan.rows.filter { it.key in selected && it.offsetChanged }
    val overwrites = changed.count { it.overwritesOffset }
    val kept = changed.sumOf { it.keptLineTweakCount }
    Text(
        "把本集整体偏移 " + CalibrationMath.formatSignedSeconds(sourceOffsetMs) +
            " 复制到同作品的其他集。只复制整体偏移，不复制单句微调；目标集原有的单句微调保持不变。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.md))
    if (plan.rows.isEmpty()) {
        Text(
            "同作品里没有其他带时间轴台本的集可复制。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = Containers.scrollMaxHeight)
                .verticalScroll(rememberScrollState()),
        ) {
            plan.rows.forEach { row ->
                val checked = row.key in selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(asmrShape(Radius.sm))
                        .clickable { onToggle(row.key) }
                        .padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = checked, onCheckedChange = null)
                    Spacer(Modifier.width(Spacing.xs))
                    Column(Modifier.weight(1f)) {
                        Text(
                            row.title,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val current = when {
                            row.currentOffsetMs != 0L && row.keptLineTweakCount > 0 ->
                                "偏移 " + CalibrationMath.formatSignedSeconds(row.currentOffsetMs) +
                                    " · 微调 " + row.keptLineTweakCount + " 句"
                            row.currentOffsetMs != 0L ->
                                "偏移 " + CalibrationMath.formatSignedSeconds(row.currentOffsetMs)
                            row.keptLineTweakCount > 0 -> "未调偏移 · 微调 " + row.keptLineTweakCount + " 句"
                            else -> "未校准"
                        }
                        val change = when {
                            !row.offsetChanged -> "已是该偏移"
                            row.overwritesOffset -> "将覆盖原偏移 → " + CalibrationMath.formatSignedSeconds(row.nextOffsetMs)
                            else -> "将设为 " + CalibrationMath.formatSignedSeconds(row.nextOffsetMs)
                        }
                        Text(
                            row.scriptName + " · " + current + " · " + change +
                                if (row.keptLineTweakCount > 0) "（保留 " + row.keptLineTweakCount + " 句微调）" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (row.overwritesOffset && checked) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(Spacing.sm))
    Text(
        when {
            sourceOffsetMs == 0L -> "当前集没有整体偏移可复制，先调好偏移再试"
            changed.isEmpty() -> "未选择要更改的集"
            else -> "将更新 " + changed.size + " 集" +
                (if (overwrites > 0) "（其中 " + overwrites + " 集覆盖原偏移，可撤销）" else "") +
                (if (kept > 0) " · 保留 " + kept + " 句原有微调" else "")
        },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.secondary,
    )
    Spacer(Modifier.height(Spacing.md))
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextAction(text = "取消", onClick = onCancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(Spacing.sm))
        PrimaryAction(
            text = if (changed.isEmpty()) "应用" else "应用到 " + changed.size + " 集",
            onClick = onApply,
            enabled = sourceOffsetMs != 0L && changed.isNotEmpty(),
        )
    }
}

// ---------------- 预览 ----------------

private fun previewCopyPlan(): CalibrationCopyPlan = CalibrationCopy.plan(
    2500L,
    listOf(
        CalibrationCopyTarget("/s/02.lrc", "02 雨声", "02 雨声.lrc"),
        CalibrationCopyTarget(
            "/s/03.lrc",
            "03 终章",
            "03 终章.lrc",
            ScriptCalibration(offsetMs = -1000L, lineCount = 4),
        ),
        CalibrationCopyTarget(
            "/s/04.lrc",
            "04 尾声",
            "04 尾声.lrc",
            ScriptCalibration(lineCount = 4, lines = mapOf(0 to LineShift(startDelta = 200L))),
        ),
    ),
)

@Composable
private fun ScriptOffsetCopyPreviewFrame() {
    Surface(
        shape = asmrShape(Radius.xl),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(min = Containers.dialogMinWidth, max = Containers.dialogMaxWidth)
            .then(asmrBorder(asmrShape(Radius.xl))),
    ) {
        Column(Modifier.padding(Spacing.xl)) {
            Text("复制偏移到其他集", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(Spacing.md))
            val plan = previewCopyPlan()
            ScriptOffsetCopyContent(
                sourceOffsetMs = plan.sourceOffsetMs,
                plan = plan,
                selected = setOf("/s/02.lrc", "/s/04.lrc"),
                onToggle = {},
                onCancel = {},
                onApply = {},
            )
        }
    }
}

@Preview(name = "复制偏移 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360)
@Composable
private fun ScriptOffsetCopyLightPreview() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.LIGHT) { ScriptOffsetCopyPreviewFrame() }
}

@Preview(name = "复制偏移 · 深色", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360)
@Composable
private fun ScriptOffsetCopyDarkPreview() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.DARK) { ScriptOffsetCopyPreviewFrame() }
}

@Preview(name = "复制偏移 · 大字体", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, fontScale = 1.3f)
@Composable
private fun ScriptOffsetCopyLargeFontPreview() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.LIGHT) { ScriptOffsetCopyPreviewFrame() }
}
