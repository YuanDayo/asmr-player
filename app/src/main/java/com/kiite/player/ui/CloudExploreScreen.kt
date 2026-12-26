package com.kiite.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudWork
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

private val ASMR_SORTS = listOf("dl_count" to "热门", "new" to "最新", "rating" to "高分", "release" to "发售", "review" to "评价多", "random" to "随机")
private val DLSITE_SORTS = listOf("owned" to "已购", "free" to "免费", "new" to "新作", "ranking" to "排行", "discount" to "折扣")

/**
 * 云端探索页：双来源（asmr.one / DLsite）的发现、搜索、排序、分页。
 * 列表在 CloudCatalogController 内先过 hideR18 再写入状态；切换来源/排序/搜索词会取消旧请求并丢弃过期响应。
 */
@Composable
fun CloudExploreScreen(
    vm: MainViewModel,
    initialSource: CloudSource = CloudSource.ASMR_ONE,
    onBack: () -> Unit,
    onOpenAsmrDetail: (Long) -> Unit,
    onOpenDlsiteDetail: (String) -> Unit,
) {
    val state by vm.cloudExplore.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var source by remember { mutableStateOf(if (initialSource == CloudSource.DLSITE) CloudSource.DLSITE else CloudSource.ASMR_ONE) }
    var queryInput by remember { mutableStateOf("") }
    var appliedQuery by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(if (source == CloudSource.DLSITE) "owned" else "dl_count") }
    var subtitleOnly by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableIntStateOf(0) }

    BackHandler { onBack() }
    DisposableEffect(Unit) {
        vm.setChromeHidden(true)
        onDispose { vm.setChromeHidden(false) }
    }
    LaunchedEffect(source, appliedQuery, sort, subtitleOnly, settings.hideR18, reloadTick) {
        vm.openCloudExplore(source, appliedQuery, sort, subtitleOnly)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "返回") }
            Text(
                "云端探索",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = { reloadTick++ }) { Icon(Icons.Default.Refresh, "刷新") }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = queryInput,
                onValueChange = { queryInput = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text(if (source == CloudSource.ASMR_ONE) "关键词或 \$tag:… 高级语法" else "关键词 / RJ 编号") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { appliedQuery = queryInput.trim() }),
            )
            Spacer(Modifier.width(Spacing.xs))
            IconButton(onClick = { appliedQuery = queryInput.trim() }) { Icon(Icons.Default.Search, "搜索") }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            FilterChip(
                selected = source == CloudSource.ASMR_ONE,
                onClick = {
                    source = CloudSource.ASMR_ONE
                    sort = "dl_count"
                    subtitleOnly = false
                },
                label = { Text("asmr.one") },
            )
            FilterChip(
                selected = source == CloudSource.DLSITE,
                onClick = {
                    source = CloudSource.DLSITE
                    sort = "owned"
                    subtitleOnly = false
                },
                label = { Text("DLsite") },
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val sorts = if (source == CloudSource.DLSITE) DLSITE_SORTS else ASMR_SORTS
            sorts.forEach { (key, label) ->
                FilterChip(selected = sort == key, onClick = { sort = key }, label = { Text(label) })
            }
            if (source == CloudSource.ASMR_ONE) {
                FilterChip(
                    selected = subtitleOnly,
                    onClick = { subtitleOnly = !subtitleOnly },
                    label = { Text("有字幕") },
                )
            }
        }
        if (settings.hideR18) {
            Text(
                "已按「隐藏 R18」过滤结果；可在设置中调整",
                Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (state.loading && state.items.isEmpty()) {
                item(key = "loading") {
                    InlineLoading(
                        text = "正在加载云端列表…",
                        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (!state.error.isNullOrBlank()) {
                item(key = "error") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
                        Text(
                            state.error!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextAction(text = "重试", onClick = { reloadTick++ })
                    }
                }
            }
            itemsIndexed(state.items, key = { _, w -> w.source.name + ":" + w.key }) { _, work ->
                CloudWorkCard(
                    work = work,
                    onClick = {
                        when (work.source) {
                            CloudSource.ASMR_ONE -> work.numericId?.let(onOpenAsmrDetail)
                            CloudSource.DLSITE -> onOpenDlsiteDetail(work.sourceId)
                            CloudSource.LOCAL -> Unit
                        }
                    },
                )
            }
            if (state.items.isNotEmpty()) {
                item(key = "more") {
                    Column(Modifier.fillMaxWidth().padding(vertical = Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (state.loading) {
                            InlineLoading(text = "正在加载更多…", style = MaterialTheme.typography.labelMedium)
                        } else if (state.hasMore) {
                            TextAction(text = "加载更多", onClick = { vm.loadMoreCloudExplore() })
                        } else {
                            Text(
                                "已到底部",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item(key = "bottom") { Spacer(Modifier.height(Spacing.xl)) }
        }
    }
}
