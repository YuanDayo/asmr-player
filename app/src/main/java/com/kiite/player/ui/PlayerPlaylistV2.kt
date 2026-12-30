package com.kiite.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.core.TimeFormat
import com.kiite.player.core.TrackEntry
import com.kiite.player.ui.theme.ControlSize
import com.kiite.player.ui.theme.Elevation
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Motion
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.TouchTarget
import kotlinx.coroutines.launch

private object PlaylistV2Dim {
    val handleWidth = 36.dp
    val handleHeight = 4.dp
    val halfFraction = 0.62f
    val fullFraction = 0.93f
    val minFraction = 0.36f
    val maxFraction = 0.96f
    val closeFraction = 0.45f
}

/**
 * 播放列表底部弹层：默认半展开，拖顶部把手/标签栏可跟手到全展开或下滑关闭；
 * 「当前播放 / 历史播放」双标签，行右侧移除 X + 小号拖拽排序把手，底部播放模式与定时停止。
 */
@Composable
internal fun PlayerPlaylistV2(
    vm: MainViewModel,
    playlist: List<TrackEntry>,
    currentPath: String,
    autoScroll: Boolean,
    onPick: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMoveTo: (String, Int) -> Boolean,
    onReset: () -> Unit,
    onAdd: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }
    val scheme = MaterialTheme.colorScheme
    val playMode by vm.playMode.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sleepOpen by remember { mutableStateOf(false) }
    val historyRecords = remember(history.records) {
        history.records.sortedByDescending { it.lastPlayedAtMs }
    }
    val sourceLabel = remember(playlist, currentPath) {
        playlist.firstOrNull { it.queueId == currentPath }?.folderName?.takeIf { it.isNotBlank() }
            ?: playlist.firstOrNull()?.folderName?.takeIf { it.isNotBlank() }
            ?: "当前播放队列"
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val maxHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        var expanded by rememberSaveable { mutableStateOf(false) }
        val sheetFraction = remember { Animatable(PlaylistV2Dim.halfFraction) }
        var dragFraction by remember { mutableFloatStateOf(Float.NaN) }
        val scope = rememberCoroutineScope()
        val displayedFraction = if (dragFraction.isNaN()) sheetFraction.value else dragFraction

        fun animateToFraction(from: Float, target: Float) {
            scope.launch {
                sheetFraction.snapTo(from)
                sheetFraction.animateTo(target, Motion.settle())
            }
        }
        LaunchedEffect(expanded) {
            sheetFraction.animateTo(
                if (expanded) PlaylistV2Dim.fullFraction else PlaylistV2Dim.halfFraction,
                Motion.settle(),
            )
        }
        val headerDrag = Modifier.pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { dragFraction = sheetFraction.value },
                onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    val base = if (dragFraction.isNaN()) sheetFraction.value else dragFraction
                    dragFraction = (base - dragAmount / maxHeightPx)
                        .coerceIn(PlaylistV2Dim.minFraction, PlaylistV2Dim.maxFraction)
                },
                onDragEnd = {
                    val f = dragFraction.takeIf { !it.isNaN() } ?: sheetFraction.value
                    dragFraction = Float.NaN
                    when {
                        f < PlaylistV2Dim.closeFraction -> onClose()
                        f > (PlaylistV2Dim.halfFraction + PlaylistV2Dim.fullFraction) / 2f -> {
                            expanded = true
                            animateToFraction(f, PlaylistV2Dim.fullFraction)
                        }
                        else -> {
                            expanded = false
                            animateToFraction(f, PlaylistV2Dim.halfFraction)
                        }
                    }
                },
                onDragCancel = {
                    val f = dragFraction.takeIf { !it.isNaN() } ?: sheetFraction.value
                    dragFraction = Float.NaN
                    animateToFraction(f, if (expanded) PlaylistV2Dim.fullFraction else PlaylistV2Dim.halfFraction)
                },
            )
        }

        // 点击面板外区域关闭
        Box(
            Modifier
                .fillMaxSize()
                .background(scheme.scrim.copy(alpha = 0.38f))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                ),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(maxHeight * displayedFraction)
                .clip(asmrTopShape(Radius.xxl))
                .background(scheme.surface)
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .navigationBarsPadding()
                .padding(top = Spacing.xs),
        ) {
            Column(Modifier.fillMaxWidth().then(headerDrag)) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = Spacing.xs)
                        .size(width = PlaylistV2Dim.handleWidth, height = PlaylistV2Dim.handleHeight)
                        .clip(asmrShape(Radius.pill))
                        .background(scheme.outlineVariant),
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.KeyboardArrowDown, "关闭播放列表", tint = scheme.onSurface)
                    }
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        PlaylistTab(
                            text = "当前播放",
                            count = playlist.size,
                            selected = tab == 0,
                            onClick = { tab = 0 },
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        PlaylistTab(
                            text = "历史播放",
                            count = 0,
                            selected = tab == 1,
                            onClick = { tab = 1 },
                        )
                    }
                    IconButton(onClick = onAdd) {
                        Icon(Icons.Default.PlaylistAdd, "加入队列", tint = scheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onReset) {
                        Icon(Icons.Default.DeleteOutline, "清空播放列表", tint = scheme.onSurfaceVariant)
                    }
                }
            }
            Text(
                "来自：" + if (tab == 0) sourceLabel else "最近播放记录",
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab == 0) {
                    if (playlist.isEmpty()) {
                        PlaylistEmptyHint("播放列表为空，点右上角加入队列")
                    } else {
                        QueueListV2(
                            playlist = playlist,
                            currentPath = currentPath,
                            autoScroll = autoScroll,
                            onPick = onPick,
                            onRemove = onRemove,
                            onMoveTo = onMoveTo,
                        )
                    }
                } else {
                    if (historyRecords.isEmpty()) {
                        PlaylistEmptyHint("还没有播放历史")
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            itemsIndexed(historyRecords, key = { _, r -> "hist:" + r.trackPath }) { _, record ->
                                val title = record.trackName.ifBlank {
                                    record.trackPath.substringAfterLast('/')
                                }
                                PlaylistTextRow(
                                    title = title,
                                    artist = record.projectName,
                                    active = record.trackPath == playlist.firstOrNull { it.queueId == currentPath }?.path,
                                    onClick = {
                                        vm.continueFromHistory(record)
                                        onClose()
                                    },
                                    trailing = {
                                        IconButton(onClick = { vm.removeHistoryRecord(record.trackPath) }) {
                                            Icon(
                                                Icons.Default.Close,
                                                "从历史记录移除",
                                                Modifier.size(IconSize.sm),
                                                tint = scheme.onSurfaceVariant,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                val (modeIcon, modeLabel) = when (playMode) {
                    "loop" -> Icons.Default.Repeat to "列表循环"
                    "shuffle" -> Icons.Default.Shuffle to "随机播放"
                    else -> Icons.Default.PlaylistPlay to "顺序播放"
                }
                PlaylistBottomAction(
                    icon = modeIcon,
                    text = modeLabel,
                    onClick = { vm.cyclePlayMode() },
                    modifier = Modifier.weight(1f),
                )
                PlaylistBottomAction(
                    icon = Icons.Default.Bedtime,
                    text = "定时停止",
                    onClick = { sleepOpen = true },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (sleepOpen) {
        SleepTimerSheet(vm = vm, onDismiss = { sleepOpen = false })
    }
}

@Composable
private fun PlaylistTab(
    text: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(asmrShape(Radius.md))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
        )
        if (count > 0) {
            Text(
                count.toString(),
                modifier = Modifier.padding(start = Spacing.xxs, top = Spacing.xxs),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlaylistBottomAction(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .heightIn(min = TouchTarget.min)
            .clip(asmrShape(Radius.pill))
            .background(scheme.surfaceVariant.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(IconSize.sm), tint = scheme.onSurfaceVariant)
        Spacer(Modifier.width(Spacing.xs))
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlaylistEmptyHint(text: String) {
    Box(Modifier.fillMaxSize().padding(Spacing.xl), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PlaylistTextRow(
    title: String,
    artist: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = TouchTarget.row)
            .padding(start = Spacing.md, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (active) {
            Icon(
                Icons.Default.GraphicEq,
                "正在播放",
                Modifier.size(IconSize.sm),
                tint = scheme.primary,
            )
        } else {
            Spacer(Modifier.width(IconSize.sm))
        }
        Spacer(Modifier.width(Spacing.sm))
        Text(
            buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = if (active) scheme.primary else scheme.onSurface,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                ) { append(title) }
                if (artist.isNotBlank()) {
                    withStyle(SpanStyle(color = scheme.onSurfaceVariant)) {
                        append(" · ")
                        append(artist)
                    }
                }
            },
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing()
    }
}

/** 小号拖拽把手：只占 40dp 宽，图标 18dp，放在行最右侧。 */
@Composable
private fun PlaylistDragHandle(
    onStart: () -> Unit,
    onDelta: (Float) -> Unit,
    onStop: () -> Unit,
) {
    val onStartNow by rememberUpdatedState(onStart)
    val onDeltaNow by rememberUpdatedState(onDelta)
    val onStopNow by rememberUpdatedState(onStop)
    Box(
        Modifier
            .size(ControlSize.bar)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { onStartNow() },
                    onDragEnd = { onStopNow() },
                    onDragCancel = { onStopNow() },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        onDeltaNow(dragAmount)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.DragHandle,
            "按住上下拖动，调整播放顺序",
            Modifier.size(IconSize.sm),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 当前播放列表：点播 / 右侧 X 移除 / 最右小号拖拽把手跟手重排（带边缘自动滚动）。 */
@Composable
private fun QueueListV2(
    playlist: List<TrackEntry>,
    currentPath: String,
    autoScroll: Boolean,
    onPick: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMoveTo: (String, Int) -> Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val index = playlist.indexOfFirst { it.queueId == currentPath }
    val listState = rememberLazyListState()
    var draggingPath by remember { mutableStateOf<String?>(null) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    val dragOffset = remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val fallbackRowPx = with(density) { (TouchTarget.row + Spacing.xxs * 2).toPx() }
    val edgeZonePx = with(density) { PlayerDim.playlistDragEdge.toPx() }
    val maxStepPx = with(density) { PlayerDim.playlistDragMaxStep.toPx() }
    val playlistNow by rememberUpdatedState(playlist)
    val onMoveNow by rememberUpdatedState(onMoveTo)

    fun settle(path: String, rawOffset: Float) {
        val list = playlistNow
        if (list.isEmpty()) {
            dragOffset.floatValue = 0f
            return
        }
        val cur = dragIndex.coerceIn(0, list.size - 1)
        val rowPx = listState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.key == path }?.size?.toFloat()
            ?.takeIf { it > 0f } ?: fallbackRowPx
        val (target, rest) = com.kiite.player.core.QueueDragMath.consumeSlots(rawOffset, rowPx, cur, list.size)
        if (target == cur) {
            dragOffset.floatValue = rest
        } else if (onMoveNow.invoke(path, target)) {
            dragIndex = target
            dragOffset.floatValue = rest
        } else {
            dragOffset.floatValue = rawOffset.coerceIn(-rowPx / 2f, rowPx / 2f)
        }
    }

    LaunchedEffect(draggingPath != null) {
        if (draggingPath == null) return@LaunchedEffect
        while (true) {
            val path = draggingPath ?: break
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == path }
            if (info != null) {
                val rowPx = info.size.toFloat().takeIf { it > 0f } ?: fallbackRowPx
                val centerY = info.offset + dragOffset.floatValue + rowPx / 2f
                val li = listState.layoutInfo
                val step = com.kiite.player.core.QueueDragMath.edgeScrollSpeed(
                    pointerY = centerY,
                    viewportStart = li.viewportStartOffset.toFloat(),
                    viewportEnd = li.viewportEndOffset.toFloat(),
                    edgeZonePx = edgeZonePx,
                    maxStepPx = maxStepPx,
                )
                if (step != 0f) {
                    val consumed = listState.scrollBy(step)
                    if (consumed != 0f) {
                        dragOffset.floatValue += consumed
                        settle(path, dragOffset.floatValue)
                    }
                }
            }
            withFrameNanos { }
        }
    }

    LaunchedEffect(index, autoScroll) {
        if (autoScroll && index >= 0 && draggingPath == null) listState.animateScrollToItem(index)
    }

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(playlist, key = { _, t -> t.queueId }) { i, t ->
            val active = i == index
            val dragging = draggingPath == t.queueId
            val shape = asmrShape(Radius.md)
            PlaylistTextRow(
                title = t.baseName,
                artist = t.folderName,
                active = active,
                onClick = { onPick(i) },
                modifier = Modifier
                    .then(if (dragging) Modifier else Modifier.animateItem())
                    .zIndex(if (dragging) 1f else 0f)
                    .then(
                        if (dragging) {
                            Modifier
                                .graphicsLayer {
                                    translationY = dragOffset.floatValue
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                }
                                .shadow(Elevation.raised, shape)
                        } else {
                            Modifier
                        },
                    ),
                trailing = {
                    IconButton(
                        onClick = { onRemove(i) },
                        modifier = Modifier.size(ControlSize.bar),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            "从播放列表移除",
                            Modifier.size(IconSize.sm),
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                    PlaylistDragHandle(
                        onStart = {
                            draggingPath = t.queueId
                            dragIndex = playlist.indexOfFirst { it.queueId == t.queueId }
                            dragOffset.floatValue = 0f
                        },
                        onDelta = { delta ->
                            val path = draggingPath
                            if (path != null) {
                                dragOffset.floatValue += delta
                                settle(path, dragOffset.floatValue)
                            }
                        },
                        onStop = {
                            draggingPath = null
                            dragIndex = -1
                            dragOffset.floatValue = 0f
                        },
                    )
                },
            )
        }
    }
}
