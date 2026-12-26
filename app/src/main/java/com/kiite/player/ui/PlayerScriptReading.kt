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


@Composable
internal fun ScriptPanel(
    parsed: ParsedScript,
    positionMs: Long,
    durationMs: Long,
    autoScroll: Boolean,
    speed: Float,
    fontScale: Float,
    onSeek: (Long) -> Unit,
    onLongPressLine: (Int) -> Unit = {},
    bookmarkedLines: Set<Int> = emptySet(),
    onToggleLineBookmark: (Int) -> Unit = {},
    /** 本地台本才有逐句书签与长按校准；远端字幕传 false 只保留点按跳转。 */
    allowLineActions: Boolean = true,
    lineHeightScale: Float = 1f,
    fontFamily: FontFamily = FontFamily.SansSerif,
    theme: ScriptReadTheme = ScriptReadTheme.FOLLOW,
    readingKey: String? = null,
    savedReading: ReadingPosition? = null,
    onSaveReading: (ReadingPosition) -> Unit = {},
) {
    val colors = scriptThemeColors(theme)
    // 换台本时换 key：滚动容器与暂停状态一起重置，旧台本的行号/比例不会串过来
    val groupKey = readingKey ?: "script"
    if (parsed.timedLines.isNotEmpty()) {
        key(groupKey) {
            TimedScript(
                parsed.timedLines,
                positionMs,
                autoScroll,
                fontScale,
                onSeek,
                onLongPressLine,
                bookmarkedLines,
                onToggleLineBookmark,
                lineHeightScale,
                fontFamily,
                colors,
                readingKey,
                savedReading,
                onSaveReading,
                allowLineActions,
            )
        }
    } else {
        key(groupKey) {
            PlainScript(
                parsed.plainText, positionMs, durationMs, autoScroll, speed, fontScale,
                lineHeightScale, fontFamily, colors,
                readingKey,
                savedReading,
                onSaveReading,
            )
        }
    }
}

/** 台本阅读主题：id 与设置存储一致。 */
enum class ScriptReadTheme(val id: String, val label: String) {
    FOLLOW("follow", "跟随应用"),
    PAPER("paper", "纸张"),
    NIGHT("night", "夜读"),
    ;

    companion object {
        fun of(id: String): ScriptReadTheme = entries.firstOrNull { it.id == id } ?: FOLLOW
    }
}

/** 主题解析出的颜色；null 表示沿用当前 MaterialTheme 的原配色。 */
internal data class ScriptThemeColors(
    val background: Color,
    val text: Color?,
    val active: Color?,
)

@Composable
internal fun scriptThemeColors(theme: ScriptReadTheme): ScriptThemeColors = when (theme) {
    ScriptReadTheme.FOLLOW -> ScriptThemeColors(Color.Transparent, null, null)
    ScriptReadTheme.PAPER -> ScriptThemeColors(
        ScriptPalette.paperBackground, ScriptPalette.paperText, ScriptPalette.paperAccent,
    )
    ScriptReadTheme.NIGHT -> ScriptThemeColors(
        ScriptPalette.nightBackground, ScriptPalette.nightText, ScriptPalette.nightAccent,
    )
}

/** 台本跟随状态：用户手动滚动时暂停自动跟随，[resume] 点击或超时后恢复。 */
@Stable
internal class FollowState {
    var paused by mutableStateOf(false)
    var job: Job? = null
}

/** 松手多久后恢复自动跟随。 */
internal val FOLLOW_RESUME_DELAY = 2_500L

/**
 * 台本时间轴的二分查找结构：构建一次，之后每次位置更新 O(log n)，
 * 代替逐行 indexOfLast（台本几百行时每 400ms 全量扫描不划算）。
 * 行序按 startMs 排序，返回值映射回原始行号，乱序 LRC 也能正确定位。
 */
internal class TimedIndex(lines: List<TimedLine>) {
    private val starts: LongArray
    private val order: IntArray

    init {
        val sorted = lines.withIndex().sortedBy { it.value.startMs }
        starts = LongArray(sorted.size) { sorted[it].value.startMs }
        order = IntArray(sorted.size) { sorted[it].index }
    }

    /** 最后一个 startMs <= positionMs 的原始行号；都不满足时返回 0。 */
    fun indexOf(positionMs: Long): Int {
        if (starts.isEmpty()) return 0
        val i = starts.binarySearch(positionMs)
        val at = if (i >= 0) i else -i - 2
        return if (at < 0) 0 else order[at]
    }
}

/**
 * 监听滚动容器的手势交互：用户拖动期间暂停台本自动跟随，
 * 松手 [FOLLOW_RESUME_DELAY] 毫秒后恢复。动画滚动不会触发 DragInteraction，不受影响。
 */
@Composable
internal fun rememberFollowState(source: InteractionSource, initialPaused: Boolean = false): FollowState {
    val state = remember { FollowState().also { if (initialPaused) it.paused = true } }
    val scope = rememberCoroutineScope()
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    state.job?.cancel()
                    state.paused = true
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    state.job?.cancel()
                    state.job = scope.launch {
                        delay(FOLLOW_RESUME_DELAY)
                        state.paused = false
                    }
                }
            }
        }
    }
    return state
}

/** 「回到当前进度」悬浮按钮：用户回看台本后一键恢复跟随。调用处需位于 BoxScope。 */
@Composable
internal fun FollowResumeButton(visible: Boolean, modifier: Modifier = Modifier, onResume: () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = popIn(),
        exit = popOut(),
        modifier = modifier,
    ) {
        FilledTonalIconButton(onClick = onResume, modifier = Modifier.padding(Spacing.gap14)) {
            Icon(Icons.Default.Sync, "回到当前进度")
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun TimedScript(
    lines: List<TimedLine>,
    positionMs: Long,
    autoScroll: Boolean,
    fontScale: Float,
    onSeek: (Long) -> Unit,
    onLongPressLine: (Int) -> Unit,
    bookmarkedLines: Set<Int>,
    onToggleLineBookmark: (Int) -> Unit,
    lineHeightScale: Float = 1f,
    fontFamily: FontFamily = FontFamily.SansSerif,
    themeColors: ScriptThemeColors = ScriptThemeColors(Color.Transparent, null, null),
    readingKey: String? = null,
    savedReading: ReadingPosition? = null,
    onSaveReading: (ReadingPosition) -> Unit = {},
    allowLineActions: Boolean = true,
) {
    val lineFingerprint = remember(lines) { ReadingState.fingerprintTimed(lines) }
    // 只在进入这个台本时取一次「上次位置」：之后播放 tick / 自动保存会不断传新的 savedReading，
    // 若跟着重算 restored，会把恢复逻辑和自动跟随反复重启（PlainScript 尤其明显）。
    val initialSaved = remember(readingKey) { savedReading }
    val restored = remember(lines, initialSaved) {
        ReadingState.validTimed(initialSaved, lines.size, lineFingerprint)
    }
    // 二分查找当前句：台本可能几百行，逐行扫描每次重组都全量比对不值得
    val index = remember(lines) { TimedIndex(lines) }.indexOf(positionMs)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = restored?.lineIndex ?: 0,
        initialFirstVisibleItemScrollOffset = restored?.lineOffset ?: 0,
    )
    // 恢复的是「离开时读到的位置」而不是当前播放句时，先暂停自动跟随（显示回到当前进度按钮），
    // 否则一进来就被 LaunchedEffect 拉回当前句，恢复阅读位置等于没恢复。
    val follow = rememberFollowState(
        listState.interactionSource,
        initialPaused = restored != null && restored.lineIndex != index,
    )
    LaunchedEffect(index, autoScroll, follow.paused) {
        if (autoScroll && !follow.paused && index < lines.size) listState.animateScrollToItem(index)
    }
    DisposableEffect(listState, readingKey, lineFingerprint) {
        onDispose {
            if (readingKey != null && lines.isNotEmpty()) {
                onSaveReading(
                    ReadingPosition(
                        key = readingKey,
                        fingerprint = lineFingerprint,
                        lineCount = lines.size,
                        lineIndex = listState.firstVisibleItemIndex.coerceIn(0, lines.size - 1),
                        lineOffset = listState.firstVisibleItemScrollOffset.coerceAtLeast(0),
                        manual = follow.paused,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }
    LaunchedEffect(listState, readingKey, lineFingerprint) {
        if (readingKey == null || lines.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            Triple(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                follow.paused,
            )
        }
            .distinctUntilChanged()
            .collectLatest { (idx, off, paused) ->
                delay(450)
                onSaveReading(
                    ReadingPosition(
                        key = readingKey,
                        fingerprint = lineFingerprint,
                        lineCount = lines.size,
                        lineIndex = idx.coerceIn(0, lines.size - 1),
                        lineOffset = off.coerceAtLeast(0),
                        manual = paused,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            }
    }
    val activeColor = themeColors.active ?: MaterialTheme.colorScheme.primary
    val idleColor = themeColors.text ?: MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier
            .fillMaxSize()
            .background(themeColors.background),
    ) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            // key 用「起始时间戳 + 原行号」：换台本会重排，纯 index 会让高亮跳到别的行；
            // 时间戳可能重复（同一声内的两行），所以补上行号保证唯一
            itemsIndexed(lines, key = { i, line -> "${line.startMs}#$i" }) { i, line ->
                val active = i == index
                val marked = i in bookmarkedLines
                // 高亮不再「啪」地换颜色/字号：逐句跟随时每 400ms 换一行，
                // 硬切看着像整段在闪；插值之后视线是顺着走的
                val lineColor by androidx.compose.animation.animateColorAsState(
                    targetValue = if (active) activeColor else idleColor,
                    animationSpec = Motion.standard(Motion.MEDIUM),
                    label = "lineColor",
                )
                val lineFont by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (active) 18f else 16f,
                    animationSpec = Motion.standard(Motion.MEDIUM),
                    label = "lineFont",
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.itemGap),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        line.text,
                        fontSize = (lineFont * fontScale).sp,
                        lineHeight = (26 * fontScale * lineHeightScale).sp,
                        // 字体跟随阅读器设置（默认无衬线；可切衬线/等宽）
                        fontFamily = fontFamily,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = lineColor,
                        modifier = Modifier
                            .weight(1f)
                            // 点按跳转、长按校准这一句——两个手势分工明确，不互相抢
                            .combinedClickable(
                                onClick = { onSeek(line.startMs) },
                                onLongClick = if (allowLineActions) {
                                    { onLongPressLine(i) }
                                } else {
                                    null
                                },
                            ),
                    )
                    // 书签位：标过的行常亮；没标过的只给当前句一个淡色入口，
                    // 否则每一行都挂个图标，台本会变得很吵。远端字幕没有本地书签，不占位
                    if (allowLineActions) {
                        if (marked || active) {
                            Box(
                                Modifier
                                    .size(PlayerDim.box28)
                                    .clip(asmrShape(Radius.xs))
                                    .clickable { onToggleLineBookmark(i) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (marked) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                                    if (marked) "取消这一句的书签" else "给这一句加书签",
                                    Modifier.size(IconSize.xs),
                                    tint = if (marked) activeColor else idleColor.copy(alpha = 0.35f),
                                )
                            }
                        } else {
                            // 占位，保持行高与有无书签时一致，避免整段台本随滚动轻微跳动
                            Spacer(Modifier.size(PlayerDim.gap28))
                        }
                    }
                }
            }
        }
        FollowResumeButton(
            visible = follow.paused,
            modifier = Modifier.align(Alignment.BottomEnd),
        ) { follow.paused = false }
    }
}

@Composable
internal fun PlainScript(
    text: String,
    positionMs: Long,
    durationMs: Long,
    autoScroll: Boolean,
    speed: Float,
    fontScale: Float,
    lineHeightScale: Float = 1f,
    fontFamily: FontFamily = FontFamily.SansSerif,
    themeColors: ScriptThemeColors = ScriptThemeColors(Color.Transparent, null, null),
    readingKey: String? = null,
    savedReading: ReadingPosition? = null,
    onSaveReading: (ReadingPosition) -> Unit = {},
) {
    val textFingerprint = remember(text) { ReadingState.fingerprintPlain(text) }
    // 与 TimedScript 同理：冻结进入时的位置，避免后续保存回写触发重复 scrollTo
    val initialSaved = remember(readingKey) { savedReading }
    val restored = remember(text, initialSaved) { ReadingState.validPlain(initialSaved, textFingerprint) }
    val scrollState = rememberScrollState()
    val follow = rememberFollowState(
        scrollState.interactionSource,
        initialPaused = restored != null && restored.ratio > 0.02f,
    )
    LaunchedEffect(text, restored) {
        if (restored == null) return@LaunchedEffect
        val max = snapshotFlow { scrollState.maxValue }.filter { it > 0 }.first()
        scrollState.scrollTo((max * restored.ratio).toInt().coerceIn(0, max))
    }
    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    // 动画滚动代替瞬时跳转：跟随是连续平滑的，不再一格一格地「跳」。
    // 目标几乎没动（<2px）时不重启动画，避免每 400ms 一次的无谓动画重启
    LaunchedEffect(progress, autoScroll, speed, scrollState.maxValue, follow.paused) {
        if (autoScroll && !follow.paused && scrollState.maxValue > 0) {
            val target = (scrollState.maxValue * progress * speed).toInt().coerceIn(0, scrollState.maxValue)
            if (kotlin.math.abs(target - scrollState.value) >= 2) scrollState.animateScrollTo(target)
        }
    }
    DisposableEffect(scrollState, readingKey, textFingerprint) {
        onDispose {
            val max = scrollState.maxValue
            if (readingKey != null && max > 0) {
                onSaveReading(
                    ReadingPosition(
                        key = readingKey,
                        fingerprint = textFingerprint,
                        lineCount = text.length,
                        ratio = (scrollState.value.toFloat() / max).coerceIn(0f, 1f),
                        manual = follow.paused,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }
    LaunchedEffect(scrollState, readingKey, textFingerprint) {
        if (readingKey == null) return@LaunchedEffect
        snapshotFlow {
            val max = scrollState.maxValue
            val ratio = if (max > 0) scrollState.value.toFloat() / max else -1f
            ratio to follow.paused
        }
            .distinctUntilChanged()
            .collectLatest { (ratio, paused) ->
                delay(450)
                if (ratio >= 0f) {
                    onSaveReading(
                        ReadingPosition(
                            key = readingKey,
                            fingerprint = textFingerprint,
                            lineCount = text.length,
                            ratio = ratio.coerceIn(0f, 1f),
                            manual = paused,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(themeColors.background),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        ) {
            Text(
                text,
                fontSize = (15 * fontScale).sp,
                lineHeight = (26 * fontScale * lineHeightScale).sp,
                fontFamily = fontFamily,
                color = themeColors.text ?: MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(Spacing.xl))
        }
        FollowResumeButton(
            visible = follow.paused,
            modifier = Modifier.align(Alignment.BottomEnd),
        ) { follow.paused = false }
    }
}

