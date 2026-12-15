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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.core.ProjectEntry
import com.kiite.player.core.ScriptCandidate
import com.kiite.player.core.ScriptRef
import com.kiite.player.core.ScriptWizard
import com.kiite.player.core.TrackEntry
import com.kiite.player.domain.ScriptStatus
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.Containers
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

/**
 * 台本匹配向导：曲库页与设置页共用。
 *
 * 对每条「有音频没台本」的曲目列出最相近的候选台本（同目录 / 同编号 / 相似名称排序，
 * 分数与自动匹配同一套口径），候选卡片带首句预览与置信度：
 * - 「采用」立即写入手动指定；
 * - 「其余 N 首套用同规则」把本作品剩下没台本的音频一次性按各自最优候选补上；
 * - 「无台本」只写忽略清单，不改任何文件，之后报告不再重复列出；
 * - 空状态 / 关闭照旧可用，底部可一键恢复已忽略的条目。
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
    val rootPath = scan?.rootPath.orEmpty()

    // 逐曲目判断而不是 project.scriptCount == 0：后者会把「5 首里缺 2 首」的
    // 部分匹配作品漏掉，而那正是逐集配台本时最常见的形态
    val allTracks = projects.flatMap { tracksOf(it.path) }
    val pendingByProject = projects.mapNotNull { p ->
        val missing = tracksOf(p.path).filter { !it.hasScript && it.path !in ignored }
        if (missing.isEmpty()) null else p to missing
    }
    val pendingCount = pendingByProject.sumOf { it.second.size }
    val allScripts = rememberScripts(allTracks, scan?.orphanScripts.orEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = asmrShape(Radius.xl),
        title = { Text("台本匹配向导") },
        text = {
            Column(
                Modifier
                    .heightIn(max = Containers.scrollMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (pendingCount == 0) {
                    Text(
                        if (ignored.isEmpty()) {
                            "全部音频都匹配到了台本，无需处理。"
                        } else {
                            "全部音频都已匹配或标记为无台本。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Text(
                        "还有 " + pendingCount + " 首音频没匹配到台本。下面是按同目录 / 同编号 / 相似名称" +
                            "排出的候选，点「采用」立即生效：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    pendingByProject.forEach { (project, missing) ->
                        missing.forEach { track ->
                            key(track.path) {
                                WizardTrackCard(
                                    vm = vm,
                                    projectName = project.name,
                                    track = track,
                                    projectPending = missing,
                                    allScripts = allScripts,
                                    rootPath = rootPath,
                                    onPickScript = { onPickTrack(track) },
                                )
                            }
                        }
                    }
                }
                if (ignored.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.sm))
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "已标记「无台本」" + ignored.size + " 首",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(
                            onClick = { ignored.forEach { vm.setScriptIgnored(it, false) } },
                            contentPadding = PaddingValues(horizontal = Spacing.sm),
                        ) { Text("恢复", style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}

/**
 * 台本全集：孤儿台本 + 已挂在某条曲目上的台本，去重后再参与候选打分。
 * 用 [ScriptWizard.allScripts] 只是把「文件大小 / 修改时间」从磁盘补到 [ScriptRef] 上。
 */
@Composable
private fun rememberScripts(allTracks: List<TrackEntry>, orphans: List<ScriptRef>): List<ScriptRef> =
    ScriptWizard.allScripts(allTracks, orphans)

/** 一条未匹配音频的向导卡片：候选项 + 首句预览 + 置信度 + 批量套用 / 忽略。 */
@Composable
private fun WizardTrackCard(
    vm: MainViewModel,
    projectName: String,
    track: TrackEntry,
    projectPending: List<TrackEntry>,
    allScripts: List<ScriptRef>,
    rootPath: String,
    onPickScript: () -> Unit,
) {
    val candidates = ScriptWizard.rank(track, allScripts, rootPath)
    // 「本作品其余音频套用同规则」：每条剩下没台本的音频各取最高分候选，低分不硬塞
    val batch = ScriptWizard.batchPlan(
        tracks = projectPending,
        scripts = allScripts,
        rootPath = rootPath,
        alreadyChosen = mapOf(track.path to track.path),
    )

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
            projectName,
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
            TextButton(
                onClick = onPickScript,
                contentPadding = PaddingValues(horizontal = Spacing.sm),
            ) { Text("手动选择…", style = MaterialTheme.typography.labelMedium) }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = { vm.setScriptIgnored(track.path, true) },
                contentPadding = PaddingValues(horizontal = Spacing.sm),
            ) {
                Text(
                    "标记无台本",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
                TextButton(
                    onClick = { vm.assignScripts(batch) },
                    contentPadding = PaddingValues(horizontal = Spacing.sm),
                ) { Text("套用", style = MaterialTheme.typography.labelMedium) }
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
                        if (sameFolder) " · 同目录" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = when (candidate.confidenceLabel) {
                        "低" -> MaterialTheme.colorScheme.tertiary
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
