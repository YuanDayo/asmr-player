package com.kiite.player.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kiite.player.ui.LiquidGlassPanel
import com.kiite.player.ui.asmrTopShape
import com.kiite.player.ui.theme.Animations
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.LocalLiquidGlass
import com.kiite.player.ui.theme.Motion
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.TouchTarget

/**
 * 统一底部弹层（计划书 4.5）：排序、筛选、播放选项、定时关闭、长按操作菜单全部基于它。
 *
 * 之前只有两处直接写 ModalBottomSheet，圆角/内边距各写一份；而排序筛选散落在
 * 页面内的下拉框里。统一之后只要认这一个入口，就不会再出现「有的筛选在顶部
 * 下拉、有的在底部弹层」的混乱。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    /** 内容区最大高度；列表型内容建议给 440dp，超过就内部滚动；null 默认屏高 88%。 */
    maxContentHeight: Dp? = null,
    /** 内容区是否由弹层统一包一层纵向滚动（内部自带 LazyColumn 的调用方传 false）。 */
    scrollable: Boolean = true,
    /** 表单类弹层传 true：底板用不透明 surface，避免玻璃透明透出底层文字。默认 false 保持原玻璃材质。 */
    solidSurface: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 直接停在完整展开态：长表单不再先以半屏态出现，避免按钮藏在折叠下方
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        modifier = modifier,
        // 容器透明，玻璃由内容自己画：这样弹层和播放页的卡片是**同一种材质**。
        // 以前是实色 surface，iOS 玻璃皮肤下弹出来就是一块白板（用户截图里的「更多」抽屉）。
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shape = asmrTopShape(Radius.xxl),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        // 系统栏 inset 交给内容自己让位（SheetContentFrame 里 navigationBarsPadding）。
        // 交给 ModalBottomSheet 的话，它会把内容区在导航栏处截断，底板铺不到屏幕最底，
        // 手势条那一条就成了透明的（用户截图里「更多页面底部透明」）。
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        SheetGlass(solidSurface = solidSurface) {
            SheetArrive {
                SheetContentFrame(
                    title = title,
                    maxContentHeight = maxContentHeight,
                    scrollable = scrollable,
                    content = content,
                )
            }
        }
    }
}

/**
 * 弹层底板：液态玻璃开启时是一块玻璃，关闭时退回原来的实色 surface。
 *
 * 模糊源用的是 `LocalHazeState`（AppRoot 把整页内容注册进去了），所以背后是
 * 「当前页面的内容」而不是壁纸 —— 播放页弹「更多」时，糊的是封面，不是桌面。
 */
@Composable
private fun SheetGlass(
    solidSurface: Boolean = false,
    content: @Composable () -> Unit,
) {
    val glass = LocalLiquidGlass.current.enabled
    LiquidGlassPanel(
        modifier = Modifier.fillMaxWidth(),
        shape = asmrTopShape(Radius.xxl),
        base = if (glass && !solidSurface) {
            // 0.72：再高就糊成一块白板，再低则在没能取到模糊的机型上读不清字
            MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surface
        },
    ) {
        content()
    }
}

/**
 * 弹层内容的入场：轻微上浮 + 淡入，跟在容器滑上来之后。
 *
 * `ModalBottomSheet` 自己只做「整块从底部滑上来」，内容在滑动过程中是静止的一张图；
 * 补一层 8dp 的上浮 + 淡入（延迟一帧）之后，读起来是「板子到位，内容落上去」。
 * 缩放刻意不用：弹层本身已经在位移，再叠缩放会让人以为整块玻璃在被捏。
 *
 * 只动 alpha / translationY，不改尺寸，所以不会和 `ModalBottomSheet` 的拖拽/回弹打架。
 */
@Composable
private fun SheetArrive(content: @Composable () -> Unit) {
    if (!Animations.enabled()) {
        content()
        return
    }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    // 令牌可能带 @Composable getter，先在组合里取出来，别在 graphicsLayer 的 lambda 里读
    val rise = Spacing.gap10
    val p by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = Motion.enter(Motion.SHORT),
        label = "sheetArrive",
    )
    Box(
        Modifier.graphicsLayer {
            alpha = p
            translationY = (1f - p) * rise.toPx()
        },
    ) {
        content()
    }
}

/**
 * 弹层的内容骨架（标题 + 可限高的内容区 + 底部留白）。
 *
 * 抽出来是为了能预览：`ModalBottomSheet` 在 Compose Preview 里不渲染，
 * 直接预览 [AppBottomSheet] 只会得到空白。
 */
@Composable
private fun SheetContentFrame(
    title: String?,
    maxContentHeight: Dp? = null,
    scrollable: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 无论调用方给多大的 maxContentHeight，都不超过屏高 88%（给键盘和状态栏留位）
    val screenLimit = LocalConfiguration.current.screenHeightDp.dp * 0.88f
    val limit = minOf(maxContentHeight ?: screenLimit, screenLimit)
    Column(modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
        if (title != null) {
            // 标题：左右同档内边距、离顶部留一格，字重跟页面标题一致。
            // 以前 start=xl / end=lg 且上边距为 0，标题贴在顶角圆弧里，看着是「歪」的。
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(
                    start = Spacing.xl,
                    end = Spacing.xl,
                    top = Spacing.md,
                    bottom = Spacing.md,
                ),
            )
        }
        Column(
            Modifier
                .heightIn(max = limit)
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            content = content,
        )
        Spacer(Modifier.height(Spacing.lg))
    }
}

/** 弹层里的一条操作：图标 + 文案，可标红表示破坏性操作。 */
@Composable
fun SheetAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.min)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(IconSize.md), tint = tint)
        Spacer(Modifier.width(Spacing.md))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

/** 弹层里的小标题（「排序」「筛选 · 社团」这类）。 */
@Composable
fun SheetSectionLabel(text: String, modifier: Modifier = Modifier, color: Color? = null) {
    Text(
        text,
        modifier.padding(start = Spacing.xl, end = Spacing.xl, top = Spacing.md, bottom = Spacing.xs),
        style = MaterialTheme.typography.labelMedium,
        color = color ?: MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// ---------------- 预览 ----------------

@Composable
private fun SheetFramePreviewContent() {
    Surface(
        shape = asmrTopShape(Radius.xxl),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        SheetContentFrame(title = "播放选项") {
            SheetSectionLabel("操作")
            SheetAction(label = "加入播放列表", icon = Icons.Default.PlaylistAdd, onClick = {})
            SheetAction(label = "选择台本", icon = Icons.Default.Description, onClick = {})
            SheetAction(label = "从播放列表移除", icon = Icons.Default.Close, destructive = true, onClick = {})
            SheetAction(label = "分享（未实现）", icon = Icons.Default.Share, enabled = false, onClick = {})
        }
    }
}

@Preview(name = "弹层 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360)
@Composable
private fun AppBottomSheetPreviewLight() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.LIGHT) { SheetFramePreviewContent() }
}

@Preview(name = "弹层 · 深色", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360)
@Composable
private fun AppBottomSheetPreviewDark() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.DARK) { SheetFramePreviewContent() }
}
