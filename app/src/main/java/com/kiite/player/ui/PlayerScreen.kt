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
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.layout.positionInRoot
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
 * PlayerScreen 独有的控件尺寸。
 *
 * 这些不进全局令牌：它们是本页特有的控件大小（图标按钮、进度条、封面档位），
 * 同值不同义，硬塞进 Spacing / IconSize 会让令牌表变成一张数字表。
 * 集中在这里的目的是可搜、可一处改；真正的归一化（图标按钮统一到 48dp
 * 触控目标）留给单独一批，因为会改变布局。
 */
internal object PlayerDim {
    val box2 = 2.dp
    val box13 = 13.dp
    val box15 = 15.dp
    val box19 = 19.dp
    val box21 = 21.dp
    val box28 = 28.dp
    val box30 = 30.dp
    val box48 = 48.dp
    val box72 = 72.dp
    val box132 = 132.dp
    val box220 = 220.dp
    val box340 = 340.dp
    /** 大封面页给台本预览（3~4 行小字）预留的高度。 */
    val bigScriptReserve = 156.dp
    /** 大封面页标题 + 编号预留高度（防止封面顶到状态栏/被遮挡）。 */
    val bigTitleReserve = 88.dp
    val box600 = 600.dp
    // 圆角一律走 `Radius.*`：原先这里有三个自有档位（corner14 / corner24 / corner28），
    // 28dp 还只用来画卡片的裁剪路径，和卡片表面自己的 24 对不上，玻璃层会在圆角处露出 4dp。
    /**
     * 播放页不再显示悬浮导航胶囊（见 AppRoot 的 showFloatingBar），所以底部只留
     * 手势条 + 这一小格呼吸，不再让出胶囊那一格 —— 全屏页要真的铺到屏幕底部。
     * 走带（进度条 + 播放键）仍然离手势条有这么一截，不会贴边。
     */
    val sheetBottomBreath = 20.dp
    /** 图文并行：分隔条的触控高度 / 握把尺寸 / 图片切换的滑动阈值。 */
    val splitHandle = 28.dp
    val splitGripWidth = 44.dp
    val splitGrip = 4.dp
    val imageSwipeThreshold = 56.dp
    /** 全屏退出图标视觉尺寸（触控热区仍走 TouchTarget.min）。 */
    val fullscreenExit = 36.dp
    /** 播放器控制条自动隐藏时间（毫秒），退出图标跟随显隐。 */
    const val controllerTimeoutMs = 3000
    val imageOverlayChip = 36.dp
    /**
     * 走带的最小高度：只用来破测量死锁用的**预留**，取值要比真实高度略大一点。
     *
     * 它决定「弹性块最多能吃掉多少」：预留偏小会把走带挤扁（实测 116dp 挤掉 11dp），
     * 预留偏大只是让台本卡少 1~2dp，看不出来。真实高度约 126dp。
     */
    val sheetControlsMin = 132.dp
    val gap28 = 28.dp
    /** 隐藏态离屏测量层：把折叠卡移到屏幕外量一次尺寸，不参与可见布局。 */
    val measureParkOffset = 3000.dp
    /** 台本全文页顶栏下滑缩回预览卡的行程。 */
    val scriptMorphTravel = 520.dp
    val height30 = 30.dp
    val icon27 = 27.dp
    val pad40 = 40.dp
    /** 半屏收下时背景的雾化半径：从 0 跟着淡出量长到这个值。 */
    val bgFadeBlur = 22.dp
    /** 迷你条里那一格封面；拖拽起手飞出去的那颗也按它量尺寸。 */
    val barCover = 36.dp
    /** 卡片上沿的过渡带高度：封面在这段距离里渐变进卡片色，避免出现一条硬边。 */
    val seamFade = 112.dp
    /** 队列拖拽排序：拖拽卡片中心进入列表上/下边缘这么宽的带子就开始自动滚动。 */
    val playlistDragEdge = 56.dp
    /** 队列拖拽排序：边缘自动滚动的最快速度（每帧像素；约等于每秒 420dp）。 */
    val playlistDragMaxStep = 7.dp
}


/**
 * 用**布局相位**驱动的固定高度。
 *
 * 卡片高度在拖动/归位时每帧都在变。写成 `Modifier.height(sheetPx.value.toDp())` 会把
 * State 读在组合阶段 —— 每帧整页重组一次，台本卡、四格、走带全跟着重组。
 * 传一个 lambda 进来，在 measure 里读，逐帧变化的就只剩布局。
 */
internal fun Modifier.sheetHeight(
    reservePx: () -> Int = { 0 },
    heightPx: () -> Int,
): Modifier = layout { measurable, constraints ->
    // reserve：给排在后面的兄弟留一口空间。它会挡住「弹性块吃掉全部空间 → 后面的块量成 0 →
    // 固定块总和偏小 → 弹性块吃得更多」这个死锁（实测：切页回来时走带整排消失）。
    val h = heightPx().coerceIn(0, (constraints.maxHeight - reservePx()).coerceAtLeast(0))
    val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
    layout(constraints.maxWidth, h) { placeable.place(0, 0) }
}

/**
 * 底部让位：内容只排在 `pageH - pad` 的区域里，底部留 pad 给悬浮栏 / 手势条。
 *
 * 写在 layout 相位（而不是 `Modifier.padding(dp)`）：pad 是从进度算出来的、逐帧都在变，
 * 传给 `padding` 就是每帧重组一次整页。
 */
internal fun Modifier.sheetBottomInset(padPx: () -> Int): Modifier = layout { measurable, constraints ->
    val pad = padPx().coerceIn(0, constraints.maxHeight)
    val available = constraints.maxHeight - pad
    val placeable = measurable.measure(
        androidx.compose.ui.unit.Constraints(
            minWidth = constraints.minWidth,
            maxWidth = constraints.maxWidth,
            minHeight = 0,
            maxHeight = available,
        ),
    )
    // 内容贴底放，并让出底部那一格：内容的下沿 = 页面下沿 - pad。
    // pad 是「被悬浮栏/手势条盖住、不许放东西」的高度；卡片背景会盖到这一格里，
    // 视觉上是「内容浮在卡片上，栏浮在内容上」。
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place(0, (constraints.maxHeight - pad - placeable.height).coerceAtLeast(0))
    }
}

/**
 * 折叠态的抓手：一条小横杠，点一下展开、往上拖跟手。
 *
 * 不做「上滑提示」文字：整张卡片本来就是可以拖的，抓手在这里是**可发现的**就够了，
 * 加一句话反而把沉浸封面割开。
 */
@Composable
internal fun SheetGrip(
    onExpand: () -> Unit,
    dragState: androidx.compose.foundation.gestures.DraggableState,
    onDragStopped: (Float) -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStopped = { onDragStopped(it) },
            )
            .clickable(onClick = onExpand)
            .padding(top = Spacing.sm, bottom = Spacing.xxs),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = PlayerDim.gap28 + PlayerDim.gap28, height = PlayerDim.box2 * 2)
                .clip(asmrShape(Radius.xxl))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)),
        )
    }
}

/**
 * 折叠态的底图：全屏封面 + 底部压暗。
 *
 * 只做「透明度 + 轻微放大」两种变化，且都写在 graphicsLayer 里（绘制阶段读 State），
 * 不进组合 —— 这是 2.5.5 那轮掉帧最贵的一课。
 */
@Composable
internal fun PlayerArtwork(cover: String?, progress: () -> Float, tint: Color?) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    Box(
        Modifier
            .fillMaxSize()
            // 兜底底图必须不透明：远端封面还在加载 / 加载失败 / 没有封面时，
            // 这一层若透明，就会直接透出下层详情页，玻璃卡片上的文字几乎读不清。
            .background(Brush.verticalGradient(listOf(scheme.primaryContainer, scheme.background)))
            .graphicsLayer {
                val p = progress()
                // 展开后封面**保持不透明**：它是整页玻璃的模糊源，透出下层就是一团
                // 「曲库页面被糊开」的鬼影（真机上表现为卡片里浮着「Music」两个字）。
                // 现在的层次感交给「卡片半透明 + 压暗层按进度退」，不靠降低封面 alpha。
                alpha = 1f
                val scale = 1f + p * 0.06f
                scaleX = scale
                scaleY = scale
            },
    ) {
        if (cover != null) {
            AsyncImage(
                // 提一点饱和：同一张封面在深色底上「糊开了」会显得灰，拉回来才有环境光的感觉
                model = ImageRequest.Builder(context).data(coverModel(cover)).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = ColorFilter.colorMatrix(
                    ColorMatrix().apply { setToSaturation(1.30f) },
                ),
                modifier = Modifier.fillMaxSize(),
            )
        }
        // 顶部暗角：状态栏与 ⌄ 直接压在封面上，没有这道渐隐的话，
        // 封面顶上那行字（很多作品封面自带标题）会被状态栏切得很难看。
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.34f),
                            0.10f to Color.Black.copy(alpha = 0.18f),
                            0.22f to Color.Transparent,
                        ),
                    )
                },
        )
        // 顶部柔光：原型 `.veil` 的那一层，光从上方打下来，玻璃才有「被照亮」的前提
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.5f, 0f),
                            radius = size.height * 0.55f,
                        ),
                    )
                },
        )
        // 主色环境光：从封面下方漫上来的一层极淡色雾，只在折叠态看得清
        if (tint != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(tint.copy(alpha = 0.14f), Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.86f),
                                radius = size.height * 0.62f,
                            ),
                        )
                    },
            )
        }
        // 底部压暗：折叠态的卡片、标题、走带压在上面，没有这一层字会飘。
        // 展开后整页是玻璃面板，这层压暗要退掉大部分，否则整页会拖一条很重的暗带。
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (1f - progress() * 0.68f).coerceIn(0f, 1f) }
                .background(
                    Brush.verticalGradient(
                        0.3f to Color.Transparent,
                        1f to scheme.background.copy(alpha = 0.92f),
                    ),
                ),
        )
    }
}


/**
 * 进页错峰：比封面晚一点落位。
 *
 * 播放页打开时，屏幕上最先该被认出来的是**封面** —— 它是从迷你条飞过来的，用户的眼睛
 * 一直跟着它走。下面的四格、走带如果跟封面同一帧一起淡进来，观感上就是「整页同时出现」，
 * 封面的飞行反而成了陪衬。
 *
 * 所以给它们各自压一小段延迟（四格 40ms、走带 80ms），再补 10dp 的上浮。总时长仍在一帧
 * 感知的范围内，但读起来是「封面先到，操作随后就位」。
 *
 * 只做 alpha + translationY（graphicsLayer），不动尺寸、不重排；延迟结束就停在那，
 * 不做无限动画。系统关掉动画（animator_duration_scale=0）时直接跳过，不做无意义等待。
 */
@Composable
internal fun StaggerIn(
    delayMs: Long,
    content: @Composable () -> Unit,
) {
    if (!Animations.enabled()) {
        content()
        return
    }
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(delayMs)
        started = true
    }
    // 令牌可能带 @Composable getter，先在组合里取出来
    val rise = Spacing.gap10
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = Motion.enter(Motion.MEDIUM),
        label = "stagger",
    )
    Box(
        Modifier.graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * rise.toPx()
        },
    ) {
        content()
    }
}

@Composable
fun PlayerScreen(
    vm: MainViewModel,
    onExit: () -> Unit = {},
    /** 迷你条在窗口里的矩形：这一层要从这一格原地长出来（见下面的 morph）。 */
    miniBarBounds: androidx.compose.ui.geometry.Rect? = null,
    /** 外部（顶栏 ⌄ / 系统返回）发来的关闭令牌：收到就自己跑收下去的动画再 [onExit]。 */
    closeSignal: Int = 0,
    /** 变形头几帧用的「迷你条原样」，由 AppRoot 传进来，保证两端长得一模一样。 */
    miniBar: @Composable () -> Unit = {},
    /**
     * 上滑那条手势的实时位移（负 = 往上），由迷你条自己上报。
     *
     * 传的是取值函数而不是 Float：拖动每帧都变，当成普通参数传进来就是每帧重组整页
     * （这一页元素多，重组一次就是一帧卡）。取在 snapshotFlow 里，只在动画相位读。
     */
    liftPx: () -> Float = { 0f },
    /** 手指还按着：这段时间 morph 完全跟着 [liftPx] 走，不自己跑补间。 */
    liftActive: Boolean = false,
    /** 这一次是从迷你条拖开的：封面走「飞」，不是共享元素那条老路。 */
    liftDriven: Boolean = false,
    /** 拖回原位的取消令牌：退回迷你条那一格再 [onExit]。 */
    liftCancel: Int = 0,
) {
    val appCtx = androidx.compose.ui.platform.LocalContext.current
    val track by vm.currentTrack.collectAsStateWithLifecycle()
    val remoteTrack by vm.currentRemote.collectAsStateWithLifecycle()
    val remoteSubtitle by vm.remoteSubtitle.collectAsStateWithLifecycle()
    val isRemote = track == null && remoteTrack != null
    val ui by vm.player.collectAsStateWithLifecycle()
    val localScript by vm.script.collectAsStateWithLifecycle()
    val activeAiDoc by vm.aiActiveDoc.collectAsStateWithLifecycle()
    val aiDocForPrompt = activeAiDoc?.takeIf { it.trackKey == track?.path }
    val currentAiTask by vm.aiTask.collectAsStateWithLifecycle()
    val aiTaskForPrompt = currentAiTask.takeIf { it.trackKey == track?.path } ?: com.kiite.player.domain.ai.AiTaskStatus()
    var showScriptPicker by remember { mutableStateOf(false) }
    val scriptAction = workActions(vm, track?.folderName.orEmpty(), listOfNotNull(track), player = true, pickScript = { showScriptPicker = true })
    val script = if (isRemote) {
        com.kiite.player.domain.ScriptUi(
            parsed = remoteSubtitle.parsed,
            loading = remoteSubtitle.loading,
            error = remoteSubtitle.error,
        )
    } else {
        localScript
    }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val manualLinks by vm.manualLinks.collectAsStateWithLifecycle()
    val cover by vm.currentCover.collectAsStateWithLifecycle()
    // 封面主色：玻璃 tint、进度条、播放键内辉光都跟它走；采不到时各调用点退回 primary
    val coverTint = rememberCoverTint(cover)
    val activePath by vm.activePath.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val images by androidx.compose.runtime.key(track?.path, System.identityHashCode(scan), scanning) {
        androidx.compose.runtime.produceState<List<String>>(emptyList()) {
            val local = track
            if (local != null && !scanning) value = vm.imagesFor(local)
        }
    }
    val videoFull by vm.videoFullscreen.collectAsStateWithLifecycle()
    val playMode by vm.playMode.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    // 全屏状态改在 AppRoot 里「切走播放页」时复位：
    // 放在这里会自我抵消——进全屏要隐藏顶栏/底栏，Scaffold 重排又让本 composable 重进，
    // LaunchedEffect(Unit)/onDispose 立刻把状态改回 false，于是永远进不去。
    var showImages by remember { mutableStateOf(false) }
    // 曲目卡封面的落点（窗口坐标）：上滑时那颗小封面就是飞到这格。
    // 由曲目卡自己上报 —— 它跟着档位在 72dp / 132dp 之间变，写死常量会在换档后错位。
    var cardCoverRect by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var viewerIndex by remember(track?.path) { mutableStateOf<Int?>(null) }
    // 图文并行里的当前图片（按曲目重置，不跨作品串图）
    var parallelImageIndex by remember(track?.path) { mutableIntStateOf(0) }
    val sleepState by vm.sleepState.collectAsStateWithLifecycle()
    val abState by vm.abState.collectAsStateWithLifecycle()
    // 作品元数据（收藏）变化时曲目卡的爱心要跟着变
    val workMetaMap by vm.workMeta.collectAsStateWithLifecycle()

    /** 桌面歌词开关：没授权时先把用户送去系统页，而不是静默失败。 */
    val toggleLyricOverlay: () -> Unit = {
        if (!settings.lyricOverlay && !android.provider.Settings.canDrawOverlays(appCtx)) {
            runCatching {
                appCtx.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + appCtx.packageName),
                    ),
                )
            }
            vm.say("请允许「显示在其他应用上层」，回来后再次点开桌面歌词")
        } else {
            vm.setLyricOverlay(!settings.lyricOverlay)
            vm.say(
                if (!settings.lyricOverlay) "桌面歌词已开启（可拖右下角缩放、可收成球）"
                else "桌面歌词已关闭",
            )
        }
    }

    var showPlaylist by remember { mutableStateOf(false) }
    var showAddToQueue by remember { mutableStateOf(false) }
    var scriptFullV2 by remember { mutableStateOf(false) }
    fun openPlayerScript() {
        val local = track
        when {
            local == null || script.parsed?.isEmpty == false -> scriptFullV2 = true
            script.loading -> vm.say("正在加载台本")
            script.error != null -> vm.retryCoverage(local.path)
            else -> scriptAction.invoke(local)
        }
    }
    var showBookmarks by remember { mutableStateOf(false) }
    var showCalibration by remember { mutableStateOf(false) }
    // 「更多」：曲目卡的「⋯」与四格「更多」共用同一个分组底部抽屉。
    // 原来是两条下拉菜单（还各有一份展开状态），在大屏/单手场景都不好点，
    // 也装不下「播放 / 倍数 / 台本 / 显示」这么多分组。
    var moreSheet by remember { mutableStateOf(false) }
    // 抽屉的滚动位置与「高级与作品管理」展开态放在页面层：关掉抽屉再打开、
    // 或从子弹层回来，都停在离开时那一屏，不用每次重新往下滑到高级。
    val moreScroll = rememberScrollState()
    var moreAdvancedExpanded by remember { mutableStateOf(false) }
    // 全屏看封面：双击曲目卡封面、或「更多 → 全屏看封面」都进这个状态
    var coverViewer by remember { mutableStateOf(false) }
    // 作品详细（旧弹层：DLsite 元信息 + 当前音频文件信息）
    var showWorkInfo by remember { mutableStateOf(false) }
    // WP-9 播放页 v2：台本全文 / 作品详情整页 / 睡眠定时弹层
    // 大封面页台本预览卡的落点（窗口坐标）：台本全文页从这格连续放大/缩回
    var scriptCardRect by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    // 新布局（界面风格=大封面）下仍需要回到旧卡片的功能（台本校准等）
    var legacyExpanded by remember { mutableStateOf(false) }
    var workDetailV2 by remember { mutableStateOf(false) }
    var v2SleepSheet by remember { mutableStateOf(false) }
    var v2ImageIndex by remember(track?.path) { mutableIntStateOf(0) }
    var showAudioFx by remember { mutableStateOf(false) }
    var confirmEmbed by remember { mutableStateOf(false) }
    var abSheet by remember { mutableStateOf(false) }
    // 播放页形态：伴睡 / 完整管理（台本阅读沿用 readMode，底部收成细条）
    var sleepMode by remember { mutableStateOf(false) }
    val audioFx by vm.audioFx.collectAsStateWithLifecycle()
    var batchCalibration by remember { mutableStateOf(false) }
    var copyOffsetDialog by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var calibrateLine by remember { mutableStateOf<Int?>(null) }
    // 阅读模式：藏起头部与控制卡，台本占满整屏（长台本一集几百句，读的时候不需要封面）
    var readMode by remember { mutableStateOf(false) }
    // 播放页两档：折叠（沉浸封面 + 底部卡片）/ 展开（完整布局）。
    // 状态放在 ViewModel 里 —— 切到曲库再回来，要还是离开时那一档。
    val expanded by vm.playerExpanded.collectAsStateWithLifecycle()
    // 播放页没有「大标题滚走」这件事（内容不是一条列表）。
    // 但顶栏也**不要**磨砂：顶栏底下是整屏封面，磨砂条会在状态栏下面糊出一条
    // 明显的浅色横带（用户截图里的「播放页上方不和谐」）。现在顶栏保持透明，
    // 给封面顶部压一道渐隐的暗角，⌄ 与状态栏都读得清，也没有「两层材质」。
    com.kiite.player.ui.theme.TopBarClear()

    val current = track ?: remoteTrack?.toDisplayTrackEntry()
    // 当前这一集被标记过的台本行号：台本行右侧的小图标靠它打亮
    val bookmarkedLines = remember(bookmarks, current?.path) {
        bookmarks.asSequence()
            .filter { it.isLine && it.trackPath == current?.path }
            .map { it.lineIndex }
            .toSet()
    }
    if (current == null) {
        // 播放页开着却没有曲目（队列被清空 / 文件失效 / 进程重建时队列还没恢复完）：
        // 这一层在 AppRoot 看来仍是「播放页打开」，全局返回被关着；不在这里兜底的话返回键会失灵。
        androidx.activity.compose.BackHandler(enabled = true) { onExit() }
        EmptyState(
            title = "还没有在播放的音频",
            description = "到曲库挑一部作品，点任意一集开始播放。",
            action = {
                // 沉浸模式会隐藏底栏，空态下没有播放页头部可以点，必须在这里留一个出口
                if (settings.immersive) {
                    PrimaryAction(text = "退出沉浸模式", onClick = { vm.setImmersive(false) })
                } else {
                    PrimaryAction(text = "去曲库挑一首", onClick = onExit)
                }
            },
        )
        return
    }

    // 换集后收起校准：偏移是「这一份台本」的事，留着展开状态容易让人以为已经校准过新台本
    androidx.compose.runtime.LaunchedEffect(current.path) {
        showCalibration = false
        calibrateLine = null
        copyOffsetDialog = false
        showDiagnostics = false
    }

    if (showScriptPicker && !isRemote) {
        ScriptPickerDialog(
            start = File(current.folderPath).takeIf { it.isDirectory } ?: Permissions.storageRoot(),
            hasManual = manualLinks.containsKey(current.path),
            onPick = {
                showScriptPicker = false
                vm.assignScript(current.path, it.absolutePath)
            },
            onPickUri = { uri ->
                showScriptPicker = false
                vm.assignScriptFromUri(current.path, uri)
            },
            onClear = {
                showScriptPicker = false
                vm.clearScript(current.path)
            },
            onDismiss = { showScriptPicker = false },
        )
    }

    // 视频全屏：整页接管，避免两个 PlayerView 同时挂在同一个播放器上
    if (videoFull) {
        // 视频全屏：侧滑返回/返回键 = 退出全屏（之前只有画面上的手势能退，系统返回会退到后台）
        androidx.activity.compose.BackHandler(enabled = true) { vm.setVideoFullscreen(false) }
        val hostView = androidx.compose.ui.platform.LocalView.current
        val hostCtx = androidx.compose.ui.platform.LocalContext.current
        val osd = remember { VideoOsdState() }
        androidx.compose.runtime.DisposableEffect(videoFull) {
            onDispose { osd.dispose() }
        }
        // 全屏：沉浸式（隐藏系统栏）+ 横屏 + 屏幕常亮；退出时全部还原
        androidx.compose.runtime.DisposableEffect(videoFull) {
            val activity = hostCtx as? android.app.Activity
            val window = activity?.window
            val bars = if (window != null) {
                androidx.core.view.WindowCompat.getInsetsController(window, hostView)
            } else {
                null
            }
            val prevOrientation = activity?.requestedOrientation
            bars?.apply {
                hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior =
                    androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation =
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            onDispose {
                bars?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                activity?.requestedOrientation = prevOrientation
                    ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        // 控制器显隐同步到退出图标：点击画面唤出控制器时图标也在，控制条自动隐藏后图标一起淡出
        var controllerVisible by remember { mutableStateOf(true) }
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val playerView = androidx.media3.ui.PlayerView(ctx).apply {
                        // 之前是 useController=false，全屏里根本没法暂停/拖进度
                        useController = true
                        controllerShowTimeoutMs = PlayerDim.controllerTimeoutMs
                        showController()
                        keepScreenOn = true
                        player = vm.playerForView
                        installVideoGestures(this, osd)
                        setControllerVisibilityListener(
                            androidx.media3.ui.PlayerView.ControllerVisibilityListener { visibility ->
                                controllerVisible = visibility == android.view.View.VISIBLE
                            },
                        )
                    }
                    VideoGestureContainer(ctx).apply {
                        onEdgeBack = { vm.setVideoFullscreen(false) }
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
                    (container.getChildAt(0) as? androidx.media3.ui.PlayerView)?.player = vm.playerForView
                },
            )
            // 手势 OSD：手势发生在 PlayerView 的触摸层，反馈状态经 VideoOsdState
            // 回传后由 Compose 画在画面中央（同窗口内 SurfaceView 之上的绘制可见）
            VideoOsdOverlay(osd)
            // 紧凑退出入口：左上角半透明圆底小图标，随播放器控制条一起显隐（不再常驻占画面）
            AnimatedVisibility(
                visible = controllerVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                    )
                    .padding(Spacing.md),
            ) {
                Box(
                    Modifier
                        .size(TouchTarget.min)
                        .clip(CircleShape)
                        .clickable(onClickLabel = "退出全屏") { vm.setVideoFullscreen(false) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(PlayerDim.fullscreenExit)
                            .background(
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f),
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.FullscreenExit,
                            contentDescription = "退出全屏",
                            tint = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.size(IconSize.md),
                        )
                    }
                }
            }
        }
        return
    }

    // 视频：走独立的视频播放器，不复用音频那套骨架（封面/台本/图片/播放列表胶囊都不要）
    if (vm.currentIsVideo()) {
        VideoPlayerScreen(vm = vm, onExit = onExit)
        return
    }

    // 伴睡形态：整屏封面 + 当前台本句 + 极简播放键 + 定时。系统栏 / 顶栏全部让位。
    // 退出时不要在这里直接 setChromeHidden(false)：半屏卡片/阅读模式本来就该收起 chrome，
    // 交回下面页面外壳的 LaunchedEffect 按当前档位重新判定（退出后页面会重新组合，它会重跑）。
    androidx.compose.runtime.LaunchedEffect(sleepMode) {
        if (sleepMode) vm.setChromeHidden(true)
    }
    androidx.activity.compose.BackHandler(enabled = sleepMode) { sleepMode = false }
    if (sleepMode) {
        SleepModeView(
            vm = vm,
            track = current,
            cover = cover,
            coverTint = coverTint,
            parsed = script.parsed,
            positionMs = ui.positionMs,
            durationMs = ui.durationMs,
            playing = ui.isPlaying,
            sleepState = sleepState,
            onToggle = { vm.playPause() },
            onPrev = { vm.previous() },
            onNext = { vm.next() },
            onExitManage = { sleepMode = false },
        )
        return
    }

    val queueVersion by vm.queueVersion.collectAsStateWithLifecycle()
    // 队列增删后 queueVersion 变化 → 重新读真实队列
    val playlist: List<TrackEntry> = remember(scan, queueVersion) {
        vm.currentPlaylist()
    }

    viewerIndex?.let { idx ->
        if (images.isNotEmpty()) {
            ImageViewer(images, idx, onClose = { viewerIndex = null })
        }
    }

    // 封面单独看：曲库里这张可能既不在图片墙里、也不进图库，直接给一张的浏览页
    val coverPath = cover
    if (coverViewer && coverPath != null) {
        ImageViewer(listOf(coverPath), 0, onClose = { coverViewer = false })
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WideScreenMinWidth
        // 「又宽又矮」（横屏手机）：左栏放不下大封面 → 强制紧凑并隐藏布局切换；
        // 平板竖屏这类高度足够的宽屏仍可切大封面，按钮保留
        val tightHeight = maxHeight < PlayerDim.box600

        // 顶栏是浮层（见 AppRoot 的 FloatingTopBar）：展开态卡片 / 横屏双栏要给
        // 「状态栏 + 栏高」让位，否则封面与曲目卡会压在磨砂条下面。
        // 沉浸模式下顶栏本身是藏起来的，不用让。
        val topBarReserve = if (settings.immersive) 0.dp else LocalTopBarMetrics.current.total

        // 竖屏三档布局：紧凑(72dp) / 大封面(132dp，带台词卡) / 全页大图(无台词卡)。
        // 「全页大图」只在竖屏有意义：宽屏双栏本来就放得下，按大封面处理。
        // 展开后用统一的大封面页（原全页大图档）；折叠半屏保留紧凑/大封面两种小卡片外观
        val layout = if (expanded) "big" else if (settings.playerLayout == "big") "new" else settings.playerLayout

        // 阅读模式的前提：竖屏、非全页大图、台本**有内容可读**。
        //
        // 「有内容」= 有时间轴，**或者**只是一段正文（txt / md / docx / 从 pdf 抽出来的文本）。
        // 以前这里只认 timedLines，非时间轴台本连「台本全屏阅读」的入口都不出现，
        // 几百行的 txt 只能窝在小卡里滚 —— 用户看到的就是「pdf/txt 没法正常显示」。
        // 条件不成立就自动退出：横屏没有入口、大图档没有走带，留着只会得到一个
        // 既没有头部也没有退出按钮的死态。
        val readableScript = script.parsed
            ?.let { it.timedLines.isNotEmpty() || it.plainText.isNotBlank() } == true
        val reading = readMode && !wide && layout != "big" && readableScript
        androidx.compose.runtime.LaunchedEffect(reading) {
            if (readMode && !reading) readMode = false
        }

        // 侧滑返回按层级恢复（后注册的优先命中）：
        // 阅读模式 → 全页大图 → 图片/播放列表 → 沉浸模式 →（AppRoot 接手：回曲库/详情/后台）
        androidx.activity.compose.BackHandler(enabled = settings.immersive) {
            vm.setImmersive(false)
        }
        androidx.activity.compose.BackHandler(enabled = showImages || showPlaylist) {
            showImages = false
            showPlaylist = false
        }
        androidx.activity.compose.BackHandler(enabled = !wide && layout == "big") {
            vm.setPlayerExpanded(false)
        }
        androidx.activity.compose.BackHandler(enabled = reading) { readMode = false }

        // 头部、内容、控制拆成三段：竖屏上下排，横屏左右排
        // 曲目所属作品：曲目卡的爱心是「作品级」收藏，必须拿到作品对象才能复用曲库那份数据
        val workProject = remember(current.path) { vm.projectOfTrackPath(current) }
        val favorite = remember(workProject, workMetaMap) {
            workProject?.let { vm.isFavorite(it) } == true
        }
        val workCode = workProject?.code?.takeIf { it.isNotBlank() } ?: current.folderName

        // 播放页里也能换封面：和作品详情页「换头图」共用同一套存储（复制一份，不动曲库原图）
        val coverPicker = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.GetContent(),
        ) { uri ->
            val project = workProject
            if (uri != null && project != null) {
                vm.setCustomCoverFromUri(project, uri)
            } else if (uri != null) {
                vm.say("这个作品没有编号也没有路径，无法换封面")
            }
        }

        // 「⋯」与四格「更多」共用同一份动作表：两个入口、一份定义，
        // 抽屉里排成 4 列图标砖，下拉里排成带图标的行。加一项只改这里。
        // 播放倍数不在这张表里：它要一条可加减的滑杆，单独渲染（见 SpeedStepper）。
        val moreGroups: List<Pair<String, List<MoreItem>>> = run {
            val variants = vm.variantsOfCurrent()
            // 「常用」只放高频项，按整行排满、不留孤格：
            // - 无图片时 4 项，排一行 4 列；有图片时加上「查看图片」共 5 项，排一行 5 列
            // - 台本全屏阅读收进「高级与作品管理」（台本卡头本身也有全屏入口）
            // - 定时停止不再重复放这里：走带第 5 格（定时图标）就是它的常驻入口
            // 常用区里内容类操作排在一起（选择台本 / 查看图片），其后是显示与声音开关。
            // 打开子弹层的项不收起抽屉（见 MoreItem.dismissOnClick），关掉子弹层就回到原位。
            val common = buildList {
                if (!isRemote) {
                    add(
                        MoreItem(
                            Icons.Default.Description,
                            "选择台本",
                            dismissOnClick = false,
                            onClick = { showScriptPicker = true },
                        ),
                    )
                }
                if (images.isNotEmpty()) {
                    add(
                        MoreItem(
                            Icons.Default.Image,
                            if (showImages) "切回台本" else "查看图片",
                            selected = showImages,
                            onClick = { showImages = !showImages; showPlaylist = false },
                        ),
                    )
                }
                add(MoreItem(Icons.Default.Subtitles, "桌面歌词", selected = settings.lyricOverlay, onClick = toggleLyricOverlay))
                add(
                    MoreItem(
                        Icons.Default.Brightness6,
                        if (settings.immersive) "退出沉浸模式" else "沉浸模式",
                        selected = settings.immersive,
                        onClick = { vm.setImmersive(!settings.immersive) },
                    ),
                )
                add(
                    MoreItem(
                        Icons.Default.Equalizer,
                        "音效",
                        selected = audioFx.enabled,
                        dismissOnClick = false,
                        onClick = { showAudioFx = true },
                    ),
                )
            }
            val advanced = buildList {
                if (!isRemote) {
                    add(MoreItem(Icons.Default.Save, "写入标签", dismissOnClick = false, onClick = { confirmEmbed = true }))
                }
                if (!wide && readableScript) {
                    add(
                        MoreItem(Icons.Default.MenuBook, "台本全屏阅读", onClick = {
                            showPlaylist = false
                            showImages = false
                            scriptFullV2 = true
                        }),
                    )
                }
                if (!wide && readableScript && images.isNotEmpty()) {
                    add(
                        MoreItem(
                            Icons.Default.Image,
                            "图文并行阅读",
                            onClick = {
                                showPlaylist = false
                                showImages = false
                                vm.setScriptImageParallel(true)
                                scriptFullV2 = true
                            },
                        ),
                    )
                }
                if (workProject != null) {
                    add(
                        MoreItem(
                            Icons.Default.Wallpaper,
                            if (vm.hasCustomCover(workProject)) "换一张封面" else "换封面图",
                            onClick = { coverPicker.launch("image/*") },
                        ),
                    )
                }
                // 查看图片已挪到「常用」区（图片是高频查看项，不该埋在折叠的高级里）
                add(MoreItem(Icons.Default.Info, "作品详细", dismissOnClick = false, onClick = { showWorkInfo = true }))
                if (!isRemote) {
                    add(MoreItem(Icons.Default.Warning, "资源诊断", dismissOnClick = false, onClick = { showDiagnostics = true }))
                }
                add(
                    MoreItem(
                        Icons.Default.Repeat,
                        "A-B 复读",
                        selected = abState.active,
                        dismissOnClick = false,
                        onClick = { abSheet = true },
                    ),
                )
                if (!isRemote) {
                    add(
                        MoreItem(
                            Icons.Default.Tune,
                            "校准",
                            selected = showCalibration,
                            onClick = {
                                if (showCalibration) {
                                    showCalibration = false
                                    legacyExpanded = false
                                } else {
                                    vm.setPlayerExpanded(true)
                                    legacyExpanded = true
                                    showCalibration = true
                                }
                            },
                        ),
                    )
                }
                if (cover != null) {
                    add(MoreItem(Icons.Default.Fullscreen, "全屏看封面", onClick = { coverViewer = true }))
                }
                if (vm.currentIsVideo()) {
                    add(MoreItem(Icons.Default.OpenInFull, "视频全屏", onClick = { vm.setVideoFullscreen(true) }))
                }
                if (variants.size > 1) {
                    vm.variantLabels().forEach { pair ->
                        add(
                            MoreItem(
                                Icons.Default.GraphicEq,
                                "格式 · " + pair.second,
                                selected = pair.first == (activePath ?: variants.first()),
                                onClick = { vm.switchVariant(pair.first) },
                            ),
                        )
                    }
                }
            }
            listOf(
                "常用" to common,
                "高级与作品管理" to advanced,
            )
        }

        // 曲目卡「⋯」那份下拉：一行一项，带图标
        val moreMenu: @Composable (onDone: () -> Unit) -> Unit = { onDone ->
            moreGroups.forEach { (group, items) ->
                MenuLabel(group)
                items.forEach { item ->
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(item.icon, null, Modifier.size(IconSize.sm))
                                Spacer(Modifier.width(Spacing.sm))
                                Text(item.label)
                            }
                        },
                        onClick = { onDone(); item.onClick() },
                    )
                }
                // 下拉里不摆倍速滑杆（宽度不够加减两个按钮），只显示当前倍率并把人送去抽屉
                if (group == "播放") {
                    MenuLabel("播放倍数")
                    DropdownMenuItem(
                        text = { Text("倍率 " + TimeFormat.speed(ui.speed) + "（在「更多」里加减）") },
                        onClick = { onDone(); moreSheet = true },
                    )
                }
            }
        }

        // 远端曲目没有本地作品目录：收藏与「回作品详情」不再给可点入口（书签已支持云端曲目）
        val cardFavoriteAction: (() -> Unit)? = if (isRemote) {
                null
            } else {
                { workProject?.let { vm.setFavorite(it, !favorite) } }
            }
            val cardOpenDetail: (() -> Unit)? = if (isRemote) {
                val remote = remoteTrack
                val target = remote?.let { remoteCloudTarget(it) }
                if (target == null) {
                    null
                } else {
                    {
                        // 云端曲目：关掉播放页 → AppRoot 切到曲库 → 曲库消费意图打开云端详情
                        vm.requestLibrary(LibraryIntent(cloudSource = target.first, cloudId = target.second))
                        onExit()
                    }
                }
            } else {
                {
                    val path = workProject?.path
                    if (path != null) {
                        // 走曲库的跨页通道：关掉播放页后曲库会消费一次 intent 并直接打开详情，
                        // 不依赖「用户自己去列表里翻」。
                        vm.requestLibrary(LibraryIntent(projectPath = path))
                        onExit()
                    } else {
                        vm.say("这一集没有归属作品，无法打开详情")
                    }
                }
            }
        val calibrationStrip: (@Composable () -> Unit) = if (isRemote) {
            {
                RemoteSubtitleStrip(
                    ui = remoteSubtitle,
                    loading = script.loading,
                    error = script.error,
                )
            }
        } else {
            {
                ScriptCalibrationStrip(
                    ui = script,
                    vm = vm,
                    expanded = showCalibration,
                    onToggle = {
                        val next = !showCalibration
                        showCalibration = next
                        if (!next) legacyExpanded = false
                    },
                    onOpenBatch = { batchCalibration = true },
                    onPickScript = { showScriptPicker = true },
                    onCopyOffset = { copyOffsetDialog = true },
                )
            }
        }
        val header: @Composable (Boolean) -> Unit = { bigCover ->
            TrackCard(
                bigCover = bigCover,
                onCoverBounds = { cardCoverRect = it },
                // 全页大图档自己那张封面才是共享元素；本档只在这时候让位，
                // 免得切档时 Crossfade 里两张封面抢同一个 key
                sharedCover = layout != "big",
                track = current,
                cover = cover,
                subtitle = workCode,
                favorite = favorite,
                onToggleFavorite = cardFavoriteAction,
                playing = ui.isPlaying,
                isVideo = vm.currentIsVideo(),
                videoPlayer = vm.playerForView,
                // 参考图里没有独立的「布局」按钮：点封面本身切换，最直觉。
                // 三档循环：紧凑(72dp) → 大封面(132dp，带台词卡) → 全页大图(无台词卡) → 紧凑；
                // 「全页大图」也可以侧滑返回退回大封面档。
                onToggleSize = {
                    vm.setPlayerLayout(
                        when (settings.playerLayout) {
                            "classic" -> "new"
                            "new" -> "big"
                            else -> "classic"
                        },
                    )
                },
                onVideoFullscreen = { vm.setVideoFullscreen(true) },
                onMore = { moreSheet = true },
                onOpenDetail = cardOpenDetail,
                // 本地台本显示匹配/校准信息；远端字幕只展示在线加载状态，不提供本地台本/校准入口
                calibration = calibrationStrip,
            )
        }

        // 「更多」：底部抽屉（分组），曲目卡「⋯」与四格「更多」都开这一个
        if (moreSheet) {
            PlayerMoreSheet(
                onDismiss = { moreSheet = false },
                scrollState = moreScroll,
            ) {
                // 伴睡形态放在抽屉最上面：低频但和「睡前」这件事直接相关
                PrimaryAction(
                    text = "进入伴睡模式",
                    icon = Icons.Default.Bedtime,
                    onClick = {
                        moreSheet = false
                        showCalibration = false
                        sleepMode = true
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                )
                Spacer(Modifier.height(Spacing.xs))
                MoreIconGrid(
                    groups = moreGroups,
                    onDone = { moreSheet = false },
                    collapsibleTitles = setOf("高级与作品管理"),
                    expandedTitles = if (moreAdvancedExpanded) setOf("高级与作品管理") else emptySet(),
                    onToggleCollapsible = { moreAdvancedExpanded = !moreAdvancedExpanded },
                    // 常用区在「有图片可看」时是 5 项：排成一行 5 列，不落单格
                    columnsByTitle = mapOf(
                        "常用" to if (moreGroups.first().second.size == 5) 5 else 4,
                    ),
                    inlineBlocks = mapOf<String, @Composable () -> Unit>(
                        "常用" to {
                            MenuLabel("后退 / 前进 10 秒")
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            ) {
                                com.kiite.player.ui.components.SecondaryAction(
                                    text = "−10 秒",
                                    icon = Icons.Default.Replay10,
                                    onClick = { vm.seekBy(-10_000) },
                                    modifier = Modifier.weight(1f),
                                )
                                com.kiite.player.ui.components.SecondaryAction(
                                    text = "+10 秒",
                                    icon = Icons.Default.Forward10,
                                    onClick = { vm.seekBy(10_000) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            MenuLabel("播放速度")
                            SpeedStepper(
                                speed = ui.speed,
                                onStep = { dir ->
                                    val steps = MainViewModel.SPEED_STEPS
                                    val index = steps.indexOfFirst { it >= ui.speed }
                                        .let { if (it < 0) steps.lastIndex else it }
                                    vm.setSpeed(steps[(index + dir).coerceIn(0, steps.lastIndex)])
                                },
                            )
                        },
                    ),
                )
            }
        }
        if (confirmEmbed && !isRemote) {
            com.kiite.player.ui.components.ConfirmDialog(
                title = "写入标签到音频文件？",
                text = "会把当前台本写进这首音频的内嵌标签（支持 mp3 / flac / m4a）。" +
                    "这会修改原音频文件；首次写入前应用会自动备份原文件，可在「设置 → 台本与标签」里恢复。",
                confirmLabel = "写入",
                onConfirm = {
                    confirmEmbed = false
                    vm.embedCurrent()
                },
                onDismiss = { confirmEmbed = false },
            )
        }
        if (abSheet) {
            AbLoopSheet(vm = vm, abState = abState, onDismiss = { abSheet = false })
        }

        // 作品详细：DLsite 抓到的元信息 + 这条音频自己的实情（文件/体积/时长/台本）
        if (showWorkInfo) {
            WorkInfoSheet(
                dlsite = workProject?.path?.let { vm.dlsiteOf(it) },
                project = workProject,
                track = current,
                remote = if (isRemote) remoteTrack else null,
                remoteSubtitleState = if (isRemote) remoteSubtitle else null,
                onDismiss = { showWorkInfo = false },
            )
        }
        // 音效：与设置页那份共用 AudioFxControls，改完立刻作用于输出
        if (showAudioFx) {
            AudioFxSheet(
                fx = audioFx,
                onApply = vm::applyAudioFx,
                say = vm::say,
                onDismiss = { showAudioFx = false },
            )
        }
        // 播放列表：弹出窗口（覆盖大部分区域），而不是挤在页面里
        if (showAddToQueue) {
            QueueAddDialog(
                vm = vm,
                onDismiss = { showAddToQueue = false },
            )
        }
        if (showBookmarks) {
            BookmarksPanel(vm = vm, onDismiss = { showBookmarks = false })
        }
        if (batchCalibration && !isRemote) {
            ScriptBatchCalibrationDialog(
                ui = script,
                vm = vm,
                onDismiss = { batchCalibration = false },
            )
        }
        if (copyOffsetDialog && !isRemote) {
            ScriptOffsetCopyDialog(
                ui = script,
                vm = vm,
                onDismiss = { copyOffsetDialog = false },
            )
        }
        if (showDiagnostics && !isRemote) {
            ResourceDiagnosticsDialog(
                workName = workProject?.name ?: current.folderName,
                onDismiss = { showDiagnostics = false },
                load = { vm.diagnoseCurrentWork() },
            )
        }
        calibrateLine?.let { idx ->
            if (!isRemote && idx < (script.parsed?.timedLines?.size ?: 0)) {
                ScriptLineCalibrationDialog(
                    ui = script,
                    index = idx,
                    playing = ui.isPlaying,
                    onTogglePlay = { vm.playPause() },
                    vm = vm,
                    onDismiss = { calibrateLine = null },
                )
            }
        }
        // 内容卡换页（台本 / 播放列表 / 图片）原来是同一帧硬切：标题换了、面板也换了，
        // 中间没有任何过渡。这三块都是不透明卡片，交叉淡变不会叠出灰块
        // （整页切换不行，见 MotionTransitions 里的注释），150ms 足够把「换页」讲清楚。
        // B4：阅读位置按「曲目 + 台本来源」存；切换台本后键不同，旧位置不会套到新台本上
        val readingKey = remember(current.path, script.attachment?.scriptPath, script.fromEmbedded) {
            ReadingState.key(current.path, script.attachment?.scriptPath, script.fromEmbedded)
        }
        val savedReading = vm.readingPosition(readingKey)
        val contentKind = when {
            showImages -> 2
            showPlaylist -> 1
            else -> 0
        }
        val scriptContent: @Composable () -> Unit = {
            when {
                script.loading -> {
                    LoadingState(message = if (isRemote) "正在加载在线字幕…" else "正在解析台本…", rows = 4)
                }
                script.parsed != null && !script.parsed!!.isEmpty -> {
                    // 台本框里先给「没中文台本」的 AI 提示（有中文或已是中文则不显示），再显示台词本身
                    Column(Modifier.fillMaxSize()) {
                        if (!isRemote) {
                            ScriptNoChinesePrompt(
                                vm = vm,
                                script = script,
                                aiDoc = aiDocForPrompt,
                                aiTask = aiTaskForPrompt,
                            )
                        }
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            ScriptPanel(
                                parsed = script.parsed!!,
                                positionMs = ui.positionMs,
                                durationMs = ui.durationMs,
                                autoScroll = settings.autoScroll,
                                speed = settings.scrollSpeed,
                                fontScale = settings.scriptFontScale,
                                onSeek = { vm.seekTo(it) },
                                onLongPressLine = { if (!isRemote) calibrateLine = it },
                                // 只在当前这一集里找，别集的行号没有意义；云端字幕同样支持逐句书签
                                bookmarkedLines = bookmarkedLines,
                                onToggleLineBookmark = { vm.toggleLineBookmark(it) },
                                allowLineActions = true,
                                lineHeightScale = settings.scriptLineHeight,
                                fontFamily = when (settings.scriptFontFamily) {
                                    "serif" -> FontFamily.Serif
                                    "mono" -> FontFamily.Monospace
                                    else -> FontFamily.SansSerif
                                },
                                theme = ScriptReadTheme.of(settings.scriptTheme),
                                readingKey = readingKey,
                                savedReading = savedReading,
                                onSaveReading = { vm.saveReadingPosition(it) },
                            )
                        }
                    }
                }
                else -> {
                    // 台本空态：本地给出「AI 生成字幕 / 选择已有台本 / 字幕与 AI 设置」出路；远端只提示无字幕，加载失败时允许重试
                    Column(
                        Modifier.fillMaxSize().padding(Spacing.xl),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            script.error ?: if (isRemote) "本曲没有在线字幕" else "还没有台本",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(Spacing.md))
                        if (isRemote) {
                            if (script.error != null) {
                                PrimaryAction(
                                    text = "重新加载字幕",
                                    onClick = { vm.retryRemoteSubtitle() },
                                    icon = Icons.Default.Refresh,
                                )
                            }
                        } else {
                            ScriptNoScriptAiActions(
                                vm = vm,
                                aiTask = aiTaskForPrompt,
                                onPickScript = { showScriptPicker = true },
                            )
                        }
                    }
                }
            }
        }
        // B5：阅读模式且开启图文并行时，台本与图片同屏（上：台本 / 下：图片，中间分隔条调比例）
        val parallelReading = reading && settings.scriptImageParallel && images.isNotEmpty()
        val content: @Composable () -> Unit = {
            if (parallelReading) {
                ParallelReadingSplit(
                    images = images,
                    imageIndex = ParallelLayout.clampIndex(parallelImageIndex, images.size),
                    onImageIndex = { parallelImageIndex = it },
                    onOpenImage = { viewerIndex = it },
                    ratio = settings.scriptImageSplitRatio,
                    onRatioChange = { vm.setScriptImageSplitRatio(it) },
                ) { scriptContent() }
            } else {
                // 面板切换走 panelMorph（同框内按方向翻页）：以前是 Crossfade 纯淡，
                // 两张内容同时半透明，卡片底色又透，观感是「一块灰」而不是「翻页」。
                androidx.compose.animation.AnimatedContent(
                    targetState = contentKind,
                    transitionSpec = { panelMorph(targetState > initialState) },
                    label = "playerContent",
                ) { kind ->
                    when {
                        kind == 2 -> {
                            ImagePanel(images) { viewerIndex = it }
                        }
                        // 播放列表不再是弹窗：和新布局的其他内容一样，在这张卡里显示，
                        // 少一层「遮挡整个播放页」的界面，也少一个关闭按钮
                        kind == 1 -> {
                            PlaylistPanel(
                                coverage = scriptAction.states,
                                playlist = playlist,
                                currentPath = playlist.getOrNull(vm.currentPlaylistIndex())?.queueId.orEmpty(),
                                autoScroll = settings.playlistAutoScroll,
                                onPick = { playlist.getOrNull(it)?.let { t -> vm.playFromPlaylist(t.queueId) } },
                                onRemove = { playlist.getOrNull(it)?.let { t -> vm.queueRemove(t.queueId) } },
                                onMoveTo = { path, to -> vm.queueMoveTo(path, to) },
                            )
                        }
                        else -> scriptContent()
                    }
                }
            }
        }
        val controls: @Composable () -> Unit = {
            PlayerControls(
                isPlaying = ui.isPlaying,
                tint = coverTint,
                positionMs = ui.positionMs,
                durationMs = ui.durationMs,
                onSeekTo = { vm.seekTo(it) },
                onToggle = { vm.playPause() },
                onPrev = { vm.previous() },
                onNext = { vm.next() },
                sleepState = sleepState,
                fadeMs = vm.sleepFadeMs,
                onSetSleep = { vm.setSleepDuration(it) },
                onStopAfterTrack = { vm.setSleepStopAtTrackEnd() },
                onStopAfterWork = { vm.setSleepStopAtWorkEnd() },
                onClearSleep = { vm.clearSleepTimer() },
                onCycleFade = {
                    val opts = com.kiite.player.playback.SleepMath.FADE_OPTIONS_MS
                    val i = opts.indexOf(vm.sleepFadeMs).let { if (it < 0) 0 else it }
                    vm.setSleepFade(opts[(i + 1) % opts.size])
                },
                playMode = playMode,
                onCyclePlayMode = { vm.cyclePlayMode() },
                bookmarkCount = com.kiite.player.core.BookmarkMath.ofTrack(bookmarks, current.path).size,
                bookmarkMarks = com.kiite.player.core.BookmarkMath.ofTrack(bookmarks, current.path)
                    .map {
                        if (ui.durationMs > 0) (it.positionMs.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f
                    },
                showBookmarkButton = true,
                onOpenBookmarks = { showBookmarks = true },
            )
        }

        // 四格快捷入口（参考图第二块）：谁在被看谁高亮
        val quickActions: @Composable () -> Unit = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.itemGap)
                    .clip(asmrShape(Radius.xl))
                    .background(asmrRowColor()),
            ) {
                QuickAction(
                    icon = Icons.Default.PlaylistPlay,
                    label = "播放列表",
                    active = showPlaylist,
                    onClick = { showPlaylist = true; showImages = false },
                    modifier = Modifier.weight(1f),
                )
                QuickAction(
                    icon = Icons.Default.MenuBook,
                    label = "查看台本",
                    active = !showPlaylist && !showImages,
                    onClick = {
                        showPlaylist = false
                        showImages = false
                        vm.setPlayerExpanded(true)
                        scriptFullV2 = true
                    },
                    modifier = Modifier.weight(1f),
                )
                QuickAction(
                    icon = Icons.Default.Subtitles,
                    label = "桌面歌词",
                    active = settings.lyricOverlay,
                    onClick = toggleLyricOverlay,
                    modifier = Modifier.weight(1f),
                )
                QuickAction(
                    icon = Icons.Default.MoreHoriz,
                    label = "更多",
                    active = false,
                    onClick = { moreSheet = true },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 进页节奏：四格 (40ms) 与走带 (80ms) 各自比封面晚半拍落位。
        // 包一层而不是改两个 lambda 的实现，是为了保持「定义」与「进页节奏」分开 ——
        // 布局分支里仍然只认 controls / quickActions 这两个名字。
        val arrivingControls: @Composable () -> Unit = { StaggerIn(delayMs = 80) { controls() } }
        val arrivingQuickActions: @Composable () -> Unit = { StaggerIn(delayMs = 40) { quickActions() } }

        // 台本 / 播放列表 / 图片 共用一张卡：标题跟着内容走，圆角只包一层
        val contentTitle = when {
            showImages -> "图片 " + images.size
            showPlaylist -> "播放列表 " + playlist.size
            else -> "台本"
        }
        val contentCard: @Composable () -> Unit = {
            // 放大时「同一张卡在长大」：外扩边距收窄、圆角略收、卡头换成阅读条。
            // 不能换分支重画，否则 ScriptPanel 会重挂，滚动位置与当前句全丢。
            val inset by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (reading) Spacing.xs else Spacing.lg,
                animationSpec = Motion.standard(Motion.MEDIUM),
                label = "cardInset",
            )
            val corner by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (reading) Radius.md else Radius.xl,
                animationSpec = Motion.standard(Motion.MEDIUM),
                label = "cardCorner",
            )
            ScriptCard(
                title = contentTitle,
                inset = inset,
                corner = corner,
                footer = if (reading) {
                    {
                        ReadThinBar(
                            positionMs = ui.positionMs,
                            durationMs = ui.durationMs,
                            playing = ui.isPlaying,
                            onToggle = { vm.playPause() },
                            onPrev = { vm.previous() },
                            onNext = { vm.next() },
                        )
                    }
                } else {
                    null
                },
                header = if (reading) {
                    {
                        ReadModeBar(
                            title = current.baseName,
                            positionMs = ui.positionMs,
                            durationMs = ui.durationMs,
                            playing = ui.isPlaying,
                            onToggle = { vm.playPause() },
                            onExit = { readMode = false },
                            hasImages = images.isNotEmpty(),
                            imageParallel = settings.scriptImageParallel,
                            onToggleImages = { vm.setScriptImageParallel(!settings.scriptImageParallel) },
                        )
                    }
                } else {
                    null
                },
                trailing = when {
                    showPlaylist -> {
                        {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // 播放列表此时占满整页，四格被收起：留一个回台本的出口
                                IconButton(
                                    onClick = { showPlaylist = false },
                                    modifier = Modifier.size(ControlSize.inline),
                                ) {
                                    Icon(
                                        Icons.Default.MenuBook,
                                        "回到台本",
                                        Modifier.size(IconSize.sm),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = { vm.queueReset() }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.sm)) { Text("重置") }
                                TextButton(onClick = { showAddToQueue = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.sm)) { Text("＋ 加入") }
                            }
                        }
                    }
                    showImages -> {
                        {
                            // 图片墙（2.6.2 样式）：留一个回台本的出口，行为与播放列表卡一致
                            IconButton(
                                onClick = { showImages = false },
                                modifier = Modifier.size(ControlSize.inline),
                            ) {
                                Icon(
                                    Icons.Default.MenuBook,
                                    "回到台本",
                                    Modifier.size(IconSize.sm),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    !showImages && script.parsed != null -> {
                        {
                            // 台本放大就放在台本卡自己头上：功能长在它作用的那块内容旁边。
                            // 匹配日志不再挂在这里，统一收进曲目卡底部的状态胶囊。
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!wide && layout != "big" && readableScript) {
                                    IconButton(
                                        onClick = { readMode = true },
                                        modifier = Modifier.size(ControlSize.inline),
                                    ) {
                                        Icon(
                                            Icons.Default.OpenInFull,
                                            "台本全屏阅读",
                                            Modifier.size(IconSize.sm),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    else -> null
                },
            ) {
                content()
            }
        }

        // ── 页面外壳（横竖两分支共用）──────────────────────────────────────────
        //
        // 顶栏收口原先只写在 else（竖屏）分支里，于是横屏进播放页后 chromeHidden 一直是
        // false：「曲库」顶栏留在最上面，压着左栏的曲目卡，看着像两个页面叠着。
        // 现在提到分支之前 —— 横屏固定收（播放页自带左上角那颗 ⌄），竖屏仍按档位收。
        val canCollapse = !expanded && !reading && !showImages
        val open = expanded || !canCollapse
        // 竖屏展开态在「界面风格=大封面」时使用 v2 主界面；紧凑 / 全页大图继续走旧卡片。
        // 校准等旧卡片功能临时置 legacyExpanded=true；台本全文 / 作品详情是 v2 的整页舞台。
        // 展开态统一走原来的大封面卡片分支；V2 页面停用，只保留全屏台本页
        val showMainV2 = false
        val showV2Stage = false
        val v2FullStage = !wide && scriptFullV2
        androidx.compose.runtime.LaunchedEffect(expanded) {
            if (!expanded) legacyExpanded = false
        }
        androidx.compose.runtime.LaunchedEffect(open, reading, wide, v2FullStage) {
            // v2 整页舞台（主界面/台本全文/作品详情）自己画顶栏，同时隐藏 AppRoot 的全局顶栏与 ⌄
            vm.setReaderMode(reading || v2FullStage)
            when {
                // 横屏没有档位之分：进来就收，硬切也不影响观感（顶栏本来就不是横屏的出口）
                wide -> vm.setChromeHidden(true)
                reading -> {
                    // 全屏阅读自己有退出/播放条：再留一条全局顶栏就是白白吃掉 ~48dp，
                    // 卡片只能从顶栏底下开始，长台本顶部看着一大块空。
                    vm.setChromeHidden(true)
                }
                open -> vm.setChromeHidden(false)
                else -> {
                    // 等曲库淡干净再收：转场开头那 90ms 曲库还在屏幕上，
                    // 那一刻把它的顶栏/导航栏抽走，比晚一点收难看得多。
                    val stretch = coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor ?: 1f
                    kotlinx.coroutines.delay((Motion.ms(Motion.FLASH) * stretch).toLong())
                    vm.setChromeHidden(true)
                }
            }
        }
        // 进入播放页前的 chrome 状态：从云端详情页的迷你条进来时它是隐藏的，
        // 退出播放页要还原成进入前的状态，而不是无条件显示顶栏。
        val chromeHiddenBeforePlayer = remember { vm.chromeHidden.value }
        androidx.compose.runtime.DisposableEffect(Unit) {
            onDispose {
                vm.setChromeHidden(chromeHiddenBeforePlayer || vm.miniBarOverlay.value)
                vm.setReaderMode(false)
            }
        }

        if (wide) {
            // 横屏双栏：左 = 曲目卡 + 快捷入口 + 控制，右 = 台本 / 播放列表 / 图片
            //
            // 这一层必须**自带不透明底**。播放页在 AppRoot 里是 `if (playerOpen)` 的叠层，
            // 下层曲库仍在组合、仍在绘制（那是为了「封面从迷你条长出来」那几帧背后能看见主页）。
            // 竖屏靠整页封面 + 纸面卡片把它盖住，横屏此前一层底都没有 —— 左栏中间那条空带里
            // 透出来的作品卡、「已匹配台本」胶囊全是下层的曲库，不是错位。
            // 底必须是实色 `background`，不能借卡片那档半透明纸面：用户把透明度调低时仍会透。
            val density = LocalDensity.current
            // 底部让位按**播放页自己**的口径算：系统导航条 + 一格呼吸。
            // 不能读 LocalBottomBarInset —— 播放页打开时 showFloatingBar=false，
            // 那个值恒为 0（它算的是曲库悬浮栏），拿它算走带会直接顶到手势条上。
            val bottomPad = with(density) {
                WindowInsets.navigationBars.getBottom(this).toDp()
            } + Spacing.md
            // 沉浸模式下 topBarReserve 是 0，可左上那颗 ⌄ 还在（它跟着系统栏 inset 走，
            // 沉浸时 inset 也是 0）：不补这一格，横屏封面左上角正好被它压住。
            val topPad = if (settings.immersive) ControlSize.bar + Spacing.sm else topBarReserve
            // 进场：横屏以前是硬切。一次「淡入 + 8dp 上浮」就够 —— 不搬竖屏那套 morph，
            // 它靠整页每帧重绘换连贯感，横屏没有「从迷你条长出来」这个起点。
            val enter = remember { Animatable(0f) }
            LaunchedEffect(Unit) { enter.animateTo(1f, Motion.enter(Motion.SHORT)) }
            val risePx = with(density) { Spacing.sm.toPx() }
            val upperScroll = rememberScrollState()

            Box(
                Modifier
                    .fillMaxSize()
                    // graphicsLayer 在 background 之前：整页（连底色一起）淡入，
                    // 反过来写的话底色在图层外面，会先「啪」地出现再淡内容。
                    .graphicsLayer {
                        alpha = enter.value
                        translationY = (1f - enter.value) * risePx
                    }
                    .background(MaterialTheme.colorScheme.background)
                    // 横屏挖孔可能在侧边，两栏不许骑上去（上下由 topPad / bottomPad 自己让）
                    .windowInsetsPadding(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
                    ),
            ) {
                // 空白区点击拦截：只吃事件、不画东西，铺在内容**之下**。
                // 没有这一层，点左栏中间那条空带会落到下层曲库的列表上（换作品 / 开详情），
                // 用户感知就是「点播放页乱跳」。先组合 = 在下面，曲目卡 / 四格 / 走带 /
                // 台本仍然先收到事件。
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } })

                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(top = topPad, bottom = bottomPad)
                        .padding(horizontal = Spacing.md),
                ) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        // 上半（曲目卡）在极矮的横屏里可以滚；走带钉在底部不参与滚动 ——
                        // 两者加起来超出一屏时，被切掉的会是走带，那是最该看见的一块。
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .then(
                                    if (tightHeight) {
                                        Modifier.verticalScroll(upperScroll)
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                header(!tightHeight && layout != "classic")
                            }
                        }
                        arrivingControls()
                    }
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .padding(horizontal = Spacing.sm)
                            .width(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = Spacing.itemGap)) {
                            contentCard()
                        }
                        // 四格快捷入口放在**右栏底部**，不跟左栏的曲目卡 + 走带挤在同一列。
                        //
                        // 量过一次：横屏手机可用高度只有 ~300dp，而曲目卡（紧凑档带台本校准条）
                        // ~152dp、四格 ~54dp、走带 ~122dp，三段加起来 328dp —— 放不下。挤的结果
                        // 要么是走带被切（改之前就是这样），要么是四格被挤到滚动区外看不见。
                        // 摆在这里还有语义上的理由：播放列表 / 查看台本切换的正是这张卡的内容，
                        // 四格贴在它底下，比挂在左栏更靠近它作用的对象。
                        arrivingQuickActions()
                    }
                }
            }
        } else {
            // BoxWithConstraints 的作用域在 Column/Crossfade 里会被后加的接收者挤掉，先存下来
            val pageW = maxWidth
            val pageH = maxHeight
            // ── 播放页两档：折叠（沉浸封面 + 底部卡片）/ 展开（完整布局）──────────────
            //
            // 折叠态**不是另一套界面**：它就是把这同一张卡片压矮。卡片里的内容一件都不换
            // （曲目卡、四格、台本、走带都是同一批实例），压矮之后台本卡那一格 weight(1f)
            // 自然拿到 0 高度，于是「上滑 = 卡片长高」—— 尺寸、圆角、底色连续，内容位置也
            // 连续，没有第二套布局要维护。这一点和 2.5.5 那轮「两张页面交叉淡变叠成灰块」
            // 是同一个教训：能用同一批元素连续变化，就别拿两套内容去淡入淡出。
            //
            // 全页大图档、阅读模式、播放列表 / 图片都强制展开：它们要整页高度，
            // 折叠态没有它们的落点 —— 折叠时点「播放列表」只把四格收起来、面板拿到
            // 0 高度，屏幕上什么也没变，用户看到的就是「点了没反应」。
            // canCollapse / open / 顶栏收口都提到分支之前了：横屏也要收顶栏，
            // 那两个 effect 不能再留在这一支里（见上方「页面外壳」）。
            if (!showV2Stage) {
            val density = LocalDensity.current
            val sheetScope = rememberCoroutineScope()
            val pageHpx = with(density) { pageH.toPx() }
            // 阅读模式收起了全局顶栏，卡片就顶到屏幕最上沿（状态栏那格由
            // ReadModeBar 自己让出）。仍按原来那条留白算，放大后就多一条空带。
            val topReservePx = with(density) {
                (if (reading) 0.dp else topBarReserve).toPx()
            }
            // 卡片顶角的像素值：`Radius` 是 @Composable 读的，绘制相里读不到，必须在这里取一次。
            val sheetCornerPx = with(density) { Radius.xxl.toPx() }
            // 迷你条那颗胶囊的圆角（Radius.xl）：变形起点用它，绘制相里同样只能提前取。
            val barCornerPx = with(density) { Radius.xl.toPx() }
            val navInsetPx = WindowInsets.navigationBars.getBottom(density)
            val navInsetDp = with(density) { navInsetPx.toDp() }

            // 卡片里「固定那几块」的实测高度：抓手 + （曲目卡 + 四格） + 走带。
            // 不写死常量：曲目卡底下挂着台本匹配条（有台本才出现）、字号随系统缩放变、
            // 走带上那行按钮的字也会变。写死 328dp 的实测后果是「走带被卡片下沿切掉」。
            //
            // 头部与抓手是**会整块隐藏**的（阅读模式 / 播放列表 / 展开态）。高度必须量在
            // AnimatedVisibility 自己身上：量在里面那个 Box 上，节点退出组合后最后那次
            // 尺寸就留在状态里，卡片会一直以为那几百 dp 还在 —— 表现为「面板下面空一大块」。
            var gripPx by remember { mutableIntStateOf(0) }
            var topBlockPx by remember { mutableIntStateOf(0) }
            var controlsPx by remember { mutableIntStateOf(0) }
            var quickActionsPx by remember { mutableIntStateOf(0) }
            var heroCollapsedPx by remember { mutableIntStateOf(0) }
            var heroExpandedPx by remember { mutableIntStateOf(0) }

            /**
             * 唯一的动画量：0 = 折叠，1 = 展开。
             *
             * 卡片高度、台本卡高度、圆角、底色、背景遮罩**全部**由它算出来，
             * 不存在「目标值 ↔ 测量值」两个来源互相追的问题 —— 之前用
             * 「实测高度当目标」吃过一次亏：实测值在进页动画里每帧都变，把目标塞进
             * LaunchedEffect 的 key 就是每帧重启动画，表现是持续掉帧甚至 ANR。
             *
             * 它在组合阶段是**不许读**的：读一次就是整页重组一次。所有消费点都写在
             * layout / draw / graphicsLayer 的 lambda 里（绘制相位读 State 只重绘）。
             */
            val progress = remember { Animatable(if (open) 1f else 0f) }
            androidx.compose.runtime.LaunchedEffect(open) {
                progress.animateTo(if (open) 1f else 0f, Motion.settle())
            }
            val progressOf: () -> Float = { progress.value }

            /**
             * 把播放页这一层收下去的进度（0 = 停在原位，1 = 整页推到屏幕外）。
             *
             * 半屏往下滑就是它在跟手：整页（封面底图 + 卡片）一起往下走，曲库从底下露出来
             * —— 这就是「播放页在主页更上面一层」的手感。松手过线才真的 `onExit`，
             * 没过线回弹原位，半屏不会被拖丢。
             */
            val dismissed = remember { Animatable(0f) }

            /**
             * 进场变形：0 = 迷你条那一格，1 = 这一档的正常尺寸。
             *
             * 以前进播放页是「整页从屏幕下沿推上来」+ 迷你条淡出：那是两件事同时发生，
             * 眼睛读到的是「条消失了、另一页滑进来」。参考那种连贯感是**同一个容器**
             * 从迷你条那一格长到半屏（再长到全屏）—— 高度、圆角、封面尺寸一路连续，
             * 底色/背景只是跟着变浓。所以这里不再依赖页面的进场动画，页面一挂上就从 0 开始长。
             */
            val morph = remember { Animatable(0f) }
            // 手指拖多远，卡片就长多少：位移直接换算成 morph。
            //
            // 分母取「迷你条顶边 → 半屏卡片顶边」这段距离的近似值（约 0.44 屏高）。
            // 不精确没关系 —— 它决定的是「跟手的比例」，松手之后由补间补齐到 1。
            val liftTravelPx = (pageHpx * 0.44f).coerceAtLeast(1f)
            val liftRatioOf: () -> Float = { (-liftPx() / liftTravelPx).coerceIn(0f, 0.95f) }
            LaunchedEffect(liftActive) {
                if (liftActive) {
                    // 跟手阶段：每一格位移都直接落成卡片尺寸，既不补间也不回弹
                    androidx.compose.runtime.snapshotFlow { liftRatioOf() }
                        .collect { ratio -> morph.snapTo(ratio) }
                } else {
                    // 松手（或者点一下进来的常规进场）：从当前值补到 1。
                    // 时长按剩余距离算，拖到一半松手不会又从头跑满 400ms。
                    val remain = (1f - morph.value).coerceIn(0.15f, 1f)
                    val stretch = coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor ?: 1f
                    morph.animateTo(
                        1f,
                        Motion.enter<Float>((Motion.LONG * remain / stretch).toInt()),
                    )
                }
            }
            val morphOf: () -> Float = { morph.value }

            /**
             * 卡片内容在变形里的两段透明度。
             *
             * 卡片是从底下往上长的，而内容是按底边对齐排的：长到一半时，卡片的顶边
             * 正好横切过封面和标题 —— 抓帧里就是「半个封面 + 标题被削掉一截」，比硬切还难看。
             * 所以前半程先让「迷你条原样」占着（它是完整的、和主页那颗一模一样），
             * 等卡片长得够高，两边再快速交接：容器一直在长，内容只换一次，不出现切边。
             *
             * 拖拽起手（liftDriven）时交接点再往后推：手指压在屏幕上时，卡片要一路跟手长高，
             * 这个阶段只有封面飞进来、纸面是空的，比内容半透明地在底边对齐处晃更干净。
             */
            val contentFrom = if (liftDriven) 0.80f else 0.45f
            val contentSpan = 1f - contentFrom
            val cardContentAlphaOf: () -> Float = { ((morph.value - contentFrom) / contentSpan).coerceIn(0f, 1f) }
            val barSnapAlphaOf: () -> Float = {
                val end = if (liftDriven) contentFrom else 0.72f
                (1f - (morph.value - (end - 0.30f)) / 0.30f).coerceIn(0f, 1f)
            }

            // 折叠态的 ⌄ 等卡片长到位再出现（见下面 AnimatedVisibility 的注释）。
            // 用「等一段时间」而不是读 morph.value：读它会让整页每帧重组一次。
            var exitButtonReady by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                val stretch = coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor ?: 1f
                kotlinx.coroutines.delay((Motion.ms(Motion.LONG) * 0.78f * stretch).toLong())
                exitButtonReady = true
            }

            /** 收下去：整页往下走出屏幕，走完再告诉外面「这一层关了」。 */
            val closeNow: () -> Unit = {
                sheetScope.launch {
                    dismissed.animateTo(1f, Motion.settle())
                    onExit()
                }
            }

            // 顶栏 ⌄ / 系统返回发来的关闭令牌：只在**变化**时响应。
            // 不能用 `if (closeSignal > 0)`：令牌是 rememberSaveable，重开播放页时它还是旧值，
            // 一进页面就会立刻自己关掉。
            var seenClose by remember { mutableIntStateOf(closeSignal) }
            LaunchedEffect(closeSignal) {
                if (closeSignal != seenClose) {
                    seenClose = closeSignal
                    closeNow()
                }
            }

            // 拖回起点附近的取消：退回迷你条那一格再退出（不能硬切，那样条会「啪」地跳回来）
            var seenLiftCancel by remember { mutableIntStateOf(liftCancel) }
            LaunchedEffect(liftCancel) {
                if (liftCancel != seenLiftCancel) {
                    seenLiftCancel = liftCancel
                    morph.animateTo(0f, Motion.exit(Motion.MEDIUM))
                    onExit()
                }
            }

            // 返回键先收卡片，再收这一层：和阅读模式 / 全页大图同一套层级顺序。
            // 播放列表 / 图片展开时不抢（那两层的返回键注册得更早，语义也更靠前）。
            androidx.activity.compose.BackHandler(
                enabled = canCollapse && !showPlaylist && !showImages,
            ) {
                // 展开态先折回半屏；已经在半屏就整层收下去 —— 播放页是盖在上面的一层，
                // 返回键的语义是「退一层」，不是「跳回曲库」（后者会把它硬切掉）。
                if (open) vm.setPlayerExpanded(false) else closeNow()
            }

            /**
             * 底部让位：折叠 = 手势条；展开 = 手势条 + 悬浮导航胶囊那一格。
             *
             * 展开态那一格**不读 `LocalBottomBarInset`**，用常量算：胶囊高度是固定的
             * （`RootDim.height54` + 两个间距 + `Spacing.md`），而这个环境里的 inset
             * 在「从曲库切回播放页」那一刻是 0（底栏刚重新进场、还没量到高度），
             * 布局拿到 0 的后果就是走带被顶到导航栏后面 —— 实测踩过两次。
             * 常量不会错位到那个程度，代价是胶囊换高度时要同步改这里。
             */
            /**
             * 底部让位：手势条 + 一小格呼吸（折叠/展开同一个值）。
             *
             * 以前展开态要额外让出 78dp 给悬浮导航胶囊 —— 播放页底栏撤掉之后（入口改成
             * 迷你条 → 半屏 → 上滑全屏，出口是左上角返回键），再让就是白白空一条；
             * 真机抓图里走带被胶囊压掉一条边，也是这一格算重了的缘故。
             *
             * 仍按常量算、不读 `LocalBottomBarInset`：那个值在「从曲库切回播放页」
             * 那一刻是 0（底栏刚重新进场、还没量到高度），布局拿到 0 会把走带顶到
             * 导航栏后面 —— 这个坑踩过两次（见 HANDOVER）。
             */
            val navInsetState = androidx.compose.runtime.rememberUpdatedState(navInsetDp)
            val bottomBreathPx = with(density) { PlayerDim.sheetBottomBreath.toPx() }
            val padOf: () -> Int = {
                val nav = with(density) { navInsetState.value.toPx() }.roundToInt()
                (nav + bottomBreathPx.roundToInt()).coerceIn(0, pageHpx.roundToInt())
            }

            /** 固定块高度之和（当前档位下实测）。 */
            val fixedOf: () -> Int = { gripPx + topBlockPx + controlsPx }
            // 大封面页封面的边长：宽度与可用高度取小（原来由 weight 布局里的 BoxWithConstraints 算，
            // 现在整块内容由 progress 连续驱动，这里直接按屏幕高度算）
            val pageWpx = with(density) { pageW.toPx() }
            val heroArtSize = with(density) {
                val availH = (
                    pageHpx - topReservePx - padOf().toFloat() - quickActionsPx - controlsPx
                    ).coerceAtLeast(0f)
                val byH = availH - (PlayerDim.bigTitleReserve + PlayerDim.bigScriptReserve + Spacing.sm * 2).toPx()
                val byW = pageWpx - (Spacing.lg * 2 + PlayerDim.box48).toPx()
                minOf(byH, byW).coerceAtLeast(PlayerDim.box132.toPx()).toDp()
            }

            val scheme = MaterialTheme.colorScheme
            // 播放页自己的磨砂源：只有「全屏封面」这一层被采集。
            // 不借用全局 LocalHazeState —— 那一份的源是整个页面内容，卡片在里面取用就是自己糊自己。
            val pageHaze = remember { HazeState() }
            // 玻璃皮肤的卡片要更透：底下那层封面被糊掉了，透出来才有玻璃感。
            // 展开态也一样透 —— 整页玻璃靠的就是这一层透出封面的底纹。
            // 别的皮肤（明快 / 经典）没有模糊，仍然用接近不透明的底，保证字清楚。
            // 液态玻璃档再让一档（0.60）：白高光要在「有颜色的底」上才看得见，
            // 底色太白时高光、边缘光全部消失，最后只剩一块白板。
            // 深色再透一点（0.50）：黑底玻璃如果太实，封面颜色一点也透不上来，
            // 观感从「烟熏玻璃」退化成「一块黑纸」。
            val glassy = LocalEditorial.current && LocalLiveBlur.current
            val liquid = LocalLiquidGlass.current.enabled
            val dark = scheme.background.luminance() < 0.5f
            // 液态档：浅色 0.56 / 深色 0.50。非液态档保持改动前的 0.62 / 0.70 ——
            // 「关掉液态玻璃」应该是回到旧观感，不是换一套透明度。
            val liquidAlpha = if (dark) 0.50f else 0.56f
            val collapsedColor = scheme.surface.copy(
                alpha = when {
                    !glassy -> 0.86f
                    liquid -> liquidAlpha
                    else -> 0.62f
                },
            )
            val expandedColor = scheme.background.copy(
                alpha = when {
                    !glassy -> 1f
                    liquid -> liquidAlpha
                    else -> 0.70f
                },
            )
            val cardPath = remember { androidx.compose.ui.graphics.Path() }
            /**
             * 半屏 ↔ 大封面页的拖拽行程：卡片顶边从折叠高度长到全页要往上走多少像素。
             * 手指上滑 dy 像素，progress 就 +dy/travel —— 卡片顶边严格跟手，松手再补间。
             */
            val expandTravelPx: () -> Float = {
                val collapsedCardH = gripPx + heroCollapsedPx + quickActionsPx + controlsPx
                (pageHpx - topReservePx - padOf() - collapsedCardH).coerceAtLeast(pageHpx * 0.25f)
            }
            val dragState = rememberDraggableState { delta ->
                if (!wide && !reading) {
                    val cur = progress.value
                    if (delta < 0f) {
                        // 上滑：驱动展开进度（跟手放大），到顶为止
                        if (!expanded && cur < 1f) {
                            val next = (cur - delta / expandTravelPx()).coerceIn(0f, 1f)
                            sheetScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                progress.snapTo(next)
                            }
                        }
                    } else if (delta > 0f) {
                        if (cur > 0f) {
                            // 大封面/展开中下滑：驱动收起进度（跟手缩小）
                            val next = (cur - delta / expandTravelPx()).coerceIn(0f, 1f)
                            sheetScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                progress.snapTo(next)
                            }
                        } else if (!expanded) {
                            // 折叠态继续下滑：整页往下退出（原有逻辑）
                            sheetScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                                dismissed.snapTo((dismissed.value + delta / pageHpx).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
            val settle: (Float) -> Unit = { velocity ->
                if (expanded) {
                    // 大封面页松手：收起过线（或甩得够快）→ 动画收成半屏；否则弹回大封面
                    if (progress.value < 0.72f || velocity > 900f) {
                        vm.setPlayerExpanded(false)
                    } else if (progress.value < 1f) {
                        sheetScope.launch { progress.animateTo(1f, Motion.settle()) }
                    }
                } else if (progress.value > 0f) {
                    // 半屏上滑松手：过线（或上甩够快）→ 动画长成大封面；否则弹回折叠卡片
                    if (progress.value > 0.28f || velocity < -900f) {
                        vm.setPlayerExpanded(true)
                    } else {
                        sheetScope.launch { progress.animateTo(0f, Motion.settle()) }
                    }
                } else if (dismissed.value > 0f) {
                    // 半屏继续下滑：过两成屏高就收下去
                    if (dismissed.value > 0.22f) {
                        sheetScope.launch {
                            dismissed.animateTo(1f, Motion.settle())
                            onExit()
                        }
                    } else {
                        sheetScope.launch { dismissed.animateTo(0f, Motion.settle()) }
                    }
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    // 收下去的手感：整页跟着手指走。写在 graphicsLayer 里（绘制相位读 State），
                    // 拖动逐帧变的只有这一层的位移，页面内部不重排。
                    .graphicsLayer {
                        translationY = dismissed.value * size.height
                    },
            ) {
                // 1) 背景：全屏封面 + 底部压暗。展开后卡片不透明，它自然被完全盖住。
                //    封面同时是播放页的磨砂源：卡片上那层玻璃糊的就是它。
                //    进场时它跟着 morph 淡入 —— 迷你条那一格是 0，背后还是主页本身，
                //    所以「卡片长大」的那几帧看到的是主页，不是一块突然出现的整屏封面。
                //
                //    收下去时它**不跟着卡片一起下沉**：整页那层有 translationY，
                //    这里用同一个量反向抵消，封面就留在原地淡出 + 起雾 ——
                //    否则整块图跟卡片一起往下滑，最后一条硬边扫过整个屏幕，很生硬。
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // 全部在绘制相位读：逐帧变的只有这一层的位移/透明度/雾化，
                            // 页面内部不重组（这页元素多，重组一次就是一帧卡）。
                            val fade = dismissed.value.coerceIn(0f, 1f)
                            translationY = -fade * size.height
                            alpha = morphOf() * (1f - fade * 0.85f)
                            renderEffect = if (
                                fade > 0.01f &&
                                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
                            ) {
                                // 22dp 封顶：再糊下去封面就成了一块纯色，反而看不出「在退场」
                                val r = fade * PlayerDim.bgFadeBlur.toPx()
                                android.graphics.RenderEffect.createBlurEffect(
                                    r, r, android.graphics.Shader.TileMode.CLAMP,
                                ).asComposeRenderEffect()
                            } else {
                                null
                            }
                        }
                        .hazeSource(pageHaze),
                ) {
                    PlayerArtwork(cover = cover, progress = progressOf, tint = coverTint)
                }
                // 雾化那一层：收下去的最后一程，封面先化成一片底色，再整层退场。
                // 用底色而不是黑色遮罩：这里是「淡出」，不是「压暗」。
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val fade = dismissed.value.coerceIn(0f, 1f)
                            alpha = fade * fade
                        }
                        .background(MaterialTheme.colorScheme.background),
                )

                // 2) 出口 ⌄ 不在这里画：它被下面那条「卡上沿补色带」刷掉过。
                //    位置、层级、可见性都由 AppRoot 在页面之上那一层负责（见那边的注释），
                //    两档共用同一颗，进出两档时按钮不会换位置、也不会出现两颗。

                // 3) 卡片本体。
                //
                // 布局高度恒定 = 整页，卡片的「多高」只体现在绘制阶段的裁剪上。
                // 这一点是被实测逼出来的：先按折叠高度去限制 Column，走带（最后一个孩子）
                // 拿不到足够约束，量出来的高度永远偏小，于是「压得越矮 → 量得越小 → 压得更矮」，
                // 走带被裁掉一截且永远修不回来。布局给足高度、只裁绘制，测量才是真的。
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            // 卡片可见区域：底部 cardH 高的一条，顶角跟着进度收圆。
                            // 这里的坐标空间是**整页**（内容还压着 pad 那一格），
                            // 所以上沿与高度上限都要减掉 pad。
                            val p = progressOf()
                            val pad = padOf()
                            // 卡片高度 = 折叠高度 ⇄ 展开高度按进度连续插值：拖拽时卡片顶边跟手
                            // 起落，不再依赖「固定块 + 剩余空间 * p」那种滞后于内容的二次曲线
                            // （滞后会把正在放大的封面顶边裁掉半截）。
                            val padF = pad.toFloat()
                            val collapsedCardH = (gripPx + heroCollapsedPx + quickActionsPx + controlsPx).toFloat()
                            val expandedCardH = (pageHpx - topReservePx - padF).coerceAtLeast(collapsedCardH)
                            val cardH0 = (if (reading) {
                                (pageHpx - padF).coerceAtLeast(0f) * p
                            } else {
                                androidx.compose.ui.util.lerp(collapsedCardH, expandedCardH, p)
                            }).coerceAtMost((size.height - padF).coerceAtLeast(0f))
                            // 进场变形：0 时这一条正好是迷你条那一格（同一个底边、同一段高度），
                            // 于是「条 → 卡片」是同一个矩形在长，而不是一个消失、一个滑进来。
                            // 阅读模式不需要「迷你条 → 卡片」的进场变形；沿用它会把卡片
                            // 顶边停在半路上，顶部看着就是一条空带。
                            val m = if (reading) 1f else morphOf()
                            val originH = miniBarBounds?.height ?: 0f
                            val originLeft = miniBarBounds?.left ?: 0f
                            val cardH = if (originH > 0f && m < 1f) {
                                androidx.compose.ui.util.lerp(originH, cardH0, m)
                            } else {
                                cardH0
                            }
                            // 迷你条左右各留了边距，卡片是通栏：这一格也跟着插值，
                            // 否则第一帧会横向「啪」地撑满。
                            val inset = if (originLeft > 0f) originLeft * (1f - m) else 0f
                            val top = size.height - pad - cardH
                            // 圆角：迷你条是 Radius.xl，展开态是 Radius.xxl（卡片压在封面上）
                            //
                            // 以前展开态收到 0，卡片顶边就是一条横贯全屏的**直角切线**，
                            // 封面在这里一刀两断（用户截图里「分割太生硬」说的就是它）。
                            val r = androidx.compose.ui.util.lerp(
                                barCornerPx,
                                sheetCornerPx,
                                m,
                            )
                            // 卡片上沿到页顶这一段要补底色，否则卡片顶边就是一条横切线。
                            //
                            // 三个要点（前两版就是栽在细节上）：
                            // ① 渐变末端必须和卡片**同色同 alpha**，乘了多余的系数就变成另一条边；
                            // ② 过渡带要一直接到卡片顶角圆角的底部（top + r），不能只铺到 top；
                            // ③ 过渡带要够长，短了就是一条「贴上去的带子」。
                            if (p > 0f) {
                                val band = androidx.compose.ui.graphics.lerp(
                                    collapsedColor, expandedColor, p,
                                )
                                val target = (band.alpha * p).coerceAtLeast(0f)
                                val topPx = top.coerceAtLeast(1f)
                                val fadeH = (topPx * 0.55f)
                                    .coerceAtLeast(PlayerDim.seamFade.toPx().coerceAtMost(topPx))
                                    .coerceAtMost(topPx)
                                // 整条过渡带 = 从 top - fadeH 到卡片顶角圆角底（top + r）的整幅矩形。
                                //
                                // 之前裁成「上方矩形 ∪ 卡片顶部圆角」，圆角外侧的两个小三角
                                // 不染色 —— 露出来的封面比染过色的区域亮，就是用户截图里「卡片
                                // 上面两个角的小角很突兀」。现在这两个小角也被同一层同色同 alpha
                                // 盖上：渐变的末段在 y = top 之后保持终值（与卡片底色一致），
                                // 于是小角、上方过渡带与卡片三者连成一片，看不出角。
                                val fadePath = androidx.compose.ui.graphics.Path().apply {
                                    addRect(
                                        androidx.compose.ui.geometry.Rect(
                                            inset,
                                            top - fadeH,
                                            size.width - inset,
                                            top + r,
                                        ),
                                    )
                                }
                                clipPath(fadePath) {
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0f to band.copy(alpha = 0f),
                                            0.55f to band.copy(alpha = target * 0.45f),
                                            1f to band.copy(alpha = target),
                                            startY = top - fadeH,
                                            endY = top,
                                        ),
                                        topLeft = androidx.compose.ui.geometry.Offset(inset, top - fadeH),
                                        size = androidx.compose.ui.geometry.Size(
                                            (size.width - inset * 2f).coerceAtLeast(0f),
                                            fadeH + r,
                                        ),
                                    )
                                }
                            }
                            cardPath.reset()
                            cardPath.addRoundRect(
                                androidx.compose.ui.geometry.RoundRect(
                                    rect = androidx.compose.ui.geometry.Rect(
                                        inset, top, size.width - inset, size.height,
                                    ),
                                    topLeft = androidx.compose.ui.geometry.CornerRadius(r, r),
                                    topRight = androidx.compose.ui.geometry.CornerRadius(r, r),
                                    bottomRight = androidx.compose.ui.geometry.CornerRadius.Zero,
                                    bottomLeft = androidx.compose.ui.geometry.CornerRadius.Zero,
                                ),
                            )
                            clipPath(cardPath) {
                                this@drawWithContent.drawContent()
                            }
                        },
                ) {
                    // 玻璃层：把身后的封面糊掉（无 tint，非 iOS 玻璃皮肤 / 关掉实时毛玻璃时是 no-op）
                    Box(Modifier.matchParentSize().asmrBackdropBlur(pageHaze))
                    // 卡片底色：独立一层画在玻璃上，仍然逐帧跟着展开进度变（进度只在绘制相位读）
                    Box(
                        Modifier.matchParentSize().drawBehind {
                            val p = progressOf()
                            drawRect(
                                color = androidx.compose.ui.graphics.lerp(
                                    collapsedColor, expandedColor, p,
                                ),
                            )
                        },
                    )
                    // 液态玻璃高光层：形状就是上面那条每帧重算的 cardPath，
                    // 所以边缘光、色散都严丝合缝地贴在卡片裁切线上（关闭时这一层自动 no-op）。
                    Box(
                        Modifier
                            .matchParentSize()
                            .asmrLiquidGlassPath(cardPath, tint = coverTint),
                    )
                    // 变形头几帧的「原样迷你条」：直接压在卡片内容上（zIndex），
                    // 随 morph 在前一半里淡出干净。有了它，「条」和「卡片」之间
                    // 不存在「条已经没了、卡片还没长到那儿」的空档 —— 两端是同一格。
                    //
                    // 淡出之后必须**从组合里摘掉**，不能只靠 alpha=0：Compose 的命中测试
                    // 不看 alpha，这一层照样吃点击。它正好压在折叠态的走带上（同一个底边、
                    // 整条全宽），而里面是完整的 MiniPlayerCard（pointerInput + clickable，
                    // 回调还是空 lambda）—— 表现就是「进度条和播放键都在，点上去毫无反应，
                    // 而再往上一行的书签却能点」。2026-11-22 用户报的就是这个。
                    //
                    // 判据只用 morph 到 1：两条淡出曲线最晚在 0.80 处就归零了，
                    // 等 1 保证那一刻 alpha 已经是 0，摘掉不会有视觉跳变。
                    var barSnapGone by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        androidx.compose.runtime.snapshotFlow { morph.value }
                            .collect { v -> if (v >= 1f) barSnapGone = true }
                    }
                    if (miniBarBounds != null && !barSnapGone) {
                        Box(
                            Modifier
                                .offset {
                                    androidx.compose.ui.unit.IntOffset(
                                        miniBarBounds.left.roundToInt(),
                                        miniBarBounds.top.roundToInt(),
                                    )
                                }
                                .width(with(density) { miniBarBounds.width.toDp() })
                                .height(with(density) { miniBarBounds.height.toDp() })
                                .zIndex(3f)
                                // 纯装饰层：变形那几百毫秒里别让读屏念出第二份曲名与播放键
                                .clearAndSetSemantics { }
                                .graphicsLayer {
                                    alpha = barSnapAlphaOf()
                                },
                        ) {
                            // 上滑那一次：条里这颗封面已经「被取走」（飞行的那颗在下面），
                            // 留着就是同一张封面一静一动两个。
                            CompositionLocalProvider(
                                com.kiite.player.ui.theme.LocalBarCoverHidden provides liftDriven,
                            ) {
                                miniBar()
                            }
                        }
                    }
                    // 上滑那颗飞行的封面：从迷你条那一格（36dp）一路长到曲目卡封面那一格（72dp）。
                    //
                    // 为什么不直接用卡片自己那颗：卡片内容是按底边对齐的，半程时卡片顶边
                    // 还横在封面中段，卡片那颗会被自己的裁剪切掉一半 —— 抓帧就是「半个封面」。
                    // 飞的这颗不参与卡片的裁剪，落点那一帧再和卡片那颗精确重合（同一张图、
                    // 同一个矩形），肉眼读到的就是「同一张封面一路飞过去」。
                    if (liftDriven && miniBarBounds != null && cardCoverRect.width > 0f) {
                        cover?.let { c ->
                            FlyingCover(
                                cover = c,
                                from = miniBarBounds,
                                to = cardCoverRect,
                                morphOf = morphOf,
                            )
                        }
                    }
                    // 阅读模式（台本占满整页）与 2.6.2 样式的图片墙都让内容卡独占页面；
                    // 图片墙由「更多 → 查看图片」切换，收起头图区与走带。
                    val panelOnly = reading || showImages
                    Column(
                        Modifier
                            .fillMaxSize()
                            // 底部让位放在布局相位：scroll 内容在 pageH - pad 的区域里排，
                            // pad 逐帧变也不会触发重组。
                            .sheetBottomInset(padOf)
                            // 变形前半程内容先不出现（原因见 cardContentAlphaOf 的注释）
                            .graphicsLayer { alpha = cardContentAlphaOf() },
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                    // 抓手：只在折叠时出现；点一下也能展开，不必非得会滑。
                    //
                    // 用 AnimatedVisibility 而不是 if：它的高度要参与 fixedOf 的求和，
                    // 直接 if 掉会让「固定块总高」在展开那一刻瞬间少 20dp，内容跟着跳一下。
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !open,
                        enter = collapseEnter(),
                        exit = collapseExit(),
                        modifier = Modifier.onSizeChanged { gripPx = it.height },
                    ) {
                        SheetGrip(
                            onExpand = { vm.setPlayerExpanded(true) },
                            dragState = dragState,
                            onDragStopped = settle,
                        )
                    }
                    // 半屏卡片 ⇄ 大封面页是同一张页面在长大/缩小（全部由 progress 连续驱动，
                    // 拖拽直接改它）。不再按档位切换两套布局 —— 之前 AnimatedContent 切档会先
                    // 闪一下旧内容，然后突然弹出大封面页，拖动/松手都不连贯。
                    // 恒显示的 AnimatedVisibility 只为给共享元素（迷你条封面 → 卡片封面）一个作用域。
                    val sharedScopeState = remember { androidx.compose.animation.core.MutableTransitionState(true) }
                    androidx.compose.animation.AnimatedVisibility(
                        visibleState = sharedScopeState,
                        enter = androidx.compose.animation.EnterTransition.None,
                        exit = androidx.compose.animation.ExitTransition.None,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        CompositionLocalProvider(
                            com.kiite.player.ui.theme.LocalSharedElementScope provides this,
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = !panelOnly,
                                    enter = collapseEnter(),
                                    exit = collapseExit(),
                                    modifier = Modifier.onSizeChanged { topBlockPx = it.height },
                                ) {
                                    Column {
                                        PlayerHeroMorph(
                                            progressOf = progressOf,
                                            expanded = expanded,
                                            cover = cover,
                                            track = current,
                                            workCode = workCode,
                                            favorite = favorite,
                                            playing = ui.isPlaying,
                                            isVideo = vm.currentIsVideo(),
                                            videoPlayer = vm.playerForView,
                                            onToggleFavorite = cardFavoriteAction,
                                            onOpenDetail = cardOpenDetail,
                                            onMore = { moreSheet = true },
                                            onVideoFullscreen = { vm.setVideoFullscreen(true) },
                                            onExpandTap = { vm.setPlayerExpanded(true) },
                                            onCoverBounds = { cardCoverRect = it },
                                            coverRect = cardCoverRect,
                                            calibration = calibrationStrip,
                                            script = script,
                                            positionMs = ui.positionMs,
                                            accent = coverTint ?: MaterialTheme.colorScheme.primary,
                                            allowPick = !isRemote,
                                            onOpenScript = ::openPlayerScript,
                                            onPickScript = { showScriptPicker = true },
                                            onScriptCardBounds = { scriptCardRect = it },
                                            artSize = heroArtSize,
                                            onCollapsedHeight = { heroCollapsedPx = it },
                                            onExpandedHeight = { heroExpandedPx = it },
                                            scriptNoScriptAiActions = if (!isRemote) {
                                                { ScriptCompactAiActions(vm = vm, aiTask = aiTaskForPrompt, onGenerate = ::openPlayerScript) }
                                            } else {
                                                null
                                            },
                                            modifier = Modifier.draggable(
                                                state = dragState,
                                                orientation = Orientation.Vertical,
                                                enabled = !reading,
                                                onDragStopped = { velocity -> settle(velocity) },
                                            ),
                                        )
                                        Box(Modifier.onSizeChanged { quickActionsPx = it.height }) {
                                            arrivingQuickActions()
                                        }
                                    }
                                }
                                // 台本 / 播放列表 / 图片的旧卡片面板仅在阅读模式下使用；
                                // 大封面页不再展开旧台本面板（台本预览与全文页各有归属）。
                                Box(
                                    Modifier
                                        .sheetHeight(
                                            reservePx = {
                                                if (panelOnly) 0 else with(density) { PlayerDim.sheetControlsMin.toPx() }.toInt()
                                            },
                                        ) {
                                            if (panelOnly) {
                                                ((pageHpx - topReservePx - padOf()).coerceAtLeast(0f) * progressOf()).roundToInt()
                                            } else {
                                                0
                                            }
                                        }
                                        .fillMaxWidth()
                                        .clipToBounds(),
                                ) {
                                    contentCard()
                                }
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = !panelOnly,
                                    enter = collapseEnter(),
                                    exit = collapseExit(),
                                ) {
                                    Box(
                                        Modifier
                                            .heightIn(min = PlayerDim.sheetControlsMin)
                                            .onSizeChanged { controlsPx = it.height },
                                    ) {
                                        arrivingControls()
                                    }
                                }
                            }
                        }
                    }
            }   // Column（卡片内容）
            }   // Box（卡片本体：裁剪 + 玻璃 + 底色）
            }   // Box（封面 + 卡片）
            }
        }
        // ── WP-9 原型 v2 ────────────────────────────────────────────────
        // 竖屏展开态的三屏：播放主界面（整页覆盖）、台本全文、作品详情。
        // 折叠半屏 / 阅读模式 / 播放列表 / 图片 / 横屏双栏继续走原有路径，保证既有能力不丢。
        androidx.compose.animation.AnimatedVisibility(
            visible = showMainV2,
            enter = androidx.compose.animation.fadeIn(Motion.enter(Motion.SHORT)) +
                androidx.compose.animation.slideInVertically(Motion.settle()) { it / 8 },
            exit = androidx.compose.animation.fadeOut(Motion.exit(Motion.MEDIUM)) +
                androidx.compose.animation.slideOutVertically(Motion.exit(Motion.MEDIUM)) { it / 8 },
            modifier = Modifier.fillMaxSize(),
        ) {
            val dlsiteMeta = remember(workProject?.path) { workProject?.path?.let { vm.dlsiteOf(it) } }
            val contextLabel = listOfNotNull(
                (workProject?.name ?: current.folderName).takeIf { it.isNotBlank() },
                dlsiteMeta?.circle?.takeIf { it.isNotBlank() },
            ).distinct().joinToString(" · ").ifBlank { current.folderName }
            val metaLine = listOfNotNull(
                workCode.takeIf { it.isNotBlank() },
                dlsiteMeta?.tags?.take(2)?.takeIf { it.isNotEmpty() }?.joinToString(" / "),
                dlsiteMeta?.voiceActors?.take(2)?.takeIf { it.isNotEmpty() }?.joinToString(" / "),
            ).joinToString(" · ").ifBlank { current.folderName }
            val v2FavoriteAction: (() -> Unit)? = if (isRemote) null else {
                { workProject?.let { vm.setFavorite(it, !favorite) } }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .then(if (settings.immersive) Modifier else Modifier.statusBarsPadding())
                    .navigationBarsPadding(),
            ) {
                PlayerMainV2(
                    title = current.baseName,
                    contextLabel = contextLabel,
                    metaLine = metaLine,
                    cover = cover,
                    coverTint = coverTint,
                    favorite = favorite,
                    onToggleFavorite = v2FavoriteAction,
                    script = script,
                    positionMs = ui.positionMs,
                    durationMs = ui.durationMs,
                    isPlaying = ui.isPlaying,
                    onSeek = { vm.seekTo(it) },
                    onToggle = { vm.playPause() },
                    onPrev = { vm.previous() },
                    onNext = { vm.next() },
                    playMode = playMode,
                    onCyclePlayMode = { vm.cyclePlayMode() },
                    bookmarkCount = com.kiite.player.core.BookmarkMath.ofTrack(bookmarks, current.path).size,
                    onOpenBookmarks = { showBookmarks = true },
                    onOpenPlaylist = { showPlaylist = true; showImages = false },
                    onOpenSleep = { v2SleepSheet = true },
                    onOpenMore = { moreSheet = true },
                    onOpenScript = ::openPlayerScript,
                    onPickScript = { showScriptPicker = true },
                    onOpenWorkDetail = { workDetailV2 = true },
                    onCollapse = { vm.setPlayerExpanded(false) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // ── 台本全文：从大封面页的台本预览卡位置连续放大（同一张卡片在长大），
        // 关闭 / 顶栏下滑时缩回预览卡。不再用「滑入 + 淡入」。
        var scriptOverlayShown by remember { mutableStateOf(false) }
        val scriptMorph = remember { Animatable(0f) }
        val scriptScope = rememberCoroutineScope()
        LaunchedEffect(scriptFullV2) {
            if (scriptFullV2) {
                scriptOverlayShown = true
                scriptMorph.animateTo(1f, Motion.settle())
            } else if (scriptOverlayShown) {
                scriptMorph.animateTo(0f, Motion.settle())
                scriptOverlayShown = false
            }
        }
        if (scriptFullV2 || scriptOverlayShown) {
            val subtitle = listOfNotNull(
                (workProject?.name ?: current.folderName).takeIf { it.isNotBlank() },
                workCode.takeIf { it.isNotBlank() },
            ).distinct().joinToString(" · ")
            val scriptDensity = LocalDensity.current
            val scriptCornerPx = with(scriptDensity) { Radius.xl.toPx() }
            val scriptTravelPx = with(scriptDensity) { PlayerDim.scriptMorphTravel.toPx() }
            var scriptOverlayOrigin by remember { mutableStateOf(Offset.Zero) }
            val scriptScrim = MaterialTheme.colorScheme.scrim
            val scriptDragState = rememberDraggableState { delta ->
                if (delta > 0f || scriptMorph.value < 1f) {
                    val next = (scriptMorph.value - delta / scriptTravelPx).coerceIn(0f, 1f)
                    scriptScope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                        scriptMorph.snapTo(next)
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    // 不加 zIndex：保持与原先 scriptFullV2 图层一致的顺序（后组合的
                    // 作品详情 / 播放列表 / 定时停止弹层才能盖在它上面）
                    .onGloballyPositioned { scriptOverlayOrigin = it.positionInRoot() },
            ) {
                // 遮罩：随进度淡入，盖住下面的大封面页
                Box(
                    Modifier
                        .matchParentSize()
                        .drawBehind {
                            drawRect(scriptScrim.copy(alpha = 0.42f * scriptMorph.value))
                        },
                )
                // 内容：整页大小，按进度从预览卡矩形裁切放大到全屏（圆角同步收成直角）
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val e = scriptMorph.value.coerceIn(0f, 1f)
                            val card = scriptCardRect
                            val left: Float
                            val top: Float
                            val right: Float
                            val bottom: Float
                            if (card.width > 0f) {
                                val sx = card.left - scriptOverlayOrigin.x
                                val sy = card.top - scriptOverlayOrigin.y
                                left = sx + (0f - sx) * e
                                top = sy + (0f - sy) * e
                                right = (sx + card.width) + (size.width - (sx + card.width)) * e
                                bottom = (sy + card.height) + (size.height - (sy + card.height)) * e
                            } else {
                                // 没量到预览卡（例如从折叠卡直接进台本）：从下方中间的卡片格长出来
                                val w = size.width * (0.62f + 0.38f * e)
                                val h = size.height * (0.14f + 0.86f * e)
                                left = (size.width - w) / 2f
                                top = size.height - h - size.height * 0.32f * (1f - e)
                                right = left + w
                                bottom = top + h
                            }
                            val r = scriptCornerPx * (1f - e)
                            val path = androidx.compose.ui.graphics.Path().apply {
                                addRoundRect(
                                    androidx.compose.ui.geometry.RoundRect(
                                        androidx.compose.ui.geometry.Rect(left, top, right, bottom),
                                        androidx.compose.ui.geometry.CornerRadius(r, r),
                                    ),
                                )
                            }
                            clipPath(path) { this@drawWithContent.drawContent() }
                        }
                        .graphicsLayer { alpha = (scriptMorph.value / 0.35f).coerceIn(0f, 1f) },
                ) {
                    PlayerScriptFullV2(
                        title = current.baseName,
                        subtitle = subtitle,
                        script = script,
                        positionMs = ui.positionMs,
                        durationMs = ui.durationMs,
                        autoScroll = settings.autoScroll,
                        scrollSpeed = settings.scrollSpeed,
                        fontScale = settings.scriptFontScale,
                        lineHeightScale = settings.scriptLineHeight,
                        fontFamily = settings.scriptFontFamily,
                        scriptTheme = settings.scriptTheme,
                        images = images,
                        imageIndex = if (images.isEmpty()) 0 else v2ImageIndex.coerceIn(0, images.size - 1),
                        onImageIndexChange = { v2ImageIndex = it },
                        onOpenImage = { viewerIndex = it },
                        onSeek = { vm.seekTo(it) },
                        onLongPressLine = { if (!isRemote) calibrateLine = it },
                        bookmarkedLines = bookmarkedLines,
                        onToggleBookmark = { vm.toggleLineBookmark(it) },
                        allowLineActions = !isRemote,
                        readingKey = readingKey,
                        savedReading = savedReading,
                        onSaveReading = { vm.saveReadingPosition(it) },
                        onCycleFontScale = {
                            val next = if (settings.scriptFontScale >= 1.55f) 0.9f else settings.scriptFontScale + 0.2f
                            vm.setFontScale(next)
                        },
                        onOpenInfo = { workDetailV2 = true },
                        onPickScript = { showScriptPicker = true },
                        noScriptAiActions = if (!isRemote) {
                            {
                                ScriptNoScriptAiActions(
                                    vm = vm,
                                    aiTask = aiTaskForPrompt,
                                    onPickScript = { showScriptPicker = true },
                                )
                            }
                        } else {
                            null
                        },
                        onClose = { scriptFullV2 = false },
                        accent = coverTint,
                        isPlaying = ui.isPlaying,
                        onToggle = { vm.playPause() },
                        onPrev = { vm.previous() },
                        onNext = { vm.next() },
                        onOpenPlaylist = { showPlaylist = true },
                        modifier = Modifier.fillMaxSize(),
                        headerDragModifier = Modifier.draggable(
                            state = scriptDragState,
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity ->
                                if (scriptMorph.value < 0.72f || velocity > 900f) {
                                    scriptFullV2 = false
                                } else {
                                    scriptScope.launch { scriptMorph.animateTo(1f, Motion.settle()) }
                                }
                            },
                        ),
                    )
                }
            }
        }
        if (workDetailV2) {
            val dlsiteMeta = remember(workProject?.path) { workProject?.path?.let { vm.dlsiteOf(it) } }
            val subtitle = listOfNotNull(
                (workProject?.name ?: current.folderName).takeIf { it.isNotBlank() },
                workCode.takeIf { it.isNotBlank() },
            ).distinct().joinToString(" · ")
            val metaLine = listOfNotNull(
                workCode.takeIf { it.isNotBlank() },
                dlsiteMeta?.circle?.takeIf { it.isNotBlank() },
                dlsiteMeta?.voiceActors?.take(2)?.takeIf { it.isNotEmpty() }?.joinToString(" / "),
            ).joinToString(" · ")
            PlayerWorkDetailV2(
                title = dlsiteMeta?.title?.takeIf { it.isNotBlank() } ?: current.baseName,
                subtitle = subtitle,
                metaLine = metaLine,
                cover = cover,
                script = script,
                images = images,
                synopsis = dlsiteMeta?.synopsis,
                onBack = { workDetailV2 = false },
                onPlayAll = {
                    val workTracks = workProject?.let { vm.tracksOfProject(it.path) }.orEmpty()
                    val queue = workTracks
                    val first = queue.firstOrNull()
                    if (first != null) vm.playTrack(first, queue) else playlist.firstOrNull()?.let { vm.playFromPlaylist(it.queueId) }
                    workDetailV2 = false
                    scriptFullV2 = false
                },
                onOpenScript = {
                    workDetailV2 = false
                    scriptFullV2 = true
                },
                onOpenImage = { viewerIndex = it },
                modifier = Modifier.fillMaxSize(),
            )
        }
        // 播放列表底部弹出（淡入 + 自下滑入，与半展开/全展开拖动动画配合）
        androidx.compose.animation.AnimatedVisibility(
            visible = showPlaylist,
            enter = androidx.compose.animation.fadeIn(Motion.enter(Motion.SHORT)) +
                androidx.compose.animation.slideInVertically(Motion.settle()) { it },
            exit = androidx.compose.animation.fadeOut(Motion.exit(Motion.SHORT)) +
                androidx.compose.animation.slideOutVertically(Motion.settle()) { it },
            modifier = Modifier.fillMaxSize(),
        ) {
            PlayerPlaylistV2(
                vm = vm,
                playlist = playlist,
                currentPath = playlist.getOrNull(vm.currentPlaylistIndex())?.queueId.orEmpty(),
                autoScroll = settings.playlistAutoScroll,
                onPick = { playlist.getOrNull(it)?.let { t -> vm.playFromPlaylist(t.queueId) } },
                onRemove = { playlist.getOrNull(it)?.let { t -> vm.queueRemove(t.queueId) } },
                onMoveTo = { path, to -> vm.queueMoveTo(path, to) },
                onReset = { vm.queueReset() },
                onAdd = { showAddToQueue = true },
                onClose = { showPlaylist = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (v2SleepSheet) {
            SleepTimerSheet(vm = vm, onDismiss = { v2SleepSheet = false })
        }
    }
}

/**
 * 阅读模式的顶栏：只有「退出 / 曲名 / 时间 / 播放暂停」。
 *
 * 比正常布局少了约 500dp 的封面卡与控制卡——一集 200 句的台本，
 * 正常布局只放得下八九行，这里能放三十行，跟读一整段不用一直滑。
 */
@Composable
internal fun ReadModeBar(
    title: String,
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    onToggle: () -> Unit,
    onExit: () -> Unit,
    hasImages: Boolean = false,
    imageParallel: Boolean = false,
    onToggleImages: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(asmrRowColor())
            // 阅读模式卡片顶到屏幕边缘，状态栏那格只能由这里让出；
            // 不再额外让出整条顶栏高度，免得台本上方多一段空。
            .padding(
                start = Spacing.xs,
                end = Spacing.sm,
                top = LocalTopBarMetrics.current.safeTop,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onExit) {
            Icon(Icons.Default.FullscreenExit, "退出阅读模式")
        }
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            TimeFormat.clock(positionMs) + " / " + TimeFormat.clock(durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (hasImages && onToggleImages != null) {
            IconButton(onClick = onToggleImages) {
                Icon(
                    Icons.Default.Image,
                    if (imageParallel) "关闭图文并行" else "开启图文并行",
                    tint = if (imageParallel) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        IconButton(onClick = onToggle) {
            androidx.compose.animation.AnimatedContent(
                targetState = playing,
                transitionSpec = { fadeThrough() },
                label = "readPlayPause",
            ) { p ->
                Icon(
                    if (p) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (p) "暂停" else "继续播放",
                )
            }
        }
    }
    // 2dp 的进度线：阅读模式下没有控制器，至少要能看出「播到哪儿了」。
    // 用自绘细线而不是 LinearProgressIndicator，后者自带内边距会多占十几 dp。
    val frac = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().height(Stroke.thin).background(MaterialTheme.colorScheme.outlineVariant)) {
        Box(Modifier.fillMaxWidth(frac).height(Stroke.thin).background(MaterialTheme.colorScheme.primary))
    }
}

/**
 * 阅读模式底部细条：逐句高亮滚动时，播放卡片缩成贴底的一条。
 * 进度线 + 时间 + 上一首 / 播放暂停 / 下一首，全部塞进 40dp 的一行里。
 */
@Composable
internal fun ReadThinBar(
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val frac = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth().background(asmrRowColor())) {
        Box(Modifier.fillMaxWidth().height(Stroke.thin).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(
                Modifier
                    .fillMaxWidth(frac)
                    .height(Stroke.thin)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                TimeFormat.clock(positionMs) + " / " + TimeFormat.clock(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onPrev, modifier = Modifier.size(ControlSize.bar)) {
                Icon(Icons.Default.SkipPrevious, "上一首", Modifier.size(IconSize.md))
            }
            IconButton(onClick = onToggle, modifier = Modifier.size(ControlSize.bar)) {
                PlayPauseIcon(playing, IconSize.lg)
            }
            IconButton(onClick = onNext, modifier = Modifier.size(ControlSize.bar)) {
                Icon(Icons.Default.SkipNext, "下一首", Modifier.size(IconSize.md))
            }
        }
    }
}

/**
 * 伴睡形态（形态 A）：整屏封面 + 当前台本单句 + 极简播放键 + 定时。
 *
 * 轻点空白淡出全部控件，只留那一句台词；长按任意处回到完整管理形态。
 * 控件显隐用 AnimatedVisibility 而不是 alpha 淡出：隐藏时整块移出组合，
 * 不会出现「看不见的按钮还在吃点击」。
 */
@Composable
internal fun SleepModeView(
    vm: MainViewModel,
    track: TrackEntry,
    cover: String?,
    coverTint: Color?,
    parsed: ParsedScript?,
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    sleepState: com.kiite.player.playback.SleepState,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onExitManage: () -> Unit,
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var timerSheet by remember { mutableStateOf(false) }
    val sentence = com.kiite.player.domain.ScriptStatus.currentLineText(parsed, positionMs)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .combinedClickable(
                onClick = { controlsVisible = !controlsVisible },
                onLongClick = onExitManage,
            ),
    ) {
        PlayerArtwork(
            cover = cover,
            progress = { if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f },
            tint = coverTint,
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.52f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.72f),
                        ),
                    ),
                ),
        )
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                sentence ?: "这一集还没有可显示的台本句",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = if (sentence != null) 0.96f else 0.6f),
                textAlign = TextAlign.Center,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.md))
            Text(
                track.baseName,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(Motion.enter(Motion.SHORT)),
            exit = fadeOut(Motion.exit(Motion.SHORT)),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "伴睡模式",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f),
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onExitManage) {
                    Icon(Icons.Default.Tune, "回到完整管理", tint = Color.White)
                }
            }
        }
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(Motion.enter(Motion.SHORT)),
            exit = fadeOut(Motion.exit(Motion.SHORT)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.xl, vertical = Spacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TextButton(onClick = { timerSheet = true }) {
                    Text(
                        if (sleepState.active) {
                            com.kiite.player.playback.SleepMath.buttonLabel(sleepState)
                        } else {
                            "定时停止"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                }
                Spacer(Modifier.height(Spacing.sm))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
                ) {
                    IconButton(onClick = onPrev, modifier = Modifier.size(ControlSize.transport)) {
                        Icon(Icons.Default.SkipPrevious, "上一首", Modifier.size(PlayerDim.icon27), tint = Color.White)
                    }
                    FilledIconButton(
                        onClick = onToggle,
                        modifier = Modifier.size(PlayerDim.box72),
                        colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White,
                        ),
                    ) {
                        PlayPauseIcon(playing, PlayerDim.box30)
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(ControlSize.transport)) {
                        Icon(Icons.Default.SkipNext, "下一首", Modifier.size(PlayerDim.icon27), tint = Color.White)
                    }
                }
                Spacer(Modifier.height(Spacing.lg))
                Text(
                    "轻点空白隐藏控件 · 长按回到完整管理",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
    if (timerSheet) {
        SleepTimerSheet(vm = vm, onDismiss = { timerSheet = false })
    }
}

/** 播放页头部：新版 = 大封面居中；经典 = 紧凑一行，可随时切换。 */
/**
 * 曲目卡（参考图第一块）：封面 + 标题 / 编号 / 播放状态 + 收藏 + 更多。
 *
 * 封面本身就是「切换大小」的按钮——新版布局里没有独立的布局按钮，
 * 而封面对用户就是这一块内容的代表，点它缩放最直觉：
 * 大 = 132dp（图示尺寸），小 = 72dp（省下来的高度全给台词）。
 */
@Composable
internal fun TrackCard(
    bigCover: Boolean,
    track: TrackEntry,
    cover: String?,
    subtitle: String,
    favorite: Boolean,
    /** 远端曲目没有本地作品收藏，传 null 时隐藏收藏钮。 */
    onToggleFavorite: (() -> Unit)?,
    playing: Boolean,
    isVideo: Boolean,
    videoPlayer: androidx.media3.common.Player?,
    onToggleSize: () -> Unit,
    onVideoFullscreen: () -> Unit,
    /** 点「⋯」：打开页面级的「更多」抽屉（菜单内容只有一份，见 PlayerMoreSheet）。 */
    onMore: () -> Unit,
    /** 回作品详情：从播放页直接落到「这一集属于哪部作品」的详情页；远端曲目传 null 隐藏入口。 */
    onOpenDetail: (() -> Unit)?,
    calibration: (@Composable () -> Unit)? = null,
    /**
     * 这张卡的封面是否作为「迷你条封面」的共享元素。
     *
     * 必须由调用方按当前布局档位传进来，不能恒为 true：布局三档里有**两张**封面
     * （紧凑档这张卡的、全页大图档居中的），切换档位时 Crossfade 会让新旧两档短暂
     * 同时在场 —— 同一个 key 注册两次，配对逻辑会以为「两端都在场」而直接各画各的，
     * 严重时还会抛异常（见 CoverBox 的 shared 参数注释）。
     */
    sharedCover: Boolean = true,
    /** 封面在窗口里的矩形（上滑时那颗飞行的封面要落到这格）。 */
    onCoverBounds: (androidx.compose.ui.geometry.Rect) -> Unit = {},
) {
    var more by remember { mutableStateOf(false) }
    // 尺寸做补间：从 132 直接跳到 72 会让整页内容「闪一下」
    val size by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (bigCover) PlayerDim.box132 else PlayerDim.box72,
        animationSpec = Motion.standard(Motion.MEDIUM),
        label = "cover",
    )
    AsmrCard(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.itemGap)) {
        Column(Modifier.fillMaxWidth().padding(Spacing.md)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .size(size)
                        .clip(asmrShape(Radius.md))
                        // 上报落点：上滑飞行的那颗封面就落在这格（只变档位时才上报一次）
                        .onGloballyPositioned { onCoverBounds(it.boundsInRoot()) }
                        // 单击切档：立即响应。之前为兼容「双击全屏看封面」用
                        // detectTapGestures，onTap 会被压到 300ms 双击窗口之后才触发，
                        // 用户点一下像没反应 —— 这就是「切换异常卡顿」的主因。
                        // 全屏看封面仍在「更多 → 全屏看封面」，不在封面上做双击了。
                        .clickable { onToggleSize() },
                ) {
                    MediaBox(
                        cover, size, Radius.xs, playing, isVideo, videoPlayer, onVideoFullscreen,
                        sharedCover = sharedCover,
                        // 解码尺寸固定成最大档：72↔132 补间时不再逐帧触发新请求
                        requestSize = PlayerDim.box132,
                    )
                }
                Spacer(Modifier.width(Spacing.gap14))
                // 右侧这一列和封面等高：标题在顶、状态行贴在封面底部，
                // 这样大封面时不至于右下方空出一大块（参考图就是这个对齐）
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = size),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            track.baseName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = if (bigCover) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(Spacing.itemGap))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NowPlayingPill(playing)
                        Spacer(Modifier.weight(1f))
                        // 回作品详情：听某一集时想看看整部作品（简介 / 其它集 / 社团），
                        // 以前只能「⌄ 收起 → 回曲库 → 搜到作品」，四步。现在一步。
                        onOpenDetail?.let { openDetail ->
                            IconButton(
                                onClick = openDetail,
                                modifier = Modifier.size(ControlSize.inline),
                            ) {
                                Icon(
                                    Icons.Default.LibraryMusic,
                                    "查看作品详情",
                                    Modifier.size(IconSize.md),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        onToggleFavorite?.let { toggleFavorite ->
                            IconButton(
                                onClick = toggleFavorite,
                                modifier = Modifier.size(ControlSize.inline),
                            ) {
                                Icon(
                                    if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    if (favorite) "取消收藏" else "收藏这个作品",
                                    Modifier.size(PlayerDim.box19),
                                    tint = if (favorite) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                        IconButton(onClick = onMore, modifier = Modifier.size(ControlSize.inline)) {
                            Icon(Icons.Default.MoreHoriz, "更多", Modifier.size(IconSize.md))
                        }
                    }
                }
            }
            calibration?.let {
                HorizontalDivider(
                    Modifier.padding(top = Spacing.sm),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                it()
            }
        }
    }
}

/** 「正在播放 / 已暂停」胶囊：播放用主色淡底，暂停退回中性灰底灰字（状态一眼可分）。 */
@Composable
internal fun NowPlayingPill(playing: Boolean) {
    val tint = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .clip(asmrShape(Radius.xl))
            .background(
                if (playing) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceVariant,
            )
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (playing) Icons.Default.GraphicEq else Icons.Default.Pause,
            null,
            Modifier.size(PlayerDim.box13),
            tint = tint,
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(
            if (playing) "正在播放" else "已暂停",
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
        )
    }
}

/** 四格快捷入口里的一个：图标 + 文字，选中态换主色。 */
@Composable
internal fun QuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(vertical = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, label, Modifier.size(IconSize.md), tint = tint)
            Spacer(Modifier.height(Spacing.xs))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

/**
 * 台词 / 播放列表 / 图片的外壳卡片。
 *
 * 卡头只有一行（图标 + 标题 + 右侧状态），比原来那套「状态条 + 校准条 + chips 行」
 * 省下不少高度——台本区现在是一整块，不再被切成几段。
 *
 * [inset] 与 [corner] 是给「台本放大」用的：放大过程里卡片的边距与圆角同时插值，
 * 观感上是同一张卡在长大；[header] 让阅读模式用操作带顶替标题行，卡片仍是同一块表面。
 */
@Composable
internal fun ScriptCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    inset: androidx.compose.ui.unit.Dp = Spacing.lg,
    corner: androidx.compose.ui.unit.Dp = Radius.xl,
    header: (@Composable () -> Unit)? = null,
    /** 阅读模式的底部细条：台本逐句滚动时，播放控件缩成贴底的一条。 */
    footer: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = inset)
            .clip(asmrShape(corner))
            .background(asmrRowColor()),
    ) {
        if (header != null) {
            header()
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.gap14, end = Spacing.gap14, top = Spacing.gap10, bottom = Spacing.itemGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.MusicNote,
                    null,
                    Modifier.size(PlayerDim.box15),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(Spacing.itemGap))
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                trailing?.invoke()
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            content()
        }
        if (footer != null) {
            footer()
        }
    }
}

/**
 * 上滑时那颗「飞」的封面。
 *
 * 起点 = 迷你条里那颗 36dp 封面（迷你条现在一直留在组合里，它的矩形随 [from] 传进来），
 * 落点 = 曲目卡封面那一格（[to]，由曲目卡自己上报，换档时会跟着变）。
 *
 * 全程只读 [morphOf]（绘制相位）：缩放和位移都在 graphicsLayer 里做，不参与布局，
 * 所以拖动逐帧变的是这一颗小图的矩阵，不是整页重组。
 */
@Composable
internal fun FlyingCover(
    cover: String,
    from: androidx.compose.ui.geometry.Rect,
    to: androidx.compose.ui.geometry.Rect,
    morphOf: () -> Float,
) {
    val d = LocalDensity.current
    // 迷你条那格封面的内缩与尺寸：和 AppRoot 的 MiniPlayer 同一套值
    // （Row 的 start = gap10 / top = itemGap，封面 36dp）。
    val gapX = with(d) { Spacing.gap10.toPx() }
    val gapY = with(d) { Spacing.itemGap.toPx() }
    val barCoverPx = with(d) { PlayerDim.barCover.toPx() }
    val src = androidx.compose.ui.geometry.Rect(
        left = from.left + gapX,
        top = from.top + gapY,
        right = from.left + gapX + barCoverPx,
        bottom = from.top + gapY + barCoverPx,
    )
    Box(
        Modifier
            .offset {
                androidx.compose.ui.unit.IntOffset(
                    to.left.roundToInt(),
                    to.top.roundToInt(),
                )
            }
            .size(
                with(d) { to.width.toDp() },
                with(d) { to.height.toDp() },
            )
            .graphicsLayer {
                val t = morphOf().coerceIn(0f, 1f)
                // 全程按「中心 + 比例」插值：36dp 的中心 → 72dp 的中心，比例 0.5 → 1
                val s0 = if (to.width > 0f) src.width / to.width else 1f
                val s = androidx.compose.ui.util.lerp(s0, 1f, t)
                scaleX = s
                scaleY = s
                translationX = androidx.compose.ui.util.lerp(src.center.x, to.center.x, t) - to.center.x
                translationY = androidx.compose.ui.util.lerp(src.center.y, to.center.y, t) - to.center.y
                // 最后一成交给卡片自己那颗（同一张图、同一格）：叠着半透明会发灰
                alpha = (1f - (t - 0.90f) / 0.10f).coerceIn(0f, 1f)
            }
            .zIndex(4f)
            .clip(asmrShape(Radius.xs)),
    ) {
        AsyncImage(
            model = coverModel(cover),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun CoverBox(
    cover: String?,
    size: androidx.compose.ui.unit.Dp,
    corner: androidx.compose.ui.unit.Dp,
    playing: Boolean = false,
    /**
     * 是否作为「迷你条封面」的共享元素目标。
     *
     * 播放页有**两张**封面参与这件事：紧凑/大封面档在曲目卡里，全页大图档是居中那一张。
     * 任何时刻只能有一张开启 —— 布局三档之间是 Crossfade，切档时新旧两档会短暂同时
     * 组合，同一个 key 注册两次，配对逻辑会以为「两端都在场」，封面反而完全不飞。
     * 所以两处都用 `layout` 判断，保证互斥（见两处调用点的注释）。
     */
    shared: Boolean = false,
    /**
     * 解码尺寸。给了固定值之后，容器尺寸在动画里变化也不会换 request key。
     *
     * 这是「点封面切档卡顿」的实测来源：以前 AsyncImage 不带尺寸，Coil 按当前约束
     * 算请求尺寸 —— 卡片封面在 72↔132 之间补间时，每一帧都是一个新尺寸（新 key），
     * 一路 cache miss、重新裁切/解码，一秒钟能产生十几个请求。固定成最大档的尺寸，
     * 解码只发生一次，之后只是把位图缩放进不同大小的槽位（纯 GPU 缩放）。
     */
    requestSize: androidx.compose.ui.unit.Dp? = null,
) {
    // 飞行期间不要底板：被共享的只有图片，底板留在落点就是一块目标尺寸的灰方块
    // （抓帧：灰方块 + 小一号的封面叠在它左下角）。落地后图片盖满槽位，底板本来就看不见。
    // 但开关不能瞬时切 —— 起飞 / 落地那一帧灰方块「啪」地消失是可见的闪跳，改成淡出淡回。
    val flying = LocalCoverFlight.current
    val plateAlpha = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (shared && flying) 0f else 1f,
        animationSpec = Motion.standard(Motion.SHORT),
        label = "playerCoverPlate",
    )
    val ctx = LocalContext.current
    val px = requestSize?.let { with(LocalDensity.current) { it.roundToPx() } } ?: 0
    val fixedRequest = remember(cover, px) {
        if (cover == null || px <= 0) {
            null
        } else {
            ImageRequest.Builder(ctx).data(coverModel(cover)).size(px, px).build()
        }
    }
    Box(
        Modifier
            .size(size)
            .clip(asmrShape(corner))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = plateAlpha.value))
            .then(asmrBorder(asmrShape(corner))),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            AsyncImage(
                model = fixedRequest ?: coverModel(cover),
                contentDescription = "专辑封面",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().let {
                    if (shared) it.sharedNowPlayingCover() else it
                },
            )
        } else {
            Icon(
                Icons.Default.LibraryMusic,
                null,
                Modifier.size(size / 3),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // 只在播放时画：暂停时这条黑色底带是静止的，在新版卡片里显得又重又没意义
        if (LocalIsBright.current && playing) {
            EqStrip(playing, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * 半屏曲目卡头 ↔ 大封面页主区的连续变形（progressOf: 0 折叠 → 1 大封面）。
 *
 * 同一个封面贯穿所有中间态：由一层「飞行封面」在折叠态 72dp 槽位与大封面槽位之间
 * 按进度插值位置/尺寸/圆角；折叠卡片文字淡出、大封面标题/编号/台本卡淡入；
 * 容器高度按进度从折叠头高度长到大封面内容高度。外层卡片的裁切/底色/圆角由同一个
 * progress 驱动（见调用处 drawWithContent），所以拖拽是「整张页面在长大」，不存在两套
 * 布局切换时的闪一下/突然弹出。
 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
internal fun PlayerHeroMorph(
    progressOf: () -> Float,
    expanded: Boolean,
    cover: String?,
    track: TrackEntry,
    workCode: String,
    favorite: Boolean,
    playing: Boolean,
    isVideo: Boolean,
    videoPlayer: androidx.media3.common.Player?,
    onToggleFavorite: (() -> Unit)?,
    onOpenDetail: (() -> Unit)?,
    onMore: () -> Unit,
    onVideoFullscreen: () -> Unit,
    onExpandTap: () -> Unit,
    onCoverBounds: (androidx.compose.ui.geometry.Rect) -> Unit,
    coverRect: androidx.compose.ui.geometry.Rect,
    calibration: (@Composable () -> Unit)?,
    script: com.kiite.player.domain.ScriptUi,
    positionMs: Long,
    accent: Color,
    allowPick: Boolean,
    onOpenScript: () -> Unit,
    onPickScript: () -> Unit,
    onScriptCardBounds: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    artSize: androidx.compose.ui.unit.Dp,
    onCollapsedHeight: (Int) -> Unit,
    onExpandedHeight: (Int) -> Unit,
    /** 无台本时台本预览卡里的 AI 入口（全屏播放页传入）。 */
    scriptNoScriptAiActions: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    // 只在「进入/离开变形区间」时切一次，不逐帧重组整块内容
    // （derivedStateOf 闭包只建一次，expanded 必须经由 State 读取，不能用首次组合捕获的值）
    val expandedNow = rememberUpdatedState(expanded)
    val heroPresent by remember { derivedStateOf { expandedNow.value || progressOf() > 0.0005f } }
    val collapsedPresent by remember { derivedStateOf { !expandedNow.value || progressOf() < 0.28f } }
    var boxW by remember { mutableIntStateOf(0) }
    var layerLeftRoot by remember { mutableFloatStateOf(0f) }
    var layerBottomRoot by remember { mutableFloatStateOf(0f) }
    var collapsedH by remember { mutableIntStateOf(0) }
    var expandedH by remember { mutableIntStateOf(0) }
    // 折叠态没量过（例如进来就是展开态 / 从迷你条以全屏打开）时，用一个移出屏幕的
    // 临时副本量一次折叠头高度与封面落点，否则飞行封面没有起点可插值。
    val needMeasureCollapsed = !collapsedPresent && (collapsedH == 0 || coverRect.width <= 0f)
    val artSizePx = with(density) { artSize.toPx() }
    val startCornerPx = with(density) { Radius.xs.toPx() }
    val endCornerPx = with(density) { Radius.xxl.toPx() }
    // 内容实际高度（= 两层的较高者）：飞行封面的 y 相对它换算
    val contentH = if (heroPresent) expandedH.coerceAtLeast(collapsedH) else collapsedH

    Box(
        modifier
            .fillMaxWidth()
            .onGloballyPositioned {
                boxW = it.size.width
            }
            .layout { measurable, constraints ->
                val e = progressOf().coerceIn(0f, 1f)
                val h0 = collapsedH.coerceAtLeast(1)
                val h1 = expandedH.coerceAtLeast(h0)
                val h = androidx.compose.ui.util.lerp(h0.toFloat(), h1.toFloat(), e).roundToInt()
                val placeable = measurable.measure(
                    constraints.copy(minHeight = 0, maxHeight = constraints.maxHeight),
                )
                layout(constraints.maxWidth, h) {
                    placeable.place(0, h - placeable.height)
                }
            },
    ) {
        val collapsedCardSlot: @Composable (Modifier) -> Unit = { layerModifier ->
            Box(
                layerModifier
                    .onSizeChanged {
                        collapsedH = it.height
                        onCollapsedHeight(it.height)
                    }
                    .onGloballyPositioned {
                        layerLeftRoot = it.positionInRoot().x
                        layerBottomRoot = it.positionInRoot().y + it.size.height
                    },
            ) {
                TrackCard(
                    bigCover = false,
                    onCoverBounds = onCoverBounds,
                    // 共享元素由下面的飞行封面承担，避免同一个 key 注册两次
                    sharedCover = false,
                    track = track,
                    cover = cover,
                    subtitle = workCode,
                    favorite = favorite,
                    onToggleFavorite = onToggleFavorite,
                    playing = playing,
                    isVideo = isVideo,
                    videoPlayer = videoPlayer,
                    onToggleSize = onExpandTap,
                    onVideoFullscreen = onVideoFullscreen,
                    onMore = onMore,
                    onOpenDetail = onOpenDetail,
                    calibration = calibration,
                )
            }
        }
        if (collapsedPresent) {
            collapsedCardSlot(
                Modifier
                    .align(Alignment.BottomStart)
                    .graphicsLayer {
                        alpha = (1f - progressOf() / 0.22f).coerceIn(0f, 1f)
                    },
            )
        } else if (needMeasureCollapsed) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = -PlayerDim.measureParkOffset)
                    .clearAndSetSemantics { },
            ) {
                collapsedCardSlot(Modifier)
            }
        }
        if (heroPresent) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg)
                    .onSizeChanged {
                        expandedH = it.height
                        onExpandedHeight(it.height)
                    }
                    .graphicsLayer {
                        alpha = ((progressOf() - 0.22f) / 0.33f).coerceIn(0f, 1f)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 封面占位：真实封面由下面的飞行封面层绘制（同一个元素贯穿折叠/展开）
                Spacer(Modifier.size(artSize))
                Spacer(Modifier.height(Spacing.md))
                Text(
                    track.baseName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    workCode,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(Spacing.sm))
                ScriptPreviewV2(
                    script = script,
                    positionMs = positionMs,
                    accent = accent,
                    onOpenScript = onOpenScript,
                    onPickScript = onPickScript,
                    allowPick = allowPick,
                    onCardBounds = onScriptCardBounds,
                    noScriptAiActions = scriptNoScriptAiActions,
                )
            }
        }
        if (boxW > 0 && coverRect.width > 0f && collapsedH > 0) {
            val startW = coverRect.width
            val startX = coverRect.left - layerLeftRoot
            val startFromBottom = layerBottomRoot - coverRect.top
            val contentHeightPx = contentH.coerceAtLeast(collapsedH).toFloat()
            Box(
                Modifier
                    .layout { measurable, constraints ->
                        val e = progressOf().coerceIn(0f, 1f)
                        val w = androidx.compose.ui.util.lerp(startW, artSizePx, e)
                            .coerceAtLeast(1f).roundToInt()
                        val x = androidx.compose.ui.util.lerp(startX, (boxW - artSizePx) / 2f, e)
                        val targetFromBottom = contentHeightPx.coerceAtLeast(expandedH.toFloat())
                        val yFromBottom = androidx.compose.ui.util.lerp(startFromBottom, targetFromBottom, e)
                        val y = contentHeightPx - yFromBottom
                        val placeable = measurable.measure(
                            constraints.copy(minWidth = w, maxWidth = w, minHeight = w, maxHeight = w),
                        )
                        layout(0, 0) { placeable.place(x.roundToInt(), y.roundToInt()) }
                    }
                    .drawWithContent {
                        val e = progressOf().coerceIn(0f, 1f)
                        val r = androidx.compose.ui.util.lerp(startCornerPx, endCornerPx, e)
                        val path = androidx.compose.ui.graphics.Path().apply {
                            addRoundRect(
                                androidx.compose.ui.geometry.RoundRect(
                                    androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                                    androidx.compose.ui.geometry.CornerRadius(r, r),
                                ),
                            )
                        }
                        clipPath(path) { this@drawWithContent.drawContent() }
                    },
            ) {
                if (cover != null) {
                    val ctx = LocalContext.current
                    val px = artSizePx.roundToInt()
                    val req = remember(cover, px) {
                        if (px <= 0) {
                            null
                        } else {
                            ImageRequest.Builder(ctx).data(coverModel(cover)).size(px, px).build()
                        }
                    }
                    AsyncImage(
                        model = req ?: coverModel(cover),
                        contentDescription = "专辑封面",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().sharedNowPlayingCover(),
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize().background(scheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.LibraryMusic,
                            null,
                            Modifier.size(artSize / 3),
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
