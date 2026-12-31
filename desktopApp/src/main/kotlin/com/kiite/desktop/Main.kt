package com.kiite.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.kiite.desktop.app.AppState
import com.kiite.desktop.app.NavDestination
import com.kiite.desktop.bootstrap.AppServices
import com.kiite.desktop.ui.KiiteAppRoot
import com.kiite.desktop.ui.theme.KiiteDim
import java.awt.Dimension
import java.awt.Frame
import java.awt.Image
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDropEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.system.exitProcess

private const val WINDOW_TITLE = "Kiite"

fun main() {
    val services = AppServices.create()
    val focusWindow: () -> Unit = {
        SwingUtilities.invokeLater {
            Frame.getFrames().firstOrNull { it.title == WINDOW_TITLE }?.let { f ->
                f.isVisible = true
                f.extendedState = f.extendedState and Frame.ICONIFIED.inv()
                f.toFront()
                f.requestFocus()
            }
        }
    }

    if (!services.acquireSingleInstance(focusWindow)) {
        services.close()
        exitProcess(0)
    }

    Runtime.getRuntime().addShutdownHook(Thread {
        runCatching { services.close() }
    })

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val appState = AppState(services, appScope)
    var composeWindowRef: ComposeWindow? = null
    var trayIconRef: TrayIcon? = null
    val exiting = AtomicBoolean(false)

    fun shutdownApp() {
        if (!exiting.compareAndSet(false, true)) return
        runCatching {
            val frame = composeWindowRef
            if (frame != null && frame.extendedState == Frame.NORMAL && frame.width >= 640 && frame.height >= 480) {
                services.settings.update {
                    it.copy(windowWidth = frame.width, windowHeight = frame.height, windowX = frame.x, windowY = frame.y, windowMaximized = false)
                }
            }
        }
        trayIconRef?.let { icon -> runCatching { SystemTray.getSystemTray().remove(icon) } }
        services.close()
        exitProcess(0)
    }

    fun onWindowClose(window: ComposeWindow) {
        val s = services.settings.current
        val playing = runCatching { services.player.snapshot().isPlaying }.getOrDefault(false)
        if (s.closeToTrayWhenPlaying && playing && SystemTray.isSupported()) {
            window.isVisible = false
            if (!s.closeToTrayPromptShown) {
                appState.closeToTrayPrompt = true
            }
        } else {
            shutdownApp()
        }
    }

    application {
        val s0 = services.settings.current
        val winState = rememberWindowState(
            placement = if (s0.windowMaximized) WindowPlacement.Maximized else WindowPlacement.Floating,
            position = if (s0.windowX != null && s0.windowY != null) WindowPosition.Absolute(s0.windowX.dp, s0.windowY.dp) else WindowPosition.PlatformDefault,
            width = s0.windowWidth.dp.coerceIn(KiiteDim.minWindowWidth, MAX_WIN_DP.dp),
            height = s0.windowHeight.dp.coerceIn(KiiteDim.minWindowHeight, MAX_WIN_DP.dp),
        )
        var isFullScreen by remember { mutableStateOf(false) }
        var preFullScreenPlacement by remember { mutableStateOf(WindowPlacement.Floating) }

        LaunchedEffect(isFullScreen) {
            if (isFullScreen) {
                preFullScreenPlacement = winState.placement
                winState.placement = WindowPlacement.Fullscreen
            } else if (winState.placement == WindowPlacement.Fullscreen) {
                winState.placement = preFullScreenPlacement
            }
        }

        Window(
            onCloseRequest = { composeWindowRef?.let { onWindowClose(it) } },
            state = winState,
            title = WINDOW_TITLE,
        ) {
            composeWindowRef = window

            LaunchedEffect(window) {
                window.minimumSize = Dimension(KiiteDim.minWindowWidth.value.toInt(), KiiteDim.minWindowHeight.value.toInt())
            }

            LaunchedEffect(window) {
                runCatching {
                    DropTarget(window, object : DropTargetAdapter() {
                        override fun drop(dtde: DropTargetDropEvent) {
                            runCatching {
                                dtde.acceptDrop(DnDConstants.ACTION_COPY)
                                val list = dtde.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>
                                val dir = list?.firstOrNull() as? File
                                SwingUtilities.invokeLater {
                                    if (dir != null) appState.requestDropFolder(dir)
                                }
                                dtde.dropComplete(true)
                            }.onFailure { dtde.dropComplete(false) }
                        }
                    })
                }
            }

            LaunchedEffect(Unit) {
                runCatching {
                    if (SystemTray.isSupported() && trayIconRef == null) {
                        val tray = SystemTray.getSystemTray()
                        val icon = TrayIcon(createTrayImage(), WINDOW_TITLE)
                        val menu = PopupMenu()
                        menu.add(MenuItem("显示 Kiite 主窗口").apply { addActionListener { focusWindow() } })
                        menu.add(MenuItem("播放 / 暂停").apply {
                            addActionListener { appScope.launch(Dispatchers.IO) { services.player.togglePlayPause() } }
                        })
                        menu.add(MenuItem("下一首").apply {
                            addActionListener { appScope.launch(Dispatchers.IO) { services.player.next() } }
                        })
                        menu.add(MenuItem("上一首").apply {
                            addActionListener { appScope.launch(Dispatchers.IO) { services.player.previous() } }
                        })
                        menu.addSeparator()
                        menu.add(MenuItem("退出 Kiite").apply { addActionListener { shutdownApp() } })
                        icon.popupMenu = menu
                        icon.addActionListener { focusWindow() }
                        icon.addMouseListener(object : MouseAdapter() {
                            override fun mouseClicked(e: MouseEvent) { if (e.clickCount == 2) focusWindow() }
                        })
                        tray.add(icon)
                        trayIconRef = icon
                    }
                }.onFailure { services.logger.warn("tray", "系统托盘不可用：${it.message}") }
                services.startPlatformServices()
            }

            val smokeExitMs = System.getProperty("kiite.smoke.exitMs")?.toLongOrNull()
            LaunchedEffect(smokeExitMs) {
                if (smokeExitMs != null && smokeExitMs > 0L) {
                    delay(smokeExitMs)
                    shutdownApp()
                }
            }

            Box(
                modifier = Modifier.fillMaxSize().onKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val k = ev.key
                    when {
                        ev.isCtrlPressed && k == Key.Comma -> { appState.nav = NavDestination.SETTINGS; true }
                        ev.isCtrlPressed && k == Key.F -> { appState.nav = NavDestination.LIBRARY; true }
                        ev.isCtrlPressed && k == Key.DirectionLeft -> { services.player.previous(); true }
                        ev.isCtrlPressed && k == Key.DirectionRight -> { services.player.next(); true }
                        k == Key.DirectionLeft -> { services.player.seekRelative(-15_000); true }
                        k == Key.DirectionRight -> { services.player.seekRelative(15_000); true }
                        k == Key.Spacebar -> { services.player.togglePlayPause(); appState.refreshPlayerSnapshot(); true }
                        k == Key.Escape -> {
                            when {
                                isFullScreen -> isFullScreen = false
                                appState.batchPreview != null -> appState.clearBatch()
                                appState.selectedWorkId != null && appState.nav == NavDestination.LIBRARY -> appState.clearDetail()
                            }
                            true
                        }
                        else -> false
                    }
                },
            ) {
                // 常驻视频宿主与主界面同处窗口根 Box：AWT 视频画布按播放页窗格矩形覆盖定位，HWND 全生命周期稳定
                androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                    KiiteAppRoot(app = appState, isFullScreen = isFullScreen, onFullScreenChange = { isFullScreen = it })
                    com.kiite.desktop.ui.VideoHostOverlay(appState)
                }
            }
        }
    }
}

private const val MAX_WIN_DP = 2400

private fun createTrayImage(): Image {
    val size = 32
    val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.color = java.awt.Color(0x5F, 0xC2, 0xCE)
    g.fillRoundRect(0, 0, size, size, 10, 10)
    g.color = java.awt.Color(0x06, 0x2B, 0x2F)
    g.fillPolygon(intArrayOf(12, 12, 23), intArrayOf(9, 23, 16), 3)
    g.dispose()
    return img
}
