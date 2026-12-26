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
 * 「更多」的分组操作面板（底部抽屉）。
 *
 * 以前是一个贴着「⋯」弹出的下拉菜单：分组全靠几行小标签，条目一多就顶到屏幕外，
 * 单手也够不到上面的项。现在统一成底部抽屉，按 播放 / 倍数 / 台本 / 显示 分组，
 * 内容可滚 —— 和「排序 / 筛选」那些弹层是同一套交互语言。
 */
@Composable
internal fun PlayerMoreSheet(
    onDismiss: () -> Unit,
    /** 滚到哪儿由播放页持有：抽屉关掉再打开仍停在原位，不重新滚回顶部。 */
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    com.kiite.player.ui.components.AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "更多",
        maxContentHeight = PlayerDim.box600,
    ) {
        Column(Modifier.verticalScroll(scrollState)) { content() }
        Spacer(Modifier.height(Spacing.lg))
    }
}

/**
 * 作品详细：上半是 DLsite 抓到的元信息（没有联网信息就退化成目录名），
 * 下半是这条音频自己的实情 —— 文件、格式、体积、时长、台本，免得为了看这些退回曲库。
 */
@Composable
internal fun WorkInfoSheet(
    dlsite: com.kiite.player.core.DlsiteWork?,
    project: ProjectEntry?,
    track: TrackEntry,
    remote: com.kiite.player.core.RemoteTrackDescriptor? = null,
    remoteSubtitleState: com.kiite.player.domain.RemoteSubtitleUi? = null,
    onDismiss: () -> Unit,
) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    com.kiite.player.ui.components.AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "作品详细",
        maxContentHeight = PlayerDim.box600,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
        ) {
            if (remote != null) {
                Text(
                    remote.title.ifBlank { track.baseName },
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(Spacing.xs))
                InfoLine(
                    "来源",
                    when (remote.source) {
                        com.kiite.player.core.CloudSource.ASMR_ONE -> "asmr.one 在线流"
                        com.kiite.player.core.CloudSource.DLSITE -> "DLsite Play 在线流"
                        com.kiite.player.core.CloudSource.LOCAL -> "在线流"
                    },
                )
                remote.workCode?.takeIf { it.isNotBlank() }?.let { InfoLine("编号", it) }
                InfoLine("作品", remote.workKey)
                remote.artist?.takeIf { it.isNotBlank() }?.let { InfoLine("歌手 / 社团", it) }
                InfoLine("曲目", track.name)
                remote.durationHintMs?.takeIf { it > 0 }?.let { InfoLine("时长", TimeFormat.clock(it)) }
                remote.fileName?.takeIf { it.isNotBlank() }?.let { InfoLine("文件", it) }
                val subtitleText = when {
                    remoteSubtitleState?.loading == true -> "加载中…"
                    !remoteSubtitleState?.error.isNullOrBlank() -> remoteSubtitleState?.error.orEmpty()
                    remoteSubtitleState?.parsed != null -> {
                        val parsed = remoteSubtitleState?.parsed
                        when {
                            parsed?.timedLines?.isNotEmpty() == true -> "在线字幕（" + parsed.timedLines.size + " 句时间轴）"
                            !parsed?.plainText.isNullOrBlank() -> "在线字幕（纯文本）"
                            else -> "在线字幕为空"
                        }
                    }
                    else -> "无在线字幕"
                }
                InfoLine("字幕", subtitleText)
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "在线曲目直接从云端串流播放，不写入本地曲库；修改台本、校准与写入标签仅适用于本地曲目，书签与播放历史同样支持云端曲目。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.lg))
                return@Column
            }
            Text(
                dlsite?.title ?: project?.name ?: track.folderName,
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(Spacing.xs))
            InfoLine("编号", dlsite?.originalCode ?: dlsite?.code ?: project?.code ?: "—")
            if (dlsite?.translationCode != null && dlsite.translationCode != dlsite.originalCode) {
                InfoLine("译文版本", dlsite.translationCode)
            }
            InfoLine("社团", dlsite?.circle ?: "—")
            InfoLine("发售", dlsite?.releaseDate ?: "—")
            if (!dlsite?.voiceActors.isNullOrEmpty()) {
                InfoLine("声优", dlsite.voiceActors.joinToString("、"))
            }
            if (!dlsite?.tags.isNullOrEmpty()) {
                InfoLine("标签", dlsite.tags.joinToString(" / "))
            }
            if (dlsite?.r18 == true) {
                InfoLine("分级", "成人向")
            }
            InfoLine(
                "DLsite",
                when {
                    dlsite == null -> "没有联网信息（只有本地文件）"
                    dlsite.owned -> "作品页标记为已购买"
                    else -> "作品页未标记已购"
                },
            )
            if (!dlsite?.synopsis.isNullOrBlank()) {
                Spacer(Modifier.height(Spacing.xs))
                Text("简介", style = MaterialTheme.typography.labelMedium)
                Text(
                    dlsite.synopsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(Spacing.sm))
            Text("本地文件", style = MaterialTheme.typography.labelMedium)
            InfoLine("文件", track.name)
            InfoLine("格式", track.formats.joinToString(" / "))
            InfoLine("大小", com.kiite.player.core.SizeFormat.text(track.sizeBytes))
            InfoLine("时长", track.durationMs?.takeIf { it > 0 }?.let { TimeFormat.clock(it) } ?: "—")
            InfoLine(
                "台本",
                when {
                    track.hasTimedScript -> "含时间轴（${track.scripts.size} 份）"
                    track.hasScript -> "${track.scripts.size} 份"
                    else -> "无"
                },
            )
            if (project != null) {
                InfoLine("目录", project.name)
                InfoLine(
                    "内容",
                    "${project.trackCount} 首 · ${project.chapters.size} 章 · ${project.scriptCount} 份台本",
                )
            }
            Text(
                track.path,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (dlsite?.productUrl != null) {
                TextButton(onClick = { uriHandler.openUri(dlsite.productUrl) }) { Text("在浏览器打开作品页") }
            }
            Spacer(Modifier.height(Spacing.lg))
        }
    }
}

/** 远端字幕状态胶囊：只展示在线字幕加载状态，不提供本地台本 / 校准入口。 */
@Composable
internal fun RemoteSubtitleStrip(
    ui: com.kiite.player.domain.RemoteSubtitleUi,
    loading: Boolean,
    error: String?,
) {
    val scheme = MaterialTheme.colorScheme
    val failed = !error.isNullOrBlank()
    val parsed = ui.parsed
    val text = when {
        failed -> "在线字幕加载失败"
        ui.loading || loading -> "在线字幕加载中…"
        parsed != null && (parsed.timedLines.isNotEmpty() || parsed.plainText.isNotBlank()) ->
            if (parsed.timedLines.isNotEmpty()) "在线字幕 · 已同步" else "在线字幕 · 纯文本"
        else -> "本曲无在线字幕"
    }
    val fg = if (failed) scheme.error else scheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(top = Spacing.xxs)) {
        Row(
            Modifier
                .clip(asmrShape(Radius.pill))
                .background(if (failed) scheme.error.copy(alpha = 0.12f) else scheme.surfaceVariant)
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (failed) Icons.Default.Warning else Icons.Default.Subtitles,
                null,
                Modifier.size(IconSize.xs),
                tint = fg,
            )
            Spacer(Modifier.width(Spacing.xs))
            Text(
                text,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
            )
        }
    }
}

/** 一行「标签 / 值」：标签定宽对齐，长值自己折行。 */
@Composable
internal fun InfoLine(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xxs),
    ) {
        Text(
            label,
            Modifier.width(PlayerDim.box48),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** 音效弹层：复用设置页那份 [com.kiite.player.ui.components.AudioFxControls]，只是排得紧一点。 */
@Composable
internal fun AudioFxSheet(
    fx: com.kiite.player.core.AudioFxSettings,
    onApply: (com.kiite.player.core.AudioFxSettings) -> Unit,
    say: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    com.kiite.player.ui.components.AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "音效",
        maxContentHeight = PlayerDim.box600,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
        ) {
            com.kiite.player.ui.components.AudioFxControls(
                fx = fx,
                onApply = onApply,
                say = say,
                compact = true,
            )
            Spacer(Modifier.height(Spacing.lg))
        }
    }
}

/** 定时停止弹层：从「更多 → 定时停止」与底部走带第 5 格共用同一组动作。 */
@Composable
internal fun SleepTimerSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val sleepState by vm.sleepState.collectAsStateWithLifecycle()
    val fadeMs = vm.sleepFadeMs
    var customOpen by remember { mutableStateOf(false) }
    val activeMinutes = if (
        sleepState.mode == com.kiite.player.playback.SleepStopMode.DURATION
    ) {
        (sleepState.totalMs / 60_000L).toInt()
    } else {
        null
    }
    com.kiite.player.ui.components.AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "定时停止",
        maxContentHeight = PlayerDim.box600,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            com.kiite.player.ui.components.SheetSectionLabel("按曲目边界停止")
            com.kiite.player.ui.components.SheetAction(
                label = "关闭定时",
                icon = Icons.Default.Close,
                enabled = sleepState.active,
                onClick = { vm.clearSleepTimer(); onDismiss() },
            )
            com.kiite.player.ui.components.SheetAction(
                label = "播完本章后停止",
                icon = if (sleepState.mode == com.kiite.player.playback.SleepStopMode.END_OF_TRACK) Icons.Default.Check else Icons.Default.MusicNote,
                onClick = { vm.setSleepStopAtTrackEnd(); onDismiss() },
            )
            com.kiite.player.ui.components.SheetAction(
                label = "播完本作品后停止",
                icon = if (sleepState.mode == com.kiite.player.playback.SleepStopMode.END_OF_WORK) Icons.Default.Check else Icons.Default.LibraryMusic,
                onClick = { vm.setSleepStopAtWorkEnd(); onDismiss() },
            )
            com.kiite.player.ui.components.SheetSectionLabel("倒计时停止")
            FlowRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                com.kiite.player.playback.SleepMath.MINUTE_OPTIONS.forEach { m ->
                    AsmrFilterChip(
                        selected = activeMinutes == m,
                        onClick = { vm.setSleepDuration(m * 60_000L); onDismiss() },
                        label = { Text("$m 分", style = MaterialTheme.typography.labelMedium) },
                    )
                }
                AsmrFilterChip(
                    selected = activeMinutes != null &&
                        activeMinutes !in com.kiite.player.playback.SleepMath.MINUTE_OPTIONS,
                    onClick = { customOpen = true },
                    label = {
                        Text(
                            if (activeMinutes != null &&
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
            com.kiite.player.ui.components.SheetSectionLabel("倒计时结束前的渐停")
            com.kiite.player.ui.components.SheetAction(
                label = com.kiite.player.playback.SleepMath.fadeLabel(fadeMs) + "（点按切换）",
                icon = Icons.Default.GraphicEq,
                onClick = {
                    val opts = com.kiite.player.playback.SleepMath.FADE_OPTIONS_MS
                    val i = opts.indexOf(fadeMs).let { if (it < 0) 0 else it }
                    vm.setSleepFade(opts[(i + 1) % opts.size])
                },
            )
        }
    }
    if (customOpen) {
        SleepCustomDialog(
            initialMinutes = activeMinutes ?: 0,
            onDismiss = { customOpen = false },
            onConfirm = { minutes ->
                vm.setSleepDuration(minutes * 60_000L)
                customOpen = false
                onDismiss()
            },
        )
    }
}

/** A-B 复读弹层：从「更多 → 高级与作品管理 → A-B 复读」进入，走带第 5 格让给睡眠定时。 */
@Composable
internal fun AbLoopSheet(
    vm: MainViewModel,
    abState: com.kiite.player.playback.AbState,
    onDismiss: () -> Unit,
) {
    com.kiite.player.ui.components.AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "A-B 复读",
        maxContentHeight = PlayerDim.box600,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            com.kiite.player.ui.components.SheetSectionLabel(
                com.kiite.player.playback.AbLoopMath.statusLabel(abState),
            )
            com.kiite.player.ui.components.SheetAction(
                label = "把 A 点设到当前位置",
                icon = Icons.Default.PlayArrow,
                onClick = { vm.abSetStart() },
            )
            abState.startMs?.let { start ->
                AbNudgeRow(
                    value = com.kiite.player.playback.AbLoopMath.formatClock(start),
                    onNudge = { vm.abNudgeStart(it) },
                )
            }
            com.kiite.player.ui.components.SheetAction(
                label = "把 B 点设到当前位置",
                icon = Icons.Default.PlayArrow,
                onClick = { vm.abSetEnd() },
            )
            abState.endMs?.let { end ->
                AbNudgeRow(
                    value = com.kiite.player.playback.AbLoopMath.formatClock(end),
                    onNudge = { vm.abNudgeEnd(it) },
                )
            }
            com.kiite.player.ui.components.SheetAction(
                label = if (abState.active) "暂停循环" else "启用循环",
                icon = if (abState.active) Icons.Default.Pause else Icons.Default.Repeat,
                enabled = abState.complete,
                onClick = { vm.abToggle() },
            )
            com.kiite.player.ui.components.SheetAction(
                label = "清除 A-B 区间",
                icon = Icons.Default.Close,
                enabled = abState.startMs != null,
                destructive = true,
                onClick = { vm.abClear(); onDismiss() },
            )
        }
    }
}

@Composable
internal fun MenuLabel(text: String) {    Text(
        text,
        Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.itemGap),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 「更多」抽屉里的一项：图标 + 短标签，同一份数据也给「⋯」下拉复用。 */
internal data class MoreItem(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val selected: Boolean = false,
    /** 点击后是否收起「更多」抽屉。打开子弹层（作品详细 / A-B 复读 / 音效…）的项设为 false，关掉子弹层就回到抽屉原位。 */
    val dismissOnClick: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * 「更多」抽屉的图标砖：默认每行 4 列，用 [Row] 切块而不是 FlowRow ——
 * FlowRow 在最后一行不满时会左对齐、宽度也参差，而这里要的是整齐的网格。
 */
@Composable
internal fun MoreIconGrid(
    groups: List<Pair<String, List<MoreItem>>>,
    onDone: () -> Unit,
    /** 某些分组后面要插整行控件（倍速滑杆），按分组名挂上去。 */
    inlineBlocks: Map<String, @Composable () -> Unit> = emptyMap(),
    /** 这些分组可以折叠成一行入口，点开才展示图标砖（低频 / 高风险操作收纳）。 */
    collapsibleTitles: Set<String> = emptySet(),
    /** 当前已展开的折叠分组：由调用方持有，关掉抽屉再打开仍保持展开。 */
    expandedTitles: Set<String> = emptySet(),
    onToggleCollapsible: (String) -> Unit = {},
    /** 个别分组要改每行格数（如常用区 5 项排成一行 5 列，不落单格）。 */
    columnsByTitle: Map<String, Int> = emptyMap(),
) {
    groups.forEach { (title, items) ->
        val columns = columnsByTitle[title] ?: 4
        if (title in collapsibleTitles) {
            val expanded = title in expandedTitles
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onToggleCollapsible(title) }
                    .padding(horizontal = Spacing.lg, vertical = Spacing.itemGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (expanded) "收起" else items.size.toString() + " 项",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(Spacing.xxs))
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    if (expanded) "收起" else "展开",
                    Modifier.size(IconSize.sm),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded) {
                MoreTiles(items = items, onDone = onDone, columns = columns)
                inlineBlocks[title]?.invoke()
            }
        } else {
            MenuLabel(title)
            MoreTiles(items = items, onDone = onDone, columns = columns)
            inlineBlocks[title]?.invoke()
        }
    }
}

/** 每行固定 [columns] 列的图标砖网格；不满一行时用空位补齐，保持列宽一致。 */
@Composable
internal fun MoreTiles(items: List<MoreItem>, onDone: () -> Unit, columns: Int = 4) {
    items.chunked(columns).forEach { row ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            row.forEach { item ->
                MoreTile(
                    item = item,
                    modifier = Modifier.weight(1f),
                ) {
                    if (item.dismissOnClick) onDone()
                    item.onClick()
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/**
 * 播放倍数：一行三个元素，左减右加、中间显示当前倍率。
 *
 * 以前是 7~9 块倍率砖平铺，占两行还看不出「现在是几倍」；这里收成一行，
 * 加减按 SPEED_STEPS 逐档走，到头就禁用按钮（不让它越界后静默无反应）。
 */
@Composable
internal fun SpeedStepper(speed: Float, onStep: (Int) -> Unit) {
    val steps = MainViewModel.SPEED_STEPS
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.FilledTonalIconButton(
            onClick = { onStep(-1) },
            enabled = speed > steps.first(),
        ) {
            Icon(Icons.Default.Remove, contentDescription = "减慢")
        }
        Text(
            text = TimeFormat.speed(speed),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        androidx.compose.material3.FilledTonalIconButton(
            onClick = { onStep(1) },
            enabled = speed < steps.last(),
        ) {
            Icon(Icons.Default.Add, contentDescription = "加快")
        }
    }
}

@Composable
internal fun MoreTile(item: MoreItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = asmrShape(Radius.sm)
    Column(
        modifier
            .padding(Spacing.xxs)
            .clip(shape)
            .then(
                if (item.selected) {
                    Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = AccentFill.selected))
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.sm, horizontal = Spacing.xxs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            item.icon,
            contentDescription = null,
            modifier = Modifier.size(IconSize.md),
            tint = if (item.selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.height(Spacing.xxs))
        Text(
            item.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (item.selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/**
 * A-B 微调行：显示当前秒数，右侧四个小按钮按 ±0.1s / ±1s 挪。
 * 用自绘 chip 而不是 TextButton：后者有 64dp 最小宽度，四个并排会把菜单撑爆。
 */
@Composable
internal fun AbNudgeRow(value: String, onNudge: (Long) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        AbNudgeChip("−1s") { onNudge(-1_000L) }
        AbNudgeChip("−0.1s") { onNudge(-100L) }
        AbNudgeChip("+0.1s") { onNudge(100L) }
        AbNudgeChip("+1s") { onNudge(1_000L) }
    }
}

@Composable
internal fun AbNudgeChip(label: String, onClick: () -> Unit) {
    Text(
        label,
        Modifier
            .clip(asmrShape(Radius.xs))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * 自定义定时对话框：时 + 分两个数字框，时长非法时确认键直接禁用。
 *
 * 不弹「输入不合法」的提示 —— 用户正打字时弹错是最吵的交互；
 * 下面那一行已经把「能填多少」和「现在一共多久」写清楚了。
 */
@Composable
internal fun SleepCustomDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var hoursText by remember { mutableStateOf((initialMinutes / 60).toString()) }
    var minutesText by remember { mutableStateOf((initialMinutes % 60).toString()) }
    val total = com.kiite.player.playback.SleepMath.customMinutes(
        hoursText.toIntOrNull(),
        minutesText.toIntOrNull(),
    )
    AppDialog(onDismissRequest = onDismiss, title = "自定义定时") {
        Text(
            "到点后按当前渐停设置收尾。最短 1 分钟，最长 24 小时。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.lg))
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberField(
                value = hoursText,
                onValueChange = { hoursText = it.filter { c -> c.isDigit() }.take(2) },
                label = "小时",
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Spacing.sm))
            NumberField(
                value = minutesText,
                onValueChange = { minutesText = it.filter { c -> c.isDigit() }.take(2) },
                label = "分钟",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            if (total == null) {
                "填 0 小时 1 分 ~ 24 小时之间的时长"
            } else {
                "共 " + total + " 分钟 · 到点后按钮读数 " +
                    com.kiite.player.playback.SleepMath.formatRemaining(total * 60_000L)
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (total == null) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.height(Spacing.lg))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextAction(text = "取消", onClick = onDismiss, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(Spacing.sm))
            PrimaryAction(text = "开始计时", onClick = { total?.let(onConfirm) }, enabled = total != null)
        }
    }
}

/** 纯数字输入框：过滤非数字、最多两位，键盘直接给数字盘。 */
@Composable
internal fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = true,
        label = { Text(label) },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
        ),
    )
}

/** 菜单里的「当前生效」勾选行。 */
@Composable
internal fun SleepStopItem(text: String, checked: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        onClick = onClick,
        trailingIcon = {
            if (checked) {
                Icon(
                    Icons.Default.Check,
                    "当前生效",
                    Modifier.size(IconSize.sm),
                    tint = MaterialTheme.colorScheme.secondary,
                )
            }
        },
    )
}

