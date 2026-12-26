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


/**
 * 底部控制区：进度条 + 时间行 + 走带。
 *
 * 按参考图拆成「裸」的两块（不套卡片）：进度条单独一行、走带单独一行，
 * 中间放睡眠定时与书签——它们是次级操作，用小字而不是按钮，不与大播放键抢视线。
 */
// 自定义滑块 thumb/track 在 material3 1.3 仍是实验 API
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
/** 播放 / 暂停图标：只淡入淡出、不做位移与缩放（同一个按钮换状态，动了位置反而像另一个按钮滑进来）。 */
@Composable
internal fun PlayPauseIcon(isPlaying: Boolean, size: androidx.compose.ui.unit.Dp) {
    androidx.compose.animation.AnimatedContent(
        targetState = isPlaying,
        transitionSpec = { fadeThrough() },
        label = "playPause",
    ) { playing ->
        Icon(
            if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
            if (playing) "暂停" else "播放",
            Modifier.size(size),
        )
    }
}

/**
 * 走带中央那颗播放键的液态版本。
 *
 * 原型里它是整页唯一的「实体」：径向高光贴左上、下沿压一圈内阴影、外沿一道细边，
 * 按下缩到 0.93 再弹回 —— 摸起来像一颗玻璃球，而不是一块贴纸。
 *
 * 只在液态玻璃生效时走这一支；其它皮肤仍是原来的 `FilledIconButton`（连涟漪都不变），
 * 所以经典 / 明快 / 深海这些皮肤观感零改动。
 */
@Composable
internal fun LiquidPlayButton(
    isPlaying: Boolean,
    tint: Color?,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    // 有封面主色就跟封面走：整页的进度条、播放键、歌词高亮是同一套色，
    // 换曲时一起变色（对标 Beans Music / AlgerMusicPlayer）。采不到才退回皮肤主色。
    val fill = tint ?: scheme.primary
    val content = if (tint != null) {
        // 采样值被夹在中等亮度，白字对比够；极浅的封面主色则用深字
        if (fill.luminance() > 0.72f) scheme.onBackground else Color.White
    } else {
        scheme.onPrimary
    }
    if (!LocalLiquidGlass.current.enabled) {
        FilledIconButton(
            onClick = onClick,
            modifier = Modifier.size(IconSize.hero),
            colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                containerColor = fill,
                contentColor = content,
            ),
        ) {
            PlayPauseIcon(isPlaying, PlayerDim.box30)
        }
        return
    }
    Box(
        Modifier
            .size(IconSize.hero)
            .pressScale(interaction, pressedScale = 0.93f)
            .clip(CircleShape)
            .background(fill)
            // 高光 / 色散 / 边缘光 / 噪点走同一份材质；这里不铺模糊（背后就是按钮自己）
            .asmrLiquidGlass(CircleShape, tint = tint, press = interaction, blur = false)
            .drawBehind {
                val d = size.minDimension
                // 下沿内阴影：球体的下半部分压暗，才有体积
                drawCircle(
                    Brush.verticalGradient(
                        0.52f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.26f),
                    ),
                )
                // 主色内辉光：封面的颜色从球心透出来一点，整页配色才是一体的
                if (tint != null) {
                    drawCircle(
                        Brush.radialGradient(
                            colors = listOf(tint.copy(alpha = 0.40f), Color.Transparent),
                            center = center,
                            radius = d * 0.55f,
                        ),
                        blendMode = BlendMode.Plus,
                    )
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides content,
        ) {
            PlayPauseIcon(isPlaying, PlayerDim.box30)
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerControls(
    isPlaying: Boolean,
    /** 封面主色：走带滑块与播放键的内辉光跟它走，`null` 时用皮肤主色。 */
    tint: Color?,
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    sleepState: com.kiite.player.playback.SleepState,
    fadeMs: Long,
    onSetSleep: (Long?) -> Unit,
    onStopAfterTrack: () -> Unit,
    onStopAfterWork: () -> Unit,
    onClearSleep: () -> Unit,
    onCycleFade: () -> Unit,
    playMode: String,
    onCyclePlayMode: () -> Unit,
    bookmarkCount: Int,
    /** 当前这一集的书签在走带上的位置（0–1）：进度条上的刻度点。 */
    bookmarkMarks: List<Float> = emptyList(),
    /** 是否显示走带书签入口（云端曲目已支持书签，保留该参数供布局复用）。 */
    showBookmarkButton: Boolean = true,
    onOpenBookmarks: () -> Unit,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    var timerMenu by remember { mutableStateOf(false) }
    var customOpen by remember { mutableStateOf(false) }
    // 走带上三颗钮的按压来源：液态玻璃下按下会缩一点（见 liquidPress）
    val modeSource = remember { MutableInteractionSource() }
    val prevSource = remember { MutableInteractionSource() }
    val nextSource = remember { MutableInteractionSource() }
    val duration = durationMs.coerceAtLeast(1L)
    val sliderValue = dragging ?: (positionMs.toFloat() / duration).coerceIn(0f, 1f)

    // M3 默认给按钮/滑条强制 48dp 触控区，走带整块被撑得很高；
    // 播放页按钮少而大，关掉这个膨胀，垂直空间还给台词
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalMinimumInteractiveComponentEnforcement provides false,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs)) {
        // 走带用项目统一的 AsmrSlider（细轨道 + 单点，见 components/AsmrControls.kt）：
        // M3 默认那套粗轨道加停止点在这里又重又吵，拖动时整条轨道还会变厚。
        AsmrSlider(
            modifier = Modifier.fillMaxWidth(),
            value = sliderValue,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSeekTo((it * duration).toLong()) }
                dragging = null
            },
            height = PlayerDim.height30,
            // 液态玻璃档：轨道内凹 + 主色渐变填充 + 白色滑块光点；其它皮肤保持原样
            liquid = LocalLiquidGlass.current.enabled,
            tint = tint,
            marks = bookmarkMarks,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                TimeFormat.clock(positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // 书签入口：带图标的弱胶囊，一眼看出能点（以前是夹在两个时间中间的纯文本）
            val hasBookmarks = bookmarkCount > 0
            val bookmarkTint = if (hasBookmarks) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            if (showBookmarkButton) {
                Row(
                    Modifier
                        .heightIn(min = ControlSize.inline)
                        .clip(asmrShape(Radius.pill))
                        .background(
                            if (hasBookmarks) MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                        )
                        .clickable(onClick = onOpenBookmarks)
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (hasBookmarks) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                        null,
                        Modifier.size(IconSize.xs),
                        tint = bookmarkTint,
                    )
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        if (hasBookmarks) "书签 " + bookmarkCount else "书签",
                        style = MaterialTheme.typography.labelSmall,
                        color = bookmarkTint,
                    )
                }
            }
            Text(
                TimeFormat.clock(if (durationMs > 0) durationMs else 0L),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // 走带：五格等宽，播放键才是屏幕正中。
        //
        // 以前是「左图标 — weight 弹簧 ×4 — 右文字」：左边是 40dp 图标、右边是 A-B 文字按钮，
        // 两个端头宽度不等，中间那颗播放键就被推到偏左 ~10dp（一眼能看出来但说不上哪不对）。
        // 现在每格 weight(1f) 且内容居中，端头宽窄不再影响中心；顺带 A-B 那格也能放下
        // 「A-B 循环」这种更长的状态字，不会挤成竖排。
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = onCyclePlayMode,
                    modifier = Modifier.size(ControlSize.bar).liquidPress(modeSource),
                    interactionSource = modeSource,
                ) {
                    Icon(
                        if (playMode == "shuffle") Icons.Default.Shuffle else Icons.Default.Repeat,
                        when (playMode) {
                            "shuffle" -> "随机播放（点按切换）"
                            "loop" -> "列表循环（点按切换）"
                            else -> "顺序播放（点按切换）"
                        },
                        Modifier.size(PlayerDim.box21),
                        tint = if (playMode == "sequence") {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = onPrev,
                    modifier = Modifier.size(ControlSize.transport).liquidPress(prevSource),
                    interactionSource = prevSource,
                ) {
                    Icon(Icons.Default.SkipPrevious, "上一首", Modifier.size(PlayerDim.icon27))
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                LiquidPlayButton(
                    isPlaying = isPlaying,
                    tint = tint,
                    onClick = onToggle,
                )
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(ControlSize.transport).liquidPress(nextSource),
                    interactionSource = nextSource,
                ) {
                    Icon(Icons.Default.SkipNext, "下一首", Modifier.size(PlayerDim.icon27))
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                // 第 5 格让给「睡眠定时」：睡前最常用；A-B 复读移到「更多 → 高级与作品管理」
                Box {
                    IconButton(
                        onClick = { timerMenu = true },
                        modifier = Modifier.size(ControlSize.bar),
                    ) {
                        Icon(
                            if (sleepState.active) Icons.Default.Bedtime else Icons.Default.Timer,
                            com.kiite.player.playback.SleepMath.buttonLabel(sleepState),
                            Modifier.size(PlayerDim.box21),
                            tint = when {
                                sleepState.fading -> MaterialTheme.colorScheme.tertiary
                                sleepState.active -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    DropdownMenu(
                        expanded = timerMenu,
                        onDismissRequest = { timerMenu = false },
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        shape = asmrShape(Radius.lg),
                        containerColor = MaterialTheme.colorScheme.surface,
                        border = asmrMenuBorder(),
                        modifier = Modifier.widthIn(min = Containers.menuMinWidth, max = Containers.menuMaxWidth),
                    ) {
                        DropdownMenuItem(
                            text = { Text("关闭定时") },
                            enabled = sleepState.active,
                            onClick = { onClearSleep(); timerMenu = false },
                        )
                        MenuLabel("按曲目边界停止")
                        SleepStopItem(
                            text = "播完本章后停止",
                            checked = sleepState.mode == com.kiite.player.playback.SleepStopMode.END_OF_TRACK,
                            onClick = { onStopAfterTrack(); timerMenu = false },
                        )
                        SleepStopItem(
                            text = "播完本作品后停止",
                            checked = sleepState.mode == com.kiite.player.playback.SleepStopMode.END_OF_WORK,
                            onClick = { onStopAfterWork(); timerMenu = false },
                        )
                        MenuLabel("倒计时停止")
                        FlowRow(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.md),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                        ) {
                            val activeMinutes = if (
                                sleepState.mode == com.kiite.player.playback.SleepStopMode.DURATION
                            ) {
                                (sleepState.totalMs / 60_000L).toInt()
                            } else {
                                null
                            }
                            com.kiite.player.playback.SleepMath.MINUTE_OPTIONS.forEach { m ->
                                AsmrFilterChip(
                                    selected = activeMinutes == m,
                                    onClick = { onSetSleep(m * 60L); timerMenu = false },
                                    label = { Text("$m 分", style = MaterialTheme.typography.labelMedium) },
                                )
                            }
                            AsmrFilterChip(
                                selected = activeMinutes != null && activeMinutes !in
                                    com.kiite.player.playback.SleepMath.MINUTE_OPTIONS,
                                onClick = { timerMenu = false; customOpen = true },
                                label = {
                                    Text(
                                        text = if (
                                            activeMinutes != null &&
                                            activeMinutes !in com.kiite.player.playback.SleepMath.MINUTE_OPTIONS
                                        ) {
                                            com.kiite.player.playback.SleepMath.formatRemaining(sleepState.remainingMs)
                                        } else {
                                            "自定义…"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                            )
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        MenuLabel("倒计时结束前的渐停")
                        DropdownMenuItem(
                            text = { Text(com.kiite.player.playback.SleepMath.fadeLabel(fadeMs) + "（点按切换）") },
                            onClick = { onCycleFade() },
                        )
                    }
                    if (customOpen) {
                        SleepCustomDialog(
                            initialMinutes = if (
                                sleepState.mode == com.kiite.player.playback.SleepStopMode.DURATION
                            ) {
                                (sleepState.totalMs / 60_000L).toInt()
                            } else {
                                0
                            },
                            onDismiss = { customOpen = false },
                            onConfirm = { minutes ->
                                onSetSleep(minutes * 60L)
                                customOpen = false
                            },
                        )
                    }
                }
            }
            }
        }
    }
}

