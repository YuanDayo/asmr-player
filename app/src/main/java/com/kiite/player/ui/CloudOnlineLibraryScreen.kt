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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.core.CloudSource
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.Spacing

private val ONLINE_ASMR_SORTS = listOf("dl_count" to "热门", "new" to "最新", "rating" to "高分", "release" to "发售")
private val ONLINE_DLSITE_SORTS = listOf("owned" to "已购", "free" to "免费", "new" to "新作", "ranking" to "排行", "discount" to "折扣")

/** 曲库内的「只看在线作品」视图：直接浏览在线作品、打开云端详情或点播放键直接播放。 */
@Composable
fun CloudOnlineLibraryScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenAsmrDetail: (Long) -> Unit,
    onOpenDlsiteDetail: (String) -> Unit,
) {
    val state by vm.cloudExplore.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var source by remember { mutableStateOf(CloudSource.DLSITE) }
    var sort by remember { mutableStateOf("owned") }
    var reloadTick by remember { mutableIntStateOf(0) }
    BackHandler { onBack() }
    DisposableEffect(Unit) {
        vm.setChromeHidden(true)
        onDispose { vm.setChromeHidden(false) }
    }
    LaunchedEffect(source, sort, settings.hideR18, reloadTick) {
        vm.openCloudExplore(source, query = "", sort = sort, subtitleOnly = false)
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
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "返回曲库") }
            Text(
                "在线作品",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = { reloadTick++ }) { Icon(Icons.Default.Refresh, "刷新在线作品") }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            FilterChip(
                selected = source == CloudSource.DLSITE,
                onClick = { source = CloudSource.DLSITE; sort = "owned" },
                label = { Text("DLsite") },
            )
            FilterChip(
                selected = source == CloudSource.ASMR_ONE,
                onClick = { source = CloudSource.ASMR_ONE; sort = "dl_count" },
                label = { Text("asmr.one") },
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            val sorts = if (source == CloudSource.DLSITE) ONLINE_DLSITE_SORTS else ONLINE_ASMR_SORTS
            sorts.forEach { (key, label) ->
                FilterChip(selected = sort == key, onClick = { sort = key }, label = { Text(label) })
            }
        }
        if (settings.hideR18) {
            Text(
                "已按「隐藏 R18」过滤在线作品",
                Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (state.loading && state.items.isEmpty()) {
                item(key = "loading") {
                    InlineLoading(
                        text = "正在加载在线作品…",
                        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (!state.error.isNullOrBlank()) {
                item(key = "error") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
                        Text(state.error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        TextAction(text = "重试", onClick = { reloadTick++ })
                    }
                }
            }
            itemsIndexed(state.items, key = { _, w -> w.source.name + ":" + w.key }) { _, work ->
                CloudWorkCard(
                    work = work,
                    badge = when {
                        work.source == CloudSource.DLSITE && work.purchased == true -> "已购"
                        work.priceText == "免费" || work.priceText == "0" -> "免费"
                        else -> null
                    },
                    onClick = {
                        when (work.source) {
                            CloudSource.ASMR_ONE -> work.numericId?.let(onOpenAsmrDetail)
                            CloudSource.DLSITE -> onOpenDlsiteDetail(work.sourceId)
                            CloudSource.LOCAL -> Unit
                        }
                    },
                    onPlay = { vm.quickPlayCloudWork(work) },
                )
            }
            if (state.items.isNotEmpty() && state.hasMore && state.source == CloudSource.ASMR_ONE) {
                item(key = "more") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        if (state.loading) InlineLoading(text = "正在加载更多…", style = MaterialTheme.typography.labelMedium)
                        else TextAction(text = "加载更多", onClick = { vm.loadMoreCloudExplore() })
                    }
                }
            }
            item(key = "bottom") { Spacer(Modifier.height(Spacing.xl)) }
        }
    }
}
