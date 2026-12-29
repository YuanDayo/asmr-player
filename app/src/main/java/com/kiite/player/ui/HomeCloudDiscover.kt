package com.kiite.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreHoriz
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudWork
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

private object CloudDiscoverDim {
    val cardWidth = 142.dp
    val coverHeight = 96.dp
}

/**
 * 首页「云端发现」楼层：加载失败 / 断网只影响本楼层，不阻塞首页本地模块；
 * 有旧数据时保留并提示缓存，支持重试。
 */
@Composable
fun CloudDiscoverSection(
    vm: MainViewModel,
    onOpenExplore: (CloudSource) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenAsmrDetail: (Long) -> Unit,
    onOpenDlsiteDetail: (String) -> Unit,
) {
    val state by vm.cloudHomeFeed.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var source by remember { mutableStateOf(CloudSource.ASMR_ONE) }
    LaunchedEffect(Unit) { vm.loadCloudHomeFeed() }

    AsmrCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Cloud,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = Spacing.xs).size(IconSize.sm),
                )
                Text(
                    "云端发现",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onOpenFavorites) {
                    Icon(Icons.Default.FavoriteBorder, "收藏中心", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onOpenExplore(source) }) {
                    Icon(Icons.Default.MoreHoriz, "浏览全部", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                AsmrFilterChip(
                    selected = source == CloudSource.ASMR_ONE,
                    onClick = { source = CloudSource.ASMR_ONE },
                    label = { Text("asmr.one", style = MaterialTheme.typography.labelMedium) },
                )
                AsmrFilterChip(
                    selected = source == CloudSource.DLSITE,
                    onClick = { source = CloudSource.DLSITE },
                    label = { Text("DLsite 音声", style = MaterialTheme.typography.labelMedium) },
                )
                if (state.stale) {
                    Text(
                        "缓存数据 · 点击刷新",
                        modifier = Modifier.clickable { vm.loadCloudHomeFeed() },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!state.error.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        state.error!!,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { vm.loadCloudHomeFeed() }) {
                        Icon(Icons.Default.Refresh, "重试", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            val list = if (source == CloudSource.ASMR_ONE) state.asmr else state.dlsite
            val sortLabel = when {
                source == CloudSource.DLSITE -> "已购 / 免费"
                settings.hideR18 -> "热门 · 已隐藏 R18"
                else -> "热门"
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    sortLabel,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TextAction(
                    text = if (source == CloudSource.ASMR_ONE) "浏览全部 · 筛选分类" else "浏览全部 · 排序筛选",
                    onClick = { onOpenExplore(source) },
                )
            }
            when {
                state.loading && list.isEmpty() -> Text(
                    "正在加载云端内容…",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Spacing.md),
                )
                list.isEmpty() && state.error == null -> Text(
                    "暂无可显示的云端作品",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Spacing.md),
                )
                list.isNotEmpty() -> Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.gap10),
                ) {
                    list.forEach { work ->
                        CloudDiscoverCard(
                            work = work,
                            coverOverride = rememberCloudWorkCover(vm, work),
                            onClick = {
                                when (work.source) {
                                    CloudSource.ASMR_ONE -> work.numericId?.let(onOpenAsmrDetail)
                                    CloudSource.DLSITE -> onOpenDlsiteDetail(work.sourceId)
                                    CloudSource.LOCAL -> Unit
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudDiscoverCard(work: CloudWork, coverOverride: String? = null, onClick: () -> Unit) {
    Column(
        Modifier
            .width(CloudDiscoverDim.cardWidth)
            .clip(asmrShape(Radius.md))
            .clickable(onClick = onClick)
            .padding(bottom = Spacing.xs),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(CloudDiscoverDim.coverHeight)
                .clip(asmrShape(Radius.xs))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.LibraryMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(IconSize.lg),
            )
            (coverOverride ?: work.coverUrl)?.takeIf { it.isNotBlank() }?.let { cover ->
                AsyncImage(
                    model = coverModel(cover),
                    contentDescription = "封面 " + work.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            work.title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = listOfNotNull(
            work.circleName?.takeIf { it.isNotBlank() },
            work.rateAverage?.let { "★" + it },
            work.priceText,
            work.discountRate?.takeIf { it > 0 }?.let { "−" + it + "%" },
        ).joinToString(" · ")
        if (meta.isNotBlank()) {
            Text(
                meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
