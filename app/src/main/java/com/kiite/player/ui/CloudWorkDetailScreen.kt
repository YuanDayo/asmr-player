package com.kiite.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explicit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kiite.player.core.AsmrOneWork
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudTrack
import com.kiite.player.core.CloudWork
import com.kiite.player.core.TimeFormat
import com.kiite.player.domain.CloudDetailState
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SecondaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.components.TrackListItem
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.LocalTopBarMetrics
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Stroke
import com.kiite.player.ui.theme.asmrEnter
import com.kiite.player.ui.theme.asmrExit
import top.yukonga.miuix.kmp.basic.Text as MiuixText

/**
 * 云端详情页的私有尺寸。
 *
 * 头图 / 序号块 / 竖条与本地 ProjectDetail 对齐；这些只属于这一页，不进全局令牌。
 */
private object CloudDetailDim {
    val heroHeight = 260.dp
    val indexBox = 38.dp
    val sectionTickHeight = 13.dp
    const val synopsisFoldChars = 60
}

/**
 * 云端作品详情（asmr.one 完整链路 + DLsite Play）：
 * 版式与本地作品详情统一 —— 全宽头图 + 标题胶囊、主操作区、可折叠简介/作品信息卡、统一曲目行。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloudWorkDetailScreen(
    vm: MainViewModel,
    source: CloudSource,
    id: String,
    onBack: () -> Unit,
    onDownloadAsmr: ((AsmrOneWork) -> Unit)? = null,
    onOpenDlsiteWeb: (code: String, url: String) -> Unit = { _, _ -> },
) {
    val detailState by vm.cloudDetail.collectAsStateWithLifecycle()
    // 从另一个详情切过来时，先按「加载中」渲染，避免一瞬间闪出上一个作品的内容；
    // 同一作品（嵌套页返回）直接用控制器缓存，不重新请求。
    val detail = if (detailState.source == source && detailState.id == id) {
        detailState
    } else {
        CloudDetailState(source = source, id = id, loading = true)
    }
    val favorites by vm.localFavorites.collectAsStateWithLifecycle()
    val favoritesState by vm.cloudFavoritesState.collectAsStateWithLifecycle()
    val exploreState by vm.cloudExplore.collectAsStateWithLifecycle()
    val homeFeedState by vm.cloudHomeFeed.collectAsStateWithLifecycle()
    val seedWork = remember(source, id, favoritesState, exploreState, homeFeedState, favorites) {
        vm.knownCloudWork(source, id)
    }
    val displayDetail = if (detail.work == null && seedWork != null) detail.copy(work = seedWork) else detail
    val settings by vm.settings.collectAsStateWithLifecycle()
    val currentRemote by vm.currentRemote.collectAsStateWithLifecycle()
    val dlsiteMeta by vm.dlsite.collectAsStateWithLifecycle()
    var lowQuality by remember(id) { mutableStateOf(false) }
    var synopsisExpanded by rememberSaveable(source, id) { mutableStateOf(false) }
    var infoExpanded by rememberSaveable(source, id) { mutableStateOf(false) }
    var showDlsiteLogin by remember { mutableStateOf(false) }
    var dlsiteLoginStartUrl by remember { mutableStateOf("https://www.dlsite.com/maniax/") }
    var pendingDlsitePlay by remember(id) { mutableStateOf(false) }

    LaunchedEffect(source, id) { vm.openCloudDetail(source, id) }
    LaunchedEffect(detail.loading, detail.dlsitePlayable, detail.dlsiteOwned, detail.mainTracks.size, detail.source) {
        if (pendingDlsitePlay && !detail.loading && detail.source == CloudSource.DLSITE) {
            val w = detail.work
            when {
                detail.dlsitePlayable == true && w != null && detail.mainTracks.isNotEmpty() -> {
                    pendingDlsitePlay = false
                    if (vm.localProjectForCloudWork(w) != null) {
                        vm.playCloudOrLocal(w, detail.mainTracks, 0)
                    } else {
                        vm.say("该作品尚未下载到本机，请先下载后再播放")
                    }
                }
                detail.dlsiteLoginRequired || detail.dlsiteCloudflareChallenge -> Unit
                else -> {
                    pendingDlsitePlay = false
                    if (detail.dlsiteOwned == false) vm.say("该作品未购买，无法应用内在线播放")
                }
            }
        }
    }
    // 在线详情页保持顶部 chrome 隐藏（页面自带返回/刷新），但底部迷你播放条要继续可见；
    // 打开 DLsite 登录页时暂时收起迷你条，避免压在 WebView 上。
    DisposableEffect(Unit) {
        vm.setChromeHidden(true)
        onDispose {
            vm.setChromeHidden(false)
            vm.setMiniBarOverlay(false)
        }
    }
    LaunchedEffect(showDlsiteLogin) { vm.setMiniBarOverlay(!showDlsiteLogin) }
    BackHandler { onBack() }
    if (showDlsiteLogin) {
        DlsiteLoginScreen(startUrl = dlsiteLoginStartUrl) {
            showDlsiteLogin = false
            vm.refreshDlsiteLogin()
            vm.retryCloudDetail()
        }
        return
    }

    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        val work = displayDetail.work
        when {
            // 只有完全未知作品（没有收藏/发现/搜索缓存）才整页加载；有缓存时先渲染默认详情页
            detail.loading && work == null -> {
                com.kiite.player.ui.components.SubPageTopBar(title = "云端详情", onBack = onBack, titleStyle = MaterialTheme.typography.titleLarge)
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    InlineLoading(text = "正在加载云端详情…", style = MaterialTheme.typography.bodyMedium)
                }
            }
            !detail.error.isNullOrBlank() && work == null -> {
                com.kiite.player.ui.components.SubPageTopBar(title = "云端详情", onBack = onBack, titleStyle = MaterialTheme.typography.titleLarge)
                Column(
                    Modifier.fillMaxSize().padding(Spacing.xl),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        detail.error!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Spacing.lg))
                    PrimaryAction(text = "重试", onClick = { vm.retryCloudDetail(lowQuality) })
                }
            }
            work == null -> {
                com.kiite.player.ui.components.SubPageTopBar(title = "云端详情", onBack = onBack, titleStyle = MaterialTheme.typography.titleLarge)
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("没有找到作品", style = MaterialTheme.typography.bodyMedium)
                }
            }
            settings.hideR18 && (work?.isR18 == true) -> {
                com.kiite.player.ui.components.SubPageTopBar(title = "云端详情", onBack = onBack, titleStyle = MaterialTheme.typography.titleLarge)
                Column(
                    Modifier.fillMaxSize().padding(Spacing.xl),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "该作品为成人内容，已按「隐藏 R18」设置隐藏",
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Spacing.lg))
                    SecondaryAction(text = "返回", onClick = onBack)
                }
            }
            else -> CloudDetailBody(
                vm = vm,
                detail = displayDetail,
                work = work!!,
                favorites = favorites,
                currentRemoteKey = currentRemote?.stableKey,
                dlsiteMeta = dlsiteMeta,
                lowQuality = lowQuality,
                onToggleLowQuality = {
                    val next = !lowQuality
                    lowQuality = next
                    vm.setAsmrLowQuality(next)
                },
                synopsisExpanded = synopsisExpanded,
                onToggleSynopsis = { synopsisExpanded = !synopsisExpanded },
                infoExpanded = infoExpanded,
                onToggleInfo = { infoExpanded = !infoExpanded },
                onBack = onBack,
                onRefresh = { vm.retryCloudDetail(lowQuality) },
                onDownloadAsmr = onDownloadAsmr,
                onOpenDlsiteWeb = onOpenDlsiteWeb,
                onLogin = {
                    pendingDlsitePlay = true
                    dlsiteLoginStartUrl = "https://www.dlsite.com/maniax/"
                    showDlsiteLogin = true
                },
                onVerify = {
                    pendingDlsitePlay = true
                    dlsiteLoginStartUrl = "https://play.dlsite.com/"
                    showDlsiteLogin = true
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudDetailBody(
    vm: MainViewModel,
    detail: CloudDetailState,
    work: CloudWork,
    favorites: List<com.kiite.player.data.LocalFavorite>,
    currentRemoteKey: String?,
    dlsiteMeta: Map<String, com.kiite.player.core.DlsiteWork>,
    lowQuality: Boolean,
    onToggleLowQuality: () -> Unit,
    synopsisExpanded: Boolean,
    onToggleSynopsis: () -> Unit,
    infoExpanded: Boolean,
    onToggleInfo: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onDownloadAsmr: ((AsmrOneWork) -> Unit)?,
    onOpenDlsiteWeb: (code: String, url: String) -> Unit,
    onLogin: () -> Unit,
    onVerify: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val totalDurationText = remember(detail.mainTracks, work) {
        val tracks = detail.mainTracks
        if (tracks.isNotEmpty() && tracks.all { it.durationMs != null }) {
            TimeFormat.duration(tracks.sumOf { it.durationMs ?: 0L })
        } else {
            work.durationSec?.takeIf { it > 0 }?.let { TimeFormat.duration(it * 1000L) }
        }
    }
    val synopsis = work.synopsis?.trim().orEmpty()
    val isFavorite = favorites.any { it.work.key == work.key }
    // 本地曲库已有同编号作品时：播放优先用本地资源（不再重复拉在线流）
    val scan by vm.scan.collectAsStateWithLifecycle()
    val localTracks = remember(work, scan) { vm.localProjectForCloudWork(work)?.second.orEmpty() }
    val hasLocalCopy = localTracks.isNotEmpty()
    val ai = workActions(vm, work.title, localTracks)
    // 只有已下载到本机（并在本地曲库识别到）的作品才能播放；云端只展示详情与下载入口
    val canPlay = hasLocalCopy
    val downloadFirstHint = if (work.source == CloudSource.DLSITE) {
        "该作品尚未下载到本机：请先下载并解压入库，随后可播放本地版本"
    } else {
        "该作品尚未下载到本机：请先点「下载」保存并解压入库，随后可播放本地版本"
    }
    val coverUrl = rememberCloudWorkCover(vm, work)
    var showCoverViewer by remember { mutableStateOf(false) }
    if (showCoverViewer && coverUrl != null) {
        ImageViewer(listOf(coverUrl), 0, onClose = { showCoverViewer = false })
    }
    val infoRows = buildList {
        work.circleName?.takeIf { it.isNotBlank() }?.let { add("社团" to it) }
        work.vas.takeIf { it.isNotEmpty() }?.let { add("声优" to it.joinToString("、")) }
        work.tags.takeIf { it.isNotEmpty() }?.let { add("类别" to it.joinToString(" / ")) }
        work.sourceId.takeIf { it.isNotBlank() }?.let { add("编号" to it) }
        val ratingLabel = when {
            work.isR18 -> "成人向"
            work.ageCategory == "all" -> "全年龄"
            !work.ageCategory.isNullOrBlank() -> work.ageCategory.orEmpty()
            else -> ""
        }
        if (ratingLabel.isNotBlank()) add("分级" to ratingLabel)
        work.releaseDate?.takeIf { it.isNotBlank() }?.let { add("发售" to it) }
        totalDurationText?.let { add("时长" to it) }
        work.rateAverage?.let { rate ->
            add("评分" to ("★" + rate + (work.reviewCount?.let { "（$it 条评价）" } ?: "")))
        }
        work.dlCount?.let { add("下载" to it.toString()) }
        work.priceText?.takeIf { it.isNotBlank() }?.let { price ->
            add("价格" to (price + (work.discountRate?.let { "（-$it%）" } ?: "")))
        }
        work.purchased?.let { add("购买" to if (it) "已购买" else "未购买") }
        work.dlsitePlaySupported?.let { add("应用内播放" to if (it) "支持" else "不支持") }
        if (work.hasSubtitle) add("字幕" to "有字幕")
        if (hasLocalCopy) add("本地曲库" to "已有本地版本")
        add(
            "来源" to when (work.source) {
                CloudSource.ASMR_ONE -> "asmr.one"
                CloudSource.DLSITE -> "DLsite"
                CloudSource.LOCAL -> "本地"
            },
        )
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        // 底部留出迷你播放条（详情页的悬浮迷你条会盖在列表上）
        contentPadding = PaddingValues(bottom = Spacing.xl + com.kiite.player.ui.theme.LocalBottomBarInset.current),
    ) {
        item(key = "hero") {
            CloudDetailHero(
                work = work,
                coverOverride = coverUrl,
                trackCount = detail.mainTracks.size,
                totalDurationText = totalDurationText,
                onBack = onBack,
                onRefresh = onRefresh,
                onOpenCover = if (coverUrl != null) ({ showCoverViewer = true }) else null,
            )
        }
        item(key = "actions") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                PrimaryAction(
                    text = if (hasLocalCopy) "播放全部" else "需要先下载",
                    icon = if (hasLocalCopy) Icons.Default.PlayArrow else Icons.Default.Download,
                    enabled = true,
                    onClick = {
                        if (hasLocalCopy) {
                            vm.playCloudOrLocal(work, detail.mainTracks, 0, lowQuality = lowQuality)
                        } else {
                            vm.say(downloadFirstHint)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                if (detail.source == CloudSource.ASMR_ONE && onDownloadAsmr != null) {
                    detail.asmrWork?.let { asmr ->
                        SecondaryAction(
                            text = "下载",
                            icon = Icons.Default.Download,
                            onClick = { onDownloadAsmr(asmr) },
                        )
                    }
                }
                DetailRoundButton(
                    icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (isFavorite) "已收藏，点击取消" else "本机收藏",
                    selected = isFavorite,
                    onClick = { vm.toggleLocalFavorite(work) },
                )
            }
        }
        if (hasLocalCopy) {
            item(key = "local-hint") {
                Text(
                    "本地曲库已有该作品，播放将使用本地文件（离线可用）",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.primary,
                )
            }
            item(key = "local-ai") { ai.header() }
            item(key = "local-tracks-header") {
                CloudSectionTitle("本地曲目　" + localTracks.size + " 曲")
            }
            itemsIndexed(localTracks, key = { _, t -> "local:" + t.path }) { index, track ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.playTrack(track, localTracks) }
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        (index + 1).toString().padStart(2, '0'),
                        modifier = Modifier.width(Spacing.xxl),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        track.baseName,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    com.kiite.player.ui.components.TextAction(text = ai.label(track), onClick = { ai.invoke(track) })
                    Icon(
                        Icons.Default.PlayArrow,
                        "播放 " + track.baseName,
                        tint = scheme.primary,
                    )
                }
            }
        } else {
            item(key = "download-first-hint") {
                Text(
                    "请先下载音频并入库，即可在这里一键识别台本或翻译。",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        if (!detail.error.isNullOrBlank() && hasLocalCopy) {
            item(key = "detail-error") {
                Text(
                    detail.error!!,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.error,
                )
            }
        }
        if (synopsis.isNotBlank()) {
            item(key = "synopsis") {
                Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
                    Text(
                        synopsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = if (synopsisExpanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (synopsisExpanded || synopsis.length > CloudDetailDim.synopsisFoldChars) {
                        TextAction(
                            text = if (synopsisExpanded) "收起 ∧" else "展开 ∨",
                            onClick = onToggleSynopsis,
                        )
                    }
                }
            }
        }
        item(key = "info") {
            AsmrCard(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onToggleInfo() }
                            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiuixText(
                            "作品信息",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        if (!infoExpanded) {
                            MiuixText(
                                work.circleName?.takeIf { it.isNotBlank() } ?: "云端作品",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(Spacing.xs))
                        Icon(
                            if (infoExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            if (infoExpanded) "收起作品信息" else "展开作品信息",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(IconSize.md),
                        )
                    }
                    AnimatedVisibility(visible = infoExpanded, enter = asmrEnter(), exit = asmrExit()) {
                        Column(Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.md)) {
                            infoRows.forEach { (label, value) -> InfoRow(label, value) }
                        }
                    }
                }
            }
        }
        if (detail.source == CloudSource.ASMR_ONE && !hasLocalCopy) {
            if (detail.loading) {
                item(key = "detail-loading") {
                    InlineLoading(
                        text = "正在加载曲目信息…",
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            item(key = "quality") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (lowQuality) "音质：省流优先（有低码率流时自动使用）" else "音质：原始音质（原流）",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    TextAction(
                        text = if (lowQuality) "切回原始音质" else "切到省流优先",
                        onClick = onToggleLowQuality,
                    )
                }
            }
            item(key = "main-header") {
                CloudSectionTitle("曲目　" + detail.mainTracks.size + " 曲（下载后可播放）")
            }
            if (detail.mainTracks.isEmpty()) {
                item(key = "tracks-empty") {
                    Text(
                        "文件树里没有可播放的音频",
                        modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(detail.mainTracks, key = { _, t -> "main:" + t.stableKey }) { index, track ->
                CloudTrackRow(
                    track = track,
                    index = index,
                    playing = false,
                    locked = true,
                    onClick = { vm.say(downloadFirstHint) },
                )
            }
            if (detail.bonusTracks.isNotEmpty()) {
                item(key = "bonus-header") {
                    Column {
                        CloudSectionTitle("特典 / 附赠　" + detail.bonusTracks.size + " 曲")
                        Text(
                            "默认不连播，点击单曲播放",
                            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                itemsIndexed(detail.bonusTracks, key = { _, t -> "bonus:" + t.stableKey }) { index, track ->
                    CloudTrackRow(
                        track = track,
                        index = index,
                        playing = false,
                        locked = true,
                        onClick = { vm.say(downloadFirstHint) },
                    )
                }
            }
            item(key = "source-foot") {
                Text(
                    "未下载的作品仅展示曲目清单；先下载并解压入库，即可在本地曲库中播放。",
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.lg),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        } else if (!hasLocalCopy) {
            if (detail.loading) {
                item(key = "detail-loading") {
                    InlineLoading(
                        text = "正在加载作品信息…",
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            item(key = "dlsite-play") {
                val code = work.sourceId
                val officialPlayUrl = com.kiite.player.core.DlsiteAuth.playUrl(code)
                val officialWorkUrl = com.kiite.player.core.DlsiteAuth.workUrl(code)
                val localDownloaded = dlsiteMeta.values.any { w ->
                    w.code.equals(code, ignoreCase = true) ||
                        w.originalCode?.equals(code, ignoreCase = true) == true
                }
                DlsitePlayPanel(
                    detail = detail,
                    localDownloaded = localDownloaded,
                    onLogin = onLogin,
                    onVerify = onVerify,
                    onRetry = onRefresh,
                    onOpenPlayOfficial = { onOpenDlsiteWeb(code, officialPlayUrl) },
                    onOpenWorkOfficial = { onOpenDlsiteWeb(code, officialWorkUrl) },
                )
            }
            if (detail.mainTracks.isNotEmpty()) {
                item(key = "dlsite-tracks-header") {
                    CloudSectionTitle("曲目　" + detail.mainTracks.size + " 曲")
                }
                itemsIndexed(detail.mainTracks, key = { _, t -> "dltrack:" + t.stableKey }) { index, track ->
                    CloudTrackRow(
                        track = track,
                        index = index,
                        playing = false,
                        locked = true,
                        onClick = { vm.say(downloadFirstHint) },
                    )
                }
            }
            if (detail.bonusTracks.isNotEmpty()) {
                item(key = "dlsite-bonus-header") {
                    CloudSectionTitle("特典 / 附赠　" + detail.bonusTracks.size + " 曲")
                }
                itemsIndexed(detail.bonusTracks, key = { _, t -> "dlbonus:" + t.stableKey }) { index, track ->
                    CloudTrackRow(
                        track = track,
                        index = index,
                        playing = false,
                        locked = true,
                        onClick = { vm.say(downloadFirstHint) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudDetailHero(
    work: CloudWork,
    coverOverride: String? = null,
    trackCount: Int,
    totalDurationText: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenCover: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .height(CloudDetailDim.heroHeight)
            .clipToBounds(),
    ) {
        val cover = coverOverride?.takeIf { it.isNotBlank() } ?: work.coverUrl?.takeIf { it.isNotBlank() }
        if (cover != null) {
            AsyncImage(
                model = cover,
                contentDescription = "作品封面，点击查看封面大图",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(enabled = onOpenCover != null, onClickLabel = "查看封面大图") {
                        onOpenCover?.invoke()
                    },
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(scheme.primaryContainer, scheme.secondaryContainer))),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    work.title.trim().take(1).ifBlank { "♪" },
                    style = MaterialTheme.typography.displaySmall,
                    color = scheme.onPrimaryContainer,
                )
            }
        }
        // 与本地详情同款底部渐变：标题落在已过渡到页面背景色的一段上，封面再花也压不住字
        Box(
            Modifier
                .fillMaxWidth()
                .height(CloudDetailDim.heroHeight + 1.dp)
                .background(
                    Brush.verticalGradient(
                        0f to scheme.background.copy(alpha = 0.35f),
                        0.18f to Color.Transparent,
                        0.40f to Color.Transparent,
                        0.66f to scheme.background.copy(alpha = 0.92f),
                        1f to scheme.background,
                    ),
                ),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        ) {
            MiuixText(
                work.title.ifBlank { "云端作品" },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = scheme.onBackground,
            )
            Spacer(Modifier.height(Spacing.sm))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                MetaPill(Icons.Default.MusicNote, trackCount.toString() + " 曲")
                totalDurationText?.let { MetaPill(Icons.Default.Schedule, it) }
                when {
                    work.isR18 -> MetaPill(Icons.Default.Explicit, "R18")
                    work.ageCategory == "all" -> MetaPill(Icons.Default.ChildCare, "全年龄")
                }
            }
        }
        // 返回 / 刷新：浮在封面两角，与本地详情同一位置
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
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
            DetailRoundButton(
                icon = Icons.Default.Refresh,
                contentDescription = "刷新",
                onClick = onRefresh,
            )
        }
    }
}

@Composable
private fun CloudSectionTitle(title: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.gap14, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(Stroke.medium)
                .height(CloudDetailDim.sectionTickHeight)
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(Spacing.sm))
        MiuixText(title, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun CloudTrackRow(
    track: CloudTrack,
    index: Int,
    playing: Boolean,
    onClick: () -> Unit,
    /** 未下载到本机：只展示下载态，点击提示先下载。 */
    locked: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val badges = listOfNotNull(
        if (locked) "需要先下载" else null,
        track.durationMs?.takeIf { it > 0 }?.let { TimeFormat.clock(it) },
        track.subtitleRef?.let { "字幕" },
        track.format?.uppercase()?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    TrackListItem(
        title = track.title,
        subtitle = badges.takeIf { it.isNotBlank() },
        active = playing,
        leadingIcon = {
            Box(
                Modifier
                    .size(CloudDetailDim.indexBox)
                    .clip(asmrShape(Radius.sm))
                    .background(if (playing) scheme.primary else scheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (locked) {
                    Icon(
                        Icons.Default.Download,
                        "需要先下载",
                        Modifier.size(IconSize.sm),
                        tint = scheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        (index + 1).toString().padStart(2, '0'),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (playing) scheme.onPrimary else scheme.onSurfaceVariant,
                    )
                }
            }
        },
        onClick = onClick,
        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xxs),
    )
}

@Composable
private fun DlsitePlayPanel(
    detail: CloudDetailState,
    localDownloaded: Boolean,
    onLogin: () -> Unit,
    onVerify: () -> Unit,
    onRetry: () -> Unit,
    onOpenPlayOfficial: () -> Unit,
    onOpenWorkOfficial: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AsmrCard(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
        Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
            MiuixText("DLsite Play", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Spacing.xs))
            when {
                detail.dlsiteLoginRequired -> {
                    Text(
                        "登录 DLsite 后可检查已购状态，并在应用内播放支持 Play 的已购音声。",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (!detail.dlsitePlayError.isNullOrBlank()) {
                        Text(
                            detail.dlsitePlayError!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.error,
                        )
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    PrimaryAction(text = "登录 DLsite", onClick = onLogin)
                }
                detail.dlsiteCloudflareChallenge -> {
                    Text(
                        "DLsite Play 需要完成一次人机验证，完成后会自动继续播放。",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    PrimaryAction(text = "去验证", onClick = onVerify)
                }
                detail.dlsiteOwned == false -> {
                    Text(
                        "未购买该作品：应用内不提供完整版在线播放，可在官方页面试听或购买。",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    PrimaryAction(
                        text = "[试听] 打开官方页面",
                        icon = Icons.Default.Language,
                        onClick = onOpenPlayOfficial,
                    )
                }
                detail.dlsiteOwned == true && detail.dlsitePlayable == false -> {
                    Text(
                        "已购，但该作品类型不支持应用内 Play 在线播放（仅音声 / 音乐支持）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    SecondaryAction(
                        text = "打开 DLsite Play 官方页",
                        icon = Icons.Default.Language,
                        onClick = onOpenPlayOfficial,
                    )
                }
                detail.dlsitePlayable == true -> {
                    Text(
                        "DLsite Play 在线流为优化版音质；原始音质请下载后播放。",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (localDownloaded) {
                        Text(
                            "本地已有该作品：建议在曲库播放本地版本。",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.primary,
                        )
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    SecondaryAction(
                        text = "官方 Play 页",
                        icon = Icons.Default.Language,
                        onClick = onOpenPlayOfficial,
                    )
                }
                else -> {
                    if (!detail.dlsitePlayError.isNullOrBlank()) {
                        Text(
                            detail.dlsitePlayError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.error,
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        SecondaryAction(
                            text = "重试",
                            icon = Icons.Default.Refresh,
                            onClick = onRetry,
                        )
                    } else {
                        Text(
                            "正在检查 DLsite Play 状态…",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(Spacing.xs))
            TextAction(text = "打开作品官方页面", onClick = onOpenWorkOfficial)
        }
    }
}
