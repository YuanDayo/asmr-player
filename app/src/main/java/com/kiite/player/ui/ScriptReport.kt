package com.kiite.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.core.ProjectEntry
import com.kiite.player.core.ScriptCandidate
import com.kiite.player.core.ScriptReportEntry
import com.kiite.player.core.ScriptReportPlan
import com.kiite.player.core.ScriptReportPlanner
import com.kiite.player.core.TrackEntry
import com.kiite.player.domain.ScriptStatus
import com.kiite.player.ui.components.AppBottomSheet
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.Containers
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 台本匹配向导：曲库页与设置页共用。
 *
 * 对每条「有音频没台本」的曲目列出最相近的候选台本（同目录 / 同编号 / 相似名称排序，
 * 分数与自动匹配同一套口径），候选卡片带首句预览与置信度：
 * - 「采用」立即写入手动指定；
 * - 「其余 N 首套用同规则」把本作品剩下没台本的音频一次性按各自最优候选补上；
 * - 「无台本」只写忽略清单，不改任何文件，之后报告不再重复列出；
 * - 空状态 / 关闭照旧可用，底部可一键恢复已忽略的条目。
 *
 * 报告计算（全量候选 + 每条曲目的批量方案）在后台线程一次算完，列表按需组合，
 * 几百首未匹配时打开弹层不再卡住主线程。
 */
@Composable
fun ScriptReportDialog(
    vm: MainViewModel,
    projects: List<ProjectEntry>,
    tracksOf: (String) -> List<TrackEntry>,
    onPickTrack: (TrackEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val scan by vm.scan.collectAsStateWithLifecycle()
    val ignored by vm.ignoredScriptTracks.collectAsStateWithLifecycle()
    val coverage by vm.coverage.collectAsStateWithLifecycle()
    val latestScan by rememberUpdatedState(scan)
    val latestTracksOf by rememberUpdatedState(tracksOf)

    val plan by produceState<ScriptReportPlan?>(
        initialValue = null,
        key1 = projects,
        key2 = scan?.orphanScripts,
        key3 = ignored to coverage,
    ) {
        val current = latestScan
        // tracksOf 在主线程先取好（只是列表查表），磁盘统计与打分放到 IO
        val tracksByPath = HashMap<String, List<TrackEntry>>(projects.size)
        for (p in projects) tracksByPath[p.path] = latestTracksOf(p.path)
        value = withContext(Dispatchers.IO) {
            ScriptReportPlanner.plan(
                projects = projects,
                tracksOf = { key -> tracksByPath[key].orEmpty().filter { coverage[it.path]?.missing == true } },
                ignored = ignored,
                orphans = current?.orphanScripts.orEmpty(),
                rootPath = current?.rootPath.orEmpty(),
            )
        }
    }

    // 整屏向导改底部弹层：候选多时自然滚动，不再挤在居中小对话框里
    AppBottomSheet(onDismissRequest = onDismiss, title = "台本匹配向导", scrollable = false) {
        val data = plan
        if (data == null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl, vertical = Spacing.xl),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InlineLoading("正在分析台本匹配…")
            }
        } else {
            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = Containers.scrollMaxHeight),
                contentPadding = PaddingValues(horizontal = Spacing.xl),
            ) {
                if (data.pendingCount == 0) {
                    item(key = "empty") {
                        Text(
                            if (ignored.isEmpty()) {
                                "全部音频都匹配到了台本，无需处理。"
                            } else {
                                "全部音频都已匹配或标记为无台本。"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    item(key = "summary") {
                        Text(
                            "还有 " + data.pendingCount + " 首音频没匹配到台本。下面是按同目录 / 同编号 / 相似名称" +
                                "排出的候选，点「采用」立即生效：",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(data.entries, key = { it.track.path }) { entry ->
                        key(entry.track.path) {
                            WizardTrackCard(
                                vm = vm,
                                entry = entry,
                                onPickScript = { onPickTrack(entry.track) },
                            )
                        }
                    }
                }
                if (ignored.isNotEmpty()) {
                    item(key = "ignored") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "已标记「无台本」" + ignored.size + " 首",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextAction(
                                text = "恢复",
                                onClick = { ignored.forEach { vm.setScriptIgnored(it, false) } },
                            )
                        }
                    }
                }
                item(key = "done") {
                    Column(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(Spacing.md))
                        PrimaryAction(
                            text = "完成",
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(Spacing.sm))
                    }
                }
            }
        }
    }
}

/** 一条未匹配音频的向导卡片：候选项 + 首句预览 + 置信度 + 批量套用 / 忽略。 */
@Composable
private fun WizardTrackCard(
    vm: MainViewModel,
    entry: ScriptReportEntry,
    onPickScript: () -> Unit,
) {
    val track = entry.track
    val candidates = entry.candidates
    val batch = entry.batch

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = Spacing.md)
            .clip(asmrShape(Radius.lg))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(Spacing.md),
    ) {
        Text(
            track.baseName,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            entry.projectName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (candidates.isEmpty()) {
            Text(
                "没找到相近的台本文件，可以手动指定，或先标记为「无台本」。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        } else {
            Spacer(Modifier.height(Spacing.xs))
            candidates.forEach { c ->
                key(c.script.path) {
                    CandidateRow(
                        vm = vm,
                        candidate = c,
                        sameFolder = c.script.folderPath == track.folderPath,
                        onAdopt = { vm.assignScript(track.path, c.script.path) },
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction(text = "手动选择…", onClick = onPickScript)
            Spacer(Modifier.weight(1f))
            TextAction(
                text = "标记无台本",
                onClick = { vm.setScriptIgnored(track.path, true) },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (batch.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "本作品其余 " + batch.size + " 首可按同规则套用（各自取最高分候选）",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextAction(text = "套用", onClick = { vm.assignScripts(batch) })
            }
        }
    }
}

/** 单个候选：首句预览 + 格式 / 置信度 + 采用。 */
@Composable
private fun CandidateRow(
    vm: MainViewModel,
    candidate: ScriptCandidate,
    sameFolder: Boolean,
    onAdopt: () -> Unit,
) {
    val preview by produceState<String?>(
        initialValue = null,
        key1 = candidate.script.path,
        key2 = candidate.script.modifiedMs,
    ) {
        value = vm.previewScriptLine(candidate.script.path)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                candidate.script.name,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                preview ?: "正在读取首句…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ScriptStatus.formatLabel(candidate.script.format) +
                        " · 置信度 " + candidate.confidenceLabel +
                        (if (candidate.ambiguous) "（有相近候选）" else "") +
                        if (sameFolder) " · 同目录" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        candidate.ambiguous || candidate.confidenceLabel == "低" -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.secondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(Spacing.sm))
        TextAction(text = "采用", onClick = onAdopt)
    }
}
