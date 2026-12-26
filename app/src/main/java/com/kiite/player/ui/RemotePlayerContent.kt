package com.kiite.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kiite.player.core.RemoteTrackDescriptor
import com.kiite.player.core.TimeFormat
import com.kiite.player.domain.RemoteSubtitleUi
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.theme.ControlSize
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

private object RemotePlayerDim {
    val cover = 180.dp
    val playIcon = 56.dp
}

/**
 * 远端曲目的播放页（阶段 2 适配）：标题 / 艺术家 / 封面 / 进度条 / 播放控制 + 匹配字幕。
 * 本地专属入口（台本选取、书签、图片、封面手势等）在远端曲目上不显示。
 */
@Composable
fun RemotePlayerContent(
    vm: MainViewModel,
    remote: RemoteTrackDescriptor,
    onExit: () -> Unit,
) {
    BackHandler { onExit() }
    val ui by vm.player.collectAsStateWithLifecycle()
    val subtitle by vm.remoteSubtitle.collectAsStateWithLifecycle()
    val duration = ui.durationMs.coerceAtLeast(0L)
    val position = ui.positionMs.coerceAtLeast(0L)
    val scroll = rememberScrollState()

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onExit) {
                Icon(Icons.Default.KeyboardArrowDown, "收起播放页")
            }
            Text(
                "正在播放",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Box(
            Modifier
                .fillMaxWidth()
                .height(RemotePlayerDim.cover)
                .clip(asmrShape(Radius.xl))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(IconSize.hero),
            )
            remote.coverUrl?.takeIf { it.isNotBlank() }?.let { cover ->
                AsyncImage(
                    model = cover,
                    contentDescription = "正在播放的封面",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        Text(
            remote.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        remote.artist?.takeIf { it.isNotBlank() }?.let { artist ->
            Spacer(Modifier.height(Spacing.xs))
            Text(
                artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(Spacing.lg))
        Slider(
            value = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
            onValueChange = { fraction ->
                if (duration > 0) vm.seekTo((fraction * duration).toLong())
            },
            enabled = duration > 0,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                TimeFormat.clock(position),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                TimeFormat.clock(duration),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.previous() }, modifier = Modifier.size(ControlSize.transport)) {
                Icon(
                    Icons.Default.SkipPrevious,
                    "上一首",
                    modifier = Modifier.size(IconSize.lg),
                )
            }
            Spacer(Modifier.width(Spacing.lg))
            IconButton(onClick = { vm.playPause() }, modifier = Modifier.size(RemotePlayerDim.playIcon)) {
                Icon(
                    if (ui.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (ui.isPlaying) "暂停" else "播放",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(IconSize.lg),
                )
            }
            Spacer(Modifier.width(Spacing.lg))
            IconButton(onClick = { vm.next() }, modifier = Modifier.size(ControlSize.transport)) {
                Icon(
                    Icons.Default.SkipNext,
                    "下一首",
                    modifier = Modifier.size(IconSize.lg),
                )
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        Text(
            "字幕",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(Spacing.xs))
        RemoteSubtitlePanel(subtitle, position, duration)
        Spacer(Modifier.height(Spacing.xl))
    }
}

@Composable
private fun RemoteSubtitlePanel(subtitle: RemoteSubtitleUi, positionMs: Long, durationMs: Long) {
    when {
        subtitle.loading -> InlineLoading(
            text = "字幕加载中…",
            style = MaterialTheme.typography.labelMedium,
        )
        !subtitle.error.isNullOrBlank() -> Text(
            subtitle.error!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        subtitle.parsed == null -> Text(
            "没有匹配到字幕",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        subtitle.parsed!!.timedLines.isNotEmpty() -> {
            val lines = subtitle.parsed!!.timedLines
            val current = lines.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)
            val window = maxOf(0, current - 4)..minOf(lines.lastIndex, current + 4)
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                for (i in window) {
                    val line = lines[i]
                    val active = i == current
                    Text(
                        line.text,
                        style = if (active) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (durationMs <= 0L) Spacer(Modifier.height(Spacing.xs))
        }
        else -> Text(
            subtitle.parsed!!.plainText.take(4000),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
