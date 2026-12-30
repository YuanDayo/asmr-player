@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kiite.player.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explicit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.theme.AccentFill
import com.kiite.player.ui.theme.Containers
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Stroke
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kiite.player.core.LibraryFilterItem
import com.kiite.player.core.DisplayMode
import com.kiite.player.core.LibraryFilterSpec
import com.kiite.player.core.LibraryOrigin
import com.kiite.player.core.ProjectEntry
import com.kiite.player.core.ProjectTexts
import com.kiite.player.core.ScanResult
import com.kiite.player.core.TrackEntry
import com.kiite.player.core.TimeFormat
import com.kiite.player.core.toAsmrOneWork
import com.kiite.player.data.AppSettings
import com.kiite.player.ui.components.AppBottomSheet
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SecondaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.components.EmptyState
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.components.LoadingState
import com.kiite.player.ui.components.ErrorState
import com.kiite.player.ui.components.SectionHeader
import com.kiite.player.ui.components.SheetAction
import com.kiite.player.ui.components.SheetSectionLabel
import com.kiite.player.ui.components.TrackListItem
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.ControlSize
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.TouchTarget
import com.kiite.player.ui.theme.LocalBottomBarInset
import com.kiite.player.ui.theme.LocalTopBarMetrics
import com.kiite.player.ui.theme.LocalTabReselect
import com.kiite.player.ui.theme.AsmrMiuixTheme
import com.kiite.player.ui.theme.LocalEditorial
import com.kiite.player.ui.theme.asmrEnter
import com.kiite.player.ui.theme.asmrExit
import com.kiite.player.ui.theme.Motion
import com.kiite.player.ui.theme.fadeThrough
import com.kiite.player.ui.theme.pagePushIn
import com.kiite.player.ui.theme.pagePushOut
import com.kiite.player.ui.theme.popIn
import com.kiite.player.ui.theme.popOut
import com.kiite.player.ui.theme.LocalZoomOrigin
import com.kiite.player.ui.theme.ZoomOrigin
import com.kiite.player.ui.theme.reportZoomOrigin
import com.kiite.player.ui.theme.veilIn
import com.kiite.player.ui.theme.veilOut
import com.kiite.player.ui.theme.zoomIn
import com.kiite.player.ui.theme.zoomOut
import com.kiite.player.util.Permissions
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import java.io.File

/**
 * LibraryScreen 独有的控件尺寸。
 *
 * 这些不进全局令牌：它们是本页特有的控件大小（图标按钮、进度条、封面档位），
 * 同值不同义，硬塞进 Spacing / IconSize 会让令牌表变成一张数字表。
 * 集中在这里的目的是可搜、可一处改；真正的归一化（图标按钮统一到 48dp
 * 触控目标）留给单独一批，因为会改变布局。
 */
internal object LibraryDim {
    val box4 = 4.dp
    val box38 = 38.dp
    val box44 = 44.dp
    val box48 = 48.dp
    val box150 = 150.dp
    val box280 = 280.dp
    val height440 = 440.dp
    val icon28 = 28.dp
    val icon40 = 40.dp
    val pad28 = 28.dp

    /**
     * 头图高度按封面比例自适应时的高度上下限。
     *
     * 只夹高度、不夹宽度：宽度永远是整屏，比例只决定「往下铺多深」。
     * 下限挡住超宽图（21:9 之类）把头图压成一条；上限挡住竖图（3:4）把选集挤出首屏。
     */
    val heroMinHeight = 200.dp
    val heroMaxHeight = 320.dp

    /**
     * 没有封面 / 比例读不出来时的兜底高度（占位图走这一档）。
     */
    val heroHeight = 260.dp

    /** 作品信息卡左侧键名列的宽度（「社团」「发售」这类两字标签对齐用）。 */
    val infoLabelWidth = 44.dp

    /** 选集标题左侧那道竖条的高度（宽度取 `Stroke.medium`，与 SectionHeader 同一档）。 */
    val sectionTickHeight = 13.dp

    /**
     * 简介短于这个字数就不给「展开」：折不满三行的文本点展开没有任何变化，
     * 按钮在那儿反而像坏了。Miuix 的 Text 拿不到 onTextLayout，只能按字数估。
     */
    const val synopsisFoldChars = 60

    /** 首屏错峰入场：只作用于最前面几项，滚动时不再重复。 */
    val staggerRise = 10.dp
    const val staggerCount = 6
    const val staggerStepMs = 22
}


internal val DLSITE_SEARCH_SORTS = listOf(
    "owned" to "已购", "free" to "免费", "new" to "新作", "ranking" to "排行", "discount" to "折扣",
)
internal val ASMR_SEARCH_SORTS = listOf(
    "dl_count" to "热门", "new" to "最新", "rating" to "高分", "release" to "发售",
    "review" to "评价多", "price" to "价格", "random" to "随机",
)

@Composable
fun LibraryScreen(vm: MainViewModel, onOverlayChange: (Boolean) -> Unit = {}) {
    // 曲库页跑在 Miuix 主题里（HyperOS 设计语言）：卡片形状、按压反馈、排版都走 Miuix。
    // 配色统一由 AsmrMiuixTheme 提供（深浅跟应用背景亮度、强调色跟皮肤）。
    AsmrMiuixTheme {
        LibraryContent(vm, onOverlayChange)
    }
}

@Composable
internal fun LibraryContent(vm: MainViewModel, onOverlayChange: (Boolean) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val displayMode = DisplayMode.of(settings.displayMode)
    val restrictedMode by vm.restrictedMode.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val selectedProject by vm.selectedProject.collectAsStateWithLifecycle()
    val manualLinks by vm.manualLinks.collectAsStateWithLifecycle()
    val currentTrack by vm.currentTrack.collectAsStateWithLifecycle()
    var showRootPicker by remember { mutableStateOf(false) }
    val openRootPicker: () -> Unit = {
        if (restrictedMode) {
            vm.say("受限模式：未授予「所有文件访问」，选择目录需要先授权；在线浏览、收藏、账号与设置仍可用")
        } else {
            showRootPicker = true
        }
    }
    // 曲库筛选条件放在页面层：窄屏进作品详情时列表会离开组合，筛选不能跟着丢；
    // rememberSaveable 让进程被杀/配置变化后也能恢复。
    val libraryFilters = rememberSaveable(saver = LibraryFilterState.Saver) { LibraryFilterState() }
    // 独立搜索页：点顶栏放大镜进入一整页搜索（搜索框 + 历史 + 命中结果），
    // 不再是列表里就地展开一截，翻两页就看不清了。
    var searchPageOpen by remember { mutableStateOf(false) }
    // 搜索页自己的滚动状态（与曲库列表分开，进出页面不互相带跑位置）
    val searchListState = rememberLazyListState()
    // 列表滚动状态：上滑收起顶部、并提供「回到顶部」
    val listState = rememberLazyListState()
    val scrolledDown = rememberTopCollapsed(listState)
    // 滚动中暂停实时毛玻璃（每帧全屏捕获是掉帧主因）
    TrackScroll(listState)
    val scope = rememberCoroutineScope()
    // 作品内页（二级页面）的滚动状态：只用来给「回到顶部」和滚动时暂停实时毛玻璃
    val detailListState = rememberLazyListState()
    TrackScroll(detailListState)
    var downloadCode by remember { mutableStateOf<String?>(null) }
    // 未购作品走作品页（购买/详情），已购走直链下载页
    var buyCode by remember { mutableStateOf<String?>(null) }
    // asmr.one 免费站：「浏览」打开作品页 WebView 手动翻看（网页内下载是 JS blob 流，拦不到）；
    // 「下载」先打开文件选择页（像网站里那样挑文件），确认后走原生 API 下载
    var asmrBrowse by remember { mutableStateOf<com.kiite.player.core.AsmrOneWork?>(null) }
    // 云端二级页统一走 CloudNavHost：详情 / 官方页 / 文件选择是显式栈，
    // 返回只弹栈顶，详情页不会被销毁重建，不重复请求。
    val cloudNav = rememberCloudNavState()
    var scriptPickerTrack by remember { mutableStateOf<TrackEntry?>(null) }
    // 台本匹配报告的开关放在这一层：曲库顶栏与筛选弹窗都能打开它
    var scriptReportOpen by remember { mutableStateOf(false) }
    // 作品详情页里封面全屏查看器的覆盖状态：并入本页统一上报，避免详情页直接改全局标记与外层打架
    var detailCoverOverlay by remember { mutableStateOf(false) }
    // 进入曲库时静默刷新一次在线收藏（asmr.one 喜欢）；无登录态时控制器直接返回
    LaunchedEffect(Unit) { vm.refreshCloudShelf() }

    // 重复点「曲库」标签：先退掉二级页面（下载页/作品页/选文件页），都没有才滚回列表顶部。
    // 这是 iOS 上「再点一次当前 Tab」的通用语义，用户不用去找返回按钮。
    val tabReselect = LocalTabReselect.current
    val selectedProjectNow by rememberUpdatedState(selectedProject)
    // 同样只对「变化」反应：否则带着全局计数首次进曲库，会立刻把刚被首页打开的详情清掉
    var seenReselect by remember { mutableIntStateOf(tabReselect) }
    LaunchedEffect(tabReselect) {
        if (tabReselect == seenReselect) return@LaunchedEffect
        seenReselect = tabReselect
        downloadCode = null
        buyCode = null
        asmrBrowse = null
        cloudNav.clear()
        if (selectedProjectNow != null) {
            vm.selectProject(null)
        } else {
            listState.animateScrollToItem(0)
        }
    }

    // 跨页进入曲库的一次性意图：全部在这一个 LaunchedEffect 里原子消费一次。
    // 以前这里拆成 4 个 LaunchedEffect，ProjectList 里还有第 5 个，各自都调 consumeLibraryIntent()，
    // 互相抢消费：后跑的那个读到 null，筛选重置/来源种子丢失；或已消费后又触发一次重复跳转。
    var seedSourceTab by remember { mutableIntStateOf(0) }
    var seedQuery by remember { mutableStateOf<String?>(null) }
    // 顶栏云图标和首页「更多」共用同一套云端探索：打开曲库搜索页并展开 kikoeru 云端结果
    val openCloudExplorePage: () -> Unit = {
        seedSourceTab = 3
        seedQuery = null
        searchPageOpen = true
    }
    val homeIntent by vm.libraryIntent.collectAsStateWithLifecycle()
    LaunchedEffect(homeIntent) {
        val i = homeIntent ?: return@LaunchedEffect
        // 先消费掉，保证接下来跳转二级页/搜索页引发的重组不会把同一意图再执行一遍
        vm.consumeLibraryIntent()
        libraryFilters.query.value = i.query.orEmpty()
        libraryFilters.circleFilter.value = i.circle
        libraryFilters.vaFilter.value = i.voiceActor
        libraryFilters.tagFilter.value = i.tag
        if (i.resetFilters) {
            libraryFilters.customTagFilter.value = null
            libraryFilters.seriesFilter.value = null
            libraryFilters.favoriteOnly.value = false
            libraryFilters.originFilter.value = null
            libraryFilters.scriptFilter.intValue = 0
            libraryFilters.ratingFilter.intValue = 0
        }
        i.sortMode?.let { vm.setSortMode(it) }
        i.asc?.let { vm.setSortAsc(it) }
        when {
            i.projectPath != null -> {
                // 本地作品详情与搜索页/云端二级页互斥展示，先收起覆盖层让详情可见
                searchPageOpen = false
                cloudNav.clear()
                vm.selectProject(i.projectPath)
            }
            i.cloudSource != null && i.cloudId != null -> {
                searchPageOpen = false
                when (i.cloudSource) {
                    "asmrone" -> i.cloudId.toLongOrNull()?.let {
                        cloudNav.openDetail(com.kiite.player.core.CloudSource.ASMR_ONE, it.toString())
                    }
                    "dlsite" -> cloudNav.openDetail(com.kiite.player.core.CloudSource.DLSITE, i.cloudId)
                }
            }
            i.openFavorites -> {
                searchPageOpen = false
                cloudNav.openFavorites()
            }
            i.source != null -> {
                // 首页「DLsite / asmr.one」与云端「DLsite 已购」入口：落到来源预选好的搜索页
                seedSourceTab = if (i.source == "asmrone") 3 else 2
                seedQuery = i.query
                if (displayMode != DisplayMode.ONLINE) searchPageOpen = true
            }
        }
        runCatching { listState.scrollToItem(0) }
    }
    // 搜索页关掉后把来源种子清回 0：下次从顶栏放大镜进来要回到「曲目 / 作品」，
    // 不能还停在上一轮的 DLsite 云端栏。
    var searchPageWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(searchPageOpen) {
        if (searchPageOpen) {
            searchPageWasOpen = true
        } else if (searchPageWasOpen) {
            // 只在「打开过又关闭」时清空种子；在线显示模式下搜索页从 never-open，不能误清外部搜索入口带进来的条件
            searchPageWasOpen = false
            seedSourceTab = 0
            seedQuery = null
        }
    }

    // 二级页面（下载页 / 作品页 / asmr.one 选文件）打开期间要通知外层「别接左右划切页」。
    // 这些页面里是 WebView：右滑会被当成「切到播放页」，网页自己的横向手势反而抢不到事件。
    // 用回调往上报而不是读 VM：这是纯 UI 层的临时状态，不该进 ViewModel。
    LaunchedEffect(downloadCode, buyCode, asmrBrowse, cloudNav.stack, searchPageOpen, detailCoverOverlay) {
        onOverlayChange(
            downloadCode != null || buyCode != null || asmrBrowse != null ||
                cloudNav.isOpen || searchPageOpen || detailCoverOverlay,
        )
    }

    downloadCode?.let { code ->
        DlsiteDownloadScreen(vm, code, owned = true) { downloadCode = null }
        return
    }
    buyCode?.let { code ->
        DlsiteDownloadScreen(vm, code, owned = false) { buyCode = null }
        return
    }
    asmrBrowse?.let { w ->
        DlsiteDownloadScreen(
            vm = vm,
            code = w.code ?: ("W" + w.id),
            owned = true,
            startUrl = com.kiite.player.data.AsmrOneClient.workPageUrl(w),
            heading = "asmr.one · " + (w.code ?: w.id.toString()),
            hint = "网页仅供浏览，请回列表点「下载」直接保存到曲库",
        ) { asmrBrowse = null }
        return
    }
    if (cloudNav.isOpen) {
        CloudNavHost(vm = vm, nav = cloudNav)
        return
    }

    if (showRootPicker) {
        FolderPickerDialog(
            start = settings.rootPath?.let { File(it) }?.takeIf { it.isDirectory } ?: Permissions.storageRoot(),
            onPick = {
                showRootPicker = false
                vm.setRoot(it.absolutePath)
            },
            onDismiss = { showRootPicker = false },
        )
    }

    scriptPickerTrack?.let { track ->
        ScriptPickerDialog(
            start = File(track.folderPath).takeIf { it.isDirectory } ?: Permissions.storageRoot(),
            hasManual = manualLinks.containsKey(track.path),
            onPick = {
                scriptPickerTrack = null
                vm.assignScript(track.path, it.absolutePath)
            },
            onPickUri = { uri ->
                scriptPickerTrack = null
                vm.assignScriptFromUri(track.path, uri)
            },
            onClear = {
                scriptPickerTrack = null
                vm.clearScript(track.path)
            },
            onDismiss = { scriptPickerTrack = null },
        )
    }

    if (displayMode == DisplayMode.ONLINE) {
        val topBar = LocalTopBarMetrics.current
        Box(Modifier.fillMaxSize().padding(top = topBar.safeTop)) {
            ProjectList(
                vm = vm,
                scan = scan,
                coverOf = { vm.dlsiteCoverOf(it) },
                currentPath = currentTrack?.path,
                onPickScript = {},
                onDownload = { downloadCode = it },
                onBuy = { buyCode = it },
                onAsmrBrowse = { asmrBrowse = it },
                onAsmrPick = { cloudNav.openPicker(it) },
                onAsmrDetail = {
                    cloudNav.openDetail(com.kiite.player.core.CloudSource.ASMR_ONE, it.id.toString())
                },
                onDlsiteDetail = {
                    cloudNav.openDetail(com.kiite.player.core.CloudSource.DLSITE, it)
                },
                onOpen = { vm.selectProject(it) },
                showSearch = false,
                searchOnly = true,
                onlineOnly = true,
                initialSourceTab = if (seedSourceTab >= 2) seedSourceTab else 3,
                initialQuery = seedQuery,
                listState = listState,
                header = {
                    Column(Modifier.fillMaxWidth().padding(start = Spacing.lg + ControlSize.bar + Spacing.sm, end = Spacing.md, top = Spacing.sm)) {
                        Text(
                            "在线内容",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "云端探索 · 收藏与已购（受限模式下同样可用）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                onOpenFavorites = { cloudNav.openFavorites() },
                onChangeRoot = openRootPicker,
                reportOpen = scriptReportOpen,
                onReportChange = { scriptReportOpen = it },
            )
        }
        return
    }

    val rootPath = settings.rootPath
    if (!restrictedMode) {
        if (rootPath == null) {
            EmptyLibrary(onChoose = openRootPicker)
            return
        }

        // 根目录失效（被删/移动/SD 卡拔出/权限收回）：给明确的修复路径，而不是停在旧列表
        if (!File(rootPath).isDirectory) {
            ErrorState(
                title = "曲库目录不存在或不可读",
                description = rootPath + "\n目录可能已被删除、移动，或存储权限被收回。重新选择一个目录即可恢复使用。",
                icon = Icons.Default.FolderOpen,
                action = { PrimaryAction(text = "重新选择文件夹", onClick = openRootPicker) },
            )
            return
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WideScreenMinWidth
        // 顶栏是浮层、不再占 Scaffold 的布局位（见 AppRoot 的 FloatingTopBar 注释）：
        // 页面自己让出「状态栏 / 刘海」的那一截，列表再让出「栏高」。
        val topBar = LocalTopBarMetrics.current
        val project = selectedProject
        // 本地作品详情页与云端详情统一：进入详情后底部只保留迷你播放条，隐藏页面切换胶囊
        val localDetailOpen = project != null
        androidx.compose.runtime.DisposableEffect(localDetailOpen) {
            if (localDetailOpen) vm.setMiniBarOnly(true)
            onDispose { if (localDetailOpen) vm.setMiniBarOnly(false) }
        }
        Box(Modifier.fillMaxSize()) {
        if (wide) {
            // 宽屏（横屏/平板）：列表与详情并排，避免上下卡片挤在一起
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight().padding(top = topBar.safeTop)) {
                    RootHeader(
                        rootPath = rootPath.orEmpty(),
                        scanning = scanning,
                        projectCount = scan?.projectCount ?: 0,
                        trackCount = scan?.trackCount ?: 0,
                        matched = scan?.withScriptCount ?: 0,
                                                onToggleSearch = { searchPageOpen = true },
                        onOpenOnline = openCloudExplorePage,
                        onRescan = { vm.refreshCloudShelf(); vm.rescan() },
                        onChangeRoot = openRootPicker,
                        onOpenReport = { scriptReportOpen = true },
                    )
                    if (scanning && scan == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    ProjectList(
                        vm = vm,
                        scan = scan,
                        coverOf = { vm.dlsiteCoverOf(it) },
                        currentPath = currentTrack?.path,
                        onPickScript = { scriptPickerTrack = it },
                        onDownload = { downloadCode = it },
                        onBuy = { buyCode = it },
                        onAsmrBrowse = { asmrBrowse = it },
                        onAsmrPick = { cloudNav.openPicker(it) },
                        onAsmrDetail = {
                            cloudNav.openDetail(com.kiite.player.core.CloudSource.ASMR_ONE, it.id.toString())
                        },
                        onDlsiteDetail = {
                            cloudNav.openDetail(com.kiite.player.core.CloudSource.DLSITE, it)
                        },
                        onOpen = { vm.selectProject(it) },
                        showSearch = false,
                        listState = listState,
                        filters = libraryFilters,
                        compact = true,
                        onChangeRoot = openRootPicker,
                        reportOpen = scriptReportOpen,
                        onReportChange = { scriptReportOpen = it },
                    )
                }
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                Column(Modifier.weight(1f).fillMaxHeight().padding(top = topBar.safeTop)) {
                    // 宽屏没有「翻页」这回事，左右是并排的，所以不做缩放，
                    // 只让右栏内容换一下（纯淡），免得硬切一下显得左边点了个寂寞
                    AnimatedContent(
                        targetState = project,
                        transitionSpec = { fadeThrough() },
                        label = "wideDetail",
                    ) { openPath ->
                        val target = openPath?.let { id -> scan?.projects?.firstOrNull { it.path == id } }
                        if (target == null) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    "从左侧选择一个作品查看详情",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            ProjectDetail(
                                vm = vm,
                                project = target,
                                currentPath = currentTrack?.path,
                                onBack = { vm.selectProject(null) },
                                onPickScript = { scriptPickerTrack = it },
                                onDownload = { downloadCode = it },
                                onPlayDlsite = {
                                cloudNav.openDetail(com.kiite.player.core.CloudSource.DLSITE, it)
                            },
                                listState = detailListState,
                                onOverlayChange = { open -> detailCoverOverlay = open },
                            )
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(top = topBar.safeTop)) {
                // 转场原点：同一个持有者跨进/出复用（返回时要用「当时点的那张卡」的位置）
                val zoomOrigin = remember { ZoomOrigin() }
                // 大标题不再钉在顶部：交给 ProjectList 当列表第一项（iOS large title），
                // 往上滑时它随列表滚进磨砂条后面，顶栏的小标题接手。
                // 头部与首张卡片之间那截固定空档也随之消失。
                if (scanning && scan == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                // 列表 ↔ 作品详情：从被点的那张卡片位置放大进来（原点见 theme/ZoomOrigin.kt）。
                // 之前是硬切，点一下整页换内容，像被吞掉了；现在详情从卡片处「长开」，
                // 返回时缩回同一个点 —— 用户能感觉到「这是刚才那个作品」。
                AnimatedContent(
                    targetState = project,
                    transitionSpec = {
                        val origin = zoomOrigin.transformOrigin()
                        if (targetState != null) {
                            // 进详情：只有详情在动，列表原地淡出（两层一起缩放会糊成一团）
                            (zoomIn(origin) togetherWith veilOut())
                                .using(SizeTransform(clip = false))
                        } else {
                            // 返回：详情缩回卡片，列表原地露出来
                            (veilIn() togetherWith zoomOut(origin))
                                .using(SizeTransform(clip = false))
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        // 内容区矩形是缩放原点的分母。这里只写普通字段：写 snapshot state
                        // 会让「顶栏收起」那几帧把整个曲库重组成一帧一帧的重排
                        .onGloballyPositioned { zoomOrigin.containerRect = it.boundsInRoot() },
                    label = "projectOpen",
                ) { openPath ->
                    // 详情页的数据要从目标 path 反查，不能直接用 project：
                    // 返回时 project 已经是 null，而旧内容还要再画一帧退场
                    val target = openPath?.let { id -> scan?.projects?.firstOrNull { it.path == id } }
                    if (target == null) {
                        CompositionLocalProvider(LocalZoomOrigin provides zoomOrigin) {
                            ProjectList(
                                vm = vm,
                                scan = scan,
                                coverOf = { vm.dlsiteCoverOf(it) },
                                currentPath = currentTrack?.path,
                                onPickScript = { scriptPickerTrack = it },
                                onDownload = { downloadCode = it },
                                onBuy = { buyCode = it },
                                onAsmrBrowse = { asmrBrowse = it },
                                onAsmrPick = { cloudNav.openPicker(it) },
                        onAsmrDetail = {
                            cloudNav.openDetail(com.kiite.player.core.CloudSource.ASMR_ONE, it.id.toString())
                        },
                        onDlsiteDetail = {
                            cloudNav.openDetail(com.kiite.player.core.CloudSource.DLSITE, it)
                        },
                                onOpen = { vm.selectProject(it) },
                                showSearch = false,
                                listState = listState,
                                filters = libraryFilters,
                                // 大标题块：ProjectList 把它当列表第一项塞进滚动容器
                                header = {
                                    RootHeader(
                                        rootPath = rootPath.orEmpty(),
                                        scanning = scanning,
                                        projectCount = scan?.projectCount ?: 0,
                                        trackCount = scan?.trackCount ?: 0,
                                        matched = scan?.withScriptCount ?: 0,
                                                                                onToggleSearch = { searchPageOpen = true },
                        onOpenOnline = openCloudExplorePage,
                                        onRescan = { vm.refreshCloudShelf(); vm.rescan() },
                                        onChangeRoot = openRootPicker,
                                        onOpenReport = { scriptReportOpen = true },
                                    )
                                },
                                onChangeRoot = openRootPicker,
                                reportOpen = scriptReportOpen,
                                onReportChange = { scriptReportOpen = it },
                            )
                        }
                    } else {
                        ProjectDetail(
                            vm = vm,
                            project = target,
                            currentPath = currentTrack?.path,
                            onBack = { vm.selectProject(null) },
                            onPickScript = { scriptPickerTrack = it },
                            onDownload = { downloadCode = it },
                            onPlayDlsite = {
                                cloudNav.openDetail(com.kiite.player.core.CloudSource.DLSITE, it)
                            },
                            listState = detailListState,
                            // 窄屏二级页没有大标题垫在顶栏下：顶栏常驻磨砂，别留一条透明的空带
                            frostTopBar = true,
                            onOverlayChange = { open -> detailCoverOverlay = open },
                        )
                    }
                }
            }
        }
        // 「回到顶部」：翻了之后才出现，叠在列表右下角（抬高到悬浮玻璃底栏之上）
        // 用 popIn/popOut 而不是 if：整颗按钮硬出现/硬消失，在一屏静止内容里非常扎眼
        AnimatedVisibility(
            visible = !wide && project == null && !searchPageOpen && scrolledDown,
            enter = popIn(),
            exit = popOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = Spacing.lg, bottom = LocalBottomBarInset.current + LibraryDim.box4),
        ) {
            androidx.compose.material3.FilledTonalIconButton(
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
            ) {
                Icon(Icons.Default.KeyboardArrowUp, "回到顶部")
            }
        }
        // 独立搜索页：点顶栏放大镜后整页盖上来（宽屏也盖），自带「← 搜索」顶栏。
        // 用二级页的推入/推出，和下载页、作品页保持同一套节奏。
        androidx.activity.compose.BackHandler(enabled = searchPageOpen) { searchPageOpen = false }
        AnimatedVisibility(
            visible = searchPageOpen,
            enter = pagePushIn(),
            exit = pagePushOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().padding(top = topBar.safeTop)) {
                    SearchTopBar(onBack = { searchPageOpen = false })
                    ProjectList(
                        vm = vm,
                        scan = scan,
                        coverOf = { vm.dlsiteCoverOf(it) },
                        currentPath = currentTrack?.path,
                        onPickScript = { scriptPickerTrack = it },
                        onDownload = { downloadCode = it },
                        onBuy = { buyCode = it },
                        onAsmrBrowse = { asmrBrowse = it },
                        onAsmrPick = { cloudNav.openPicker(it) },
                        onAsmrDetail = {
                            cloudNav.openDetail(com.kiite.player.core.CloudSource.ASMR_ONE, it.id.toString())
                        },
                        onDlsiteDetail = {
                            cloudNav.openDetail(com.kiite.player.core.CloudSource.DLSITE, it)
                        },
                        // 从搜索结果打开作品：先关掉搜索页，让详情正常从卡片位置长出来
                        onOpen = {
                            searchPageOpen = false
                            vm.selectProject(it)
                        },
                        showSearch = true,
                        searchOnly = true,
                        // 首页「DLsite / asmr.one」入口带来的来源（否则为 0，与改动前一致）
                        initialSourceTab = seedSourceTab,
                        initialQuery = seedQuery,
                        listState = searchListState,
                        header = null,
                        onChangeRoot = openRootPicker,
                        reportOpen = scriptReportOpen,
                        onReportChange = { scriptReportOpen = it },
                    )
                }
            }
        }
        }
    }
}

@Composable
internal fun EmptyLibrary(onChoose: () -> Unit) {
    EmptyState(
        title = "还没有选择曲库目录",
        description = "选一个装着 ASMR 解压文件夹的目录。应用会把每部作品识别成一个「总项目」，" +
            "并把它的全部音频统合在一起展示。",
        icon = Icons.Default.FolderOpen,
        action = { PrimaryAction(text = "选择文件夹", onClick = onChoose) },
    )
}

/** 独立搜索页的顶栏：左返回、居中「搜索」标题。 */
@Composable
internal fun SearchTopBar(onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(TouchTarget.min)
            .padding(horizontal = Spacing.xs),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(Icons.Default.ArrowBack, "返回曲库")
        }
        Text(
            "搜索",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
internal fun RootHeader(
    rootPath: String,
    scanning: Boolean,
    projectCount: Int,
    trackCount: Int,
    matched: Int,
    onToggleSearch: () -> Unit,
    onRescan: () -> Unit,
    onChangeRoot: () -> Unit,
    onOpenReport: () -> Unit,
    onOpenOnline: () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth()) {
    // 大标题：曲库的「名字」放在内容里（参考图 4），跟着内容一起滚走；
    // 上滑之后由顶栏里那颗小标题接手 —— 以前这颗一直是固定在顶栏里的。
    androidx.compose.material3.Text(
        "作品",
        modifier = Modifier.padding(start = Spacing.lg + ControlSize.bar + Spacing.sm, top = Spacing.sm),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
    )
    // 压成一行（目录名 + 统计 + 图标），搜索框收到放大镜里，把高度让给音频列表
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xxs, top = Spacing.xxs, bottom = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiuixText(
            rootPath.substringAfterLast('/').ifBlank { rootPath } + "　" +
                projectCount + " 项目 · " + trackCount + " 音频 · " + matched + " 台本",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        MiuixIconButton(modifier = Modifier.size(TouchTarget.min), onClick = onOpenOnline) {
            Icon(Icons.Default.Cloud, "云端探索")
        }
        MiuixIconButton(modifier = Modifier.size(TouchTarget.min), onClick = onToggleSearch) {
            Icon(Icons.Default.Search, "搜索")
        }
        MiuixIconButton(modifier = Modifier.size(TouchTarget.min), onClick = onRescan, enabled = !scanning) {
            Icon(Icons.Default.Refresh, if (scanning) "扫描中" else "重新扫描")
        }
        // 台本匹配报告：扫描完一眼看哪些作品没台本，缺的逐首指定
        MiuixIconButton(modifier = Modifier.size(TouchTarget.min), onClick = onOpenReport) {
            Icon(Icons.Default.Description, "台本匹配报告")
        }
        MiuixIconButton(modifier = Modifier.size(TouchTarget.min), onClick = onChangeRoot) { Icon(Icons.Default.Folder, "更换目录") }
    }
    }
}

/**
 * 曲库搜索框：带一键清空，横竖屏共用。
 *
 * 这里**不用** Miuix 的 TextField：它内部按 Miuix 自己的字阶排版（18sp 左右、64dp 高），
 * 和下面 32dp 的筛选 chip 并排会明显一大一小。输入框保持 M3 + 项目圆角令牌。
 */
@Composable
internal fun LibrarySearchField(
    query: String,
    onQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSubmit: (String) -> Unit = {},
    /** 独立搜索页用：一进页面就把焦点交给输入框、弹出键盘。 */
    autoFocus: Boolean = false,
) {
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            kotlinx.coroutines.delay(80)
            runCatching { focusRequester.requestFocus() }
        }
    }
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        modifier = if (autoFocus) modifier.focusRequester(focusRequester) else modifier,
        shape = asmrShape(Radius.pill),
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            imeAction = androidx.compose.ui.text.input.ImeAction.Search,
        ),
        // 按回车/搜索键才算「提交」：这里才写进历史，边打字边记会把每个前缀都塞进去
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
            onSearch = {
                onSubmit(query)
                focusManager.clearFocus()
            },
        ),
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Close, "清空搜索") }
            }
        },
        placeholder = { Text("搜索作品名 / RJ 编号 / 曲目名") },
    )
}

/**
 * 搜索历史：只在「搜索框展开、还没输入」时出现，点了直接填回搜索框。
 */
@Composable
internal fun SearchHistoryRow(
    history: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (history.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "搜索历史",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onClear) { Text("清空", style = MaterialTheme.typography.labelMedium) }
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            history.forEach { item ->
                AsmrFilterChip(
                    selected = false,
                    onClick = { onPick(item) },
                    label = {
                        Text(
                            item,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
    }
}

/**
 * 曲库列表的筛选条件（搜索词 / 台本 / 分级 / 社团 / 标签 / 声优 / 自定义标签 / 系列 / 只看收藏）。
 *
 * 由 [LibraryContent] 持有，而不是放在 [ProjectList] 内部：窄屏进作品详情时
 * AnimatedContent 会把列表换下组合，放在列表里的筛选状态会在返回时整组重置
 * （筛过的作品全回来了，滚动位置指向的也是另一批卡片）。
 * 页面层持有后，进详情、进二级页、播放页盖上来再返回，筛选与列表位置都能原样恢复。
 *
 * 宽屏左右分栏共用同一份；独立搜索页用的是自己的一份（缺省值），不串条件。
 */
@Stable
internal class LibraryFilterState {
    val query = mutableStateOf("")
    val scriptFilter = mutableIntStateOf(0)
    val ratingFilter = mutableIntStateOf(0)
    val circleFilter = mutableStateOf<String?>(null)
    val tagFilter = mutableStateOf<String?>(null)
    val vaFilter = mutableStateOf<String?>(null)
    val customTagFilter = mutableStateOf<String?>(null)
    val seriesFilter = mutableStateOf<String?>(null)
    val favoriteOnly = mutableStateOf(false)
    val originFilter = mutableStateOf<String?>(null)

    companion object {
        /** 把十项条件存成字符串列表，进程重建后恢复（空串表示 null）。 */
        val Saver = listSaver<LibraryFilterState, String>(
            save = { s ->
                listOf(
                    s.query.value,
                    s.scriptFilter.intValue.toString(),
                    s.ratingFilter.intValue.toString(),
                    s.circleFilter.value.orEmpty(),
                    s.tagFilter.value.orEmpty(),
                    s.vaFilter.value.orEmpty(),
                    s.customTagFilter.value.orEmpty(),
                    s.seriesFilter.value.orEmpty(),
                    if (s.favoriteOnly.value) "1" else "0",
                    s.originFilter.value.orEmpty(),
                )
            },
            restore = { v ->
                LibraryFilterState().apply {
                    query.value = v.getOrElse(0) { "" }
                    scriptFilter.intValue = v.getOrNull(1)?.toIntOrNull() ?: 0
                    ratingFilter.intValue = v.getOrNull(2)?.toIntOrNull() ?: 0
                    circleFilter.value = v.getOrNull(3)?.takeIf { it.isNotEmpty() }
                    tagFilter.value = v.getOrNull(4)?.takeIf { it.isNotEmpty() }
                    vaFilter.value = v.getOrNull(5)?.takeIf { it.isNotEmpty() }
                    customTagFilter.value = v.getOrNull(6)?.takeIf { it.isNotEmpty() }
                    seriesFilter.value = v.getOrNull(7)?.takeIf { it.isNotEmpty() }
                    favoriteOnly.value = v.getOrNull(8) == "1"
                    originFilter.value = v.getOrNull(9)?.takeIf { it.isNotEmpty() }
                }
            },
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ProjectList(
    vm: MainViewModel,
    scan: ScanResult?,
    coverOf: (String) -> String?,
    currentPath: String?,
    onPickScript: (TrackEntry) -> Unit,
    onDownload: (String) -> Unit,
    /** DLsite 在线搜索里未购作品的入口：打开作品页（购买/详情）。 */
    onBuy: (String) -> Unit,
    /** asmr.one 免费站：「浏览」打开作品页 WebView 手动翻看。 */
    onAsmrBrowse: (com.kiite.player.core.AsmrOneWork) -> Unit,
    /** asmr.one 免费站：「下载」打开文件选择页（确认后原生下载）。 */
    onAsmrPick: (com.kiite.player.core.AsmrOneWork) -> Unit,
    /** 打开云端详情（asmr.one 完整详情 / DLsite 基础详情）。 */
    onAsmrDetail: (com.kiite.player.core.AsmrOneWork) -> Unit = {},
    onDlsiteDetail: (String) -> Unit = {},
    onOpen: (String) -> Unit,
    /** 是否显示搜索框（默认收起，点顶部放大镜展开）。 */
    showSearch: Boolean = true,
    /** 横屏（宽屏）：只留搜索 + 筛选下拉，把高度让给列表。 */
    compact: Boolean = false,
    /**
     * 独立搜索页模式：只渲染「搜索框 + 搜索历史 + 命中结果」，不铺大标题、筛选头，
     * 空查询时也不把整个曲库当结果铺出来。由曲库顶栏点放大镜打开。
     */
    searchOnly: Boolean = false,
    /**
     * 打开时预选的搜索来源：0 曲目 / 1 作品 / 2 DLsite 在线 / 3 asmr.one。
     *
     * 首页「DLsite / asmr.one」入口用它把来源直接落到云端那一栏，用户只要输入关键词
     * 就是在那两个站里搜；不给的话（默认 0）与改动前完全一致。
     */
    initialSourceTab: Int = 0,
    /** 外部搜索入口预填的关键词（如云端发现页的搜索框）。 */
    initialQuery: String? = null,
    /** 在线模式：只渲染在线内容（搜索 + 云端探索结果），不依赖本地曲库。 */
    onlineOnly: Boolean = false,
    /** 在线模式头部「收藏中心」入口。 */
    onOpenFavorites: () -> Unit = {},
    /** 由外层持有，便于「上滑收起顶部 / 回到顶部」。 */
    listState: LazyListState,
    /**
     * 筛选条件。由 [LibraryContent] 传同一个实例进来，列表因进详情等离开组合再回来时条件不丢；
     * 缺省自己新建一份（独立搜索页用）。
     */
    filters: LibraryFilterState = rememberSaveable(saver = LibraryFilterState.Saver) { LibraryFilterState() },
    /** 空态下「重新选择文件夹」的入口。 */
    onChangeRoot: () -> Unit,
    /** 台本匹配报告的开关（状态在外层：曲库顶栏与筛选弹窗都能打开）。 */
    reportOpen: Boolean,
    onReportChange: (Boolean) -> Unit,
    /**
     * 大标题块（曲库标题 + 统计 + 图标）。非空时它和筛选头一起作为列表的前两项进
     * 滚动容器（iOS large title：往上滑跟着滚走、滚进磨砂条后面）。
     * 宽屏左栏标题仍固定在栏外，传 null。
     */
    header: (@Composable () -> Unit)? = null,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val displayMode = DisplayMode.of(settings.displayMode)
    val restrictedMode by vm.restrictedMode.collectAsStateWithLifecycle()
    val permissionCtx = androidx.compose.ui.platform.LocalContext.current
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    // 扫描失败原因：不再只靠一闪而过的提示，列表顶部保留可见的报告与重试入口
    val scanError by vm.scanError.collectAsStateWithLifecycle()
    // 扫描实时进度：大曲库扫描期间给个递增计数，用户知道没有卡住
    val scanProgress by vm.scanProgress.collectAsStateWithLifecycle()
    // 手动分级 / DLsite 识别结果变化时，列表里的分级标签与「成人/全年龄」筛选也要刷新
    val manualRatings by vm.manualRatings.collectAsStateWithLifecycle()
    val dlsiteMeta by vm.dlsite.collectAsStateWithLifecycle()
    // 「暂时显示」只活在内存里，但它会让过滤结果变化，必须进重组依赖
    val revealedR18 by vm.revealedR18.collectAsStateWithLifecycle()
    // 自选头图变化时，列表与详情页的封面要立刻跟着换
    val coverOverrides by vm.coverOverrides.collectAsStateWithLifecycle()
    // 自定义标签变化时，筛选与标签展示也要刷新
    val manualTags by vm.manualTags.collectAsStateWithLifecycle()
    // 作品级编辑（自定义名称 / 收藏置顶）变化时，标题、排序与置顶要刷新
    val workMetaMap by vm.workMeta.collectAsStateWithLifecycle()
    // 最近播放 / 最常播放排序需要历史记录
    val history by vm.history.collectAsStateWithLifecycle()
    val coverage by vm.coverage.collectAsStateWithLifecycle()
    val ignoredPaths by vm.ignoredScriptTracks.collectAsStateWithLifecycle()
    val all = remember(scan, coverage) {
        scan?.projects.orEmpty().map { project ->
            val available = vm.tracksOfProject(project.path).count { coverage[it.path]?.available ?: it.hasScript }
            project.copy(scriptCount = available)
        }
    }
    // 筛选状态委托给页级持有者（见 LibraryFilterState 注释）：本函数内继续用普通变量读写，
    // 进详情再返回时条件不变，列表也不必重扫一遍筛选项。
    var query by filters.query
    LaunchedEffect(initialQuery, onlineOnly) {
        if (!initialQuery.isNullOrBlank()) query = initialQuery
    }
    // 筛选拆成两个：台本（有/无）+ 年龄限制（成人/全年龄），各自二级弹窗
    var scriptFilter by filters.scriptFilter
    var ratingFilter by filters.ratingFilter
    var scriptSheet by remember { mutableStateOf(false) }
    var ratingSheet by remember { mutableStateOf(false) }
    var batch by remember { mutableStateOf(false) }
    var circleFilter by filters.circleFilter
    var tagFilter by filters.tagFilter
    var vaFilter by filters.vaFilter
    var customTagFilter by filters.customTagFilter
    // 系列筛选：按 WorkMeta.series（组曲名）过滤
    var seriesFilter by filters.seriesFilter
    // 只看收藏
    var favoriteOnly by filters.favoriteOnly
    // 云端来源筛选：DLsite 已购 / asmr.one 收藏
    var originFilter by filters.originFilter
    // 智能收藏：把「关键词 + 标签 + 收藏 + 分级」存成命名集合，一键整体应用
    val smartCollections by vm.smartCollections.collectAsStateWithLifecycle()
    // DLsite：已购列表（标记在线结果是否已购）与融合进搜索页的云端探索状态
    val purchases by vm.purchases.collectAsStateWithLifecycle()
    val cloudExploreState by vm.cloudExplore.collectAsStateWithLifecycle()
    var cloudSortDlsite by rememberSaveable { mutableStateOf("owned") }
    var cloudSortAsmr by rememberSaveable { mutableStateOf("dl_count") }
    var cloudSubtitleOnly by rememberSaveable { mutableStateOf(false) }
    // kikoeru 云端探索：正序/倒序 + 分类（社团 / 声优 / 标签 单选）+ 账号登录
    val exploreFacets by vm.cloudExploreFacets.collectAsStateWithLifecycle()
    var cloudAscending by rememberSaveable { mutableStateOf(false) }
    var cloudTagId by remember { mutableStateOf<Long?>(null) }
    var cloudTagName by remember { mutableStateOf<String?>(null) }
    var cloudCircleId by remember { mutableStateOf<Long?>(null) }
    var cloudCircleName by remember { mutableStateOf<String?>(null) }
    var cloudVaId by remember { mutableStateOf<String?>(null) }
    var cloudVaName by remember { mutableStateOf<String?>(null) }
    var cloudSortSheet by remember { mutableStateOf(false) }
    var cloudFilterSheet by remember { mutableStateOf(false) }
    var showKikoeruLogin by remember { mutableStateOf(false) }
    // 搜索历史：只在搜索框展开、且还没输入时显示（见 SearchHistoryRow）
    val searchHistory by vm.searchHistory.collectAsStateWithLifecycle()
    // 曲库在线收藏区：asmr.one 喜欢（含缓存）+ 本机收藏（云端）+ DLsite 已购未下载
    val cloudFav by vm.cloudFavoritesState.collectAsStateWithLifecycle()
    val localFavs by vm.localFavorites.collectAsStateWithLifecycle()
    // 统一读任务看板：进度、下载中判断、自动解压都从同一份任务列表派生
    val downloadTasks by vm.downloadTasks.collectAsStateWithLifecycle()
    // DLsite 已购 zip 下载完成后自动解压入库（只导入一次）；按任务 id 触发，避免状态抖动重复解压
    val autoExtractTask = downloadTasks.firstOrNull { t ->
        t.kind == com.kiite.player.core.DownloadTaskKind.DLSITE &&
            t.status == com.kiite.player.core.DownloadTaskStatus.COMPLETED &&
            !t.imported &&
            t.savedPaths.any { it.endsWith(".zip", ignoreCase = true) }
    }
    LaunchedEffect(autoExtractTask?.id) {
        if (autoExtractTask != null) vm.extractDownloaded(autoExtractTask.id)
    }
    var smartSaveSheet by remember { mutableStateOf(false) }
    var smartManageSheet by remember { mutableStateOf(false) }
    // 筛选一变列表内容就变，但 LazyColumn 会按 key 锚定在原来的作品上，
    // 新出现在上方的作品全被藏在视口外——看起来就像「点了没反应」。
    // 任何整体性改变筛选的操作都把列表带回顶部，让变化立刻可见。
    val listScope = rememberCoroutineScope()
    val scrollListToTop = { listScope.launch { listState.animateScrollToItem(0) } }
    // 首页入口带过来的一次性条件（排序 / 筛选 / 指定作品）：应用一次就通知 VM 清空。
    // 放在这里而不是页面顶层，是因为它要写的就是上面这批筛选状态；
    // 位置也在 `all.isEmpty()` 提前返回之前，空曲库时同样能带走「打开某部作品」。
    // libraryIntent 统一由 LibraryContent 原子消费并写入 libraryFilters / 跳转状态，这里不再重复订阅消费
    val applySmart: (com.kiite.player.data.SmartCollection) -> Unit = { c ->
        query = c.query
        customTagFilter = c.tag
        favoriteOnly = c.onlyFavorite
        ratingFilter = c.rating ?: 0
        vm.say("已应用智能收藏「" + c.name + "」")
        scrollListToTop()
    }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 排序 / 批量收进二级弹窗，保证这些按键永远在可视范围内
    var sortSheet by remember { mutableStateOf(false) }
    // 长按进入批量后，单选一个作品可直接「编辑名称 / 收藏置顶」
    var quickEdit by remember { mutableStateOf<ProjectEntry?>(null) }
    // 批量删除的确认框与「同时删文件」勾选（和详情页单条删除同一套语义）
    var batchDeleteConfirm by remember { mutableStateOf(false) }
    var batchDeleteFiles by remember { mutableStateOf(false) }
    // 批量删除后部分失败的报告（项目名 + 原因），非空时弹报告框
    var batchFailures by remember { mutableStateOf<List<String>>(emptyList()) }
    // 批量把所选项目标级 / 加进播放队列；标级走可撤销的批量接口
    val markSelected: (com.kiite.player.core.WorkRating) -> Unit = { rating ->
        vm.setRatingsBatch(all.filter { selected.contains(it.path) }, rating)
        selected = emptySet()
    }
    val addSelectedToQueue: () -> Unit = {
        vm.addProjectsToQueue(selected)
        selected = emptySet()
    }
    // 本地作品的云端来源：编号命中 asmr.one 收藏 / DLsite 已购，下载到本地后仍保留标签
    val asmrFavoriteCodes = remember(cloudFav.asmrFavoriteWorks, localFavs) {
        buildSet {
            cloudFav.asmrFavoriteWorks.forEach { c ->
                c.sourceId.trim().uppercase().takeIf { it.isNotEmpty() }?.let(::add)
            }
            localFavs.forEach { f ->
                if (f.work.source == com.kiite.player.core.CloudSource.ASMR_ONE) {
                    f.work.sourceId.trim().uppercase().takeIf { it.isNotEmpty() }?.let(::add)
                }
            }
        }
    }
    val dlsiteOwnedCodes = remember(purchases) {
        purchases.mapNotNull { p -> p.code.trim().uppercase().takeIf { it.isNotEmpty() } }.toSet()
    }
    val localOrigins: Map<String, Set<String>> = remember(all, dlsiteMeta, asmrFavoriteCodes, dlsiteOwnedCodes) {
        buildMap {
            all.forEach { p ->
                val codes = listOfNotNull(
                    p.code?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
                    vm.dlsiteCodeFor(p.path)?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
                ).toSet()
                val origins = buildSet {
                    if (codes.any { it in dlsiteOwnedCodes }) add(LibraryOrigin.DLSITE_OWNED)
                    if (codes.any { it in asmrFavoriteCodes }) add(LibraryOrigin.ASMR_FAVORITE)
                }
                if (origins.isNotEmpty()) put(p.path, origins)
            }
        }
    }
    // 当前筛选条件快照（纯数据）：界面 chips、空态、清空都围绕它来，筛选规则在 core 里单测
    val spec = LibraryFilterSpec(
        query = query,
        script = scriptFilter,
        rating = ratingFilter,
        circle = circleFilter,
        tag = tagFilter,
        voiceActor = vaFilter,
        customTag = customTagFilter,
        series = seriesFilter,
        favoriteOnly = favoriteOnly,
        origin = originFilter,
    )
    val applySpec: (LibraryFilterSpec) -> Unit = { next ->
        query = next.query
        scriptFilter = next.script
        ratingFilter = next.rating
        circleFilter = next.circle
        tagFilter = next.tag
        vaFilter = next.voiceActor
        customTagFilter = next.customTag
        seriesFilter = next.series
        favoriteOnly = next.favoriteOnly
        originFilter = next.origin
    }
    val base = remember(
        all, spec, settings.hideR18, manualRatings, dlsiteMeta, revealedR18,
        manualTags, workMetaMap, localOrigins,
    ) {
        all.filter { p ->
            val work = vm.dlsiteOf(p.path)
            spec.matches(
                LibraryFilterItem(
                    title = projectTitle(vm, p),
                    dlsiteTitle = work?.title,
                    dlsiteCircle = work?.circle,
                    dlsiteTags = work?.tags.orEmpty(),
                    voiceActors = work?.voiceActors.orEmpty(),
                    customTags = vm.tagsOf(p),
                    series = vm.seriesOf(p),
                    favorite = vm.isFavorite(p),
                    scriptCount = p.scriptCount,
                    rating = vm.ratingOf(p),
                    r18Hidden = vm.shouldHideR18(p, forceShowR18 = spec.rating == 1),
                    origins = localOrigins[p.path].orEmpty(),
                ),
            )
        }
    }
    val playedAt = remember(history.records) {
        history.records.groupBy { it.projectPath }
            .mapValues { (_, rs) -> rs.maxOf { it.lastPlayedAtMs } }
    }
    val playCount = remember(history.records) {
        history.records.groupBy { it.projectPath }
            .mapValues { (_, rs) -> rs.sumOf { it.playedCount } }
    }
    val ordered = remember(base, settings.sortMode, workMetaMap, playedAt, playCount) {
        when (settings.sortMode) {
            "code" -> base.sortedBy { (it.code ?: "zzz").lowercase() }
            "tracks" -> base.sortedBy { it.trackCount }
            // 发售日（DLsite 抓取）：未识别的排最后
            "release" -> base.sortedBy { vm.dlsiteOf(it.path)?.releaseDate?.takeIf { d -> d.isNotBlank() } ?: "￿" }
            // 添加日期：作品文件夹的修改时间
            "recent" -> base.sortedBy { java.io.File(it.path).lastModified() }
            // 最近播放 / 最常播放：按历史记录；没播过的排最后（取负让升序 = 最近/最多次在前）
            "played" -> base.sortedBy { -(playedAt[it.path] ?: 0L) }
            "plays" -> base.sortedBy { -(playCount[it.path] ?: 0) }
            else -> base.sortedBy { projectTitle(vm, it).lowercase() }
        }
    }
    // 收藏的作品永远排在最前（组内仍按上面规则），升降序只翻转组内顺序。
    // 顺序很重要：**先**按升降序排好，**再**把收藏稳定地提到最前。
    // 反过来写（先置顶再 reversed）会把收藏一起翻到列表最底部——降序时必然踩到。
    val projects = remember(ordered, settings.sortAsc, workMetaMap) {
        val inner = if (settings.sortAsc) ordered else ordered.reversed()
        inner.sortedByDescending { vm.isFavorite(it) }
    }
    // 在线收藏区：asmr.one 喜欢 + 本机收藏（云端）+ DLsite 已购未下载。
    // 已经下载成曲库本地作品（编号能在本地项目里找到）的不再重复出现在在线区。
    // 本地作品编号 → 项目路径（含按标题识别确认过的映射）；已下载判定与「打开本地」都靠它
    val localProjectByCode: Map<String, String> = remember(all, dlsiteMeta) {
        buildMap {
            all.forEach { p ->
                val code = (p.code ?: vm.dlsiteCodeOf(p))?.trim()?.uppercase()
                    ?: vm.dlsiteCodeFor(p.path)?.trim()?.uppercase()
                if (!code.isNullOrEmpty()) putIfAbsent(code, p.path)
            }
        }
    }
    val localCodes: Set<String> = localProjectByCode.keys
    // DLsite 已下载：本地曲库命中编号，或下载台账里仍有文件在磁盘（压缩包已下未解压也算）
    val downloadedDlsiteCodes: Set<String> = remember(localProjectByCode, purchases, downloadTasks, dlsiteMeta) {
        buildSet {
            addAll(localCodes)
            purchases.forEach { p ->
                val c = p.code.trim().uppercase()
                if (c.isNotEmpty() && vm.isDlsiteDownloaded(c)) add(c)
            }
        }
    }
    val pendingPurchases = vm.missingPurchases()
    val cloudShelfItems: List<CloudShelfItem> = buildList {
        val seen = HashSet<String>()
        fun addAsmr(work: com.kiite.player.core.CloudWork, badge: String) {
            if (work.source != com.kiite.player.core.CloudSource.ASMR_ONE) return
            if (settings.hideR18 && work.isR18) return
            val code = work.sourceId.trim().uppercase()
            if (code.isNotEmpty() && code in localCodes) return
            if (!seen.add(work.key)) return
            // 按「固定口径」区分来源：平台喜欢 / 歌单记作 asmr.one 喜欢，本机收藏单独标注
            val tag = if (badge == "asmr.one 喜欢" && work.key !in cloudFav.asmrLikedKeys) {
                "asmr.one 歌单"
            } else {
                badge
            }
            add(CloudShelfItem(work, tag, work.toAsmrOneWork()))
        }
        cloudFav.asmrFavoriteWorks.forEach { addAsmr(it, "asmr.one 喜欢") }
        localFavs.forEach { addAsmr(it.work, "本机收藏") }
        pendingPurchases.forEach { p ->
            val code = p.code.trim().uppercase()
            if (code.isBlank() || code in localCodes) return@forEach
            val key = runCatching { com.kiite.player.core.CloudKeys.dlsiteWork(code) }
                .getOrElse { "work:dlsite:" + code }
            if (!seen.add(key)) return@forEach
            val meta = dlsiteMeta[code]
            if (settings.hideR18 && meta?.r18 == true) return@forEach
            val cover = vm.dlsiteCoverOfCode(code) ?: meta?.coverUrl
                ?: com.kiite.player.core.DlsiteParse.coverUrlsForCode(code).firstOrNull()
            val work = com.kiite.player.core.CloudWork(
                key = key,
                source = com.kiite.player.core.CloudSource.DLSITE,
                sourceId = code,
                title = meta?.title?.takeIf { it.isNotBlank() }
                    ?: p.title?.takeIf { it.isNotBlank() } ?: code,
                circleName = meta?.circle,
                vas = meta?.voiceActors.orEmpty(),
                tags = meta?.tags.orEmpty(),
                coverUrl = cover,
                isR18 = meta?.r18 == true,
                releaseDate = meta?.releaseDate,
                purchased = true,
            )
            add(CloudShelfItem(work, "DLsite 已购未下载"))
        }
    }.let { list ->
        val q = query.trim()
        val origin = spec.origin
        list.filter { item ->
            val queryOk = q.isEmpty() ||
                item.work.title.contains(q, ignoreCase = true) ||
                item.work.sourceId.contains(q, ignoreCase = true) ||
                item.work.circleName?.contains(q, ignoreCase = true) == true ||
                item.work.tags.any { it.contains(q, ignoreCase = true) } ||
                item.work.vas.any { it.contains(q, ignoreCase = true) }
            val originOk = when (origin) {
                LibraryOrigin.DLSITE_OWNED -> item.work.source == com.kiite.player.core.CloudSource.DLSITE
                LibraryOrigin.ASMR_FAVORITE -> item.work.source == com.kiite.player.core.CloudSource.ASMR_ONE
                else -> true
            }
            queryOk && originOk
        }
    }
    val openShelfItem: (CloudShelfItem) -> Unit = { item ->
        when (item.work.source) {
            com.kiite.player.core.CloudSource.ASMR_ONE -> item.asmrWork?.let(onAsmrDetail)
            com.kiite.player.core.CloudSource.DLSITE -> onDlsiteDetail(item.work.sourceId)
            else -> Unit
        }
    }
    val startShelfDownload: (CloudShelfItem) -> Unit = { item ->
        when (item.work.source) {
            com.kiite.player.core.CloudSource.ASMR_ONE -> item.asmrWork?.let { vm.downloadAsmrOne(it) }
            com.kiite.player.core.CloudSource.DLSITE -> vm.downloadDlsiteOwned(item.work.sourceId)
            else -> Unit
        }
    }
    // 已识别的作品数量变了就重建筛选项
    val q0 = vm.dlsiteCount
    if (!onlineOnly && !restrictedMode && all.isEmpty() && cloudShelfItems.isEmpty()) {
        // 空态三分：扫描中（骨架屏）/ 扫描完没找到，不让新用户在扫描期间误以为「没找到」
        if (scanning) {
            val message = buildString {
                append("正在扫描曲库…")
                scanProgress?.let { p ->
                    append("\n已扫 ").append(p.dirsVisited).append(" 个目录 · 发现 ")
                        .append(p.tracks).append(" 首音频")
                }
            }
            LoadingState(message = message, rows = 6)
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.padding(LibraryDim.pad28),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("没有找到音频文件", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(Spacing.itemGap))
                    Text(
                        "这个目录里没有可识别的音频。请确认选中的是装着 ASMR 解压文件夹的目录，或换一个目录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(Spacing.gap14))
                    PrimaryAction(text = "重新选择文件夹", onClick = onChangeRoot)
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
    // 顶栏不再是固定条：往上滑时它才淡入成磨砂条（见 theme/TopBarScroll.kt）。
    // 宽屏左栏的标题固定不动、不会滚走，顶栏保持透明 —— 否则磨砂条会盖住那颗标题。
    if (header == null) com.kiite.player.ui.theme.TopBarClear()
    else com.kiite.player.ui.theme.TrackTopBar(listState)
    val circles = remember(q0) { vm.knownCircles() }
    val tags = remember(q0) { vm.knownTags() }
    val vas = remember(q0) { vm.knownVoiceActors() }
    val customTags = remember(q0, manualTags) { vm.knownCustomTags() }
    val seriesList = remember(workMetaMap) { vm.knownSeries() }
    // 搜索框默认收起；一旦有搜索内容就一直显示（否则没法清空）
    val searchVisible = showSearch || query.isNotBlank()
    // 大标题 + 筛选头打包成一块：窄屏时它们进 LazyColumn 当第一、二项（iOS large title），
    // 宽屏（header == null）仍留在栏外固定。以前那截「栏高」留白就是头部与首张卡片间的空档。
    val filterBlock: @Composable () -> Unit = {
    if (compact) {
        // 横屏：只留搜索 + 「筛选」下拉，把高度让给列表
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.itemGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (searchVisible) {
                LibrarySearchField(
                    query = query,
                    onQuery = {
                        query = it
                        // 清空搜索时列表会变回全量，带回顶部看到完整列表
                        if (it.isBlank()) scrollListToTop()
                    },
                    onSubmit = { vm.recordSearch(it) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(Spacing.sm))
            }
            CompactFilterMenu(
                vm = vm,
                settings = settings,
                totalCount = projects.size,
                scriptFilter = scriptFilter,
                onScriptFilter = { scriptFilter = it },
                ratingFilter = ratingFilter,
                onRatingFilter = { ratingFilter = it },
                originFilter = originFilter,
                onOrigin = { originFilter = it },
                selectedCount = selected.size,
                onMarkAdult = { markSelected(com.kiite.player.core.WorkRating.R18) },
                onMarkAllAges = { markSelected(com.kiite.player.core.WorkRating.ALL) },
                batch = batch,
                onBatch = { on ->
                    batch = on
                    if (!on) selected = emptySet()
                },
                circles = circles,
                circleFilter = circleFilter,
                onCircle = { circleFilter = it },
                tags = tags,
                tagFilter = tagFilter,
                onTag = { tagFilter = it },
                vas = vas,
                vaFilter = vaFilter,
                onVa = { vaFilter = it },
                customTags = customTags,
                customTagFilter = customTagFilter,
                onCustomTag = { customTagFilter = it },
                series = seriesList,
                seriesFilter = seriesFilter,
                onSeries = { seriesFilter = it },
                onClearMeta = {
                    circleFilter = null
                    tagFilter = null
                    vaFilter = null
                },
            )
        }
        // 横屏也显示历史：放在搜索行下面单独一行（宽屏高度富余，不必挤进同一行）
        if (searchVisible && query.isBlank()) {
            SearchHistoryRow(
                history = searchHistory,
                onPick = {
                    query = it
                    vm.recordSearch(it)
                },
                onClear = { vm.clearSearchHistory() },
            )
        }
    } else {
        Column {
        if (searchVisible) {
            LibrarySearchField(
                query = query,
                onQuery = {
                    query = it
                    // 清空搜索时列表会变回全量，带回顶部看到完整列表
                    if (it.isBlank()) scrollListToTop()
                },
                onSubmit = { vm.recordSearch(it) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.itemGap),
            )
            // 还没输入时先给历史：搜过的词点一下就回去，不用重新敲
            if (query.isBlank()) {
                SearchHistoryRow(
                    history = searchHistory,
                    onPick = {
                        query = it
                        vm.recordSearch(it)
                    },
                    onClear = { vm.clearSearchHistory() },
                )
            }
        }
        // 筛选头：**单行横滑**。常用项（排序 / 筛选 / 台本 / 年龄限制 / 收藏）按重要性排在前面，
        // 当前生效的附带条件（社团 / 声优）紧跟其后，最后是「清除筛选」。
        // 以前用 FlowRow：窄屏上正好折成两行（排序/台本/年龄限制 + 收藏/筛选），
        // 头部高度多占一整行；改成一行横滑后高度固定，右侧露出的半颗 chip 也提示可以横滑。
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsmrFilterChip(
                selected = false,
                onClick = { sortSheet = true },
                label = {
                    Text(
                        "排序 ▾" +
                            (if (settings.sortMode == "code") " 编号"
                            else if (settings.sortMode == "tracks") " 曲目"
                            else if (settings.sortMode == "release") " 发售日"
                            else if (settings.sortMode == "recent") " 添加"
                            else if (settings.sortMode == "played") " 最近播放"
                            else if (settings.sortMode == "plays") " 最常播放"
                            else " 名称") +
                            (if (settings.sortAsc) " ↑" else " ↓"),
                    )
                },
            )
            OverflowFilterMenu(
                vm = vm,
                settings = settings,
                batch = batch,
                onBatch = { on ->
                    batch = on
                    if (!on) selected = emptySet()
                },
                originFilter = originFilter,
                onOrigin = { originFilter = it; scrollListToTop() },
                circles = circles,
                circleFilter = circleFilter,
                onCircle = { circleFilter = it },
                tags = tags,
                tagFilter = tagFilter,
                onTag = { tagFilter = it },
                vas = vas,
                vaFilter = vaFilter,
                onVa = { vaFilter = it },
                customTags = customTags,
                customTagFilter = customTagFilter,
                onCustomTag = { customTagFilter = it },
                series = seriesList,
                seriesFilter = seriesFilter,
                onSeries = { seriesFilter = it },
                smartCollections = smartCollections,
                onApplySmart = applySmart,
                onSmartSave = { smartSaveSheet = true },
                onSmartManage = { smartManageSheet = true },
            )
            AsmrFilterChip(
                selected = scriptFilter != 0,
                onClick = { scriptSheet = true },
                label = {
                    Text(
                        "台本 ▾" + when (scriptFilter) {
                            1 -> " 有"
                            2 -> " 无"
                            else -> ""
                        },
                    )
                },
            )
            AsmrFilterChip(
                selected = ratingFilter != 0,
                onClick = { ratingSheet = true },
                label = {
                    Text(
                        "年龄限制 ▾" + when (ratingFilter) {
                            1 -> " 成人"
                            2 -> " 全年龄"
                            else -> ""
                        },
                    )
                },
            )
            AsmrFilterChip(
                selected = favoriteOnly,
                onClick = { favoriteOnly = !favoriteOnly },
                label = { Text("收藏") },
            )
            // 每一条生效的附带条件都单独成 chip、点一下只撤掉这一条：
            // 社团 / 类别 / 声优 / 自定义标签 / 系列 不再藏在「筛选」下拉里。
            spec.activeFilters()
                .filter { it.kind !in setOf("script", "rating", "favorite", "origin") }
                .forEach { chip ->
                    AsmrFilterChip(
                        selected = true,
                        onClick = {
                            applySpec(spec.cleared(chip.kind))
                            scrollListToTop()
                        },
                        label = { Text(chip.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            // 「清除筛选」覆盖全部筛选（含台本 / 年龄限制 / 收藏），与横屏行为一致
            if (spec.hasActiveFilters) {
                AsmrFilterChip(
                    selected = true,
                    onClick = {
                        applySpec(spec.clearedFilters())
                        scrollListToTop()
                    },
                    label = { Text("清除筛选") },
                )
            }
        }
        } // end 筛选头 Column
    } // end if (compact) / else
    } // end filterBlock
    // 宽屏左栏标题固定：筛选头留在栏外，不跟着列表滚走
    // （独立搜索页 / 在线模式也不要这一套：搜索框由页面自己出，这里再铺一遍就是两条搜索框）
    if (header == null && !searchOnly && !onlineOnly) filterBlock()
    androidx.activity.compose.BackHandler(enabled = batch) {
        batch = false
        selected = emptySet()
    }
    // 批量工具条：固定在列表上方（不参与滚动），进出场与卡片同档。
    // 它自带 padding(top = bar) 让出悬浮顶栏 —— 顶栏是浮层，上滑后会淡入成磨砂条，
    // 不让位就会把「退出批量 / 已选 / 全选」这一行压住。
    androidx.compose.animation.AnimatedVisibility(
        visible = batch,
        enter = asmrEnter(),
        exit = asmrExit(),
    ) {
        BatchBar(
            hiddenCount = selected.size - projects.count { it.path in selected },
            selectedCount = selected.size,
            onExit = {
                batch = false
                selected = emptySet()
            },
            onClear = { selected = emptySet() },
            // 全选只选当前筛选结果，不会把被筛掉/隐藏的作品一起选进来
            onSelectAll = { selected = projects.map { it.path }.toSet() },
            onEditName = {
                all.firstOrNull { selected.contains(it.path) }?.let { quickEdit = it }
            },
            onFavorite = {
                val targets = all.filter { selected.contains(it.path) }
                if (targets.isEmpty()) {
                    vm.say("还没有选中作品")
                } else {
                    // 批量收藏可整批撤销（恢复每部作品原来的收藏状态）
                    vm.setFavoritesBatch(targets, true)
                }
                selected = emptySet()
            },
            onMarkR18 = { markSelected(com.kiite.player.core.WorkRating.R18) },
            onMarkAll = { markSelected(com.kiite.player.core.WorkRating.ALL) },
            onAddToQueue = addSelectedToQueue,
            onDelete = {
                batchDeleteFiles = false
                batchDeleteConfirm = true
            },
        )
    }
    // 批量删除确认：和作品详情页同一套语义，另外明确「影响多少部作品、多少首曲目」。
    // 默认「仅移出曲库」（可撤销/可恢复）—— 批量删文件不可恢复，不能让误点一路走到底。
    if (batchDeleteConfirm) {
        val targetProjects = all.filter { selected.contains(it.path) }
        val targetPaths = targetProjects.map { it.path }.toSet()
        val hiddenCount = targetPaths.size - projects.count { it.path in targetPaths }
        val trackTotal = targetProjects.sumOf { it.trackCount }
        AppDialog(
            onDismissRequest = { batchDeleteConfirm = false },
            title = "删除选中的 " + targetProjects.size + " 部作品？",
        ) {
            Text(
                "将影响 ${targetPaths.size} 部作品、共 $trackTotal 首曲目（含筛选隐藏 $hiddenCount 部）。\n" +
                    targetProjects.joinToString("\n") { it.path.substringAfterLast('/') },
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(
                "默认只移出曲库，本地文件不动；之后可在提示条点「撤销」或在设置的「曲库与扫描」里恢复。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.sm))
            Row(
                Modifier.fillMaxWidth()
                    .clickable { batchDeleteFiles = !batchDeleteFiles }
                    .padding(vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = batchDeleteFiles,
                    onCheckedChange = { batchDeleteFiles = it },
                )
                Text("同时删除本地文件", style = MaterialTheme.typography.bodyMedium)
            }
            if (batchDeleteFiles) {
                Text(
                    "会连同这些作品文件夹里的音频、台本一起删除，无法恢复。" +
                        "只处理曲库目录内的文件夹，根目录本身不会被删。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(Spacing.xl))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextAction(
                    text = "取消",
                    onClick = { batchDeleteConfirm = false },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(Spacing.lg))
                TextAction(
                    text = if (batchDeleteFiles) "删除文件并移除" else "仅移出曲库",
                    onClick = {
                        if (targetPaths.isNotEmpty()) {
                            batchDeleteConfirm = false
                            batch = false
                            selected = emptySet()
                            vm.deleteProjects(targetPaths, batchDeleteFiles) { _, failures ->
                                if (failures.isNotEmpty()) {
                                    selected = failures.map { it.path }.toSet()
                                    batch = true
                                    batchFailures = failures.map { it.name + "：" + it.reason }
                                }
                            }
                        }
                    },
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
    // 部分失败报告：明确列出哪些作品没有处理成功以及原因
    if (batchFailures.isNotEmpty()) {
        AppDialog(
            onDismissRequest = { batchFailures = emptyList() },
            title = "部分作品未能移除",
            scrollable = false,
        ) {
            Text(
                "以下 " + batchFailures.size + " 部没有处理成功，已保留选择，可再次操作：",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.sm))
            Column(
                Modifier
                    .heightIn(max = Containers.scrollMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                batchFailures.forEach { line ->
                    Text(
                        "· " + line,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = Spacing.xxs),
                    )
                }
            }
            Spacer(Modifier.height(Spacing.xl))
            PrimaryAction(
                text = "知道了",
                onClick = { batchFailures = emptyList() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    // 长按批量里单选一个作品的快捷编辑：改名称（自定义名优先，RJ 编号退到小标题）+ 收藏置顶
    quickEdit?.let { p ->
        WorkQuickEditDialog(vm = vm, project = p, onDismiss = { quickEdit = null })
    }
    // 「存为智能收藏」：给当前筛选条件起个名字
    if (smartSaveSheet) {
        var smartName by remember { mutableStateOf("") }
        val hasConditions = query.isNotBlank() || customTagFilter != null ||
            favoriteOnly || ratingFilter != 0
        AppDialog(onDismissRequest = { smartSaveSheet = false }, title = "存为智能收藏") {
            Column {
                Text(
                    "会把当前的筛选条件整体存下来：搜索词「" + query.ifBlank { "不限" } + "」" +
                        "· 标签 " + (customTagFilter ?: "不限") +
                        " · " + (if (favoriteOnly) "只看收藏" else "不限收藏") +
                        " · " + when (ratingFilter) { 1 -> "成人"; 2 -> "全年龄"; else -> "不限分级" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!hasConditions) {
                    Spacer(Modifier.height(Spacing.itemGap))
                    Text(
                        "当前没有设置任何筛选，存下的集合应用后不会有任何效果。请先设好搜索词 / 标签 / 收藏 / 分级。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(Spacing.gap10))
                androidx.compose.material3.OutlinedTextField(
                    value = smartName,
                    onValueChange = { smartName = it },
                    label = { Text("集合名称（如：睡前 · 温柔）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(Spacing.sm))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = { smartSaveSheet = false }) { Text("取消") }
        TextButton(enabled = smartName.isNotBlank() && hasConditions, onClick = {
                vm.saveSmartCollection(
                    smartName, query, customTagFilter, favoriteOnly,
                    ratingFilter.takeIf { it != 0 },
                )
                smartSaveSheet = false
            }) { Text("保存") }
            }
        }
    }
    // 「管理智能收藏」：改名条件看说明、删除不要的
    if (smartManageSheet) {
        AppDialog(onDismissRequest = { smartManageSheet = false }, title = "管理智能收藏", scrollable = false) {
            Column(Modifier.heightIn(max = Containers.scrollMaxHeight).verticalScroll(rememberScrollState())) {
                if (smartCollections.isEmpty()) {
                    Text("还没有保存的智能收藏。筛好条件后点「存为智能收藏」即可。", style = MaterialTheme.typography.bodySmall)
                }
                smartCollections.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "搜索词「" + c.query.ifBlank { "不限" } + "」· 标签 " + (c.tag ?: "不限") +
                                    (if (c.onlyFavorite) " · 只看收藏" else "") +
                                    (when (c.rating) { 1 -> " · 成人"; 2 -> " · 全年龄"; else -> "" }),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { applySmart(c); smartManageSheet = false }) { Text("应用") }
                        TextButton(onClick = { vm.deleteSmartCollection(c.id) }) { Text("删除") }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
TextButton(onClick = { smartManageSheet = false }) { Text("关闭") } 
            }
        }
    }
    // 排序改底部弹层：和「更多」「筛选」同一套形态，单手够得到；选中立即生效，下滑收起
    if (sortSheet) {
        AppBottomSheet(onDismissRequest = { sortSheet = false }, title = "排序") {
            Column(Modifier.fillMaxWidth()) {
                SheetSectionLabel("排序方式")
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.xl),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    listOf("name" to "名称", "code" to "编号", "tracks" to "曲目", "release" to "发售日", "recent" to "添加日期", "played" to "最近播放", "plays" to "最常播放")
                        .forEach { (id, label) ->
                            AsmrFilterChip(
                                selected = settings.sortMode == id,
                                onClick = { vm.setSortMode(id) },
                                label = { Text(label) },
                            )
                        }
                }
                Spacer(Modifier.height(Spacing.md))
                SheetSectionLabel("排序方向")
                Row(Modifier.padding(horizontal = Spacing.xl)) {
                    AsmrFilterChip(
                        selected = settings.sortAsc,
                        onClick = { vm.setSortAsc(true) },
                        label = { Text("升序") },
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    AsmrFilterChip(
                        selected = !settings.sortAsc,
                        onClick = { vm.setSortAsc(false) },
                        label = { Text("降序") },
                    )
                }
            }
        }
    }
    // 「台本」筛选改底部弹层：状态 chip 一行 + 缺台本时直接给「查看匹配报告」入口
    if (scriptSheet) {
        AppBottomSheet(onDismissRequest = { scriptSheet = false }, title = "台本") {
            Column(Modifier.fillMaxWidth()) {
                SheetSectionLabel("匹配状态")
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.xl),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    listOf("全部", "有台本", "无台本").forEachIndexed { i, label ->
                        AsmrFilterChip(
                            selected = scriptFilter == i,
                            onClick = { scriptFilter = i },
                            label = { Text(label) },
                        )
                    }
                }
                // 台本匹配报告：一眼找到所有没台本的作品并修复（含部分匹配）
                val unmatchedProjects = remember(all, coverage, ignoredPaths) {
                    all.count { p -> vm.tracksOfProject(p.path).any { coverage[it.path]?.missing == true && it.path !in ignoredPaths } }
                }
                if (unmatchedProjects > 0) {
                    Spacer(Modifier.height(Spacing.sm))
                    SheetAction(
                        label = "查看台本匹配报告（" + unmatchedProjects + " 部作品缺台本）",
                        icon = Icons.Default.Description,
                        onClick = { scriptSheet = false; onReportChange(true) },
                    )
                }
            }
        }
    }
    // 台本匹配报告：作品 → 缺台本的曲目 → 直达手动指定
    if (reportOpen) {
        ScriptReportDialog(
            vm = vm,
            projects = all,
            tracksOf = { vm.tracksOfProject(it) },
            onPickTrack = { track ->
                onReportChange(false)
                onPickScript(track)
            },
            onDismiss = { onReportChange(false) },
        )
    }
    if (showKikoeruLogin) {
        AsmrLoginDialog(
            busy = cloudFav.asmrBusy,
            error = cloudFav.asmrError,
            onDismiss = { showKikoeruLogin = false },
            onLogin = { name, password ->
                showKikoeruLogin = false
                vm.loginAsmrAccount(name, password)
            },
        )
    }
    // 二级「年龄限制」：筛选 + 批量分类改底部弹层，和「排序」「台本」同一形态
    if (ratingSheet) {
        AppBottomSheet(onDismissRequest = { ratingSheet = false }, title = "年龄限制") {
            Column(Modifier.fillMaxWidth()) {
                SheetSectionLabel("筛选")
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.xl),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    listOf("全部", "成人", "全年龄").forEachIndexed { i, label ->
                        AsmrFilterChip(
                            selected = ratingFilter == i,
                            onClick = { ratingFilter = i },
                            label = { Text(label) },
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.md))
                SheetSectionLabel("批量分类（已选 " + selected.size + " 个项目）")
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.xl),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    AsmrFilterChip(
                        selected = batch,
                        onClick = {
                            batch = !batch
                            if (!batch) selected = emptySet()
                        },
                        label = { Text(if (batch) "退出批量" else "进入批量") },
                    )
                    AsmrFilterChip(
                        selected = false,
                        onClick = { markSelected(com.kiite.player.core.WorkRating.R18) },
                        label = { Text("标为成人") },
                    )
                    AsmrFilterChip(
                        selected = false,
                        onClick = { markSelected(com.kiite.player.core.WorkRating.ALL) },
                        label = { Text("标为全年龄") },
                    )
                    AsmrFilterChip(
                        selected = false,
                        onClick = { addSelectedToQueue() },
                        label = { Text("加入播放列表") },
                    )
                }
                Spacer(Modifier.height(Spacing.md))
                Text(
                    "进入批量后，在列表里点作品即可勾选，再回来点「标为成人 / 标为全年龄」。",
                    Modifier.padding(horizontal = Spacing.xl),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    // 搜索时把命中的单曲也列出来，可以直接选具体音频（不必进作品再找）
    // 记住过滤结果：查询没变就不重复全库过滤，滚动更顺滑
    val trackMatches = remember(scan, query, onlineOnly) {
        if (onlineOnly || query.isBlank()) {
            emptyList()
        } else {
            (scan?.tracks ?: emptyList()).filter {
                it.name.contains(query, ignoreCase = true) || it.baseName.contains(query, ignoreCase = true)
            }
        }
    }
    val trackHits = trackMatches.take(80)
    // 来源标签：**不跟着搜索词重置**。
    // 以前是 `remember(query)`，每敲一个字就跳回「曲目」—— 从首页「DLsite」进来、
    // 输入第一个字符的那一刻就被送回本地曲目，那个入口等于白点。来源是用户选的一次
    // 意图，不属于某一次查询。
    // 搜索不再区分「本地/云端」两套界面：默认只显示本地结果，云端结果折叠在下方按需展开。
    var localTab by rememberSaveable { mutableIntStateOf(if (initialSourceTab == 1) 1 else 0) }
    var cloudExpanded by rememberSaveable { mutableStateOf(initialSourceTab >= 2 || onlineOnly) }
    var cloudSourceKey by rememberSaveable { mutableStateOf(if (initialSourceTab == 3 || (onlineOnly && initialSourceTab < 2)) "asmrone" else "dlsite") }
    LaunchedEffect(initialSourceTab, onlineOnly) {
        if (initialSourceTab >= 2) {
            cloudExpanded = true
            cloudSourceKey = if (initialSourceTab == 3) "asmrone" else "dlsite"
        }
    }
    // 当前列表是否处于「铺作品卡」的那一页（本地曲目命中 / 作品命中；云端结果另在下方折叠区）
    val showingProjects = !onlineOnly && ((query.isBlank() && !searchOnly) || (localTab == 1 && query.isNotBlank()))
    val activeCloudSource = if (cloudSourceKey == "asmrone") {
        com.kiite.player.core.CloudSource.ASMR_ONE
    } else {
        com.kiite.player.core.CloudSource.DLSITE
    }
    val activeCloudSort = if (activeCloudSource == com.kiite.player.core.CloudSource.DLSITE) cloudSortDlsite else cloudSortAsmr
    val cloudOnlySubtitle = cloudSubtitleOnly && activeCloudSource == com.kiite.player.core.CloudSource.ASMR_ONE
    val searchContext = onlineOnly || searchOnly || query.isNotBlank() || trackHits.isNotEmpty()
    // 从「云端」页或首页入口带 source 进来时，即使显示模式是「本地」也放行云端搜索
    val cloudSearchAllowed = displayMode != DisplayMode.LOCAL || initialSourceTab >= 2
    val showCloudExplore = cloudSearchAllowed &&
        (onlineOnly || (cloudExpanded && (searchOnly || query.isNotBlank())))
    LaunchedEffect(cloudExpanded, activeCloudSource, query, activeCloudSort, cloudSubtitleOnly, settings.hideR18, searchOnly, displayMode, onlineOnly, cloudAscending, cloudTagId, cloudCircleId, cloudVaId) {
        if (!showCloudExplore) return@LaunchedEffect
        if (query.isNotBlank()) kotlinx.coroutines.delay(250L)
        vm.openCloudExplore(
            activeCloudSource,
            query.trim(),
            activeCloudSort,
            cloudOnlySubtitle,
            ascending = cloudAscending,
            tagId = cloudTagId,
            circleId = cloudCircleId,
            vaId = cloudVaId,
            tagName = cloudTagName,
            circleName = cloudCircleName,
            vaName = cloudVaName,
        )
    }
    LaunchedEffect(showCloudExplore, activeCloudSource) {
        if (showCloudExplore && activeCloudSource == com.kiite.player.core.CloudSource.ASMR_ONE) {
            vm.loadCloudExploreFacets()
        }
    }
    // 云端探索排序：与曲库排序同一形态（底部弹层 + 排序方式 / 排序方向）
    if (cloudSortSheet) {
        val sortDialogSource = if (cloudSourceKey == "asmrone") {
            com.kiite.player.core.CloudSource.ASMR_ONE
        } else {
            com.kiite.player.core.CloudSource.DLSITE
        }
        val sortDialogCurrent = if (sortDialogSource == com.kiite.player.core.CloudSource.DLSITE) cloudSortDlsite else cloudSortAsmr
        AppBottomSheet(onDismissRequest = { cloudSortSheet = false }, title = "排序") {
            Column(Modifier.fillMaxWidth()) {
                SheetSectionLabel("排序方式")
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.xl),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    val sorts = if (sortDialogSource == com.kiite.player.core.CloudSource.DLSITE) {
                        DLSITE_SEARCH_SORTS
                    } else {
                        ASMR_SEARCH_SORTS
                    }
                    sorts.forEach { (id, label) ->
                        AsmrFilterChip(
                            selected = sortDialogCurrent == id,
                            onClick = {
                                if (sortDialogSource == com.kiite.player.core.CloudSource.DLSITE) {
                                    cloudSortDlsite = id
                                } else {
                                    cloudSortAsmr = id
                                }
                            },
                            label = { Text(label) },
                        )
                    }
                }
                if (sortDialogSource == com.kiite.player.core.CloudSource.ASMR_ONE) {
                    Spacer(Modifier.height(Spacing.md))
                    SheetSectionLabel("排序方向")
                    Row(Modifier.padding(horizontal = Spacing.xl)) {
                        AsmrFilterChip(
                            selected = cloudAscending,
                            onClick = { cloudAscending = true },
                            label = { Text("升序") },
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        AsmrFilterChip(
                            selected = !cloudAscending,
                            onClick = { cloudAscending = false },
                            label = { Text("降序") },
                        )
                    }
                }
            }
        }
    }
    // 云端探索筛选：条件 + 社团 / 声优 / 标签 收进同一个底部弹层（对齐曲库「筛选」面板）
    if (cloudFilterSheet) {
        CloudExploreFilterSheet(
            subtitleOnly = cloudSubtitleOnly,
            onSubtitleOnly = { cloudSubtitleOnly = it },
            facets = exploreFacets,
            circleId = cloudCircleId,
            circleName = cloudCircleName,
            onCircle = { id, name ->
                if (id != null) {
                    cloudVaId = null
                    cloudVaName = null
                    cloudTagId = null
                    cloudTagName = null
                }
                cloudCircleId = id
                cloudCircleName = name
            },
            vaId = cloudVaId,
            vaName = cloudVaName,
            onVa = { id, name ->
                if (id != null) {
                    cloudCircleId = null
                    cloudCircleName = null
                    cloudTagId = null
                    cloudTagName = null
                }
                cloudVaId = id
                cloudVaName = name
            },
            tagId = cloudTagId,
            tagName = cloudTagName,
            onTag = { id, name ->
                if (id != null) {
                    cloudCircleId = null
                    cloudCircleName = null
                    cloudVaId = null
                    cloudVaName = null
                }
                cloudTagId = id
                cloudTagName = name
            },
            onRetryFacets = { vm.loadCloudExploreFacets(force = true) },
            onClearAll = {
                cloudSubtitleOnly = false
                cloudTagId = null
                cloudTagName = null
                cloudCircleId = null
                cloudCircleName = null
                cloudVaId = null
                cloudVaName = null
            },
            onDismiss = { cloudFilterSheet = false },
        )
    }
    // 曲库下拉刷新：重新扫描一次。搜索页里下拉不触发（那里刷的是筛选结果，不是曲库）。
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = scanning && !searchOnly,
        onRefresh = { if (!searchOnly) { vm.refreshCloudShelf(); vm.rescan() } },
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        // 悬浮玻璃底栏浮在内容上方：给滚动内容留出底部空间，最后一项能滚出底栏。
        // 顶部不再留「栏高」：大标题本身就是列表第一项，它顶在状态栏下沿，
        // 以前那截留白正是固定头部与首张卡片之间那 48dp 空档的来源。
        contentPadding = PaddingValues(bottom = LocalBottomBarInset.current),
    ) {
        // 大标题进滚动容器（iOS large title）：跟着列表一起上滚、滚进磨砂条后面，
        // 顶栏按 TrackTopBar 上报的进度淡入小标题。筛选头紧随其后，一起滚走。
        val h = header
        if (searchOnly) {
            if (h != null) {
                item(key = "root-header", contentType = "header") { h() }
            }
            // 独立搜索页：第一项就是大搜索框（进入即聚焦），下面接历史 / 结果
            item(key = "search-page-field", contentType = "search") {
                Column(Modifier.fillMaxWidth()) {
                    LibrarySearchField(
                        query = query,
                        onQuery = {
                            query = it
                            if (it.isBlank()) scrollListToTop()
                        },
                        onSubmit = { vm.recordSearch(it) },
                        autoFocus = !onlineOnly,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.itemGap),
                    )
                    if (query.isBlank()) {
                        SearchHistoryRow(
                            history = searchHistory,
                            onPick = {
                                query = it
                                vm.recordSearch(it)
                            },
                            onClear = { vm.clearSearchHistory() },
                        )
                        // 没有历史时给一句引导，别让第一屏空着（参考图的提示卡）。
                        // 来源已经落在云端时不能再说「切到云端再搜」—— 那是句用户已经照做的话。
                        if (searchHistory.isEmpty()) {
                            Text(
                                if (onlineOnly) {
                                    "输入作品名、RJ 编号或曲目名搜索在线内容，或直接在下方浏览 DLsite / kikoeru。"
                                } else {
                                    "输入作品名、RJ 编号或曲目名搜索。优先显示本地结果，云端结果可在下方展开浏览或搜索。"
                                },
                                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        } else if (h != null) {
            item(key = "root-header", contentType = "header") { h() }
            item(key = "filter-header", contentType = "filter") { filterBlock() }
        }
        // 受限模式：本地曲库区显示为暂停提示卡，不再替代整个曲库页（在线入口 / 云端结果照常可用）
        if (restrictedMode && all.isEmpty() && showingProjects && !searchOnly) {
            item(key = "restricted-local", contentType = "empty") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.gap10)
                        .clip(asmrShape(Radius.md))
                        .background(asmrRowColor())
                        .then(asmrBorder(asmrShape(Radius.md)))
                        .padding(horizontal = Spacing.gap14, vertical = Spacing.md),
                ) {
                    Text("本地曲库已暂停（受限模式）", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(Spacing.itemGap))
                    Text(
                        "未授予「所有文件访问」，本地曲库、扫描与下载落盘暂不可用；在线浏览、收藏、账号与设置仍可正常使用。授权后会自动恢复扫描。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    PrimaryAction(
                        text = "去授权",
                        onClick = { Permissions.requestAllFilesAccess(permissionCtx) },
                    )
                }
            }
        }
        // 扫描失败报告：失败后保留在列表顶部，给出原因与原地重试，不会静默停在旧列表
        if (!searchOnly && !onlineOnly && !restrictedMode && displayMode != DisplayMode.ONLINE && scanError != null && !scanning) {
            item(key = "scan-error", contentType = "error") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.itemGap)
                        .clip(asmrShape(Radius.md))
                        .background(asmrRowColor())
                        .then(asmrBorder(asmrShape(Radius.md)))
                        .padding(horizontal = Spacing.gap14, vertical = Spacing.gap10),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        null,
                        Modifier.size(IconSize.md),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "上次扫描失败，当前显示的是上次结果",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            scanError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextAction(text = "重试", onClick = { vm.rescan() })
                }
            }
        }
        // 全局下载条：有任务在跑时切回曲库也能看到进度、随手取消（统一读任务看板）
        val runningDownload = downloadTasks.firstOrNull {
            it.status == com.kiite.player.core.DownloadTaskStatus.RUNNING
        }
        runningDownload?.let { t ->
            item(key = "dl-banner") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.itemGap)
                        .clip(asmrShape(Radius.md))
                        .background(asmrRowColor())
                        .then(asmrBorder(asmrShape(Radius.md)))
                        .padding(horizontal = Spacing.gap14, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "下载中 · " + t.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        DownloadProgressBar(
                            progress = com.kiite.player.core.DownloadTaskUi.progress(t) ?: 0f,
                            modifier = Modifier.padding(top = Spacing.sm),
                            height = Stroke.thick,
                        )
                        Text(
                            listOfNotNull(
                                com.kiite.player.core.DownloadTaskUi.headline(t),
                                com.kiite.player.core.DownloadTaskUi.detail(t),
                            ).joinToString(" · "),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "可切到其他页面或后台，下载会继续；通知栏也能看进度",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextAction(
                        text = "取消",
                        color = MaterialTheme.colorScheme.error,
                        onClick = { vm.cancelDownloadTask(t.id) },
                    )
                }
            }
        }
        // 在线收藏区：asmr.one 收藏 / DLsite 已购与本地作品同级出现在曲库里，
        // 点卡片打开云端详情，点下载直接走既有下载链路（完成入库后自动变成普通本地作品）
        // 只有来源筛选时在线收藏区继续显示（按 DLsite / asmr.one 过滤），其它本地筛选才隐藏
        val showCloudShelf = (onlineOnly || (!searchOnly && showingProjects)) &&
            displayMode != DisplayMode.LOCAL && !batch && !spec.copy(origin = null).hasActiveFilters
        if (showCloudShelf && cloudShelfItems.isNotEmpty()) {
            item(key = "cloud-shelf-header") { CloudShelfHeader(cloudShelfItems.size) }
            if (settings.projectLayout == "list") {
                itemsIndexed(cloudShelfItems, key = { _, item -> "cloud:" + item.work.key }) { _, item ->
                    CloudShelfRow(
                        item = item,
                        downloading = shelfDownloading(item, downloadTasks),
                        onOpen = { openShelfItem(item) },
                        onDownload = { startShelfDownload(item) },
                    )
                }
            } else {
                val cols = if (settings.projectLayout == "large") 1 else 2
                val rows = cloudShelfItems.chunked(cols)
                itemsIndexed(rows, key = { _, row -> "cloudg:" + row.first().work.key }) { _, rowItems ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        rowItems.forEach { item ->
                            CloudShelfCard(
                                item = item,
                                downloading = shelfDownloading(item, downloadTasks),
                                large = settings.projectLayout == "large",
                                modifier = Modifier.weight(1f),
                                onOpen = { openShelfItem(item) },
                                onDownload = { startShelfDownload(item) },
                            )
                        }
                        repeat(cols - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (!onlineOnly && !restrictedMode && displayMode != DisplayMode.ONLINE && all.isEmpty() && !scanning && !searchOnly && showingProjects) {
            item(key = "local-empty-hint") {
                Text(
                    "本地曲库还没有作品：点上方在线收藏的下载按钮保存到曲库，或重新选择曲库目录。",
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // 本地曲目 / 作品切换（不再放「本地 / 云端」大分段；云端结果折叠在本地结果下方）
        if (!onlineOnly && displayMode != DisplayMode.ONLINE && (query.isNotBlank() || trackHits.isNotEmpty())) {
            item(key = "hits-tabs") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.itemGap),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    if (trackMatches.isNotEmpty()) {
                        AsmrFilterChip(
                            selected = localTab == 0,
                            onClick = { localTab = 0 },
                            label = {
                                Text(
                                    "曲目 " + trackMatches.size +
                                        (if (trackMatches.size > trackHits.size) "（前 " + trackHits.size + "）" else ""),
                                )
                            },
                        )
                    }
                    AsmrFilterChip(
                        selected = localTab == 1,
                        onClick = { localTab = 1 },
                        label = { Text("作品 " + projects.size) },
                    )
                }
            }
        }
        if (trackHits.isNotEmpty() && localTab == 0) {
            itemsIndexed(trackHits, key = { _, t -> "hit:" + t.path }) { index, track ->
                TrackRow(
                    track = track,
                    index = index,
                    active = track.path == currentPath,
                    onPlay = { vm.playTrack(track, trackHits) },
                    onPickScript = onPickScript,
                    onAddToQueue = { vm.queueAdd(track) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        // 曲目没命中时不要留一片空白：给一句指引，把人导到「作品命中 / DLsite 在线」
        if (!onlineOnly && displayMode != DisplayMode.ONLINE && query.isNotBlank() && localTab == 0 && trackHits.isEmpty()) {
            item(key = "hit-empty") {
                Text(
                    "没有匹配的本地曲目。可以切到上方的「作品」，或在下方展开云端搜索结果。",
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.gap18, vertical = Spacing.lg),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // 搜索/筛选把作品筛空时给明确空态：列出生效条件，并给一键清除（不是一片空白）。
        if (showingProjects && projects.isEmpty() && all.isNotEmpty()) {
            item(key = "no-result", contentType = "empty") {
                val conditionText = buildString {
                    if (query.isNotBlank()) append("搜索「").append(query.trim()).append("」")
                    if (spec.hasActiveFilters) {
                        if (isNotEmpty()) append("；")
                        append("筛选：")
                        append(spec.activeFilters().joinToString(" / ") { it.label })
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.xxl, vertical = Spacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Default.FilterList,
                        null,
                        Modifier.size(IconSize.hero),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Spacing.md))
                    Text(
                        "没有符合条件的作品",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    if (conditionText.isNotBlank()) {
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            conditionText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(Spacing.lg))
                    if (spec.hasActiveFilters) {
                        PrimaryAction(
                            text = "清除筛选",
                            onClick = {
                                applySpec(spec.clearedFilters())
                                scrollListToTop()
                            },
                        )
                        if (query.isNotBlank()) {
                            Spacer(Modifier.height(Spacing.xs))
                            TextAction(
                                text = "同时清空搜索",
                                onClick = {
                                    applySpec(spec.clearedFilters().copy(query = ""))
                                    scrollListToTop()
                                },
                            )
                        }
                    } else {
                        PrimaryAction(
                            text = "清空搜索",
                            onClick = {
                                query = ""
                                scrollListToTop()
                            },
                        )
                    }
                }
            }
        }
        // 搜索中不再把整个曲库铺在结果下面（§5）：只有「作品命中」这一页才铺作品卡，
        // 曲目命中 / 在线 / asmr.one 各页只显示自己的结果，列表不会被作品卡淹掉。
        if (showingProjects) {
            val toggle: (ProjectEntry) -> Unit = { project ->
                // 从搜索结果里打开作品 = 用户确实用了这次搜索，记进历史
                if (query.isNotBlank()) vm.recordSearch(query)
                if (batch) {
                    selected = if (selected.contains(project.path)) {
                        selected - project.path
                    } else {
                        selected + project.path
                    }
                } else {
                    onOpen(project.path)
                }
            }
            // 长按任意作品直接进入批量并勾选它——不用去「筛选」里找批量开关
            val longPress: (ProjectEntry) -> Unit = { project ->
                batch = true
                selected = selected + project.path
            }
            if (settings.projectLayout == "list") {
                itemsIndexed(projects, key = { _, p -> p.path }) { index, project ->
                    LibraryItemAppear(index = index, generation = projects) {
                        ProjectListRow(
                            vm = vm,
                            project = project,
                            cover = coverOf(project.path) ?: project.coverPath,
                            batch = batch,
                            checked = selected.contains(project.path),
                            favorite = vm.isFavorite(project),
                            meta = ProjectTexts.projectMeta(project, vm.ratingOf(project)),
                            originBadges = localOrigins[project.path]?.map { LibraryOrigin.label(it) }.orEmpty(),
                            onToggle = { toggle(project) },
                            onLongPress = { longPress(project) },
                        )
                    }
                }
            } else {
                val cols = if (settings.projectLayout == "large") 1 else 2
                val rows = projects.chunked(cols)
                itemsIndexed(rows, key = { _, c -> "g:" + c.first().path }) { index, rowItems ->
                    LibraryItemAppear(index = index, generation = projects) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            rowItems.forEach { project ->
                                ProjectCard(
                                    vm = vm,
                                    project = project,
                                    cover = coverOf(project.path) ?: project.coverPath,
                                    batch = batch,
                                    checked = selected.contains(project.path),
                                    favorite = vm.isFavorite(project),
                                    meta = ProjectTexts.projectMeta(project, vm.ratingOf(project)),
                                    originBadges = localOrigins[project.path]?.map { LibraryOrigin.label(it) }.orEmpty(),
                                    large = settings.projectLayout == "large",
                                    modifier = Modifier.weight(1f),
                                    onToggle = { toggle(project) },
                                    onLongPress = { longPress(project) },
                                )
                            }
                            repeat(cols - rowItems.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        // 云端探索搜索（融合进曲库搜索）：空查询也能按排序浏览，输入关键词则搜索。
        // asmr.one 行支持浏览作品页 / 原生下载（走文件选择页）；DLsite 行已购直接下载、未购进购买页。
        // 云端结果：默认折叠在本地结果下方，点击展开后才加载并显示；空查询展开时是云端探索浏览。
        if (searchContext && cloudSearchAllowed) {
            item(key = "cloud-expand-header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                        .clip(asmrShape(Radius.md))
                        .background(asmrRowColor())
                        .then(asmrBorder(asmrShape(Radius.md)))
                        .clickable(enabled = !onlineOnly) { cloudExpanded = !cloudExpanded }
                        .padding(horizontal = Spacing.gap14, vertical = Spacing.gap10),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Cloud,
                        null,
                        Modifier.size(IconSize.md),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(Spacing.gap10))
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                onlineOnly -> "在线内容"
                                query.isBlank() -> "云端探索"
                                else -> "云端搜索"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            when {
                                onlineOnly -> "DLsite 已购 / kikoeru 探索与收藏 · 受限模式下同样可用"
                                cloudExpanded -> "DLsite / asmr.one · 点击收起"
                                query.isBlank() -> "DLsite 已购 / asmr.one 热门与分类浏览 · 点击展开"
                                else -> "在 DLsite / asmr.one 搜索「" + query.trim() + "」· 点击展开"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (onlineOnly) {
                        IconButton(onClick = onOpenFavorites) {
                            Icon(
                                Icons.Default.Favorite,
                                "收藏中心",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        Icon(
                            if (cloudExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            if (cloudExpanded) "收起云端结果" else "展开云端结果",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(IconSize.md),
                        )
                    }
                }
            }
        }
        if (onlineOnly || (cloudExpanded && (searchOnly || query.isNotBlank()))) {
            item(key = "cloud-controls") {
                val isDlsite = activeCloudSource == com.kiite.player.core.CloudSource.DLSITE
                val sorts = if (isDlsite) DLSITE_SEARCH_SORTS else ASMR_SEARCH_SORTS
                val sortLabel = sorts.firstOrNull { it.first == activeCloudSort }?.second ?: "排序"
                val sortArrow = if (!isDlsite && activeCloudSort != "random") {
                    if (cloudAscending) " ↑" else " ↓"
                } else {
                    ""
                }
                val filterCount = (if (cloudOnlySubtitle) 1 else 0) +
                    listOfNotNull(cloudCircleId, cloudVaId, cloudTagId).size
                Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs)) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsmrFilterChip(
                            selected = isDlsite,
                            onClick = { cloudSourceKey = "dlsite" },
                            label = { Text("DLsite") },
                        )
                        AsmrFilterChip(
                            selected = !isDlsite,
                            onClick = { cloudSourceKey = "asmrone" },
                            label = { Text("kikoeru") },
                        )
                        AsmrFilterChip(
                            selected = false,
                            onClick = { cloudSortSheet = true },
                            label = { Text("排序 ▾ " + sortLabel + sortArrow) },
                        )
                        if (!isDlsite) {
                            AsmrFilterChip(
                                selected = filterCount > 0,
                                onClick = { cloudFilterSheet = true },
                                label = { Text(if (filterCount > 0) "筛选 " + filterCount else "筛选") },
                            )
                            // 生效的条件单独成 chip，点一下只撤掉这一条（与曲库筛选行一致）
                            if (cloudOnlySubtitle) {
                                AsmrFilterChip(
                                    selected = true,
                                    onClick = { cloudSubtitleOnly = false },
                                    label = { Text("有字幕") },
                                )
                            }
                            cloudCircleName?.let { name ->
                                AsmrFilterChip(
                                    selected = true,
                                    onClick = { cloudCircleId = null; cloudCircleName = null },
                                    label = { Text("社团：" + name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                            cloudVaName?.let { name ->
                                AsmrFilterChip(
                                    selected = true,
                                    onClick = { cloudVaId = null; cloudVaName = null },
                                    label = { Text("声优：" + name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                            cloudTagName?.let { name ->
                                AsmrFilterChip(
                                    selected = true,
                                    onClick = { cloudTagId = null; cloudTagName = null },
                                    label = { Text("标签：" + name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                            if (filterCount > 0) {
                                AsmrFilterChip(
                                    selected = true,
                                    onClick = {
                                        cloudSubtitleOnly = false
                                        cloudTagId = null
                                        cloudTagName = null
                                        cloudCircleId = null
                                        cloudCircleName = null
                                        cloudVaId = null
                                        cloudVaName = null
                                    },
                                    label = { Text("清除筛选") },
                                )
                            }
                        }
                    }
                    if (!isDlsite) {
                        Spacer(Modifier.height(Spacing.xs))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (cloudFav.asmrLoggedIn) {
                                    "asmr.one · " + (cloudFav.asmrAccountName ?: "已登录") +
                                        " · 已同步 " + cloudFav.asmrFavoriteWorks.size + " 部收藏"
                                } else {
                                    "登录 asmr.one 账号可同步喜欢与歌单"
                                },
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (cloudFav.asmrLoggedIn) {
                                TextAction(
                                    text = if (cloudFav.asmrBusy) "同步中…" else "刷新",
                                    enabled = !cloudFav.asmrBusy,
                                    onClick = { vm.refreshAsmrFavorites() },
                                )
                            } else {
                                TextAction(
                                    text = "登录",
                                    enabled = !cloudFav.asmrBusy,
                                    onClick = { showKikoeruLogin = true },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showCloudExplore) {
            item(key = "cloud-status") {
                when {
                    cloudExploreState.loading && cloudExploreState.items.isEmpty() -> InlineLoading(
                        text = if (activeCloudSource == com.kiite.player.core.CloudSource.DLSITE) "正在加载 DLsite 作品…" else "正在加载 asmr.one 作品…",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.gap18, vertical = Spacing.sm),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    !cloudExploreState.error.isNullOrBlank() && cloudExploreState.items.isEmpty() -> Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.gap18, vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            cloudExploreState.error!!,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextAction(
                            text = "重试",
                            onClick = {
                                vm.openCloudExplore(
                                    activeCloudSource,
                                    query.trim(),
                                    activeCloudSort,
                                    cloudOnlySubtitle,
                                    ascending = cloudAscending,
                                    tagId = cloudTagId,
                                    circleId = cloudCircleId,
                                    vaId = cloudVaId,
                                    tagName = cloudTagName,
                                    circleName = cloudCircleName,
                                    vaName = cloudVaName,
                                )
                            },
                        )
                    }
                    settings.hideR18 -> Text(
                        "已按「隐藏 R18」过滤云端结果",
                        Modifier.padding(horizontal = Spacing.gap18, vertical = Spacing.xs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    !cloudExploreState.loading && cloudExploreState.error.isNullOrBlank() &&
                        cloudExploreState.items.isEmpty() -> Text(
                        "没有匹配的在线作品，换个关键词或切换 DLsite / kikoeru 试试。",
                        Modifier.padding(horizontal = Spacing.gap18, vertical = Spacing.md),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(cloudExploreState.items, key = { _, w -> "cloudhit:" + w.key }) { _, w ->
                if (w.source == com.kiite.player.core.CloudSource.ASMR_ONE) {
                    val view = remember(w.key) { w.toAsmrOneWork() }
                    val thisTask = view?.let {
                        com.kiite.player.core.DownloadTaskUi.findAsmrTask(downloadTasks, it.id)
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                            .clip(asmrShape(Radius.md))
                            .background(asmrRowColor())
                            .then(asmrBorder(asmrShape(Radius.md)))
                            .clickable { view?.let(onAsmrDetail) }
                            .padding(horizontal = Spacing.gap14, vertical = Spacing.gap10),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CloudSearchCover(w, coverOverride = rememberCloudWorkCover(vm, w))
                        Spacer(Modifier.width(Spacing.gap10))
                        Column(Modifier.weight(1f).padding(end = Spacing.xs)) {
                            Text(
                                w.title.ifBlank { "云端作品" },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                listOfNotNull(
                                    w.sourceId.takeIf { it.isNotBlank() },
                                    w.circleName,
                                    w.vas.take(2).takeIf { it.isNotEmpty() }?.joinToString("/"),
                                    w.rateAverage?.let { "★" + it },
                                    w.priceText ?: "免费",
                                ).joinToString(" · "),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val code = w.sourceId.trim().uppercase()
                            val local = localProjectByCode[code]
                            val favorite = code in asmrFavoriteCodes || w.key in cloudFav.asmrLikedKeys
                            val labels = listOfNotNull(if (local != null) "本地已有" else null,
                                if (view != null) "云端可播" else null, if (favorite) "已收藏" else null,
                                if (thisTask?.status == com.kiite.player.core.DownloadTaskStatus.QUEUED) "待下载" else null)
                            if (labels.isNotEmpty()) Text(labels.joinToString(" · "), style = MaterialTheme.typography.labelSmall)
                            if (local != null) {
                                var expanded by rememberSaveable(w.key) { mutableStateOf(false) }
                                TextAction(text = if (expanded) "收起来源" else "展开来源", onClick = { expanded = !expanded })
                                if (expanded) {
                                    TextAction(text = "打开本地", onClick = { onOpen(local) })
                                    view?.let { v -> TextAction(text = "asmr.one", onClick = { onAsmrDetail(v) }) }
                                    if (code in dlsiteOwnedCodes) TextAction(text = "DLsite 已购", onClick = { onDlsiteDetail(code) })
                                }
                            }
                            thisTask?.let { task ->
                                val status = task.status
                                if (status == com.kiite.player.core.DownloadTaskStatus.RUNNING ||
                                    status == com.kiite.player.core.DownloadTaskStatus.QUEUED ||
                                    status == com.kiite.player.core.DownloadTaskStatus.PAUSED ||
                                    status == com.kiite.player.core.DownloadTaskStatus.COMPLETED
                                ) {
                                    DownloadProgressBar(
                                        progress = if (status == com.kiite.player.core.DownloadTaskStatus.COMPLETED) {
                                            1f
                                        } else {
                                            com.kiite.player.core.DownloadTaskUi.progress(task) ?: 0f
                                        },
                                        modifier = Modifier.padding(top = Spacing.itemGap),
                                        height = Stroke.medium,
                                        bar = if (status == com.kiite.player.core.DownloadTaskStatus.FAILED) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                    )
                                }
                                Text(
                                    listOfNotNull(
                                        com.kiite.player.core.DownloadTaskUi.headline(task),
                                        com.kiite.player.core.DownloadTaskUi.detail(task),
                                    ).joinToString(" · "),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (status == com.kiite.player.core.DownloadTaskStatus.FAILED ||
                                        status == com.kiite.player.core.DownloadTaskStatus.CANCELLED
                                    ) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                )
                            }
                        }
                        view?.let { v ->
                            IconButton(onClick = { onAsmrBrowse(v) }) {
                                Icon(Icons.Default.Language, "打开作品页")
                            }
                            when {
                                thisTask?.active == true -> TextAction(
                                    text = "查看下载",
                                    onClick = { vm.openDownloads(thisTask.id) },
                                )
                                else -> {
                                    val submit = com.kiite.player.core.DownloadTaskUi.submitButton(thisTask, "下载")
                                    TextAction(
                                        text = submit.label,
                                        enabled = submit.enabled,
                                        onClick = { onAsmrPick(v) },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val codeKey = w.sourceId.trim().uppercase()
                    val owned = w.purchased == true ||
                        purchases.any { it.code.equals(w.sourceId, ignoreCase = true) }
                    val localPath = localProjectByCode[codeKey]
                    val downloaded = codeKey.isNotEmpty() && codeKey in downloadedDlsiteCodes
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                            .clip(asmrShape(Radius.md))
                            .background(asmrRowColor())
                            .then(asmrBorder(asmrShape(Radius.md)))
                            .clickable { onDlsiteDetail(w.sourceId) }
                            .padding(horizontal = Spacing.gap14, vertical = Spacing.gap10),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CloudSearchCover(w, coverOverride = rememberCloudWorkCover(vm, w))
                        Spacer(Modifier.width(Spacing.gap10))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    w.title.ifBlank { w.sourceId },
                                    modifier = Modifier.weight(1f, fill = false),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                if (downloaded) {
                                    Spacer(Modifier.width(Spacing.itemGap))
                                    Text(
                                        "已下载",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                } else if (owned) {
                                    Spacer(Modifier.width(Spacing.itemGap))
                                    Text(
                                        "已购",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Text(
                                listOfNotNull(
                                    w.sourceId.takeIf { it.isNotBlank() },
                                    w.circleName,
                                    w.priceText,
                                    w.discountRate?.takeIf { it > 0 }?.let { "−" + it + "%" },
                                ).joinToString(" · "),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when {
                            downloaded && localPath != null -> TextAction(
                                text = "打开本地",
                                onClick = { onOpen(localPath) },
                            )
                            downloaded -> TextAction(
                                text = "已下载",
                                enabled = false,
                                onClick = {},
                            )
                            owned -> TextAction(
                                text = "下载",
                                onClick = { onDownload(w.sourceId) },
                            )
                            else -> TextAction(
                                text = "购买页",
                                onClick = { onBuy(w.sourceId) },
                            )
                        }
                    }
                }
            }
            if (cloudExploreState.items.isNotEmpty()) {
                item(key = "cloud-more") {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            cloudExploreState.loading -> InlineLoading(
                                text = "正在加载更多…",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            cloudExploreState.hasMore -> TextAction(
                                text = "加载更多",
                                onClick = { vm.loadMoreCloudExplore() },
                            )
                            else -> Text(
                                "已到底部",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    }
    }
}

/**
 * 批量工具条。
 *
 * 它有两种位置，长相必须一致：
 * - 正常位置：作为列表项排在大标题与筛选行之后（标题在上、工具条在下）；
 * - 吸顶：`stickyHeader` 让它停在视口顶部，上滑时继续可点。
 *
 * 顶栏是浮层、盖在内容之上，所以吸顶那一刻必须自己让出顶栏那一行高度：
 * 否则磨砂条会压掉「退出批量 / 已选 N 个 / 清除 / 全选」——
 * 用户报的「批量时顶部被挡住」就是这一行没让位。未吸顶时这 40dp 落在顶栏
 * 本来的透明区域里，不会多出一块看不出用处的空白。
 */
/** 云端探索筛选弹层：条件 + 社团 / 声优 / 标签分区，交互与曲库「筛选」面板一致。 */
@Composable
internal fun CloudExploreFilterSheet(
    subtitleOnly: Boolean,
    onSubtitleOnly: (Boolean) -> Unit,
    facets: com.kiite.player.domain.CloudExploreFacetsState,
    circleId: Long?,
    circleName: String?,
    onCircle: (Long?, String?) -> Unit,
    vaId: String?,
    vaName: String?,
    onVa: (String?, String?) -> Unit,
    tagId: Long?,
    tagName: String?,
    onTag: (Long?, String?) -> Unit,
    onRetryFacets: () -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sections = buildList {
        add("条件" to subtitleOnly)
        add("社团" to (circleId != null))
        add("声优" to (vaId != null))
        add("标签" to (tagId != null))
    }
    var section by remember { mutableStateOf(0) }
    if (section >= sections.size) section = 0
    var facetQuery by remember(section) { mutableStateOf("") }
    val activeCount = (if (subtitleOnly) 1 else 0) + listOfNotNull(circleId, vaId, tagId).size
    AppBottomSheet(onDismissRequest = onDismiss, title = "筛选") {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                sections.forEachIndexed { i, (label, on) ->
                    AsmrFilterChip(
                        selected = section == i,
                        onClick = { section = i },
                        label = { Text((if (on && section != i) "● " else "") + label) },
                    )
                }
            }
            HorizontalDivider()
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(LibraryDim.height440)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = Spacing.xl),
            ) {
                val sectionName = sections[section].first
                if (sectionName == "条件") {
                    FilterMenuLabel("条件")
                    DropdownMenuItem(
                        text = { Text((if (!subtitleOnly) "● " else "   ") + "全部") },
                        onClick = { onSubtitleOnly(false) },
                    )
                    DropdownMenuItem(
                        text = { Text((if (subtitleOnly) "● " else "   ") + "仅有字幕") },
                        onClick = { onSubtitleOnly(true) },
                    )
                } else {
                    val kind = when (sectionName) {
                        "社团" -> "circles"
                        "声优" -> "vas"
                        else -> "tags"
                    }
                    val entries: List<Triple<String, String, Int>> = when (kind) {
                        "circles" -> facets.circles.map { Triple(it.id.toString(), it.name ?: it.id.toString(), it.count) }
                        "vas" -> facets.vas.map { Triple(it.id, it.name ?: it.id, it.count) }
                        else -> facets.tags.map { Triple(it.id.toString(), it.name ?: it.id.toString(), it.count) }
                    }
                    val selectedId = when (kind) {
                        "circles" -> circleId?.toString()
                        "vas" -> vaId
                        else -> tagId?.toString()
                    }
                    OutlinedTextField(
                        value = facetQuery,
                        onValueChange = { facetQuery = it },
                        label = { Text("搜索" + sectionName + "名") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                    )
                    FilterMenuLabel(sectionName)
                    DropdownMenuItem(
                        text = { Text((if (selectedId == null) "● " else "   ") + "全部") },
                        onClick = {
                            when (kind) {
                                "circles" -> onCircle(null, null)
                                "vas" -> onVa(null, null)
                                else -> onTag(null, null)
                            }
                        },
                    )
                    when {
                        facets.loading && entries.isEmpty() -> DropdownMenuItem(
                            text = { Text("正在加载分类…") },
                            onClick = {},
                        )
                        !facets.error.isNullOrBlank() && entries.isEmpty() -> DropdownMenuItem(
                            text = { Text("加载失败，点击重试") },
                            onClick = onRetryFacets,
                        )
                        entries.isEmpty() -> DropdownMenuItem(
                            text = { Text("暂时没有可用的分类") },
                            onClick = {},
                        )
                        else -> {
                            val q = facetQuery.trim()
                            val shown = entries
                                .filter { q.isEmpty() || it.second.contains(q, ignoreCase = true) }
                                .sortedByDescending { it.third }
                                .take(300)
                            if (shown.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("没有匹配「" + q + "」的分类") },
                                    onClick = {},
                                )
                            } else {
                                shown.forEach { item ->
                                    val id = item.first
                                    val name = item.second
                                    val count = item.third
                                    DropdownMenuItem(
                                        text = { Text((if (id == selectedId) "● " else "   ") + name + "  " + count) },
                                        onClick = {
                                            when (kind) {
                                                "circles" -> onCircle(id.toLongOrNull(), name)
                                                "vas" -> onVa(id, name)
                                                else -> onTag(id.toLongOrNull(), name)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (activeCount > 0) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextAction(text = "清除筛选", onClick = onClearAll)
                }
            }
        }
    }
}

internal fun shelfDownloading(
    item: CloudShelfItem,
    tasks: List<com.kiite.player.core.DownloadTask>,
): Boolean = when (item.work.source) {
    com.kiite.player.core.CloudSource.ASMR_ONE ->
        item.work.numericId?.let {
            com.kiite.player.core.DownloadTaskUi.findAsmrTask(tasks, it)
        }?.status == com.kiite.player.core.DownloadTaskStatus.RUNNING
    com.kiite.player.core.CloudSource.DLSITE ->
        com.kiite.player.core.DownloadTaskUi.findDlsiteTask(tasks, item.work.sourceId)
            ?.status == com.kiite.player.core.DownloadTaskStatus.RUNNING
    else -> false
}

@Composable
internal fun CloudSearchCover(
    work: com.kiite.player.core.CloudWork,
    coverOverride: String? = null,
) {
    Box(
        Modifier
            .size(LibraryDim.box44)
            .clip(asmrShape(Radius.xs))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.LibraryMusic,
            null,
            Modifier.size(IconSize.md),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        (coverOverride ?: work.coverUrl)?.takeIf { it.isNotBlank() }?.let { cover ->
            AsyncImage(
                model = coverModel(cover),
                contentDescription = "封面 " + work.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun BatchBar(
    hiddenCount: Int = 0,
    selectedCount: Int,
    onExit: () -> Unit,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onEditName: () -> Unit,
    onFavorite: () -> Unit,
    onMarkR18: () -> Unit,
    onMarkAll: () -> Unit,
    onAddToQueue: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = LocalTopBarMetrics.current.bar)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
            .clip(asmrShape(Radius.md))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = Spacing.xs),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onExit) {
                Icon(Icons.Default.Close, null, Modifier.size(IconSize.xs))
                Spacer(Modifier.width(Spacing.xxs))
                Text("退出批量")
            }
            Spacer(Modifier.weight(1f))
            Text(
                "已选 $selectedCount" + if (hiddenCount > 0) " · 隐藏 $hiddenCount" else "",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(enabled = selectedCount > 0, onClick = onClear) { Text("清除") }
            TextButton(onClick = onSelectAll) { Text("全选") }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.itemGap),
        ) {
            TextButton(enabled = selectedCount == 1, onClick = onEditName) { Text("编辑名称") }
            TextButton(onClick = onFavorite) { Text("收藏置顶") }
            TextButton(onClick = onMarkR18) { Text("标为成人") }
            TextButton(onClick = onMarkAll) { Text("标为全年龄") }
            TextButton(onClick = onAddToQueue) { Text("加入播放列表") }
            // 删除放在最后、用错误色：它和上面那排「整理动作」不是一类，
            // 但批量模式下必须够得着 —— 以前只能逐个进详情页删。
            TextButton(enabled = selectedCount > 0, onClick = onDelete) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        }
        if (selectedCount == 0) {
            Text(
                "点作品勾选，或长按任意作品快速勾选",
                Modifier.padding(start = Spacing.md, bottom = Spacing.itemGap),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 竖屏筛选行的溢出菜单：显示方式 / 批量 / 社团 / 标签 / 声优 / 自定义标签 / 系列 / 智能收藏。
 * 排序 / 台本 / 年龄限制 / 收藏留给行内 chip（最高频），其余收进来，让筛选头保持一行。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun OverflowFilterMenu(
    vm: MainViewModel,
    settings: AppSettings,
    batch: Boolean,
    onBatch: (Boolean) -> Unit,
    originFilter: String?,
    onOrigin: (String?) -> Unit,
    circles: List<String>,
    circleFilter: String?,
    onCircle: (String?) -> Unit,
    tags: List<String>,
    tagFilter: String?,
    onTag: (String?) -> Unit,
    vas: List<String>,
    vaFilter: String?,
    onVa: (String?) -> Unit,
    customTags: List<String>,
    customTagFilter: String?,
    onCustomTag: (String?) -> Unit,
    series: List<String>,
    seriesFilter: String?,
    onSeries: (String?) -> Unit,
    smartCollections: List<com.kiite.player.data.SmartCollection>,
    onApplySmart: (com.kiite.player.data.SmartCollection) -> Unit,
    onSmartSave: () -> Unit,
    onSmartManage: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf(0) }
    val active = listOfNotNull(originFilter, circleFilter, tagFilter, vaFilter, customTagFilter, seriesFilter).size
    Box {
        AsmrFilterChip(
            selected = active > 0,
            onClick = { open = true },
            label = { Text(if (active > 0) "筛选 " + active else "筛选") },
        )
    }
    // 底部面板 + 分区标签：筛选类型多、单个类型条目也多（社团/标签几十上百条），
    // 全部竖排要滚很久才摸到下一类。顶部一行横向滚动的分区 chip 直接跳转，
    // 下方只渲染当前分区（内部可滚）。有激活筛选的分区在 chip 前带 ● 提示。
    if (open) {
        AppBottomSheet(onDismissRequest = { open = false }) {
            val sections = buildList {
                add("显示" to (settings.projectLayout != "list"))
                add("来源" to (originFilter != null))
                add("批量" to batch)
                if (circles.isNotEmpty()) add("社团" to (circleFilter != null))
                if (tags.isNotEmpty()) add("标签" to (tagFilter != null))
                if (vas.isNotEmpty()) add("声优" to (vaFilter != null))
                if (customTags.isNotEmpty()) add("自定义" to (customTagFilter != null))
                if (series.isNotEmpty()) add("系列" to (seriesFilter != null))
                add("智能收藏" to false)
            }
            if (section >= sections.size) section = 0
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    sections.forEachIndexed { i, (label, on) ->
                        AsmrFilterChip(
                            selected = section == i,
                            onClick = { section = i },
                            label = { Text((if (on && section != i) "● " else "") + label) },
                        )
                    }
                }
                HorizontalDivider()
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(LibraryDim.height440)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = Spacing.xl),
                ) {
                    when (sections.getOrNull(section)?.first) {
                        "显示" -> {
                            FilterMenuLabel("显示方式")
                            listOf("list" to "列表", "medium" to "中图标", "large" to "大图标").forEach { (id, label) ->
                                DropdownMenuItem(
                                    text = { Text((if (settings.projectLayout == id) "● " else "   ") + label) },
                                    onClick = { vm.setProjectLayout(id) },
                                )
                            }
                        }
                        "来源" -> {
                            FilterMenuLabel("云端来源")
                            DropdownMenuItem(
                                text = { Text((if (originFilter == null) "● " else "   ") + "全部") },
                                onClick = { onOrigin(null) },
                            )
                            LibraryOrigin.ALL.forEach { origin ->
                                DropdownMenuItem(
                                    text = { Text((if (originFilter == origin) "● " else "   ") + LibraryOrigin.label(origin)) },
                                    onClick = { onOrigin(if (originFilter == origin) null else origin) },
                                )
                            }
                        }
                        "批量" -> {
                            FilterMenuLabel("批量分类")
                            DropdownMenuItem(
                                text = { Text(if (batch) "退出批量分类" else "进入批量分类") },
                                onClick = { onBatch(!batch); open = false },
                            )
                            FilterMenuLabel("DLsite 识别")
                            DropdownMenuItem(
                                text = { Text("批量识别全部作品（已识别 " + vm.dlsiteCount + " 部，已识别的自动跳过）") },
                                onClick = {
                                    vm.fetchDlsiteForAll()
                                    open = false
                                },
                            )
                        }
                        "社团" -> {
                            FilterMenuLabel("社团")
                            DropdownMenuItem(
                                text = { Text((if (circleFilter == null) "● " else "   ") + "全部") },
                                onClick = { onCircle(null) },
                            )
                            circles.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text((if (circleFilter == c) "● " else "   ") + c) },
                                    onClick = { onCircle(if (circleFilter == c) null else c) },
                                )
                            }
                        }
                        "标签" -> {
                            FilterMenuLabel("标签")
                            DropdownMenuItem(
                                text = { Text((if (tagFilter == null) "● " else "   ") + "全部") },
                                onClick = { onTag(null) },
                            )
                            tags.forEach { t ->
                                DropdownMenuItem(
                                    text = { Text((if (tagFilter == t) "● " else "   ") + t) },
                                    onClick = { onTag(if (tagFilter == t) null else t) },
                                )
                            }
                        }
                        "声优" -> {
                            FilterMenuLabel("声优")
                            DropdownMenuItem(
                                text = { Text((if (vaFilter == null) "● " else "   ") + "全部") },
                                onClick = { onVa(null) },
                            )
                            vas.forEach { v ->
                                DropdownMenuItem(
                                    text = { Text((if (vaFilter == v) "● " else "   ") + v) },
                                    onClick = { onVa(if (vaFilter == v) null else v) },
                                )
                            }
                        }
                        "自定义" -> {
                            FilterMenuLabel("自定义标签")
                            DropdownMenuItem(
                                text = { Text((if (customTagFilter == null) "● " else "   ") + "全部") },
                                onClick = { onCustomTag(null) },
                            )
                            customTags.forEach { t ->
                                DropdownMenuItem(
                                    text = { Text((if (customTagFilter == t) "● " else "   ") + t) },
                                    onClick = { onCustomTag(if (customTagFilter == t) null else t) },
                                )
                            }
                        }
                        "系列" -> {
                            FilterMenuLabel("系列")
                            DropdownMenuItem(
                                text = { Text((if (seriesFilter == null) "● " else "   ") + "全部") },
                                onClick = { onSeries(null) },
                            )
                            series.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text((if (seriesFilter == s) "● " else "   ") + s) },
                                    onClick = { onSeries(if (seriesFilter == s) null else s) },
                                )
                            }
                        }
                        else -> {
                            // 智能收藏（兜底分支）
                            FilterMenuLabel("智能收藏")
                            DropdownMenuItem(
                                text = { Text("存为智能收藏") },
                                onClick = { onSmartSave(); open = false },
                            )
                            smartCollections.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text("★ " + c.name) },
                                    onClick = { onApplySmart(c); open = false },
                                )
                            }
                            if (smartCollections.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("管理…") },
                                    onClick = { onSmartManage(); open = false },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 横屏用的「筛选」下拉：排序 / 分类 / 批量 / 社团 / 标签 / 声优 全收进来，给列表让出高度。 */
@Composable
internal fun CompactFilterMenu(
    vm: MainViewModel,
    settings: AppSettings,
    totalCount: Int,
    scriptFilter: Int,
    onScriptFilter: (Int) -> Unit,
    ratingFilter: Int,
    onRatingFilter: (Int) -> Unit,
    originFilter: String?,
    onOrigin: (String?) -> Unit,
    batch: Boolean,
    onBatch: (Boolean) -> Unit,
    selectedCount: Int,
    onMarkAdult: () -> Unit,
    onMarkAllAges: () -> Unit,
    circles: List<String>,
    circleFilter: String?,
    onCircle: (String?) -> Unit,
    tags: List<String>,
    tagFilter: String?,
    onTag: (String?) -> Unit,
    vas: List<String>,
    vaFilter: String?,
    onVa: (String?) -> Unit,
    customTags: List<String>,
    customTagFilter: String?,
    onCustomTag: (String?) -> Unit,
    series: List<String>,
    seriesFilter: String?,
    onSeries: (String?) -> Unit,
    onClearMeta: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val active = (if (scriptFilter != 0) 1 else 0) +
        (if (ratingFilter != 0) 1 else 0) +
        (if (originFilter != null) 1 else 0) +
        (if (circleFilter != null) 1 else 0) +
        (if (tagFilter != null) 1 else 0) +
        (if (vaFilter != null) 1 else 0) +
        (if (customTagFilter != null) 1 else 0) +
        (if (seriesFilter != null) 1 else 0)
    Box {
        AsmrFilterChip(
            selected = active > 0 || batch,
            onClick = { open = true },
            label = { Text(if (active > 0) "筛选 " + active else "筛选") },
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            shape = asmrShape(Radius.md),
            containerColor = MaterialTheme.colorScheme.surface,
            border = asmrMenuBorder(),
        ) {
            FilterMenuLabel("排序 · " + totalCount + " 个项目")
            listOf("name" to "名称", "code" to "编号", "tracks" to "曲目", "release" to "发售日", "recent" to "添加日期", "played" to "最近播放", "plays" to "最常播放")
                .forEach { (id, label) ->
                    DropdownMenuItem(
                        text = { Text((if (settings.sortMode == id) "● " else "   ") + label) },
                        onClick = { vm.setSortMode(id) },
                    )
                }
            DropdownMenuItem(
                text = { Text("排序方向：" + (if (settings.sortAsc) "升序" else "降序") + "（点按切换）") },
                onClick = { vm.setSortAsc(!settings.sortAsc) },
            )
            FilterMenuLabel("台本")
            listOf("全部", "有台本", "无台本").forEachIndexed { i, label ->
                DropdownMenuItem(
                    text = { Text((if (scriptFilter == i) "● " else "   ") + label) },
                    onClick = { onScriptFilter(i) },
                )
            }
            FilterMenuLabel("年龄限制")
            listOf("全部", "成人", "全年龄").forEachIndexed { i, label ->
                DropdownMenuItem(
                    text = { Text((if (ratingFilter == i) "● " else "   ") + label) },
                    onClick = { onRatingFilter(i) },
                )
            }
            FilterMenuLabel("云端来源")
            DropdownMenuItem(
                text = { Text((if (originFilter == null) "● " else "   ") + "全部") },
                onClick = { onOrigin(null) },
            )
            LibraryOrigin.ALL.forEach { origin ->
                DropdownMenuItem(
                    text = { Text((if (originFilter == origin) "● " else "   ") + LibraryOrigin.label(origin)) },
                    onClick = { onOrigin(if (originFilter == origin) null else origin) },
                )
            }
            FilterMenuLabel("批量分类")
            DropdownMenuItem(
                text = { Text(if (batch) "退出批量分类" else "进入批量分类") },
                onClick = { onBatch(!batch); if (!batch) open = false },
            )
            DropdownMenuItem(
                text = { Text("标为成人" + (if (selectedCount > 0) "（已选 " + selectedCount + "）" else "")) },
                onClick = { onMarkAdult() },
            )
            DropdownMenuItem(
                text = { Text("标为全年龄") },
                onClick = { onMarkAllAges() },
            )
            if (circles.isNotEmpty()) {
                FilterMenuLabel("社团")
                DropdownMenuItem(
                    text = { Text((if (circleFilter == null) "● " else "   ") + "全部") },
                    onClick = { onCircle(null) },
                )
                circles.forEach { c ->
                    DropdownMenuItem(
                        text = { Text((if (circleFilter == c) "● " else "   ") + c) },
                        onClick = { onCircle(if (circleFilter == c) null else c) },
                    )
                }
            }
            if (tags.isNotEmpty()) {
                FilterMenuLabel("标签")
                DropdownMenuItem(
                    text = { Text((if (tagFilter == null) "● " else "   ") + "全部") },
                    onClick = { onTag(null) },
                )
                tags.forEach { t ->
                    DropdownMenuItem(
                        text = { Text((if (tagFilter == t) "● " else "   ") + t) },
                        onClick = { onTag(if (tagFilter == t) null else t) },
                    )
                }
            }
            if (vas.isNotEmpty()) {
                FilterMenuLabel("声优")
                DropdownMenuItem(
                    text = { Text((if (vaFilter == null) "● " else "   ") + "全部") },
                    onClick = { onVa(null) },
                )
                vas.forEach { v ->
                    DropdownMenuItem(
                        text = { Text((if (vaFilter == v) "● " else "   ") + v) },
                        onClick = { onVa(if (vaFilter == v) null else v) },
                    )
                }
            }
            if (customTags.isNotEmpty()) {
                FilterMenuLabel("自定义标签")
                DropdownMenuItem(
                    text = { Text((if (customTagFilter == null) "● " else "   ") + "全部") },
                    onClick = { onCustomTag(null) },
                )
                customTags.forEach { t ->
                    DropdownMenuItem(
                        text = { Text((if (customTagFilter == t) "● " else "   ") + t) },
                        onClick = { onCustomTag(if (customTagFilter == t) null else t) },
                    )
                }
            }
            if (series.isNotEmpty()) {
                FilterMenuLabel("系列")
                DropdownMenuItem(
                    text = { Text((if (seriesFilter == null) "● " else "   ") + "全部") },
                    onClick = { onSeries(null) },
                )
                series.forEach { s ->
                    DropdownMenuItem(
                        text = { Text((if (seriesFilter == s) "● " else "   ") + s) },
                        onClick = { onSeries(if (seriesFilter == s) null else s) },
                    )
                }
            }
            if (active > 0) {
                DropdownMenuItem(
                    text = { Text("清除全部筛选") },
                    onClick = {
                        onScriptFilter(0); onRatingFilter(0); onOrigin(null)
                        onClearMeta(); onCustomTag(null); onSeries(null)
                    },
                )
            }
        }
    }
}

@Composable
internal fun FilterMenuLabel(text: String) {
    // 统一走 SheetSectionLabel：内边距与字号跟其它弹层一致（原来是 16/6 + labelSmall）
    SheetSectionLabel(text, color = MaterialTheme.colorScheme.primary)
}

/** 长按批量中「编辑名称」的快捷弹窗：自定义作品名 + 收藏置顶。 */
