@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kiite.player.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kiite.player.domain.ScriptUi
import com.kiite.player.core.ReadingPosition
import com.kiite.player.core.TimeFormat
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SecondaryAction
import com.kiite.player.ui.theme.ControlSize
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Motion
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.TouchTarget
import java.io.File
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private object PlayerV2Dim {
    val coverMax = 280.dp
    val playButton = 76.dp
    val playGlyph = 34.dp
    val scriptDot = 8.dp
    val disc = 24.dp
    val thumb = 14.dp
    val trackHeight = 4.dp
    val coverFolded = 56.dp
    val imageCardHeight = 190.dp
    val scriptImageCard = 216.dp
    val galleryThumb = 88.dp
    val detailCover = 168.dp
    val topBar = 48.dp
    val sectionGap = 18.dp
}

/**
 * WP-9 播放主界面（原型 v2）：顶栏 / 封面与光晕 / 标题收藏 / 台本三行预览 /
 * 渐变进度条 / 白色大圆播放键 / 底部四图标。折叠半屏是精简版（封面 + 标题 + 进度 + 走带）。
 */
@Composable
internal fun PlayerMainV2(
    title: String,
    contextLabel: String,
    metaLine: String,
    cover: String?,
    coverTint: Color?,
    favorite: Boolean,
    onToggleFavorite: (() -> Unit)?,
    script: ScriptUi,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    playMode: String,
    onCyclePlayMode: () -> Unit,
    bookmarkCount: Int,
    onOpenBookmarks: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenScript: () -> Unit,
    onPickScript: () -> Unit,
    onOpenWorkDetail: () -> Unit,
    onCollapse: () -> Unit,
    folded: Boolean = false,
    showCollapseButton: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = coverTint ?: scheme.primary
    val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { (Spacing.xxl * 2).toPx() }
    val collapseNow by rememberUpdatedState(onCollapse)
    val scope = rememberCoroutineScope()
    var collapseDrag by remember { mutableFloatStateOf(0f) }
    val contentScroll = rememberScrollState()

    Column(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        accent.copy(alpha = 0.16f),
                        scheme.background,
                        scheme.background,
                    ),
                ),
            )
            // 下滑跟手：内容随手指下移并轻微变淡，松手按阈值收起或弹簧回弹
            .graphicsLayer {
                translationY = collapseDrag
                alpha = 1f - (collapseDrag / 1400f).coerceIn(0f, 0.18f)
            }
            // Initial 阶段拦截：内容区可滚动，若等子项先处理竖直手势，下滑收起永远不会触发
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var acc = 0f
                    var active = false
                    var decided = false
                    var aborted = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (!decided && (kotlin.math.abs(dx) > 12f || kotlin.math.abs(dy) > 12f)) {
                            decided = true
                            active = dy > 0f &&
                                kotlin.math.abs(dy) > kotlin.math.abs(dx) &&
                                !contentScroll.canScrollBackward
                            aborted = !active
                        }
                        if (aborted) break
                        if (active) {
                            acc = dy
                            collapseDrag = (dy * 0.55f).coerceAtMost(collapseThresholdPx * 2.4f)
                            change.consume()
                        }
                    }
                    if (active) {
                        if (acc > collapseThresholdPx) {
                            collapseNow()
                        } else {
                            scope.launch {
                                val a = androidx.compose.animation.core.Animatable(collapseDrag)
                                a.animateTo(0f, Motion.settle()) { collapseDrag = value }
                            }
                        }
                    }
                }
            },
    ) {
        if (folded) {
            FoldedMainV2(
                title = title,
                contextLabel = contextLabel,
                cover = cover,
                coverTint = coverTint,
                favorite = favorite,
                onToggleFavorite = onToggleFavorite,
                isPlaying = isPlaying,
                fraction = fraction,
                positionMs = positionMs,
                durationMs = durationMs,
                onSeek = onSeek,
                onToggle = onToggle,
                onPrev = onPrev,
                onNext = onNext,
                onCollapse = onCollapse,
                onOpenWorkDetail = onOpenWorkDetail,
            )
            return@Column
        }

        // 顶栏：左侧向下收起，中间上下文标签，右侧更多；透明底
        Row(
            Modifier.fillMaxWidth().height(PlayerV2Dim.topBar).padding(horizontal = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showCollapseButton) {
                IconButton(onClick = onCollapse) {
                    Icon(Icons.Default.KeyboardArrowDown, "收起播放页", tint = scheme.onSurface)
                }
            } else {
                Spacer(Modifier.width(TouchTarget.min))
            }
            Text(
                contextLabel,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onOpenMore) {
                Icon(Icons.Default.MoreHoriz, "更多", tint = scheme.onSurface)
            }
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // 小屏 / 大字体 / 两行标题时缩小封面并允许滚动，避免台本预览被下方进度区裁掉
            val coverSize = minOf(
                maxWidth - Spacing.xxl * 2,
                PlayerV2Dim.coverMax,
                (maxHeight * 0.42f).coerceAtLeast(PlayerV2Dim.coverFolded * 2),
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(contentScroll)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    // 封面主色环境光晕
                    Box(
                        Modifier
                            .size(coverSize + Spacing.xxl * 2)
                            .background(
                                Brush.radialGradient(
                                    listOf(accent.copy(alpha = 0.32f), Color.Transparent),
                                ),
                            ),
                    )
                    CoverBox(
                        cover = cover,
                        size = coverSize,
                        corner = Radius.xxl,
                        playing = isPlaying,
                        shared = false,
                    )
                }
                Spacer(Modifier.height(Spacing.lg))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (onToggleFavorite != null) {
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                if (favorite) "取消收藏" else "收藏",
                                tint = if (favorite) accent else scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(
                    metaLine,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenWorkDetail),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(Spacing.md))
                ScriptPreviewV2(
                    script = script,
                    positionMs = positionMs,
                    accent = accent,
                    onOpenScript = onOpenScript,
                    onPickScript = onPickScript,
                )
            }
        }

        // 进度区
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
            PlayerV2ProgressBar(
                fraction = fraction,
                accent = accent,
                onSeekFraction = { f -> onSeek((f.coerceIn(0f, 1f) * durationMs).toLong()) },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(
                    TimeFormat.clock(positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    TimeFormat.clock(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        // 传输控制：上一首 / 白色大圆播放暂停 / 下一首
        Row(
            Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrev, modifier = Modifier.size(TouchTarget.min)) {
                Icon(Icons.Default.SkipPrevious, "上一首", tint = scheme.onSurface)
            }
            Spacer(Modifier.width(Spacing.xl))
            Box(
                Modifier
                    .size(PlayerV2Dim.playButton)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (isPlaying) "暂停" else "播放",
                    Modifier.size(PlayerV2Dim.playGlyph),
                    tint = Color.Black,
                )
            }
            Spacer(Modifier.width(Spacing.xl))
            IconButton(onClick = onNext, modifier = Modifier.size(TouchTarget.min)) {
                Icon(Icons.Default.SkipNext, "下一首", tint = scheme.onSurface)
            }
        }

        // 底部四图标：循环模式 / 书签 / 播放列表 / 睡眠定时
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val modeIcon = when (playMode) {
                "loop" -> Icons.Default.Repeat
                "shuffle" -> Icons.Default.Shuffle
                else -> Icons.Default.PlaylistPlay
            }
            val modeLabel = when (playMode) {
                "loop" -> "列表循环"
                "shuffle" -> "随机播放"
                else -> "顺序播放"
            }
            IconButton(onClick = onCyclePlayMode) {
                Icon(modeIcon, "播放模式：" + modeLabel, tint = scheme.onSurfaceVariant)
            }
            IconButton(onClick = onOpenBookmarks) {
                Icon(
                    if (bookmarkCount > 0) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    "书签（" + bookmarkCount + "）",
                    tint = if (bookmarkCount > 0) accent else scheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onOpenPlaylist) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, "播放列表", tint = scheme.onSurfaceVariant)
            }
            IconButton(onClick = onOpenSleep) {
                Icon(Icons.Default.Bedtime, "睡眠定时", tint = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(Spacing.sm))
    }
}

@Composable
private fun FoldedMainV2(
    title: String,
    contextLabel: String,
    cover: String?,
    coverTint: Color?,
    favorite: Boolean,
    onToggleFavorite: (() -> Unit)?,
    isPlaying: Boolean,
    fraction: Float,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onCollapse: () -> Unit,
    onOpenWorkDetail: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = coverTint ?: scheme.primary
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverBox(cover, PlayerV2Dim.coverFolded, Radius.lg, playing = isPlaying, shared = true)
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f).clickable(onClick = onOpenWorkDetail)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(contextLabel, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onToggleFavorite != null) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        if (favorite) "取消收藏" else "收藏",
                        tint = if (favorite) accent else scheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onCollapse) {
                Icon(Icons.Default.KeyboardArrowDown, "收起播放页", tint = scheme.onSurface)
            }
        }
        PlayerV2ProgressBar(
            fraction = fraction,
            accent = accent,
            onSeekFraction = { f -> onSeek((f.coerceIn(0f, 1f) * durationMs).toLong()) },
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(TimeFormat.clock(positionMs), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onPrev, modifier = Modifier.size(TouchTarget.min)) {
                Icon(Icons.Default.SkipPrevious, "上一首")
            }
            Box(
                Modifier.size(TouchTarget.min + Spacing.sm).clip(CircleShape).background(Color.White).clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (isPlaying) "暂停" else "播放", tint = Color.Black)
            }
            IconButton(onClick = onNext, modifier = Modifier.size(TouchTarget.min)) {
                Icon(Icons.Default.SkipNext, "下一首")
            }
            Spacer(Modifier.weight(1f))
            Text(TimeFormat.clock(durationMs), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ScriptPreviewV2(
    script: ScriptUi,
    positionMs: Long,
    accent: Color,
    onOpenScript: () -> Unit,
    onPickScript: () -> Unit,
    allowPick: Boolean = true,
    onCardBounds: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    /** 无台本时额外显示的 AI 入口（全屏播放页传入；V2 原型调用不传时保持原样）。 */
    noScriptAiActions: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val parsed = script.parsed
    val hasScript = parsed != null && !parsed.isEmpty
    Column(
        Modifier
            .fillMaxWidth()
            // 上报卡片在窗口里的矩形：台本全文页从这格连续放大出来
            .onGloballyPositioned { onCardBounds(it.boundsInRoot()) }
            .clip(asmrShape(Radius.xl))
            .background(asmrRowColor())
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 状态行：圆点 + 匹配状态；未匹配时右侧给选择台本入口
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(PlayerV2Dim.scriptDot)
                    .clip(CircleShape)
                    .background(if (hasScript) accent else scheme.onSurfaceVariant.copy(alpha = 0.55f)),
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                when {
                    script.loading -> "台本加载中…"
                    hasScript -> "已匹配台本"
                    else -> script.error?.takeIf { it.isNotBlank() } ?: "未匹配台本"
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!hasScript && !script.loading && allowPick) {
                IconButton(onClick = onPickScript) {
                    Icon(
                        Icons.Default.Description,
                        "选择或匹配台本",
                        Modifier.size(IconSize.sm),
                        tint = accent,
                    )
                }
            }
        }
        when {
            hasScript && parsed!!.timedLines.isNotEmpty() -> {
                val lines = parsed.timedLines
                val idx = lines.indexOfLast { it.startMs <= positionMs }.let { if (it < 0) 0 else it }
                // 大封面与下方控制区之间：显示 3~4 行较小的台本上下文，当前句高亮
                val context = buildList {
                    lines.getOrNull(idx - 1)?.let { add(it.text to false) }
                    lines.getOrNull(idx)?.let { add(it.text to true) }
                    lines.getOrNull(idx + 1)?.let { add(it.text to false) }
                    lines.getOrNull(idx + 2)?.let { add(it.text to false) }
                }.take(4)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClickLabel = "展开台本全文", onClick = onOpenScript)
                        .padding(vertical = Spacing.xs),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = Spacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        context.forEach { (line, active) ->
                            Text(
                                line,
                                modifier = Modifier.fillMaxWidth(),
                                // 当前句放大一号 + 主色加粗，前后句退成正文次级色
                                style = if (active) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) accent else scheme.onSurfaceVariant.copy(alpha = 0.76f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        Icons.Default.OpenInFull,
                        "展开台本全文",
                        Modifier.align(Alignment.CenterEnd).size(IconSize.sm),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
            hasScript -> {
                val plainLines = parsed!!.plainText.lineSequence().filter { it.isNotBlank() }.take(4).toList()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClickLabel = "展开台本全文", onClick = onOpenScript)
                        .padding(vertical = Spacing.xs),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = Spacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        plainLines.forEachIndexed { i, line ->
                            Text(
                                line,
                                modifier = Modifier.fillMaxWidth(),
                                style = if (i == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                                fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (i == 0) accent else scheme.onSurfaceVariant.copy(alpha = 0.76f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        Icons.Default.OpenInFull,
                        "展开台本全文",
                        Modifier.align(Alignment.CenterEnd).size(IconSize.sm),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
            !script.loading -> {
                Text(
                    script.error ?: if (allowPick) "点此识别台本，或点右侧选择已有台本" else "暂无台本",
                    modifier = Modifier.fillMaxWidth().clickable(enabled = allowPick, role = Role.Button, onClick = onOpenScript).padding(vertical = Spacing.sm),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                )
                noScriptAiActions?.invoke()
            }
        }
    }
}

@Composable
private fun PlayerV2ProgressBar(
    fraction: Float,
    accent: Color,
    onSeekFraction: (Float) -> Unit,
    height: androidx.compose.ui.unit.Dp = TouchTarget.min,
) {
    val scheme = MaterialTheme.colorScheme
    var widthPx by remember { mutableIntStateOf(1) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    val latestSeek by rememberUpdatedState(onSeekFraction)
    val shown = (scrub ?: fraction).coerceIn(0f, 1f)
    fun fractionAt(x: Float): Float = (x / widthPx.coerceAtLeast(1)).coerceIn(0f, 1f)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(height)
            .onSizeChanged { widthPx = it.width }
            .pointerInput(Unit) {
                detectTapGestures { offset -> latestSeek(fractionAt(offset.x)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> scrub = fractionAt(offset.x) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        scrub = fractionAt(change.position.x)
                    },
                    onDragEnd = {
                        scrub?.let { latestSeek(it) }
                        scrub = null
                    },
                    onDragCancel = { scrub = null },
                )
            },
    ) {
        val midY = size.height / 2f
        val trackH = PlayerV2Dim.trackHeight.toPx()
        val y = midY - trackH / 2f
        drawRoundRect(
            color = scheme.onSurfaceVariant.copy(alpha = 0.28f),
            topLeft = Offset(0f, y),
            size = Size(size.width, trackH),
        )
        val progressW = size.width * shown
        if (progressW > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(accent, scheme.primary)),
                topLeft = Offset(0f, y),
                size = Size(progressW, trackH),
            )
        }
        val r = PlayerV2Dim.thumb.toPx() / 2f
        drawCircle(
            color = Color.White,
            radius = r,
            center = Offset(progressW.coerceIn(r, (size.width - r).coerceAtLeast(r)), midY),
        )
    }
}

/**
 * WP-9 台本全文：顶部台本图卡 + 直接复用播放页的 ScriptPanel，
 * 保留长按校准、逐句书签、阅读位置记忆、字号 / 行距 / 字体 / 主题与自动跟随。
 */
@Composable
internal fun PlayerScriptFullV2(
    title: String,
    subtitle: String,
    script: ScriptUi,
    positionMs: Long,
    durationMs: Long,
    autoScroll: Boolean,
    scrollSpeed: Float,
    fontScale: Float,
    lineHeightScale: Float,
    fontFamily: String,
    scriptTheme: String,
    images: List<String>,
    imageIndex: Int,
    onImageIndexChange: (Int) -> Unit,
    onOpenImage: (Int) -> Unit,
    onSeek: (Long) -> Unit,
    onLongPressLine: (Int) -> Unit,
    bookmarkedLines: Set<Int>,
    onToggleBookmark: (Int) -> Unit,
    allowLineActions: Boolean,
    readingKey: String?,
    savedReading: ReadingPosition?,
    onSaveReading: (ReadingPosition) -> Unit,
    onCycleFontScale: () -> Unit,
    onOpenInfo: () -> Unit,
    onPickScript: () -> Unit,
    onClose: () -> Unit,
    accent: Color? = null,
    isPlaying: Boolean = false,
    onToggle: () -> Unit = {},
    onPrev: () -> Unit = {},
    onNext: () -> Unit = {},
    onOpenPlaylist: () -> Unit = {},
    /** 无台本空态的 AI 入口（全屏台本页）：传了就用它替换仅「选择台本」的按钮。 */
    noScriptAiActions: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** 顶栏的拖拽修饰（从台本全文页下滑缩回预览卡）。 */
    headerDragModifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    BackHandler { onClose() }
    Column(modifier.fillMaxSize().background(scheme.background).statusBarsPadding().navigationBarsPadding()) {
        // 顶栏：收起 / 标题 + 副标题 / 信息 + 字号
        Row(
            Modifier
                .fillMaxWidth()
                .height(PlayerV2Dim.topBar)
                .padding(horizontal = Spacing.xs)
                .then(headerDragModifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.KeyboardArrowDown, "收起台本全文", tint = scheme.onSurface)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("台本全文", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onOpenInfo) {
                Icon(Icons.Default.Info, "作品信息", tint = scheme.onSurfaceVariant)
            }
            IconButton(
                onClick = onCycleFontScale,
                modifier = Modifier.semantics { contentDescription = "切换台本字号" },
            ) {
                Text(
                    "A",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
            }
        }
        if (images.isNotEmpty()) {
            val idx = imageIndex.coerceIn(0, images.size - 1)
            val pagerState = rememberPagerState(initialPage = idx, pageCount = { images.size })
            LaunchedEffect(imageIndex) {
                if (pagerState.currentPage != imageIndex) pagerState.animateScrollToPage(imageIndex)
            }
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.currentPage }.collect { page ->
                    if (page != imageIndex) onImageIndexChange(page)
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(PlayerV2Dim.scriptImageCard)
                        .clip(asmrShape(Radius.xl))
                        .background(scheme.surfaceVariant),
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        AsyncImage(
                            model = imageModel(images[page]),
                            contentDescription = "台本图，左右滑动切换，点击放大",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().clickable { onOpenImage(page) },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onImageIndexChange((idx - 1 + images.size) % images.size) }) {
                        Icon(Icons.Default.KeyboardArrowLeft, "上一张台本图", tint = scheme.onSurface)
                    }
                    Text(
                        "台本图 " + (idx + 1) + " / " + images.size,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    IconButton(onClick = { onImageIndexChange((idx + 1) % images.size) }) {
                        Icon(Icons.Default.KeyboardArrowRight, "下一张台本图", tint = scheme.onSurface)
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val parsed = script.parsed
            when {
                parsed != null && !parsed.isEmpty -> ScriptPanel(
                    parsed = parsed,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    autoScroll = autoScroll,
                    speed = scrollSpeed,
                    fontScale = fontScale,
                    onSeek = onSeek,
                    onLongPressLine = onLongPressLine,
                    bookmarkedLines = bookmarkedLines,
                    onToggleLineBookmark = onToggleBookmark,
                    allowLineActions = allowLineActions,
                    lineHeightScale = lineHeightScale,
                    fontFamily = when (fontFamily) {
                        "serif" -> FontFamily.Serif
                        "mono" -> FontFamily.Monospace
                        else -> FontFamily.SansSerif
                    },
                    // 台本全屏页跟随当前应用主题，避免浅色界面里出现黑色台本区
                    theme = ScriptReadTheme.FOLLOW,
                    readingKey = readingKey,
                    savedReading = savedReading,
                    onSaveReading = onSaveReading,
                )
                script.loading -> Text(
                    "台本加载中…",
                    modifier = Modifier.fillMaxSize().padding(Spacing.xl),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                else -> Column(
                    Modifier.fillMaxSize().padding(Spacing.xl),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        script.error ?: "未匹配台本",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (allowLineActions) {
                        Spacer(Modifier.height(Spacing.md))
                        if (noScriptAiActions != null) {
                            noScriptAiActions()
                        } else {
                            PrimaryAction(
                                text = "选择台本",
                                onClick = onPickScript,
                                icon = Icons.Default.Description,
                            )
                        }
                    }
                }
            }
        }
        ScriptFloatPlayBar(
            title = title,
            positionMs = positionMs,
            durationMs = durationMs,
            isPlaying = isPlaying,
            accent = accent ?: scheme.primary,
            onSeekFraction = { f -> onSeek((f.coerceIn(0f, 1f) * durationMs).toLong()) },
            onToggle = onToggle,
            onPrev = onPrev,
            onNext = onNext,
            onOpenPlaylist = onOpenPlaylist,
            onCollapse = onClose,
        )
    }
}

/** 台本全文页底部悬浮播放栏：标题 / 时间 / 进度 / 上一首·播放·下一首·播放列表。 */
@Composable
private fun ScriptFloatPlayBar(
    title: String,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    accent: Color,
    onSeekFraction: (Float) -> Unit,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
            .clip(asmrShape(Radius.xxl))
            .background(scheme.surfaceVariant.copy(alpha = 0.78f))
            .padding(horizontal = Spacing.md, vertical = Spacing.xxs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(PlayerV2Dim.disc)
                    .clip(CircleShape)
                    .background(scheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.LibraryMusic,
                    null,
                    Modifier.size(IconSize.sm),
                    tint = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    TimeFormat.clock(positionMs) + " / " + TimeFormat.clock(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Box(
                Modifier
                    .size(ControlSize.bar)
                    .clip(CircleShape)
                    .clickable(onClick = onCollapse),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.KeyboardArrowUp,
                    "收起台本全文",
                    Modifier.size(IconSize.sm),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
        PlayerV2ProgressBar(
            fraction = fraction,
            accent = accent,
            onSeekFraction = onSeekFraction,
            height = Spacing.xl,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(ControlSize.bar).clip(CircleShape).clickable(onClick = onPrev),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.SkipPrevious, "上一首", Modifier.size(IconSize.sm), tint = scheme.onSurface)
            }
            Box(
                Modifier.size(ControlSize.bar).clip(CircleShape).clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (isPlaying) "暂停" else "播放",
                    Modifier.size(IconSize.md),
                    tint = scheme.onSurface,
                )
            }
            Box(
                Modifier.size(ControlSize.bar).clip(CircleShape).clickable(onClick = onNext),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.SkipNext, "下一首", Modifier.size(IconSize.sm), tint = scheme.onSurface)
            }
            Box(
                Modifier.size(ControlSize.bar).clip(CircleShape).clickable(onClick = onOpenPlaylist),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, "播放列表", Modifier.size(IconSize.sm), tint = scheme.onSurface)
            }
        }
    }
}

/**
 * WP-9 作品详情页：封面 / 标题 / 操作按钮 / 台本信息 / 图集 / 简介。
 * 只展示真实数据；无简介时隐藏简介卡，无图集时隐藏图集网格。
 */
@Composable
internal fun PlayerWorkDetailV2(
    title: String,
    subtitle: String,
    metaLine: String,
    cover: String?,
    script: ScriptUi,
    images: List<String>,
    synopsis: String?,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onOpenScript: () -> Unit,
    onOpenImage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    BackHandler { onBack() }
    Column(modifier.fillMaxSize().background(scheme.background).statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(PlayerV2Dim.topBar).padding(horizontal = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回播放页", tint = scheme.onSurface)
            }
            Text(
                "作品详情",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            IconButton(onClick = {
                val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, title + "\n" + metaLine)
                }
                runCatching { ctx.startActivity(android.content.Intent.createChooser(share, "分享作品")) }
            }) {
                Icon(Icons.Default.Share, "分享作品", tint = scheme.onSurface)
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(Spacing.sm))
            CoverBox(cover, PlayerV2Dim.detailCover, Radius.xxl, playing = false, shared = false)
            Spacer(Modifier.height(Spacing.md))
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            if (metaLine.isNotBlank()) {
                Text(metaLine, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(Spacing.md))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PrimaryAction(text = "播放全部", onClick = onPlayAll, icon = Icons.Default.PlayArrow, modifier = Modifier.weight(1f))
                SecondaryAction(text = "查看台本", onClick = onOpenScript, icon = Icons.Default.Bookmark, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(Spacing.md))

            val parsed = script.parsed
            val lineCount = when {
                parsed == null -> 0
                parsed.timedLines.isNotEmpty() -> parsed.timedLines.size
                else -> parsed.plainText.lineSequence().count { it.isNotBlank() }
            }
            val status = when {
                script.loading -> "加载中…"
                parsed != null && !parsed.isEmpty -> "已匹配"
                script.error != null -> "加载失败"
                else -> "未匹配"
            }
            val source = when {
                script.fromEmbedded -> "内嵌台本"
                script.attachment != null -> script.attachment!!.scriptName.ifBlank { "本地导入" }
                script.error != null -> "在线字幕"
                else -> "—"
            }
            val updated = script.attachment?.scriptPath?.let { path ->
                runCatching {
                    val f = File(path)
                    if (f.exists()) SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(f.lastModified())) else "—"
                }.getOrDefault("—")
            } ?: "—"
            SectionCard("台本信息") {
                PlayerV2InfoRow("匹配状态", status)
                PlayerV2InfoRow("台本行数", lineCount.toString() + " 行")
                PlayerV2InfoRow("配图张数", images.size.toString() + " 张")
                PlayerV2InfoRow("来源", source)
                PlayerV2InfoRow("更新时间", updated)
            }
            if (images.isNotEmpty()) {
                SectionCard("图集") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        images.forEachIndexed { i, path ->
                            AsyncImage(
                                model = imageModel(path),
                                contentDescription = "图集第 " + (i + 1) + " 张，点击放大",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(PlayerV2Dim.galleryThumb)
                                    .clip(asmrShape(Radius.md))
                                    .clickable { onOpenImage(i) },
                            )
                        }
                    }
                }
            }
            if (!synopsis.isNullOrBlank()) {
                SectionCard("简介") {
                    Text(synopsis, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(Spacing.xxl))
        }
    }
}

@Composable
private fun PlayerV2InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            modifier = Modifier.width(PlayerV2Dim.galleryThumb),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
