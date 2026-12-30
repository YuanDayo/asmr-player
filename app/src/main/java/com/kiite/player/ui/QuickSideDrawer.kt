package com.kiite.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.kiite.player.core.DisplayMode
import com.kiite.player.ui.components.CompactSearchField
import com.kiite.player.core.SettingsSearchEntry
import com.kiite.player.core.SettingsSearchIndex
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Motion
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.ThemeMode
import com.kiite.player.ui.theme.TouchTarget
import java.io.File
import kotlinx.coroutines.launch

/** 侧边栏全局搜索用的作品条目：本地作品或云端收藏/已购。 */
data class SidebarWork(
    val key: String,
    val title: String,
    val subtitle: String,
    val keywords: String = "",
    val cover: String? = null,
    val projectPath: String? = null,
    val cloudSource: String? = null,
    val cloudId: String? = null,
)

private object QuickDrawerDim {
    val widthFraction = 0.86f
    val previewWidth = 308.dp
    val previewHeight = 620.dp
    val maxWidth = 380.dp
    val avatar = 36.dp
    val handleTop = 8.dp
}

/**
 * 从左侧滑出的快捷侧边栏：纯色表面、右侧大圆角、透明点击区关闭（无半透明遮罩）。
 * 一级页用顶栏菜单按钮打开；主页也支持左右滑呼出。
 */
@Composable
fun QuickSideDrawerOverlay(
    visible: Boolean,
    displayMode: DisplayMode,
    asmrLoggedIn: Boolean,
    asmrAccountName: String?,
    asmrExpired: Boolean,
    nickname: String = "",
    avatarPath: String? = null,
    onClose: () -> Unit,
    onOpenProfile: () -> Unit,
    onSelectDisplayMode: (DisplayMode) -> Unit,
    onOpenDlsite: () -> Unit,
    onOpenKikoeru: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    works: List<SidebarWork> = emptyList(),
    onOpenWork: (SidebarWork) -> Unit = {},
    onOpenSettingsEntry: (SettingsSearchEntry) -> Unit = {},
) {
    BackHandler(enabled = visible) { onClose() }
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(Motion.settle()) { -it } + fadeIn(Motion.enter(Motion.SHORT)),
        exit = slideOutHorizontally(Motion.settle()) { -it } + fadeOut(Motion.exit(Motion.SHORT)),
        modifier = Modifier.fillMaxSize().zIndex(8f),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val panelWidth = minOf(maxWidth * QuickDrawerDim.widthFraction, QuickDrawerDim.maxWidth)
            Box(Modifier.fillMaxSize()) {
                // 透明点击层：点空白处关闭，不画黑色半透明遮罩
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                        ) { onClose() },
                )
                QuickSideDrawerPanel(
                    displayMode = displayMode,
                    asmrLoggedIn = asmrLoggedIn,
                    asmrAccountName = asmrAccountName,
                    asmrExpired = asmrExpired,
                    nickname = nickname,
                    avatarPath = avatarPath,
                    onClose = onClose,
                    onOpenProfile = onOpenProfile,
                    onSelectDisplayMode = onSelectDisplayMode,
                    onOpenDlsite = onOpenDlsite,
                    onOpenKikoeru = onOpenKikoeru,
                    onOpenFavorites = onOpenFavorites,
                    onOpenDownloads = onOpenDownloads,
                    onOpenSettings = onOpenSettings,
                    works = works,
                    onOpenWork = onOpenWork,
                    onOpenSettingsEntry = onOpenSettingsEntry,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .width(panelWidth),
                )
            }
        }
    }
}

@Composable
private fun QuickSideDrawerPanel(
    displayMode: DisplayMode,
    asmrLoggedIn: Boolean,
    asmrAccountName: String?,
    asmrExpired: Boolean,
    nickname: String,
    avatarPath: String?,
    onClose: () -> Unit,
    onOpenProfile: () -> Unit,
    onSelectDisplayMode: (DisplayMode) -> Unit,
    onOpenDlsite: () -> Unit,
    onOpenKikoeru: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    works: List<SidebarWork> = emptyList(),
    onOpenWork: (SidebarWork) -> Unit = {},
    onOpenSettingsEntry: (SettingsSearchEntry) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var worksExpanded by remember(query) { mutableStateOf(false) }
    var settingsExpanded by remember(query) { mutableStateOf(false) }
    var panelDragPx by remember { mutableFloatStateOf(0f) }
    var panelWidthPx by remember { mutableIntStateOf(1) }
    val dragCloseThresholdPx = with(LocalDensity.current) { (Spacing.xxl * 2).toPx() }
    val q = query.trim()
    fun matches(vararg texts: String): Boolean =
        q.isEmpty() || texts.any { it.contains(q, ignoreCase = true) }
    val workHits = remember(q, works) {
        if (q.isEmpty()) emptyList()
        else works.filter { w ->
            w.title.contains(q, ignoreCase = true) ||
                w.subtitle.contains(q, ignoreCase = true) ||
                w.keywords.contains(q, ignoreCase = true)
        }
    }
    val settingHits = remember(q) {
        if (q.isEmpty()) emptyList() else SettingsSearchIndex.search(q, limit = 40)
    }

    Box(
        modifier
            // 跟手拖动关闭：面板整体跟手位移，松手弹簧吸附回原位或滑出关闭
            .graphicsLayer { translationX = panelDragPx }
            .onSizeChanged { panelWidthPx = it.width.coerceAtLeast(1) }
            .clip(asmrStartShape(Radius.xxl))
            .background(scheme.surface)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .pointerInput(Unit) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragCancel = {
                        total = 0f
                        scope.launch {
                            val a = Animatable(panelDragPx)
                            a.animateTo(0f, Motion.settle()) { panelDragPx = value }
                        }
                    },
                    onDragEnd = {
                        val start = panelDragPx
                        val close = start < -dragCloseThresholdPx
                        total = 0f
                        scope.launch {
                            val target = if (close) -panelWidthPx.toFloat() else 0f
                            val a = Animatable(start)
                            a.animateTo(target, Motion.settle()) { panelDragPx = value }
                            if (close) onClose() else panelDragPx = 0f
                        }
                    },
                    onHorizontalDrag = { change, amount ->
                        total += amount
                        panelDragPx = (panelDragPx + amount).coerceIn(-panelWidthPx.toFloat(), 0f)
                        if (panelDragPx < 0f) change.consume()
                    },
                )
            },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // 顶部：右上角把手（截图样式）
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = QuickDrawerDim.handleTop),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Menu, "收起侧边栏", tint = scheme.onSurface)
                }
            }
            CompactSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "搜索作品、设置项…",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            )
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                if (q.isEmpty() || matches("下载管理", "下载")) {
                    if (q.isEmpty()) SidebarSectionLabel("常用操作")
                    SidebarTextRow(
                        title = "下载管理",
                        subtitle = "查看下载中、排队与已完成任务",
                        icon = Icons.Default.Download,
                        onClick = onOpenDownloads,
                    )
                }
                if (q.isNotEmpty()) {
                    if (workHits.isNotEmpty()) {
                        SidebarSectionLabel("作品 · " + workHits.size)
                        val shown = if (worksExpanded) workHits else workHits.take(3)
                        shown.forEach { w ->
                            SidebarTextRow(
                                title = w.title,
                                subtitle = w.subtitle,
                                onClick = { onOpenWork(w) },
                            )
                        }
                        if (workHits.size > 3) {
                            SidebarExpandRow(
                                expanded = worksExpanded,
                                text = if (worksExpanded) "收起作品" else "展开全部 " + workHits.size + " 个作品",
                                onClick = { worksExpanded = !worksExpanded },
                            )
                        }
                    }
                    if (settingHits.isNotEmpty()) {
                        SidebarSectionLabel("设置 · " + settingHits.size)
                        val shown = if (settingsExpanded) settingHits else settingHits.take(3)
                        shown.forEach { e ->
                            SidebarTextRow(
                                title = e.title,
                                subtitle = e.breadcrumb,
                                onClick = { onOpenSettingsEntry(e) },
                            )
                        }
                        if (settingHits.size > 3) {
                            SidebarExpandRow(
                                expanded = settingsExpanded,
                                text = if (settingsExpanded) "收起设置" else "展开全部 " + settingHits.size + " 项设置",
                                onClick = { settingsExpanded = !settingsExpanded },
                            )
                        }
                    }
                }
                if (matches("发现", "DLsite", "云端探索", "已购", "kikoeru", "asmr.one", "asmr", "账号", "收藏", "歌单", "探索")) {
                    SidebarSectionLabel("发现")
                    if (matches("DLsite", "云端探索", "已购")) {
                        SidebarTextRow(
                            title = "DLsite",
                            subtitle = "云端探索 · 已购作品",
                            onClick = onOpenDlsite,
                        )
                    }
                    if (matches("kikoeru", "asmr.one", "asmr", "账号", "登录", "探索", "收藏", "歌单")) {
                        SidebarTextRow(
                            title = "kikoeru（asmr.one）",
                            subtitle = when {
                                asmrLoggedIn -> "已登录 · " + (asmrAccountName ?: "账号")
                                asmrExpired -> "登录已失效，点击重新登录"
                                else -> "未登录 · 探索与收藏"
                            },
                            error = asmrExpired && !asmrLoggedIn,
                            onClick = onOpenKikoeru,
                        )
                        SidebarTextRow(
                            title = if (asmrLoggedIn) "kikoeru 账号与同步" else "登录 kikoeru 账号",
                            subtitle = when {
                                asmrLoggedIn -> (asmrAccountName ?: "账号") + " · 同步收藏 / 退出登录"
                                asmrExpired -> "登录已失效，点击重新登录"
                                else -> "登录后同步喜欢与歌单"
                            },
                            error = asmrExpired && !asmrLoggedIn,
                            onClick = onOpenProfile,
                        )
                    }
                }
                if (matches("内容显示", "显示", "本地", "在线", "融合", "模式")) {
                    SidebarSectionLabel("内容显示")
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.lg, vertical = Spacing.xs)
                            .clip(asmrShape(Radius.pill))
                            .background(scheme.surfaceVariant)
                            .padding(Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DisplayMode.entries.forEach { mode ->
                            val selected = mode == displayMode
                            Box(
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = TouchTarget.min)
                                    .clip(asmrShape(Radius.pill))
                                    .background(if (selected) scheme.primary else Color.Transparent)
                                    .selectable(
                                        selected = selected,
                                        role = Role.Tab,
                                        onClick = { onSelectDisplayMode(mode) },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Text(
                        displayMode.description,
                        modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xs),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                if (matches("收藏", "收藏夹", "本机收藏", "DLsite", "kikoeru")) {
                    SidebarSectionLabel("收藏")
                    SidebarTextRow(
                        title = "收藏夹",
                        subtitle = "本机收藏 · DLsite · kikoeru",
                        onClick = onOpenFavorites,
                    )
                }
                if (matches("设置", "更多", "下载", "备份", "外观", "偏好")) {
                    SidebarSectionLabel("更多")
                    SidebarTextRow(
                        title = "设置",
                        subtitle = "外观 · 下载管理 · 备份与恢复",
                        onClick = onOpenSettings,
                    )
                }
                if (q.isNotEmpty() && workHits.isEmpty() && settingHits.isEmpty() &&
                    !matches("发现", "DLsite", "云端探索", "已购", "kikoeru", "asmr.one", "asmr", "账号", "收藏", "歌单", "探索", "内容显示", "显示", "本地", "在线", "融合", "模式", "收藏夹", "本机收藏", "设置", "更多", "下载", "备份", "外观", "偏好", "登录")
                ) {
                    Text(
                        "没有匹配的作品、设置或快捷入口",
                        modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xl),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(Spacing.lg))
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
            // 底部账号行（截图样式）
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = TouchTarget.row)
                    .clickable(role = Role.Button, onClick = onOpenProfile)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val hasAvatar = avatarPath != null && File(avatarPath).exists()
                if (hasAvatar) {
                    AsyncImage(
                        model = File(avatarPath.orEmpty()),
                        contentDescription = "头像",
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.size(QuickDrawerDim.avatar).clip(CircleShape),
                    )
                } else {
                    Box(
                        Modifier
                            .size(QuickDrawerDim.avatar)
                            .clip(CircleShape)
                            .background(scheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = com.kiite.player.R.drawable.kiite_logo,
                            contentDescription = "头像",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        nickname.ifBlank { "本地听众" },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (asmrLoggedIn) "kikoeru 已登录" else "个人资料与账号",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Icon(Icons.Default.MoreHoriz, null, tint = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SidebarExpandRow(
    expanded: Boolean,
    text: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.min)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.xl, vertical = Spacing.xs),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            if (expanded) "收起" else "展开全部",
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SidebarSectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = Spacing.xl, end = Spacing.xl, top = Spacing.gap14, bottom = Spacing.xs),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SidebarTextRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    error: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.row)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(IconSize.md), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(Spacing.sm))
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ---------------- 预览 ----------------

@Composable
private fun QuickSideDrawerPreviewFrame(largeFont: Boolean = false) {
    val density = LocalDensity.current
    val frame = @Composable {
        Box(
            Modifier
                .width(QuickDrawerDim.previewWidth)
                .background(MaterialTheme.colorScheme.background),
        ) {
            QuickSideDrawerPanel(
                displayMode = DisplayMode.FUSION,
                asmrLoggedIn = true,
                asmrAccountName = "kiite",
                asmrExpired = false,
                nickname = "本地听众",
                avatarPath = null,
                onClose = {},
                onOpenProfile = {},
                onSelectDisplayMode = {},
                onOpenDlsite = {},
                onOpenKikoeru = {},
                onOpenFavorites = {},
                modifier = Modifier.fillMaxWidth().height(QuickDrawerDim.previewHeight),
            )
        }
    }
    if (largeFont) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalDensity provides Density(density.density, fontScale = 1.4f),
        ) {
            frame()
        }
    } else {
        frame()
    }
}

@Preview(name = "侧边栏 · 浅色", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun QuickSideDrawerPreviewLight() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) { QuickSideDrawerPreviewFrame() }
}

@Preview(name = "侧边栏 · 深色", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun QuickSideDrawerPreviewDark() {
    AsmrTheme(themeMode = ThemeMode.DARK) { QuickSideDrawerPreviewFrame() }
}

@Preview(name = "侧边栏 · 大字体", showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun QuickSideDrawerPreviewLargeFont() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) { QuickSideDrawerPreviewFrame(largeFont = true) }
}
