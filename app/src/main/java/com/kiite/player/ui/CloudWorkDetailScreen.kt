package com.kiite.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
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
import com.kiite.player.core.AsmrOneWork
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudTrack
import com.kiite.player.core.TimeFormat
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

private object CloudDetailDim {
    val cover = 132.dp
    val thumb = 56.dp
}

/**
 * 云端作品详情（阶段 2）：asmr.one 完整链路（元数据、文件树选轨、在线播放、本机收藏、字幕标记），
 * DLsite 首期只展示基础元信息与官方页兜底。
 */
@Composable
fun CloudWorkDetailScreen(
    vm: MainViewModel,
    source: CloudSource,
    id: String,
    onBack: () -> Unit,
    onDownloadAsmr: (AsmrOneWork) -> Unit = {},
    onOpenDlsiteWeb: (String) -> Unit = {},
) {
    val detail by vm.cloudDetail.collectAsStateWithLifecycle()
    val favorites by vm.localFavorites.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val currentRemote by vm.currentRemote.collectAsStateWithLifecycle()
    var lowQuality by remember(id) { mutableStateOf(false) }

    LaunchedEffect(source, id) { vm.openCloudDetail(source, id) }
    DisposableEffect(Unit) {
        vm.setChromeHidden(true)
        onDispose {
            vm.setChromeHidden(false)
            vm.closeCloudDetail()
        }
    }
    BackHandler { onBack() }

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
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, "返回")
            }
            Text(
                "云端详情",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = { vm.retryCloudDetail(lowQuality) }) {
                Icon(Icons.Default.Refresh, "刷新")
            }
        }
        val work = detail.work
        when {
            detail.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                InlineLoading(text = "正在加载云端详情…", style = MaterialTheme.typography.bodyMedium)
            }
            !detail.error.isNullOrBlank() -> Column(
                Modifier.fillMaxSize().padding(Spacing.xl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    detail.error!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.lg))
                com.kiite.player.ui.components.PrimaryAction(
                    text = "重试",
                    onClick = { vm.retryCloudDetail(lowQuality) },
                )
            }
            work == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("没有找到作品", style = MaterialTheme.typography.bodyMedium)
            }
            settings.hideR18 && detail.isBlockedByR18 -> Column(
                Modifier.fillMaxSize().padding(Spacing.xl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "该作品为成人内容，已按「隐藏 R18」设置隐藏",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.lg))
                com.kiite.player.ui.components.SecondaryAction(text = "返回", onClick = onBack)
            }
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                item(key = "header") {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier
                                .size(CloudDetailDim.cover)
                                .clip(asmrShape(Radius.lg))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            work.coverUrl?.let { cover ->
                                AsyncImage(
                                    model = cover,
                                    contentDescription = "作品封面",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.width(Spacing.lg))
                        Column(Modifier.weight(1f)) {
                            Text(
                                work.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                listOfNotNull(
                                    work.circleName,
                                    work.vas.take(3).takeIf { it.isNotEmpty() }?.joinToString("/"),
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val meta = listOfNotNull(
                                work.sourceId.takeIf { it.isNotBlank() },
                                work.releaseDate,
                                work.durationSec?.let { TimeFormat.clock(it * 1000L) },
                                work.rateAverage?.let { "★" + it },
                                work.dlCount?.let { "下载 " + it },
                                work.priceText,
                            ).joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Spacer(Modifier.height(Spacing.xs))
                                Text(
                                    meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (work.tags.isNotEmpty()) {
                                Spacer(Modifier.height(Spacing.xs))
                                Text(
                                    work.tags.take(8).joinToString(" · ") { "#" + it },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                item(key = "actions") {
                    val isFavorite = favorites.any { it.work.key == work.key }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        com.kiite.player.ui.components.SecondaryAction(
                            text = if (isFavorite) "已收藏" else "本机收藏",
                            icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            onClick = { vm.toggleLocalFavorite(work) },
                        )
                        if (detail.source == CloudSource.ASMR_ONE) {
                            com.kiite.player.ui.components.PrimaryAction(
                                text = "播放全部",
                                icon = Icons.Default.PlayArrow,
                                enabled = detail.mainTracks.isNotEmpty(),
                                onClick = { vm.playCloudTracks(work, detail.mainTracks, 0) },
                            )
                            detail.asmrWork?.let { asmr ->
                                com.kiite.player.ui.components.SecondaryAction(
                                    text = "下载",
                                    icon = Icons.Default.Download,
                                    onClick = { onDownloadAsmr(asmr) },
                                )
                            }
                        }
                    }
                }
                if (detail.source == CloudSource.ASMR_ONE) {
                    item(key = "quality") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (lowQuality) "音质：省流优先（有低码率流时）" else "音质：默认原流",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            com.kiite.player.ui.components.TextAction(
                                text = if (lowQuality) "切回原流" else "省流优先",
                                onClick = {
                                    val next = !lowQuality
                                    lowQuality = next
                                    vm.reloadAsmrDetail(next)
                                },
                            )
                        }
                    }
                    item(key = "main-header") {
                        Text(
                            "曲目（" + detail.mainTracks.size + "）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (detail.mainTracks.isEmpty()) {
                        item(key = "tracks-empty") {
                            Text(
                                "文件树里没有可播放的音频",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    itemsIndexed(detail.mainTracks, key = { _, t -> "main:" + t.stableKey }) { index, track ->
                        CloudTrackRow(
                            track = track,
                            playing = currentRemote?.stableKey == track.stableKey,
                            onClick = { vm.playCloudTracks(work, detail.mainTracks, index) },
                        )
                    }
                    if (detail.bonusTracks.isNotEmpty()) {
                        item(key = "bonus-header") {
                            Column(Modifier.padding(top = Spacing.md)) {
                                HorizontalDivider()
                                Spacer(Modifier.height(Spacing.sm))
                                Text(
                                    "特典 / 附赠（默认不连播，点击单曲播放）",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        itemsIndexed(detail.bonusTracks, key = { _, t -> "bonus:" + t.stableKey }) { _, track ->
                            CloudTrackRow(
                                track = track,
                                playing = currentRemote?.stableKey == track.stableKey,
                                onClick = { vm.playCloudTracks(work, listOf(track), 0) },
                            )
                        }
                    }
                    item(key = "source-foot") {
                        Spacer(Modifier.height(Spacing.lg))
                        Text(
                            "在线流为 asmr.one 镜像提供的公开播放地址；断网或镜像异常时可重试，字幕加载失败不影响音频。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    item(key = "dlsite-info") {
                        Column(Modifier.padding(top = Spacing.md)) {
                            HorizontalDivider()
                            Spacer(Modifier.height(Spacing.sm))
                            Text(
                                "DLsite 作品详情（基础信息）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                if (work.purchased == true) {
                                    "已购。曲目列表与在线播放可在应用内下载后本地播放，或打开官方页面。"
                                } else {
                                    "未购。应用内不提供完整版在线播放，请在官方页面查看或购买。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(Spacing.sm))
                            com.kiite.player.ui.components.SecondaryAction(
                                text = "打开官方页面",
                                icon = Icons.Default.Language,
                                onClick = { onOpenDlsiteWeb(work.sourceId) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudTrackRow(
    track: CloudTrack,
    playing: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(asmrShape(Radius.md))
            .background(if (playing) MaterialTheme.colorScheme.primaryContainer else asmrRowColor())
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.gap10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.PlayArrow,
            contentDescription = "播放 " + track.title,
            tint = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(IconSize.md),
        )
        Spacer(Modifier.width(Spacing.gap10))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (playing) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val badges = listOfNotNull(
                track.durationMs?.takeIf { it > 0 }?.let { TimeFormat.clock(it) },
                track.subtitleRef?.let { "字幕" },
                track.format?.uppercase()?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (badges.isNotBlank()) {
                Text(
                    badges,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
