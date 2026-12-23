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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.kiite.player.core.DiagSeverity
import com.kiite.player.core.DiagType
import com.kiite.player.core.DiagnosticItem
import com.kiite.player.core.DiagnosticReport
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.Containers
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

/**
 * 资源诊断（B6）：按「未找到 / 格式不支持 / 解析失败 / 台本为空 / 时间轴无效 /
 * 无时间轴 / 编码异常 / 文件缺失 / 并列候选」列出当前作品的问题与提示。
 *
 * 只读：诊断过程不写入音频、台本、匹配关系或校准。
 */
@Composable
fun ResourceDiagnosticsDialog(
    workName: String,
    onDismiss: () -> Unit,
    load: suspend () -> DiagnosticReport,
) {
    var report by remember { mutableStateOf<DiagnosticReport?>(null) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        report = runCatching { load() }.getOrNull()
        loading = false
    }
    AppDialog(onDismissRequest = onDismiss, title = "资源诊断") {
        Text(
            "作品：" + workName,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(Spacing.sm))
        when {
            loading -> {
                InlineLoading(
                    text = "正在检查台本与文件…",
                    modifier = Modifier.padding(vertical = Spacing.md),
                )
            }
            report == null -> {
                Text(
                    "诊断没有跑起来（还没扫描曲库，或当前没有在播曲目）。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> {
                DiagnosticsReportContent(report!!)
                Spacer(Modifier.height(Spacing.md))
                Text(
                    "诊断只读取文件，不会修改音频、台本、匹配关系或校准。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PrimaryAction(text = "关闭", onClick = onDismiss)
        }
    }
}

@Composable
private fun DiagnosticsReportContent(report: DiagnosticReport) {
    if (report.items.isEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.CheckCircle,
                null,
                Modifier.size(IconSize.md),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(Spacing.sm))
            Column {
                Text(
                    "共检查 " + report.totalTracks + " 集，未发现缺失或异常",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "音频、台本匹配、编码与时间轴都正常。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    Text(
        "共检查 " + report.totalTracks + " 集 · 问题 " + report.problems.size +
            " 处 · 提示 " + report.notices.size + " 处",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(Spacing.sm))
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = Containers.scrollMaxHeight)
            .verticalScroll(rememberScrollState()),
    ) {
        report.items.forEach { item ->
            DiagnosticsRow(item)
        }
    }
}

@Composable
private fun DiagnosticsRow(item: DiagnosticItem) {
    val tint = when (item.type.severity) {
        DiagSeverity.ERROR -> MaterialTheme.colorScheme.error
        DiagSeverity.WARN -> MaterialTheme.colorScheme.tertiary
        DiagSeverity.INFO -> MaterialTheme.colorScheme.secondary
    }
    Column(Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .clip(asmrShape(Radius.pill))
                    .background(tint.copy(alpha = 0.14f))
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
            ) {
                Text(
                    item.type.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            Text(
                item.trackName,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(Spacing.xxs))
        Text(
            item.detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------- 预览 ----------------

private fun previewReport(): DiagnosticReport = DiagnosticReport(
    totalTracks = 6,
    items = listOf(
        DiagnosticItem(
            DiagType.TRACK_FILE_MISSING,
            "03 雨声",
            "音频文件不存在（可能被移动、重命名或删除）；可重新扫描曲库或在匹配报告里核对",
            "/s/03.wav",
        ),
        DiagnosticItem(
            DiagType.TIMELINE_INVALID,
            "02 深夜",
            "「02 深夜.srt」是 字幕(时间轴) 格式，但没有解析出有效时间轴（检查时间标签格式）",
            "/s/02.srt",
        ),
        DiagnosticItem(
            DiagType.ENCODING_ISSUE,
            "04 黎明",
            "「04 黎明.txt」检测到非 UTF-8 编码（已按 GBK 兼容解码），如仍显示乱码建议另存为 UTF-8",
            "/s/04.txt",
        ),
        DiagnosticItem(
            DiagType.NO_TIMELINE,
            "05 清晨",
            "「05 清晨.txt」是纯文本台本（文本），没有时间轴：按播放进度比例跟随，无法逐句高亮/校准",
            "/s/05.txt",
        ),
    ),
)

@Composable
private fun DiagnosticsPreviewFrame() {
    Surface(
        shape = asmrShape(Radius.xl),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(min = Containers.dialogMinWidth, max = Containers.dialogMaxWidth)
            .then(asmrBorder(asmrShape(Radius.xl))),
    ) {
        Column(Modifier.padding(Spacing.xl)) {
            Text("资源诊断", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(Spacing.sm))
            Text(
                "作品：RJ123456 雨夜",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.sm))
            DiagnosticsReportContent(previewReport())
            Spacer(Modifier.height(Spacing.md))
            Text(
                "诊断只读取文件，不会修改音频、台本、匹配关系或校准。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(name = "资源诊断 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360)
@Composable
private fun ResourceDiagnosticsLightPreview() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.LIGHT) { DiagnosticsPreviewFrame() }
}

@Preview(name = "资源诊断 · 深色", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360)
@Composable
private fun ResourceDiagnosticsDarkPreview() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.DARK) { DiagnosticsPreviewFrame() }
}
