package com.kiite.player.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
 * 应用名 + 欢迎行 → 2×2 快捷入口 → 最近在听 → 统计 → 建议 → 热门社团/声优 → 目标 → 备份。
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
    val scan by vm.scan.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val restoredWorks by vm.restoredWorks.collectAsStateWithLifecycle()
    val purchases by vm.purchases.collectAsStateWithLifecycle()
    val ignoredScripts by vm.ignoredScriptTracks.collectAsStateWithLifecycle()
    val scriptUi by vm.script.collectAsStateWithLifecycle()
    val currentTrack by vm.currentTrack.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    var showBookmarks by remember { mutableStateOf(false) }
    var scriptWizardOpen by remember { mutableStateOf(false) }
    var confirmExport by remember { mutableStateOf(false) }
    var exportWithCredentials by remember { mutableStateOf(false) }
    // 首页内的二级页（整屏盖上来，返回键回首页）：
    // 历史 / 统计 / 已购作品都属于「首页这一支」，不值得单独占一个底部标签。
    var subPage by remember { mutableStateOf<HomeSubPage?>(null) }
    var cloudFavoritesOpen by remember { mutableStateOf(false) }
    var cloudAsmrDetail by remember { mutableStateOf<Long?>(null) }
    var cloudDlsiteDetail by remember { mutableStateOf<String?>(null) }
    val cloudCtx = androidx.compose.ui.platform.LocalContext.current
    // 二级页 / 云端覆盖页打开期间让全局悬浮栏与顶栏让位
    LaunchedEffect(subPage, cloudFavoritesOpen, cloudAsmrDetail, cloudDlsiteDetail) {
        onOverlayChange(
            subPage != null || cloudFavoritesOpen ||
                cloudAsmrDetail != null || cloudDlsiteDetail != null,
        )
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
        if (subPage != null || cloudFavoritesOpen || cloudAsmrDetail != null || cloudDlsiteDetail != null) {
            subPage = null
            cloudFavoritesOpen = false
            cloudAsmrDetail = null
            cloudDlsiteDetail = null
        } else if (showBookmarks) {
            showBookmarks = false
        } else {
            listState.animateScrollToItem(0)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) vm.exportBackup(uri, exportWithCredentials) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.prepareBackupImport(uri)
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

    if (confirmExport) {
        BackupExportConfirmDialog(
            onDismiss = { confirmExport = false },
            onConfirm = { includeCredentials ->
                confirmExport = false
                exportWithCredentials = includeCredentials
                exportLauncher.launch("kiite-backup.json")
            },
        )
    }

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

    cloudAsmrDetail?.let { id ->
        CloudWorkDetailScreen(
            vm = vm,
            source = com.kiite.player.core.CloudSource.ASMR_ONE,
            id = id.toString(),
            onBack = { cloudAsmrDetail = null },
        )
        return
    }
    cloudDlsiteDetail?.let { code ->
        CloudWorkDetailScreen(
            vm = vm,
            source = com.kiite.player.core.CloudSource.DLSITE,
            id = code,
            onBack = { cloudDlsiteDetail = null },
            onOpenDlsiteWeb = { _, url ->
                runCatching {
                    cloudCtx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                }.onFailure { vm.say("无法打开浏览器：" + url) }
            },
        )
        return
    }
    if (cloudFavoritesOpen) {
        CloudFavoritesScreen(
            vm = vm,
            onBack = { cloudFavoritesOpen = false },
            onOpenAsmrDetail = { cloudAsmrDetail = it },
            onOpenDlsiteDetail = { cloudDlsiteDetail = it },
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
            item(key = "header") {
                HomeHeader(
                    settings = settings,
                    onOpenSettings = onOpenSettings,
                    onOpenProfile = onOpenProfile,
                )
            }

            // 扫描 / 匹配状态条：替代原来一闪而过的「扫描完成」Toast，未匹配数是可点的
            val matchedCount = scan?.tracks?.count { it.hasScript } ?: 0
            val unmatchedCount = scan?.tracks?.count { !it.hasScript && it.path !in ignoredScripts } ?: 0
            if (unmatchedCount > 0) {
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
            item(key = "recent") {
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

            // 书签区：首页除了「继续收听」也能直接回到标过的句子 / 时间点
            item(key = "bookmarks") {
                HomeBookmarkSection(
                    bookmarks = bookmarks,
                    onOpen = { bm -> vm.openBookmark(bm) },
                    onAll = { showBookmarks = true },
                )
            }

            // 四个本地快捷入口压成一行横向胶囊，不再和主角卡抢同一档视觉权重
            item(key = "quick") {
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

            item(key = "cloud_discover") {
                CloudDiscoverSection(
                    vm = vm,
                    onOpenExplore = { source ->
                        openLibraryWith(
                            LibraryIntent(
                                source = if (source == com.kiite.player.core.CloudSource.ASMR_ONE) "asmrone" else "dlsite",
                                resetFilters = true,
                            ),
                        )
                    },
                    onOpenFavorites = { cloudFavoritesOpen = true },
                    onOpenAsmrDetail = { cloudAsmrDetail = it },
                    onOpenDlsiteDetail = { cloudDlsiteDetail = it },
                )
            }

            item(key = "sources") {
                // DLsite 与 asmr.one 合并成「发现与下载」区域，降权为列表行而不是大卡
                SourcesSection(
                    onOpenDlsite = { openLibraryWith(LibraryIntent(source = "dlsite", resetFilters = true)) },
                    onOpenAsmrOne = { openLibraryWith(LibraryIntent(source = "asmrone", resetFilters = true)) },
                )
            }

            // 累计收听 / 收听时长缩成一行克制统计，点击进统计页
            item(key = "stats") {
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

            item(key = "suggest") {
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

            if (people.isNotEmpty()) {
                item(key = "people") {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "热门社团 / 声优",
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

            item(key = "goal") {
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

            item(key = "purchases") {
                TapCard(onClick = { subPage = HomeSubPage.PURCHASES }) {
                    Row(
                        Modifier.fillMaxWidth().padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.ShoppingCart,
                            null,
                            Modifier.size(IconSize.md),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Column(Modifier.weight(1f)) {
                            Text("已购作品", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (purchases.isEmpty()) "DLsite 已购作品会集中显示在这里"
                                else "共 " + purchases.size + " 部，点开查看与下载",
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

            item(key = "backup") {
                AsmrCard {
                    Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Save,
                                null,
                                Modifier.size(IconSize.md),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(Spacing.sm))
                            Text("备份与恢复", style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            "把设置、本地数据与作品清单存成本地文件；换机或清数据后导入恢复。默认不含登录状态。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { confirmExport = true }) { Text("导出") }
                            TextButton(onClick = {
                                    importLauncher.launch(
                                        arrayOf("application/json", "text/plain", "application/octet-stream"),
                                    )
                                }) { Text("导入") }
                            if (restoredWorks.isNotEmpty()) {
                                TextButton(onClick = { vm.startRecoveryDownload() }) { Text("批量补下") }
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
private enum class HomeSubPage { HISTORY, STATS, PURCHASES }

/**
 * 可点卡片：按下时卡片轻微「陷一下」，涟漪画在卡面之上。
 *
 * 之前首页的卡片是纯排版（`Card { Row { ... } }`），手指按下去没有任何响应，
 * 用户分不清「这里不能点」和「点了但没反应」。凡是可点的位置都走这个容器。
 */
@Composable
private fun TapCard(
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
private fun HomeHeader(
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
private fun QuickActions(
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
private fun QuickPill(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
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
private fun HomeBookmarkSection(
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
private fun HomeBookmarkRow(bookmark: Bookmark, onClick: () -> Unit) {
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
private fun SourcesSection(onOpenDlsite: () -> Unit, onOpenAsmrOne: () -> Unit) {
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
                title = "kikoeru",
                subtitle = "免费资源站 · 在线搜索",
                icon = Icons.Default.CloudDownload,
                onClick = onOpenAsmrOne,
            )
        }
    }
}

@Composable
private fun SourceRow(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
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
private fun RecentCard(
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
private fun ShuffleSuggestionCard(onPlay: () -> Unit) {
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
private fun EmptySuggestionCard(onOpenLibrary: () -> Unit) {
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
private fun HomeCover(path: String?, size: Dp, radius: Dp = Radius.md) {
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

private fun coverOf(vm: MainViewModel, scan: ScanResult?, r: HistoryRecord): String? {
    val project = scan?.projects?.firstOrNull { it.path == r.projectPath } ?: return null
    return project.coverPath ?: vm.dlsiteCoverOf(r.projectPath)
}

@Composable
private fun HomeStatCard(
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

// ---------------- 二级页：播放历史 / 收听统计 / 已购作品 ----------------

/**
 * 首页二级页的统一外壳：返回 + 标题 + 副标题，内容区自己滚。
 *
 * 打开期间全局顶栏与悬浮底栏让位（见 HomeScreen 的 onOverlayChange），
 * 这里只让出状态栏与系统导航条，整屏高度都留给内容。
 */
@Composable
private fun HomeSubPageScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = LocalTopBarMetrics.current.safeTop + Spacing.md, bottom = Spacing.sm)
                .padding(horizontal = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, "返回", tint = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.weight(1f), content = content)
    }
}

/** 播放历史：复用「书签与历史」弹窗里那张列表，点一行从上次的位置接着听。 */
@Composable
private fun HomeHistoryPage(vm: MainViewModel, onBack: () -> Unit) {
    val history by vm.history.collectAsStateWithLifecycle()
    HomeSubPageScaffold(
        title = "播放历史",
        subtitle = if (history.records.isEmpty()) {
            "还没有播放记录"
        } else {
            "共 " + history.records.size + " 条 · 点一行从上次的位置接着听"
        },
        onBack = onBack,
    ) {
        HistoryList(
            vm = vm,
            records = history.records,
            todayMs = HistoryMath.todayMs(history.dailyListenedMs, System.currentTimeMillis()),
            totalMs = history.totalListenedMs,
            bottomPadding = LocalBottomBarInset.current + Spacing.xxl,
        )
    }
}

/**
 * 统计页的维度：决定顶部那个数、以及柱状图的颗粒度。
 *
 * 为什么没有「年」：按天数据只保留最近 90 天（`HistoryMath` 的 DAYS_KEPT），
 * 一年的柱子会有一大半是 0，看起来像「没听过」而不是「没数据」。
 * 累计单独放在「总」这一档里，它读的是 `totalListenedMs`，从装应用那天算起。
 */
private enum class StatsRange(val label: String) {
    DAY("日"),
    WEEK("周"),
    MONTH("月"),
    ALL("总"),
}

/**
 * 收听统计：日 / 周 / 月 / 总四种口径 + 柱状图 + 收听时段分布 + 数据卡片 + 最常听。
 *
 * 数据全部来自 history.json 的 `dailyListenedMs` / `hourlyListenedMs` / `records` + 总计，
 * 不联网、不上传。时段分布是**全部时间累计**的（只按小时分桶），
 * 所以它不随上面的维度切换变化 —— 看的是「习惯几点听」，不是某天的明细。
 */
@Composable
private fun HomeStatsPage(vm: MainViewModel, onBack: () -> Unit) {
    val history by vm.history.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var range by remember { mutableStateOf(StatsRange.DAY) }
    val daily = history.dailyListenedMs
    val today = LocalDate.now(ZoneId.systemDefault())
    val todayMs = daily[today.toString()] ?: 0L
    val weekMs = HistoryMath.sumRange(daily, HistoryMath.weekStart(today), today)
    val monthMs = HistoryMath.sumRange(daily, today.withDayOfMonth(1), today)
    val rangeMs = when (range) {
        StatsRange.DAY -> todayMs
        StatsRange.WEEK -> weekMs
        StatsRange.MONTH -> monthMs
        StatsRange.ALL -> history.totalListenedMs
    }
    val listenedDays = remember(daily) { HistoryMath.listenedDays(daily) }
    val dayCount = listenedDays.size
    // 「日均」按有这个口径的天数算：日=1 天，周/月=区间天数，总=有记录的天数
    val avgMs = when (range) {
        StatsRange.DAY -> todayMs
        StatsRange.WEEK -> weekMs / 7
        StatsRange.MONTH -> monthMs / today.dayOfMonth.coerceAtLeast(1)
        StatsRange.ALL -> if (dayCount > 0) history.totalListenedMs / dayCount else 0L
    }
    // 连续天数：从今天往前数，遇到「没听」就停。今天还没听就是 0，不拿昨天冒充。
    val streak = run {
        var count = 0
        var date = today
        while ((daily[date.toString()] ?: 0L) > 0L) {
            count++
            date = date.minusDays(1)
        }
        count
    }
    val bars = remember(daily, range, today) {
        when (range) {
            StatsRange.DAY -> (13 downTo 0).map { back ->
                val date = today.minusDays(back.toLong())
                (if (back == 0) "今" else date.dayOfMonth.toString()) to (daily[date.toString()] ?: 0L)
            }
            // 周 / 总：一根柱子 = 一周，标签用那周周一
            StatsRange.WEEK, StatsRange.ALL -> {
                // 周看近 8 周；总看近 12 周（84 天，仍在 90 天保留期之内）
                val weeks = if (range == StatsRange.WEEK) 7 else 11
                (weeks downTo 0).map { back ->
                    val start = HistoryMath.weekStart(today).minusWeeks(back.toLong())
                    val end = minOf(start.plusDays(6), today)
                    (start.monthValue.toString() + "/" + start.dayOfMonth) to
                        HistoryMath.sumRange(daily, start, end)
                }
            }
            StatsRange.MONTH -> (2 downTo 0).map { back ->
                val first = today.withDayOfMonth(1).minusMonths(back.toLong())
                val end = minOf(first.plusMonths(1).minusDays(1), today)
                (first.monthValue.toString() + "月") to HistoryMath.sumRange(daily, first, end)
            }
        }
    }
    val hourly = history.hourlyListenedMs
    val peakHour = (0..23).maxByOrNull { HistoryMath.hourMs(hourly, it) }
    val peakMs = peakHour?.let { HistoryMath.hourMs(hourly, it) } ?: 0L
    val listenedProjects = history.records.map { it.projectPath }.filter { it.isNotBlank() }.distinct().size
    val finishedTracks = history.records.count { it.finished }
    val goal = settings.dailyGoalMinutes.coerceAtLeast(5)
    val topWorks = remember(history.records) {
        history.records
            .groupBy { it.projectPath }
            .map { (path, rs) ->
                (rs.firstOrNull()?.projectName?.takeIf { it.isNotBlank() } ?: path) to rs.sumOf { it.playedCount }
            }
            .sortedByDescending { it.second }
            .take(3)
    }

    HomeSubPageScaffold(
        title = "收听统计",
        subtitle = "数据只存在本机，不联网",
        onBack = onBack,
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.md,
                end = Spacing.md,
                bottom = LocalBottomBarInset.current + Spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.itemGap),
        ) {
            item(key = "ranges") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    StatsRange.entries.forEach { r ->
                        AsmrFilterChip(
                            selected = range == r,
                            onClick = { range = r },
                            label = { Text(r.label) },
                        )
                    }
                }
            }

            item(key = "hero") {
                AsmrCard {
                    Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                        Text(
                            when (range) {
                                StatsRange.DAY -> "今天听了"
                                StatsRange.WEEK -> "本周听了"
                                StatsRange.MONTH -> "本月听了"
                                StatsRange.ALL -> "累计听了"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Spacing.xxs))
                        Text(
                            HistoryMath.formatDuration(rangeMs),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            (if (range == StatsRange.DAY) {
                                ""
                            } else {
                                "日均 " + HistoryMath.formatDuration(avgMs) + " · "
                            }) + "有记录的 " + dayCount + " 天",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item(key = "chart") {
                AsmrCard {
                    Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                        Text(
                            when (range) {
                                StatsRange.DAY -> "近 14 天"
                                StatsRange.WEEK -> "近 8 周"
                                StatsRange.MONTH -> "近 3 个月"
                                StatsRange.ALL -> "近 12 周"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "每根柱子的收听时长",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Spacing.md))
                        StatsBarChart(bars = bars)
                    }
                }
            }

            item(key = "hours") {
                AsmrCard {
                    Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                        Text("收听时段（全部时间）", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (peakMs > 0L && peakHour != null) {
                                "最常听的是 " + peakHour + " 点前后，累计 " + HistoryMath.formatDuration(peakMs)
                            } else {
                                "还没有收听记录"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Spacing.md))
                        StatsBarChart(
                            bars = (0..23).map { h -> (h.toString() + "点") to HistoryMath.hourMs(hourly, h) },
                            labelEvery = 6,
                            highlightIndex = peakHour.takeIf { peakMs > 0L },
                            // 提示语只留第一张图一处；这张仍有选中看数值的能力
                            hint = false,
                        )
                    }
                }
            }

            item(key = "summary") {
                AsmrCard {
                    Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                        Row(Modifier.fillMaxWidth()) {
                            StatCell("收听天数", dayCount.toString() + " 天", Modifier.weight(1f))
                            StatCell(
                                "连续收听",
                                if (streak > 0) streak.toString() + " 天" else "今天没听",
                                Modifier.weight(1f),
                            )
                            StatCell("今日目标", (todayMs / 60_000L).toString() + "/" + goal + " 分", Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(Spacing.lg))
                        Row(Modifier.fillMaxWidth()) {
                            StatCell("听过作品", listenedProjects.toString() + " 部", Modifier.weight(1f))
                            StatCell("听完章节", finishedTracks.toString() + " 集", Modifier.weight(1f))
                            StatCell("累计时长", HistoryMath.formatDuration(history.totalListenedMs), Modifier.weight(1f))
                        }
                        if (topWorks.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.lg))
                            Text(
                                "最常听",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            topWorks.forEach { (name, count) ->
                                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xxs)) {
                                    Text(
                                        name,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "听过 " + count + " 次",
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

/** 统计页里的一格数字：小标题 + 粗体数值。 */
@Composable
private fun StatCell(title: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 柱状图：等宽柱子 + 高度按最大值归一。
 *
 * `labelEvery` 用来控制横轴文字密度 —— 24 小时那张每根都写字就糊成一片了。
 * `highlightIndex` 把「最常听的那一小时」涂成强调色，一眼看出峰值在哪。
 */
@Composable
private fun StatsBarChart(
    bars: List<Pair<String, Long>>,
    labelEvery: Int = 1,
    highlightIndex: Int? = null,
    /** 未选中时是否显示「点柱状图查看具体时长」；同屏多张图只在第一张提示一次。 */
    hint: Boolean = true,
) {
    val maxMs = (bars.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
    // 点柱子看具体时长：横轴标签只够写「6/12」这种短日期，具体听了多久得点一下才知道。
    // 再点一次同一根取消选中（回到「点柱状图查看具体时长」的提示）。
    var selected by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableIntStateOf(-1)
    }
    val picked = bars.getOrNull(selected)
    Column(Modifier.fillMaxWidth()) {
        Text(
            if (picked != null) {
                picked.first + " · " + HistoryMath.formatDuration(picked.second)
            } else if (hint) {
                "点柱状图查看具体时长"
            } else {
                " "
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (picked != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
        )
        Spacer(Modifier.height(Spacing.xs))
        Row(
            Modifier.fillMaxWidth().height(HomeDim.chart),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            bars.forEachIndexed { i, (label, ms) ->
                val frac = if (ms <= 0L) 0.02f else (ms.toFloat() / maxMs).coerceAtLeast(0.06f)
                val accent = i == highlightIndex
                val isPicked = i == selected
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        // 整列都可点：柱子本身只有几 dp 宽，点列比点柱容易
                        .clip(asmrShape(Radius.xs))
                        .clickable { selected = if (isPicked) -1 else i },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(
                                    when {
                                        isPicked -> 0.9f
                                        bars.size > 12 -> 0.72f
                                        else -> 0.62f
                                    },
                                )
                                .fillMaxHeight(frac)
                                .clip(asmrShape(Radius.xxs))
                                .background(
                                    when {
                                        isPicked || accent -> MaterialTheme.colorScheme.primary
                                        ms > 0L -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ),
                        )
                    }
                    if (i % labelEvery == 0) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPicked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** 首页「已购作品」入口打开的全屏列表：封面 / 标题 / 编号 / 下载 / 同步。 */
@Composable
private fun PurchasesPage(vm: MainViewModel, onBack: () -> Unit, onOpenDlsiteLogin: () -> Unit = {}) {
    val purchases by vm.purchases.collectAsStateWithLifecycle()
    val loginState by vm.dlsiteLoginState.collectAsStateWithLifecycle()
    val missing = remember(purchases) { vm.missingPurchases().map { it.code.uppercase() }.toSet() }
    val loggedIn = loginState == com.kiite.player.core.DlsiteLoginState.LOGGED_IN

    Column(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = LocalTopBarMetrics.current.safeTop + Spacing.md, bottom = Spacing.sm)
                .padding(horizontal = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, "返回", tint = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("已购作品", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        purchases.isEmpty() && loginState != com.kiite.player.core.DlsiteLoginState.LOGGED_IN ->
                            "先登录 DLsite，再点右上角同步"
                        purchases.isEmpty() -> "没有已购作品"
                        else -> "共 " + purchases.size + " 部"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { vm.syncPurchases() }) {
                Icon(Icons.Default.Refresh, "同步已购", tint = MaterialTheme.colorScheme.primary)
            }
        }

        if (purchases.isEmpty()) {
            // 空态走全局 EmptyState：图标 + 为什么空 + 下一步主按钮，不再只是两行灰字
            EmptyState(
                title = if (loggedIn) "没有已购作品" else "还没有同步已购作品",
                description = if (loggedIn) {
                    "已登录 DLsite，但还没读到已购清单。点下面的按钮重新同步试试。"
                } else {
                    "登录 DLsite 并同步后，购买记录会自动和本机曲库比对，没下载的作品会列在这里。"
                },
                icon = Icons.Default.ShoppingBag,
                action = {
                    if (loggedIn) {
                        PrimaryAction(
                            text = "同步已购作品",
                            onClick = { vm.syncPurchases() },
                            icon = Icons.Default.Refresh,
                        )
                    } else {
                        PrimaryAction(
                            text = "去登录 DLsite",
                            onClick = onOpenDlsiteLogin,
                            icon = Icons.Default.Settings,
                        )
                    }
                },
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.md,
                    end = Spacing.md,
                    bottom = LocalBottomBarInset.current + Spacing.xxl,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.itemGap),
            ) {
                items(purchases, key = { it.code }) { p ->
                    val downloaded = p.code.uppercase() !in missing
                    AsmrCard {
                        Row(
                            Modifier.fillMaxWidth().padding(Spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HomeCover(vm.dlsiteCoverOfCode(p.code), HomeDim.recentCover)
                            Spacer(Modifier.width(Spacing.md))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    p.title?.takeIf { it.isNotBlank() } ?: p.code,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    p.code,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    if (downloaded) "已下载" else "未下载",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (downloaded) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!downloaded) {
                                IconButton(onClick = { vm.downloadDlsiteOwned(p.code) }) {
                                    Icon(Icons.Default.Download, "下载", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 首页本地尺寸。 */
private object HomeDim {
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
