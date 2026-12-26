package com.kiite.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kiite.player.core.AsmrOneWork
import com.kiite.player.core.CloudWork
import com.kiite.player.ui.theme.AccentFill
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Stroke
import com.kiite.player.ui.theme.TouchTarget
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.utils.PressFeedbackType

private object CloudShelfDim {
    val rowCover = 48.dp
    val cardCover = 150.dp
    val cardCoverLarge = 280.dp
    val sectionTickHeight = 13.dp
}

/** 曲库「云端待下载」区的一项：asmr.one 喜欢 / 本机收藏（云端）或 DLsite 已购未下载。 */
internal data class CloudShelfItem(
    val work: CloudWork,
    val badge: String,
    /** asmr.one 来源的旧下载/详情入口需要 AsmrOneWork；未转换成功时为 null。 */
    val asmrWork: AsmrOneWork? = null,
)

@Composable
internal fun CloudShelfHeader(count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Spacing.lg, end = Spacing.md, top = Spacing.gap14, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(Stroke.medium)
                .height(CloudShelfDim.sectionTickHeight)
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(Spacing.sm))
        MiuixText("云端待下载　" + count + " 部", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.weight(1f))
        Text(
            "asmr.one 喜欢 / 本机收藏 / DLsite 已购未下载",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun CloudShelfRow(
    item: CloudShelfItem,
    downloading: Boolean,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
) {
    val work = item.work
    MiuixCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
            .then(asmrBorder(asmrShape(Radius.md))),
        color = asmrRowColor(),
        cornerRadius = Radius.md,
        insideMargin = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onOpen,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShelfCover(work, Modifier.size(CloudShelfDim.rowCover))
            Spacer(Modifier.width(Spacing.gap14))
            Column(Modifier.weight(1f)) {
                MiuixText(
                    work.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                work.sourceId.takeIf { it.isNotBlank() }?.let { code ->
                    MiuixText(
                        code,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val meta = shelfMeta(work)
                if (meta.isNotBlank()) {
                    MiuixText(
                        meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(Spacing.xxs))
                ShelfBadge(item.badge)
            }
            ShelfDownloadButton(work.title, downloading, onDownload)
        }
    }
}

@Composable
internal fun CloudShelfCard(
    item: CloudShelfItem,
    downloading: Boolean,
    large: Boolean,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
) {
    val work = item.work
    val coverHeight = if (large) CloudShelfDim.cardCoverLarge else CloudShelfDim.cardCover
    MiuixCard(
        modifier = modifier.then(asmrBorder(asmrShape(Radius.sm))),
        color = asmrRowColor(),
        cornerRadius = Radius.sm,
        insideMargin = PaddingValues(Spacing.itemGap),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onOpen,
    ) {
        ShelfCover(
            work,
            Modifier
                .fillMaxWidth()
                .height(coverHeight),
            corner = Radius.xs,
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.height(Spacing.itemGap))
        MiuixText(
            work.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        work.sourceId.takeIf { it.isNotBlank() }?.let { code ->
            MiuixText(
                code,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val meta = shelfMeta(work)
        if (meta.isNotBlank()) {
            MiuixText(
                meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ShelfBadge(item.badge)
            Spacer(Modifier.weight(1f))
            ShelfDownloadButton(work.title, downloading, onDownload)
        }
    }
}

@Composable
private fun ShelfCover(
    work: CloudWork,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp = Radius.xs,
    contentScale: ContentScale = ContentScale.Crop,
) {
    Box(
        modifier
            .clip(asmrShape(corner))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Default.LibraryMusic,
            contentDescription = null,
            modifier = Modifier.size(IconSize.md),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        work.coverUrl?.takeIf { it.isNotBlank() }?.let { cover ->
            AsyncImage(
                model = coverModel(cover),
                contentDescription = "封面 " + work.title,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun ShelfBadge(text: String) {
    Text(
        text,
        Modifier
            .clip(asmrShape(Radius.xl))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = AccentFill.tile))
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ShelfDownloadButton(title: String, downloading: Boolean, onClick: () -> Unit) {
    val description = if (downloading) "正在下载 " + title else "下载 " + title
    IconButton(
        onClick = onClick,
        enabled = !downloading,
        modifier = Modifier
            .size(TouchTarget.min)
            .semantics { contentDescription = description },
    ) {
        if (downloading) {
            CircularProgressIndicator(
                modifier = Modifier.size(IconSize.sm),
                strokeWidth = Stroke.thin,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Icon(
                Icons.Default.Download,
                contentDescription = description,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(IconSize.md),
            )
        }
    }
}

private fun shelfMeta(work: CloudWork): String = listOfNotNull(
    work.circleName?.takeIf { it.isNotBlank() },
    work.releaseDate?.takeIf { it.isNotBlank() },
    work.rateAverage?.let { "★" + it },
).joinToString(" · ")
