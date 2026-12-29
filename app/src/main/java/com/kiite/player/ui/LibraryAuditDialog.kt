package com.kiite.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.kiite.player.core.LibraryAudit
import com.kiite.player.core.ProjectEntry
import com.kiite.player.core.TrackEntry
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.theme.Containers
import com.kiite.player.ui.theme.ControlSize
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

/**
 * 曲库体检报告：空作品、可疑小文件、跨作品重复。
 * 与 [ScriptReportDialog] 同属「工具报告」类：数据通过参数传入，弹窗自己算派生结果。
 *
 * 统一走 [AppDialog]：正常时给成功图标 + 主按钮，而不是一行标题加两行灰字；
 * 有问题时按分类小计 + 可滚列表展示。
 */
@Composable
fun LibraryAuditDialog(
    projects: List<ProjectEntry>,
    tracksOf: (String) -> List<TrackEntry>,
    presence: com.kiite.player.core.PresenceReport? = null,
    onDismiss: () -> Unit,
) {
    val report = remember(projects) {
        LibraryAudit.audit(projects) { p -> tracksOf(p.path) }
    }
    val presenceEmpty = presence == null || presence.empty

    AppDialog(scrollable = false, onDismissRequest = onDismiss) {
        if (report.empty && presenceEmpty) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(ControlSize.action)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        null,
                        Modifier.size(IconSize.lg),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(Spacing.md))
                Text(
                    "体检完成，一切正常",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    "没有空作品、可疑小文件或跨作品重复。缺台本的逐首明细请看「台本匹配报告」。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            val hasIssues = report.totalIssues > 0
            Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(ControlSize.action)
                            .clip(CircleShape)
                            .background(
                                (if (hasIssues) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                                    .copy(alpha = 0.14f),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (hasIssues) Icons.Default.Warning else Icons.Default.CheckCircle,
                            null,
                            Modifier.size(IconSize.lg),
                            tint = if (hasIssues) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.width(Spacing.md))
                    Text(
                        if (hasIssues) "发现 " + report.totalIssues + " 处问题" else "曲库有变化（数据未删除）",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(Spacing.md))
                if (report.issues.isNotEmpty()) {
                    val counts = report.issues.groupingBy { it.type }.eachCount()
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.itemGap)) {
                        counts.entries.take(3).forEach { (type, count) ->
                            Box(
                                Modifier
                                    .clip(asmrShape(Radius.pill))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                            ) {
                                Text(
                                    type.label + " " + count,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(Spacing.sm))
                }
                Column(
                    Modifier
                        .heightIn(max = Containers.scrollMaxHeight)
                        .verticalScroll(rememberScrollState()),
                ) {
                    report.issues.forEach { issue ->
                        Column(Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    issue.type.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(Spacing.sm))
                                Text(
                                    issue.projectName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Text(
                                issue.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    // 上次扫描后未见到的作品：只报告，不删除任何按作品编号/路径保存的数据（C6）
                    val p = presence
                    if (p != null && !p.empty) {
                        if (p.missing.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.sm))
                            Text(
                                "上次扫描后未见到（" + p.missing.size + " 部，数据未删除）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            p.missing.forEach { m ->
                                Text(
                                    "· " + m.name + " · " + m.path,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (p.moved.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.sm))
                            Text(
                                "疑似移动了位置（" + p.moved.size + " 部，按作品编号/文件夹名匹配）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            p.moved.forEach { mv ->
                                Text(
                                    "· " + mv.previous.name + " → " + mv.current.name + "（按" + mv.matchedBy + "）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (report.duplicates.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        "重复组 " + report.duplicates.size + " 组；" +
                            "「疑似重复」表示同名且同大小，几乎可断定是拷贝副本；" +
                            "同名但大小不同只算候选，需人工确认。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.xl))
        PrimaryAction(
            text = "好的",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
