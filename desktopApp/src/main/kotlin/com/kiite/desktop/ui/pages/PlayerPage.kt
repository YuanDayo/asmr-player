package com.kiite.desktop.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.kiite.desktop.app.AppState
import com.kiite.desktop.app.formatMs
import com.kiite.desktop.playback.QueuePlayMode
import com.kiite.desktop.ui.ScriptPanel
import com.kiite.desktop.ui.theme.DarkKiiteColors
import com.kiite.desktop.ui.theme.KCard
import com.kiite.desktop.ui.theme.KEmptyState
import com.kiite.desktop.ui.theme.KTag
import com.kiite.desktop.ui.theme.KSecondaryButton
import com.kiite.desktop.ui.theme.KiiteDim
import com.kiite.desktop.ui.theme.KiiteType
import com.kiite.desktop.ui.theme.Radius
import com.kiite.desktop.ui.theme.Spacing
import com.kiite.desktop.ui.theme.kiiteColors
import java.awt.Canvas
import java.awt.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun PlayerPage(
    app: AppState,
    isFullScreen: Boolean = false,
    onToggleFullScreen: () -> Unit = {},
) {
    val snap = app.playerState.value
    val scope = rememberCoroutineScope()
    val player = app.services.player
    val currentTrack = remember(snap.currentTrackId) { snap.currentTrackId?.let(app.services.mappers::mapTrackById) }
    val isVideo = currentTrack?.isVideoTrack() == true
    var showScript by remember { mutableStateOf(true) }
    var showQueue by remember { mutableStateOf(false) }
    var videoHwndReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        player.refreshAudioOutputs()
        app.refreshPlayerSnapshot()
    }

    Column(
        modifier = Modifier.fillMaxSize().background(kiiteColors.background).padding(if (isFullScreen) Spacing.md else Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (!isFullScreen) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text("正在播放", style = KiiteType.titleLarge)
                Spacer(Modifier.weight(1f))
                if (isVideo) {
                    KSecondaryButton(onClick = onToggleFullScreen, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text("全屏画面") }
                }
                KSecondaryButton(onClick = { showScript = !showScript }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) {
                    Text(if (showScript) "收起台本侧栏" else "展开台本侧栏")
                }
                KSecondaryButton(onClick = { showQueue = !showQueue }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) {
                    Text(if (showQueue) "收起队列" else "播放队列 (${snap.queueTrackIds.size})")
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(onClick = onToggleFullScreen) { Text("退出全屏 (Esc)") }
            }
        }

        if (snap.currentTrackId == null) {
            KCard(modifier = Modifier.fillMaxWidth().weight(1f)) {
                KEmptyState("当前没有正在播放的曲目，请到曲库选择作品播放") { app.nav = com.kiite.desktop.app.NavDestination.LIBRARY }
            }
            return@Column
        }

        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            // 主播放区：视频或音频信息 + 控制条
            Column(modifier = Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (isVideo && !showQueue) {
                    VideoSurface(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        onHwndChanged = { hwnd ->
                            app.services.setVideoHwnd(hwnd)
                            videoHwndReady = hwnd != null
                        },
                    )
                }

                if (showQueue) {
                    QueuePanel(app, snap.queueTrackIds, snap.queueIndex, modifier = Modifier.fillMaxWidth().weight(1f))
                } else {
                    KCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text(snap.title.ifBlank { currentTrack?.name.orEmpty() }, style = KiiteType.titleMedium, maxLines = 1)
                            Text(
                                listOfNotNull(currentTrack?.let { "相对路径：" + it.relPath }, if (isVideo) "视频模式" else "音频模式", "倍速 ${snap.rate}x").joinToString(" · "),
                                style = KiiteType.caption, color = kiiteColors.textSecondary,
                            )
                        }
                    }
                }

                // 进度与拖动
                var dragTarget by remember { mutableStateOf<Long?>(null) }
                val dur = snap.durationMs.coerceAtLeast(1L)
                val sliderPos = (dragTarget ?: snap.positionMs).coerceIn(0L, dur)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatMs(sliderPos), style = KiiteType.caption, modifier = Modifier.width(KiiteDim.coverSm))
                    Slider(
                        value = sliderPos.toFloat(),
                        onValueChange = { dragTarget = it.toLong() },
                        onValueChangeFinished = {
                            dragTarget?.let { player.seekTo(it) }
                            dragTarget = null
                        },
                        valueRange = 0f..dur.toFloat(),
                        modifier = Modifier.weight(1f).semantics { contentDescription = "播放进度定位滑块" },
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text(formatMs(dur), style = KiiteType.caption, modifier = Modifier.width(KiiteDim.coverSm))
                }

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    KSecondaryButton(onClick = { scope.launch(Dispatchers.IO) { player.previous(); app.refreshPlayerSnapshot() } }) { Text("上一首") }
                    Button(onClick = { player.togglePlayPause(); app.refreshPlayerSnapshot() }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text(if (snap.isPlaying) "暂停" else "播放") }
                    KSecondaryButton(onClick = { player.stop(); app.refreshPlayerSnapshot() }) { Text("停止") }
                    KSecondaryButton(onClick = { scope.launch(Dispatchers.IO) { player.next(); app.refreshPlayerSnapshot() } }) { Text("下一首") }
                    KSecondaryButton(onClick = {
                        val next = when (snap.playMode) {
                            QueuePlayMode.SEQUENCE -> QueuePlayMode.LOOP
                            QueuePlayMode.LOOP -> QueuePlayMode.SHUFFLE
                            QueuePlayMode.SHUFFLE -> QueuePlayMode.REPEAT_ONE
                            QueuePlayMode.REPEAT_ONE -> QueuePlayMode.SEQUENCE
                        }
                        player.setPlayMode(next); app.refreshPlayerSnapshot()
                    }) { Text(snap.playMode.label) }
                }

                // 倍速与音量
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Text("倍速", style = KiiteType.caption)
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { r ->
                        KTag("${r}x", selected = kotlin.math.abs(snap.rate - r) < 0.01f, onClick = { player.setRate(r); app.services.settings.update { s -> s.copy(playbackSpeed = r) }; app.refreshPlayerSnapshot() })
                    }
                    Spacer(Modifier.width(Spacing.md))
                    Text("音量 ${snap.volume}", style = KiiteType.caption)
                    Slider(
                        value = snap.volume.toFloat(),
                        onValueChange = { player.setVolume(it.toInt()); app.refreshPlayerSnapshot() },
                        valueRange = 0f..100f,
                        modifier = Modifier.width(KiiteDim.coverHero),
                    )
                }

                // A-B 循环与睡眠定时
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Text("A-B", style = KiiteType.caption)
                    KSecondaryButton(onClick = { player.abSetPoint().onSuccess { app.showNotice(it) }.onFailure { app.showNotice(it.message) }; app.refreshPlayerSnapshot() }) {
                        Text(
                            when {
                                snap.abState.waitingForEnd -> "设置 B 点"
                                snap.abState.complete -> "重设 A-B"
                                else -> "设置 A 点"
                            },
                        )
                    }
                    if (snap.abState.complete) {
                        KSecondaryButton(onClick = { player.abToggleEnabled(); app.refreshPlayerSnapshot() }) { Text(if (snap.abState.enabled) "停用循环" else "启用循环") }
                        TextButton(onClick = { player.abClear(); app.refreshPlayerSnapshot() }) { Text("清除 A-B") }
                    }

                    Spacer(Modifier.width(Spacing.md))
                    Text("睡眠定时", style = KiiteType.caption)
                    listOf(15, 30, 45, 60).forEach { m ->
                        KTag("${m}分", selected = false, onClick = { player.sleepSetMinutes(m); app.refreshPlayerSnapshot() })
                    }
                    KSecondaryButton(onClick = { player.sleepEndOfTrack(); app.refreshPlayerSnapshot() }) { Text("播完本曲停") }
                    KSecondaryButton(onClick = { player.sleepEndOfWork(); app.refreshPlayerSnapshot() }) { Text("播完本作品停") }
                    if (snap.sleepState.active) {
                        TextButton(onClick = { player.sleepClear(); app.refreshPlayerSnapshot() }) {
                            Text("取消定时 (${formatMs(snap.sleepState.remainingMs)})")
                        }
                    }
                }

                // 音频输出设备
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    KSecondaryButton(onClick = { player.refreshAudioOutputs(); app.refreshPlayerSnapshot() }) { Text("刷新输出设备") }
                    KTag("默认设备", selected = snap.currentAudioOutputId == null, onClick = { player.selectAudioOutput(null); app.refreshPlayerSnapshot() })
                    snap.audioOutputs.forEach { dev ->
                        KTag(dev.name, selected = snap.currentAudioOutputId == dev.id, onClick = { player.selectAudioOutput(dev); app.refreshPlayerSnapshot() })
                    }
                }
                snap.message?.let { Text(it, style = KiiteType.caption, color = kiiteColors.danger) }
            }

            // 右侧：台本侧栏（视频/音频通用；V1 不做引擎内封字幕轨切换）
            if (showScript && !showQueue) {
                Surface(
                    modifier = Modifier.width(KiiteDim.sidebarWidth).fillMaxSize(),
                    color = kiiteColors.card,
                    shape = RoundedCornerShape(Radius.card),
                ) {
                    ScriptPanel(
                        services = app.services,
                        trackId = snap.currentTrackId,
                        positionMs = snap.positionMs,
                        isCurrentTrack = true,
                        onSeekLine = { ms ->
                            scope.launch(Dispatchers.IO) {
                                player.seekTo(ms)
                                if (!player.snapshot().isPlaying) player.togglePlayPause()
                                app.refreshPlayerSnapshot()
                            }
                        },
                        modifier = Modifier.padding(Spacing.md),
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoSurface(modifier: Modifier = Modifier, onHwndChanged: (Long?) -> Unit) {
    var canvasRef by remember { mutableStateOf<Canvas?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            onHwndChanged(null)
            canvasRef = null
        }
    }
    LaunchedEffect(canvasRef) {
        val canvas = canvasRef ?: return@LaunchedEffect
        var tries = 0
        while (tries < 30 && canvas.isDisplayable.not()) {
            kotlinx.coroutines.delay(100)
            tries++
        }
        val hwnd = findHwnd(canvas)
        onHwndChanged(hwnd)
    }

    Box(modifier = modifier.background(DarkKiiteColors.background), contentAlignment = Alignment.Center) {
        SwingPanel(
            modifier = Modifier.fillMaxSize(),
            factory = {
                Canvas().apply {
                    background = Color.BLACK
                    isFocusable = false
                    canvasRef = this
                }
            },
        )
    }
}

/** 获取 AWT Canvas 对应的原生 Win32 HWND（用于 libvlc 视频输出）。 */
private fun findHwnd(component: java.awt.Component): Long? {
    return runCatching {
        val getPeerMethod = java.awt.Component::class.java.getDeclaredMethod("getPeer").apply { trySetAccessible() }
        val peer: Any = getPeerMethod.invoke(component) ?: return@runCatching null
        var cls: Class<*>? = peer.javaClass
        while (cls != null) {
            val m = cls.declaredMethods.firstOrNull { it.name == "getHWnd" && it.parameterCount == 0 }
            if (m != null) {
                m.trySetAccessible()
                val v = m.invoke(peer)
                if (v is Long && v != 0L) return@runCatching v
                if (v is Int && v != 0) return@runCatching v.toLong() and 0xFFFFFFFFL
            }
            cls = cls.superclass
        }
        null
    }.getOrNull()
}

@Composable
private fun QueuePanel(app: AppState, queueIds: List<String>, currentIndex: Int, modifier: Modifier = Modifier) {
    val tracks = remember(queueIds) { queueIds.mapNotNull { app.services.mappers.mapTrackById(it) } }
    KCard(modifier = modifier) {
        LazyColumn(modifier = Modifier.fillMaxSize().padding(Spacing.sm)) {
            items(tracks.size) { idx ->
                val t = tracks[idx]
                Row(
                    modifier = Modifier.fillMaxWidth().padding(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Text("${idx + 1}", style = KiiteType.caption, modifier = Modifier.width(KiiteDim.iconMd))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t.name, style = if (idx == currentIndex) KiiteType.bodyStrong else KiiteType.body, maxLines = 1)
                    }
                    TextButton(onClick = { app.services.player.skipToTrackInQueue(t.trackId); app.refreshPlayerSnapshot() }) { Text("跳转") }
                    TextButton(onClick = { app.services.player.moveInQueue(idx, (idx - 1).coerceAtLeast(0)); app.refreshPlayerSnapshot() }) { Text("上移") }
                    TextButton(onClick = { app.services.player.moveInQueue(idx, (idx + 1).coerceAtMost(tracks.size - 1)); app.refreshPlayerSnapshot() }) { Text("下移") }
                    TextButton(onClick = { app.services.player.removeFromQueue(idx); app.refreshPlayerSnapshot() }) { Text("移出队列") }
                }
            }
        }
    }
}
