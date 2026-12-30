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


/** 视频用画面，音频用封面。 */
@Composable
internal fun MediaBox(
    cover: String?,
    size: androidx.compose.ui.unit.Dp,
    corner: androidx.compose.ui.unit.Dp,
    playing: Boolean,
    isVideo: Boolean,
    videoPlayer: androidx.media3.common.Player?,
    onVideoFullscreen: () -> Unit,
    sharedCover: Boolean = false,
    requestSize: androidx.compose.ui.unit.Dp? = null,
) {
    if (isVideo && videoPlayer != null) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(asmrShape(corner))
                .then(asmrBorder(asmrShape(corner))),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    androidx.media3.ui.PlayerView(ctx).apply {
                        useController = false
                        player = videoPlayer
                    }
                },
                update = { it.player = videoPlayer },
            )
        }
    } else {
        CoverBox(cover, size, corner, playing, shared = sharedCover, requestSize = requestSize)
    }
}

/**
 * 给视频画面挂上手势（只处理「画面」区域的触摸，控制器自己的操作照旧）：
 * - 双击左/右半屏：±10 秒
 * - 长按：临时 2 倍速，松手恢复到原来的倍速
 * - 上下滑：左半屏调音量、右半屏调亮度
 */
/**
 * 视频手势 OSD 状态：View 层手势直接更新，Compose 层渲染。
 * 手势发生在 PlayerView（SurfaceView）的触摸层，Compose 摸不到，
 * 所以用这个桥接对象把「音量 43%」这类即时反馈带回 Compose 叠层。
 */
class VideoOsdState {
    var icon by mutableStateOf<androidx.compose.ui.graphics.vector.ImageVector>(Icons.Default.VolumeUp)
        private set
    var text by mutableStateOf("")
        private set
    var visible by mutableStateOf(false)
        private set

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val hideRunnable = Runnable { visible = false }

    fun show(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, durationMs: Long = 700) {
        this.icon = icon
        this.text = text
        this.visible = true
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, durationMs)
    }

    fun dispose() {
        handler.removeCallbacks(hideRunnable)
    }
}

/** 手势反馈 OSD：半透明胶囊（图标 + 数值），出现/消失带过渡。 */
@Composable
internal fun VideoOsdOverlay(osd: VideoOsdState, modifier: Modifier = Modifier) {
    androidx.compose.animation.AnimatedVisibility(
        visible = osd.visible,
        enter = popIn(),
        exit = popOut(),
        modifier = modifier,
    ) {
        androidx.compose.material3.Surface(
            color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f),
            shape = asmrShape(Radius.pill),
        ) {
            Row(
                Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.gap10),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(osd.icon, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(IconSize.md))
                Text(osd.text, color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** 首次进视频页的 4 格手势引导（只弹一次）。 */
@Composable
internal fun VideoGestureGuideDialog(onDismiss: () -> Unit) {
    val items = listOf(
        Triple(Icons.Default.TouchApp, "双击画面", "左半边后退 10 秒，右半边快进 10 秒"),
        Triple(Icons.Default.Speed, "长按画面", "2 倍速播放，松手恢复"),
        Triple(Icons.Default.VolumeUp, "左侧上下滑动", "调节音量"),
        Triple(Icons.Default.Brightness6, "右侧上下滑动", "调节亮度"),
    )
    AppDialog(onDismissRequest = onDismiss, title = "视频手势") {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.md),
        ) {
            Text("这些手势没有按钮，全靠手感——第一次用可以先记两个：", style = MaterialTheme.typography.bodySmall)
            items.forEach { (icon, title, desc) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, Modifier.size(IconSize.md), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(Spacing.gap10))
                    androidx.compose.foundation.layout.Column {
                        Text(title, style = MaterialTheme.typography.labelLarge)
                        Text(
                            desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
TextButton(onClick = onDismiss) { Text("知道了") } 
        }
    }
}

/**
 * 视频容器：在事件分发给子视图之前统一拦「边缘侧滑返回」。
 *
 * 挂在 PlayerView 自带的 OnTouchListener 上时，PlayerControlView 会先吃掉触摸，
 * 手势经常收不到完整序列 → 侧滑失效。移到容器层后先判断边缘起手的横向拖动，
 * 命中就消费整段事件并回调 [onEdgeBack]；其余触摸原样放行给 PlayerView 的
 * 单击显隐控制条、双击快进快退、长按倍速、拖进度条、音量/亮度手势。
 */
internal class VideoGestureContainer @JvmOverloads constructor(
    context: android.content.Context,
    attrs: android.util.AttributeSet? = null,
) : android.widget.FrameLayout(context, attrs) {

    var onEdgeBack: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    /** +1 = 左边缘向右滑；-1 = 右边缘向左滑；0 = 不在边缘起手或已结束。 */
    private var edgeDir = 0
    private var fired = false

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                fired = false
                downX = ev.x
                downY = ev.y
                downTime = ev.eventTime
                val edge = maxOf(24f * density, width * 0.08f)
                edgeDir = when {
                    width <= 0 -> 0
                    ev.x <= edge -> 1
                    ev.x >= width - edge -> -1
                    else -> 0
                }
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (fired) return true
                if (edgeDir != 0) {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    val adx = kotlin.math.abs(dx)
                    val ady = kotlin.math.abs(dy)
                    val rightDirection = if (edgeDir > 0) dx > 0f else dx < 0f
                    if (rightDirection && adx > ady * 1.5f) {
                        val distance = maxOf(width * 0.08f, 64f * density)
                        val flingDistance = maxOf(24f * density, width * 0.03f)
                        val elapsed = (ev.eventTime - downTime).coerceAtLeast(1L)
                        val speed = adx * 1000f / elapsed
                        val farEnough = adx >= distance
                        val fastEnough = adx >= flingDistance && speed >= 800f * density
                        if (farEnough || fastEnough) {
                            fired = true
                            edgeDir = 0
                            onEdgeBack?.invoke()
                            return true
                        }
                    }
                }
            }
            android.view.MotionEvent.ACTION_UP,
            android.view.MotionEvent.ACTION_CANCEL -> edgeDir = 0
        }
        return if (fired) true else super.dispatchTouchEvent(ev)
    }
}

internal fun installVideoGestures(
    view: androidx.media3.ui.PlayerView,
    osd: VideoOsdState? = null,
    /** 关掉播放器自带控制器后由手势层自己接管全部触摸，保证双击/长按/滑动能收到完整序列。 */
    consumeTouches: Boolean = false,
) {
    val ctx = view.context
    var boostFrom = 0f
    val gd = android.view.GestureDetector(
        ctx,
        object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: android.view.MotionEvent): Boolean = false

            override fun onDoubleTap(e: android.view.MotionEvent): Boolean {
                val p = view.player ?: return false
                val delta = if (e.x < view.width / 2f) -10_000L else 10_000L
                p.seekTo((p.currentPosition + delta).coerceIn(0L, p.duration.coerceAtLeast(0L)))
                osd?.show(
                    if (delta < 0) Icons.Default.Replay10 else Icons.Default.Forward10,
                    (if (delta < 0) "后退 " else "快进 ") + 10 + " 秒",
                )
                return true
            }

            override fun onLongPress(e: android.view.MotionEvent) {
                val p = view.player ?: return
                boostFrom = p.playbackParameters.speed
                p.setPlaybackSpeed(2f)
                osd?.show(Icons.Default.Speed, "2× 倍速播放（松手恢复）", durationMs = 1_200)
            }

            override fun onScroll(
                e1: android.view.MotionEvent?,
                e2: android.view.MotionEvent,
                dx: Float,
                dy: Float,
            ): Boolean {
                if (e1 == null || view.height <= 0) return false
                val delta = (e1.y - e2.y) / view.height // 上滑为正
                if (e1.x < view.width / 2f) {
                    val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE)
                        as? android.media.AudioManager ?: return true
                    val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                    val cur = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
                    val next = (cur + delta * max * 2f).toInt().coerceIn(0, max)
                    am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, next, 0)
                    osd?.show(Icons.Default.VolumeUp, "音量 " + (next * 100 / max) + "%")
                } else {
                    val act = ctx as? android.app.Activity ?: return true
                    val attrs = act.window.attributes
                    val base = if (attrs.screenBrightness >= 0f) attrs.screenBrightness else 0.5f
                    attrs.screenBrightness = (base + delta * 2f).coerceIn(0.05f, 1f)
                    act.window.attributes = attrs
                    osd?.show(Icons.Default.Brightness6, "亮度 " + (attrs.screenBrightness * 100).toInt() + "%")
                }
                return true
            }
        },
    )
    view.setOnTouchListener { _, ev ->
        gd.onTouchEvent(ev)
        if (ev.actionMasked == android.view.MotionEvent.ACTION_UP ||
            ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL
        ) {
            if (boostFrom > 0f) {
                view.player?.setPlaybackSpeed(boostFrom)
                boostFrom = 0f
            }
        }
        consumeTouches
    }
}

/**
 * 独立的视频播放器（参考 PotPlayer 那种形态）：黑底大画面 + 走带 + 精简工具栏。
 * 和音频播放页是两条路：这里没有封面、没有台本/图片胶囊、没有大封面布局。
 */
@Composable
internal fun VideoPlayerScreen(vm: MainViewModel, onExit: () -> Unit) {
    // 系统返回：视频播放页是盖在主页上的一层，返回 = 收起这一层。
    // 以前这里没注册，而 AppRoot 的全局返回在播放页打开时是关闭的，按返回会直接把 Activity 退到后台。
    androidx.activity.compose.BackHandler(enabled = true) { onExit() }
    val ui by vm.player.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val track by vm.currentTrack.collectAsStateWithLifecycle()
    val queueVersion by vm.queueVersion.collectAsStateWithLifecycle()
    val playlist = remember(queueVersion, track) { vm.currentPlaylist() }
    val index = vm.currentPlaylistIndex()
    var speedMenu by remember { mutableStateOf(false) }
    var ratioMenu by remember { mutableStateOf(false) }
    var showList by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableStateOf(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val hostActivity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    // 手势 OSD + 首次引导（只弹一次）
    val osd = remember { VideoOsdState() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { osd.dispose() } }
    if (!settings.videoGestureGuideSeen) {
        VideoGestureGuideDialog { vm.setVideoGestureGuideSeen(true) }
    }
    val duration = ui.durationMs.coerceAtLeast(1L)
    val sliderValue = dragging ?: (ui.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val landscape = LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE

    // 横屏看视频：隐藏系统栏让画面铺满（转回竖屏或离开本页时还原）。
    // MainActivity 已声明 configChanges，旋转不会重建 Activity，播放不中断。
    val hostView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(landscape) {
        val window = hostActivity?.window
        val bars = window?.let {
            androidx.core.view.WindowCompat.getInsetsController(it, hostView)
        }
        if (landscape) {
            bars?.apply {
                hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat
                    .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
        onDispose {
            if (landscape) bars?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    val rm = resizeMode
    // 视频视图：旋转时会换布局位（重建视图），播放由前台服务继续，update 里重新挂上
    val videoView: @Composable (Modifier) -> Unit = { mod ->
        AndroidView(
            modifier = mod,
            factory = { ctx ->
                val playerView = androidx.media3.ui.PlayerView(ctx).apply {
                    // 控制条统一由页面下面的 Compose 控件承担，关掉播放器自带控制器，
                    // 否则画面里和页面底部会同时出现两套播放/进度/时间控件（重复冗杂）
                    useController = false
                    keepScreenOn = true
                    setShowBuffering(androidx.media3.ui.PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    player = vm.playerForView
                    installVideoGestures(this, osd, consumeTouches = true)
                }
                VideoGestureContainer(ctx).apply {
                    // 视频播放页：侧滑返回 = 回曲库页
                    onEdgeBack = { onExit() }
                    addView(
                        playerView,
                        android.widget.FrameLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }
            },
            update = { container ->
                (container.getChildAt(0) as? androidx.media3.ui.PlayerView)?.let {
                    it.player = vm.playerForView
                    it.resizeMode = rm
                }
            },
        )
    }

    // 顶栏：竖屏是普通一行（让开状态栏，否则右上角按钮的点击区被系统栏吃掉）；横屏半透明渐变叠加
    val header: @Composable (Modifier) -> Unit = { mod ->
        Row(
            mod
                .then(
                    if (landscape) {
                        Modifier.background(
                            Brush.verticalGradient(
                                listOf(
                                    androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f),
                                    androidx.compose.ui.graphics.Color.Transparent,
                                ),
                            ),
                        )
                    } else {
                        Modifier.statusBarsPadding()
                    },
                )
                .padding(start = Spacing.xxs, end = Spacing.itemGap, top = Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onExit) {
                Icon(Icons.Default.ArrowBack, "返回", tint = androidx.compose.ui.graphics.Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    track?.baseName ?: "视频",
                    color = androidx.compose.ui.graphics.Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    (if (index >= 0) "第 " + (index + 1) + " / " + playlist.size + " 集 · " else "") +
                        (if (ui.durationMs > 0) TimeFormat.clock(ui.durationMs) else "--:--") +
                        (vm.progressOf(track?.path.orEmpty()).takeIf { it > 4_000 }?.let { " · 上次看到 " + TimeFormat.clock(it) } ?: ""),
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            IconButton(onClick = { vm.setVideoFullscreen(true) }) {
                Icon(Icons.Default.OpenInFull, "全屏", tint = androidx.compose.ui.graphics.Color.White)
            }
        }
    }

    // 走带 + 工具条：竖屏是底部实体区（让开手势条）；横屏半透明渐变叠加在画面上
    val controls: @Composable (Modifier) -> Unit = { mod ->
        Column(
            mod
                .then(
                    if (landscape) {
                        Modifier.background(
                            Brush.verticalGradient(
                                listOf(
                                    androidx.compose.ui.graphics.Color.Transparent,
                                    androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f),
                                ),
                            ),
                        )
                    } else {
                        Modifier.navigationBarsPadding()
                    },
                )
                .padding(horizontal = Spacing.gap10, vertical = Spacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(TimeFormat.clock(dragging?.let { (it * duration).toLong() } ?: ui.positionMs), color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                AsmrSlider(
                    value = sliderValue,
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { vm.seekTo((it * duration).toLong()) }
                        dragging = null
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = Spacing.gap10),
                )
                Text(TimeFormat.clock(ui.durationMs), color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.previous() }) {
                    Icon(Icons.Default.SkipPrevious, "上一集", tint = androidx.compose.ui.graphics.Color.White)
                }
                IconButton(onClick = { vm.playPause() }) {
                    Icon(
                        if (ui.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        "播放/暂停",
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(PlayerDim.box30),
                    )
                }
                IconButton(onClick = { vm.next() }) {
                    Icon(Icons.Default.SkipNext, "下一集", tint = androidx.compose.ui.graphics.Color.White)
                }
                Spacer(Modifier.weight(1f))
                // 倍速
                Box {
                    TextButton(onClick = { speedMenu = true }) {
                        Text(settings.playbackSpeed.toString().trimEnd('0').trimEnd('.') + "x", color = androidx.compose.ui.graphics.Color.White)
                    }
                    DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                        MainViewModel.SPEED_STEPS.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s.toString().trimEnd('0').trimEnd('.') + "x") },
                                onClick = { vm.setSpeed(s); speedMenu = false },
                            )
                        }
                    }
                }
                // 画面比例
                Box {
                    TextButton(onClick = { ratioMenu = true }) {
                        Text("比例", color = androidx.compose.ui.graphics.Color.White)
                    }
                    DropdownMenu(expanded = ratioMenu, onDismissRequest = { ratioMenu = false }) {
                        listOf(
                            "适应" to androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,
                            "裁边填满" to androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                            "拉伸" to androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL,
                        ).forEach { (label, mode) ->
                            DropdownMenuItem(
                                text = { Text(if (resizeMode == mode) "● " + label else "   " + label) },
                                onClick = { resizeMode = mode; ratioMenu = false },
                            )
                        }
                    }
                }
                IconButton(onClick = { showList = true }) {
                    Icon(Icons.Default.PlaylistPlay, "播放列表", tint = androidx.compose.ui.graphics.Color.White)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
        if (landscape) {
            // 横屏：画面铺满整屏，标题与控件改为半透明渐变叠加，不再挤占画面空间
            videoView(Modifier.fillMaxSize())
            VideoOsdOverlay(osd)
            header(Modifier.align(Alignment.TopCenter).fillMaxWidth())
            controls(Modifier.align(Alignment.BottomCenter).fillMaxWidth())
        } else {
            Column(Modifier.fillMaxSize()) {
                header(Modifier.fillMaxWidth())
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    videoView(Modifier.fillMaxSize())
                    VideoOsdOverlay(osd)
                }
                controls(Modifier.fillMaxWidth())
            }
        }
    }

    if (showList) {
        Dialog(
            onDismissRequest = { showList = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            androidx.compose.material3.Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = asmrShape(Radius.lg),
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.84f),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("播放列表", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(Spacing.sm))
                        Text(playlist.size.toString() + " 集", style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { showList = false }) { Icon(Icons.Default.Close, "关闭") }
                    }
                    Box(Modifier.weight(1f)) {
                        PlaylistPanel(
                            coverage = vm.coverage.collectAsStateWithLifecycle().value,
                            playlist = playlist,
                            currentPath = playlist.getOrNull(vm.currentPlaylistIndex())?.queueId.orEmpty(),
                            autoScroll = true,
                            onPick = { playlist.getOrNull(it)?.let { t -> vm.playFromPlaylist(t.queueId) } },
                            onRemove = { playlist.getOrNull(it)?.let { t -> vm.queueRemove(t.queueId) } },
                            onMoveTo = { path, to -> vm.queueMoveTo(path, to) },
                        )
                    }
                }
            }
        }
    }
}

