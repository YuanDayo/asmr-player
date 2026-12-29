package com.kiite.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudWork
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

private object CloudCardDim {
    val cover = 64.dp
}

/** 云端作品通用列表卡片（首页云端发现 / 探索页 / 收藏中心复用）。 */
@Composable
fun CloudWorkCard(
    work: CloudWork,
    onClick: () -> Unit,
    badge: String? = null,
    modifier: Modifier = Modifier,
    onPlay: (() -> Unit)? = null,
    /** 非空时在卡片内显示本机收藏爱心；点击爱心切换本机收藏。 */
    localFavorite: Boolean? = null,
    onToggleLocalFavorite: (() -> Unit)? = null,
    /** 外部解析的封面（网络封面缺失时回退本地封面）。 */
    coverOverride: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
            .clip(asmrShape(Radius.md))
            .background(asmrRowColor())
            .then(asmrBorder(asmrShape(Radius.md)))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.gap14, vertical = Spacing.gap10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(CloudCardDim.cover)
                .clip(asmrShape(Radius.xs))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.LibraryMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(IconSize.md),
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
        Spacer(Modifier.width(Spacing.gap10))
        Column(Modifier.weight(1f)) {
            Text(
                work.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                work.circleName?.takeIf { it.isNotBlank() },
                work.sourceId.takeIf { it.isNotBlank() && work.source == CloudSource.DLSITE },
                work.rateAverage?.let { "★" + it },
                work.dlCount?.let { "下载 " + it },
                work.priceText,
                work.discountRate?.takeIf { it > 0 }?.let { "−" + it + "%" },
                work.publisherSummary(),
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!badge.isNullOrBlank()) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (localFavorite != null && onToggleLocalFavorite != null) {
            androidx.compose.material3.IconButton(onClick = onToggleLocalFavorite) {
                Icon(
                    if (localFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (localFavorite) "取消本机收藏" else "加入本机收藏",
                    tint = if (localFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (onPlay != null) {
            androidx.compose.material3.IconButton(onClick = onPlay) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "直接播放 " + work.title,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun CloudWork.publisherSummary(): String? = when {
    source == CloudSource.ASMR_ONE && hasSubtitle -> "有字幕"
    else -> null
}
