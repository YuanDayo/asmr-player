package com.kiite.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.components.EmptyState
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.core.Bookmark
import com.kiite.player.core.HistoryMath
import com.kiite.player.core.HistoryRecord
import com.kiite.player.core.ScanResult
import com.kiite.player.data.AppSettings
import com.kiite.player.ui.theme.AccentFill
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.LocalBottomBarInset
import com.kiite.player.ui.theme.LocalTabReselect
import com.kiite.player.ui.theme.LocalTopBarMetrics
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Stroke
import com.kiite.player.ui.theme.pagePushIn
import com.kiite.player.ui.theme.pagePushOut
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * 首页：和曲库、设置同级的新标签页。
 *
 * 版式对齐参考图（Aura Player 首页）：
 * 应用名 + 欢迎行 → 2×2 快捷入口 → 最近在听 → 统计 → 建议 → 社团/声优 → 目标。
 *
 * 这里是**入口页**，不是展示页：每个可点的东西都必须落到一个真实页面或一次真实播放
 * （历史页 / 统计页 / 曲库带条件 / 播放 / 设置子页），不留「按下去什么都不发生」的卡片。
 */
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenSettings: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenProfile: () -> Unit = onOpenSettings,
    onOpenDlsiteLogin: () -> Unit = onOpenSettings,
    /**
     * 首页二级页（历史 / 统计 / 已购作品）打开时上报整屏覆盖。
     *
     * 这些页面是整屏滚动内容：悬浮迷你条 + 导航胶囊压在上面会盖住统计柱图这类
     * 「必须整块读完」的图表（截图里收听时段柱图被迷你条切掉一截）。打开期间
     * 收起全局悬浮栏与顶栏，返回时原样恢复；和曲库作品详情 / WebView 同一套机制。
     */
    onOverlayChange: (Boolean) -> Unit = {},
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val displayMode = com.kiite.player.core.DisplayMode.of(settings.displayMode)
    val restrictedMode by vm.restrictedMode.collectAsStateWithLifecycle()
    val restrictedCtx = androidx.compose.ui.platform.LocalContext.current
    val scan by vm.scan.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val purchases by vm.purchases.collectAsStateWithLifecycle()
    val ignoredScripts by vm.ignoredScriptTracks.collectAsStateWithLifecycle()
    val coverage by vm.coverage.collectAsStateWithLifecycle()
    val downloads by vm.downloadTasks.collectAsStateWithLifecycle()
    val aiQueue by vm.aiQueue.collectAsStateWithLifecycle()
    val aiStatus by vm.aiTask.collectAsStateWithLifecycle()
    val scriptUi by vm.script.collectAsStateWithLifecycle()
    val currentTrack by vm.currentTrack.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    var showBookmarks by remember { mutableStateOf(false) }
    var scriptWizardOpen by remember { mutableStateOf(false) }
    // 首页内的二级页（整屏盖上来，返回键回首页）：
    // 历史 / 统计 / 已购作品都属于「首页这一支」，不值得单独占一个底部标签。
    var subPage by remember { mutableStateOf<HomeSubPage?>(null) }
    // 云端二级页统一走 CloudNavHost：收藏 / 详情 / 官方页 / 文件选择是显式栈，
    // 返回只弹栈顶，收藏中心的 tab 与滚动位置保留。
    val cloudNav = rememberCloudNavState()
    // 二级页 / 云端覆盖页打开期间让全局悬浮栏与顶栏让位
    LaunchedEffect(subPage, cloudNav.stack) {
        onOverlayChange(subPage != null || cloudNav.isOpen)
    }
    DisposableEffect(Unit) { onDispose { onOverlayChange(false) } }
    // 「建议」换一批：只改本地种子重新洗牌，不写盘
    var suggestSeed by remember { mutableIntStateOf(0) }

    val listState = rememberLazyListState()
    TrackScroll(listState)
    // 重复点「首页」才回顶部/退二级页。计数是全局的，首次组合可能已经不是 0，
    // 所以只对「这次真的变了」反应，否则一进首页就把二级页状态清掉。
    val tabReselect = LocalTabReselect.current
    var seenReselect by remember { mutableIntStateOf(tabReselect) }
    LaunchedEffect(tabReselect) {
        if (tabReselect == seenReselect) return@LaunchedEffect
        seenReselect = tabReselect
        if (subPage != null || cloudNav.isOpen) {
            subPage = null
            cloudNav.clear()
        } else if (showBookmarks) {
            showBookmarks = false
        } else {
            listState.animateScrollToItem(0)
        }
    }

    val records = history.records.sortedByDescending { it.lastPlayedAtMs }
    val recent = records.firstOrNull()
    // 最近那集可能已经被删了：先算出来，卡片上直接标「文件已失效」，别让用户点了没反应。
    // 用 trackPath 当 key：records 每次重组都是新列表，拿它当 key 会变成「每次重组都查一次文件」
    val recentAvailable = remember(recent?.trackPath) {
        recent == null || recent.trackPath !in vm.unavailablePaths(listOf(recent.trackPath))
    }
    val listenedProjects = records.map { it.projectPath }.filter { it.isNotBlank() }.distinct().size
    val todayMinutes = HistoryMath.todayMs(history.dailyListenedMs, System.currentTimeMillis()) / 60_000L
    val goal = settings.dailyGoalMinutes.coerceAtLeast(5)
    // 社团 / 声优要遍历整个曲库：只在扫描结果变化时算一次，不要每次重组都跑
    val circles = remember(scan) { vm.knownCircles().filter { it.isNotBlank() }.distinct().take(6) }
    val voiceActors = remember(scan) { vm.knownVoiceActors().filter { it.isNotBlank() }.distinct().take(6) }
    val people = remember(circles, voiceActors) { circles.map { it to true } + voiceActors.map { it to false } }
    // 建议区同样受「隐藏 R18」约束：过滤必须发生在 shuffled().take(8) **之前**，
    // 否则先抽满 8 个再滤，屏幕上会只剩三四个。
    val suggestProjects = remember(scan, suggestSeed, settings.hideR18) {
        scan?.projects.orEmpty()
            .filterNot { vm.shouldHideR18(it) }
            .shuffled()
            .take(8)
    }

    // 所有「去曲库」的入口都从这里走：带上这次的条件，曲库消费一次就清掉
    val openLibraryWith: (LibraryIntent) -> Unit = { intent ->
        vm.requestLibrary(intent)
        onOpenLibrary()
    }
    // 随机播放只出迷你条（不弹半屏），播不了就明确告诉用户缺什么
    val playRandom: () -> Unit = {
        if (scan?.tracks.isNullOrEmpty()) {
            vm.say("曲库里还没有音频，先去曲库选个目录")
        } else {
            vm.playRandom()
        }
    }

    BackHandler(enabled = subPage != null) { subPage = null }

    // 状态条点进来的台本匹配向导：未匹配列表 → 候选项 → 采用 / 套用 / 忽略
    if (scriptWizardOpen) {
        ScriptReportDialog(
            vm = vm,
            projects = scan?.projects.orEmpty(),
            tracksOf = { vm.tracksOfProject(it) },
            onPickTrack = {
                scriptWizardOpen = false
                onOpenLibrary()
            },
            onDismiss = { scriptWizardOpen = false },
        )
    }

    if (cloudNav.isOpen) {
        CloudNavHost(
            vm = vm,
            nav = cloudNav,
            onOpenCloudSearch = { source, query ->
                cloudNav.clear()
                openLibraryWith(LibraryIntent(source = source, query = query, resetFilters = true))
            },
        )
        return
    }
    if (showBookmarks) {
        BookmarksPanel(vm = vm, onDismiss = { showBookmarks = false })
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.md,
                end = Spacing.md,
                top = LocalTopBarMetrics.current.total + Spacing.md,
                bottom = LocalBottomBarInset.current + Spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.itemGap),
        ) {
            if (restrictedMode) {
                item(key = "restricted_banner") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.md)
                            .clip(asmrShape(Radius.md))
                            .background(asmrRowColor())
                            .then(asmrBorder(asmrShape(Radius.md)))
                            .padding(horizontal = Spacing.gap14, vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("受限模式", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "在线浏览、收藏、账号与设置可用；本地曲库、扫描与下载落盘需授权。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(Spacing.sm))
                        TextAction(
                            text = "去授权",
                            onClick = { com.kiite.player.util.Permissions.requestAllFilesAccess(restrictedCtx) },
                        )
                    }
                }
            }

            item(key = "header") {
                HomeHeader(
                    settings = settings,
                    onOpenSettings = onOpenSettings,
                    onOpenProfile = onOpenProfile,
                )
            }

            if (displayMode == com.kiite.player.core.DisplayMode.ONLINE) {
                item(key = "online-discover") {
                    TapCard(onClick = { cloudNav.openDiscover() }) {
                        Row(
                            Modifier.fillMaxWidth().padding(Spacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.Cloud,
                                null,
                                Modifier.size(IconSize.md),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(Spacing.sm))
                            Column(Modifier.weight(1f)) {
                                Text("云端发现", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "DLsite / kikoeru 热门与来源 · 在线搜索",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item(key = "online-search") {
                    TapCard(onClick = {
                        openLibraryWith(LibraryIntent(source = "asmrone", resetFilters = true))
                    }) {
                        Row(
                            Modifier.fillMaxWidth().padding(Spacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.Search,
                                null,
                                Modifier.size(IconSize.md),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(Spacing.sm))
                            Column(Modifier.weight(1f)) {
                                Text("搜索在线内容", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "按作品名 / RJ 编号搜 DLsite 与 kikoeru",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 扫描 / 匹配状态条：替代原来一闪而过的「扫描完成」Toast，未匹配数是可点的
            val matchedCount = coverage.values.count { it.available }
            val unmatchedCount = coverage.count { (key, state) -> state.missing && key !in ignoredScripts }
            if (unmatchedCount > 0 && displayMode != com.kiite.player.core.DisplayMode.ONLINE) {
                item(key = "scan-status") {
                    TapCard(onClick = { scriptWizardOpen = true }) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.gap10),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    (scan?.tracks?.size ?: 0).toString() + " 首音频 · " +
                                        matchedCount + " 已匹配",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "还有 " + unmatchedCount + " 首未匹配台本",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                "去匹配",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            // 首屏主角：继续收听那一张（封面 / 进度 / 当前台本句预览）
            if (displayMode != com.kiite.player.core.DisplayMode.ONLINE) item(key = "recent") {
                RecentCard(
                    record = recent,
                    available = recentAvailable,
                    cover = recent?.let { coverOf(vm, scan, it) },
                    // 只有最近那集正是当前载入的曲目时才有「现在的台本」
                    sentence = recent?.let { r ->
                        if (currentTrack?.path == r.trackPath) {
                            com.kiite.player.domain.ScriptStatus.currentLineText(scriptUi.parsed, r.positionMs)
                        } else {
                            null
                        }
                    },
                    onContinue = { recent?.let { vm.continueFromHistory(it) } },
                    onMore = { subPage = HomeSubPage.HISTORY },
                )
            }

            val running = downloads.filter { it.active }
            if (running.isNotEmpty()) item(key = "active-downloads") {
                com.kiite.player.ui.components.TextAction(text = "下载管理 · ${running.size} 项 · ${running.first().title}",
                    onClick = { vm.openDownloads(running.first().id) })
            }
            val activeAi = aiQueue.count { it.isActive }
            if (activeAi > 0) item(key = "active-ai") {
                com.kiite.player.ui.components.TextAction(text = "AI 任务 · $activeAi 项 · ${aiStatus.stageLabel}",
                    onClick = vm::requestOpenAiSettings)
            }
            // 书签区：首页除了「继续收听」也能直接回到标过的句子 / 时间点
            if (displayMode != com.kiite.player.core.DisplayMode.ONLINE) item(key = "bookmarks") {
                HomeBookmarkSection(
                    bookmarks = bookmarks,
                    onOpen = { bm -> vm.openBookmark(bm) },
                    onAll = { showBookmarks = true },
                )
            }

            // 四个本地快捷入口压成一行横向胶囊，不再和主角卡抢同一档视觉权重
            if (displayMode != com.kiite.player.core.DisplayMode.ONLINE) item(key = "quick") {
                QuickActions(
                    // 最近播放 = 一集一集接着听，落点是播放历史，而不是「曲库换了排序」
                    onRecent = { subPage = HomeSubPage.HISTORY },
                    onRecentAdded = {
                        openLibraryWith(LibraryIntent(sortMode = "recent", asc = false, resetFilters = true))
                    },
                    onMostPlayed = {
                        openLibraryWith(LibraryIntent(sortMode = "plays", asc = false, resetFilters = true))
                    },
                    onShuffle = playRandom,
                )
            }



            // 累计收听 / 收听时长缩成一行克制统计，点击进统计页
            if (displayMode != com.kiite.player.core.DisplayMode.ONLINE) item(key = "stats") {
                TapCard(onClick = { subPage = HomeSubPage.STATS }) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.gap10),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "累计收听 " + listenedProjects + " 部 · 收听时长 " +
                                HistoryMath.formatDuration(history.totalListenedMs) +
                                " · 今日 " + todayMinutes + "/" + goal + " 分",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            "查看统计",
                            Modifier.size(IconSize.sm),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (displayMode != com.kiite.player.core.DisplayMode.ONLINE) item(key = "suggest") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "建议",
                            // 和本页另一处小标题「最近在听」同一档：14sp / SemiBold / 灰。
                            // 以前这里是 titleSmall + Bold + 近黑，旁边却是 12sp 灰 —— 同一个页面
                            // 两个小标题两种调子，读起来像「建议」比「最近在听」高一级。
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                suggestSeed++
                                vm.say("已换一批建议")
                            },
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                "换一批",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    if (scan?.projects.isNullOrEmpty()) {
                        EmptySuggestionCard(onOpenLibrary = onOpenLibrary)
                    } else {
                        ShuffleSuggestionCard(onPlay = playRandom)
                        if (suggestProjects.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.md))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                                items(suggestProjects, key = { it.path }) { project ->
                                    val cover = project.coverPath ?: vm.dlsiteCoverOf(project.path)
                                    Column(
                                        Modifier
                                            .width(HomeDim.stripCover)
                                            .clip(asmrShape(Radius.lg))
                                            .clickable(role = Role.Button) {
                                                // 点封面直接进这部作品的详情（顺带清掉上一轮筛选，保证它确实在列表里）
                                                openLibraryWith(
                                                    LibraryIntent(
                                                        projectPath = project.path,
                                                        resetFilters = true,
                                                    ),
                                                )
                                            },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        HomeCover(cover, HomeDim.stripCover, Radius.lg)
                                        Spacer(Modifier.height(Spacing.xs))
                                        Text(
                                            project.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (people.isNotEmpty() && displayMode != com.kiite.player.core.DisplayMode.ONLINE) {
                item(key = "people") {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "社团 / 声优",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "点一个筛选曲库",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            items(people) { person ->
                                AsmrFilterChip(
                                    selected = false,
                                    onClick = {
                                        // 带条件进曲库：落地后筛选行里会出现「社团 · X」标签，可一键撤掉
                                        openLibraryWith(
                                            if (person.second) {
                                                LibraryIntent(circle = person.first, resetFilters = true)
                                            } else {
                                                LibraryIntent(voiceActor = person.first, resetFilters = true)
                                            },
                                        )
                                    },
                                    label = {
                                        Text(person.first, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (displayMode != com.kiite.player.core.DisplayMode.ONLINE) item(key = "goal") {
                AsmrCard {
                    Row(
                        Modifier.fillMaxWidth().padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(HomeDim.goalRing), contentAlignment = Alignment.Center) {
                            // 今日目标进度环：带 progress 的确定进度可视化，不是加载转圈
                            CircularProgressIndicator(
                                progress = { (todayMinutes.toFloat() / goal).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxSize(),
                                strokeWidth = HomeDim.ringStroke,
                            )
                            Text(
                                todayMinutes.toString() + " / " + goal,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(Spacing.lg))
                        Column(Modifier.weight(1f)) {
                            Text("今日收听目标", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "今天已听 " + todayMinutes + " 分钟，目标 " + goal + " 分钟",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { vm.setDailyGoal(goal - 5) }) { Text("−5") }
                                Text(
                                    "目标 " + goal + " 分钟",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(onClick = { vm.setDailyGoal(goal + 5) }) { Text("+5") }
                                TextButton(onClick = { subPage = HomeSubPage.STATS }) { Text("统计") }
                            }
                        }
                    }
                }
            }


        }

        // 二级页盖在主页之上，主页**留在底层不动**（不卸载，滚动位置与已加载的数据都还在）。
        // 以前这里是 `when (subPage)` 硬切：点一下整页内容一帧换掉，像被吞了。
        // 现在只让「二级页这一层」动：进场从右侧推入、退场推回右侧，主页不参与位移
        // （两层同时动会互相错位，见 MotionTransitions 里 tabTransition 的注释）。
        // 动效直接用曲库二级页那套 pagePushIn / pagePushOut，两个位置的手感一致。
        AnimatedContent(
            targetState = subPage,
            transitionSpec = {
                if (targetState == null) {
                    // 回主页：二级页推回右侧，主页原地露出（不给主页做进场，避免"再淡入一次"）
                    EnterTransition.None togetherWith pagePushOut()
                } else {
                    pagePushIn() togetherWith ExitTransition.None
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "homeSubPage",
        ) { page ->
            // 两个状态都包一层满屏 Box：AnimatedContent 默认会补间容器尺寸，
            // null 那一侧若量成 0×0，退场中的二级页会被挤扁。
            Box(Modifier.fillMaxSize()) {
                when (page) {
                    HomeSubPage.HISTORY -> HomeHistoryPage(vm) { subPage = null }
                    HomeSubPage.STATS -> HomeStatsPage(vm) { subPage = null }
                    HomeSubPage.PURCHASES -> PurchasesPage(vm, onBack = { subPage = null }, onOpenDlsiteLogin = onOpenDlsiteLogin)
                    null -> Unit
                }
            }
        }
    }
}

/** 首页内可以整屏打开的二级页。 */
internal enum class HomeSubPage { HISTORY, STATS, PURCHASES }

/**
 * 可点卡片：按下时卡片轻微「陷一下」，涟漪画在卡面之上。
 *
 * 之前首页的卡片是纯排版（`Card { Row { ... } }`），手指按下去没有任何响应，
 * 用户分不清「这里不能点」和「点了但没反应」。凡是可点的位置都走这个容器。
 */
@Composable
internal fun TapCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 和曲库作品卡同一套材质：同一个行卡底色 + Miuix 自己的 Sink 按压反馈。
    // 以前是「玻璃卡 + 自绘缩放 + 涟漪」，曲库是「行卡 + Sink」——
    // 两页按下去的手感与卡面都不一样，这才是「风格不统一」最直观的地方。
    MiuixCard(
        modifier = modifier,
        color = asmrRowColor(),
        cornerRadius = Radius.lg,
        // 各卡片自己带内边距（快捷入口、建议卡的内边距都不一样），容器不再加
        insideMargin = PaddingValues(0.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onClick,
    ) {
        content()
    }
}

/** 应用名 + 欢迎行 + 头像（点进个人资料）+ 右上设置入口。 */
@Composable
internal fun HomeHeader(
    settings: AppSettings,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // 标题与欢迎行整块可点：个人资料（昵称 / 头像）就在设置里，不用绕一圈
        Row(
            Modifier
                .weight(1f)
                .clip(asmrShape(Radius.md))
                .clickable(role = Role.Button, onClick = onOpenProfile)
                .padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = com.kiite.player.R.drawable.kiite_logo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(HomeDim.logo).clip(asmrShape(Radius.sm)),
            )
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    "Kiite Player",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "欢迎，" + settings.nickname.ifBlank { "本地听众" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (settings.avatarPath != null && File(settings.avatarPath).exists()) {
                Spacer(Modifier.width(Spacing.sm))
                AsyncImage(
                    model = File(settings.avatarPath),
                    contentDescription = "个人资料",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(HomeDim.avatar).clip(CircleShape),
                )
            }
        }
        IconButton(onClick = onOpenSettings) {
            Icon(Icons.Default.Settings, "设置", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun QuickActions(
    onRecent: () -> Unit,
    onRecentAdded: () -> Unit,
    onMostPlayed: () -> Unit,
    onShuffle: () -> Unit,
) {
    // 一行四格的横向胶囊：图标 + 小字，和首屏主角卡拉开层级
    AsmrCard {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuickPill("最近播放", Icons.Default.History, Modifier.weight(1f), onRecent)
            QuickPill("最近添加", Icons.AutoMirrored.Filled.PlaylistAdd, Modifier.weight(1f), onRecentAdded)
            QuickPill("最常播放", Icons.Default.TrendingUp, Modifier.weight(1f), onMostPlayed)
            QuickPill("随机", Icons.Default.Shuffle, Modifier.weight(1f), onShuffle)
        }
    }
}

@Composable
internal fun QuickPill(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(asmrShape(Radius.pill))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(IconSize.md), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(Spacing.xxs))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/** 首页书签区：最近 3 条书签一键续播，全部书签进「书签与历史」面板。 */
@Composable
internal fun HomeBookmarkSection(
    bookmarks: List<Bookmark>,
    onOpen: (Bookmark) -> Unit,
    onAll: () -> Unit,
) {
    val recent = remember(bookmarks) { bookmarks.sortedByDescending { it.createdAtMs }.take(3) }
    Column {
        Row(
            Modifier.fillMaxWidth().padding(bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (bookmarks.isEmpty()) "书签" else "书签 " + bookmarks.size,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (bookmarks.isNotEmpty()) {
                TextAction(text = "查看全部", onClick = onAll)
            }
        }
        if (bookmarks.isEmpty()) {
            TapCard(onClick = onAll) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.gap10),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Bookmark,
                        null,
                        Modifier.size(IconSize.md),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Column(Modifier.weight(1f)) {
                        Text("还没有书签", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "在播放页标下喜欢的句子或时间点，之后从这里直接回到那一段",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            AsmrCard {
                Column(Modifier.fillMaxWidth()) {
                    recent.forEachIndexed { index, bm ->
                        HomeBookmarkRow(bookmark = bm, onClick = { onOpen(bm) })
                        if (index != recent.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = Spacing.lg),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeBookmarkRow(bookmark: Bookmark, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = Spacing.lg, vertical = Spacing.gap10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(asmrShape(Radius.xs))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = AccentFill.tile))
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        ) {
            Text(
                clockOf(bookmark.positionMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                bookmark.projectName.ifBlank { bookmark.trackName }.ifBlank { "书签" },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = bookmark.note.ifBlank { bookmark.lineText }.ifBlank {
                if (bookmark.isLine) "第 " + (bookmark.lineIndex + 1) + " 句" else "无备注"
            }
            Text(
                listOfNotNull(bookmark.tag.takeIf { it.isNotBlank() }, detail).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.Default.PlayArrow,
            "从书签继续播放",
            Modifier.size(IconSize.sm),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * DLsite / kikoeru 两个在线来源入口。
 *
 * 落点都是曲库的独立搜索页，并把来源预选到对应站点（见 LibraryIntent.source）：
 * 这两个站没有「首页」可浏览，只能按作品名 / 编号搜，所以入口必须直接送到能搜的地方，
 * 而不是一个空列表。
 */
@Composable
internal fun SourcesSection(onOpenDlsite: () -> Unit, onOpenAsmrOne: () -> Unit) {
    AsmrCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm)) {
            Row(
                Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.CloudDownload,
                    null,
                    Modifier.size(IconSize.sm),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(Spacing.xs))
                Text(
                    "发现与下载",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SourceRow(
                title = "DLsite",
                subtitle = "已购作品 · 在线搜索",
                icon = Icons.Default.ShoppingBag,
                onClick = onOpenDlsite,
            )
            SourceRow(
                title = "asmr.one",
                subtitle = "免费资源站 · 在线搜索",
                icon = Icons.Default.CloudDownload,
                onClick = onOpenAsmrOne,
            )
        }
    }
}

@Composable
internal fun SourceRow(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(asmrShape(Radius.md))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(IconSize.md), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(Spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            null,
            Modifier.size(IconSize.sm),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 「继续收听」大卡：封面、进度、当前台本句预览；点整块接着上次的位置继续听。 */
@Composable
internal fun RecentCard(
    record: HistoryRecord?,
    available: Boolean,
    cover: String?,
    sentence: String?,
    onContinue: () -> Unit,
    onMore: () -> Unit,
) {
    AsmrCard {
        Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "继续收听",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (record != null) {
                    TextButton(onClick = onMore) { Text("全部") }
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            if (record == null) {
                Text(
                    "还没有播放记录，去曲库挑一部开始吧。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(asmrShape(Radius.md))
                        .clickable(enabled = available, role = Role.Button, onClick = onContinue)
                        .padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HomeCover(cover, HomeDim.heroCover, Radius.lg)
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            record.projectName.ifBlank { record.trackName },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            record.trackName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        if (available) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(Stroke.thin)
                                    .clip(asmrShape(Radius.pill))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(record.progress.coerceIn(0f, 1f))
                                        .height(Stroke.thin)
                                        .clip(asmrShape(Radius.pill))
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                            }
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                (record.progress * 100f).toInt().toString() + "% · " +
                                    HistoryMath.relativeTime(System.currentTimeMillis(), record.lastPlayedAtMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                        } else {
                            Text(
                                "文件已失效，去曲库重新扫描",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                            )
                        }
                    }
                    if (available) {
                        Spacer(Modifier.width(Spacing.sm))
                        Box(
                            Modifier
                                .size(HomeDim.playButton)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                "继续播放",
                                Modifier.size(IconSize.lg),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
                if (available && !sentence.isNullOrBlank()) {
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        "“" + sentence + "”",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 「建议」里的随机混播大卡：**点了真的开始播**，不再只把用户送到曲库。 */
@Composable
internal fun ShuffleSuggestionCard(onPlay: () -> Unit) {
    // 同样走 Miuix 卡片：它是一张「强调色底的卡」，不是另一种材质
    MiuixCard(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primary.copy(alpha = AccentFill.block),
        cornerRadius = Radius.lg,
        insideMargin = PaddingValues(0.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onPlay,
    ) {
        Box(Modifier.fillMaxWidth().padding(Spacing.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Shuffle, null, Modifier.size(IconSize.lg), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(Spacing.md))
            Column {
                Text("随机混播", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(
                    "从曲库里随机挑，一口气听下去",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        }
    }
}

/** 曲库还空着时的建议位：给出唯一能推进的动作，而不是一张点不动的空卡片。 */
@Composable
internal fun EmptySuggestionCard(onOpenLibrary: () -> Unit) {
    TapCard(onClick = onOpenLibrary) {
        Row(Modifier.fillMaxWidth().padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.LibraryMusic,
                null,
                Modifier.size(IconSize.lg),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text("曲库还是空的", style = MaterialTheme.typography.titleMedium)
                Text(
                    "去曲库选一个装着 ASMR 作品的文件夹，建议就会出现在这里",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun HomeCover(path: String?, size: Dp, radius: Dp = Radius.md) {
    Box(
        Modifier
            .size(size)
            .clip(asmrShape(radius))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (path != null && File(path).exists()) {
            AsyncImage(
                model = File(path),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(Icons.Default.LibraryMusic, null, Modifier.size(IconSize.lg))
        }
    }
}

internal fun coverOf(vm: MainViewModel, scan: ScanResult?, r: HistoryRecord): String? {
    val project = scan?.projects?.firstOrNull { it.path == r.projectPath } ?: return null
    return project.coverPath ?: vm.dlsiteCoverOf(r.projectPath)
}

@Composable
internal fun HomeStatCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    TapCard(onClick = onClick, modifier = modifier) {
        Row(
            Modifier.fillMaxWidth().padding(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                "查看统计",
                Modifier.size(IconSize.sm),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 首页本地尺寸。 */
internal object HomeDim {
    val logo = 28.dp
    val avatar = 34.dp
    val recentCover = 64.dp
    val heroCover = 92.dp
    val playButton = 44.dp
    val stripCover = 72.dp
    val goalRing = 88.dp
    val ringStroke = 8.dp
    val chart = 120.dp
}
