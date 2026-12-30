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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

@Composable
internal fun WorkQuickEditDialog(
    vm: MainViewModel,
    project: ProjectEntry,
    onDismiss: () -> Unit,
) {
    val current = vm.workMetaOf(project)
    var name by remember(project.path) { mutableStateOf(current.title) }
    var favorite by remember(project.path) { mutableStateOf(current.favorite) }
    AppDialog(onDismissRequest = onDismiss, title = "编辑作品") {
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
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
TextButton(onClick = onDismiss) { Text("取消") } 
    TextButton(onClick = {
        vm.setWorkTitle(project, name)
        vm.setFavorite(project, favorite)
        onDismiss()
    }) { Text("保存") }
        }
    }
}

/** 编辑作品的自定义标签（可多个；已有的可一键加入）。 */
@Composable
internal fun TagEditDialog(
    current: List<String>,
    allTags: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(current) }
    var input by remember { mutableStateOf("") }
    AppDialog(onDismissRequest = onDismiss, title = "作品标签") {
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
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
TextButton(onClick = onDismiss) { Text("取消") } 
    TextButton(onClick = {
        val extra = input.trim().split(Regex("[\\s,，、]+")).filter { it.isNotBlank() }
        onSave((draft + extra).distinct())
    }) { Text("保存") }
        }
    }
}

@Composable
internal fun ProjectDetail(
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
    // 设置里读 hideR18 等开关（旧版详情布局已移除，detailLayout 字段只为兼容旧备份保留）
    val detailSettings by vm.settings.collectAsStateWithLifecycle()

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
    // 头图从顶栏底下铺过去（沉浸式封面），返回/更多浮在封面上，不再给顶部栏让位。
    Column(Modifier.fillMaxSize()) {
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
        // 曲目行台本概要：AI 字幕稿也纳入展示；AI 稿写入/编辑/删除后同步刷新对应曲目
        val aiDoc by vm.aiActiveDoc.collectAsStateWithLifecycle()
        val aiTask by vm.aiTask.collectAsStateWithLifecycle()
        val aiQueue by vm.aiQueue.collectAsStateWithLifecycle()
        val aiDownloadStates by vm.aiDownloadStates.collectAsStateWithLifecycle()
        val aiSettings by vm.settings.collectAsStateWithLifecycle()
        val aiRevision by vm.aiRevision.collectAsStateWithLifecycle()
        val aiDocs = remember(allTracks) {
            mutableStateMapOf<String, com.kiite.player.data.ai.AiSubtitleDoc>()
        }
        var aiDocsLoaded by remember(allTracks) { mutableStateOf(false) }
        val aiSummaries = allTracks.count { track ->
            track.hasScript || aiDocs[track.path] != null
        }
        val aiTranslated = allTracks.count { track -> aiDocs[track.path]?.hasTranslation == true }
        var aiTargetTrack by remember(project.path) { mutableStateOf<TrackEntry?>(null) }
        var aiTrackPickerOpen by remember(project.path) { mutableStateOf(false) }
        var aiDependencyTrack by remember(project.path) { mutableStateOf<TrackEntry?>(null) }
        var aiDependencyModels by remember(project.path) { mutableStateOf(emptyList<com.kiite.player.data.ai.AiModelEntry>()) }
        var aiDependencyNeedsTranslation by remember(project.path) { mutableStateOf(false) }
        var aiPendingTrack by remember(project.path) { mutableStateOf<TrackEntry?>(null) }
        var aiPendingNeedsTranslation by remember(project.path) { mutableStateOf(false) }
        var aiPendingModels by remember(project.path) { mutableStateOf(emptyList<com.kiite.player.data.ai.AiModelEntry>()) }
        var aiViewerTrack by remember(project.path) { mutableStateOf<TrackEntry?>(null) }
        val scriptSummaries = remember(allTracks) { mutableStateMapOf<String, String>() }
        fun startAiForTrack(track: TrackEntry, needsTranslation: Boolean) {
            detailScope.launch {
                if (needsTranslation) {
                    val source = vm.parseScriptForTrack(track)
                    if (source != null) vm.aiTranslateScript(track, source.first, source.second)
                    else vm.aiTranslateDocument(track)
                } else {
                    vm.aiGenerateForTrack(track)
                }
            }
        }
        fun runAiForTrack(track: TrackEntry) {
            aiTargetTrack = track
            val existing = vm.aiDocumentFor(track.path)
            if (existing?.hasTranslation == true) {
                aiViewerTrack = track
                return
            }
            val needsTranslation = track.hasScript || existing != null
            val missing = if (needsTranslation) vm.aiModelsForTranslation() else vm.aiModelsForGenerate()
            if (missing.isNotEmpty() || (needsTranslation && !vm.aiTranslationConfigured())) {
                aiDependencyTrack = track
                aiDependencyModels = missing
                aiDependencyNeedsTranslation = needsTranslation
            } else {
                startAiForTrack(track, needsTranslation)
            }
        }
        LaunchedEffect(aiPendingTrack, aiDownloadStates) {
            val track = aiPendingTrack ?: return@LaunchedEffect
            if (aiPendingModels.all { vm.aiModelReady(it.modelId) } &&
                aiQueue.none { it.isActive && it.trackKey == track.path }
            ) {
                val needsTranslation = aiPendingNeedsTranslation
                aiPendingTrack = null
                aiPendingNeedsTranslation = false
                aiPendingModels = emptyList()
                startAiForTrack(track, needsTranslation)
            }
        }
        LaunchedEffect(allTracks, aiRevision, aiDoc?.docId) {
            aiDocsLoaded = false
            val loaded = withContext(Dispatchers.IO) {
                allTracks.associate { it.path to vm.aiDocumentFor(it.path) }
            }
            aiDocs.clear()
            aiDocs.putAll(loaded.filterValues { it != null }.mapValues { it.value!! })
            aiDocsLoaded = true
        }
        LaunchedEffect(allTracks) {
            val loaded = withContext(Dispatchers.IO) {
                allTracks.associate { it.path to vm.scriptSummaryOf(it) }
            }
            scriptSummaries.putAll(loaded)
        }
        LaunchedEffect(aiDoc) {
            val doc = aiDoc
            if (doc != null) {
                allTracks.firstOrNull { it.path == doc.trackKey }?.let { t ->
                    scriptSummaries[t.path] = vm.scriptSummaryOf(t, doc)
                }
            } else {
                val refreshed = withContext(Dispatchers.IO) {
                    allTracks.associate { it.path to vm.scriptSummaryOf(it) }
                }
                scriptSummaries.putAll(refreshed)
            }
        }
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
            AppDialog(onDismissRequest = { deleteConfirm = false }, title = "删除这部作品？") {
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
                Spacer(Modifier.height(Spacing.sm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
TextButton(onClick = { deleteConfirm = false }) { Text("取消") } 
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
                }
            }
        }
        if (titleMatches.active) {
            AppDialog(scrollable = false, onDismissRequest = { vm.dismissDlsiteTitleMatches() }, title = "按标题识别 DLsite 作品") {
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
                Spacer(Modifier.height(Spacing.sm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        if (titleMatches.error != null && !titleMatches.loading) {
TextButton(onClick = { vm.dismissDlsiteTitleMatches() }) { Text("关闭") }
        }
            // 失败时把「重试」放在主按钮位：以前只有「取消」，用户只能退出去再点一遍，
            // 而且网络/风控抖动本来就该允许原地重试。
            if (titleMatches.error != null && !titleMatches.loading) {
                TextButton(onClick = { vm.searchDlsiteByTitle(project.path) }) { Text("重试") }
            } else {
                TextButton(onClick = { vm.dismissDlsiteTitleMatches() }) { Text("取消") }
            }
                }
            }
        }
        // 「看大图」不再走 Dialog：改成页面内的 CoverReveal 覆盖层（见文件末尾），
        // 由下拉/点击驱动同一套进度，动画才能连续。ImageViewer 仍供播放页使用。
        if (coverMenu) {
            AppDialog(onDismissRequest = { coverMenu = false }, title = "作品头图") {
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
                Spacer(Modifier.height(Spacing.sm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { coverMenu = false }) { Text("关闭") }
                }
            }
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

        // 整页一个滚动列表 —— 头图 / 标签 / DLsite 都是列表项，
        // 往下滑自然进入选集，没有独立的「选集」二级页面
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
        item(key = "ai-script-actions") {
            val pendingTrack = aiTargetTrack
            val task = pendingTrack?.let { track ->
                aiQueue.firstOrNull { it.isActive && it.trackKey == track.path }
            }
            val doc = pendingTrack?.let { aiDocs[it.path] }
            val mainLabel = when {
                !aiDocsLoaded -> "正在读取台本状态…"
                pendingTrack == null && eps.size > 1 -> "选择音轨处理"
                pendingTrack == null && eps.isEmpty() -> "没有可处理音轨"
                task != null -> when (task.state) {
                    "queued" -> "排队中 · ${task.title}"
                    else -> "处理中 · ${task.title}"
                }
                doc?.hasTranslation == true -> "查看译文"
                pendingTrack?.hasScript == true || doc != null -> "一键翻译"
                else -> "一键识别台本"
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
                MiuixText(
                    "台本与 AI",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(Spacing.xs))
                MiuixText(
                    "已有台本 $aiSummaries/${eps.size} 轨 · 已译 $aiTranslated/${eps.size} 轨",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.sm))
                PrimaryAction(
                    text = mainLabel,
                    icon = Icons.Default.Language,
                    enabled = aiDocsLoaded && eps.isNotEmpty() && task == null,
                    onClick = {
                        val selected = pendingTrack ?: if (eps.size == 1) eps.first() else null
                        if (selected == null) aiTrackPickerOpen = true
                        else if (doc?.hasTranslation == true) aiViewerTrack = selected
                        else runAiForTrack(selected)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = TouchTarget.min),
                )
                pendingTrack?.let { selected ->
                    if (task != null) {
                        Spacer(Modifier.height(Spacing.xs))
                        MiuixText(
                            "${task.title} · ${task.message ?: task.state}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Spacer(Modifier.height(Spacing.xs))
                        TextAction(text = "更换音轨 · ${vm.episodeTitle(project, selected)}", onClick = { aiTargetTrack = null })
                    }
                }
            }
        }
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
        if (aiTrackPickerOpen) {
            item(key = "ai-track-picker") {
                AppBottomSheet(onDismissRequest = { aiTrackPickerOpen = false }, title = "选择音轨处理") {
                    eps.forEach { track ->
                        val doc = aiDocs[track.path]
                        val queued = aiQueue.firstOrNull { it.isActive && it.trackKey == track.path }
                        val label = when {
                            queued != null -> if (queued.state == "queued") "排队中" else "处理中"
                            doc?.hasTranslation == true -> "查看译文"
                            track.hasScript || doc != null -> "一键翻译"
                            else -> "一键识别台本"
                        }
                        SheetAction(
                            "${vm.episodeTitle(project, track)} · $label",
                            if (doc?.hasTranslation == true) Icons.Default.Description else Icons.Default.Language,
                        ) {
                            aiTrackPickerOpen = false
                            aiTargetTrack = track
                            if (doc?.hasTranslation == true) aiViewerTrack = track
                            else if (queued == null) runAiForTrack(track)
                        }
                    }
                }
            }
        }
        if (aiDependencyTrack != null) {
            item(key = "ai-dependency") {
                val track = aiDependencyTrack!!
                AppBottomSheet(onDismissRequest = {
                    aiDependencyTrack = null
                    aiDependencyModels = emptyList()
                    aiDependencyNeedsTranslation = false
                }, title = "需要 AI 模型") {
                    MiuixText(
                        if (aiDependencyModels.isEmpty()) {
                            "${vm.episodeTitle(project, track)} 的云端翻译配置不完整，请前往 AI 配置填写 Base URL、模型与 API Key。"
                        } else {
                            "${vm.episodeTitle(project, track)} 需要以下模型。确认后开始下载；下载完成后再次点击该音轨的 AI 按钮即可继续。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    aiDependencyModels.forEach { model ->
                        MiuixText(
                            "${model.displayName} · ${com.kiite.player.core.SizeFormat.text(model.sizeBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = Spacing.xs),
                        )
                    }
                    val models = aiDependencyModels
                    val needsTranslation = aiDependencyNeedsTranslation
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextAction(text = "取消", onClick = {
                            aiDependencyTrack = null
                            aiDependencyModels = emptyList()
                            aiDependencyNeedsTranslation = false
                        })
                        if (models.isNotEmpty()) {
                            TextAction(text = if (needsTranslation) "下载并翻译" else "下载并识别", onClick = {
                                aiPendingTrack = track
                                aiPendingNeedsTranslation = needsTranslation
                                aiPendingModels = models
                                models.forEach { vm.aiDownloadModel(it.modelId) }
                                aiDependencyTrack = null
                                aiDependencyModels = emptyList()
                                aiDependencyNeedsTranslation = false
                            })
                            TextAction(text = "仅下载模型", onClick = {
                                models.forEach { vm.aiDownloadModel(it.modelId) }
                                aiDependencyTrack = null
                                aiDependencyModels = emptyList()
                                aiDependencyNeedsTranslation = false
                            })
                        }
                        TextAction(text = "前往 AI 配置", onClick = {
                            aiDependencyTrack = null
                            aiDependencyModels = emptyList()
                            aiDependencyNeedsTranslation = false
                            vm.requestOpenAiSettings()
                        })
                    }
                }
            }
        }
        if (aiViewerTrack != null) {
            item(key = "ai-translation-viewer") {
                val track = aiViewerTrack!!
                val doc = aiDocs[track.path]
                AppBottomSheet(onDismissRequest = { aiViewerTrack = null }, title = "查看译文 · ${vm.episodeTitle(project, track)}") {
                    if (doc == null || !doc.hasTranslation) {
                        Text("暂无可显示的译文", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        doc.lines.forEach { line ->
                            if (line.status == com.kiite.player.data.ai.AiSubtitleLine.STATUS_FAILED) return@forEach
                            val text = com.kiite.player.data.ai.AiSubtitleRenderer.textOf(
                                line,
                                com.kiite.player.data.ai.AiDisplayModes.BILINGUAL,
                                aiSettings.aiBilingualTranslatedFirst,
                            )
                            if (text.isNotBlank()) {
                                Text(
                                    text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                                )
                            }
                        }
                    }
                }
            }
        }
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
                    subtitle = scriptSummaries[track.path] ?: ProjectTexts.scriptSummary(track),
                    onAiAction = { runAiForTrack(track) },
                    hiddenBadge = showHiddenEps && track.path in wm.hidden,
                    emphasizeActive = true,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        } // end LazyColumn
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
        if (revealProject != null && revealCoverPath != null && (coverPull > 0f || coverOpen)) {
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
internal fun LibraryItemAppear(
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
internal fun MiuixTextPill(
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
internal fun MiuixIconTextButton(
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
internal fun ProjectListRow(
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
internal fun ProjectCard(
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
internal fun ProjectBadges(labels: List<String>) {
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

@Composable
internal fun WorkEditDialog(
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
    AppDialog(scrollable = false, onDismissRequest = onDismiss, title = "编辑作品") {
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
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
    TextButton(onClick = onDismiss) { Text("取消") }
    TextButton(onClick = { onSave(title, favorite, synopsis, names.toMap(), hidden.toSet(), series) }) { Text("保存") }
        }
    }
}

/** 收起阈值：滚过这里才收 */
internal const val COLLAPSE_AT = 240

/** 展开阈值：回到这里以内才展开（和上面留出迟滞，避免抖动） */
internal const val EXPAND_AT = 48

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
internal fun rememberTopCollapsed(state: LazyListState): Boolean {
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
internal fun projectTitle(vm: MainViewModel, p: ProjectEntry?): String = p?.let {
    vm.workTitleOf(it) ?: it.name
} ?: ""

/** 作品的 RJ 编号（用于标题下方的小字副行；没有编号返回 null）。 */
internal fun projectCode(p: ProjectEntry?): String? = p?.code

@Composable
internal fun ChapterHeader(name: String, count: Int, onPlayAll: (() -> Unit)? = null) {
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
internal fun TrackRow(
    track: TrackEntry,
    index: Int,
    active: Boolean,
    onPlay: () -> Unit,
    onPickScript: (TrackEntry) -> Unit,
    onAddToQueue: () -> Unit,
    /** 详情页的「集名」：自定义名优先，默认曲目名。 */
    title: String = track.baseName,
    /** 台本概要：详情页传入含 AI 字幕稿的概要，默认只按磁盘台本。 */
    subtitle: String = ProjectTexts.scriptSummary(track),
    onAiAction: (() -> Unit)? = null,
    /** 这一集被隐藏了（只有详情页打开「显示已隐藏」时才会走到）。 */
    hiddenBadge: Boolean = false,
    /** 播放中的序号块改主色实心（详情页传 true）。 */
    emphasizeActive: Boolean = false,
    /** 列表里的位置动画由调用处传 `Modifier.animateItem()`（只能在 LazyItemScope 里构造）。 */
    modifier: Modifier = Modifier,
) {
    // 长按 = 操作菜单（手势语义表：单击播放、长按菜单、尾部按钮是快捷入口）
    var menuOpen by remember { mutableStateOf(false) }
    val strongActive = active && emphasizeActive
    TrackListItem(
        title = title,
        subtitle = subtitle,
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
            if (onAiAction != null) {
                IconButton(onClick = onAiAction, modifier = Modifier.size(TouchTarget.min)) {
                    Icon(
                        Icons.Default.Language,
                        if (track.hasScript) "一键翻译台本" else "一键识别台本",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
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
internal fun coverAspectOf(path: String?): Float? {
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
internal fun FlowCell(content: @Composable () -> Unit) {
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
internal object DetailRevealDim {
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
internal fun CoverReveal(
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


