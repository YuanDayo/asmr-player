package com.kiite.player.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.kiite.player.ui.asmrBorder
import com.kiite.player.ui.asmrShape
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.Containers
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.SemanticColors
import com.kiite.player.ui.theme.Spacing

private object DialogDim {
    val confirmMinWidth = 88.dp
}

/**
 * 统一弹窗容器（WP-6）：保留 AppDialog 调用签名，视觉统一为从底部弹出的 AppBottomSheet。
 * 表单 / 选择 / 结果 / 提示全部走这里；沉浸式全屏页面不使用它。
 */
@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    /** 内容自己带滚动容器（如 verticalScroll / LazyColumn）时传 false，避免嵌套滚动。 */
    scrollable: Boolean = true,
    /** true：强制实色底，不叠毛玻璃半透明，表单文字与输入框更清晰。 */
    solidSurface: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    AppBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        title = title,
        scrollable = scrollable,
        solidSurface = solidSurface,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl)) {
            content()
        }
    }
}

/**
 * 对话框的视觉主体（圆角卡片 + 内边距）。
 *
 * 单独抽出来是为了能预览：`Dialog` 在 Compose Preview 里不渲染内容，
 * 直接 Preview [AppDialog] 看到的是一片空白，等于没有预览。
 */
@Composable
private fun DialogContentFrame(
    title: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = asmrShape(Radius.xl),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(min = Containers.dialogMinWidth, max = Containers.dialogMaxWidth)
            .then(asmrBorder(asmrShape(Radius.xl))),
    ) {
        Column(Modifier.padding(Spacing.xl)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(Spacing.md))
            }
            content()
        }
    }
}

/**
 * 破坏性操作的二次确认（计划书 4.8 / 6.2）。
 *
 * 规则：删除播放列表、清空历史这类**不可撤销**的操作必须过它；
 * 移出队列这种能撤销的，走 Snackbar 的「撤销」，不再弹框打断。
 *
 * [centered] = true 时使用居中对话框 + 实色确认按钮（危险操作走语义危险色），
 * 适合「退出登录」这类需要明确阻断注意力的确认；默认 false 保持原底部弹层样式。
 */
@Composable
fun ConfirmDialog(
    title: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    text: String? = null,
    confirmLabel: String = "确定",
    dismissLabel: String = "取消",
    destructive: Boolean = false,
    centered: Boolean = false,
) {
    if (centered) {
        Dialog(onDismissRequest = onDismiss) {
            Box(
                Modifier.fillMaxWidth().padding(Spacing.lg),
                contentAlignment = Alignment.Center,
            ) {
                DialogContentFrame(title = title) {
                    if (text != null) {
                        Text(
                            text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SemanticColors.mutedText,
                        )
                        Spacer(Modifier.height(Spacing.lg))
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextAction(
                            text = dismissLabel,
                            onClick = onDismiss,
                            color = SemanticColors.mutedText,
                        )
                        PrimaryAction(
                            text = confirmLabel,
                            onClick = onConfirm,
                            cleanStyle = true,
                            containerColor = if (destructive) SemanticColors.dangerSolid else MaterialTheme.colorScheme.primary,
                            contentColor = if (destructive) SemanticColors.onDangerSolid else MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.widthIn(min = DialogDim.confirmMinWidth),
                        )
                    }
                }
            }
        }
        return
    }
    AppBottomSheet(onDismissRequest = onDismiss, title = title) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl)) {
            if (text != null) {
                Text(text, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(Spacing.md))
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextAction(
                    text = dismissLabel,
                    onClick = onDismiss,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(Spacing.lg))
                TextAction(
                    text = confirmLabel,
                    onClick = onConfirm,
                    color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

// ---------------- 预览 ----------------

@Composable
private fun DialogFramePreviewContent() {
    Column {
        DialogContentFrame(title = "删除这个播放列表？") {
            Text(
                "「睡前常用」里的 24 首不会被删除，只是不再归到这个列表。此操作不可撤销。",
                style = MaterialTheme.typography.bodyMedium,
                color = SemanticColors.mutedText,
            )
            Spacer(Modifier.height(Spacing.lg))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
                TextAction(text = "取消", onClick = {}, color = SemanticColors.mutedText)
                PrimaryAction(
                    text = "删除",
                    onClick = {},
                    cleanStyle = true,
                    containerColor = SemanticColors.dangerSolid,
                    contentColor = SemanticColors.onDangerSolid,
                    modifier = Modifier.widthIn(min = DialogDim.confirmMinWidth),
                )
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        DialogContentFrame(title = "退出 asmr.one 登录？") {
            Text(
                "退出后需要重新登录才能同步云端收藏，本机收藏不受影响。",
                style = MaterialTheme.typography.bodyMedium,
                color = SemanticColors.mutedText,
            )
            Spacer(Modifier.height(Spacing.lg))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
                TextAction(text = "取消", onClick = {}, color = SemanticColors.mutedText)
                PrimaryAction(
                    text = "退出登录",
                    onClick = {},
                    cleanStyle = true,
                    containerColor = SemanticColors.dangerSolid,
                    contentColor = SemanticColors.onDangerSolid,
                    modifier = Modifier.widthIn(min = DialogDim.confirmMinWidth),
                )
            }
        }
    }
}

@Preview(name = "确认框 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360)
@Composable
private fun AppDialogPreviewLight() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.LIGHT) { DialogFramePreviewContent() }
}

@Preview(name = "确认框 · 深色", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360)
@Composable
private fun AppDialogPreviewDark() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.DARK) { DialogFramePreviewContent() }
}

@Preview(name = "确认框 · 大字体", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, fontScale = 1.3f)
@Composable
private fun AppDialogPreviewLargeFont() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.LIGHT) { DialogFramePreviewContent() }
}
