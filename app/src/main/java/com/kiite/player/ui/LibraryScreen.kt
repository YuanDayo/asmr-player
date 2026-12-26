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
private object LibraryDim {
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


private val DLSITE_SEARCH_SORTS = listOf(
    "owned" to "已购", "free" to "免费", "new" to "新作", "ranking" to "排行", "discount" to "折扣",
)
private val ASMR_SEARCH_SORTS = listOf(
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
private fun LibraryContent(vm: MainViewModel, onOverlayChange: (Boolean) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val selectedProject by vm.selectedProject.collectAsStateWithLifecycle()
    val manualLinks by vm.manualLinks.collectAsStateWithLifecycle()
    val currentTrack by vm.currentTrack.collectAsStateWithLifecycle()
    var showRootPicker by remember { mutableStateOf(false) }
    // 曲库筛选条件放在页面层：窄屏进作品详情时列表会离开组合，筛选不能跟着丢；
    // rememberSaveable 让进程被杀/配置变化后也能恢复。
    val libraryFilters = rememberSaveable(saver = LibraryFilterState.Saver) { LibraryFilterState() }
    // 搜索框默认收起：多数时候不用搜索，收起后音频列表整体上移
    var searchOpen by remember { mutableStateOf(false) }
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
    var asmrPick by remember { mutableStateOf<com.kiite.player.core.AsmrOneWork?>(null) }
    var asmrDetailId by remember { mutableStateOf<Long?>(null) }
    var dlsiteDetailCode by remember { mutableStateOf<String?>(null) }
    var dlsiteWebPage by remember { mutableStateOf<Pair<String, String>?>(null) }
    var scriptPickerTrack by remember { mutableStateOf<TrackEntry?>(null) }
    // 台本匹配报告的开关放在这一层：曲库顶栏与筛选弹窗都能打开它
    var scriptReportOpen by remember { mutableStateOf(false) }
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
        asmrPick = null
        asmrDetailId = null
        dlsiteDetailCode = null
        dlsiteWebPage = null
        if (selectedProjectNow != null) {
            vm.selectProject(null)
        } else {
            listState.animateScrollToItem(0)
        }
    }

    // 首页「建议封面」带来的项目：在这一层就打开详情，并把 projectPath 从意图里摘掉。
    // 列表那层只负责排序与筛选，否则从详情返回时它会再执行一次「打开某部作品」。
    val homeProjectIntent by vm.libraryIntent.collectAsStateWithLifecycle()
    LaunchedEffect(homeProjectIntent?.projectPath) {
        val path = homeProjectIntent?.projectPath ?: return@LaunchedEffect
        vm.selectProject(path)
        vm.clearLibraryProjectIntent()
    }
    // 播放页「查看作品详情」跨页直达云端详情（远端曲目用）
    LaunchedEffect(homeProjectIntent?.cloudSource, homeProjectIntent?.cloudId) {
        val source = homeProjectIntent?.cloudSource ?: return@LaunchedEffect
        val id = homeProjectIntent?.cloudId ?: return@LaunchedEffect
        when (source) {
            "asmrone" -> id.toLongOrNull()?.let { asmrDetailId = it }
            "dlsite" -> dlsiteDetailCode = id
        }
        vm.consumeLibraryIntent()
    }

    // 首页「DLsite / asmr.one」入口带过来的来源：打开独立搜索页，并把来源预选到对应云端栏目。
    // 这两个站点只能「按词搜」（没有可浏览的首页），所以落点是「搜索页 + 云端来源」，
    // 而不是把用户丢进一个空列表 —— 那才是计划里说的「假入口」。
    var seedSourceTab by remember { mutableIntStateOf(0) }
    // 顶栏云图标和首页「更多」共用同一套云端探索：打开曲库搜索页并展开 kikoeru 云端结果
    val openCloudExplorePage: () -> Unit = {
        seedSourceTab = 3
        searchPageOpen = true
    }
    LaunchedEffect(homeProjectIntent?.source) {
        val source = homeProjectIntent?.source ?: return@LaunchedEffect
        seedSourceTab = if (source == "asmrone") 3 else 2
        searchPageOpen = true
        // 消费一次就清空：否则退出搜索页再回曲库，还会被上一轮的来源套住
        vm.consumeLibraryIntent()
    }
    // 搜索页关掉后把来源种子清回 0：下次从顶栏放大镜进来要回到「曲目 / 作品」，
    // 不能还停在上一轮的 DLsite 云端栏。
    LaunchedEffect(searchPageOpen) {
        if (!searchPageOpen) seedSourceTab = 0
    }

    // 二级页面（下载页 / 作品页 / asmr.one 选文件）打开期间要通知外层「别接左右划切页」。
    // 这些页面里是 WebView：右滑会被当成「切到播放页」，网页自己的横向手势反而抢不到事件。
    // 用回调往上报而不是读 VM：这是纯 UI 层的临时状态，不该进 ViewModel。
    LaunchedEffect(downloadCode, buyCode, asmrBrowse, asmrPick, asmrDetailId, dlsiteDetailCode, dlsiteWebPage, searchPageOpen) {
        onOverlayChange(
            downloadCode != null || buyCode != null || asmrBrowse != null || asmrPick != null ||
                asmrDetailId != null || dlsiteDetailCode != null || dlsiteWebPage != null || searchPageOpen,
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
            heading = "kikoeru · " + (w.code ?: w.id.toString()),
            hint = "网页仅供浏览，请回列表点「下载」直接保存到曲库",
        ) { asmrBrowse = null }
        return
    }
    asmrPick?.let { w ->
        AsmrOnePickerScreen(vm, w) { asmrPick = null }
        return
    }
    asmrDetailId?.let { id ->
        CloudWorkDetailScreen(
            vm = vm,
            source = com.kiite.player.core.CloudSource.ASMR_ONE,
            id = id.toString(),
            onBack = { asmrDetailId = null },
            onDownloadAsmr = { w ->
                asmrDetailId = null
                asmrPick = w
            },
        )
        return
    }
    dlsiteWebPage?.let { (code, url) ->
        DlsiteDownloadScreen(
            vm = vm,
            code = code,
            owned = false,
            startUrl = url,
            heading = "DLsite 官方页面 · " + code,
            hint = "官方页面用于查看、验证或试听；完成后返回云端详情继续",
        ) { dlsiteWebPage = null }
        return
    }
    dlsiteDetailCode?.let { code ->
        CloudWorkDetailScreen(
            vm = vm,
            source = com.kiite.player.core.CloudSource.DLSITE,
            id = code,
            onBack = { dlsiteDetailCode = null },
            onOpenDlsiteWeb = { c, url ->
                dlsiteWebPage = c to url
            },
        )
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

    val rootPath = settings.rootPath
    if (rootPath == null) {
        EmptyLibrary(onChoose = { showRootPicker = true })
        return
    }

    // 根目录失效（被删/移动/SD 卡拔出/权限收回）：给明确的修复路径，而不是停在旧列表
    if (!File(rootPath).isDirectory) {
        ErrorState(
            title = "曲库目录不存在或不可读",
            description = rootPath + "\n目录可能已被删除、移动，或存储权限被收回。重新选择一个目录即可恢复使用。",
            icon = Icons.Default.FolderOpen,
            action = { PrimaryAction(text = "重新选择文件夹", onClick = { showRootPicker = true }) },
        )
        return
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
                        rootPath = rootPath,
                        scanning = scanning,
                        projectCount = scan?.projectCount ?: 0,
                        trackCount = scan?.trackCount ?: 0,
                        matched = scan?.withScriptCount ?: 0,
                        searchOpen = searchOpen,
                        onToggleSearch = { searchPageOpen = true },
                        onOpenOnline = openCloudExplorePage,
                        onRescan = { vm.refreshCloudShelf(); vm.rescan() },
                        onChangeRoot = { showRootPicker = true },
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
                        onAsmrPick = { asmrPick = it },
                        onAsmrDetail = { asmrDetailId = it.id },
                        onDlsiteDetail = { dlsiteDetailCode = it },
                        onOpen = { vm.selectProject(it) },
                        showSearch = searchOpen,
                        listState = listState,
                        filters = libraryFilters,
                        compact = true,
                        onChangeRoot = { showRootPicker = true },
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
                                onPlayDlsite = { dlsiteDetailCode = it },
                                listState = detailListState,
                                onOverlayChange = onOverlayChange,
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
                                onAsmrPick = { asmrPick = it },
                        onAsmrDetail = { asmrDetailId = it.id },
                        onDlsiteDetail = { dlsiteDetailCode = it },
                                onOpen = { vm.selectProject(it) },
                                showSearch = searchOpen,
                                listState = listState,
                                filters = libraryFilters,
                                // 大标题块：ProjectList 把它当列表第一项塞进滚动容器
                                header = {
                                    RootHeader(
                                        rootPath = rootPath,
                                        scanning = scanning,
                                        projectCount = scan?.projectCount ?: 0,
                                        trackCount = scan?.trackCount ?: 0,
                                        matched = scan?.withScriptCount ?: 0,
                                        searchOpen = searchOpen,
                                        onToggleSearch = { searchPageOpen = true },
                        onOpenOnline = openCloudExplorePage,
                                        onRescan = { vm.refreshCloudShelf(); vm.rescan() },
                                        onChangeRoot = { showRootPicker = true },
                                        onOpenReport = { scriptReportOpen = true },
                                    )
                                },
                                onChangeRoot = { showRootPicker = true },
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
                            onPlayDlsite = { dlsiteDetailCode = it },
                            listState = detailListState,
                            // 窄屏二级页没有大标题垫在顶栏下：顶栏常驻磨砂，别留一条透明的空带
                            frostTopBar = true,
                            onOverlayChange = onOverlayChange,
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
                        onAsmrPick = { asmrPick = it },
                        onAsmrDetail = { asmrDetailId = it.id },
                        onDlsiteDetail = { dlsiteDetailCode = it },
                        // 从搜索结果打开作品：先关掉搜索页，让详情正常从卡片位置长出来
                        onOpen = {
                            searchPageOpen = false
                            vm.selectProject(it)
                        },
                        showSearch = true,
                        searchOnly = true,
                        // 首页「DLsite / asmr.one」入口带来的来源（否则为 0，与改动前一致）
                        initialSourceTab = seedSourceTab,
                        listState = searchListState,
                        header = null,
                        onChangeRoot = { showRootPicker = true },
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
private fun EmptyLibrary(onChoose: () -> Unit) {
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
private fun SearchTopBar(onBack: () -> Unit) {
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

/**
 * 搜索页一级来源分段控件：本地 / 云端。
 *
 * 参考图里这排是「一个圆角容器里两半，选中的一半填色」。不放两个并排的队列表按钮：
 * 并排按钮看不出「这是一组、二者互斥」，用户会以为是两个独立入口。
 */
@Composable
private fun SearchSourceSegment(cloud: Boolean, onLocal: () -> Unit, onCloud: () -> Unit) {
    val shape = asmrShape(Radius.pill)
    Row(
        Modifier
            .fillMaxWidth()
            .height(TouchTarget.min)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(asmrBorder(shape))
            .padding(Spacing.xxs),
    ) {
        SegmentHalf("本地", selected = !cloud, onClick = onLocal, modifier = Modifier.weight(1f))
        SegmentHalf("云端", selected = cloud, onClick = onCloud, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SegmentHalf(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = asmrShape(Radius.pill)
    Box(
        modifier
            .fillMaxHeight()
            .clip(shape)
            .then(
                if (selected) Modifier.background(MaterialTheme.colorScheme.primary) else Modifier,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RootHeader(
    rootPath: String,
    scanning: Boolean,
    projectCount: Int,
    trackCount: Int,
    matched: Int,
    searchOpen: Boolean,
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
        "曲库",
        modifier = Modifier.padding(start = Spacing.lg, top = Spacing.sm),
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
            Icon(Icons.Default.Search, if (searchOpen) "收起搜索" else "搜索")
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
private fun LibrarySearchField(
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
private fun SearchHistoryRow(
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
private fun ProjectList(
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
    val all = scan?.projects ?: emptyList()
    // 筛选状态委托给页级持有者（见 LibraryFilterState 注释）：本函数内继续用普通变量读写，
    // 进详情再返回时条件不变，列表也不必重扫一遍筛选项。
    var query by filters.query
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
    // asmr.one 原生下载状态（进度显示在结果行与状态条上）
    val asmrDl by vm.asmrDownload.collectAsStateWithLifecycle()
    // 曲库在线收藏区：asmr.one 喜欢（含缓存）+ 本机收藏（云端）+ DLsite 已购未下载
    val cloudFav by vm.cloudFavoritesState.collectAsStateWithLifecycle()
    val localFavs by vm.localFavorites.collectAsStateWithLifecycle()
    val dlsiteDl by vm.dlsiteDownload.collectAsStateWithLifecycle()
    val downloadTasks by vm.downloadTasks.collectAsStateWithLifecycle()
    // DLsite 已购 zip 下载完成后自动解压入库（只导入一次）；用户不用再进下载管理点一次
    LaunchedEffect(dlsiteDl?.completed, dlsiteDl?.savedPath, dlsiteDl?.savedPaths) {
        val st = dlsiteDl ?: return@LaunchedEffect
        if (!st.completed) return@LaunchedEffect
        val paths = st.savedPaths.ifEmpty { listOfNotNull(st.savedPath) }
        if (paths.none { it.endsWith(".zip", ignoreCase = true) }) return@LaunchedEffect
        if (downloadTasks.any { t -> t.imported && t.savedPaths.any { p -> p in paths } }) return@LaunchedEffect
        val task = downloadTasks.firstOrNull { t ->
            t.status == com.kiite.player.core.DownloadTaskStatus.COMPLETED && !t.imported &&
                t.savedPaths.any { p -> p in paths }
        }
        vm.extractDownloaded(task?.id)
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
    val homeIntent by vm.libraryIntent.collectAsStateWithLifecycle()
    LaunchedEffect(homeIntent, searchOnly) {
        // 独立搜索页也复用了这个列表，但它不是「曲库落地页」：条件留给真正的曲库页去消费
        if (searchOnly) return@LaunchedEffect
        val i = homeIntent ?: return@LaunchedEffect
        vm.consumeLibraryIntent()
        query = i.query.orEmpty()
        circleFilter = i.circle
        vaFilter = i.voiceActor
        tagFilter = i.tag
        if (i.resetFilters) {
            customTagFilter = null
            seriesFilter = null
            favoriteOnly = false
            originFilter = null
            scriptFilter = 0
            ratingFilter = 0
        }
        i.sortMode?.let { vm.setSortMode(it) }
        i.asc?.let { vm.setSortAsc(it) }
        i.projectPath?.let { vm.selectProject(it) }
        // 列表还没布局时调用是空操作，包一层免得极端情况下抛出来打断跳转
        runCatching { listState.scrollToItem(0) }
    }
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
    val downloadedDlsiteCodes: Set<String> = remember(localProjectByCode, purchases, downloadTasks, dlsiteDl?.completed, dlsiteMeta) {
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
        fun addAsmr(work: com.kiite.player.core.CloudWork) {
            if (work.source != com.kiite.player.core.CloudSource.ASMR_ONE) return
            if (settings.hideR18 && work.isR18) return
            val code = work.sourceId.trim().uppercase()
            if (code.isNotEmpty() && code in localCodes) return
            if (!seen.add(work.key)) return
            add(CloudShelfItem(work, "kikoeru 收藏", work.toAsmrOneWork()))
        }
        cloudFav.asmrFavoriteWorks.forEach(::addAsmr)
        localFavs.forEach { addAsmr(it.work) }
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
            add(CloudShelfItem(work, "DLsite 已购"))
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
    if (all.isEmpty() && cloudShelfItems.isEmpty()) {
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
    // （独立搜索页也不要这一套：搜索框由搜索页自己出，这里再铺一遍就是两条搜索框）
    if (header == null && !searchOnly) filterBlock()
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
        val targetPaths = selected.toSet()
        val trackTotal = targetProjects.sumOf { it.trackCount }
        AppDialog(
            onDismissRequest = { batchDeleteConfirm = false },
            title = "删除选中的 " + targetProjects.size + " 部作品？",
        ) {
            Text(
                "将影响 " + targetProjects.size + " 部作品、共 " + trackTotal + " 首曲目。",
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
        ) {
            Text(
                "以下 " + batchFailures.size + " 部没有处理成功（其余已处理）：",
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
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { smartSaveSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = asmrShape(Radius.xl),
            title = { Text("存为智能收藏") },
            text = {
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
            },
            confirmButton = {
                TextButton(enabled = smartName.isNotBlank() && hasConditions, onClick = {
                        vm.saveSmartCollection(
                            smartName, query, customTagFilter, favoriteOnly,
                            ratingFilter.takeIf { it != 0 },
                        )
                        smartSaveSheet = false
                    }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { smartSaveSheet = false }) { Text("取消") }
            },
        )
    }
    // 「管理智能收藏」：改名条件看说明、删除不要的
    if (smartManageSheet) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { smartManageSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = asmrShape(Radius.xl),
            title = { Text("管理智能收藏") },
            text = {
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
            },
            confirmButton = { TextButton(onClick = { smartManageSheet = false }) { Text("关闭") } },
        )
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
                val unmatchedProjects = all.count { p -> vm.tracksOfProject(p.path).any { !it.hasScript } }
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
    val trackMatches = remember(scan, query) {
        if (query.isBlank()) {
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
    var cloudExpanded by rememberSaveable { mutableStateOf(initialSourceTab >= 2) }
    var cloudSourceKey by rememberSaveable { mutableStateOf(if (initialSourceTab == 3) "asmrone" else "dlsite") }
    // 当前列表是否处于「铺作品卡」的那一页（本地曲目命中 / 作品命中；云端结果另在下方折叠区）
    val showingProjects = (query.isBlank() && !searchOnly) || (localTab == 1 && query.isNotBlank())
    val activeCloudSource = if (cloudSourceKey == "asmrone") {
        com.kiite.player.core.CloudSource.ASMR_ONE
    } else {
        com.kiite.player.core.CloudSource.DLSITE
    }
    val activeCloudSort = if (activeCloudSource == com.kiite.player.core.CloudSource.DLSITE) cloudSortDlsite else cloudSortAsmr
    val cloudOnlySubtitle = cloudSubtitleOnly && activeCloudSource == com.kiite.player.core.CloudSource.ASMR_ONE
    val searchContext = searchOnly || query.isNotBlank() || trackHits.isNotEmpty()
    val showCloudExplore = cloudExpanded && (searchOnly || query.isNotBlank())
    LaunchedEffect(cloudExpanded, activeCloudSource, query, activeCloudSort, cloudSubtitleOnly, settings.hideR18, searchOnly, cloudAscending, cloudTagId, cloudCircleId, cloudVaId) {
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
                        autoFocus = true,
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
                                "输入作品名、RJ 编号或曲目名搜索。优先显示本地结果，云端结果可在下方展开浏览或搜索。",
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
        // 扫描失败报告：失败后保留在列表顶部，给出原因与原地重试，不会静默停在旧列表
        if (!searchOnly && scanError != null && !scanning) {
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
        // 全局下载条：asmr.one 下载在后台跑，切回曲库也能看到进度、随手取消
        asmrDl?.takeIf { it.running }?.let { d ->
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
                            "下载中 · " + d.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        DownloadProgressBar(
                            progress = d.progress,
                            modifier = Modifier.padding(top = Spacing.sm),
                            height = Stroke.thick,
                        )
                        Text(
                            downloadDetailText(d),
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
                    TextButton(onClick = { vm.cancelAsmrDownload() }) { Text("取消", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        // 在线收藏区：asmr.one 收藏 / DLsite 已购与本地作品同级出现在曲库里，
        // 点卡片打开云端详情，点下载直接走既有下载链路（完成入库后自动变成普通本地作品）
        // 只有来源筛选时在线收藏区继续显示（按 DLsite / asmr.one 过滤），其它本地筛选才隐藏
        val showCloudShelf = !searchOnly && showingProjects && !batch && !spec.copy(origin = null).hasActiveFilters
        if (showCloudShelf && cloudShelfItems.isNotEmpty()) {
            item(key = "cloud-shelf-header") { CloudShelfHeader(cloudShelfItems.size) }
            if (settings.projectLayout == "list") {
                itemsIndexed(cloudShelfItems, key = { _, item -> "cloud:" + item.work.key }) { _, item ->
                    CloudShelfRow(
                        item = item,
                        downloading = shelfDownloading(item, asmrDl, dlsiteDl),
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
                                downloading = shelfDownloading(item, asmrDl, dlsiteDl),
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
        if (all.isEmpty() && !scanning && !searchOnly && showingProjects) {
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
        if (query.isNotBlank() || trackHits.isNotEmpty()) {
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
        if (query.isNotBlank() && localTab == 0 && trackHits.isEmpty()) {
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
        if (searchContext) {
            item(key = "cloud-expand-header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                        .clip(asmrShape(Radius.md))
                        .background(asmrRowColor())
                        .then(asmrBorder(asmrShape(Radius.md)))
                        .clickable { cloudExpanded = !cloudExpanded }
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
                            if (query.isBlank()) "云端探索" else "云端搜索",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            if (cloudExpanded) {
                                "DLsite / kikoeru · 点击收起"
                            } else if (query.isBlank()) {
                                "DLsite 已购 / kikoeru 热门与分类浏览 · 点击展开"
                            } else {
                                "在 DLsite / kikoeru 搜索「" + query.trim() + "」· 点击展开"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        if (cloudExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        if (cloudExpanded) "收起云端结果" else "展开云端结果",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(IconSize.md),
                    )
                }
            }
        }
        if (cloudExpanded && (searchOnly || query.isNotBlank())) {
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
                                    "kikoeru · " + (cloudFav.asmrAccountName ?: "已登录") +
                                        " · 已同步 " + cloudFav.asmrFavoriteWorks.size + " 部收藏"
                                } else {
                                    "登录 kikoeru 账号可同步喜欢与歌单"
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
                        text = if (activeCloudSource == com.kiite.player.core.CloudSource.DLSITE) "正在加载 DLsite 作品…" else "正在加载 kikoeru 作品…",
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
                }
            }
            itemsIndexed(cloudExploreState.items, key = { _, w -> "cloudhit:" + w.key }) { _, w ->
                if (w.source == com.kiite.player.core.CloudSource.ASMR_ONE) {
                    val view = remember(w.key) { w.toAsmrOneWork() }
                    val thisDl = asmrDl?.takeIf { view != null && it.workId == view.id }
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
                        CloudSearchCover(w)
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
                            thisDl?.let { dl ->
                                if (dl.running || dl.completed || dl.okCount > 0) {
                                    DownloadProgressBar(
                                        progress = if (dl.running) dl.progress else if (dl.completed) 1f else 0f,
                                        modifier = Modifier.padding(top = Spacing.itemGap),
                                        height = Stroke.medium,
                                        bar = if (dl.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(
                                    downloadDetailText(dl),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (dl.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        view?.let { v ->
                            IconButton(onClick = { onAsmrBrowse(v) }) {
                                Icon(Icons.Default.Language, "打开作品页")
                            }
                            when {
                                thisDl?.running == true -> TextAction(
                                    text = "取消",
                                    color = MaterialTheme.colorScheme.error,
                                    onClick = { vm.cancelAsmrDownload() },
                                )
                                else -> TextAction(
                                    text = if (asmrDl?.running == true) "下载中…" else "下载",
                                    enabled = asmrDl?.running != true,
                                    onClick = { onAsmrPick(v) },
                                )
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
                        CloudSearchCover(w)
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
private fun CloudExploreFilterSheet(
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

private fun shelfDownloading(
    item: CloudShelfItem,
    asmrDl: com.kiite.player.domain.AsmrOneController.DownloadState?,
    dlsiteDl: com.kiite.player.domain.DlsiteDownloader.State?,
): Boolean = when (item.work.source) {
    com.kiite.player.core.CloudSource.ASMR_ONE ->
        asmrDl != null && asmrDl.running && asmrDl.workId == item.work.numericId
    com.kiite.player.core.CloudSource.DLSITE ->
        dlsiteDl != null && dlsiteDl.running &&
            dlsiteDl.code?.equals(item.work.sourceId, ignoreCase = true) == true
    else -> false
}

@Composable
private fun CloudSearchCover(work: com.kiite.player.core.CloudWork) {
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
        work.coverUrl?.takeIf { it.isNotBlank() }?.let { cover ->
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
private fun BatchBar(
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
                "已选 " + selectedCount + " 个",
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
private fun OverflowFilterMenu(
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
private fun CompactFilterMenu(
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
private fun FilterMenuLabel(text: String) {
    // 统一走 SheetSectionLabel：内边距与字号跟其它弹层一致（原来是 16/6 + labelSmall）
    SheetSectionLabel(text, color = MaterialTheme.colorScheme.primary)
}

/** 长按批量中「编辑名称」的快捷弹窗：自定义作品名 + 收藏置顶。 */
@Composable
private fun WorkQuickEditDialog(
    vm: MainViewModel,
    project: ProjectEntry,
    onDismiss: () -> Unit,
) {
    val current = vm.workMetaOf(project)
    var name by remember(project.path) { mutableStateOf(current.title) }
    var favorite by remember(project.path) { mutableStateOf(current.favorite) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = asmrShape(Radius.xl),
        title = { Text("编辑作品") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("作品名称") },
                    placeholder = { Text(project.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
                Spacer(Modifier.height(Spacing.itemGap))
                Text(
                    "留空恢复文件夹原名。自定义名称优先显示，RJ 编号会保留在小标题里。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.sm))
                Row(
                    Modifier.fillMaxWidth().clickable { favorite = !favorite }.padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Star,
                        null,
                        tint = if (favorite) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(IconSize.md),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text("收藏（在曲库置顶）", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Switch(checked = favorite, onCheckedChange = { favorite = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.setWorkTitle(project, name)
                vm.setFavorite(project, favorite)
                onDismiss()
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 编辑作品的自定义标签（可多个；已有的可一键加入）。 */
@Composable
private fun TagEditDialog(
    current: List<String>,
    allTags: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(current) }
    var input by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = asmrShape(Radius.xl),
        title = { Text("作品标签") },
        text = {
            Column {
                if (draft.isEmpty()) {
                    Text(
                        "还没有标签。标签是作品级的，可以加多个，并用于曲库筛选。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.itemGap)) {
                        draft.forEach { t ->
                            AsmrFilterChip(
                                selected = true,
                                onClick = { draft = draft - t },
                                label = { Text(t + "  ×") },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("新标签（空格 / 逗号分隔可加多个）") },
                )
                val suggestions = allTags.filter { it !in draft }
                if (suggestions.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.gap10))
                    Text(
                        "已有标签（点一下加入）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.itemGap)) {
                        suggestions.forEach { t ->
                            AssistChip(onClick = { draft = draft + t }, label = { Text(t) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val extra = input.trim().split(Regex("[\\s,，、]+")).filter { it.isNotBlank() }
                onSave((draft + extra).distinct())
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun ProjectDetail(
    vm: MainViewModel,
    project: ProjectEntry?,
    currentPath: String?,
    onBack: () -> Unit,
    onPickScript: (TrackEntry) -> Unit,
    onDownload: (String) -> Unit,
    /** DLsite 在线播放统一路由：打开云端详情并在 Play 面板发起播放（必要时先登录）。 */
    onPlayDlsite: (String) -> Unit = {},
    /** 由外层持有，上滑时连同曲库那行统计一起收起。 */
    listState: LazyListState,
    /**
     * 顶栏是否常驻磨砂。窄屏二级页顶部没有大标题垫着，透明栏会留出一条空白带，
     * 所以让栏直接进入磨砂态；宽屏右栏顶部由左栏标题负责，不强制。
     */
    frostTopBar: Boolean = false,
    /** 覆盖层（下拉看头图）打开时往上报：外层要把悬浮底栏让开，否则迷你条会压在封面上。 */
    onOverlayChange: (Boolean) -> Unit = {},
) {
    val detailListState = listState
    val detailScrolled = rememberTopCollapsed(detailListState)
    val detailScope = rememberCoroutineScope()
    // 下拉看头图的进度（0 = 列表原样，1 = 封面铺满全屏）。手指直接驱动，松手才吸合。
    var coverPull by remember(project?.path) { mutableStateOf(0f) }
    var coverOpen by remember(project?.path) { mutableStateOf(false) }
    // 头图在屏幕上的实际高度（px）：覆盖层靠它算出「从哪儿长起来」。布局完成后才有值。
    var heroHeightPx by remember(project?.path) { mutableStateOf(0f) }
    val revealDensity = LocalDensity.current
    val revealMaxPullPx = with(revealDensity) { DetailRevealDim.maxPull.toPx() }
    var deleteConfirm by androidx.compose.runtime.saveable.rememberSaveable(project?.path) { mutableStateOf(false) }
    var deleteWithFiles by androidx.compose.runtime.saveable.rememberSaveable(project?.path) { mutableStateOf(false) }
    // 新旧详情页开关：旧版等同改动前的布局（标题+播放全部在顶栏、曲目列表内嵌、无头图）
    val detailSettings by vm.settings.collectAsStateWithLifecycle()
    val newDetail = detailSettings.detailLayout != "old"

    // ---------- 下拉看头图：手势只在本页顶部生效 ----------
    // 列表已经滚到顶（第一项、偏移 0）才允许接管向下拖，其余滚动原样交还 LazyColumn。
    val detailAtTop = remember {
        derivedStateOf {
            detailListState.firstVisibleItemIndex == 0 && detailListState.firstVisibleItemScrollOffset == 0
        }
    }
    // 松手后按阈值吸合：过阈值去全屏，没过弹回列表。
    var settleJob by remember(project?.path) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun settleCover(target: Float) {
        settleJob?.cancel()
        settleJob = detailScope.launch {
            animate(
                initialValue = coverPull,
                targetValue = target,
                animationSpec = Motion.standard(Motion.MEDIUM),
            ) { value, _ -> coverPull = value }
            if (target <= 0f) coverOpen = false
        }
    }
    // 全屏封面覆盖层建在 Column 之外（要盖住整页），拿不到列表分支里算好的 heroCoverPath，
    // 这里按同一套「编号 or 标题映射」口径再取一次，免得只有标题识别的作品又空着头图。
    val revealProject = project
    val revealCoverPath = revealProject?.let { vm.dlsiteCoverOf(it.path) ?: it.coverPath }
    // 有没有可展开的封面：整套下拉手势、覆盖层、按钮淡出的总开关
    val hasRevealCover = revealCoverPath != null
    val revealConnection = remember(project?.path, hasRevealCover) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!hasRevealCover || coverOpen || available.y <= 0f || !detailAtTop.value) return Offset.Zero
                coverPull = (coverPull + available.y / revealMaxPullPx).coerceIn(0f, 1f)
                if (coverPull >= 1f) coverOpen = true
                // 吃掉这段下拉：既不让列表越界回弹，也不触发系统的 overscroll 光晕
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!hasRevealCover || coverPull <= 0f) return Velocity.Zero
                val open = coverOpen || coverPull >= DetailRevealDim.threshold
                coverOpen = open
                settleCover(if (open) 1f else 0f)
                // 吞掉这次惯性：吸合动画由 settleCover 负责，别再叠一层列表滑动
                return available
            }
        }
    }
    // 封面消失（清除自选图 / 重抓失败）或切换作品时复位，避免残留遮罩或外层底栏继续隐藏
    LaunchedEffect(revealProject?.path, hasRevealCover) {
        if (!hasRevealCover) {
            settleJob?.cancel()
            settleJob = null
            coverPull = 0f
            coverOpen = false
        }
    }
    // 覆盖层打开时通知外层：悬浮底栏 / 迷你条让位，否则它们会压在封面上（用户说的「遮挡」）
    LaunchedEffect(coverOpen) { onOverlayChange(coverOpen) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onOverlayChange(false) } }
    Box(Modifier.fillMaxSize()) {
    // 窄屏二级页顶栏没有大标题垫着：直接进入磨砂态，小标题常驻
    if (frostTopBar) com.kiite.player.ui.theme.TopBarAlwaysFrosted()
    // 系统返回键：详情页也归它管。之前只有左上角那个箭头能退，按返回键会直接退出应用
    // ——「我明明在第二层，怎么一下退到底了」。返回动画与箭头完全一致（同一个 onBack）。
    androidx.activity.compose.BackHandler(enabled = project != null) { onBack() }
    // 二级页没有大标题那一行，最上面就是返回/操作按钮：整列再让出栏高，
    // 免得这排按钮落在浮层顶栏的点击区里（栏在页面顶部时是透明的，但会吃掉点击）。
    // 新版不吃这一档：头图要从顶栏底下铺过去（沉浸式封面），返回/更多是浮在封面上的。
    Column(Modifier.fillMaxSize().padding(top = if (newDetail) 0.dp else LocalTopBarMetrics.current.bar)) {
        if (!newDetail) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixIconButton(modifier = Modifier.size(TouchTarget.min), onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, "返回")
                }
                // 旧版：标题与「播放全部」就在这里
                MiuixText(
                    projectTitle(vm, project),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (project != null && project.trackCount > 0) {
                    MiuixIconTextButton(
                        text = "播放全部",
                        icon = Icons.Default.PlayArrow,
                        onClick = {
                            val queue = vm.tracksOfProject(project.path)
                            queue.firstOrNull()?.let { vm.playTrack(it, queue) }
                        },
                    )
                }
                if (project != null && project.trackCount > 0) {
                    MiuixIconTextButton(
                        text = "写入台本标签",
                        icon = Icons.Default.Save,
                        onClick = { vm.embedProject(project.path) },
                    )
                }
                if (project != null) {
                    MiuixIconTextButton(
                        text = "删除",
                        icon = Icons.Default.Delete,
                        onClick = { deleteWithFiles = false; deleteConfirm = true },
                    )
                }
                val archives = if (project != null) vm.archivesOfProject(project.path) else emptyList()
                archives.firstOrNull { it.extractable }?.let { zip ->
                    MiuixIconTextButton(
                        text = "解压",
                        icon = Icons.Default.FolderOpen,
                        onClick = { vm.extractArchive(zip.path) },
                    )
                }
            }
            HorizontalDivider()
        }

        if (project == null) return@Column

        // ---------- 共享状态与弹窗（头图 / 标签 / DLsite / 选集都在同一个滚动列表里） ----------
        val workMetaMap by vm.workMeta.collectAsStateWithLifecycle()
        val manualTags by vm.manualTags.collectAsStateWithLifecycle()
        val manualRatings by vm.manualRatings.collectAsStateWithLifecycle()
        val dlsiteMeta by vm.dlsite.collectAsStateWithLifecycle()
        val titleMatches by vm.titleMatches.collectAsStateWithLifecycle()
        val coverOverrides by vm.coverOverrides.collectAsStateWithLifecycle()
        val wm = remember(project, workMetaMap) { vm.workMetaOf(project) }
        val allTracks = remember(project) { vm.tracksOfProject(project.path) }
        val eps = remember(project, workMetaMap, allTracks) { vm.visibleEpisodes(project, allTracks) }
        val chapters = vm.chaptersOf(project)
        val myTags = remember(project, manualTags) { vm.tagsOf(project) }
        val rating = remember(project, manualRatings, dlsiteMeta) { vm.ratingOf(project) }
        val work = remember(project, dlsiteMeta) { vm.dlsiteOf(project.path) }
        // 自动来源（不含手动覆盖）：编辑弹窗与详情页据此展示「当前生效来源」
        val autoTitle = remember(project, work) {
            com.kiite.player.core.MetadataPriority.title("", work?.title, project.name)
        }
        val autoSynopsis = remember(project, work) {
            com.kiite.player.core.MetadataPriority.synopsis("", work?.synopsis)
        }
        // 「暂时显示」是内存态，但会让 shouldHideR18 的结果翻转 —— 放进依赖里才有重组
        val revealedR18 by vm.revealedR18.collectAsStateWithLifecycle()
        val r18Hidden = remember(project, rating, detailSettings.hideR18, revealedR18) {
            vm.shouldHideR18(project)
        }
        // 编号要认「按标题识别」确认过的映射：只认文件夹名的话，标题识别成功后
        // 「重新识别 / 在线播放 / 下载 / 在 DLsite 打开」这些入口仍然是灰的或干脆不出现。
        val code = vm.dlsiteCodeFor(project.path)
        // 详情页头图：自选图 > DLsite 抓到的封面 > 作品目录里的图片；都没有就画占位图
        val heroCoverPath = vm.dlsiteCoverOf(project.path) ?: project.coverPath
        val uriHandler = LocalUriHandler.current
        var editOpen by androidx.compose.runtime.saveable.rememberSaveable(project.path) { mutableStateOf(false) }
        var coverMenu by androidx.compose.runtime.saveable.rememberSaveable(project.path) { mutableStateOf(false) }
        // 自选头图：只做复制，不动曲库里的原图
        val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) vm.setCustomCoverFromUri(project, uri)
        }
        var tagEditor by androidx.compose.runtime.saveable.rememberSaveable(project.path) { mutableStateOf(false) }
        var dlsiteMore by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        // 新版详情页的三个展开态：简介展开、作品信息卡展开、选集里显示已隐藏的集。
        // 全部只影响本页显示，不写任何存储（隐藏集本身仍由「编辑作品」决定）。
        var synopsisExpanded by androidx.compose.runtime.saveable.rememberSaveable(project.path) { mutableStateOf(false) }
        var infoExpanded by androidx.compose.runtime.saveable.rememberSaveable(project.path) { mutableStateOf(false) }
        var showHiddenEps by androidx.compose.runtime.saveable.rememberSaveable(project.path) { mutableStateOf(false) }
        var moreOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        if (deleteConfirm) {
            AlertDialog(
                onDismissRequest = { deleteConfirm = false },
                title = { Text("删除这部作品？") },
                text = {
                    Column {
                        Text(
                            "从曲库移除「" + project.name + "」。默认只移出列表，本地文件不动，之后可在设置的「曲库与扫描」里恢复。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Row(
                            Modifier.fillMaxWidth().clickable { deleteWithFiles = !deleteWithFiles }
                                .padding(vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = deleteWithFiles,
                                onCheckedChange = { deleteWithFiles = it },
                            )
                            Text("同时删除本地文件", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (deleteWithFiles) {
                            Text(
                                "会连同这个作品文件夹里的音频、台本一起删除，无法恢复。" +
                                    "只在该文件夹位于曲库目录内时才允许，根目录不会被删。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        deleteConfirm = false
                        vm.deleteProject(project.path, deleteWithFiles)
                        onBack()
                    }) {
                        Text(
                            if (deleteWithFiles) "删除文件并移除" else "仅移出曲库",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = { TextButton(onClick = { deleteConfirm = false }) { Text("取消") } },
            )
        }
        if (titleMatches.active) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { vm.dismissDlsiteTitleMatches() },
                containerColor = MaterialTheme.colorScheme.surface,
                shape = asmrShape(Radius.xl),
                title = { Text("按标题识别 DLsite 作品") },
                text = {
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            "用文件夹名「" + titleMatches.query + "」搜到的结果，选一个正确的作品；确认后会自动抓标题和封面。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        if (titleMatches.loading) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        titleMatches.error?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        Column(Modifier.heightIn(max = Containers.scrollMaxHeight).verticalScroll(rememberScrollState())) {
                            titleMatches.hits.forEach { hit ->
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            vm.chooseDlsiteTitleMatch(project.path, hit.code)
                                            vm.dismissDlsiteTitleMatches()
                                        }
                                        .padding(vertical = Spacing.sm),
                                ) {
                                    Text(
                                        hit.title?.ifBlank { hit.code } ?: hit.code,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        listOfNotNull(hit.code, hit.circle).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    // 失败时把「重试」放在主按钮位：以前只有「取消」，用户只能退出去再点一遍，
                    // 而且网络/风控抖动本来就该允许原地重试。
                    if (titleMatches.error != null && !titleMatches.loading) {
                        TextButton(onClick = { vm.searchDlsiteByTitle(project.path) }) { Text("重试") }
                    } else {
                        TextButton(onClick = { vm.dismissDlsiteTitleMatches() }) { Text("取消") }
                    }
                },
                dismissButton = if (titleMatches.error != null && !titleMatches.loading) {
                    { TextButton(onClick = { vm.dismissDlsiteTitleMatches() }) { Text("关闭") } }
                } else {
                    null
                },
            )
        }
        // 「看大图」不再走 Dialog：改成页面内的 CoverReveal 覆盖层（见文件末尾），
        // 由下拉/点击驱动同一套进度，动画才能连续。ImageViewer 仍供播放页使用。
        if (coverMenu) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { coverMenu = false },
                title = { Text("作品头图") },
                text = {
                    Column {
                        Text(
                            "可以换成自己喜欢的图（只在本机生效，不动曲库里的原图）；" +
                                "也可以让它重新去 DLsite 抓一次封面。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        if (heroCoverPath != null) {
                            TextButton(onClick = {
                                coverMenu = false
                                vm.saveImageToGallery(heroCoverPath, ProjectTexts.coverFileName(project, work))
                            }) { Text("保存到相册") }
                        }
                        TextButton(onClick = {
                            coverMenu = false
                            coverPicker.launch("image/*")
                        }) { Text("从相册选一张") }
                        TextButton(onClick = {
                            coverMenu = false
                            // 先清掉自选图，再强制重抓，历史上下错的那张才会被覆盖
                            vm.clearCustomCover(project)
                            vm.fetchDlsite(project.path)
                        }) { Text("重新抓取 DLsite 封面") }
                        if (work != null) {
                            TextButton(onClick = {
                                coverMenu = false
                                // 只重下封面：保留已抓到的标题/标签/声优，不重新请求作品页
                                vm.retryDlsiteCover(project.path)
                            }) { Text("仅重试 DLsite 封面") }
                        }
                        if (vm.hasCustomCover(project)) {
                            TextButton(onClick = {
                                coverMenu = false
                                vm.clearCustomCover(project)
                            }) { Text("恢复默认头图") }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { coverMenu = false }) { Text("关闭") }
                },
            )
        }
        if (editOpen) {
            WorkEditDialog(
                project = project,
                tracks = allTracks,
                meta = wm,
                autoTitle = autoTitle,
                autoSynopsis = autoSynopsis,
                knownSeries = vm.knownSeries().filter { it != vm.seriesOf(project) },
                onSave = { title, favorite, synopsis, names, hidden, series ->
                    vm.setWorkTitle(project, title)
                    vm.setFavorite(project, favorite)
                    vm.setSynopsis(project, synopsis)
                    vm.setSeries(project, series)
                    allTracks.forEach { t ->
                        vm.setEpisodeName(project, t.path, names[t.path].orEmpty())
                        if ((t.path in hidden) != (t.path in wm.hidden)) vm.toggleEpisodeHidden(project, t.path)
                    }
                    editOpen = false
                },
                onDismiss = { editOpen = false },
            )
        }
        if (tagEditor) {
            TagEditDialog(
                current = myTags,
                allTags = vm.knownCustomTags(),
                onSave = {
                    vm.setTags(project, it)
                    tagEditor = false
                },
                onDismiss = { tagEditor = false },
            )
        }

        if (!newDetail) {
            // 旧版布局：标题与「播放全部」在顶栏，曲目列表直接内嵌
            EpisodeList(
                vm = vm,
                project = project,
                currentPath = currentPath,
                onPickScript = onPickScript,
                listState = detailListState,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
        // 新版布局：整页一个滚动列表 —— 头图 / 标签 / DLsite 都是列表项，
        // 往下滑自然进入选集，不再有独立的「选集」二级页面
        LazyColumn(
            state = detailListState,
            modifier = Modifier.fillMaxSize().nestedScroll(revealConnection),
            contentPadding = PaddingValues(bottom = LocalBottomBarInset.current),
        ) {
        item(key = "hero") {
        // 全宽沉浸式头图：封面从浮层顶栏底下铺过去，标题与元信息压在底部渐变之上。
        // 返回与「更多」浮在封面两角；原来顶栏那排文字钮全部收进「更多」，功能一个不少。
        val heroCover = heroCoverPath
        val scheme = MaterialTheme.colorScheme
        val titleText = projectTitle(vm, project)
        // 总时长只读聚合：任何一集时长未知就不显示，免得把「算了一半的数」当总数
        val totalDurationText = remember(eps) {
            if (eps.isEmpty() || eps.any { it.durationMs == null }) {
                null
            } else {
                TimeFormat.duration(eps.sumOf { it.durationMs ?: 0L })
            }
        }
        // 头图按封面比例自适应：宽度 × (图高 ÷ 图宽)，再夹在上下限之间。
        // 方图不会被撑成一整屏，超长竖图也不会把选集挤出首屏；量不到比例（无封面 /
        // 解码失败）时用固定档兜底。比例只读文件头，不解码整图。
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val coverAspect = remember(heroCover) { coverAspectOf(heroCover) }
        val heroHeight = remember(maxWidth, coverAspect) {
            if (coverAspect == null) {
                LibraryDim.heroHeight
            } else {
                (maxWidth / coverAspect).coerceIn(LibraryDim.heroMinHeight, LibraryDim.heroMaxHeight)
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(heroHeight)
                // Crop 缩放是小数倍，图片会往上下各多画不到 1px。不裁的话头图最下沿
                // 会漏出一条原图（底色压不住），滚动时像被切了一刀。
                .clipToBounds()
                // 量一下头图在屏幕上的实际高度：覆盖层要用它算「从哪儿长起来」。
                // 放在 layout 回调里写状态，组合阶段不写，避免一帧内反复重组。
                .onGloballyPositioned { heroHeightPx = it.size.height.toFloat() }
                // 点封面不再开 Dialog，走同一套吸合动画：点一下 = 自动下拉到底
                .clickable(enabled = heroCover != null) {
                    coverOpen = true
                    settleCover(1f)
                },
        ) {
            if (heroCover != null) {
                AsyncImage(
                    model = File(heroCover),
                    contentDescription = "作品封面，点击查看大图",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // 没有封面时不要留一块空白：用标题首字做占位，铺满整块头图区；
                // 同时整块可点，直接打开「换头图」菜单（补封面入口）
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(scheme.primaryContainer, scheme.secondaryContainer),
                            ),
                        )
                        .clickable(onClickLabel = "添加封面") { coverMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            titleText.trim().take(1).ifBlank { "♪" },
                            style = MaterialTheme.typography.displaySmall,
                            color = scheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            "点击添加封面",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                }
            }
            // 底部渐变：透明 → 页面背景色。目标色取令牌（不写死黑），深浅皮肤各自适配；
            // 标题落在「已经是背景色」的那一段上，封面再花也压不住字。
            //
            // 高度比头图多 1dp：封面是小数倍 Crop 缩放，会被单独铺进一层，层边界取整时
            // 最下面一行压不住，滚起来就有一条原图漏出来（看着像被切了一刀）。
            // 多出这一档落在背景色上，肉眼不可见。
            // 下拉时封面上的这些「贴片」（渐变 / 标题 / 胶囊 / 按钮）要比封面更早退场：
            // 到 0.62 进度就全透明，全屏那一帧看到的是干净的一张图，没有任何遮挡。
            // 没有封面时不消费下拉，这些贴片始终保持原样（不能无端淡出）。
            val heroOverlayAlpha = if (hasRevealCover) (1f - coverPull * 1.6f).coerceIn(0f, 1f) else 1f
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(heroHeight + 1.dp)
                    .graphicsLayer { alpha = heroOverlayAlpha }
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to scheme.background.copy(alpha = 0.35f),
                            0.18f to androidx.compose.ui.graphics.Color.Transparent,
                            0.40f to androidx.compose.ui.graphics.Color.Transparent,
                            0.66f to scheme.background.copy(alpha = 0.92f),
                            1f to scheme.background,
                        ),
                    ),
            )
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = heroOverlayAlpha }
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            ) {
                MiuixText(
                    titleText,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = scheme.onBackground,
                )
                Spacer(Modifier.height(Spacing.sm))
                // 元信息三枚胶囊：集数 / 总时长 / 分级（编号、社团、发售、收录挪进「作品信息」卡）
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    MetaPill(Icons.Default.MusicNote, eps.size.toString() + " 集")
                    totalDurationText?.let { MetaPill(Icons.Default.Schedule, it) }
                    when (rating) {
                        com.kiite.player.core.WorkRating.ALL ->
                            MetaPill(Icons.Default.ChildCare, rating.label)
                        com.kiite.player.core.WorkRating.R18 ->
                            MetaPill(Icons.Default.Explicit, rating.label)
                        com.kiite.player.core.WorkRating.UNKNOWN -> Unit
                    }
                }
            }
            // 返回 / 更多：浮在封面左上与右上，纵向让开浮层顶栏那一行
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = heroOverlayAlpha }
                    .padding(
                        top = LocalTopBarMetrics.current.bar + Spacing.xs,
                        start = Spacing.md,
                        end = Spacing.md,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DetailRoundButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                )
                Spacer(Modifier.weight(1f))
                Box {
                    DetailRoundButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = "更多操作",
                        onClick = { moreOpen = true },
                    )
                    // 「更多」：编辑 / 换头图 / 写台本标签 / 解压 / 删除 的原入口都在这里，
                    // 触发函数与弹窗状态原样复用，只换了承载容器。
                    DropdownMenu(
                        expanded = moreOpen,
                        onDismissRequest = { moreOpen = false },
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        shape = asmrShape(Radius.md),
                        containerColor = scheme.surface,
                        border = asmrMenuBorder(),
                    ) {
                        DropdownMenuItem(
                            text = { Text("换头图") },
                            onClick = { moreOpen = false; coverMenu = true },
                        )
                        DropdownMenuItem(
                            text = { Text(if (wm.synopsis.isBlank()) "编辑 / 加简介" else "编辑") },
                            onClick = { moreOpen = false; editOpen = true },
                        )
                        if (project.trackCount > 0) {
                            DropdownMenuItem(
                                text = { Text("写入台本标签") },
                                onClick = { moreOpen = false; vm.embedProject(project.path) },
                            )
                        }
                        vm.archivesOfProject(project.path).firstOrNull { it.extractable }?.let { zip ->
                            DropdownMenuItem(
                                text = { Text("解压") },
                                onClick = { moreOpen = false; vm.extractArchive(zip.path) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("删除作品", color = scheme.error) },
                            onClick = {
                                moreOpen = false
                                deleteWithFiles = false
                                deleteConfirm = true
                            },
                        )
                    }
                }
            }
        }
        } // end BoxWithConstraints（头图区，高度按封面比例算）
        // 操作区：主操作实心胶囊 + 描边胶囊 + 圆形收藏钮，紧贴头图渐变下沿
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            PrimaryAction(
                text = "播放全部",
                icon = Icons.Default.PlayArrow,
                enabled = eps.isNotEmpty(),
                onClick = { eps.firstOrNull()?.let { vm.playTrack(it, eps) } },
                modifier = Modifier.weight(1f),
            )
            SecondaryAction(
                text = "加入队列",
                icon = Icons.Default.Add,
                enabled = eps.isNotEmpty(),
                onClick = { vm.queueAddAll(eps) },
            )
            DetailRoundButton(
                icon = if (wm.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = if (wm.favorite) "已收藏，点击取消" else "收藏",
                selected = wm.favorite,
                onClick = { vm.setFavorite(project, !wm.favorite) },
            )
        }
        // 成人作品 + 「隐藏 R18」开着：给一条常驻说明和一个补救动作。
        // 必须在详情页说 —— 返回列表时它已经被过滤掉，那时再提示就晚了。
        if (r18Hidden) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.Explicit,
                    null,
                    Modifier.size(IconSize.sm),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(Spacing.xs))
                MiuixText(
                    "成人作品：回到曲库后不再显示（设置里可关「隐藏 R18」）",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                TextAction(text = "暂时显示", onClick = { vm.revealHiddenR18(project) })
            }
        }
        // 简介：手动编辑 > DLsite 抓取；折叠 3 行，末尾可展开
        val resolvedSynopsis = remember(project, workMetaMap, dlsiteMeta) { vm.resolvedSynopsis(project) }
        val synopsisText = resolvedSynopsis?.value.orEmpty()
        if (synopsisText.isNotBlank()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
                MiuixText(
                    synopsisText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (synopsisExpanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                )
                // 短简介折不满三行时不给「展开」——点了也没变化，反而像坏了
                if (synopsisExpanded || synopsisText.length > LibraryDim.synopsisFoldChars) {
                    TextAction(
                        text = if (synopsisExpanded) "收起 ∧" else "展开 ∨",
                        onClick = { synopsisExpanded = !synopsisExpanded },
                    )
                }
            }
        }
        } // end item "hero"
        item(key = "info") {
        // 操作区：识别 / 分级切换 / 更多。
        //
        // 以前这四五个控件塞在同一个 Row 里，320~360dp 宽的真机上「分级切换」和「更多」会被
        // 挤出屏幕 —— 按钮既点不到，也看不出存在过。现在按钮走 FlowRow 自动换行，
        // 编号只在没识别到时单独占一行（识别后「编号」已经在信息行里了，不必重复）。
        val dlsiteActions: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().padding(start = Spacing.sm, end = Spacing.xs)) {
                if (code == null) {
                    MiuixText(
                        "未识别到 RJ 编号：可以按标题搜一次，或把编号写进文件夹名",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                }
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    FlowCell {
                        MiuixIconTextButton(
                            text = if (work == null) "DLsite 识别" else "重新识别",
                            icon = Icons.Default.Language,
                            enabled = code != null,
                            onClick = { vm.fetchDlsite(project.path) },
                        )
                    }
                    // 封面单独失败时给独立的原地重试，不必整条重新识别
                    if (work != null && work.status.cover != com.kiite.player.core.DlsitePartState.OK) {
                        FlowCell {
                            MiuixIconTextButton(
                                text = "重试封面",
                                icon = Icons.Default.Refresh,
                                onClick = { vm.retryDlsiteCover(project.path) },
                            )
                        }
                    }
                    if (code == null) {
                        FlowCell {
                            MiuixIconTextButton(
                                text = "按标题识别",
                                icon = Icons.Default.Search,
                                onClick = { vm.searchDlsiteByTitle(project.path) },
                            )
                        }
                    }
                    FlowCell {
                        MiuixTextPill(
                            text = rating.label + " 切换",
                            onClick = {
                                val next = when (rating) {
                                    com.kiite.player.core.WorkRating.UNKNOWN -> com.kiite.player.core.WorkRating.ALL
                                    com.kiite.player.core.WorkRating.ALL -> com.kiite.player.core.WorkRating.R18
                                    com.kiite.player.core.WorkRating.R18 -> com.kiite.player.core.WorkRating.UNKNOWN
                                }
                                vm.setRating(project, next)
                            },
                        )
                    }
                    if (code != null || work?.productUrl != null) {
                        Box {
                            MiuixIconButton(modifier = Modifier.size(TouchTarget.min), onClick = { dlsiteMore = true }) {
                                Icon(Icons.Default.MoreVert, "DLsite 更多操作")
                            }
                            DropdownMenu(
                                expanded = dlsiteMore,
                                onDismissRequest = { dlsiteMore = false },
                                tonalElevation = 0.dp,
                                shadowElevation = 0.dp,
                                shape = asmrShape(Radius.md),
                                containerColor = MaterialTheme.colorScheme.surface,
                                border = asmrMenuBorder(),
                            ) {
                                if (code != null) {
                                    DropdownMenuItem(
                                        text = { Text("在线播放") },
                                        onClick = {
                                            dlsiteMore = false
                                            onPlayDlsite(code)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("下载") },
                                        onClick = { onDownload(code); dlsiteMore = false },
                                    )
                                }
                                work?.productUrl?.let { url ->
                                    DropdownMenuItem(
                                        text = { Text("在 DLsite 打开作品页") },
                                        onClick = { uriHandler.openUri(url); dlsiteMore = false },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 收录日期：作品文件夹的最后修改日期（原来在头图副信息行，现在归到卡片里）
        val addedDate = remember(project.path) {
            runCatching {
                java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT)
                    .format(java.util.Date(java.io.File(project.path).lastModified()))
            }.getOrDefault("")
        }
        val resolvedSynopsis = remember(project, workMetaMap, dlsiteMeta) { vm.resolvedSynopsis(project) }
        val infoRows = buildList {
            work?.circle?.takeIf { it.isNotBlank() }?.let { add("社团" to it) }
            work?.tags?.takeIf { it.isNotEmpty() }?.let { add("类别" to it.joinToString(" / ")) }
            code?.let { add("编号" to it) }
            add("分级" to rating.label)
            // 元数据来源可见：手动编辑 > DLsite 抓取 > 文件夹名
            add("名称来源" to (if (wm.title.isNotBlank()) com.kiite.player.core.MetaSource.MANUAL else autoTitle.source).label)
            resolvedSynopsis?.let { add("简介来源" to it.source.label) }
            // DLsite 分项抓取状态：信息 / 封面 / 标签 / 声优分开显示，封面失败可单独重试
            work?.takeIf {
                it.status.info != com.kiite.player.core.DlsitePartState.NOT_FETCHED ||
                    it.status.cover != com.kiite.player.core.DlsitePartState.NOT_FETCHED
            }?.let { w ->
                add("抓取状态" to w.status.summary())
                if (w.status.cover != com.kiite.player.core.DlsitePartState.OK &&
                    !w.status.coverError.isNullOrBlank()
                ) {
                    add("封面错误" to w.status.coverError.take(60))
                }
            }
            if (work?.owned == true) add("购买" to "已购买")
            work?.releaseDate?.takeIf { it.isNotBlank() }?.let { add("发售" to it) }
            if (addedDate.isNotBlank()) add("收录" to addedDate)
        }
        // 还没识别到作品时直接铺开：识别入口不能藏在折叠里，否则永远点不到
        val showInfo = infoExpanded || work == null
        AsmrCard(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { infoExpanded = !infoExpanded }
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiuixText(
                    "作品信息",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (!infoExpanded) {
                    // 折叠时留一句摘要：不用点开也知道是哪个社团 / 有没有识别上
                    MiuixText(
                        work?.circle?.takeIf { it.isNotBlank() } ?: if (work == null) "未识别" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(Spacing.xs))
                Icon(
                    if (infoExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    if (infoExpanded) "收起作品信息" else "展开作品信息",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(IconSize.md),
                )
            }
            AnimatedVisibility(visible = showInfo, enter = asmrEnter(), exit = asmrExit()) {
                Column(Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.md)) {
                    infoRows.forEach { (label, value) -> InfoRow(label, value) }
                    // 自定义标签：作品级、可多个、参与筛选。点标签即可删除，点「＋」编辑
                    Spacer(Modifier.height(Spacing.sm))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        myTags.forEach { t ->
                            SecondaryAction(
                                text = t + "  ×",
                                onClick = { vm.setTags(project, myTags - t) },
                            )
                        }
                        SecondaryAction(
                            text = if (myTags.isEmpty()) "添加标签" else "＋",
                            icon = Icons.Default.Add,
                            onClick = { tagEditor = true },
                        )
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    dlsiteActions()
                }
            }
        }
        } // end item "info"
        item(key = "arch") {
        val unsupported = vm.archivesOfProject(project.path).filter { !it.extractable }
        if (unsupported.isNotEmpty()) {
            Text(
                "含 " + unsupported.size + " 个 rar/7z 等压缩包（应用内暂不支持解压，请用其他工具解压后再扫描）：" +
                    unsupported.joinToString("、") { it.name },
                Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        } // end item "arch"
        item(key = "eps-head") {
        Row(
            Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.gap14, bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(Stroke.medium).height(LibraryDim.sectionTickHeight).background(MaterialTheme.colorScheme.primary))
            Spacer(Modifier.width(Spacing.sm))
            MiuixText(
                "选集　" + eps.size + " 集",
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.weight(1f))
            // ☰ 列表管理：直接复用「编辑作品」弹窗里的选集改名 / 隐藏入口，
            // 不新增任何编辑能力，只是把这个入口挪到选集标题旁。
            IconButton(
                onClick = { editOpen = true },
                modifier = Modifier.size(TouchTarget.min),
            ) {
                Icon(
                    Icons.Default.Menu,
                    "管理选集",
                    Modifier.size(IconSize.md),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // ▽ 筛选：只切「要不要看到已隐藏的集」。隐藏与否仍由编辑弹窗决定，
            // 这里只是本页显示开关，不写存储。
            IconButton(
                onClick = { showHiddenEps = !showHiddenEps },
                modifier = Modifier.size(TouchTarget.min),
            ) {
                Icon(
                    Icons.Default.FilterList,
                    if (showHiddenEps) "不显示已隐藏的集" else "显示已隐藏的集",
                    Modifier.size(IconSize.md),
                    tint = if (showHiddenEps) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            MiuixIconTextButton(
                text = "播放全部",
                icon = Icons.Default.PlayArrow,
                enabled = eps.isNotEmpty(),
                onClick = { eps.firstOrNull()?.let { vm.playTrack(it, eps) } },
            )
        }
        } // end item "eps-head"
        // 选集列表：章节分组 + 每集一行（原「选集」二级页内容，现已并入同一滚动流）
        for ((chapter, tracks) in chapters) {
            val shown = if (showHiddenEps) tracks else tracks.filter { it.path !in wm.hidden }
            if (shown.isEmpty()) continue
            item(key = "h:" + chapter.path) {
                ChapterHeader(
                    name = chapter.name,
                    count = shown.size,
                    onPlayAll = { vm.playChapter(project, chapter.path) },
                )
            }
            itemsIndexed(shown, key = { _, t -> "t:" + t.path }) { index, track ->
                TrackRow(
                    track = track,
                    index = index,
                    active = track.path == currentPath,
                    onPlay = { vm.playTrack(track, if (showHiddenEps) allTracks else eps) },
                    onPickScript = onPickScript,
                    onAddToQueue = { vm.queueAdd(track) },
                    title = vm.episodeTitle(project, track),
                    hiddenBadge = showHiddenEps && track.path in wm.hidden,
                    emphasizeActive = true,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        } // end LazyColumn
        } // end else (newDetail)
        }
        // 一键回到顶部（抬高到悬浮玻璃底栏之上）
        AnimatedVisibility(
            visible = detailScrolled,
            enter = popIn(),
            exit = popOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = Spacing.lg, bottom = LocalBottomBarInset.current + Spacing.barClearance),
        ) {
            androidx.compose.material3.FilledTonalIconButton(
                onClick = { detailScope.launch { detailListState.animateScrollToItem(0) } },
            ) {
                Icon(Icons.Default.KeyboardArrowUp, "回到顶部")
            }
        }
        // 下拉 / 点击后的全屏封面：页面内覆盖层，跟手指连续联动。
        // 这里刻意**不用 Dialog** —— Dialog 是独立窗口，进度没法跟着手势走，只能硬切。
        if (newDetail && revealProject != null && revealCoverPath != null && (coverPull > 0f || coverOpen)) {
            // 返回键先收封面，而不是直接退回曲库（后注册的 BackHandler 优先命中）
            androidx.activity.compose.BackHandler { settleCover(0f) }
            CoverReveal(
                coverPath = revealCoverPath,
                progress = coverPull,
                heroHeightPx = heroHeightPx,
                maxPullPx = revealMaxPullPx,
                // 覆盖层里往下拖 = 收起：进度直接跟手，松手再按阈值决定回弹还是关掉
                onDrag = { delta -> coverPull = (coverPull + delta).coerceIn(0f, 1f) },
                onRelease = {
                    val keep = coverPull >= DetailRevealDim.closeThreshold
                    settleCover(if (keep) 1f else 0f)
                },
                onClose = { settleCover(0f) },
                onSave = {
                    vm.saveImageToGallery(
                        revealCoverPath,
                        ProjectTexts.coverFileName(revealProject, vm.dlsiteOf(revealProject.path)),
                    )
                },
            )
        }
    }
}
/**
 * 首屏错峰入场：让刚铺开的一屏有层次（一行比上一行晚 22ms 落位）。
 *
 * 只作用于前 [LibraryDim.staggerCount] 项 —— 再往后的行不参与，滚起来时不会满屏都在飘。
 * generation 一变（筛选 / 搜索 / 排序换了内容）就重来一次。
 */
@Composable
private fun LibraryItemAppear(
    index: Int,
    generation: Any,
    content: @Composable () -> Unit,
) {
    val animate = index < LibraryDim.staggerCount
    var shown by remember(generation, index) { mutableStateOf(!animate) }
    LaunchedEffect(generation, index) {
        if (!animate) return@LaunchedEffect
        delay(index.toLong() * LibraryDim.staggerStepMs)
        shown = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = Motion.enter(Motion.MEDIUM),
        label = "libraryItemAlpha",
    )
    val risePx = with(LocalDensity.current) { LibraryDim.staggerRise.toPx() }
    val rise by animateFloatAsState(
        targetValue = if (shown) 0f else risePx,
        animationSpec = Motion.enter(Motion.MEDIUM),
        label = "libraryItemRise",
    )
    Box(
        Modifier.graphicsLayer {
            this.alpha = alpha
            translationY = rise
        },
    ) {
        content()
    }
}

/**
 * Miuix 的 tonal 胶囊按钮：外观借 Miuix，字号与配色按 UI-SPEC 走。
 *
 * 不用 Miuix 自带的 TextButton —— 它内部用 Miuix 自己的 button 字阶（17sp 左右），
 * 和页面里 MaterialTheme 的 labelLarge（14sp）摆在同一行会明显一大一小。
 */
@Composable
private fun MiuixTextPill(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    MiuixButton(
        onClick = onClick,
        enabled = enabled,
        colors = MiuixButtonDefaults.buttonColors(),
        insideMargin = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs),
    ) {
        MiuixText(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * 「图标 + 文字」的 Miuix 胶囊按钮：尺寸与字阶同样按项目规范。
 */
@Composable
private fun MiuixIconTextButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    MiuixButton(
        onClick = onClick,
        enabled = enabled,
        colors = MiuixButtonDefaults.buttonColors(),
        insideMargin = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs),
    ) {
        Icon(
            icon,
            null,
            Modifier.size(IconSize.sm),
            tint = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(Spacing.xs))
        MiuixText(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 列表模式的作品行。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectListRow(
    vm: MainViewModel,
    project: ProjectEntry,
    cover: String?,
    batch: Boolean,
    checked: Boolean,
    favorite: Boolean,
    meta: String,
    originBadges: List<String> = emptyList(),
    onToggle: () -> Unit,
    onLongPress: () -> Unit = {},
) {
    // 「点哪儿从哪儿放大」：只记卡片坐标，点击时才取中心点（见 theme/ZoomOrigin.kt）
    val zoom = LocalZoomOrigin.current
    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
            .let { if (zoom != null) it.reportZoomOrigin(zoom) else it }
            .then(asmrBorder(asmrShape(Radius.md))),
        color = asmrRowColor(),
        cornerRadius = Radius.md,
        insideMargin = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        // HyperOS 的「按下去会陷一下」：Miuix 自带的按压反馈，和设置页同一套手感
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = {
            zoom?.capture()
            onToggle()
        },
        onLongPress = onLongPress,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(LibraryDim.box48)
                    .clip(asmrShape(Radius.xs))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (cover != null) {
                    AsyncImage(
                        model = File(cover),
                        contentDescription = "专辑封面",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Default.LibraryMusic, null, Modifier.size(IconSize.md))
                }
            }
            Spacer(Modifier.width(Spacing.gap14))
            Column(Modifier.weight(1f)) {
                MiuixText(
                    projectTitle(vm, project),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                projectCode(project)?.let { code ->
                    MiuixText(
                        code,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MiuixText(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // 云端来源（DLsite 已购 / asmr.one 收藏）与「已匹配台本」都用同款淡蓝胶囊，一眼可辨
                val badges = buildList {
                    addAll(originBadges)
                    if (project.scriptCount > 0) add("已匹配台本")
                }
                ProjectBadges(badges)
            }
            if (favorite) {
                Spacer(Modifier.width(Spacing.sm))
                Icon(
                    Icons.Default.Star,
                    "已收藏（置顶）",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(IconSize.sm),
                )
            }
            if (batch) {
                Spacer(Modifier.width(Spacing.sm))
                Checkbox(checked = checked, onCheckedChange = null)
            }
        }
    }
}

/** 中 / 大图标模式的作品卡（封面在上，标题与摘要在下）。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectCard(
    vm: MainViewModel,
    project: ProjectEntry,
    cover: String?,
    batch: Boolean,
    checked: Boolean,
    favorite: Boolean,
    meta: String,
    originBadges: List<String> = emptyList(),
    large: Boolean,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
    onLongPress: () -> Unit = {},
) {
    val coverHeight = if (large) LibraryDim.box280 else LibraryDim.box150
    val zoom = LocalZoomOrigin.current
    MiuixCard(
        modifier = modifier
            .let { if (zoom != null) it.reportZoomOrigin(zoom) else it }
            .then(asmrBorder(asmrShape(Radius.sm))),
        color = asmrRowColor(),
        cornerRadius = Radius.sm,
        insideMargin = PaddingValues(Spacing.itemGap),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = {
            // 先定格卡片位置，再切页：转场原点要在 targetState 变化之前就位
            zoom?.capture()
            onToggle()
        },
        onLongPress = onLongPress,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(coverHeight)
                .clip(asmrShape(Radius.xs))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) {
                AsyncImage(
                    model = File(cover),
                    contentDescription = "专辑封面",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Default.LibraryMusic, null, Modifier.size(if (large) LibraryDim.icon40 else LibraryDim.icon28))
            }
            if (batch) {
                Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.align(Alignment.TopEnd))
            }
            if (favorite) {
                Icon(
                    Icons.Default.Star,
                    "已收藏（置顶）",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopStart).padding(Spacing.xs).size(IconSize.md),
                )
            }
        }
        Spacer(Modifier.height(Spacing.itemGap))
        MiuixText(
            projectTitle(vm, project),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        projectCode(project)?.let { code ->
            MiuixText(
                code,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        MiuixText(
            meta,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val badges = buildList {
            addAll(originBadges)
            if (project.scriptCount > 0) add("已匹配台本")
        }
        ProjectBadges(badges)
    }
}

@Composable
private fun ProjectBadges(labels: List<String>) {
    if (labels.isEmpty()) return
    Spacer(Modifier.height(Spacing.xxs))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        labels.forEach { label ->
            Text(
                label,
                Modifier
                    .clip(asmrShape(Radius.xl))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = AccentFill.tile))
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** 选集列表：章节分组 + 每集一行（旧版内嵌 / 新版二级页面共用）。 */
@Composable
private fun EpisodeList(
    vm: MainViewModel,
    project: ProjectEntry,
    currentPath: String?,
    onPickScript: (TrackEntry) -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val workMetaMap by vm.workMeta.collectAsStateWithLifecycle()
    val wm = remember(project, workMetaMap) { vm.workMetaOf(project) }
    val allTracks = remember(project) { vm.tracksOfProject(project.path) }
    val eps = remember(project, workMetaMap, allTracks) { vm.visibleEpisodes(project, allTracks) }
    val chapters = vm.chaptersOf(project)
    LazyColumn(
        modifier,
        state = listState,
        contentPadding = PaddingValues(bottom = LocalBottomBarInset.current),
    ) {
        for ((chapter, tracks) in chapters) {
            val shown = tracks.filter { it.path !in wm.hidden }
            if (shown.isEmpty()) continue
            item(key = "h:" + chapter.path) {
                ChapterHeader(
                    name = chapter.name,
                    count = shown.size,
                    onPlayAll = { vm.playChapter(project, chapter.path) },
                )
            }
            itemsIndexed(shown, key = { _, t -> "t:" + t.path }) { index, track ->
                TrackRow(
                    track = track,
                    index = index,
                    active = track.path == currentPath,
                    onPlay = { vm.playTrack(track, eps) },
                    onPickScript = onPickScript,
                    onAddToQueue = { vm.queueAdd(track) },
                    title = vm.episodeTitle(project, track),
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

/** 详情页的编辑弹窗：作品名 / 收藏 / 简介 + 逐集改名 / 隐藏。 */
@Composable
private fun WorkEditDialog(
    project: ProjectEntry,
    tracks: List<TrackEntry>,
    meta: com.kiite.player.data.WorkMeta,
    /** 自动标题（DLsite 标题或文件夹名），用于说明被手动值覆盖了什么。 */
    autoTitle: com.kiite.player.core.MetaField<String>,
    /** 自动简介（DLsite 简介）；没有则为 null。 */
    autoSynopsis: com.kiite.player.core.MetaField<String>?,
    knownSeries: List<String>,
    onSave: (String, Boolean, String, Map<String, String>, Set<String>, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(project.path) { mutableStateOf(meta.title) }
    var favorite by remember(project.path) { mutableStateOf(meta.favorite) }
    var synopsis by remember(project.path) { mutableStateOf(meta.synopsis) }
    var series by remember(project.path) { mutableStateOf(meta.series) }
    val names = remember(project.path) {
        mutableStateMapOf<String, String>().apply { meta.epNames.forEach { (k, v) -> put(k, v) } }
    }
    val hidden = remember(project.path) {
        mutableStateListOf<String>().apply { addAll(meta.hidden) }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = asmrShape(Radius.xl),
        title = { Text("编辑作品") },
        text = {
            Column(
                Modifier
                    .heightIn(max = Containers.scrollMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text("作品名称（留空恢复文件夹原名）", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(Spacing.xs))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(project.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
                Spacer(Modifier.height(Spacing.xs))
                // 来源可见：手动值覆盖了哪个自动来源；清空即可回到自动来源（保存后生效）
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (title.isNotBlank()) {
                            "当前生效：手动编辑（覆盖「" + autoTitle.source.label + " · " +
                                autoTitle.value.take(24) + "」）"
                        } else {
                            "当前生效：" + autoTitle.source.label + " · " + autoTitle.value.take(28)
                        },
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (title.isNotBlank()) {
                        TextAction(text = "恢复自动", onClick = { title = "" })
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clickable { favorite = !favorite }.padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Star,
                        null,
                        tint = if (favorite) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(IconSize.md),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text("收藏（在曲库置顶）", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Switch(checked = favorite, onCheckedChange = { favorite = it })
                }
                Spacer(Modifier.height(Spacing.sm))
                Text("简介", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(Spacing.xs))
                OutlinedTextField(
                    value = synopsis,
                    onValueChange = { synopsis = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    placeholder = { Text("写点简介；留空则不显示") },
                )
                Spacer(Modifier.height(Spacing.xs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            synopsis.isNotBlank() && autoSynopsis != null ->
                                "当前生效：手动编辑（覆盖 DLsite 简介 " + autoSynopsis.value.length + " 字）"
                            synopsis.isNotBlank() -> "当前生效：手动编辑（无自动简介可回退）"
                            autoSynopsis != null -> "当前生效：DLsite 简介（" + autoSynopsis.value.length + " 字）"
                            else -> "暂无自动简介，可手写；留空不显示"
                        },
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (synopsis.isNotBlank()) {
                        TextAction(text = "恢复自动", onClick = { synopsis = "" })
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
                Text("系列（组曲名，留空不归类）", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(Spacing.xs))
                OutlinedTextField(
                    value = series,
                    onValueChange = { series = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("如：深夜病栋系列") },
                )
                if (knownSeries.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.itemGap))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.itemGap)) {
                        knownSeries.take(8).forEach { s ->
                            AsmrFilterChip(
                                selected = series == s,
                                onClick = { series = if (series == s) "" else s },
                                label = { Text(s, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.md))
                Text("选集（改名 / 隐藏）", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(Spacing.xs))
                tracks.forEach { t ->
                    val isHidden = t.path in hidden
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (isHidden) "已隐藏" else "显示",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isHidden) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier
                                .clickable {
                                    if (isHidden) hidden.remove(t.path) else hidden.add(t.path)
                                }
                                .padding(vertical = Spacing.sm, horizontal = Spacing.xxs),
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        OutlinedTextField(
                            value = names[t.path].orEmpty(),
                            onValueChange = { names[t.path] = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text(t.baseName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                    Spacer(Modifier.height(Spacing.itemGap))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, favorite, synopsis, names.toMap(), hidden.toSet(), series) }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

/** 收起阈值：滚过这里才收 */
private const val COLLAPSE_AT = 240

/** 展开阈值：回到这里以内才展开（和上面留出迟滞，避免抖动） */
private const val EXPAND_AT = 48

/**
 * 「上滑收起顶部」状态机。
 *
 * 如果直接用 firstVisibleItemScrollOffset > N 判断，**列表刚好够滚动**时会来回弹：
 * 收起 → 视口变高 → 可滚动距离变小 → 偏移被夹回 0 → 展开 → 又能滚 → 再收起……
 * 这里加两道保险：
 * 1. **迟滞**：滚过 COLLAPSE_AT 才收起，只有回到 EXPAND_AT 以内才展开；
 * 2. **不可滚动时永不收起**（列表短到没有滚动余量就没有「上滑」可言）。
 */
@Composable
private fun rememberTopCollapsed(state: LazyListState): Boolean {
    var collapsed by remember(state) { mutableStateOf(false) }
    LaunchedEffect(state) {
        // 注意：snapshotFlow 每滚一像素都会重算，所以这里直接返回「布尔结果」并
        // distinctUntilChanged —— 只有真正跨过阈值才写状态，避免滚动中反复触发重组。
        var current = false
        snapshotFlow {
            val index = state.firstVisibleItemIndex
            val offset = state.firstVisibleItemScrollOffset
            val scrollable = state.canScrollForward || state.canScrollBackward
            current = when {
                !scrollable -> false
                current -> !(index == 0 && offset < EXPAND_AT)
                else -> index > 1 || offset > COLLAPSE_AT
            }
            current
        }.distinctUntilChanged().collect { collapsed = it }
    }
    return collapsed
}

/**
 * 作品显示名：自定义名称 > DLsite 作品标题 > 文件夹名。
 * RJ 编号不再拼进标题，单独走 [projectCode] 以小字浅色显示在标题下方。
 */
private fun projectTitle(vm: MainViewModel, p: ProjectEntry?): String = p?.let {
    vm.workTitleOf(it) ?: it.name
} ?: ""

/** 作品的 RJ 编号（用于标题下方的小字副行；没有编号返回 null）。 */
private fun projectCode(p: ProjectEntry?): String? = p?.code

/** 下拉式筛选项（社团 / 标签 / 声优）。 */
@Composable
private fun FilterMenu(label: String, options: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    if (options.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        AsmrFilterChip(
            selected = selected != null,
            onClick = { open = true },
            label = { Text(selected ?: label) },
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
            DropdownMenuItem(text = { Text("全部") }, onClick = { onSelect(null); open = false })
            options.forEach { o ->
                DropdownMenuItem(text = { Text(o) }, onClick = { onSelect(o); open = false })
            }
        }
    }
}

@Composable
private fun ChapterHeader(name: String, count: Int, onPlayAll: (() -> Unit)? = null) {
    // 排版交给 SectionHeader：两套皮肤的差异在组件内部消化，
    // 这里只表达「章节名 + 数量 + 整章播放」。
    val trailing: (@Composable () -> Unit)? = onPlayAll?.let { play ->
        {
            IconButton(onClick = play, modifier = Modifier.size(TouchTarget.min)) {
                Icon(Icons.Default.PlayArrow, "整章播放", Modifier.size(IconSize.sm))
            }
        }
    }
    SectionHeader(title = name, count = count, trailing = trailing)
}

@Composable
private fun TrackRow(
    track: TrackEntry,
    index: Int,
    active: Boolean,
    onPlay: () -> Unit,
    onPickScript: (TrackEntry) -> Unit,
    onAddToQueue: () -> Unit,
    /** 详情页的「集名」：自定义名优先，默认曲目名。 */
    title: String = track.baseName,
    /** 这一集被隐藏了（只有详情页打开「显示已隐藏」时才会走到）。 */
    hiddenBadge: Boolean = false,
    /**
     * 播放中的序号块改主色实心。新版详情页传 true；旧版布局保持原样，
     * 免得两套布局在同一份数据上长得不一样，回退对比时看不出差别。
     */
    emphasizeActive: Boolean = false,
    /** 列表里的位置动画由调用处传 `Modifier.animateItem()`（只能在 LazyItemScope 里构造）。 */
    modifier: Modifier = Modifier,
) {
    // 长按 = 操作菜单（手势语义表：单击播放、长按菜单、尾部按钮是快捷入口）
    var menuOpen by remember { mutableStateOf(false) }
    val strongActive = active && emphasizeActive
    TrackListItem(
        title = title,
        subtitle = ProjectTexts.scriptSummary(track),
        active = active,
        leadingIcon = {
            Box(
                Modifier
                    .size(LibraryDim.box38)
                    .clip(asmrShape(Radius.sm))
                    .background(
                        when {
                            strongActive -> MaterialTheme.colorScheme.primary
                            active -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    (index + 1).toString().padStart(2, '0'),
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        strongActive -> MaterialTheme.colorScheme.onPrimary
                        active -> MaterialTheme.colorScheme.onSecondaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        },
        onClick = onPlay,
        onLongClick = { menuOpen = true },
        trailing = {
            if (hiddenBadge) {
                Text(
                    "已隐藏",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = Spacing.xs),
                )
            }
            IconButton(onClick = onAddToQueue) {
                Icon(
                    Icons.AutoMirrored.Filled.PlaylistAdd,
                    "加入播放列表",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { onPickScript(track) }) {
                Icon(
                    Icons.Default.Description,
                    "选择台本",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        modifier = modifier.padding(horizontal = Spacing.md, vertical = Spacing.xxs),
    )
    if (menuOpen) {
        AppBottomSheet(onDismissRequest = { menuOpen = false }, title = title) {
            SheetAction("播放", Icons.Default.PlayArrow) {
                menuOpen = false
                onPlay()
            }
            SheetAction("加入播放列表", Icons.AutoMirrored.Filled.PlaylistAdd) {
                menuOpen = false
                onAddToQueue()
            }
            SheetAction("选择台本", Icons.Default.Description) {
                menuOpen = false
                onPickScript(track)
            }
        }
    }
}

/**
 * 封面宽高比（宽 ÷ 高）；读不出来返回 null，调用方回落到固定档。
 *
 * 只让 `BitmapFactory` 解析文件头（`inJustDecodeBounds`），不整张解码 —— 头图是列表第一项，
 * 随滚动反复进出组合，真解一遍整图是白费。放在 `remember` 里同步算，是为了不要
 * 「先按兜底高度画、下一帧再跳成真实比例」那一下。
 */
private fun coverAspectOf(path: String?): Float? {
    if (path == null) return null
    return runCatching {
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(path, opts)
        if (opts.outWidth > 0 && opts.outHeight > 0) {
            opts.outWidth.toFloat() / opts.outHeight.toFloat()
        } else {
            null
        }
    }.getOrNull()
}

/**
 * 自动换行区里的一格：统一到 [ControlSize.action] 的行高并居中。
 *
 * `FlowRow` 默认顶端对齐。里面同时有 28dp 的小胶囊、35dp 的 Miuix 按钮和 48dp 的图标钮时，
 * 上沿齐、下沿参差，看着像一堆没对齐的零件；包一层之后三档高度落在同一条中线上，
 * 顺带把胶囊的点击高度也撑到 48dp。
 */
@Composable
private fun FlowCell(content: @Composable () -> Unit) {
    Box(Modifier.heightIn(min = ControlSize.action), contentAlignment = Alignment.Center) {
        content()
    }
}

/**
 * 「下拉看头图」的私有尺寸与阈值。
 *
 * 只属于详情页这一处交互，不进全局令牌：它描述的是「拖多远算一次下拉」，
 * 不是可复用的间距/圆角。
 */
private object DetailRevealDim {
    /** 拖到这个位移（dp）时封面正好铺满：再往下拖也不再放大，避免「拖过头」。 */
    val maxPull = 160.dp

    /** 松手时超过这个进度就吸合到全屏，否则弹回列表。0.55 ≈ 88dp。 */
    const val threshold = 0.55f

    /** 起始缩放：封面从列表里的尺寸往上长，0.78 足够看出「同一张图在长大」。 */
    const val minScale = 0.78f

    /** 松手后进度低于这一档就判定为「收起」，否则回全屏。 */
    const val closeThreshold = 0.72f
}

/**
 * 详情页头图的下拉查看（无 Dialog 版）。
 *
 * 为什么不用 `ImageViewer` 的 Dialog：Dialog 是独立窗口，**没法跟手指连续联动**，
 * 只能是「点一下 → 硬切一个黑底全屏」。这里改成页面内的覆盖层，进度由手指直接驱动，
 * 松手才吸合，因此「下拉 → 全屏」是一条连续的动画，而不是两次跳变。
 *
 * 视觉上三件事同时发生：黑底渐显、封面从列表头图的位置和大小长到全屏、
 * 列表里的标题/胶囊/按钮随 [progress] 淡出 —— 全程无遮挡。
 */
@Composable
private fun CoverReveal(
    coverPath: String,
    progress: Float,
    heroHeightPx: Float,
    maxPullPx: Float,
    onDrag: (Float) -> Unit,
    onRelease: () -> Unit,
    onClose: () -> Unit,
    onSave: (() -> Unit)?,
) {
    val p = progress.coerceIn(0f, 1f)
    val density = LocalDensity.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val hostView = androidx.compose.ui.platform.LocalView.current
    // 全屏态把系统栏藏起来（与 ImageViewer 同一套做法）；退出时还原。
    androidx.compose.runtime.DisposableEffect(p >= 0.995f) {
        val window = (ctx as? android.app.Activity)?.window
        val bars = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, hostView) }
        if (p >= 0.995f) bars?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenHeightPx = with(density) { maxHeight.toPx() }
        // 起始位置：封面在列表里的中心（列表在顶部时，头图从 y=0 开始）。
        // 全程横向都居中，所以只需要纵向位移。
        val startOffsetY = heroHeightPx / 2f - screenHeightPx / 2f
        Box(
            Modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = p))
                // 点一下空白处也能关（看图器的通行习惯），同时也挡住点击落到下面的列表上
                .pointerInput(Unit) { detectTapGestures { onClose() } }
                .pointerInput(maxPullPx) {
                    detectVerticalDragGestures(
                        onDragEnd = onRelease,
                        onDragCancel = onRelease,
                        onVerticalDrag = { _, dy -> onDrag(-dy / maxPullPx) },
                    )
                },
        ) {
            AsyncImage(
                model = File(coverPath),
                contentDescription = "作品封面，下滑收起",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val scale = DetailRevealDim.minScale + (1f - DetailRevealDim.minScale) * p
                        scaleX = scale
                        scaleY = scale
                        translationY = startOffsetY * (1f - p)
                        alpha = p
                    },
            )
            // 按钮只在「真的铺满了」之后才出现：半路（正在拖动或吸合动画中）点它没有意义，
            // 反而会误触关闭/保存。
            if (p >= 0.995f) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = Spacing.xl, end = Spacing.md),
                ) {
                    Icon(
                        Icons.Default.Close,
                        "关闭",
                        tint = androidx.compose.ui.graphics.Color.White,
                    )
                }
                if (onSave != null) {
                    TextAction(
                        text = "保存到相册",
                        color = androidx.compose.ui.graphics.Color.White,
                        onClick = onSave,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = Spacing.xxl),
                    )
                }
            }
        }
    }
}

/**
 * 详情页头图上的元信息胶囊：图标 + 数值。
 *
 * 只在这一页用（曲库列表不要用它），底色走 `surfaceVariant`、描边走 `asmrBorder`，
 * 深浅皮肤与「版式」皮肤各自适配，不写死任何颜色。
 */
@Composable
internal fun MetaPill(icon: ImageVector, value: String) {
    val shape = asmrShape(Radius.pill)
    Row(
        Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(asmrBorder(shape))
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            null,
            Modifier.size(IconSize.xs),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(
            value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/**
 * 浮在封面上的圆形图标钮（返回 / 更多 / 收藏）。
 *
 * 尺寸取 [ControlSize.action]（48dp，等于触控下限）；半透明底是为了压在封面图上也能看清，
 * 底色仍来自 colorScheme，不写死白或黑。
 */
@Composable
internal fun DetailRoundButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    val shape = asmrShape(Radius.pill)
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(ControlSize.action)
            .clip(shape)
            .background(if (selected) scheme.primary else scheme.surface.copy(alpha = 0.78f))
            .then(asmrBorder(shape))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription,
            Modifier.size(IconSize.lg),
            tint = if (selected) scheme.onPrimary else scheme.onSurface,
        )
    }
}

/** 作品信息卡里的一行键值（社团 / 类别 / 编号 / 分级 / 发售 / 收录）。 */
@Composable
internal fun InfoRow(label: String, value: String) {
    // 空值不占一行：识别不到的字段直接不画，而不是留一条只有标签的空行
    if (value.isNotBlank()) {
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xxs)) {
            Text(
                label,
                Modifier.width(LibraryDim.infoLabelWidth),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                value,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}


