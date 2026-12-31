package com.kiite.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.kiite.desktop.app.AppState
import com.kiite.desktop.app.NavDestination
import com.kiite.desktop.platform.AwtHwndLocator
import com.kiite.desktop.ui.theme.DarkKiiteColors
import com.kiite.desktop.ui.theme.Spacing
import kotlinx.coroutines.delay
import java.awt.Canvas
import java.awt.Color
import kotlin.math.roundToInt

/**
 * 播放页视频占位区：只负责报告视频窗格在窗口根坐标系中的像素矩形，
 * 真正的 AWT Canvas 由 [VideoHostOverlay] 常驻承载，避免页面切换/首次起播时句柄重建或来不及设置。
 */
@Composable
fun VideoPanePlaceholder(app: AppState, modifier: Modifier = Modifier) {
    DisposableEffect(Unit) {
        onDispose { app.videoPaneBounds = null }
    }
    Box(
        modifier = modifier
            .background(DarkKiiteColors.background)
            .onGloballyPositioned { coords -> app.videoPaneBounds = coords.boundsInRoot() },
    )
}

/**
 * 常驻视频宿主：整个窗口生命周期内只创建一个 AWT Canvas，HWND 稳定不变，
 * 应用启动即把句柄交给播放引擎，因此视频起播、切歌、跨页返回都直接嵌入同一画布。
 * 非播放页/非视频/队列展开时把画布移到窗口外并缩为 1dp，保留实现但不遮挡其它页面。
 */
@Composable
fun VideoHostOverlay(app: AppState) {
    var canvasRef by remember { mutableStateOf<Canvas?>(null) }
    val bounds = app.videoPaneBounds
    val visible = app.nav == NavDestination.PLAYER && bounds != null && bounds.width > 8f && bounds.height > 8f
    val density = LocalDensity.current

    DisposableEffect(Unit) {
        onDispose { app.services.setVideoHwnd(null) }
    }
    LaunchedEffect(canvasRef) {
        val canvas = canvasRef ?: return@LaunchedEffect
        var tries = 0
        while (tries < 50) {
            val hwnd = AwtHwndLocator.locate(canvas)
            if (hwnd != null) {
                // 引擎可能在本次下发后立即起播（含恢复进度的等待），放 IO 线程避免卡住 UI 帧
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.services.setVideoHwnd(hwnd) }
                break
            }
            delay(60)
            tries++
        }
    }

    val modifier = if (visible && bounds != null) {
        Modifier
            .offset { IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()) }
            .size(
                with(density) { bounds.width.toDp() },
                with(density) { bounds.height.toDp() },
            )
    } else {
        Modifier.offset { IntOffset(-10000, -10000) }.size(Spacing.xxs, Spacing.xxs)
    }

    SwingPanel(
        modifier = modifier,
        factory = {
            Canvas().apply {
                background = Color.BLACK
                isFocusable = false
                canvasRef = this
            }
        },
    )
}
