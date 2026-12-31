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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import coil.imageLoader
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


/**
 * 图文并行阅读（B5）：上 = 台本，下 = 图片，中间分隔条可上下拖动调整比例。
 * 拖动时只在本地改比例，松手才写设置（避免每帧写 DataStore）。
 */
@Composable
internal fun ParallelReadingSplit(
    images: List<String>,
    imageIndex: Int,
    onImageIndex: (Int) -> Unit,
    onOpenImage: (Int) -> Unit,
    ratio: Float,
    onRatioChange: (Float) -> Unit,
    script: @Composable () -> Unit,
) {
    var dragRatio by remember { mutableFloatStateOf(ParallelLayout.clampRatio(ratio)) }
    var dragging by remember { mutableStateOf(false) }
    var totalHeight by remember { mutableIntStateOf(0) }
    LaunchedEffect(ratio) {
        if (!dragging) dragRatio = ParallelLayout.clampRatio(ratio)
    }
    Column(
        Modifier
            .fillMaxSize()
            .onSizeChanged { totalHeight = it.height },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(ParallelLayout.scriptWeight(dragRatio)),
        ) {
            script()
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(PlayerDim.splitHandle)
                .background(asmrRowColor())
                .pointerInput(totalHeight) {
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = {
                            dragging = false
                            onRatioChange(ParallelLayout.clampRatio(dragRatio))
                        },
                        onDragCancel = {
                            dragging = false
                            onRatioChange(ParallelLayout.clampRatio(dragRatio))
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            if (totalHeight > 0) {
                                dragRatio = ParallelLayout.resizedRatio(
                                    dragRatio,
                                    dragAmount,
                                    totalHeight.toFloat(),
                                )
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .width(PlayerDim.splitGripWidth)
                    .height(PlayerDim.splitGrip)
                    .clip(asmrShape(Radius.pill))
                    .background(MaterialTheme.colorScheme.outline),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(ParallelLayout.imageWeight(dragRatio)),
        ) {
            ParallelImagePane(
                images = images,
                index = imageIndex,
                onIndexChange = onImageIndex,
                onOpenFull = onOpenImage,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** 图文并行里的图片窗格：可切换、点图进全屏缩放；加载失败只在本窗格提示，不影响台本与播放。 */
@Composable
internal fun ParallelImagePane(
    images: List<String>,
    index: Int,
    onIndexChange: (Int) -> Unit,
    onOpenFull: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("这个作品没有图片", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    val safeIndex = ParallelLayout.clampIndex(index, images.size)
    var retry by remember(safeIndex) { mutableIntStateOf(0) }
    var dragAcc by remember(safeIndex) { mutableFloatStateOf(0f) }
    val swipeThresholdPx = with(LocalDensity.current) { PlayerDim.imageSwipeThreshold.toPx() }
    Box(
        modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(images.size) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAcc = 0f },
                    onDragEnd = {
                        if (kotlin.math.abs(dragAcc) >= swipeThresholdPx && images.size > 1) {
                            val delta = if (dragAcc < 0) 1 else -1
                            onIndexChange(ParallelLayout.stepIndex(safeIndex, delta, images.size))
                        }
                        dragAcc = 0f
                    },
                    onDragCancel = { dragAcc = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragAcc += dragAmount
                    },
                )
            },
    ) {
        key(safeIndex, retry) {
            SubcomposeAsyncImage(
                model = File(images[safeIndex]),
                contentDescription = "作品图片 " + (safeIndex + 1),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().clickable { onOpenFull(safeIndex) },
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        InlineLoading(text = "正在载入图片…")
                    }
                },
                error = {
                    ImageLoadError(
                        name = File(images[safeIndex]).name,
                        onRetry = { retry++ },
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            )
        }
        IconButton(
            onClick = { onOpenFull(safeIndex) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(Spacing.xs)
                .size(PlayerDim.imageOverlayChip)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.42f)),
        ) {
            Icon(
                Icons.Default.OpenInFull,
                "全屏查看并缩放",
                Modifier.size(IconSize.sm),
                tint = Color.White,
            )
        }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.42f))
                .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    onIndexChange(ParallelLayout.stepIndex(safeIndex, -1, images.size))
                },
                enabled = images.size > 1,
                modifier = Modifier.size(PlayerDim.imageOverlayChip),
            ) {
                Icon(
                    Icons.Default.KeyboardArrowLeft,
                    "上一张图片",
                    Modifier.size(IconSize.md),
                    tint = Color.White,
                )
            }
            Text(
                ParallelLayout.counter(safeIndex, images.size) + " · 点图可全屏缩放",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
            )
            IconButton(
                onClick = {
                    onIndexChange(ParallelLayout.stepIndex(safeIndex, 1, images.size))
                },
                enabled = images.size > 1,
                modifier = Modifier.size(PlayerDim.imageOverlayChip),
            ) {
                Icon(
                    Icons.Default.KeyboardArrowRight,
                    "下一张图片",
                    Modifier.size(IconSize.md),
                    tint = Color.White,
                )
            }
        }
    }
}

/** 图片加载失败占位：只在图片区域提示，不影响周围音频与台本。 */
@Composable
internal fun ImageLoadError(
    name: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.padding(Spacing.md),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Default.Warning,
            null,
            Modifier.size(IconSize.md),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "图片加载失败",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            name,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            Spacer(Modifier.height(Spacing.xs))
            TextAction(text = "重试", onClick = onRetry, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** 图片墙：点开看大图；单张加载失败只在该格显示占位。 */
@Composable
internal fun ImagePanel(images: List<String>, onOpen: (Int) -> Unit) {
    if (images.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("这个作品没有图片", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    val chunks = images.mapIndexed { i, p -> i to p }.chunked(3)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.md),
    ) {
        chunks.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                row.forEach { item ->
                    val idx = item.first
                    val path = item.second
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(asmrShape(Radius.md))
                            .then(asmrBorder(asmrShape(Radius.md)))
                            .clickable { onOpen(idx) },
                    ) {
                        SubcomposeAsyncImage(
                            model = File(path),
                            contentDescription = "查看第 ${idx + 1} 张图片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            loading = {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                )
                            },
                            error = {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Default.Warning,
                                        "图片加载失败",
                                        Modifier.size(IconSize.sm),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(Spacing.sm))
        }
    }
}

/** 远端曲目 → 曲库可打开的云端详情目标：`("asmrone", id)` / `("dlsite", code)`。 */
internal fun remoteCloudTarget(
    remote: com.kiite.player.core.RemoteTrackDescriptor,
): Pair<String, String>? {
    val parsed = com.kiite.player.core.CloudKeys.parseWork(remote.workKey)
    if (parsed != null) {
        if (parsed.asmrId != null) return "asmrone" to parsed.asmrId.toString()
        val dlsiteCode = parsed.dlsiteCode
        if (!dlsiteCode.isNullOrBlank()) return "dlsite" to dlsiteCode
    }
    val workCode = remote.workCode
    if (remote.source == com.kiite.player.core.CloudSource.DLSITE && !workCode.isNullOrBlank()) {
        return "dlsite" to workCode
    }
    return null
}

/** 图片查看器既吃本地文件路径，也吃远端封面 URL。 */
internal fun imageModel(path: String): Any =
    if (path.startsWith("http://") || path.startsWith("https://")) path else File(path)

internal fun imageDisplayName(path: String): String =
    if (path.startsWith("http://") || path.startsWith("https://")) {
        path.substringAfterLast('/').substringBefore('?').ifBlank { "图片" }
    } else {
        File(path).name
    }

/** 全屏看图。 */
@Composable
internal fun ImageViewer(
    images: List<String>,
    start: Int,
    onClose: () -> Unit,
    /** 传了就显示「保存」，参数是当前这张图的路径（作品头图保存到相册用）。 */
    onSave: ((String) -> Unit)? = null,
) {
    var index by remember { mutableStateOf(start.coerceIn(0, (images.size - 1).coerceAtLeast(0))) }
    var imageRetry by remember(index) { mutableIntStateOf(0) }
    // 双击放大：1x ↔ 2.5x；放大后可以拖动查看，缩回 1x 才能上滑关闭
    var scale by remember { mutableStateOf(1f) }
    var offsetX by remember { mutableStateOf(0f) }
    var offsetY by remember { mutableStateOf(0f) }
    // 未放大时的拖拽累计：纵向上滑/下滑关闭，横向超过阈值切换上一张 / 下一张（首尾循环）
    var dragX by remember { mutableStateOf(0f) }
    var dragY by remember { mutableStateOf(0f) }
    val releases = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // 令牌是 @Composable getter，先在组合阶段取好，pointerInput 协程里只做 toPx
    val swipeThresholdDp = Spacing.xxl + Spacing.xxl + Spacing.sm
    val density = androidx.compose.ui.platform.LocalDensity.current
    val swipeThresholdPx = with(density) { swipeThresholdDp.toPx() }
    val closeThresholdPx = with(density) { (Spacing.xxl * 4).toPx() }
    // 换图时复位缩放与拖拽
    LaunchedEffect(index) {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
        dragY = 0f
        dragX = 0f
    }
    // 预取相邻前后各一张，减少切图白屏
    val preloadContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(index, images) {
        if (images.size <= 1) return@LaunchedEffect
        val loader = preloadContext.imageLoader
        val neighbors = listOf(
            (index - 1 + images.size) % images.size,
            (index + 1) % images.size,
        ).distinct().filter { it != index }
        neighbors.forEach { i ->
            runCatching {
                loader.enqueue(
                    ImageRequest.Builder(preloadContext)
                        .data(imageModel(images[i]))
                        .build(),
                )
            }
        }
    }
    fun resetZoom() {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
    }
    // 看图是真正的全屏：黑底、隐藏系统栏，底部操作条半透明叠在图片上
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val hostView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        val window = (ctx as? android.app.Activity)?.window
        val bars = if (window != null) {
            androidx.core.view.WindowCompat.getInsetsController(window, hostView)
        } else {
            null
        }
        bars?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
    Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // 让对话框窗口真正铺满：默认会给状态栏区域留出高度（实测约 125px）
        val dialogView = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.LaunchedEffect(Unit) {
            (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.apply {
                setLayout(
                    android.view.WindowManager.LayoutParams.MATCH_PARENT,
                    android.view.WindowManager.LayoutParams.MATCH_PARENT,
                )
                addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            }
        }
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
            key(index, imageRetry) {
                SubcomposeAsyncImage(
                    model = imageModel(images[index]),
                    contentDescription = "图片，左右滑动切换，双击放大，上滑关闭",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offsetX + if (scale <= 1.01f) dragX else 0f,
                            translationY = offsetY + if (scale <= 1.01f) dragY else 0f,
                        )
                        .pointerInput(index) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.01f) resetZoom() else scale = 2.5f
                                },
                            )
                        }
                        .pointerInput(index, images.size) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var anyPressed = true
                                // 0 = 未锁定，1 = 横向翻页，2 = 纵向关闭
                                var axis = 0
                                while (anyPressed) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    anyPressed = pressed.isNotEmpty()
                                    if (pressed.size >= 2) {
                                        // 双指缩放 / 平移：放大后只移动图片，不触发切图
                                        axis = 0
                                        val zoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        val next = (scale * zoom).coerceIn(1f, 4f)
                                        scale = next
                                        if (next > 1.01f) {
                                            offsetX += pan.x
                                            offsetY += pan.y
                                            dragX = 0f
                                            dragY = 0f
                                        } else {
                                            offsetX = 0f
                                            offsetY = 0f
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else if (pressed.size == 1) {
                                        val change = pressed.first()
                                        val dx = change.position.x - change.previousPosition.x
                                        val dy = change.position.y - change.previousPosition.y
                                        if (dx != 0f || dy != 0f) {
                                            if (scale > 1.01f) {
                                                // 放大态：水平 / 垂直拖动都用于平移，不切图、不关闭
                                                offsetX += dx
                                                offsetY += dy
                                            } else {
                                                if (axis == 0 && (kotlin.math.abs(dx) > 2f || kotlin.math.abs(dy) > 2f)) {
                                                    axis = if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) 1 else 2
                                                }
                                                if (axis == 1) {
                                                    dragX += dx
                                                    dragY = 0f
                                                } else if (axis == 2) {
                                                    dragY += dy
                                                    dragX = 0f
                                                }
                                            }
                                            change.consume()
                                        }
                                    }
                                }
                                // 松手：先记下结果，动画放到 awaitEachGesture 外面执行
                                var release = 0 // 0 回弹，1 下一张，2 上一张，3 下滑关闭，4 上滑关闭
                                if (scale <= 1.01f) {
                                    val tx = dragX
                                    val ty = dragY
                                    release = when {
                                        tx <= -swipeThresholdPx && images.size > 1 -> 1
                                        tx >= swipeThresholdPx && images.size > 1 -> 2
                                        ty >= closeThresholdPx -> 3
                                        ty <= -closeThresholdPx -> 4
                                        else -> 0
                                    }
                                }
                                releases.value = release
                            }
                            when (releases.value) {
                                1 -> {
                                    val a = androidx.compose.animation.core.Animatable(dragX)
                                    a.animateTo(-size.width.toFloat(), Motion.settle()) { dragX = value }
                                    index = (index + 1) % images.size
                                    dragX = 0f
                                }
                                2 -> {
                                    val a = androidx.compose.animation.core.Animatable(dragX)
                                    a.animateTo(size.width.toFloat(), Motion.settle()) { dragX = value }
                                    index = (index - 1 + images.size) % images.size
                                    dragX = 0f
                                }
                                3, 4 -> {
                                    val a = androidx.compose.animation.core.Animatable(dragY)
                                    val target = if (releases.value == 3) size.height.toFloat() else -size.height.toFloat()
                                    a.animateTo(target, Motion.settle()) { dragY = value }
                                    onClose()
                                    dragY = 0f
                                }
                                else -> {
                                    // 松手吸附回原位
                                    val ax = androidx.compose.animation.core.Animatable(dragX)
                                    val ay = androidx.compose.animation.core.Animatable(dragY)
                                    kotlinx.coroutines.coroutineScope {
                                        launch { ax.animateTo(0f, Motion.settle()) { dragX = value } }
                                        launch { ay.animateTo(0f, Motion.settle()) { dragY = value } }
                                    }
                                }
                            }
                            releases.value = 0
                            dragX = 0f
                            dragY = 0f
                        },
                    loading = {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            InlineLoading(
                                text = "正在载入图片…",
                                color = Color.White,
                            )
                        }
                    },
                    error = {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ImageLoadError(
                                name = imageDisplayName(images[index]),
                                onRetry = { imageRetry++ },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                )
            }
            // 顶部右侧「保存」：放在底部操作条会挤掉翻页按钮，这里单列一个角标
            if (onSave != null) {
                androidx.compose.material3.IconButton(
                    onClick = { onSave(images[index]) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = PlayerDim.pad40, end = Spacing.sm)
                        .background(
                            androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f),
                            androidx.compose.foundation.shape.CircleShape,
                        ),
                ) {
                    Icon(
                        androidx.compose.material.icons.Icons.Default.Save,
                        contentDescription = "保存到相册",
                        tint = androidx.compose.ui.graphics.Color.White,
                    )
                }
            }
            // 底部操作条：深色半透明 + 纯白文字（经典皮肤的主色是近黑，不能沿用默认文字色）
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f))
                    .padding(start = Spacing.itemGap, end = Spacing.itemGap, top = Spacing.itemGap, bottom = Spacing.xl),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val white = androidx.compose.ui.graphics.Color.White
                TextButton(onClick = { index = (index - 1 + images.size) % images.size }) {
                    Text("上一张", color = white)
                }
                Text(
                    (index + 1).toString() + " / " + images.size,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = white.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = { index = (index + 1) % images.size }) { Text("下一张", color = white) }
                if (scale > 1.01f) {
                    TextButton(onClick = { resetZoom() }) { Text("复位", color = white) }
                }
                TextButton(onClick = onClose) { Text("关闭", color = white) }
            }
        }
    }
}

