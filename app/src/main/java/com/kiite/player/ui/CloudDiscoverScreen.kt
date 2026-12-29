@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kiite.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudWork
import com.kiite.player.domain.CloudExploreFacetsState
import com.kiite.player.ui.components.AppBottomSheet
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.components.CompactSearchField
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SubPageTopBar
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.TouchTarget
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 独立的「云端发现」页：接近网页浏览作品站的体验 ——
 * 顶部搜索框 + 来源切换 + 排序 / 分类筛选 + 双列封面作品墙，滑到底自动加载下一页，点卡片进云端详情。
 */
@Composable
internal fun CloudDiscoverScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenDetail: (CloudSource, String) -> Unit,
) {
    BackHandler { onBack() }
    val scheme = MaterialTheme.colorScheme
    val settings by vm.settings.collectAsStateWithLifecycle()
    val explore by vm.cloudExplore.collectAsStateWithLifecycle()
    val facets by vm.cloudExploreFacets.collectAsStateWithLifecycle()

    var sourceKey by rememberSaveable { mutableStateOf("asmrone") }
    var queryInput by rememberSaveable { mutableStateOf("") }
    var appliedQuery by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf("dl_count") }
    var ascending by rememberSaveable { mutableStateOf(false) }
    var subtitleOnly by rememberSaveable { mutableStateOf(false) }
    var circleId by rememberSaveable { mutableStateOf<Long?>(null) }
    var circleName by rememberSaveable { mutableStateOf<String?>(null) }
    var vaId by rememberSaveable { mutableStateOf<String?>(null) }
    var vaName by rememberSaveable { mutableStateOf<String?>(null) }
    var tagId by rememberSaveable { mutableStateOf<Long?>(null) }
    var tagName by rememberSaveable { mutableStateOf<String?>(null) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val source = if (sourceKey == "dlsite") CloudSource.DLSITE else CloudSource.ASMR_ONE
    val sorts = if (source == CloudSource.DLSITE) DLSITE_SEARCH_SORTS else ASMR_SEARCH_SORTS
    val sortLabel = sorts.firstOrNull { it.first == sort }?.second ?: "排序"
    val filterCount = (if (subtitleOnly) 1 else 0) +
        listOfNotNull(circleId, vaId, tagId).size
    val gridState = rememberLazyGridState()

    fun clearFilters() {
        subtitleOnly = false
        tagId = null
        tagName = null
        circleId = null
        circleName = null
        vaId = null
        vaName = null
    }

    fun refreshExplore() {
        vm.openCloudExplore(
            source = source,
            query = appliedQuery,
            sort = sort,
            subtitleOnly = subtitleOnly,
            ascending = ascending,
            tagId = tagId,
            circleId = circleId,
            vaId = vaId,
            tagName = tagName,
            circleName = circleName,
            vaName = vaName,
        )
    }

    // 条件变化即刷新；从详情返回时如果条件与当前状态一致则保留列表和滚动位置
    LaunchedEffect(sourceKey, appliedQuery, sort, ascending, subtitleOnly, circleId, vaId, tagId) {
        val cur = vm.cloudExplore.value
        val same = cur.source == source &&
            cur.query == appliedQuery &&
            cur.sort == sort &&
            cur.subtitleOnly == subtitleOnly &&
            cur.ascending == ascending &&
            cur.circleId == circleId &&
            cur.vaId == vaId &&
            cur.tagId == tagId &&
            cur.items.isNotEmpty() &&
            cur.error == null
        if (!same) refreshExplore()
        gridState.scrollToItem(0)
    }

    // 滑到底自动加载下一页
    LaunchedEffect(gridState) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (last, total) ->
                val cur = vm.cloudExplore.value
                if (total > 0 && last >= total - 4 && cur.hasMore && !cur.loading) {
                    vm.loadMoreCloudExplore()
                }
            }
    }

    LaunchedEffect(showFilterSheet, source) {
        if (showFilterSheet && source == CloudSource.ASMR_ONE) vm.loadCloudExploreFacets()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        SubPageTopBar(
            title = "云端发现",
            onBack = onBack,
            modifier = Modifier.padding(vertical = Spacing.xs),
            titleStyle = MaterialTheme.typography.titleLarge,
            subtitle = if (source == CloudSource.ASMR_ONE) "kikoeru · asmr.one" else "DLsite 音声",
            actions = {
                IconButton(onClick = onOpenFavorites) {
                    Icon(Icons.Default.FavoriteBorder, "收藏中心", tint = MaterialTheme.colorScheme.primary)
                }
            },
        )
        CompactSearchField(
            value = queryInput,
            onValueChange = {
                queryInput = it
                if (it.isBlank() && appliedQuery.isNotEmpty()) appliedQuery = ""
            },
            placeholder = "搜索作品 / 社团 / 声优 / RJ 编号",
            onSearch = {
                val q = queryInput.trim()
                if (q == appliedQuery) refreshExplore() else appliedQuery = q
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsmrFilterChip(
                selected = source == CloudSource.DLSITE,
                onClick = {
                    if (sourceKey != "dlsite") {
                        sourceKey = "dlsite"
                        sort = DLSITE_SEARCH_SORTS.first().first
                        ascending = false
                        clearFilters()
                    }
                },
                label = { Text("DLsite") },
            )
            AsmrFilterChip(
                selected = source == CloudSource.ASMR_ONE,
                onClick = {
                    if (sourceKey != "asmrone") {
                        sourceKey = "asmrone"
                        sort = ASMR_SEARCH_SORTS.first().first
                        ascending = false
                        clearFilters()
                    }
                },
                label = { Text("kikoeru") },
            )
            AsmrFilterChip(
                selected = showSortSheet,
                onClick = { showSortSheet = true },
                label = {
                    Text(
                        "排序 · " + sortLabel +
                            if (source == CloudSource.ASMR_ONE && sort != "random") {
                                if (ascending) " ↑" else " ↓"
                            } else "",
                    )
                },
            )
            if (source == CloudSource.ASMR_ONE) {
                AsmrFilterChip(
                    selected = filterCount > 0,
                    onClick = { showFilterSheet = true },
                    label = { Text(if (filterCount > 0) "筛选 $filterCount" else "筛选") },
                )
                if (subtitleOnly) {
                    AsmrFilterChip(
                        selected = true,
                        onClick = { subtitleOnly = false },
                        label = { Text("有字幕") },
                    )
                }
                circleName?.let { name ->
                    AsmrFilterChip(
                        selected = true,
                        onClick = { circleId = null; circleName = null },
                        label = { Text("社团：" + name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
                vaName?.let { name ->
                    AsmrFilterChip(
                        selected = true,
                        onClick = { vaId = null; vaName = null },
                        label = { Text("声优：" + name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
                tagName?.let { name ->
                    AsmrFilterChip(
                        selected = true,
                        onClick = { tagId = null; tagName = null },
                        label = { Text("标签：" + name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
                if (filterCount > 0) {
                    AsmrFilterChip(
                        selected = true,
                        onClick = { clearFilters() },
                        label = { Text("清除筛选") },
                    )
                }
            }
        }

        val isDlsite = source == CloudSource.DLSITE
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    explore.loading -> "正在加载…"
                    appliedQuery.isNotBlank() -> "「" + appliedQuery + "」共 " + explore.items.size +
                        " 部" + if (explore.hasMore) "，继续下滑加载更多" else ""
                    settings.hideR18 -> (if (isDlsite) "DLsite" else "kikoeru") + " · 热门浏览 · 已隐藏 R18"
                    else -> (if (isDlsite) "DLsite" else "kikoeru") + " · 热门浏览 · 共 " + explore.items.size + " 部"
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = { refreshExplore() }) {
                Icon(Icons.Default.Refresh, "刷新", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        when {
            explore.loading && explore.items.isEmpty() -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                InlineLoading(
                    text = if (isDlsite) "正在加载 DLsite 作品…" else "正在加载 kikoeru 作品…",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            explore.items.isEmpty() && !explore.error.isNullOrBlank() -> Column(
                Modifier.fillMaxSize().padding(Spacing.xl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    explore.error ?: "加载失败",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Spacing.md))
                PrimaryAction(text = "重试", onClick = { refreshExplore() }, icon = Icons.Default.Refresh)
            }
            explore.items.isEmpty() && !explore.loading -> Column(
                Modifier.fillMaxSize().padding(Spacing.xl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (appliedQuery.isNotBlank() || filterCount > 0) "没有匹配的作品，换个关键词或筛选条件试试"
                    else "暂无可显示的云端作品",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                itemsIndexed(explore.items, key = { _, w -> w.key }) { _, work ->
                    CloudDiscoverGridCard(
                        work = work,
                        coverOverride = rememberCloudWorkCover(vm, work),
                        onClick = {
                            when (work.source) {
                                CloudSource.ASMR_ONE -> work.numericId?.let {
                                    onOpenDetail(CloudSource.ASMR_ONE, it.toString())
                                }
                                CloudSource.DLSITE -> onOpenDetail(CloudSource.DLSITE, work.sourceId)
                                CloudSource.LOCAL -> Unit
                            }
                        },
                    )
                }
                item(
                    key = "discover-footer",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = Spacing.md),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            explore.loading -> InlineLoading(
                                text = "正在加载更多…",
                                style = MaterialTheme.typography.labelSmall,
                            )
                            explore.error != null -> TextAction(text = "加载失败，点此重试", onClick = { refreshExplore() })
                            explore.hasMore -> TextAction(text = "加载更多", onClick = { vm.loadMoreCloudExplore() })
                            else -> Text(
                                "已经到底了",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSortSheet) {
        AppBottomSheet(
            onDismissRequest = { showSortSheet = false },
            title = "排序方式",
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md)) {
                sorts.forEach { (key, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget.row)
                            .clip(asmrShape(Radius.md))
                            .clickable {
                                sort = key
                                showSortSheet = false
                            }
                            .padding(horizontal = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            label,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (sort == key) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        if (sort == key) {
                            Icon(Icons.Default.Check, "已选择", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (source == CloudSource.ASMR_ONE && sort != "random") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget.row)
                            .clip(asmrShape(Radius.md))
                            .clickable { ascending = !ascending }
                            .padding(horizontal = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (ascending) "升序排列" else "降序排列",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Icon(
                            Icons.Default.Check,
                            if (ascending) "升序" else "降序",
                            tint = if (ascending) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet && source == CloudSource.ASMR_ONE) {
        CloudExploreFilterSheet(
            facets = facets,
            subtitleOnly = subtitleOnly,
            circleId = circleId,
            vaId = vaId,
            tagId = tagId,
            onToggleSubtitle = { subtitleOnly = !subtitleOnly },
            onPickTag = { id, name ->
                tagId = id
                tagName = name
                circleId = null
                circleName = null
                vaId = null
                vaName = null
            },
            onPickCircle = { id, name ->
                circleId = id
                circleName = name
                tagId = null
                tagName = null
                vaId = null
                vaName = null
            },
            onPickVa = { id, name ->
                vaId = id
                vaName = name
                tagId = null
                tagName = null
                circleId = null
                circleName = null
            },
            onClear = { clearFilters() },
            onRetryFacets = { vm.loadCloudExploreFacets(force = true) },
            onDismiss = { showFilterSheet = false },
        )
    }
}

@Composable
private fun CloudExploreFilterSheet(
    facets: CloudExploreFacetsState,
    subtitleOnly: Boolean,
    circleId: Long?,
    vaId: String?,
    tagId: Long?,
    onToggleSubtitle: () -> Unit,
    onPickTag: (Long, String) -> Unit,
    onPickCircle: (Long, String) -> Unit,
    onPickVa: (String, String) -> Unit,
    onClear: () -> Unit,
    onRetryFacets: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AppBottomSheet(
        onDismissRequest = onDismiss,
        title = "筛选",
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.xs)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = TouchTarget.row)
                    .clip(asmrShape(Radius.md))
                    .clickable(onClick = onToggleSubtitle)
                    .padding(horizontal = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("只看有字幕", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Icon(
                    Icons.Default.Check,
                    if (subtitleOnly) "已开启" else "未开启",
                    tint = if (subtitleOnly) scheme.primary else scheme.onSurfaceVariant,
                )
            }
            if (facets.loading && !facets.loaded) {
                InlineLoading(
                    text = "正在加载分类…",
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md),
                    style = MaterialTheme.typography.labelMedium,
                )
            } else if (!facets.error.isNullOrBlank() && !facets.loaded) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "分类加载失败",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error,
                    )
                    TextAction(text = "重试", onClick = onRetryFacets)
                }
            } else {
                if (facets.tags.isNotEmpty()) {
                    FilterSheetSection("标签")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        facets.tags.take(24).forEach { tag ->
                            val name = tag.name.orEmpty()
                            if (name.isNotBlank()) {
                                AsmrFilterChip(
                                    selected = tagId == tag.id,
                                    onClick = { onPickTag(tag.id, name) },
                                    label = { Text(name) },
                                )
                            }
                        }
                    }
                }
                if (facets.circles.isNotEmpty()) {
                    FilterSheetSection("社团")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        facets.circles.take(24).forEach { circle ->
                            val name = circle.name.orEmpty()
                            if (name.isNotBlank()) {
                                AsmrFilterChip(
                                    selected = circleId == circle.id,
                                    onClick = { onPickCircle(circle.id, name) },
                                    label = { Text(name) },
                                )
                            }
                        }
                    }
                }
                if (facets.vas.isNotEmpty()) {
                    FilterSheetSection("声优")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        facets.vas.take(24).forEach { va ->
                            val name = va.name.orEmpty()
                            if (name.isNotBlank()) {
                                AsmrFilterChip(
                                    selected = vaId == va.id,
                                    onClick = { onPickVa(va.id, name) },
                                    label = { Text(name) },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (subtitleOnly || circleId != null || vaId != null || tagId != null) {
                    TextAction(text = "清除筛选", onClick = onClear)
                    Spacer(Modifier.width(Spacing.md))
                }
                TextAction(text = "完成", onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun FilterSheetSection(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = Spacing.sm, bottom = Spacing.xs),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CloudDiscoverGridCard(
    work: CloudWork,
    coverOverride: String? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(asmrShape(Radius.lg))
            .background(asmrRowColor())
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .background(scheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.LibraryMusic,
                null,
                Modifier.width(IconSize.lg),
                tint = scheme.onSurfaceVariant,
            )
            (coverOverride ?: work.coverUrl)?.takeIf { it.isNotBlank() }?.let { cover ->
                AsyncImage(
                    model = coverModel(cover),
                    contentDescription = "封面 " + work.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (work.isR18) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(Spacing.xs)
                        .clip(asmrShape(Radius.xs))
                        .background(scheme.error.copy(alpha = 0.85f))
                        .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
                ) {
                    Text(
                        "R18",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onError,
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        ) {
            Text(
                work.title.ifBlank { "云端作品" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                listOfNotNull(
                    work.sourceId.takeIf { it.isNotBlank() },
                    work.circleName?.takeIf { it.isNotBlank() },
                    work.rateAverage?.let { "★" + it },
                    work.priceText ?: "免费",
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (work.vas.isNotEmpty()) {
                Text(
                    work.vas.take(2).joinToString(" / "),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
