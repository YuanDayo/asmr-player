@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kiite.player.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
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
private object SettingsDim {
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
private object DonateDim {
    val qrMaxHeight = 380.dp
}


/** 设置一级菜单：设置主页只列这几项，具体设置全部收进二级分组页。 */
internal enum class SettingsGroup(val label: String, val icon: ImageVector, val summary: String) {
    GENERAL("通用", Icons.Default.Tune, "外观与皮肤 · 曲库与扫描 · 台本与音频"),
    TOOLS("工具", Icons.Default.CheckCircle, "台本匹配报告 · 作品体检"),
    DATA("数据", Icons.Default.Save, "下载管理 · 备份与恢复 · 一键换机 · 书签与历史"),
    PLAYBACK("播放", Icons.Default.PlayCircle, "播放与列表 · 系统兼容与权限"),
    LEGAL("关于与法律", Icons.Default.Gavel, "使用须知 · 免责声明"),
    OTHER("其他", Icons.Default.Info, "清理缓存 · 调试日志 · 检查更新 · 捐赠支持 · 关于"),
}

/** 设置里的子页面。 */
internal enum class SettingsPage(val label: String, val icon: ImageVector) {
    PROFILE("个人资料", Icons.Default.Person),
    APPEARANCE("外观与皮肤", Icons.Default.Palette),
    LIBRARY("曲库与扫描", Icons.Default.Folder),
    SCRIPT("台本与音频", Icons.Default.Description),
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
private sealed interface SettingsRoute {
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
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var route by remember { mutableStateOf<SettingsRoute>(SettingsRoute.Home) }
    // 记录子页是从哪个一级分组点进来的：子页返回时回到那个分组页，而不是直接回主页
    var lastGroup by remember { mutableStateOf<SettingsGroup?>(null) }
    var showLogin by remember { mutableStateOf(false) }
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
    // 登录页开着时把整层 chrome 交出去（顶栏、导航胶囊、左右切页都让位），
    // 否则「完成」被顶栏压住点不到。离场（含整页被销毁）时一定复位。
    LaunchedEffect(showLogin) { onOverlayChange(showLogin) }
    DisposableEffect(Unit) { onDispose { onOverlayChange(false) } }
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
            Crossfade(
                targetState = route,
                animationSpec = Motion.standard(Motion.SHORT),
                label = "settingsPage",
            ) { target ->
                when (target) {
                    SettingsRoute.Home -> SettingsHome(
                        vm = vm,
                        settings = settings,
                        onOpenProfile = {
                            lastGroup = null
                            route = SettingsRoute.Page(SettingsPage.PROFILE)
                        },
                        onOpenGroup = { group ->
                            lastGroup = null
                            route = SettingsRoute.Group(group)
                        },
                    )
                    is SettingsRoute.Group -> SettingsGroupPage(
                        vm = vm,
                        settings = settings,
                        group = target.group,
                        onOpenPage = { page ->
                            lastGroup = target.group
                            route = SettingsRoute.Page(page)
                        },
                        onBack = { route = SettingsRoute.Home },
                    )
                    is SettingsRoute.Page -> SettingsSubPage(
                        vm = vm,
                        settings = settings,
                        page = target.page,
                        onLogin = { showLogin = true },
                    ) {
                        route = lastGroup?.let { SettingsRoute.Group(it) } ?: SettingsRoute.Home
                    }
                }
            }
        }
    }
}

// ---------------- 主页：一级分类菜单 ----------------

@Composable
private fun SettingsHome(
    vm: MainViewModel,
    settings: AppSettings,
    onOpenProfile: () -> Unit,
    onOpenGroup: (SettingsGroup) -> Unit,
) {
    val loginState by vm.dlsiteLoginState.collectAsStateWithLifecycle()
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
            modifier = Modifier.padding(start = Spacing.lg, top = Spacing.sm, bottom = Spacing.xs),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(Spacing.xs))

        MiuixSettingsGroup {
            MiuixSettingsRow(
                icon = Icons.Default.Person,
                title = SettingsPage.PROFILE.label,
                summary = (if (settings.nickname.isBlank()) "昵称与头像（随备份一起走）" else settings.nickname) +
                    " · DLsite " + dlsiteStateLabel(loginState),
            ) { onOpenProfile() }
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

        Spacer(Modifier.height(Spacing.xl))
    }
}

// ---------------- 一级分组页（具体设置收在这里） ----------------

@Composable
private fun SettingsGroupPage(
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
private fun GeneralSettingsGroup(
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
    }
}

@Composable
private fun ToolsSettingsGroup(vm: MainViewModel) {
    val scan by vm.scan.collectAsStateWithLifecycle()
    val manualLinks by vm.manualLinks.collectAsStateWithLifecycle()
    var showScriptReport by remember { mutableStateOf(false) }
    var scriptPickerTrack by remember { mutableStateOf<com.kiite.player.core.TrackEntry?>(null) }
    var showAudit by remember { mutableStateOf(false) }
    val unmatchedProjects = scan?.projects?.count { p ->
        vm.tracksOfProject(p.path).any { !it.hasScript }
    } ?: 0
    MiuixSettingsGroup(modifier = Modifier) {
        MiuixSettingsRow(
            icon = Icons.Default.Description,
            title = "台本匹配报告",
            summary = when {
                scan == null -> "曲库尚未扫描"
                unmatchedProjects > 0 -> "有 " + unmatchedProjects + " 部作品缺台本，点开逐首指定"
                else -> "全部音频都匹配到了台本"
            },
        ) { showScriptReport = true }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.CheckCircle,
            title = "作品体检",
            summary = "空作品 · 可疑小文件 · 跨作品重复检测",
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
private fun DataSettingsGroup(
    vm: MainViewModel,
    settings: AppSettings,
    onOpenPage: (SettingsPage) -> Unit,
) {
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    // 下载管理那一行的摘要：有任务在跑就显示进度，否则显示落盘目录
    val dlsiteDl by vm.dlsiteDownload.collectAsStateWithLifecycle()
    val asmrDl by vm.asmrDownload.collectAsStateWithLifecycle()
    var showBookmarks by remember { mutableStateOf(false) }
    MiuixSettingsGroup(modifier = Modifier) {
        MiuixSettingsRow(
            icon = Icons.Default.Download,
            title = SettingsPage.DOWNLOADS.label,
            summary = downloadsSummary(dlsiteDl, asmrDl, settings),
        ) { onOpenPage(SettingsPage.DOWNLOADS) }
        MiuixDivider()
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
        ) { showBookmarks = true }
    }
    if (showBookmarks) {
        BookmarksPanel(vm = vm, onDismiss = { showBookmarks = false })
    }
}

@Composable
private fun PlaybackSettingsGroup(settings: AppSettings, onOpenPage: (SettingsPage) -> Unit) {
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
private fun LegalSettingsGroup(onOpenPage: (SettingsPage) -> Unit) {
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
private fun OtherSettingsGroup(vm: MainViewModel, onOpenPage: (SettingsPage) -> Unit) {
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
        ) { showClearCache = true }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.BugReport,
            title = SettingsPage.DEBUG.label,
            summary = logLines.size.toString() + " 行记录",
        ) { onOpenPage(SettingsPage.DEBUG) }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.BugReport,
            title = "反馈 Bug（GitHub）",
            summary = "打开 GitHub 新建 Issue，自动附带版本与设备信息",
        ) { openGithubBugReport(context, vm) }
        MiuixDivider()
        MiuixSettingsRow(
            icon = Icons.Default.Refresh,
            title = "检查更新",
            summary = "当前 v" + AppInfo.VERSION_NAME + " · 应用内下载并校验安装包",
        ) { vm.checkUpdate() }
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
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showClearCache = false },
            title = { Text("清理缓存") },
            text = {
                Text(
                    "将清掉封面与图片缓存（当前 " +
                        com.kiite.player.data.CacheManager.format(cacheBytes) +
                        "）。曲库索引、播放历史、书签、分级标签、已购台账与下载的音频都不会动，" +
                        "封面会在下次显示时重新生成。",
                )
            },
            confirmButton = {
                TextAction(text = "清理", onClick = {
                    showClearCache = false
                    vm.clearCache()
                })
            },
            dismissButton = {
                TextAction(text = "取消", onClick = { showClearCache = false })
            },
        )
    }
}

/** 一组设置项 = 一张 Miuix 卡片，行与行之间用 Miuix 分隔线。 */
@Composable
private fun MiuixSettingsGroup(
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
private fun MiuixSettingsRow(
    icon: ImageVector,
    title: String,
    summary: String?,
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

// ---------------- 子页 ----------------

@Composable
private fun SettingsSubPage(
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
        backDescription = "返回设置",
        extraBottom = if (isDownloads) SettingsDim.downloadBarClearance else SettingsDim.none,
    ) {
        when (page) {
            SettingsPage.PROFILE -> ProfilePage(vm, settings, onLogin)
            SettingsPage.APPEARANCE -> AppearancePage(vm, settings, backgroundPicker)
            SettingsPage.LIBRARY -> LibraryPage(vm, settings) { showPicker = true }
            SettingsPage.SCRIPT -> ScriptPage(vm, settings)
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
                onClick = { importable?.let { vm.extractDownloaded(it.id) } ?: vm.extractDownloaded() },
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
private fun LegalPageWithStatus(settings: AppSettings, textRes: Int) {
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
private fun ProfilePage(vm: MainViewModel, settings: AppSettings, onLogin: () -> Unit) {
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

        // DLsite 是账号相关能力，挪进个人资料：设置主页不再单独占一行。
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

/** DLsite 的实际落盘目录：与 DlsiteController.downloadBase() 同一套规则（自选目录优先，其次曲库根）。 */
private fun downloadsTarget(settings: AppSettings): String? {
    val base = (settings.downloadDir?.takeIf { it.isNotBlank() } ?: settings.rootPath)
        ?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val clean = base.trimEnd('/')
    return if (clean.endsWith("/DLsite")) clean else clean + "/DLsite"
}

/**
 * 下载目录还剩多少空间。目录不存在或读不到（权限 / 存储未挂载）就返回 null，
 * 界面少写一句，而不是写「不可用」吓人。
 */
private fun freeSpaceText(path: String?): String? {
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

/** 设置首页那一行的小字：有任务就先说任务，空闲就说落盘目录。 */
private fun downloadsSummary(
    dl: com.kiite.player.domain.DlsiteDownloader.State?,
    am: com.kiite.player.domain.AsmrOneController.DownloadState?,
    settings: AppSettings,
): String {
    if (dl?.running == true) return "正在下载 " + (dl.code ?: "DLsite 作品") + " · " + dl.percent + "%"
    if (am?.running == true) return "正在下载 ASMR One 作品 · " + am.percent + "%"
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
private fun DownloadsPage(vm: MainViewModel, settings: AppSettings) {
    val dl by vm.dlsiteDownload.collectAsStateWithLifecycle()
    val am by vm.asmrDownload.collectAsStateWithLifecycle()
    val extract by vm.extractState.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val target = downloadsTarget(settings)
    val running = dl?.running == true || am?.running == true

    // 进页先给一句状态：有任务在跑就不该让用户从卡片里猜
    val d0 = dl
    val a0 = am
    val statusText = when {
        d0?.running == true -> "正在下载 DLsite 作品 · " + d0.percent + "%"
        a0?.running == true -> "正在下载 ASMR One 作品 · " + a0.percent + "%"
        d0 != null || a0 != null -> "上一个任务已结束"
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
        val tasks by vm.downloadTasks.collectAsStateWithLifecycle()
        if (tasks.isEmpty()) {
            EmptyState(
                title = "现在没有下载任务",
                description = "在 DLsite 作品页点「下载」，或在 ASMR One 选好作品点下载，任务都会出现在这里；一次只跑一个，其余自动排队。",
                icon = Icons.Default.Download,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            tasks.forEachIndexed { index, task ->
                if (index > 0) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = Spacing.sm)
                            .height(Stroke.thin)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                }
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
        if (d0?.paused == true || a0?.paused == true) {
            FieldHint("已暂停的任务保留已下载的部分：点「继续」从断点接着下。")
        }
    }

    SectionCard("保存位置") {
        if (target != null) {
            Text(target, style = MaterialTheme.typography.bodyMedium)
            Text(
                (if (settings.downloadDir.isNullOrBlank()) "跟随曲库根目录" else "设置里指定的下载目录") +
                    (freeSpaceText(target)?.let { " · 可用 " + it } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = {
                copyText(context, "下载目录", target)
                vm.say("下载目录已复制")
            }) { Text("复制路径") }
        } else {
            FieldHint("还没设下载目录：先设曲库根目录（或单独指定下载目录），下载才有地方落。")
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

    if (running) {
        FieldHint("同一时刻只跑一个任务：现在取消，下一个排队的任务会接着开始。")
    }
}

/**
 * 下载任务行（D1）：状态、进度、失败原因 + 可执行操作。
 * 排队 / 暂停 / 继续 / 取消 / 重试 / 移除都在这里；解压入库只对已完成的 zip 出现。
 */
@Composable
private fun DownloadTaskRow(
    task: com.kiite.player.core.DownloadTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    onExtract: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val statusLabel = when (task.status) {
        com.kiite.player.core.DownloadTaskStatus.QUEUED -> "排队中"
        com.kiite.player.core.DownloadTaskStatus.RUNNING -> "下载中"
        com.kiite.player.core.DownloadTaskStatus.PAUSED ->
            if (task.interrupted) "已中断（可继续）" else "已暂停"
        com.kiite.player.core.DownloadTaskStatus.COMPLETED ->
            if (task.imported) "已完成 · 已导入" else "已完成"
        com.kiite.player.core.DownloadTaskStatus.FAILED ->
            "失败 · " + (task.errorKind?.label ?: "未知错误")
        com.kiite.player.core.DownloadTaskStatus.CANCELLED -> "已取消"
    }
    Column(Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                task.title,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = when (task.status) {
                    com.kiite.player.core.DownloadTaskStatus.RUNNING,
                    com.kiite.player.core.DownloadTaskStatus.QUEUED,
                    -> scheme.primary
                    com.kiite.player.core.DownloadTaskStatus.FAILED -> scheme.error
                    else -> scheme.onSurfaceVariant
                },
            )
        }
        val inProgress = task.status == com.kiite.player.core.DownloadTaskStatus.RUNNING ||
            task.status == com.kiite.player.core.DownloadTaskStatus.PAUSED ||
            task.status == com.kiite.player.core.DownloadTaskStatus.QUEUED
        if (inProgress) {
            Spacer(Modifier.height(Spacing.xs))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(Stroke.thin)
                    .clip(asmrShape(Radius.xs))
                    .background(scheme.surfaceVariant),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(task.progress.coerceIn(0f, 1f))
                        .height(Stroke.thin)
                        .clip(asmrShape(Radius.xs))
                        .background(if (task.status == com.kiite.player.core.DownloadTaskStatus.PAUSED) scheme.outline else scheme.primary),
                )
            }
            Spacer(Modifier.height(Spacing.xs))
            val detail = buildString {
                if (task.fileCount > 1) {
                    append("第 ").append(task.fileIndex.coerceAtLeast(1)).append("/").append(task.fileCount).append(" 个 · ")
                }
                if (task.hasTotal) append(task.percent).append("% · ")
                append(com.kiite.player.core.SizeFormat.text(task.doneBytes))
                if (task.hasTotal) append(" / ").append(com.kiite.player.core.SizeFormat.text(task.totalBytes))
                task.fileName.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
                if (task.attempt > 1 && task.status == com.kiite.player.core.DownloadTaskStatus.RUNNING) {
                    append(" · 第 ").append(task.attempt).append(" 次尝试")
                }
            }
            if (detail.isNotBlank()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        task.error?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = if (task.status == com.kiite.player.core.DownloadTaskStatus.FAILED) scheme.error else scheme.onSurfaceVariant,
            )
            task.errorHint?.takeIf { hint -> hint.isNotBlank() }?.let { hint ->
                Text(hint, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
        if (task.status == com.kiite.player.core.DownloadTaskStatus.COMPLETED && task.savedPaths.isNotEmpty()) {
            Text(
                task.savedPaths.first(),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (task.status) {
                com.kiite.player.core.DownloadTaskStatus.RUNNING,
                com.kiite.player.core.DownloadTaskStatus.QUEUED,
                -> {
                    TextButton(onClick = onPause) { Text("暂停") }
                    TextButton(onClick = onCancel) { Text("取消", color = scheme.error) }
                }
                com.kiite.player.core.DownloadTaskStatus.PAUSED -> {
                    TextButton(onClick = onResume) { Text("继续") }
                    TextButton(onClick = onCancel) { Text("取消", color = scheme.error) }
                    TextButton(onClick = onRemove) { Text("移除") }
                }
                com.kiite.player.core.DownloadTaskStatus.FAILED,
                com.kiite.player.core.DownloadTaskStatus.CANCELLED,
                -> {
                    if (task.retryable) TextButton(onClick = onResume) { Text("重试") }
                    TextButton(onClick = onRemove) { Text("移除") }
                }
                com.kiite.player.core.DownloadTaskStatus.COMPLETED -> {
                    val zip = task.savedPaths.any { it.endsWith(".zip", ignoreCase = true) }
                    if (zip && !task.imported) {
                        TextButton(onClick = onExtract) { Text("解压入库") }
                    }
                    TextButton(onClick = onRemove) { Text("移除") }
                }
            }
        }
    }
}

/**
 * 备份与恢复：导出 = 设置 + DLsite 登录 Cookie + 已购清单 + 作品清单；
 * 导入 = 原样恢复这三样，作品清单留给「批量恢复下载」按钮处理。
 */
@Composable
private fun BackupRestorePage(vm: MainViewModel, settings: AppSettings) {
    val restored by vm.restoredWorks.collectAsStateWithLifecycle()
    var exportWithCredentials by remember { mutableStateOf(false) }
    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) vm.exportBackup(uri, exportWithCredentials)
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.prepareBackupImport(uri)
    }
    var confirmExport by remember { mutableStateOf(false) }

    SectionCard("导出") {
        FieldHint(
            "把当前设置、头像、已购清单、作品清单，以及播放历史 / 书签 / 续播进度 / 台本校准 / 标签 / 作品元数据等本地数据写进一个本地文件。登录状态默认不导出，可在弹窗里单独勾选。",
        )
        Text(
            "导出前会先在本地临时文件生成并回读校验；默认文件不含登录凭证。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.sm))
        PrimaryAction(
            text = "导出备份文件",
            onClick = { confirmExport = true },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Default.Save,
        )
    }
    if (confirmExport) {
        BackupExportConfirmDialog(
            onDismiss = { confirmExport = false },
            onConfirm = { includeCredentials ->
                confirmExport = false
                exportWithCredentials = includeCredentials
                createLauncher.launch("kiite-backup.json")
            },
        )
    }

    SectionCard("导入") {
        FieldHint("选一个之前导出的备份文件，先查看内容、兼容性与覆盖范围，再选择合并或覆盖恢复；登录状态默认不写回。")
        Spacer(Modifier.height(Spacing.sm))
        SecondaryAction(
            text = "选择备份文件导入",
            onClick = {
                openLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Default.Folder,
        )
        if (restored.isNotEmpty()) {
            Text(
                "已恢复 " + restored.size + " 部作品清单（DLsite " +
                    restored.count { it.source == "dlsite" } + " 部 / ASMR One " +
                    restored.count { it.source != "dlsite" } + " 部）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (restored.isNotEmpty()) {
        SectionCard("批量恢复下载") {
            FieldHint("把作品清单里、当前曲库还没有的作品，从 DLsite 已购 / ASMR One 依次补下；已在库里的会跳过。")
            Spacer(Modifier.height(Spacing.sm))
            PrimaryAction(
                text = "开始批量恢复下载",
                onClick = { vm.startRecoveryDownload() },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Default.Download,
            )
        }
    }
}

/** 一条任务：标题 + 文件 + 进度条 + 一行数字 + 按钮。 */
@Composable
private fun DownloadTaskBlock(
    title: String,
    subtitle: String,
    progressText: String,
    status: String,
    progress: Float,
    running: Boolean,
    failed: Boolean,
    canExtract: Boolean,
    extractHint: String,
    onExtract: () -> Unit,
    onCancel: () -> Unit,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = Spacing.xs)) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(Spacing.xs))
        // 自绘细进度条：不吃 Material3 版本差异（LinearProgressIndicator 的 progress 参数在各版本里签名不同）
        Box(
            Modifier
                .fillMaxWidth()
                .height(SettingsDim.thinBar)
                .clip(asmrShape(Radius.xs))
                .background(scheme.surfaceVariant),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(SettingsDim.thinBar)
                    .clip(asmrShape(Radius.xs))
                    .background(if (failed) scheme.error else scheme.primary),
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            progressText,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        if (status.isNotBlank() && status != progressText) {
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) scheme.error else scheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (running) {
                TextButton(onClick = onCancel) { Text("取消") }
            } else {
                if (canExtract) {
                    TextButton(onClick = onExtract) { Text("解压入库") }
                }
                TextButton(onClick = onClear) { Text("清除") }
            }
            if (extractHint.isNotBlank() && canExtract) {
                Text(
                    extractHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AppearancePage(
    vm: MainViewModel,
    settings: AppSettings,
    backgroundPicker: androidx.activity.result.ActivityResultLauncher<Array<String>>,
) {
    SectionCard("深色模式") {
        // 参考站点的做法：把「亮/暗」做成一颗会转身的图标，而不是一组纯文字选项。
        // 三态（跟随系统）仍然只能在这里选 —— 图标按钮只负责最常用的那一步：换到另一边。
        val mode = ThemeMode.of(settings.themeMode)
        val darkNow = when (mode) {
            ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { vm.setThemeMode(if (darkNow) "light" else "dark") },
                modifier = Modifier
                    .size(TouchTarget.min)
                    .semantics { contentDescription = if (darkNow) "切换到浅色主题" else "切换到深色主题" },
            ) {
                ThemeGlyph(
                    dark = darkNow,
                    modifier = Modifier.size(Spacing.xxl),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            Text(
                "当前：" + mode.label + "　点这里换到" + if (darkNow) "浅色" else "深色",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ThemeMode.values().forEach { mode ->
                AsmrFilterChip(
                    selected = ThemeMode.of(settings.themeMode) == mode,
                    onClick = { vm.setThemeMode(mode.id) },
                    label = { Text(mode.label) },
                )
            }
        }
    }
    SectionCard("配色皮肤") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SkinStyle.values().forEach { style ->
                AsmrFilterChip(
                    selected = SkinStyle.of(settings.skinStyle) == style,
                    onClick = { vm.setSkinStyle(style.id) },
                    label = { Text(style.label) },
                )
            }
        }
    }
    SectionCard("作品详情页") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            listOf("new" to "新版（头图 + 简介 + 选集二级页）", "old" to "旧版（改动前的布局）").forEach { (id, label) ->
                AsmrFilterChip(
                    selected = settings.detailLayout == id,
                    onClick = { vm.setDetailLayout(id) },
                    label = { Text(label) },
                )
            }
        }
        FieldHint("新版把 DLsite 作品名与简介放在封面对面的位置，选集单独进二级页面；旧版就是这次改动之前的布局。")
    }
    SectionCard("主题色（强调色）") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            AccentColor.values().forEach { accent ->
                AsmrFilterChip(
                    selected = AccentColor.of(settings.accentColor) == accent,
                    onClick = { vm.setAccentColor(accent.id) },
                    label = { Text(accent.label) },
                )
            }
        }
    }
    SectionCard("背景") {
        FieldLabel("背景预设")
        Spacer(Modifier.height(Spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            BackgroundPreset.values().forEach { preset ->
                AsmrFilterChip(
                    selected = BackgroundPreset.of(settings.backgroundPreset) == preset,
                    onClick = { vm.setBackgroundPreset(preset.id) },
                    label = { Text(preset.label) },
                )
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        FieldLabel("自定义背景图（优先于预设）")
        Spacer(Modifier.height(Spacing.xs))
        Text(
            settings.backgroundImage ?: "未设置",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier.heightIn(min = TouchTarget.min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { backgroundPicker.launch(arrayOf("image/*", "application/octet-stream")) },
                contentPadding = PaddingValues(horizontal = Spacing.sm),
            ) { Text("选择背景图", style = MaterialTheme.typography.labelLarge) }
            if (settings.backgroundImage != null) {
                TextButton(
                    onClick = { vm.setBackgroundImage(null) },
                    contentPadding = PaddingValues(horizontal = Spacing.sm),
                ) { Text("清除", style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
    SectionCard("不透明度与模糊") {
        LabeledSlider(
            "UI 卡不透明度", "%.2f".format(settings.cardAlpha),
            settings.cardAlpha, 0.35f..1f,
        ) { vm.setCardAlpha(it) }
        LabeledSlider(
            "背景遮罩", "%.2f".format(settings.backgroundDim),
            settings.backgroundDim, 0f..0.95f,
        ) { vm.setBackgroundDim(it) }
        LabeledSlider(
            "背景模糊", "%.0f dp".format(settings.backgroundBlur),
            settings.backgroundBlur, 0f..25f,
        ) { vm.setBackgroundBlur(it) }
        SwitchRow("实时毛玻璃（iOS 玻璃皮肤）", settings.liveBlur) { vm.setLiveBlur(it) }
        FieldHint(
            "关闭后顶栏与悬浮底栏改为半透明纯色，滚动更流畅；背景模糊不受影响。" +
                "实时毛玻璃较耗 GPU，掉帧时可关闭。",
        )
        Spacer(Modifier.height(Spacing.lg))
        FieldLabel("液态玻璃")
        Spacer(Modifier.height(Spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            GlassTier.values().forEach { tier ->
                AsmrFilterChip(
                    selected = GlassTier.of(settings.glassTier) == tier,
                    onClick = { vm.setGlassTier(tier.id) },
                    label = { Text(tier.label) },
                )
            }
        }
        Spacer(Modifier.height(Spacing.itemGap))
        FieldHint(
            "轻量：模糊 + 镜面高光 + 边缘光，日常用这一档。重效果再加边缘色散与噪点，" +
                "观感更接近玻璃，但每帧多一层绘制，低端机可能掉帧。只在「iOS 玻璃」皮肤且" +
                "实时毛玻璃开启时生效。",
        )
        Spacer(Modifier.height(Spacing.lg))
        SwitchRow("减少透明（提高可读性）", settings.reduceTransparency) { vm.setReduceTransparency(it) }
        FieldHint(
            "打开后关掉玻璃层与实时模糊，卡片退回不透明底色 —— 强光下、或戴着偏光镜看不清字时用。" +
                "和系统的「移除动画」一样，这是无障碍档，不影响功能。",
        )
        Spacer(Modifier.height(Spacing.lg))
        SwitchRow("主题色跟随封面", settings.themeFromCover) { vm.setThemeFromCover(it) }
        FieldHint(
            "打开后，有作品在听（含暂停）时强调色取自这张封面，切歌整页跟着换；" +
                "没在听时回到上面选的默认主题色。",
        )
        Spacer(Modifier.height(Spacing.lg))
        SwitchRow("简化动效", settings.simplifiedMotion) { vm.setSimplifiedMotion(it) }
        FieldHint(
            "打开后切页、展开、共享元素等动画时长减半。" +
                "如果在系统设置里把「动画时长缩放」关掉，动画本来就是直接切换。",
        )
        FieldHint("背景遮罩越小背景图越清楚（也越容易看不清字）；曲库列表用半透明卡片压一层，保证逐条可辨别。")
    }
}

@Composable
private fun LibraryPage(vm: MainViewModel, settings: AppSettings, onPickFolder: () -> Unit) {
    var r18Help by remember { mutableStateOf(false) }
    SectionCard("根目录") {
        Text(
            settings.rootPath ?: "未设置",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        FlowRow(
            Modifier.fillMaxWidth().padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            PrimaryAction(
                text = "选择目录",
                onClick = onPickFolder,
                icon = Icons.Default.Folder,
            )
            SecondaryAction(text = "重新扫描", onClick = { vm.rescan() })
            TextAction(
                text = "清除",
                onClick = { vm.setRoot(null) },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SwitchRow("启动时自动扫描", settings.scanOnStart, vm::setScanOnStart)
    }
    SectionCard("支持的台本格式") {
        // 格式徽章：一行扫过去就知道吃什么，不再是一段带括号的说明文
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            listOf("TXT", "MD", "LRC", "SRT", "VTT", "ASS", "DOCX", "PDF").forEach { fmt ->
                Box(
                    Modifier
                        .clip(asmrShape(Radius.pill))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
                ) {
                    Text(
                        fmt,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        FieldHint(
            "带时间轴的格式（LRC / SRT / VTT / ASS）支持逐句高亮跟随；" +
                "TXT / MD / DOCX / PDF 会抽取纯文本，可手动校准。",
        )
    }
    SectionCard("内容显示") {
        SwitchRow("隐藏 R18（成人向）作品", settings.hideR18, vm::setHideR18)
        Row(
            Modifier.fillMaxWidth().padding(top = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "隐藏规则",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { r18Help = !r18Help },
                contentPadding = PaddingValues(horizontal = Spacing.sm),
            ) { Text(if (r18Help) "收起说明" else "？", style = MaterialTheme.typography.labelMedium) }
        }
        if (r18Help) {
            FieldHint(
                "按 DLsite 识别结果与手动分级判断；隐藏后从曲库、首页建议、随机播放、热门社团与声优各处过滤，" +
                    "主动筛选「成人」时仍会显示。未分类的作品不受影响。",
            )
        }
    }
    SectionCard("压缩包") {
        FieldHint(
            "扫描时会识别 zip / rar / 7z / tar / gz 等；项目页可直接解压 zip，" +
                "rar / 7z 请用其他工具解压后再扫描。",
        )
    }
    val hidden by vm.hiddenProjects.collectAsStateWithLifecycle()
    SectionCard("已移除的作品") {
        if (hidden.isEmpty()) {
            FieldHint("没有从曲库移除的作品。作品详情页的「删除」默认只移出列表，本地文件保留，可以从这里恢复。")
        } else {
            FieldHint("下面这些作品只从曲库里移除了，文件还在硬盘上；重扫也不会自己回来。")
            hidden.take(20).forEach { path ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = Spacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        File(path).name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextAction(text = "恢复", onClick = { vm.restoreProject(path) })
                }
            }
            if (hidden.size > 20) {
                Text(
                    "（只显示前 20 部）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ScriptPage(vm: MainViewModel, settings: AppSettings) {
    val scan by vm.scan.collectAsStateWithLifecycle()
    SectionCard("匹配规则") {
        FieldHint(
            "① 同名文件：01 深海.mp3 ↔ 01 深海.txt\n" +
                "② 同开头编号：01 ×××.mp3 ↔ 01 台本.txt\n" +
                "③ 父子目录：音频/ 与 台本/ 相隔一层\n" +
                "④ 同一总项目：音频/ 与 脚本/ 并列时按名字或编号对应\n" +
                "⑤ 整项目共用：项目里只有一份台本时，归给没有强匹配的音频\n" +
                "⑥ 名称相似：以上都不中时按相似度兜底（编号不同不会误配）",
        )
    }
    SectionCard("阅读体验") {
        SwitchRow("台本自动跟随播放", settings.autoScroll, vm::setAutoScroll)
        SwitchRow("阅读时图文并行（台本与图片同屏）", settings.scriptImageParallel, vm::setScriptImageParallel)
        FieldHint("阅读模式里开启后，台本在上、图片在下，中间分隔条可上下拖动调整比例；点图片可全屏缩放。")
        LabeledSlider(
            "滚动速度", "%.1f×".format(settings.scrollSpeed),
            settings.scrollSpeed, 0.3f..3f,
        ) { vm.setScrollSpeed(it) }
        LabeledSlider(
            "台本字号", "%.1f×".format(settings.scriptFontScale),
            settings.scriptFontScale, 0.8f..2f,
        ) { vm.setFontScale(it) }
        LabeledSlider(
            "台本行高", "%.2f×".format(settings.scriptLineHeight),
            settings.scriptLineHeight, 0.8f..2f,
        ) { vm.setScriptLineHeight(it) }
        FieldHint("行高乘在字号上；长台本建议 1.2–1.4，密集跟读可以调回 1.0。")
        Spacer(Modifier.height(Spacing.sm))
        FieldLabel("台本字体")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            listOf(
                "default" to "系统默认",
                "serif" to "衬线（宋体感）",
                "mono" to "等宽",
            ).forEach { (id, label) ->
                AsmrFilterChip(
                    selected = settings.scriptFontFamily == id,
                    onClick = { vm.setScriptFontFamily(id) },
                    label = { Text(label) },
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        FieldLabel("阅读主题")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            listOf(
                "follow" to "跟随应用",
                "paper" to "纸张",
                "night" to "夜读",
            ).forEach { (id, label) ->
                AsmrFilterChip(
                    selected = settings.scriptTheme == id,
                    onClick = { vm.setScriptTheme(id) },
                    label = { Text(label) },
                )
            }
        }
        FieldHint(
            "「纸张」是米色底深字，「夜读」是深底浅字——关灯听的时候不刺眼；" +
                "「跟随应用」保持原来的卡片配色。只影响台本区域，不改全局主题。",
        )
    }
    SectionCard("台本悬浮窗（桌面歌词）") {
        val context = androidx.compose.ui.platform.LocalContext.current
        SwitchRow("播放时在桌面显示台本悬浮窗", settings.lyricOverlay) { on ->
            if (on && !android.provider.Settings.canDrawOverlays(context)) {
                runCatching {
                    context.startActivity(
                        android.content.Intent(
                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:" + context.packageName),
                        ),
                    )
                }
                vm.say("请允许「显示在其他应用上层」，回来后重新打开开关")
            } else {
                vm.setLyricOverlay(on)
            }
        }
        FieldHint(
            "播放带时间轴的台本（LRC / SRT 等）时，当前句子会显示在桌面悬浮窗里；" +
                "无时间轴的台本只显示曲目名。\n" +
                "· 拖右下角 ◢ 直接改大小，字号会跟着一起缩放、正文自动折行；拖正文移动位置；" +
                "轻点正文展开控制条（A− / A+ 在尺寸比例上继续微调字号、收成球、关闭）。\n" +
                "· 「缩为球」后桌面上只留一个圆点，点一下立刻展开回歌词。播放页的「桌面歌词」按钮同样可以开关。",
        )
        Spacer(Modifier.height(Spacing.sm))
        LabeledSlider(
            "悬浮窗字号", "%.1f×".format(settings.lyricScale),
            settings.lyricScale, 0.7f..1.8f,
        ) { vm.setLyricScale(it) }
        Spacer(Modifier.height(Spacing.xs))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "窗口 %.0f×%.0f dp".format(settings.lyricWidth, settings.lyricHeight) +
                    if (settings.lyricCollapsed) " · 已收成球" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                vm.setLyricSize(240f, 96f)
                vm.setLyricCollapsed(false)
                vm.say("悬浮窗已恢复默认大小并展开")
            }) { Text("恢复默认大小") }
        }
    }
    SectionCard("写入音频标签") {
        FieldHint(
            "默认只在应用内建立对应关系，不改动原始音频。支持的写入格式：" +
                "MP3（ID3 USLT）、FLAC（LYRICS）、M4A（©lyr）",
        )
        val backupCount by vm.tagBackupCount.collectAsStateWithLifecycle()
        if (backupCount > 0) {
            FieldHint("已自动备份 " + backupCount + " 个原始音频文件（首次写入前保存在应用内部）")
            // 恢复是覆盖性操作，先确认
            var confirmRestore by remember { mutableStateOf(false) }
            TextButton(onClick = { confirmRestore = true }) { Text("恢复全部备份") }
            if (confirmRestore) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirmRestore = false },
                    containerColor = MaterialTheme.colorScheme.surface,
                    title = { Text("恢复原始音频？") },
                    text = {
                        Text(
                            "会把 " + backupCount + " 个音频文件还原为写入台本标签之前的原始版本" +
                                "（当前写入的标签会被覆盖）。文件被移动或删除的会跳过。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { vm.restoreTagBackups(); confirmRestore = false }) { Text("恢复") }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmRestore = false }) { Text("取消") }
                    },
                )
            }
        }
        // 开启「自动写入」前先确认：它会批量修改用户的原始音频文件
        var confirmEmbed by remember { mutableStateOf(false) }
        SwitchRow(
            "扫描后自动写入台本标签",
            settings.embedOnImport,
        ) {
            if (it) confirmEmbed = true else vm.setEmbedOnImport(false)
        }
        if (confirmEmbed) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmEmbed = false },
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text("开启自动写入？") },
                text = {
                    Text(
                        "开启后，每次扫描完成都会把台本直接写入原始音频文件（MP3 / FLAC / M4A）。" +
                            "首次写入前会自动把原始文件备份到应用内部，之后可随时在设置里一键恢复。确定开启吗？",
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                confirmButton = {
                    TextButton(onClick = { vm.setEmbedOnImport(true); confirmEmbed = false }) { Text("开启") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmEmbed = false }) { Text("取消") }
                },
            )
        }
        TextButton(onClick = { vm.embedAll() }) { Text("为全库写入台本标签") }
        val s = scan
        if (s != null) {
            Text(
                "已匹配 " + s.withScriptCount + " / " + s.trackCount + " 首",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlaybackPage(vm: MainViewModel, settings: AppSettings) {
    val audioFx by vm.audioFx.collectAsStateWithLifecycle()
    SectionCard("界面风格") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            AsmrFilterChip(
                selected = settings.playerLayout == "new",
                onClick = { vm.setPlayerLayout("new") },
                label = { Text("大封面") },
            )
            AsmrFilterChip(
                selected = settings.playerLayout == "big",
                onClick = { vm.setPlayerLayout("big") },
                label = { Text("全页大图") },
            )
            AsmrFilterChip(
                selected = settings.playerLayout == "classic",
                onClick = { vm.setPlayerLayout("classic") },
                label = { Text("紧凑") },
            )
        }
        FieldHint(
            "播放页点封面在「紧凑 → 大封面 → 全页大图」之间循环切换；全页大图可侧滑返回退回大封面。" +
                "播放倍数在播放页的「1.0×」胶囊里调。",
        )
    }
    SectionCard("播放列表") {
        FieldHint("「播放列表」列出当前总项目里的全部音频（跨章节、跨格式统合）。")
        SwitchRow("播放页默认显示播放列表", settings.showPlaylist, vm::setShowPlaylist)
        SwitchRow("播放列表自动跟随当前曲目", settings.playlistAutoScroll, vm::setPlaylistAutoScroll)
    }
    SectionCard("多应用音频") {
        SwitchRow("允许多应用同时播放", settings.multiAppPlayback, vm::setMultiAppPlayback)
        FieldHint(
            "开启后不抢占音频焦点，可以和其他应用的声音同时播放、互不打断；" +
                "关闭时与其他应用互斥（系统默认行为）。",
        )
    }
    SectionCard("音效（EQ 与增强）") {
        AudioFxControls(
            fx = audioFx,
            onApply = vm::applyAudioFx,
            say = vm::say,
        )
    }
}

@Composable
private fun dlsiteStateLabel(state: com.kiite.player.core.DlsiteLoginState): String = when (state) {
    com.kiite.player.core.DlsiteLoginState.LOGGED_IN -> "已登录"
    com.kiite.player.core.DlsiteLoginState.LOGGED_OUT -> "未登录"
    com.kiite.player.core.DlsiteLoginState.UNKNOWN -> "无法确认（网络不可用）"
}

@Composable
private fun DlsitePage(vm: MainViewModel, onLogin: () -> Unit) {
    val state by vm.dlsiteLoginState.collectAsStateWithLifecycle()
    val purchases by vm.purchases.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val dl by vm.dlsiteDownload.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    var dirDialog by remember { mutableStateOf(false) }

    SectionCard("账号 · " + dlsiteStateLabel(state)) {
        FieldHint(
            when (state) {
                com.kiite.player.core.DlsiteLoginState.LOGGED_IN ->
                    "已登录：可读取成人向作品页、识别「已购买」，并同步已购列表。"
                com.kiite.player.core.DlsiteLoginState.LOGGED_OUT ->
                    "未登录：只能读公开页面，成人向作品需要登录。"
                com.kiite.player.core.DlsiteLoginState.UNKNOWN ->
                    "无法确认登录态：需要联网验证，请检查网络后重试。"
            },
        )
        Text(
            "检测到 " + dlsiteCookieCount() + " 个 Cookie" +
                if (dlsiteCookieCount() == 0) "（没取到 Cookie，登录可能没成功）" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.sm))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (state != com.kiite.player.core.DlsiteLoginState.LOGGED_IN) {
                PrimaryAction(text = "登录 DLsite", onClick = onLogin, icon = Icons.Default.Person)
            }
            SecondaryAction(text = "重新验证", onClick = { vm.refreshDlsiteLogin() })
            if (state == com.kiite.player.core.DlsiteLoginState.LOGGED_IN) {
                TextAction(
                    text = "退出登录",
                    onClick = { vm.dlsiteLogout() },
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    SectionCard("已购作品") {
        FieldHint(
            "登录后点「同步已购作品」，会读取你的购买记录并自动与本机曲库比对，" +
                "列出本机还没有的作品。点「下载」直接存到下载目录（默认 曲库根目录/DLsite），" +
                "不用在网页里操作。",
        )
        Spacer(Modifier.height(Spacing.sm))
        if (state == com.kiite.player.core.DlsiteLoginState.LOGGED_IN) {
            PrimaryAction(
                text = "同步已购作品",
                onClick = { vm.syncPurchases() },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Default.Refresh,
            )
        } else {
            SecondaryAction(
                text = "同步已购作品",
                onClick = { vm.syncPurchases() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SwitchRow("只看音声 / ASMR 作品", settings.purchaseAsmrOnly, vm::setPurchaseAsmrOnly)
        // 下载进度就放在这一页：用户在这里点下载，不需要跳到曲库去确认
        dl?.takeIf { it.running }?.let { s ->
            Spacer(Modifier.height(Spacing.itemGap))
            DownloadProgressBar(
                progress = s.progress,
                modifier = Modifier.fillMaxWidth(),
                height = com.kiite.player.ui.theme.Stroke.thin,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    s.progressText.ifBlank { s.status },
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(onClick = { vm.cancelDlsiteDownload() }) { Text("取消", color = MaterialTheme.colorScheme.error) }
            }
        }
        dl?.takeIf { !it.running && it.failed }?.let { s ->
            Text(
                s.status,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (purchases.isNotEmpty()) {
            val missing = vm.missingPurchases()
            Text(
                "共 " + purchases.size + " 部，过滤后 " + missing.size + " 部本机还没有" +
                    if (vm.skippedNonAsmr() > 0) "（已跳过 " + vm.skippedNonAsmr() + " 部非音声作品）" else "",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(Spacing.xs))
            missing.take(20).forEach { item ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = Spacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.title ?: item.code,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            item.code,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(enabled = dl?.running != true, onClick = { vm.downloadDlsiteOwned(item.code) }) { Text("下载") }
                    TextButton(onClick = { uriHandler.openUri(com.kiite.player.core.DlsiteParse.productUrl(item.code)) }) { Text("网页") }
                }
            }
            if (missing.size > 20) {
                Text(
                    "（只显示前 20 部）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    SectionCard("作品头图") {
        FieldHint(
            "识别 DLsite 作品后会顺手把封面下载到本地。若有些作品显示的是 DLsite 站内那张宣传图、" +
                "或者你想换成自己的图：点下面重新抓取，或在作品详情页点头图下方的「换头图」。",
        )
        Spacer(Modifier.height(Spacing.itemGap))
        TextButton(onClick = { vm.refreshDlsiteCovers() }) { Text("重新抓取全部头图") }
    }

    SectionCard("下载路径") {
        val customDir = settings.downloadDir?.takeIf { it.isNotBlank() }
        FieldHint(
            "应用内下载（DLsite）落在这里。默认放在曲库根目录下的 DLsite/，" +
                "这样下完重新扫描就能直接播放；改到曲库外面也可以，但不会被自动扫描到。",
        )
        Spacer(Modifier.height(Spacing.itemGap))
        FieldLabel("当前下载目录")
        Text(
            // 真正落盘时会在 base 下再建 DLsite/，但用户已经选到 DLsite 这一层时不再套——
            // 显示跟着同一套规则走，否则会出现 .../DLsite/DLsite
            com.kiite.player.domain.DlsiteDownloader.targetDir(
                customDir ?: (settings.rootPath ?: "未设置"),
            ).path,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Spacing.xxs))
        Text(
            if (customDir == null) "默认（随曲库根目录）" else "自定义",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row {
            TextButton(onClick = { dirDialog = true }) { Text("更改目录") }
            if (customDir != null) {
                TextButton(onClick = {
                    vm.setDownloadDir(null)
                    vm.say("下载目录已恢复默认")
                }) { Text("恢复默认") }
            }
        }
        if (customDir != null && !isUnder(customDir, settings.rootPath)) {
            Text(
                "注意：这个目录不在曲库根目录下，下载完的作品需要手动移动或把曲库指到那里才会出现在曲库。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(Spacing.itemGap))
        FieldHint("浏览器里下载的作品不受这里影响，仍由浏览器的下载目录决定。")
    }

    if (dirDialog) {
        var text by remember { mutableStateOf(settings.downloadDir ?: "") }
        val valid = text.trim().let { it.isEmpty() || it.startsWith("/") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { dirDialog = false },
            title = { Text("下载目录") },
            text = {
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
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                        val value = text.trim()
                        vm.setDownloadDir(if (value.isEmpty()) null else value)
                        dirDialog = false
                        vm.say(if (value.isEmpty()) "下载目录已恢复默认" else "下载目录已更新")
                    }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { dirDialog = false }) { Text("取消") } },
        )
    }
}

/** `path` 是否在 `root` 之内（用于提示「下载完不会被扫进曲库」）。 */
private fun isUnder(path: String, root: String?): Boolean {
    val p = path.trimEnd('/')
    val r = root?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return false
    return p == r || p.startsWith(r + "/")
}

private fun copyText(context: android.content.Context, label: String, text: String) {
    runCatching {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
    }
}

private fun copyEmail(context: android.content.Context) {
    runCatching {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("email", com.kiite.player.AppInfo.EMAIL))
    }
}

private fun shareLogFile(context: android.content.Context, vm: MainViewModel) {
    val file = com.kiite.player.data.AppLog.exportToFile(context)
    if (file == null) {
        vm.say("导出日志文件失败")
        return
    }
    runCatching {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file,
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            putExtra(android.content.Intent.EXTRA_SUBJECT, "Kiite Player 调试日志")
            putExtra(android.content.Intent.EXTRA_TEXT, "Kiite Player 调试日志（v" + AppInfo.VERSION_NAME + "）")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(android.content.Intent.createChooser(intent, "分享日志文件"))
    }.onFailure {
        vm.say("没有可用的分享应用：" + (it.message ?: "未知错误"))
    }
}

private fun openGithubBugReport(context: android.content.Context, vm: MainViewModel) {
    val body = buildString {
        appendLine("### 问题描述")
        appendLine("（请描述发生了什么，以及你期望的结果）")
        appendLine()
        appendLine("### 复现步骤")
        appendLine("1. ")
        appendLine("2. ")
        appendLine()
        appendLine("### 环境")
        appendLine("- 应用版本: v" + AppInfo.VERSION_NAME + " (" + AppInfo.VERSION_CODE + ") " + AppInfo.BUILD_TYPE)
        appendLine("- 设备: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
        appendLine("- Android: " + android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ")")
        appendLine("- 语言/地区: " + java.util.Locale.getDefault())
        appendLine()
        appendLine("### 日志")
        appendLine("可在「设置 → 其他 → 调试日志 → 分享日志文件」导出日志后，把文件直接拖到本 Issue 中。")
    }
    val url = AppInfo.REPO_URL + "/issues/new?title=" +
        java.net.URLEncoder.encode("[Bug] ", "UTF-8") + "&body=" + java.net.URLEncoder.encode(body, "UTF-8")
    runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    }.onFailure {
        vm.say("无法打开浏览器：" + url)
    }
}

/** 调试日志：不用连电脑抓 logcat，直接把现场导出成文件发给作者。 */
@Composable
private fun DebugPage(vm: MainViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lines by com.kiite.player.data.AppLog.lines.collectAsStateWithLifecycle()
    SectionCard("调试日志（" + lines.size + " 行）") {
        FieldHint("扫描、DLsite 识别、云端播放、手动分级/标签以及崩溃、主线程卡顿都会记到这里，重启后仍保留。出问题时点「分享日志文件」把文件发给作者即可定位。")
        Spacer(Modifier.height(Spacing.itemGap))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            PrimaryAction(
                text = "分享日志文件",
                icon = Icons.Default.Share,
                onClick = { shareLogFile(context, vm) },
            )
            SecondaryAction(
                text = "复制全部",
                onClick = {
                    copyText(context, "kiite-log", com.kiite.player.data.AppLog.snapshot())
                    vm.say("日志已复制到剪贴板")
                },
            )
            TextAction(
                text = "清空",
                color = MaterialTheme.colorScheme.error,
                onClick = {
                    com.kiite.player.data.AppLog.clear()
                    vm.say("日志已清空")
                },
            )
        }
    }
    Spacer(Modifier.height(Spacing.itemGap))
    SecondaryAction(
        text = "在 GitHub 提交 Issue",
        icon = Icons.Default.BugReport,
        onClick = { openGithubBugReport(context, vm) },
    )
    SectionCard("最近记录（内存里最多 2000 行）") {
        if (lines.isEmpty()) {
            Text("暂无记录", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                lines.takeLast(200).joinToString("\n"),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun AboutPage(vm: MainViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val uriHandler = LocalUriHandler.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    var showChangelog by remember { mutableStateOf(false) }
    if (showChangelog) {
        ChangelogDialog(
            onDismiss = { showChangelog = false },
            onShowTour = {
                showChangelog = false
                vm.replayFeatureTour()
            },
        )
    }
    SectionCard("kiite player") {
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
            contentAlignment = Alignment.Center,
        ) {
            // 白底方图不再通铺整行：裁成 88dp 圆角块，深色页面上是一枚克制的图标而不是白板
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(
                    id = com.kiite.player.R.drawable.kiite_mascot,
                ),
                contentDescription = "看板娘",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .size(SettingsDim.brandIcon)
                    .clip(asmrShape(Radius.xl)),
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Text("作者：" + AppInfo.AUTHOR, style = MaterialTheme.typography.bodyMedium)
        Text(
            "联系作者：" + AppInfo.EMAIL,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "版本：v" + AppInfo.VERSION_NAME + "（" + AppInfo.BUILD_TYPE + "）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { showChangelog = true }) { Text("更新日志") }
        // 引导只看得到一次，但「有哪些能力」这件事随时可能想再看一遍
        TextButton(onClick = { vm.replayOnboarding() }) { Text("功能介绍") }
        TextButton(onClick = { vm.replayFeatureTour() }) { Text("新功能教程") }
        TextButton(onClick = { vm.checkUpdate() }) { Text("检查更新") }
        SwitchRow("启动时不提示更新（仍可手动检查）", settings.noUpdatePrompt, vm::setNoUpdatePrompt)
        TextButton(onClick = { vm.say("邮件地址已复制") ; copyEmail(context) }) { Text("复制联系邮箱") }

        TextButton(onClick = { uriHandler.openUri(AppInfo.REPO_URL) }) { Text("开源页（GitHub）") }
        TextButton(onClick = { openGithubBugReport(context, vm) }) { Text("反馈 Bug（GitHub Issues）") }
        TextButton(onClick = { uriHandler.openUri(AppInfo.BILIBILI_URL) }) {
            Text("B 站主页（UID " + AppInfo.BILIBILI_UID + "）")
        }
        TextButton(onClick = { vm.say("已写入的标签可用任意支持歌词的播放器读取") }) { Text("关于标签兼容性") }
    }
}

// ---------------- 捐赠 --------------

/** 捐赠渠道：一级页只列入口，收款码放在点进来的二级页，按需查看、不会一打开就铺满屏幕。 */
private enum class DonateChannel(
    val title: String,
    val payee: String,
    @androidx.annotation.DrawableRes val imageRes: Int,
    val imageDesc: String,
) {
    ALIPAY("支付宝", "lipal", com.kiite.player.R.drawable.donate_alipay, "支付宝捐赠二维码，收款人 lipal"),
    WECHAT("微信支付", "Gothic Ice(**契)", com.kiite.player.R.drawable.donate_wechat, "微信支付捐赠二维码，收款人 Gothic Ice"),
}

/**
 * 捐赠支持页（一级）：一段实话 + 自愿声明 + 支付宝 / 微信两个入口。
 *
 * 收款码在二级页（[DonateQrDetail]）：不在进入页面时就把两张带个人收款信息的大图糊脸上，
 * 也避免两个长图把页面撑得很长；点对应渠道才展示二维码与扫码说明。
 * 只展示不拉起支付、不做任何跳转：扫描动作在用户的支付 App 里完成，应用不接触支付信息。
 */
@Composable
private fun DonatePage() {
    var channel by remember { mutableStateOf<DonateChannel?>(null) }
    val current = channel
    if (current != null) {
        androidx.activity.compose.BackHandler(enabled = true) { channel = null }
        DonateQrDetail(current) { channel = null }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SectionCard("关于捐赠") {
            Text(
                "作者没生活费了，随便来点呗qwq",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(Spacing.xs))
            FieldHint(
                "Kiite Player 是个人业余维护的免费应用：没有广告，也没有付费功能。如果你用得开心、愿意请作者吃顿饭，可以点下面的渠道随意支持一下。",
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "捐赠完全自愿，不解锁任何功能，也不影响正常使用与后续更新。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionCard("捐赠方式") {
            DonateChannel.values().forEachIndexed { index, ch ->
                if (index > 0) {
                    Spacer(Modifier.height(Spacing.xs))
                    MiuixDivider()
                    Spacer(Modifier.height(Spacing.xs))
                }
                DonateChannelRow(ch) { channel = ch }
            }
        }
    }
}

/** 一级页里的渠道行：图标底块 + 渠道名 + 收款人 + chevron，整行可点。 */
@Composable
private fun DonateChannelRow(channel: DonateChannel, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(asmrShape(Radius.md))
            .clickable(onClick = onClick)
            .heightIn(min = TouchTarget.row)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIconTile(
            icon = Icons.Default.QrCode2,
            size = SettingsDim.box42,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(Spacing.gap14))
        Column(Modifier.weight(1f)) {
            Text(channel.title, style = MaterialTheme.typography.titleSmall)
            Text(
                "收款人 " + channel.payee + " · 查看收款码",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 捐赠二级页：单张收款码（保持比例、带可读描述）+ 收款人 + 扫码说明 + 返回入口。 */
@Composable
private fun DonateQrDetail(channel: DonateChannel, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(asmrShape(Radius.md))
                .clickable(onClick = onBack)
                .heightIn(min = TouchTarget.min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(Spacing.xs))
            Text(
                "返回捐赠方式",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionCard(channel.title) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = channel.imageRes),
                contentDescription = channel.imageDesc,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = DonateDim.qrMaxHeight)
                    .clip(asmrShape(Radius.lg)),
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(
                channel.title + " 扫码 · " + channel.payee,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionCard("怎么扫") {
            Text(
                "在另一台设备上用" + channel.title + "「扫一扫」对准上面的收款码；只有一台设备时，可以先截图保存到相册，再从相册里识别二维码。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------- 通用组件 ----------------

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
private fun SectionCard(title: String, content: @Composable () -> Unit) {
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

/** 卡片里的**字段标签**：比正文低一档、比说明高一档，颜色用正文色（说明才用灰）。 */
@Composable
private fun FieldLabel(text: String) {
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
private fun FieldHint(text: String) {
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
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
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
private fun LabeledSlider(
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
private fun SystemCompatPage(vm: MainViewModel) {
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
private fun DonatePreviewBox(content: @Composable () -> Unit) {
    Box(Modifier.padding(Spacing.md)) { content() }
}

@Preview(name = "捐赠支持 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, heightDp = 720)
@Composable
private fun DonatePagePreviewLight() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) {
        AsmrMiuixTheme {
            DonatePreviewBox { DonatePage() }
        }
    }
}

@Preview(name = "捐赠支持 · 深色", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360, heightDp = 720)
@Composable
private fun DonatePagePreviewDark() {
    AsmrTheme(themeMode = ThemeMode.DARK) {
        AsmrMiuixTheme {
            DonatePreviewBox { DonatePage() }
        }
    }
}

@Preview(name = "捐赠支持 · 大字体", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, heightDp = 820, fontScale = 1.3f)
@Composable
private fun DonatePagePreviewLarge() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) {
        AsmrMiuixTheme {
            DonatePreviewBox { DonatePage() }
        }
    }
}

@Preview(name = "捐赠收款码 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, heightDp = 760)
@Composable
private fun DonateQrPreviewLight() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) {
        AsmrMiuixTheme {
            DonatePreviewBox { DonateQrDetail(DonateChannel.ALIPAY) {} }
        }
    }
}

@Preview(name = "捐赠收款码 · 深色大字体", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360, heightDp = 860, fontScale = 1.3f)
@Composable
private fun DonateQrPreviewDark() {
    AsmrTheme(themeMode = ThemeMode.DARK) {
        AsmrMiuixTheme {
            DonatePreviewBox { DonateQrDetail(DonateChannel.WECHAT) {} }
        }
    }
}
