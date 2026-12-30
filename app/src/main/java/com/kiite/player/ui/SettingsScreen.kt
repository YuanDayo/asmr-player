@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kiite.player.ui

import com.kiite.player.ui.components.CompactSearchField

import androidx.compose.animation.togetherWith
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import com.kiite.player.core.DownloadTaskKind
import com.kiite.player.core.SettingsAnchors
import com.kiite.player.core.SettingsSearchEntry
import com.kiite.player.core.SettingsSearchGroup
import com.kiite.player.core.SettingsSearchIndex
import com.kiite.player.core.SettingsSearchPage
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.AppInfo
import com.kiite.player.data.dlsiteCookieCount
import com.kiite.player.data.AppSettings
import com.kiite.player.ui.components.AsmrSlider
import com.kiite.player.ui.components.AudioFxControls
import com.kiite.player.ui.components.AsmrSwitch
import com.kiite.player.ui.components.EmptyState
import com.kiite.player.ui.components.KiitePageScaffold
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SecondaryAction
import com.kiite.player.ui.components.SubPageScaffold
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.components.TintedIconTile
import com.kiite.player.ui.components.ThemeGlyph
import com.kiite.player.ui.theme.AccentColor
import com.kiite.player.ui.theme.AsmrMiuixTheme
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.BackgroundPreset
import com.kiite.player.ui.theme.ControlSize
import com.kiite.player.ui.theme.GlassTier
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.LocalBottomBarInset
import com.kiite.player.ui.theme.LocalTopBarMetrics
import com.kiite.player.ui.theme.LocalTabReselect
import com.kiite.player.ui.theme.Motion
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.SkinStyle
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Stroke
import com.kiite.player.ui.theme.ThemeMode
import com.kiite.player.ui.theme.TouchTarget
import com.kiite.player.util.Permissions
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixDivider
import top.yukonga.miuix.kmp.basic.Slider as MiuixSlider
import top.yukonga.miuix.kmp.basic.SmallTitle as MiuixSmallTitle
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDarkColors
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLightColors
import java.io.File

/**
 * SettingsScreen 独有的控件尺寸。
 *
 * 这些不进全局令牌：它们是本页特有的控件大小（图标按钮、进度条、封面档位），
 * 同值不同义，硬塞进 Spacing / IconSize 会让令牌表变成一张数字表。
 * 集中在这里的目的是可搜、可一处改；真正的归一化（图标按钮统一到 48dp
 * 触控目标）留给单独一批，因为会改变布局。
 */
internal object SettingsDim {
    val box42 = 42.dp
    val height104 = 104.dp

    /** 关于页的看板娘头像：白底方图裁成圆角图标块，不再通铺整张卡。 */
    val brandIcon = 88.dp

    /** 个人资料页头像预览与占位图标。 */
    val avatarPreview = 96.dp
    val avatarGlyph = 48.dp

    /** Miuix 卡片默认内边距要清零，行才能通铺到卡片边缘。 */
    val none = 0.dp

    /** 下载任务那根细进度条的高度。 */
    val thinBar = 4.dp

    /** 下载管理吸底主按钮给滚动区多留出的高度：按钮 48 + 上下呼吸。 */
    val downloadBarClearance = 72.dp

    /** 分区标题左侧竖条高度：和 `labelLarge` 的行高对齐，短了像噪点、长了像分隔线。 */
    val sectionBar = 13.dp

    /** 分区标题的字距：中文小标题拉开一点才不像正文。 */
    val sectionTracking = 0.6.sp
}

/** 捐赠页专用的尺寸：二维码图最高占多少、保持可扫但不至于在平板上铺满整屏。 */
internal object DonateDim {
    val qrMaxHeight = 380.dp
}


/** 设置一级菜单：设置主页只列这几项，具体设置全部收进二级分组页。 */
internal enum class SettingsGroup(val label: String, val icon: ImageVector, val summary: String) {
    GENERAL("通用", Icons.Default.Tune, "外观与皮肤 · 曲库与扫描 · 台本与音频"),
    TOOLS("工具", Icons.Default.CheckCircle, "台本匹配报告 · 作品体检"),
    DATA("数据", Icons.Default.Save, "下载管理 · 备份与恢复 · 一键换机 · 书签与历史"),
    PLAYBACK("播放", Icons.Default.PlayCircle, "播放与列表 · 系统兼容与权限"),
    LEGAL("关于与法律", Icons.Default.Gavel, "使用须知 · 免责声明"),
    OTHER("其他", Icons.Default.Info, "清理缓存 · 调试日志 · 捐赠支持 · 关于"),
}

/** 设置里的子页面。 */
internal enum class SettingsPage(val label: String, val icon: ImageVector) {
    PROFILE("个人资料", Icons.Default.Person),
    APPEARANCE("外观与皮肤", Icons.Default.Palette),
    LIBRARY("曲库与扫描", Icons.Default.Folder),
    SCRIPT("台本与音频", Icons.Default.Description),
    AI("字幕与 AI", Icons.Default.Language),
    PLAYBACK("播放与列表", Icons.Default.PlayCircle),
    DOWNLOADS("下载管理", Icons.Default.Download),
    COMPAT("系统兼容与权限", Icons.Default.Security),
    BACKUP("备份与恢复", Icons.Default.Save),
    TRANSFER("一键换机", Icons.Default.SwapHoriz),
    DEBUG("调试日志", Icons.Default.BugReport),
    ABOUT("关于", Icons.Default.Info),
    DONATE("捐赠支持", Icons.Default.Favorite),

    // 法律条目也是「设置子页」：复用同一套标题 + 返回 + 滚动正文的脚手架，
    // 而不是再造一个整屏页面（那样返回键与进出场要另写一遍）。
    TERMS("使用须知", Icons.Default.Gavel),
    DISCLAIMER("免责声明", Icons.Default.Policy),
}

/** 设置页导航：主页 → 一级分组页 → 具体子页。 */
internal sealed interface SettingsRoute {
    data object Home : SettingsRoute
    data class Group(val group: SettingsGroup) : SettingsRoute
    data class Page(val page: SettingsPage) : SettingsRoute
}

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    /**
     * 上报「这一页现在盖着整屏内容」（DLsite 登录 WebView）。
     *
     * 没有它，登录页就是 tab 里的普通内容：悬浮磨砂顶栏照旧画在它上面，
     * 「完成」正好落在那条栏 + 状态栏的位置 —— 看得见字、点不到按钮。
     * 由 AppRoot 收进 libraryOverlay 一起管顶栏/底栏/切页手势。
     */
    onOverlayChange: (Boolean) -> Unit = {},
    /**
     * 从首页头像 / 昵称直接进「个人资料」。
     *
     * 用「请求 + 已处理回调」而不是把当前子页提到外层：子页状态仍由设置页自己持有，
     * 重复点标签回到设置主页的行为不受影响。
     */
    requestProfile: Boolean = false,
    onProfileHandled: () -> Unit = {},
    /** 首页「已购作品」空态点「去登录 DLsite」：直接拉起登录页，不落在设置主页。 */
    requestLogin: Boolean = false,
    onLoginHandled: () -> Unit = {},
    /** 云端页「下载管理」：直接落到下载管理子页。 */
    requestDownloads: Boolean = false,
    onDownloadsHandled: () -> Unit = {},
    /** 播放页台本框「字幕与 AI 设置」：直接落到「字幕与 AI」子页。 */
    requestAi: Boolean = false,
    onAiHandled: () -> Unit = {},
    /** 侧边栏全局搜索点设置项：直接跳到对应分组/子页并高亮。 */
    requestSearchEntry: SettingsSearchEntry? = null,
    onSearchEntryHandled: () -> Unit = {},
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var route by remember { mutableStateOf<SettingsRoute>(SettingsRoute.Home) }
    // 记录子页是从哪个一级分组点进来的：子页返回时回到那个分组页，而不是直接回主页
    var lastGroup by remember { mutableStateOf<SettingsGroup?>(null) }
    var showLogin by remember { mutableStateOf(false) }
    // 设置搜索跳转后的目标行高亮：token 每次跳转递增，短暂高亮后自动清空。
    var searchFocusAnchor by remember { mutableStateOf<String?>(null) }
    var searchFocusToken by remember { mutableIntStateOf(0) }
    val openSearchEntry: (SettingsSearchEntry) -> Unit = { entry ->
        val page = entry.page?.let { p ->
            when (p) {
                SettingsSearchPage.PROFILE -> SettingsPage.PROFILE
                SettingsSearchPage.APPEARANCE -> SettingsPage.APPEARANCE
                SettingsSearchPage.LIBRARY -> SettingsPage.LIBRARY
                SettingsSearchPage.SCRIPT -> SettingsPage.SCRIPT
                SettingsSearchPage.AI -> SettingsPage.AI
                SettingsSearchPage.PLAYBACK -> SettingsPage.PLAYBACK
                SettingsSearchPage.DOWNLOADS -> SettingsPage.DOWNLOADS
                SettingsSearchPage.COMPAT -> SettingsPage.COMPAT
                SettingsSearchPage.BACKUP -> SettingsPage.BACKUP
                SettingsSearchPage.TRANSFER -> SettingsPage.TRANSFER
                SettingsSearchPage.DEBUG -> SettingsPage.DEBUG
                SettingsSearchPage.ABOUT -> SettingsPage.ABOUT
                SettingsSearchPage.DONATE -> SettingsPage.DONATE
                SettingsSearchPage.TERMS -> SettingsPage.TERMS
                SettingsSearchPage.DISCLAIMER -> SettingsPage.DISCLAIMER
            }
        }
        val group = when (entry.group) {
            SettingsSearchGroup.HOME -> SettingsGroup.GENERAL
            SettingsSearchGroup.GENERAL -> SettingsGroup.GENERAL
            SettingsSearchGroup.TOOLS -> SettingsGroup.TOOLS
            SettingsSearchGroup.DATA -> SettingsGroup.DATA
            SettingsSearchGroup.PLAYBACK -> SettingsGroup.PLAYBACK
            SettingsSearchGroup.LEGAL -> SettingsGroup.LEGAL
            SettingsSearchGroup.OTHER -> SettingsGroup.OTHER
        }
        // 搜索结果返回时直接回设置主页，符合「搜索进入、返回退出」的预期
        lastGroup = null
        route = if (page != null) SettingsRoute.Page(page) else SettingsRoute.Group(group)
        searchFocusAnchor = entry.anchor
        searchFocusToken++
    }
    LaunchedEffect(searchFocusToken) {
        if (searchFocusAnchor != null) {
            kotlinx.coroutines.delay(1900L)
            searchFocusAnchor = null
        }
    }
    LaunchedEffect(requestSearchEntry?.id) {
        val entry = requestSearchEntry ?: return@LaunchedEffect
        openSearchEntry(entry)
        onSearchEntryHandled()
    }
    LaunchedEffect(requestProfile) {
        if (requestProfile) {
            lastGroup = null
            route = SettingsRoute.Page(SettingsPage.PROFILE)
            onProfileHandled()
        }
    }
    LaunchedEffect(requestLogin) {
        if (requestLogin) {
            route = SettingsRoute.Home
            showLogin = true
            onLoginHandled()
        }
    }
    LaunchedEffect(requestDownloads) {
        if (requestDownloads) {
            lastGroup = null
            route = SettingsRoute.Page(SettingsPage.DOWNLOADS)
            onDownloadsHandled()
        }
    }
    LaunchedEffect(requestAi) {
        if (requestAi) {
            lastGroup = SettingsGroup.GENERAL
            route = SettingsRoute.Page(SettingsPage.AI)
            onAiHandled()
        }
    }
    // 登录页开着时把整层 chrome 交出去（顶栏、导航胶囊、左右切页都让位），
    // 否则「完成」被顶栏压住点不到。离场（含整页被销毁）时一定复位。
    LaunchedEffect(showLogin) { onOverlayChange(showLogin) }
    // 设置二级 / 三级页：迷你条收成右侧迷你球（miniBarOnly 由 AppRoot 渲染球）
    val settingsSecondary = route != SettingsRoute.Home || showLogin
    LaunchedEffect(settingsSecondary) { vm.setMiniBarOnly(settingsSecondary) }
    DisposableEffect(Unit) {
        onDispose {
            vm.setMiniBarOnly(false)
            onOverlayChange(false)
        }
    }
    // 重复点「设置」标签：返回设置主页（已在主页时由 SettingsHome 自己滚回顶部）
    //
    // 只对**变化**反应：计数是全局的，用户上一轮在别处重复点过同一标签时，本页首次组合
    // 拿到的就已经是 1/2/3。照旧写法会把刚被首页深链打开的「个人资料」当场清成主页。
    val tabReselect = LocalTabReselect.current
    var seenReselect by remember { mutableIntStateOf(tabReselect) }
    LaunchedEffect(tabReselect) {
        if (tabReselect == seenReselect) return@LaunchedEffect
        seenReselect = tabReselect
        showLogin = false
        route = SettingsRoute.Home
    }
    // 设置页整页跑在 Miuix 主题里（HyperOS 设计语言）；深浅跟随应用自身的背景亮度，
    // 因为应用的三态主题不走系统夜间模式的 LocalConfiguration。强调色跟随当前皮肤。
    AsmrMiuixTheme {
        if (showLogin) {
            DlsiteLoginScreen(startUrl = "https://www.dlsite.com/maniax/") {
                showLogin = false
                vm.refreshDlsiteLogin()
            }
        } else {
            // 主页 ↔ 分组页 ↔ 子页面之间淡切，去掉原来 `if/else` 的硬切；
            // 设置页是整页滚动内容，用 150ms 淡变足够顺，也不像整屏平移那样每帧重绘。
            androidx.compose.runtime.CompositionLocalProvider(
                LocalSettingsSearchFocus provides SettingsSearchFocus(searchFocusAnchor, searchFocusToken),
            ) {
            // 主页 → 分组 → 子页：前进从右侧推入，返回从左侧推回（与作品/云端二级页同一套具名转场）
            fun routeDepth(r: SettingsRoute): Int = when (r) {
                SettingsRoute.Home -> 0
                is SettingsRoute.Group -> 1
                is SettingsRoute.Page -> 2
            }
            androidx.compose.animation.AnimatedContent(
                targetState = route,
                transitionSpec = {
                    if (routeDepth(targetState) >= routeDepth(initialState)) {
                        com.kiite.player.ui.theme.pagePushIn() togetherWith com.kiite.player.ui.theme.pagePushOut()
                    } else {
                        com.kiite.player.ui.theme.pagePopIn() togetherWith com.kiite.player.ui.theme.pagePopOut()
                    }
                },
                label = "settingsPage",
            ) { target ->
                when (target) {
                    SettingsRoute.Home -> SettingsHome(
                        vm = vm,
                        settings = settings,
                        onOpenProfile = {
                            lastGroup = null
                            searchFocusAnchor = null
                            route = SettingsRoute.Page(SettingsPage.PROFILE)
                        },
                        onOpenDownloads = {
                            lastGroup = null
                            searchFocusAnchor = null
                            vm.openDownloads()
                        },
                        onOpenGroup = { group ->
                            lastGroup = null
                            searchFocusAnchor = null
                            route = SettingsRoute.Group(group)
                        },
                        onOpenSearchEntry = openSearchEntry,
                    )
                    is SettingsRoute.Group -> SettingsGroupPage(
                        vm = vm,
                        settings = settings,
                        group = target.group,
                        onOpenPage = { page ->
                            lastGroup = target.group
                            searchFocusAnchor = null
                            route = SettingsRoute.Page(page)
                        },
                        onBack = {
                            searchFocusAnchor = null
                            route = SettingsRoute.Home
                        },
                    )
                    is SettingsRoute.Page -> SettingsSubPage(
                        vm = vm,
                        settings = settings,
                        page = target.page,
                        onLogin = { showLogin = true },
                    ) {
                        searchFocusAnchor = null
                        route = lastGroup?.let { SettingsRoute.Group(it) } ?: SettingsRoute.Home
                    }
                }
            }
            }
        }
    }
}

// ---------------- 主页：一级分类菜单 ----------------

@Composable
internal fun SettingsHome(
    vm: MainViewModel,
    settings: AppSettings,
    onOpenProfile: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenGroup: (SettingsGroup) -> Unit,
    onOpenSearchEntry: (SettingsSearchEntry) -> Unit = {},
) {
    val downloadTasks by vm.downloadTasks.collectAsStateWithLifecycle()
    val loginState by vm.dlsiteLoginState.collectAsStateWithLifecycle()
    val favoritesState by vm.cloudFavoritesState.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }
    val settingsScroll = rememberScrollState()
    // 顶栏不再是固定条：往上滑时它才淡入成磨砂条，这里把滚动进度报上去
    com.kiite.player.ui.theme.TrackTopBar(settingsScroll)
    // 在设置主页时重复点「设置」标签 → 滚回顶部
    val tabReselect = LocalTabReselect.current
    LaunchedEffect(tabReselect) {
        if (tabReselect > 0) settingsScroll.animateScrollTo(0)
    }
    // 一级页骨架：整页滚动 + 顶部只让 safeTop + 底部消费 LocalBottomBarInset（不再手写 padding）
    KiitePageScaffold(scrollState = settingsScroll) {
        // 大标题：跟着内容一起滚走，替代以前那条固定的「设置」（参考 HyperOS 的大标题）
        androidx.compose.material3.Text(
            "设置",
            modifier = Modifier.padding(start = Spacing.lg + TouchTarget.min + Spacing.xs, top = Spacing.sm, bottom = Spacing.xs),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(Spacing.xs))
        CompactSearchField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = "搜索设置",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        )
        if (searchQuery.isNotBlank()) {
            SettingsSearchResults(searchQuery, onOpenSearchEntry)
        } else {
        MiuixSettingsGroup {
            MiuixSettingsRow(
                icon = Icons.Default.Person,
                title = SettingsPage.PROFILE.label,
                summary = (if (settings.nickname.isBlank()) "昵称与头像（随备份一起走）" else settings.nickname) +
                    " · DLsite " + dlsiteStateLabel(loginState) +
                    " · kikoeru " + kikoeruAccountLabel(favoritesState),
            ) { onOpenProfile() }
            MiuixDivider()
            MiuixSettingsRow(
                icon = Icons.Default.Download,
                title = SettingsPage.DOWNLOADS.label,
                summary = downloadsSummary(downloadTasks, settings),
            ) { onOpenDownloads() }
            SettingsGroup.entries.forEach { group ->
                MiuixDivider()
                MiuixSettingsRow(
                    icon = group.icon,
                    title = group.label,
                    summary = group.summary,
                ) { onOpenGroup(group) }
            }
        }

        if (com.kiite.player.BuildConfig.DEBUG) {
            Spacer(Modifier.height(Spacing.xl))
            androidx.compose.material3.Text(
                "云端播放调试（仅 debug）",
                modifier = Modifier.padding(start = Spacing.lg, bottom = Spacing.xs),
                style = MaterialTheme.typography.titleSmall,
            )
            MiuixSettingsGroup {
                MiuixSettingsRow(
                    icon = Icons.Default.Cloud,
                    title = "播放 asmr.one 测试作品",
                    summary = "作品 243448 · guest 流 · 后台 / 通知栏控制",
                ) { vm.debugPlayAsmr(243448L) }
                MiuixDivider()
                MiuixSettingsRow(
                    icon = Icons.Default.CloudQueue,
                    title = "播放 DLsite 已购音声",
                    summary = "自动选第一部可播音声 · 优化版音质 · 需应用内登录 DLsite",
                ) { vm.debugPlayDlsiteFirst() }
            }
        }
        }
        Spacer(Modifier.height(Spacing.xl))
    }
}

/** 设置搜索结果：标题 + 面包屑（分组 › 页面），点击跳转并定位高亮。 */
@Composable
internal fun SettingsSearchResults(
    query: String,
    onOpen: (SettingsSearchEntry) -> Unit,
) {
    val results = remember(query) { SettingsSearchIndex.search(query) }
    if (results.isEmpty()) {
        Text(
            "没有找到匹配的设置项，换个关键词试试（如「深色」「缓存」「kikoeru」）。",
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.lg),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs)) {
        results.forEach { entry ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.xs)
                    .clip(asmrShape(Radius.lg))
                    .background(asmrRowColor())
                    .clickable { onOpen(entry) }
                    .padding(horizontal = Spacing.gap14, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(entry.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        entry.breadcrumb,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.Default.ChevronRight,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------- 一级分组页（具体设置收在这里） ----------------

@Composable
internal fun SettingsGroupPage(
    vm: MainViewModel,
    settings: AppSettings,
    group: SettingsGroup,
    onOpenPage: (SettingsPage) -> Unit,
    onBack: () -> Unit,
) {
    val pageScroll = rememberScrollState()
    SubPageScaffold(
        title = group.label,
        onBack = onBack,
        scrollState = pageScroll,
        backDescription = "返回设置",
    ) {
        when (group) {
            SettingsGroup.GENERAL -> GeneralSettingsGroup(vm, settings, onOpenPage)
            SettingsGroup.TOOLS -> ToolsSettingsGroup(vm)
            SettingsGroup.DATA -> DataSettingsGroup(vm, settings, onOpenPage)
            SettingsGroup.PLAYBACK -> PlaybackSettingsGroup(settings, onOpenPage)
            SettingsGroup.LEGAL -> LegalSettingsGroup(onOpenPage)
            SettingsGroup.OTHER -> OtherSettingsGroup(vm, onOpenPage)
        }
    }
}

@Composable
internal fun GeneralSettingsGroup(
    vm: MainViewModel,
    settings: AppSettings,
    onOpenPage: (SettingsPage) -> Unit,
) {
    val scan by vm.scan.collectAsStateWithLifecycle()
    MiuixSettingsGroup(modifier = Modifier) {
        MiuixSettingsRow(
            icon = Icons.Default.Palette,
            title = SettingsPage.APPEARANCE.label,
            summary = SkinStyle.of(settings.skinStyle).label + " · " +
                ThemeMode.of(settings.themeMode).label + " · 遮罩 " +
                "%.2f".format(settings.backgroundDim),
        ) { onOpenPage(SettingsPage.APPEARANCE) }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.Folder,
            title = SettingsPage.LIBRARY.label,
            summary = settings.rootPath ?: "未设置根目录",
        ) { onOpenPage(SettingsPage.LIBRARY) }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.Description,
            title = SettingsPage.SCRIPT.label,
            summary = "已匹配 " + (scan?.withScriptCount ?: 0) + " / " + (scan?.trackCount ?: 0) + " 首",
        ) { onOpenPage(SettingsPage.SCRIPT) }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.Language,
            title = SettingsPage.AI.label,
            summary = "模型按需下载 · AI 识别与翻译 · 云端 API",
        ) { onOpenPage(SettingsPage.AI) }
    }
}

@Composable
internal fun ToolsSettingsGroup(vm: MainViewModel) {
    val scan by vm.scan.collectAsStateWithLifecycle()
    val manualLinks by vm.manualLinks.collectAsStateWithLifecycle()
    var showScriptReport by remember { mutableStateOf(false) }
    var scriptPickerTrack by remember { mutableStateOf<com.kiite.player.core.TrackEntry?>(null) }
    var showAudit by remember { mutableStateOf(false) }
    val coverage by vm.coverage.collectAsStateWithLifecycle()
    val ignored by vm.ignoredScriptTracks.collectAsStateWithLifecycle()
    val unmatchedProjects = remember(scan, coverage, ignored) {
        scan?.projects?.count { p ->
            vm.tracksOfProject(p.path).any { coverage[it.path]?.missing == true && it.path !in ignored }
        } ?: 0
    }
    MiuixSettingsGroup(modifier = Modifier) {
        MiuixSettingsRow(
            icon = Icons.Default.Description,
            title = "台本匹配报告",
            summary = when {
                scan == null -> "曲库尚未扫描"
                unmatchedProjects > 0 -> "有 " + unmatchedProjects + " 部作品缺台本，点开逐首指定"
                else -> "全部音频都匹配到了台本"
            },
            anchor = SettingsAnchors.TOOLS_REPORT,
        ) { showScriptReport = true }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.CheckCircle,
            title = "作品体检",
            summary = "空作品 · 可疑小文件 · 跨作品重复检测",
            anchor = SettingsAnchors.TOOLS_AUDIT,
        ) { showAudit = true }
    }
    if (showScriptReport) {
        ScriptReportDialog(
            vm = vm,
            projects = scan?.projects ?: emptyList(),
            tracksOf = { vm.tracksOfProject(it) },
            onPickTrack = { track ->
                showScriptReport = false
                scriptPickerTrack = track
            },
            onDismiss = { showScriptReport = false },
        )
    }
    if (showAudit) {
        LibraryAuditDialog(
            projects = scan?.projects ?: emptyList(),
            tracksOf = { vm.tracksOfProject(it) },
            presence = vm.presence.value,
            onDismiss = { showAudit = false },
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
}

@Composable
internal fun DataSettingsGroup(
    vm: MainViewModel,
    settings: AppSettings,
    onOpenPage: (SettingsPage) -> Unit,
) {
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    var showBookmarks by remember { mutableStateOf(false) }
    MiuixSettingsGroup(modifier = Modifier) {
        MiuixSettingsRow(
            icon = Icons.Default.Save,
            title = SettingsPage.BACKUP.label,
            summary = "导出/导入设置、登录状态与作品清单",
        ) { onOpenPage(SettingsPage.BACKUP) }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.SwapHoriz,
            title = SettingsPage.TRANSFER.label,
            summary = "旧手机传给新手机：设置、书签进度与本地曲库文件",
        ) { onOpenPage(SettingsPage.TRANSFER) }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.Bookmark,
            title = "书签与历史",
            summary = "书签 " + bookmarks.size + " 条 · 历史 " + history.records.size +
                " 条 · 今日 " + com.kiite.player.core.HistoryMath.formatDuration(
                com.kiite.player.core.HistoryMath.todayMs(history.dailyListenedMs, System.currentTimeMillis()),
            ),
            anchor = SettingsAnchors.DATA_BOOKMARKS,
        ) { showBookmarks = true }
    }
    if (showBookmarks) {
        BookmarksPanel(vm = vm, onDismiss = { showBookmarks = false })
    }
}

@Composable
internal fun PlaybackSettingsGroup(settings: AppSettings, onOpenPage: (SettingsPage) -> Unit) {
    MiuixSettingsGroup(modifier = Modifier) {
        MiuixSettingsRow(
            icon = Icons.Default.PlayCircle,
            title = SettingsPage.PLAYBACK.label,
            summary = when (settings.playerLayout) {
                "classic" -> "紧凑布局"
                "big" -> "全页大图"
                else -> "大封面布局"
            },
        ) { onOpenPage(SettingsPage.PLAYBACK) }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.Security,
            title = SettingsPage.COMPAT.label,
            summary = "通知 / 省电 / 悬浮窗权限自检与系统设置入口",
        ) { onOpenPage(SettingsPage.COMPAT) }
    }
}

@Composable
internal fun LegalSettingsGroup(onOpenPage: (SettingsPage) -> Unit) {
    MiuixSettingsGroup(modifier = Modifier) {
        MiuixSettingsRow(
            icon = Icons.Default.Gavel,
            title = SettingsPage.TERMS.label,
            summary = "只播放你自有的音频 · 第三方站点与本应用无关",
        ) { onOpenPage(SettingsPage.TERMS) }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.Policy,
            title = SettingsPage.DISCLAIMER.label,
            summary = "第三方内容版权归属 · 责任范围",
        ) { onOpenPage(SettingsPage.DISCLAIMER) }
    }
}

@Composable
internal fun OtherSettingsGroup(vm: MainViewModel, onOpenPage: (SettingsPage) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val logLines by com.kiite.player.data.AppLog.lines.collectAsStateWithLifecycle()
    var showClearCache by remember { mutableStateOf(false) }
    val cacheBytes by vm.cacheBytes.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refreshCacheSize() }
    MiuixSettingsGroup(modifier = Modifier) {
        MiuixSettingsRow(
            icon = Icons.Default.CleaningServices,
            title = "清理缓存",
            summary = "封面与图片缓存 " +
                com.kiite.player.data.CacheManager.format(cacheBytes) +
                " · 不删曲库与已下载文件",
            anchor = SettingsAnchors.OTHER_CACHE,
        ) { showClearCache = true }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.BugReport,
            title = SettingsPage.DEBUG.label,
            summary = logLines.size.toString() + " 行记录",
        ) { onOpenPage(SettingsPage.DEBUG) }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.Favorite,
            title = SettingsPage.DONATE.label,
            summary = "作者没生活费了，随便来点呗qwq",
        ) { onOpenPage(SettingsPage.DONATE) }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.Info,
            title = SettingsPage.ABOUT.label,
            summary = "v" + AppInfo.VERSION_NAME,
        ) { onOpenPage(SettingsPage.ABOUT) }
    }
    if (showClearCache) {
        AppDialog(onDismissRequest = { showClearCache = false }, title = "清理缓存") {
            Text(
                "将清掉封面与图片缓存（当前 " +
                    com.kiite.player.data.CacheManager.format(cacheBytes) +
                    "）。曲库索引、播放历史、书签、分级标签、已购台账与下载的音频都不会动，" +
                    "封面会在下次显示时重新生成。",
            )
            Spacer(Modifier.height(Spacing.sm))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextAction(text = "取消", onClick = { showClearCache = false })
        TextAction(text = "清理", onClick = {
            showClearCache = false
            vm.clearCache()
        })
            }
        }
    }
}

/** 一组设置项 = 一张 Miuix 卡片，行与行之间用 Miuix 分隔线。 */
@Composable
internal fun MiuixSettingsGroup(
    /** 一级主页用默认的左右外边距；分组页在 SubPageScaffold 内已有左右内边距，传 Modifier 不再叠加。 */
    modifier: Modifier = Modifier.padding(horizontal = Spacing.md),
    content: @Composable ColumnScope.() -> Unit,
) {
    MiuixCard(
        modifier = Modifier.fillMaxWidth().then(modifier),
        // 大卡片用 Radius.xl（20dp），与其它页的大卡片一致
        cornerRadius = Radius.xl,
        insideMargin = PaddingValues(SettingsDim.none),
        onClick = null,
    ) {
        content()
    }
}

/**
 * 单行设置项：左侧图标胶囊 + 标题/副标题 + 右侧 chevron，整行可点。
 *
 * 不用 Miuix 的 BasicComponent —— 它内部按 Miuix 自己的字阶排版，
 * 和子页里 MaterialTheme 的 bodyMedium 摆一起会一大一小。这里显式用项目字阶。
 */
@Composable
internal fun MiuixSettingsRow(
    icon: ImageVector,
    title: String,
    summary: String?,
    anchor: String? = null,
    onClick: () -> Unit,
) {
    // 深色模式下外层分组已经是深色大卡片，行再贴一张「亮一档的小卡」就成了
    // 大卡包小卡（§7 之后行底被抬亮，观感更明显）。所以深色下一律走「透明行 + 分隔线」，
    // 浅色仍保留原来的行卡（浅色下那层按钮感的底是必要的）。
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 底块尺寸走本页常量，浓度与圆角由组件统一（AccentFill.tile）
            TintedIconTile(
                icon = icon,
                size = SettingsDim.box42,
                tint = MiuixTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(Spacing.gap14))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (summary != null) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                Icons.Default.ChevronRight,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val row: @Composable () -> Unit = {
        if (dark) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            ) { content() }
        } else {
            MiuixCard(
                modifier = Modifier.fillMaxWidth(),
                color = asmrRowColor(),
                insideMargin = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
                onClick = onClick,
            ) { content() }
        }
    }
    if (anchor != null) {
        SettingsSearchTarget(anchor, Modifier.fillMaxWidth()) { row() }
    } else {
        row()
    }
}

// ---------------- 子页 ----------------

@Composable
internal fun SettingsSubPage(
    vm: MainViewModel,
    settings: AppSettings,
    page: SettingsPage,
    onLogin: () -> Unit,
    onBack: () -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }
    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        vm.setBackgroundFromUri(uri)
    }
    if (showPicker) {
        FolderPickerDialog(
            start = settings.rootPath?.let { File(it) }?.takeIf { it.isDirectory } ?: Permissions.storageRoot(),
            onPick = {
                showPicker = false
                vm.setRoot(it.absolutePath)
            },
            onDismiss = { showPicker = false },
        )
    }

    val pageScroll = rememberScrollState()
    val isDownloads = page == SettingsPage.DOWNLOADS
    Box(Modifier.fillMaxSize()) {
    // 统一二级页骨架：返回 + 标题 + safeDrawing + 顶栏/底栏悬浮层占位都在这里，
    // 页面不再手写 top/bottom padding（下载管理的吸底主按钮用 extraBottom 追加高度）。
    SubPageScaffold(
        title = page.label,
        onBack = onBack,
        scrollState = pageScroll,
        backDescription = "返回上一页",
        extraBottom = if (isDownloads) SettingsDim.downloadBarClearance else SettingsDim.none,
    ) {
        when (page) {
            SettingsPage.PROFILE -> ProfilePage(vm, settings, onLogin)
            SettingsPage.APPEARANCE -> AppearancePage(vm, settings, backgroundPicker)
            SettingsPage.LIBRARY -> LibraryPage(vm, settings) { showPicker = true }
            SettingsPage.SCRIPT -> ScriptPage(vm, settings)
            SettingsPage.AI -> AiSubtitleSettingsPage(vm, settings)
            SettingsPage.PLAYBACK -> PlaybackPage(vm, settings)
            SettingsPage.DOWNLOADS -> DownloadsPage(vm, settings)
            SettingsPage.COMPAT -> SystemCompatPage(vm)
            SettingsPage.BACKUP -> BackupRestorePage(vm, settings)
            SettingsPage.TRANSFER -> TransferPage(vm, settings)
            SettingsPage.DEBUG -> DebugPage(vm)
            SettingsPage.ABOUT -> AboutPage(vm)
            SettingsPage.DONATE -> DonatePage()
            SettingsPage.TERMS -> LegalPageWithStatus(settings, com.kiite.player.R.string.terms_of_use)
            SettingsPage.DISCLAIMER -> LegalPageWithStatus(settings, com.kiite.player.R.string.disclaimer)
        }
    }
    if (isDownloads) {
        // 主按钮吸底但停在迷你播放器 / 胶囊底栏 / 系统手势区之上
        val extract by vm.extractState.collectAsStateWithLifecycle()
        val tasks by vm.downloadTasks.collectAsStateWithLifecycle()
        // 解压入库的目标：最近一个「已完成但还没导入」的 DLsite zip 任务
        val importable = tasks.firstOrNull { t ->
            t.kind == com.kiite.player.core.DownloadTaskKind.DLSITE &&
                t.status == com.kiite.player.core.DownloadTaskStatus.COMPLETED &&
                !t.imported &&
                t.savedPaths.any { it.endsWith(".zip", ignoreCase = true) }
        }
        val target = downloadsTarget(settings)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = Spacing.md, vertical = Spacing.sm)
                .padding(bottom = LocalBottomBarInset.current),
        ) {
            PrimaryAction(
                text = if (extract.running) "正在解压…" else "解压并入库",
                onClick = { importable?.let { vm.extractDownloaded(it.id) } },
                enabled = !extract.running && target != null && importable != null,
                icon = Icons.Default.Unarchive,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    }
}

// ---------------- 条款与免责声明 --------------

/**
 * 条款 / 免责声明子页：顶部一行「同没同意过」，然后是正文。
 *
 * 以前这里只有正文，用户在首启引导里刚勾完同意、进来却看不到任何「已同意」的痕迹，
 * 自然以为没记住。判据只有 `onboardingVersion`（见 `AppSettings` 那条注释），
 * 不再另存一个布尔 —— 两套判据一定会打架。
 */
@Composable
internal fun LegalPageWithStatus(settings: AppSettings, textRes: Int) {
    val agreed = settings.onboardingVersion >= ONBOARDING_GUIDE_VERSION
    Column(Modifier.fillMaxWidth()) {
        SectionCard(if (agreed) "同意状态 · 已同意" else "同意状态 · 未同意") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (agreed) Icons.Default.CheckCircle else Icons.Default.Info,
                    contentDescription = null,
                    tint = if (agreed) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    if (agreed) {
                        "你已经在首次启动时阅读并同意这两份文件，重启应用后仍然有效。"
                    } else {
                        "还没有同意过。下次启动会先走一遍功能介绍，再请你阅读并勾选同意。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        LegalTextPage(textRes)
    }
}

// ---------------- 个人资料 --------------
@Composable
internal fun ProfilePage(vm: MainViewModel, settings: AppSettings, onLogin: () -> Unit) {
    var nickname by remember { mutableStateOf(settings.nickname) }
    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.setAvatar(uri)
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .size(SettingsDim.avatarPreview)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (settings.avatarPath != null && File(settings.avatarPath).exists()) {
                    AsyncImage(
                        model = File(settings.avatarPath),
                        contentDescription = "头像",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Default.Person,
                        null,
                        Modifier.size(SettingsDim.avatarGlyph),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SecondaryAction(
                text = "更换头像",
                onClick = { avatarLauncher.launch(arrayOf("image/*")) },
                icon = Icons.Default.PhotoLibrary,
            )
            if (settings.avatarPath != null) {
                TextAction(
                    text = "移除",
                    onClick = { vm.clearAvatar() },
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        androidx.compose.material3.OutlinedTextField(
            value = nickname,
            onValueChange = { nickname = it.take(24) },
            singleLine = true,
            label = { Text("昵称") },
            modifier = Modifier.fillMaxWidth(),
        )
        FieldHint("昵称留空则显示「本地听众」；头像会缩小后存到本地，并随备份一起导出。")
        PrimaryAction(
            text = "保存昵称",
            onClick = {
                vm.setNickname(nickname)
                vm.say("昵称已保存")
            },
            icon = Icons.Default.Save,
        )

        // 平台账号：kikoeru（asmr.one）与 DLsite 同列在个人资料里。
        MiuixDivider()
        Text(
            "平台账号",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        KikoeruAccountSection(vm)
        MiuixDivider()
        Text(
            "DLsite 账号与下载",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        DlsitePage(vm, onLogin)
    }
}

// ---------------- 下载管理 --------------

/** DLsite 的实际落盘目录：与下载器共用 core/DownloadPaths 的同一套规则（自选目录优先，其次曲库根）。 */
internal fun downloadsTarget(settings: AppSettings): String? =
    com.kiite.player.core.DownloadPaths.dlsiteTarget(settings.downloadDir, settings.rootPath)

/**
 * 下载目录还剩多少空间。目录不存在或读不到（权限 / 存储未挂载）就返回 null，
 * 界面少写一句，而不是写「不可用」吓人。
 */
internal fun freeSpaceText(path: String?): String? {
    val p = path?.takeIf { it.isNotBlank() } ?: return null
    return runCatching {
        // DLsite 子目录可能还没建：沿路径往上找到第一个存在的目录再量，否则这里永远显示不出来
        var f: java.io.File? = java.io.File(p)
        while (f != null && !f.exists()) f = f.parentFile
        if (f == null) return null
        val bytes = android.os.StatFs(f.absolutePath).availableBytes
        when {
            bytes >= (1L shl 30) -> String.format("%.1f GB", bytes / 1073741824.0)
            else -> (bytes / (1L shl 20)).toString() + " MB"
        }
    }.getOrNull()
}

/** 设置首页那一行的小字：统一读任务看板，有任务先说任务，空闲说落盘目录。 */
internal fun downloadsSummary(
    tasks: List<com.kiite.player.core.DownloadTask>,
    settings: AppSettings,
): String {
    val running = tasks.firstOrNull { it.status == com.kiite.player.core.DownloadTaskStatus.RUNNING }
    if (running != null) return com.kiite.player.core.DownloadTaskUi.headline(running) + " · " + running.title
    val queued = tasks.count { it.status == com.kiite.player.core.DownloadTaskStatus.QUEUED }
    if (queued > 0) return "排队中 " + queued + " 个任务"
    val paused = tasks.count { it.status == com.kiite.player.core.DownloadTaskStatus.PAUSED }
    if (paused > 0) return paused.toString() + " 个任务已暂停"
    val target = downloadsTarget(settings)
    return if (target != null) "空闲 · 存到 " + target else "空闲 · 还没设下载目录"
}

/**
 * 下载管理：两个下载器（DLsite 应用内下载、asmr.one 作品）共用一条队列，
 * 同一时刻只跑一个任务，所以这一页就两件事 —— 现在在跑什么、下一份文件落在哪。
 *
 * 台账（已下载过哪些编号）不在这里列：DlsiteController 只把「已下载」当内部状态用，
 * 编号全集不对外暴露，这里不去猜它。
 */
@Composable
internal fun DownloadsPage(vm: MainViewModel, settings: AppSettings) {
    val extract by vm.extractState.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val target = downloadsTarget(settings)
    var dirDialog by remember { mutableStateOf(false) }
    // 统一读任务看板：顶部状态、任务列表、暂停提示都从同一份任务列表派生
    val tasks by vm.downloadTasks.collectAsStateWithLifecycle()
    val focusId by vm.downloadFocus.collectAsStateWithLifecycle()
    var kindFilter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var statusFilter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val filteredTasks = tasks.filter { task ->
        (kindFilter == null || task.kind.label == kindFilter) && (statusFilter == null || task.status.name == statusFilter)
    }
    LaunchedEffect(focusId) { if (!focusId.isNullOrBlank()) { kindFilter = null; statusFilter = null } }
    val runningTask = tasks.firstOrNull { it.status == com.kiite.player.core.DownloadTaskStatus.RUNNING }
    val queuedCount = tasks.count { it.status == com.kiite.player.core.DownloadTaskStatus.QUEUED }
    val pausedCount = tasks.count { it.status == com.kiite.player.core.DownloadTaskStatus.PAUSED }
    val running = runningTask != null

    // 进页先给一句状态：有任务在跑就不该让用户从卡片里猜
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        FilterChip(selected = kindFilter == null, onClick = { kindFilter = null }, label = { Text("全部") })
        DownloadTaskKind.entries.forEach { kind ->
            FilterChip(selected = kindFilter == kind.label, onClick = { kindFilter = kind.label }, label = { Text(kind.label) })
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("全部状态") })
        com.kiite.player.core.DownloadTaskStatus.entries.forEach { state ->
            FilterChip(selected = statusFilter == state.name, onClick = { statusFilter = state.name }, label = { Text(com.kiite.player.core.DownloadTaskUi.statusLabel(state.name)) })
        }
    }
    val statusText = when {
        runningTask != null -> com.kiite.player.core.DownloadTaskUi.headline(runningTask) + " · " + runningTask.title
        queuedCount > 0 -> "排队中 " + queuedCount + " 个任务"
        pausedCount > 0 -> pausedCount.toString() + " 个任务已暂停"
        tasks.isNotEmpty() -> "没有正在进行的任务"
        else -> "空闲"
    }
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.xs, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(Spacing.itemGap)
                .clip(asmrShape(Radius.xxs))
                .background(
                    if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                ),
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            statusText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    // 解压可能要跑十几秒（分卷、大 zip）。不给进度，用户只会觉得按钮坏了。
    if (extract.running || extract.message != null) {
        SectionCard("解压入库") {
            if (extract.running) {
                Text(
                    "正在解压 " + extract.done + "/" + extract.total +
                        (extract.current.takeIf { it.isNotBlank() }?.let { " · " + it } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(Spacing.xs))
                DownloadProgressBar(
                    progress = if (extract.total > 0) extract.done.toFloat() / extract.total else 0f,
                    modifier = Modifier.fillMaxWidth(),
                    height = com.kiite.player.ui.theme.Stroke.thin,
                )
            } else {
                Text(
                    extract.message.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (extract.failed) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                )
                TextButton(onClick = { vm.dismissExtractStatus() }) { Text("知道了") }
            }
        }
    }

    SectionCard("下载任务（排队 / 暂停 / 失败重试）") {
        if (tasks.isEmpty()) {
            EmptyState(
                title = "现在没有下载任务",
                description = "作品、AI 模型与更新包依次下载。在线字幕、作品封面和换机接收独立运行，也会显示在这里。",
                icon = Icons.Default.Download,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            if (filteredTasks.isEmpty()) FieldHint("当前筛选下没有任务")
            val grouped = filteredTasks.sortedWith(compareByDescending<com.kiite.player.core.DownloadTask> { it.id == focusId }
                .thenBy { if (it.running) -1 else it.status.ordinal })
            grouped.forEachIndexed { index, task ->
                if (task.id == focusId) {
                    val requester = remember(task.id) { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                    LaunchedEffect(task.id) { androidx.compose.runtime.withFrameNanos { }; requester.bringIntoView() }
                    Text("当前任务 · ${task.title}", Modifier.bringIntoViewRequester(requester), color = MaterialTheme.colorScheme.primary)
                } else if (index == 0 || grouped[index - 1].status != task.status || grouped[index - 1].id == focusId) {
                    FieldLabel(com.kiite.player.core.DownloadTaskUi.statusLabel(task.status.name))
                }
                val modelId = (task.spec as? com.kiite.player.core.DownloadJobSpec.Model)?.id
                if (modelId != null) vm.aiModels.firstOrNull { it.modelId == modelId }?.let { model ->
                    var expanded by remember(task.id) { mutableStateOf(false) }
                    TextAction(text = if (expanded) "收起文件" else "查看 ${model.files.size} 个模型文件", onClick = { expanded = !expanded })
                    if (expanded) model.files.forEach { file ->
                        FieldHint("${file.path} · ${com.kiite.player.core.SizeFormat.text(file.sizeBytes)} · " +
                            if (vm.aiFileReady(modelId, file.path)) "已就绪" else if (task.running && task.fileName.endsWith(file.path)) "处理中" else "待下载")
                    }
                }
                if ((task.kind.sessionOnly || (task.spec as? com.kiite.player.core.DownloadJobSpec.DlsiteDirect)?.url == "") && task.retryable) FieldHint("请从原页面重新发起此会话")
                if (index > 0) Spacer(Modifier.height(Spacing.sm))
                DownloadTaskRow(
                    task = task,
                    onPause = { vm.pauseDownloadTask(task.id) },
                    onResume = { vm.resumeDownloadTask(task.id) },
                    onCancel = { vm.cancelDownloadTask(task.id) },
                    onRemove = { vm.removeDownloadTask(task.id) },
                    onExtract = { vm.extractDownloaded(task.id) },
                )
            }
        }
        if (pausedCount > 0) {
            FieldHint("点「继续」尝试续传；来源不支持时将从头下载。")
        }
    }

    SectionCard("保存位置") {
        val dlsitePath = com.kiite.player.core.DownloadPaths.dlsiteTarget(settings.downloadDir, settings.rootPath)
        FieldLabel("DLsite 下载")
        if (dlsitePath != null) {
            Text(dlsitePath, style = MaterialTheme.typography.bodyMedium)
            Text(
                (if (settings.downloadDir.isNullOrBlank()) "跟随曲库根目录" else "自定义下载目录") +
                    (freeSpaceText(dlsitePath)?.let { " · 可用 " + it } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row {
                TextButton(onClick = { dirDialog = true }) { Text("更改目录") }
                TextButton(onClick = {
                    copyText(context, "下载目录", dlsitePath)
                    vm.say("下载目录已复制")
                }) { Text("复制路径") }
                if (!settings.downloadDir.isNullOrBlank()) {
                    TextButton(onClick = {
                        vm.setDownloadDir(null)
                        vm.say("下载目录已恢复默认")
                    }) { Text("恢复默认") }
                }
            }
            if (com.kiite.player.core.DownloadPaths.isOutsideLibrary(settings.downloadDir, settings.rootPath)) {
                Text(
                    "注意：自定义下载目录不在曲库根目录下：压缩包仍会解压到曲库根目录（" +
                        (settings.rootPath?.takeIf { it.isNotBlank() } ?: "未设置") + "），曲库不会自动收录下载目录本身。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        } else {
            FieldHint("还没设下载目录：先设曲库根目录（或单独指定下载目录），下载才有地方落。")
        }
        Spacer(Modifier.height(Spacing.itemGap))
        FieldLabel("asmr.one 下载")
        val asmrRoot = settings.rootPath?.trim()?.takeIf { it.isNotBlank() }
        val asmrSample = asmrRoot?.let {
            com.kiite.player.core.DownloadPaths.asmrOneTarget(it, "<作品文件夹>")
        }
        if (asmrSample != null) {
            Text(asmrSample, style = MaterialTheme.typography.bodyMedium)
            Text(
                "固定随曲库根目录（DLsite 的自定义下载目录只影响 DLsite）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FieldHint("未设置曲库根目录，asmr.one 作品无法下载。")
        }
        // rar / 7z 的外部解压提示做成可关闭的操作条，不再是一段常驻正文
        var hintDismissed by remember { mutableStateOf(false) }
        if (!hintDismissed) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.sm)
                    .clip(asmrShape(Radius.md))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    .padding(start = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "rar / 7z 需先用外部工具解压，zip 可直接解压入库",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { hintDismissed = true }) { Text("知道了") }
            }
        }
    }

    if (dirDialog) {
        var text by remember { mutableStateOf(settings.downloadDir ?: "") }
        val valid = text.trim().let { it.isEmpty() || it.startsWith("/") }
        AppDialog(onDismissRequest = { dirDialog = false }, title = "DLsite 下载目录") {
            Column {
                Text(
                    "填一个绝对路径。目录不存在会自动创建；留空表示恢复默认（曲库根目录下的 DLsite/）。",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Spacing.sm))
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("绝对路径") },
                    isError = !valid,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!valid) {
                    Text(
                        "要以 / 开头，例如 /storage/emulated/0/Music/DLsite",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(Spacing.itemGap))
                Row {
                    TextButton(onClick = {
                        text = android.os.Environment
                            .getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MUSIC)
                            .absolutePath + "/DLsite"
                    }) { Text("音乐目录") }
                    TextButton(onClick = {
                        text = android.os.Environment
                            .getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                            .absolutePath + "/DLsite"
                    }) { Text("下载目录") }
                    TextButton(onClick = {
                        settings.rootPath?.let { text = it.trimEnd('/') + "/DLsite" }
                    }) { Text("曲库内") }
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
TextButton(onClick = { dirDialog = false }) { Text("取消") } 
        TextButton(enabled = valid, onClick = {
            val value = text.trim()
            vm.setDownloadDir(if (value.isEmpty()) null else value)
            dirDialog = false
            vm.say(if (value.isEmpty()) "下载目录已恢复默认" else "下载目录已更新")
        }) { Text("确定") }
            }
        }
    }

    if (running) {
        FieldHint("同一时刻只跑一个任务：现在取消，下一个排队的任务会接着开始。")
    }
}

/**
 * 下载任务行（D1）：状态、进度、失败原因 + 可执行操作。
 * 排队 / 暂停 / 继续 / 取消 / 重试 / 移除都在这里；解压入库只对已完成的 zip 出现。
 */
@Composable
internal fun DownloadTaskRow(
    task: com.kiite.player.core.DownloadTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onExtract: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val status = task.status
    val statusLabel = com.kiite.player.core.DownloadTaskUi.statusLabel(task)
    val kindLabel = task.kind.label
    val statusTint = when (status) {
        com.kiite.player.core.DownloadTaskStatus.RUNNING,
        com.kiite.player.core.DownloadTaskStatus.QUEUED,
        -> scheme.primary
        com.kiite.player.core.DownloadTaskStatus.FAILED -> scheme.error
        else -> scheme.onSurfaceVariant
    }
    val barTint = when (status) {
        com.kiite.player.core.DownloadTaskStatus.RUNNING -> scheme.primary
        com.kiite.player.core.DownloadTaskStatus.COMPLETED -> scheme.onSurfaceVariant
        com.kiite.player.core.DownloadTaskStatus.FAILED -> scheme.error
        else -> scheme.outline
    }
    val sizeText = when {
        task.hasTotal -> com.kiite.player.core.SizeFormat.text(task.doneBytes) +
            " / " + com.kiite.player.core.SizeFormat.text(task.totalBytes)
        task.doneBytes > 0L -> com.kiite.player.core.SizeFormat.text(task.doneBytes)
        else -> ""
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(asmrShape(Radius.lg))
            .background(scheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
    ) {
        // 第 1 行：任务类型（小号主色）+ 右上状态胶囊
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                kindLabel,
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.primary,
                maxLines = 1,
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                statusLabel,
                Modifier
                    .clip(asmrShape(Radius.pill))
                    .background(scheme.surface.copy(alpha = 0.92f))
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
                style = MaterialTheme.typography.labelSmall,
                color = statusTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(Spacing.xxs))
        Text(
            task.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val detail = when {
            status == com.kiite.player.core.DownloadTaskStatus.COMPLETED && task.savedPaths.isNotEmpty() ->
                task.savedPaths.first()
            else -> com.kiite.player.core.DownloadTaskUi.detail(task)
        }
        detail?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        task.error?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = if (status == com.kiite.player.core.DownloadTaskStatus.FAILED) scheme.error else scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            task.errorHint?.takeIf { hint -> hint.isNotBlank() }?.let { hint ->
                Text(hint, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
        // 进度条：细线 + 进度端点圆点（排队 / 下载 / 暂停 / 完成都显示）
        if (task.running && !task.hasTotal) {
            androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else if (task.active || status == com.kiite.player.core.DownloadTaskStatus.COMPLETED) {
            Spacer(Modifier.height(Spacing.sm))
            val fraction = task.progress.coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(Spacing.xs), contentAlignment = Alignment.CenterStart) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(Stroke.thin)
                        .clip(asmrShape(Radius.xs))
                        .background(scheme.outlineVariant.copy(alpha = 0.8f)),
                )
                Box(
                    Modifier.fillMaxWidth(fraction).height(Spacing.xs),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(Stroke.thin)
                            .clip(asmrShape(Radius.xs))
                            .background(barTint),
                    )
                    Box(
                        Modifier
                            .size(Spacing.sm)
                            .clip(CircleShape)
                            .background(barTint),
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        // 底部一行：左侧百分比/体积，右侧图标操作
        Row(verticalAlignment = Alignment.CenterVertically) {
            val info = when {
                task.hasTotal -> task.percent.toString() + "%" + if (sizeText.isNotBlank()) " · " + sizeText else ""
                task.doneBytes > 0L -> sizeText
                status == com.kiite.player.core.DownloadTaskStatus.QUEUED -> "等待中"
                status == com.kiite.player.core.DownloadTaskStatus.COMPLETED -> "已完成"
                else -> ""
            }
            Text(
                info,
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            when (status) {
                com.kiite.player.core.DownloadTaskStatus.RUNNING,
                com.kiite.player.core.DownloadTaskStatus.QUEUED,
                -> {
                    if (!task.kind.sessionOnly) DownloadTaskAction(Icons.Default.Pause, "暂停下载", onPause)
                    DownloadTaskAction(Icons.Default.Close, "取消下载", onCancel)
                }
                com.kiite.player.core.DownloadTaskStatus.PAUSED -> {
                    DownloadTaskAction(Icons.Default.PlayArrow, "继续下载", onResume)
                    DownloadTaskAction(Icons.Default.Close, "取消下载", onCancel)
                    DownloadTaskAction(Icons.Default.DeleteOutline, "移除任务", onRemove)
                }
                com.kiite.player.core.DownloadTaskStatus.FAILED,
                com.kiite.player.core.DownloadTaskStatus.CANCELLED,
                -> {
                    if (task.retryable && !task.kind.sessionOnly && (task.spec as? com.kiite.player.core.DownloadJobSpec.DlsiteDirect)?.url != "") DownloadTaskAction(Icons.Default.Refresh, "重试下载", onResume)
                    DownloadTaskAction(Icons.Default.DeleteOutline, "移除任务", onRemove)
                }
                com.kiite.player.core.DownloadTaskStatus.COMPLETED -> {
                    val zip = task.savedPaths.any { it.endsWith(".zip", ignoreCase = true) }
                    if (zip && !task.imported) DownloadTaskAction(Icons.Default.Unarchive, "解压入库", onExtract)
                    DownloadTaskAction(Icons.Default.DeleteOutline, "移除任务", onRemove)
                }
            }
        }
    }
}

/** 下载任务卡片右下角的图标操作。 */
@Composable
private fun DownloadTaskAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(ControlSize.bar)) {
        Icon(icon, label, Modifier.size(IconSize.md), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * 设置页的分区卡片。
 *
 * 标题走「竖条 + 宽字距小标题」这一套，和曲库的 `SectionHeader` 是同一种语言：
 * 以前是主色 `titleSmall` —— 这套配色里**蓝色只表示「可点 / 已选中」**，
 * 拿它当标题会让人以为那一行能点，而且和曲库的灰色小标题不是一套。
 *
 * 卡片内的间距也在这里定死，页面只往里塞控件：
 * 标题 → 内容 12dp；字段标签 → 控件 8dp；说明段与上一块 6dp。
 */
@Composable
internal fun SectionCard(title: String, anchor: String? = null, content: @Composable () -> Unit) {
    val card: @Composable () -> Unit = {
        MiuixCard(
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
            cornerRadius = Radius.lg,
            insideMargin = PaddingValues(Spacing.lg),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .width(Stroke.medium)
                        .height(SettingsDim.sectionBar)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = SettingsDim.sectionTracking,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(Spacing.md))
            content()
        }
    }
    if (anchor != null) {
        SettingsSearchTarget(anchor, Modifier.fillMaxWidth()) { card() }
    } else {
        card()
    }
}

/** 卡片里的**字段标签**：比正文低一档、比说明高一档，颜色用正文色（说明才用灰）。 */
@Composable
internal fun FieldLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/**
 * 卡片里的**说明文字**：统一 12sp + 灰色。
 *
 * 长说明默认压成一行，尾部给「展开」；点整行展开全文、再点收起。
 * 设置长页以前一屏堆着 4–5 段 3–5 行灰字，扫读时像一堵墙；压成一行后
 * 每个区块的主控件才是第一眼看到的东西，需要细则的人再点开。
 */
@Composable
internal fun FieldHint(text: String) {
    val long = text.length > 34 || text.contains('\n')
    var expanded by remember(text) { mutableStateOf(false) }
    if (!long) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(asmrShape(Radius.xs))
            .clickable { expanded = !expanded }
            .padding(vertical = Spacing.xxs),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            if (expanded) "收起" else "展开",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            modifier = Modifier.padding(top = Spacing.xxs),
        )
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            // 整行可点 + 至少 48dp 高：开关本身只有 32dp，手指按不准
            .heightIn(min = TouchTarget.min)
            .clickable { onChange(!checked) }
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        AsmrSwitch(checked = checked, onCheckedChange = onChange)
    }
    MiuixDivider()
}

@Composable
internal fun LabeledSlider(
    title: String,
    /** 当前值单独展示成主色胶囊，不再和标签混在同一行字符串里。 */
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    // 滑块自带 48dp 热区，标签与轨道之间只留 4dp；块与块之间的呼吸由尾部的 12dp 给，
    // 不要改成「标签上留白」—— 那样连续三根滑块的节奏会一错一错。
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FieldLabel(title)
        Spacer(Modifier.weight(1f))
        Text(
            valueText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(asmrShape(Radius.pill))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
        )
    }
    Spacer(Modifier.height(Spacing.xs))
    AsmrSlider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(Spacing.md))
}

// ---------------- 系统兼容与权限（D5：小米 / HyperOS 与通用权限自检） ----------------

/**
 * 系统兼容页：逐项说明通知 / 省电 / 悬浮窗 / 自启动（仅小米系）权限为什么需要、
 * 当前是什么状态、点哪个入口去系统设置。文案明确「不需要关闭全部系统保护」。
 */
@Composable
internal fun SystemCompatPage(vm: MainViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val report = remember(tick) {
        val pkg = context.packageName
        val notifGranted = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        val batteryWhitelisted = runCatching {
            val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
            pm.isIgnoringBatteryOptimizations(pkg)
        }.getOrNull()
        val overlayGranted = runCatching { android.provider.Settings.canDrawOverlays(context) }.getOrDefault(false)
        val xiaomi = com.kiite.player.core.SystemCompat.isXiaomiRom(
            android.os.Build.BRAND,
            android.os.Build.MANUFACTURER,
            android.os.Build.VERSION.INCREMENTAL,
            android.os.Build.DISPLAY,
        )
        com.kiite.player.core.SystemCompat.build(
            notificationGranted = notifGranted,
            batteryWhitelisted = batteryWhitelisted,
            overlayGranted = overlayGranted,
            isXiaomi = xiaomi,
        )
    }

    fun openAction(action: com.kiite.player.core.CompatAction) {
        val pkg = context.packageName
        val pkgUri = android.net.Uri.parse("package:" + pkg)
        val appDetails = android.content.Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri,
        )
        val candidates: List<android.content.Intent> = when (action) {
            com.kiite.player.core.CompatAction.NOTIFICATION_SETTINGS -> listOf(
                android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, pkg),
                appDetails,
            )
            com.kiite.player.core.CompatAction.BATTERY_SETTINGS -> listOf(
                android.content.Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri,
                ),
                android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                appDetails,
            )
            com.kiite.player.core.CompatAction.OVERLAY_PERMISSION -> listOf(
                android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri),
                appDetails,
            )
            com.kiite.player.core.CompatAction.AUTOSTART_SETTINGS -> listOf(
                android.content.Intent().setComponent(
                    android.content.ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity",
                    ),
                ),
                appDetails,
            )
            com.kiite.player.core.CompatAction.APP_DETAILS -> listOf(appDetails)
        }
        for (intent in candidates) {
            if (runCatching {
                    context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
            ) {
                return
            }
        }
        vm.say("无法打开系统设置页，请手动到系统设置里找到本应用")
    }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionCard("说明") {
            Text(report.note, style = MaterialTheme.typography.bodySmall)
            if (report.isXiaomi) {
                Text(
                    "已识别到小米 / HyperOS 系统，额外提供自启动入口；其它系统同样可以使用上面的通用权限检查。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        report.items.forEach { item ->
            SectionCard(item.title + " · " + item.status.label) {
                Text(item.explanation, style = MaterialTheme.typography.bodySmall)
                item.hint?.takeIf { it.isNotBlank() }?.let { hint ->
                    Text(
                        hint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val label = item.actionLabel
                val action = item.action
                if (label != null && action != null) {
                    TextButton(onClick = { openAction(action) }) { Text(label) }
                }
            }
        }
    }
}


// ---------------- 捐赠页预览 ----------------

@Composable
internal fun DonatePreviewBox(content: @Composable () -> Unit) {
    Box(Modifier.padding(Spacing.md)) { content() }
}

@Preview(name = "捐赠支持 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, heightDp = 720)
@Composable
internal fun DonatePagePreviewLight() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) {
        AsmrMiuixTheme {
            DonatePreviewBox { DonatePage() }
        }
    }
}

@Preview(name = "捐赠支持 · 深色", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360, heightDp = 720)
@Composable
internal fun DonatePagePreviewDark() {
    AsmrTheme(themeMode = ThemeMode.DARK) {
        AsmrMiuixTheme {
            DonatePreviewBox { DonatePage() }
        }
    }
}

@Preview(name = "捐赠支持 · 大字体", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, heightDp = 820, fontScale = 1.3f)
@Composable
internal fun DonatePagePreviewLarge() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) {
        AsmrMiuixTheme {
            DonatePreviewBox { DonatePage() }
        }
    }
}

@Preview(name = "捐赠收款码 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, heightDp = 760)
@Composable
internal fun DonateQrPreviewLight() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) {
        AsmrMiuixTheme {
            DonatePreviewBox { DonateQrDetail(DonateChannel.ALIPAY) {} }
        }
    }
}

@Preview(name = "捐赠收款码 · 深色大字体", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360, heightDp = 860, fontScale = 1.3f)
@Composable
internal fun DonateQrPreviewDark() {
    AsmrTheme(themeMode = ThemeMode.DARK) {
        AsmrMiuixTheme {
            DonatePreviewBox { DonateQrDetail(DonateChannel.WECHAT) {} }
        }
    }
}
