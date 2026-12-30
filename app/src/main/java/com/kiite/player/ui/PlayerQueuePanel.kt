@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kiite.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.core.ParallelLayout
import com.kiite.player.core.ParsedScript
import com.kiite.player.core.ProjectEntry
import com.kiite.player.core.ReadingPosition
import com.kiite.player.core.ReadingState
import com.kiite.player.core.TimedLine
import com.kiite.player.core.TimeFormat
import com.kiite.player.core.TrackEntry
import com.kiite.player.core.toDisplayTrackEntry
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.AsmrSlider
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.components.EmptyState
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.components.LoadingState
import com.kiite.player.ui.components.TrackListItem
import com.kiite.player.ui.theme.AccentFill
import com.kiite.player.ui.theme.Containers
import com.kiite.player.ui.theme.ControlSize
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Elevation
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.ScriptPalette
import com.kiite.player.ui.theme.Stroke
import com.kiite.player.ui.theme.TouchTarget
import com.kiite.player.ui.theme.LocalTopBarMetrics
import com.kiite.player.ui.theme.LocalEditorial
import com.kiite.player.ui.theme.LocalCoverFlight
import com.kiite.player.ui.theme.LocalIsBright
import com.kiite.player.ui.theme.LocalLiveBlur
import com.kiite.player.ui.theme.LocalLiquidGlass
import com.kiite.player.ui.theme.rememberCoverTint
import com.kiite.player.ui.theme.pressScale
import com.kiite.player.ui.theme.liquidPress
import com.kiite.player.ui.theme.sharedNowPlayingCover
import com.kiite.player.ui.theme.Animations
import com.kiite.player.ui.theme.Motion
import com.kiite.player.ui.theme.collapseEnter
import com.kiite.player.ui.theme.collapseExit
import com.kiite.player.ui.theme.fadeThrough
import com.kiite.player.ui.theme.popIn
import com.kiite.player.ui.theme.popOut
import com.kiite.player.ui.theme.panelMorph
import com.kiite.player.util.Permissions
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch


/** 范例里封面底部那条黑色均衡器。暂停时不启动任何动画，避免空转掉帧。 */
@Composable
internal fun EqStrip(playing: Boolean, modifier: Modifier = Modifier) {
    // 相位只在**绘制**阶段读。
    //
    // 以前是 `val phase by transition.animateFloat(...)`，然后 14 个 Bar 在组合阶段
    // 用 `fillMaxHeight(0.15 + 0.75 * sin(phase...))` 算高度 —— `phase` 一帧一换 ⇒
    // 整条 Row 每帧重组、每帧重新测量 14 个子节点。播放中它一直在跑，这就是
    // 「播放页什么都不动也卡」的主要来源（暂停时才停）。
    // 现在把它画进一个 Canvas：读 State 落在 draw 阶段，每帧只是重绘 14 个圆角矩形，
    // 不重组、不重排。
    val phase: androidx.compose.runtime.State<Float> = if (playing) {
        rememberInfiniteTransition(label = "eq").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = Motion.ambient(),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "phase",
        )
    } else {
        remember { mutableStateOf(0f) }
    }
    val barColor = MaterialTheme.colorScheme.secondaryContainer
    // 令牌（Spacing.*）是 @Composable 取值，只能在组合里先换算成像素再进绘制
    val padH = with(LocalDensity.current) { Spacing.gap10.toPx() }
    val padV = with(LocalDensity.current) { Spacing.sm.toPx() }
    val gap = with(LocalDensity.current) { Spacing.xs.toPx() }
    androidx.compose.foundation.Canvas(
        modifier
            .fillMaxWidth()
            .height(PlayerDim.height30)
            .background(MaterialTheme.colorScheme.onBackground),
    ) {
        val count = 14
        val usableW = (size.width - padH * 2 - gap * (count - 1)).coerceAtLeast(1f)
        val barW = usableW / count
        val usableH = (size.height - padV * 2).coerceAtLeast(1f)
        val p = phase.value
        for (i in 0 until count) {
            val f = if (playing) {
                val t = (p + i * 0.17f) % 1f
                (0.15f + 0.75f * kotlin.math.abs(kotlin.math.sin(t * 3.14159f))).coerceIn(0.15f, 0.9f)
            } else {
                0.25f
            }
            val barH = usableH * f
            drawRoundRect(
                color = barColor,
                topLeft = androidx.compose.ui.geometry.Offset(padH + i * (barW + gap), padV + usableH - barH),
                size = androidx.compose.ui.geometry.Size(barW, barH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2f),
            )
        }
    }
}

/** 播放列表：当前项目里的全部音频（跨章节、跨格式统合）。 */
@Composable
internal fun PlaylistPanel(
    coverage: Map<String, com.kiite.player.domain.ai.ScriptCoverage>,
    playlist: List<TrackEntry>,
    currentPath: String,
    autoScroll: Boolean,
    onPick: (Int) -> Unit,
    /** 传了就在每行右侧显示「移除」按钮。 */
    onRemove: ((Int) -> Unit)? = null,
    /**
     * 传了就在行首显示拖拽把手（路径, 目标下标），用于跟手拖动排序。
     * 传 null 时行首仍显示序号（只在不需要排序的场景，例如只读列表）。
     */
    onMoveTo: ((String, Int) -> Boolean)? = null,
) {
    if (playlist.isEmpty()) {
        EmptyState(title = "播放列表为空", description = "从曲库长按曲目，选「加入播放列表」")
        return
    }
    val index = playlist.indexOfFirst { it.queueId == currentPath }
    val listState = rememberLazyListState()
    // 正在拖的是哪一行 / 它当前在第几格。重排逐格提交，下标由这里自己记：
    // 不依赖 playlist 重组后的新下标（一次触摸事件可能早于重组到达，用旧值会来回抖）。
    var draggingPath by remember { mutableStateOf<String?>(null) }
    var dragIndex by remember { mutableIntStateOf(-1) }
    // 拖动中的额外位移（相对当前槽位，向下为正），画在 graphicsLayer.translationY 上。
    // 每跨过半行就把槽位换到相邻格并扣掉一行，卡片视觉上一直停在手指下面。
    val dragOffset = remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    // 量不到行高时的兜底（正常用列表实测的 item 高度）
    val fallbackRowPx = with(density) { (TouchTarget.row + Spacing.xxs * 2).toPx() }
    val edgeZonePx = with(density) { PlayerDim.playlistDragEdge.toPx() }
    val maxStepPx = with(density) { PlayerDim.playlistDragMaxStep.toPx() }
    // 拖动回调 / 自动滚动协程里读到的必须是最新队列与回调，不能用组合时捕获的旧值
    val playlistNow by rememberUpdatedState(playlist)
    val onMoveNow by rememberUpdatedState(onMoveTo)

    // 把累计位移换成「应移到第几格 + 剩余偏移」并提交；手指拖动与边缘自动滚动共用。
    // 换位失败（队列已变 / 播放器未连上）时把位移收回半个槽位内，下一次位移再重试。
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
        } else if (onMoveNow?.invoke(path, target) == true) {
            dragIndex = target
            dragOffset.floatValue = rest
        } else {
            dragOffset.floatValue = rawOffset.coerceIn(-rowPx / 2f, rowPx / 2f)
        }
    }

    // 拖到上/下边缘时自动滚动：每帧按卡片中心离边缘的距离算速度；滚了多少就把拖拽位移补多少
    // （内容往上滚 = 卡片相对手指往下走），越过半行照样换位，卡片始终跟着手指。
    LaunchedEffect(draggingPath != null) {
        if (draggingPath == null) return@LaunchedEffect
        while (true) {
            val path = draggingPath ?: break
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == path }
            if (info != null && onMoveNow != null) {
                val li = listState.layoutInfo
                val rowPx = info.size.toFloat().takeIf { it > 0f } ?: fallbackRowPx
                val centerY = info.offset + dragOffset.floatValue + rowPx / 2f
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

    // 自动滚到当前曲目：拖拽排序期间让位给手指（重排会改 index，不拦住会把列表抢走）
    LaunchedEffect(index, autoScroll) {
        if (autoScroll && index >= 0 && draggingPath == null) listState.animateScrollToItem(index)
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(playlist, key = { _, t -> t.queueId }) { i, t ->
            val active = i == index
            val dragging = draggingPath == t.queueId
            val ext = t.name.substringAfterLast('.', "").uppercase()
            val shape = asmrShape(Radius.md)
            TrackListItem(
                title = t.baseName,
                subtitle = ext + " · " + (coverage[t.path]?.summary ?: if (t.hasScript) "有台本" else "待查询"),
                active = active,
                leadingIcon = if (onMoveTo != null) {
                    {
                        QueueDragHandle(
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
                    }
                } else {
                    {
                        Text(
                            (i + 1).toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                onClick = { onPick(i) },
                trailing = {
                    if (active) {
                        Icon(
                            Icons.Default.PlayArrow,
                            "正在播放",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    onRemove?.let { remove ->
                        IconButton(onClick = { remove(i) }) {
                            Icon(Icons.Default.Close, "从播放列表移除", Modifier.size(IconSize.sm))
                        }
                    }
                },
                modifier = Modifier
                    .padding(horizontal = Spacing.md, vertical = Spacing.xxs)
                    // 重排时整行平滑让位，不做瞬间跳位
                    // 拖拽中的行不挂 animateItem：位置由拖拽位移逐帧控制（槽位换位是瞬时的，
                    // 位移同时扣掉一行来抵消）；其它行继续靠 animateItem 平滑让位
                    .then(if (dragging) Modifier else Modifier.animateItem())
                    // 拖拽中的行抬起来盖住相邻行（只有它自己有阴影 + 置顶）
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
            )
        }
    }
}

/**
 * 队列行首的拖拽把手。
 *
 * 按住上下拖 → 这一行跟着手指走（位移由 [PlaylistPanel] 画在行的 graphicsLayer 上），
 * 每越过半行提交一次换位；拖到列表上/下边缘时由外层自动滚动。
 * 这里只把纵向手势位移报出去（拖动中手指滑出把手范围仍继续收到事件），松手通知外层收尾；
 * 点行本身仍走 TrackListItem 的 onClick，不会误触排序。
 */
@Composable
internal fun QueueDragHandle(
    onStart: () -> Unit,
    onDelta: (Float) -> Unit,
    onStop: () -> Unit,
) {
    // draggable 的 state 只建一次：回调走 rememberUpdatedState，避免闭包捕获旧的队列/回调
    val onStartNow by rememberUpdatedState(onStart)
    val onDeltaNow by rememberUpdatedState(onDelta)
    val onStopNow by rememberUpdatedState(onStop)
    Icon(
        Icons.Default.DragHandle,
        contentDescription = "按住上下拖动，调整播放顺序",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .size(TouchTarget.min)
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta -> onDeltaNow(delta) },
                onDragStarted = { onStartNow() },
                onDragStopped = { onStopNow() },
            ),
    )
}

/** 从曲库里挑歌加进播放队列。 */
@Composable
internal fun QueueAddDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val scan by vm.scan.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    val all = scan?.tracks ?: emptyList()
    val list = if (q.isBlank()) {
        all
    } else {
        all.filter { it.name.contains(q, ignoreCase = true) || it.folderName.contains(q, ignoreCase = true) }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.material3.Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = asmrShape(Radius.lg),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.84f)
                .then(asmrBorder(asmrShape(Radius.lg))),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs, top = Spacing.itemGap, bottom = Spacing.itemGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("加入播放列表", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        list.size.toString() + " 首",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "关闭") }
                }
                androidx.compose.material3.OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    placeholder = { Text("搜索曲目名 / 文件夹") },
                )
                Spacer(Modifier.height(Spacing.itemGap))
                LazyColumn(Modifier.weight(1f)) {
                    itemsIndexed(list, key = { _, t -> t.path }) { _, t ->
                        ListItem(
                            headlineContent = {
                                Text(t.baseName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                val ext = t.name.substringAfterLast('.', "").uppercase()
                                Text(
                                    ext + " · " + t.folderName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingContent = {
                                Icon(Icons.Default.PlayArrow, "加入队列", tint = MaterialTheme.colorScheme.primary)
                            },
                            modifier = Modifier.clickable { vm.queueAdd(t) },
                        )
                    }
                }
            }
        }
    }
}

