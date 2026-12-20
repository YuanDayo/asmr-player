package com.kiite.player.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.kiite.player.core.SizeFormat
import com.kiite.player.data.UpdateInfo
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.Containers
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.update.UpdateCore
import com.kiite.player.update.UpdateDownloadState

/**
 * 更新弹窗（[AppDialog] + 三件套按钮）。
 *
 * 应用内更新链路的所有状态都在这里展示：
 * - 可下载 → 「下载并校验」；
 * - 下载中（进度 / 速度 / 预计剩余）→ 「暂停」（保留 .part 断点）；
 * - 校验中 → 说明正在算整包 SHA-256；
 * - 校验通过 → **安装前结果展示**（版本 / 大小 / 完整摘要），只有这一步之后才有「安装更新」；
 * - 失败 → 原因 + 「重试」/「前往下载」；
 * - 发布信息缺 `apkUrl` 或 `sha256` → 不提供应用内下载，只能走发布页。
 */
@Composable
internal fun UpdateDialog(
    info: UpdateInfo,
    download: UpdateDownloadState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onInstall: () -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    AppDialog(onDismissRequest = onDismiss, title = "发现新版本 " + info.tag) {
        UpdateDialogContent(
            info = info,
            download = download,
            onDismiss = onDismiss,
            onDownload = onDownload,
            onPause = onPause,
            onInstall = onInstall,
            onOpenBrowser = onOpenBrowser,
        )
    }
}

@Composable
private fun UpdateDialogContent(
    info: UpdateInfo,
    download: UpdateDownloadState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onInstall: () -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    val canInApp = UpdateCore.isHttpsUrl(info.apkUrl) && UpdateCore.normalizeSha256(info.sha256) != null
    // 其它版本残留的下载状态不算数，一律当 Idle 显示
    val st: UpdateDownloadState = download.takeIf { it.tagOrNull == info.tag } ?: UpdateDownloadState.Idle

    // 更新说明可能很长：限制高度内部滚动，避免把弹窗撑出屏幕
    Text(
        info.notes.ifBlank { "有新版本可用，建议更新。" },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = Containers.scrollMaxHeight)
            .verticalScroll(rememberScrollState()),
    )
    if (info.prerelease) {
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "这是测试版",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.tertiary,
        )
    }
    Spacer(Modifier.height(Spacing.lg))

    when (st) {
        is UpdateDownloadState.Downloading -> DownloadingBlock(st, onPause)
        is UpdateDownloadState.Paused -> PausedBlock(st, onDismiss, onDownload)
        is UpdateDownloadState.Verifying -> VerifyingBlock()
        is UpdateDownloadState.Verified -> VerifiedBlock(info, st, onDismiss, onInstall)
        is UpdateDownloadState.Failed -> FailedBlock(info, st, canInApp, onDismiss, onDownload, onOpenBrowser)
        UpdateDownloadState.Idle -> {
            if (canInApp) ReadyBlock(onDismiss, onDownload) else ManualOnlyBlock(info, onDismiss, onOpenBrowser)
        }
    }
}

@Composable
private fun ReadyBlock(onDismiss: () -> Unit, onDownload: () -> Unit) {
    Text(
        "安装包会在应用内下载，并用 SHA-256 校验通过后才允许安装；校验不一致的文件会被立即删除。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.lg))
    DialogFooter(dismissLabel = "稍后", onDismiss = onDismiss, actionLabel = "下载并校验", onAction = onDownload)
}

@Composable
private fun ManualOnlyBlock(info: UpdateInfo, onDismiss: () -> Unit, onOpenBrowser: (String) -> Unit) {
    Text(
        "此版本未提供应用内下载所需的校验信息（缺少安装包地址或 SHA-256），请前往发布页下载并手动安装。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.lg))
    DialogFooter(
        dismissLabel = "稍后",
        onDismiss = onDismiss,
        actionLabel = "前往下载",
        onAction = { onOpenBrowser(info.url) },
    )
}

@Composable
private fun DownloadingBlock(st: UpdateDownloadState.Downloading, onPause: () -> Unit) {
    val fraction = UpdateCore.progressFraction(st.bytes, st.total)
    val pct = (fraction * 100f).toInt()
    Text("正在下载安装包…", style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(Spacing.sm))
    DownloadProgressBar(progress = fraction)
    Spacer(Modifier.height(Spacing.xs))
    val detail = buildString {
        append(pct).append("% · ")
        append(SizeFormat.text(st.bytes)).append(" / ").append(SizeFormat.text(st.total))
        UpdateCore.speedText(st.bytesPerSec).takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
        UpdateCore.etaText(st.total - st.bytes, st.bytesPerSec)?.let { append(" · 剩 ").append(it) }
    }
    Text(
        detail,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.lg))
    DialogFooter(dismissLabel = "暂停", onDismiss = onPause)
}

@Composable
private fun PausedBlock(st: UpdateDownloadState.Paused, onDismiss: () -> Unit, onDownload: () -> Unit) {
    Text("已暂停下载", style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(Spacing.xs))
    Text(
        "已下载 " + SizeFormat.text(st.bytes) + " / " + SizeFormat.text(st.total) + " · 继续后从断点续传",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.lg))
    DialogFooter(dismissLabel = "关闭", onDismiss = onDismiss, actionLabel = "继续下载", onAction = onDownload)
}

@Composable
private fun VerifyingBlock() {
    Text("正在校验安装包…", style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(Spacing.xs))
    Text(
        "对整包计算 SHA-256 并与发布信息比对，校验通过前不允许安装。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 安装前结果展示：只看得到「校验通过」这一种状态能拿到安装按钮。 */
@Composable
private fun VerifiedBlock(
    info: UpdateInfo,
    st: UpdateDownloadState.Verified,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.CheckCircle,
            null,
            Modifier.size(IconSize.md),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            "校验通过，可以安装",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    Spacer(Modifier.height(Spacing.sm))
    Text(
        "版本 " + info.tag + " · 安装包 " + SizeFormat.text(st.sizeBytes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.xs))
    Text(
        "SHA-256\n" + st.sha256,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.sm))
    Text(
        "安装仍会经过系统签名校验。若系统提示「允许安装未知应用」，授权后回来再点一次即可。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.lg))
    DialogFooter(dismissLabel = "稍后", onDismiss = onDismiss, actionLabel = "安装更新", onAction = onInstall)
}

@Composable
private fun FailedBlock(
    info: UpdateInfo,
    st: UpdateDownloadState.Failed,
    canInApp: Boolean,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Default.ErrorOutline,
            null,
            Modifier.size(IconSize.md),
            tint = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            "更新下载失败",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
    Spacer(Modifier.height(Spacing.sm))
    Text(
        st.reason,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.lg))
    DialogFooter(
        dismissLabel = "关闭",
        onDismiss = onDismiss,
        actionLabel = if (canInApp) "重试" else "前往下载",
        onAction = { if (canInApp) onDownload() else onOpenBrowser(info.url) },
    )
}

@Composable
private fun DialogFooter(
    dismissLabel: String,
    onDismiss: () -> Unit,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextAction(text = dismissLabel, onClick = onDismiss, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.width(Spacing.sm))
            PrimaryAction(text = actionLabel, onClick = onAction)
        }
    }
}

// ---------------- 预览 ----------------

private val previewInfo = UpdateInfo(
    tag = "v2.7.0",
    url = "https://github.com/YuanDayo/asmr-player/releases",
    notes = "新增应用内更新下载与 SHA-256 校验；修复曲库筛选返回后丢失；队列支持跟手拖拽与边缘自动滚动。",
    apkUrl = "https://github.com/YuanDayo/asmr-player/releases/download/v2.7.0/kiite-player-v2.7.0.apk",
    sha256 = "ab12".repeat(16),
)

@Composable
private fun UpdatePreviewCard(state: UpdateDownloadState) {
    Surface(
        shape = asmrShape(Radius.xl),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(min = Containers.dialogMinWidth, max = Containers.dialogMaxWidth)
            .then(asmrBorder(asmrShape(Radius.xl))),
    ) {
        Column(Modifier.padding(Spacing.xl)) {
            Text("发现新版本 " + previewInfo.tag, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(Spacing.md))
            UpdateDialogContent(
                info = previewInfo,
                download = state,
                onDismiss = {},
                onDownload = {},
                onPause = {},
                onInstall = {},
                onOpenBrowser = {},
            )
        }
    }
}

@Preview(name = "更新弹窗 · 可下载 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360)
@Composable
private fun UpdateDialogReadyPreview() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.LIGHT) {
        UpdatePreviewCard(UpdateDownloadState.Idle)
    }
}

@Preview(name = "更新弹窗 · 下载中 · 深色", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360)
@Composable
private fun UpdateDialogDownloadingPreview() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.DARK) {
        UpdatePreviewCard(
            UpdateDownloadState.Downloading(tag = "v2.7.0", bytes = 18_300_000, total = 27_400_000, bytesPerSec = 1_900_000),
        )
    }
}

@Preview(name = "更新弹窗 · 校验通过 · 大字体", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, fontScale = 1.3f)
@Composable
private fun UpdateDialogVerifiedPreview() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.LIGHT) {
        UpdatePreviewCard(
            UpdateDownloadState.Verified(
                tag = "v2.7.0",
                path = "/data/user/0/com.kiite.player/files/updates/kiite-player-v2.7.0.apk",
                sha256 = "ab12".repeat(16),
                sizeBytes = 27_400_000,
            ),
        )
    }
}

@Preview(name = "更新弹窗 · 校验失败 · 深色", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360)
@Composable
private fun UpdateDialogFailedPreview() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.DARK) {
        UpdatePreviewCard(
            UpdateDownloadState.Failed(
                tag = "v2.7.0",
                reason = "SHA-256 校验不一致，安装包可能已损坏或被篡改，已删除下载文件",
            ),
        )
    }
}
