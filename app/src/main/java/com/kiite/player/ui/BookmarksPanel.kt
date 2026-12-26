package com.kiite.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.components.ConfirmDialog
import com.kiite.player.ui.components.EmptyState
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SecondaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.core.Bookmark
import com.kiite.player.core.BookmarkMath
import com.kiite.player.core.HistoryMath
import com.kiite.player.core.HistoryRecord
import com.kiite.player.core.MediaSourceTag
import com.kiite.player.ui.theme.AccentFill
import com.kiite.player.ui.theme.ControlSize
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Stroke

/**
 * 「书签 / 历史」面板。
 *
 * 两块内容合成一个入口：都回答同一个问题——「我之前在听什么、听到哪儿了」，
 * 分成两个页面反而要用户先猜自己要找的东西被归到哪一边。
 */
@Composable
fun BookmarksPanel(vm: MainViewModel, onDismiss: () -> Unit) {
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val current by vm.currentTrack.collectAsStateWithLifecycle()
    val currentRemote by vm.currentRemote.collectAsStateWithLifecycle()
    val currentPath = current?.path ?: currentRemote?.stableKey
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Bookmark?>(null) }

    // 整页铺满，但必须挂在 Dialog 上：播放页里这层是 Box 的普通子节点，
    // 直接铺会盖在播放面板下面（看起来像没反应）。
    Dialog(
        onDismissRequest = onDismiss,
        // decorFitsSystemWindows = false：底色要铺到状态栏和导航栏下面，
        // 否则上下两条会露出后面播放页的画面，看着像没盖全
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val dialogView = androidx.compose.ui.platform.LocalView.current
        val darkBg = MaterialTheme.colorScheme.background.luminance() < 0.5f
        DisposableEffect(Unit) {
            val window = (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            if (window != null) {
                window.setLayout(
                    android.view.WindowManager.LayoutParams.MATCH_PARENT,
                    android.view.WindowManager.LayoutParams.MATCH_PARENT,
                )
                window.addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS,
                )
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window.setBackgroundDrawable(
                    android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT),
                )
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
                val bars = androidx.core.view.WindowCompat.getInsetsController(window, dialogView)
                bars.isAppearanceLightStatusBars = !darkBg
                bars.isAppearanceLightNavigationBars = !darkBg
            }
            onDispose {}
        }
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
        // 顶部与其它二级页统一：← + 中文大标题（不再叠英文小标，避免像另一套页面）
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = Spacing.sm, end = Spacing.lg, top = Spacing.xs, bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(ControlSize.action)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", Modifier.size(ControlSize.bar))
            }
            Text(
                "书签与历史",
                modifier = Modifier.padding(start = Spacing.xs),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            AsmrFilterChip(
                selected = tab == 0,
                onClick = { tab = 0 },
                label = { Text("书签 " + bookmarks.size) },
                leadingIcon = { Icon(Icons.Default.Bookmark, null, Modifier.size(IconSize.xs)) },
            )
            AsmrFilterChip(
                selected = tab == 1,
                onClick = { tab = 1 },
                label = { Text("历史 " + history.records.size) },
                leadingIcon = { Icon(Icons.Default.History, null, Modifier.size(IconSize.xs)) },
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Box(Modifier.weight(1f)) {
            if (tab == 0) {
                BookmarkList(
                    vm = vm,
                    bookmarks = bookmarks,
                    currentPath = currentPath,
                    // 只有当前在播那一集才有「现在的台本」，别的集无从判断行号是否还对得上
                    currentFingerprint = vm.scriptFingerprint(),
                    // 进度刻度用历史里记过的时长；没有就退化成按书签最远位置画
                    durationOf = { path -> history.records.firstOrNull { it.trackPath == path }?.durationMs ?: 0L },
                    onEdit = { editing = it },
                )
            } else {
                HistoryList(
                    vm = vm,
                    records = history.records,
                    todayMs = HistoryMath.todayMs(history.dailyListenedMs, System.currentTimeMillis()),
                    totalMs = history.totalListenedMs,
                )
            }
        }
        }
    }

    editing?.let { bm ->
        NoteDialog(
            bookmark = bm,
            onDismiss = { editing = null },
            onConfirm = { note, tag ->
                vm.updateBookmarkNote(bm.id, note)
                vm.updateBookmarkTag(bm.id, tag)
                editing = null
            },
        )
    }
}

// ---------- 书签 ----------

@Composable
private fun BookmarkList(
    vm: MainViewModel,
    bookmarks: List<Bookmark>,
    currentPath: String?,
    currentFingerprint: String,
    durationOf: (String) -> Long,
    onEdit: (Bookmark) -> Unit,
) {
    val grouped = remember(bookmarks) { BookmarkMath.grouped(bookmarks) }
    Column(Modifier.fillMaxSize()) {
        AddBookmarkBar(vm = vm, enabled = currentPath != null)
        if (grouped.isEmpty()) {
            EmptyState(
                title = "还没有书签",
                description = "播放时点上面的「加书签」记住当前时间点；也可以在台本每句右侧点书签图标，按句标记（再点一次取消）。",
                icon = Icons.Outlined.BookmarkBorder,
                modifier = Modifier.fillMaxSize().padding(Spacing.lg),
            )
            return@Column
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            // 二级页 / 全屏面板的最后一条也要能滚出系统手势条再留一格呼吸
            contentPadding = PaddingValues(bottom = Spacing.xl),
        ) {
            grouped.forEach { (trackPath, list) ->
                val head = list.first()
                item(key = "head-" + trackPath) {
                    val isCurrent = trackPath == currentPath
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(
                                if (isCurrent) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                },
                            )
                            .padding(horizontal = Spacing.lg, vertical = Spacing.itemGap),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                head.trackName.ifBlank { trackPath.substringAfterLast('/') },
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(Spacing.xs))
                            MediaSourceBadge(trackPath)
                        }
                        Text(
                            (if (isCurrent) "正在播放 · " else "") +
                                (head.projectName.takeIf { it.isNotBlank() } ?: "未知作品") +
                                " · " + list.size + " 条",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // 书签刻度：作品这一集里标过的位置在进度条上一眼可见
                        BookmarkTicks(
                            bookmarks = list,
                            durationMs = durationOf(trackPath),
                            modifier = Modifier.padding(top = Spacing.xs),
                        )
                    }
                }
                items(list, key = { it.id }) { bm ->
                    BookmarkRow(
                        bookmark = bm,
                        stale = bm.trackPath == currentPath &&
                            !MediaSourceTag.isRemote(bm.trackPath) &&
                            BookmarkMath.lineStale(bm, currentFingerprint),
                        onClick = {
                            vm.openBookmark(bm)
                            // 不关面板：连续听的时候常常要跳好几次
                        },
                        onEdit = { onEdit(bm) },
                        onDelete = { vm.deleteBookmark(bm.id) },
                    )
                }
            }
        }
    }
}

/** 顶部「在当前位置加书签」：只在这里收集播放进度，避免整个列表跟着 400ms 重组。 */
@Composable
private fun AddBookmarkBar(vm: MainViewModel, enabled: Boolean) {
    val ui by vm.player.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.gap10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("在当前位置加书签", style = MaterialTheme.typography.bodyMedium)
            Text(
                if (enabled) "当前 " + clockOf(ui.positionMs) else "先放一首再试",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PrimaryAction(
            text = "加书签",
            onClick = { vm.addBookmarkNow() },
            enabled = enabled,
            icon = Icons.Default.Bookmark,
        )
    }
}

@Composable
private fun BookmarkRow(
    bookmark: Bookmark,
    stale: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(start = Spacing.lg, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(asmrShape(Radius.xs))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = AccentFill.tile))
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        ) {
            Text(
                clockOf(bookmark.positionMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            if (bookmark.tag.isNotBlank()) {
                Box(
                    Modifier
                        .padding(bottom = Spacing.xxs)
                        .clip(asmrShape(Radius.pill))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
                ) {
                    Text(
                        bookmark.tag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            Text(
                // 备注优先，其次当初那一句的原文——按行书签至少还能看出标的是哪句
                bookmark.note.ifBlank { bookmark.lineText }
                    .ifBlank { if (bookmark.isLine) "（第 ${bookmark.lineIndex + 1} 句）" else "（无备注）" },
                style = MaterialTheme.typography.bodyMedium,
                color = if (bookmark.note.isBlank() && bookmark.lineText.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (bookmark.isLine) {
                Text(
                    when {
                        stale -> "第 ${bookmark.lineIndex + 1} 句 · 台本已变更"
                        // 写了备注时，把当初那句原文也带上，句子快照才完整
                        bookmark.note.isNotBlank() && bookmark.lineText.isNotBlank() ->
                            "第 ${bookmark.lineIndex + 1} 句 · " + bookmark.lineText
                        else -> "第 ${bookmark.lineIndex + 1} 句"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (stale) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val context = buildList {
                bookmark.prevLineText.takeIf { it.isNotBlank() }?.let { add("前：" + it) }
                bookmark.nextLineText.takeIf { it.isNotBlank() }?.let { add("后：" + it) }
            }.joinToString("　")
            if (context.isNotEmpty()) {
                Text(
                    context,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onEdit) {
            Icon(Icons.Default.Edit, "编辑备注", Modifier.size(IconSize.sm))
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, "删除书签", Modifier.size(IconSize.sm))
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun NoteDialog(
    bookmark: Bookmark,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    // 按 id 建 key：连续编辑两条不同书签时，输入框要跟着换成那一条的备注
    var text by remember(bookmark.id) { mutableStateOf(bookmark.note) }
    var tag by remember(bookmark.id) { mutableStateOf(bookmark.tag) }
    AppDialog(
        onDismissRequest = onDismiss,
        title = "书签 · " + clockOf(bookmark.positionMs),
    ) {
        Column {
            // 句子快照：编辑时也能看到当初标的是哪一句 / 前后句
            if (bookmark.lineText.isNotBlank()) {
                Text(
                    "第 " + (bookmark.lineIndex + 1) + " 句 · " + bookmark.lineText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(Spacing.sm))
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("备注（可留空）") },
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Spacing.md))
            Text(
                "标签",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth().padding(top = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                AsmrFilterChip(
                    selected = tag.isBlank(),
                    onClick = { tag = "" },
                    label = { Text("无", style = MaterialTheme.typography.labelMedium) },
                )
                BookmarkMath.TAGS.forEach { t ->
                    AsmrFilterChip(
                        selected = tag == t,
                        onClick = { tag = t },
                        label = { Text(t, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SecondaryAction(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            PrimaryAction(
                text = "保存",
                onClick = { onConfirm(text, tag) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 书签刻度条：轨道上把每条书签的位置标成一个小点。
 *
 * 时长未知（没听过 / 旧数据）时用最远书签位置当满格，至少能看出书签之间的相对分布。
 */
@Composable
private fun BookmarkTicks(
    bookmarks: List<Bookmark>,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    if (bookmarks.isEmpty()) return
    val total = durationMs.takeIf { it > 0L }
        ?: (bookmarks.maxOfOrNull { it.positionMs } ?: 0L).takeIf { it > 0L }
        ?: return
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val fill = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    val tick = MaterialTheme.colorScheme.surface
    val accent = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxWidth().height(BookmarkDim.tickBarHeight)) {
        val cy = size.height / 2f
        val h = BookmarkDim.trackThickness.toPx()
        drawRoundRect(
            color = track,
            topLeft = Offset(0f, cy - h / 2),
            size = androidx.compose.ui.geometry.Size(size.width, h),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2),
        )
        val maxFrac = bookmarks.maxOf { (it.positionMs.toFloat() / total).coerceIn(0f, 1f) }
        drawRoundRect(
            color = fill,
            topLeft = Offset(0f, cy - h / 2),
            size = androidx.compose.ui.geometry.Size(size.width * maxFrac, h),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2),
        )
        bookmarks.forEach { bm ->
            val x = (bm.positionMs.toFloat() / total).coerceIn(0f, 1f) * size.width
            drawCircle(color = tick, radius = BookmarkDim.tickRadius.toPx(), center = Offset(x, cy))
            drawCircle(color = accent, radius = BookmarkDim.tickCoreRadius.toPx(), center = Offset(x, cy))
        }
    }
}

// ---------- 历史 ----------

@Composable
internal fun HistoryList(
    vm: MainViewModel,
    records: List<HistoryRecord>,
    todayMs: Long,
    totalMs: Long,
    /** 整页复用时给底部留出悬浮栏的高度；弹窗里传 0 即可。 */
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val now = System.currentTimeMillis()
    // 一次算完哪些记录已失效，避免每一行都去曲库里线性查找一遍
    val unavailable = vm.unavailablePaths(records.map { it.trackPath })
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) {
        ConfirmDialog(
            title = "清空全部播放历史？",
            text = "清空后「继续收听」和收听统计里的记录都会消失，书签不受影响。此操作不可撤销。",
            confirmLabel = "清空",
            destructive = true,
            onConfirm = {
                confirmClear = false
                vm.clearHistory()
            },
            onDismiss = { confirmClear = false },
        )
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.gap10),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "今日 " + HistoryMath.formatDuration(todayMs),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "累计 " + HistoryMath.formatDuration(totalMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (records.isNotEmpty()) {
                // 清空历史不可恢复：先过确认框，再真正清掉（以前这一下点了就没了）
                TextAction(
                    text = "清空",
                    onClick = { confirmClear = true },
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (records.isEmpty()) {
            EmptyState(
                title = "还没有播放记录",
                description = "听过的每一集都会出现在这里，长作品下次接着听。",
                icon = Icons.Default.History,
                modifier = Modifier.fillMaxSize().padding(Spacing.lg),
            )
            return@Column
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding + Spacing.xl),
        ) {
            items(records, key = { it.trackPath }) { record ->
                HistoryRow(
                    record = record,
                    nowMs = now,
                    available = record.trackPath !in unavailable,
                    onContinue = { vm.continueFromHistory(record) },
                    onRemove = { vm.removeHistoryRecord(record.trackPath) },
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(
    record: HistoryRecord,
    nowMs: Long,
    available: Boolean,
    onContinue: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { onContinue() }
            .padding(start = Spacing.lg, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        record.trackName.ifBlank { record.trackPath.substringAfterLast('/') },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(Spacing.xs))
                    MediaSourceBadge(record.trackPath)
                }
                Text(
                    listOfNotNull(
                        record.projectName.takeIf { it.isNotBlank() },
                        HistoryMath.relativeTime(nowMs, record.lastPlayedAtMs),
                        if (record.playedCount > 1) "听过 " + record.playedCount + " 次" else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!available) {
                Text(
                    "文件已失效",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else if (record.finished) {
                Text(
                    "已听完",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Icon(
                    Icons.Default.PlayArrow,
                    "继续",
                    Modifier.size(IconSize.md),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Delete, "从历史中移除", Modifier.size(IconSize.sm))
            }
        }
        if (record.durationMs > 0L) {
            Row(Modifier.fillMaxWidth().padding(top = Spacing.itemGap, end = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                // 自绘细进度条：不用 LinearProgressIndicator，避免不同 Material3 版本间的参数差异
                Box(
                    Modifier
                        .weight(1f)
                        .height(Stroke.medium)
                        .clip(asmrShape(Radius.xxs))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(record.progress)
                            .height(Stroke.medium)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)),
                    )
                }
                Spacer(Modifier.width(Spacing.gap10))
                Text(
                    clockOf(record.positionMs) + " / " + clockOf(record.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 云端 / 本地来源小标签：今天的历史与书签里混排本地文件和云端曲目，一眼区分。 */
@Composable
private fun MediaSourceBadge(path: String) {
    val cloud = MediaSourceTag.isRemote(path)
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(asmrShape(Radius.pill))
            .background(if (cloud) scheme.primary.copy(alpha = AccentFill.tile) else scheme.surfaceVariant)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
    ) {
        Text(
            MediaSourceTag.label(path),
            style = MaterialTheme.typography.labelSmall,
            color = if (cloud) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** 书签刻度条的本页尺寸。 */
private object BookmarkDim {
    val tickBarHeight = 6.dp
    val trackThickness = 2.dp
    val tickRadius = 1.5.dp
    val tickCoreRadius = 0.9.dp
}

/** 12:34（书签与历史都用整秒，不显示十分位——这里不需要那么精确）。 */
internal fun clockOf(ms: Long): String {
    val total = (ms.coerceAtLeast(0L) / 1_000L)
    val hours = total / 3_600L
    val minutes = (total % 3_600L) / 60L
    val seconds = total % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
