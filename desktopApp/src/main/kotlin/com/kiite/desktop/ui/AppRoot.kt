package com.kiite.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import com.kiite.desktop.app.AppState
import com.kiite.desktop.app.NavDestination
import com.kiite.desktop.app.formatMs
import com.kiite.desktop.library.RootHealth
import com.kiite.desktop.ui.pages.HomePage
import com.kiite.desktop.ui.pages.LibraryPage
import com.kiite.desktop.ui.pages.PlayerPage
import com.kiite.desktop.ui.pages.SettingsPage
import com.kiite.desktop.ui.theme.KiiteDesktopTheme
import com.kiite.desktop.ui.theme.KiiteDim
import com.kiite.desktop.ui.theme.KiiteType
import com.kiite.desktop.ui.theme.Radius
import com.kiite.desktop.ui.theme.Spacing
import com.kiite.desktop.ui.theme.kiiteColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import com.kiite.desktop.ui.theme.KSecondaryButton

@Composable
fun KiiteAppRoot(
    app: AppState,
    isFullScreen: Boolean = false,
    onFullScreenChange: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var settingsTick by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        app.refreshAll()
    }

    LaunchedEffect(Unit) {
        while (true) {
            app.refreshPlayerSnapshot()
            delay(500)
        }
    }

    LaunchedEffect(app.notice) {
        val msg = app.notice
        if (msg != null) {
            app.consumeNotice()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val s = remember(settingsTick) { app.services.settings.current }
    val dark = when (s.themeMode) {
        "LIGHT" -> false
        "DARK" -> true
        else -> isSystemDarkTheme()
    }

    KiiteDesktopTheme(dark = dark) {
        val baseDensity = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * s.fontScale)) {
            Surface(modifier = Modifier.fillMaxSize(), color = kiiteColors.background) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (app.rootStatus.health == RootHealth.OFFLINE || app.rootStatus.health == RootHealth.VOLUME_MISMATCH) {
                        RootOfflineBanner(app)
                    }

                    Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        if (!isFullScreen) {
                            NavigationRail(app.nav, onNavigate = { target ->
                                app.nav = target
                                if (target == NavDestination.LIBRARY && app.selectedWorkId == null) app.refreshAll()
                            })
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight().padding(if (isFullScreen) Spacing.sm else Spacing.sm)) {
                            when (app.nav) {
                                NavDestination.HOME -> HomePage(app, onSelectTrack = { _, _ -> })
                                NavDestination.LIBRARY -> LibraryPage(app, onOpenPlayerForTrack = { })
                                NavDestination.PLAYER -> PlayerPage(
                                    app = app,
                                    isFullScreen = isFullScreen,
                                    onToggleFullScreen = { onFullScreenChange(!isFullScreen) },
                                )
                                NavDestination.SETTINGS -> SettingsPage(app, onSettingsUpdated = { settingsTick++ })
                            }
                        }
                    }

                    if (!isFullScreen) {
                        BottomPlayerBar(app, onOpenPlayer = { app.nav = NavDestination.PLAYER })
                    }
                }

                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    SnackbarHost(hostState = snackbarHostState, modifier = Modifier.padding(Spacing.xxl))
                }
            }

            // 切换曲库根 / 拖入文件夹后的显式确认
            app.pendingRootPath?.let { absPath ->
                val folderName = File(absPath).name.ifBlank { absPath }
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { app.pendingRootPath = null },
                    title = { Text(if (app.pendingRootIsRebind) "重新指定当前曲库根位置" else "登记此目录为曲库根目录") },
                    text = {
                        Text(
                            if (app.pendingRootIsRebind) {
                                "将把当前曲库根重新指向文件夹「$folderName」（用于盘符变化或整体移动后恢复原记录）。"
                            } else {
                                "将使用文件夹「$folderName」作为曲库根目录并扫描。源文件不会被复制、改名或修改；V1 为单根目录。"
                            },
                        )
                    },
                    confirmButton = { Button(onClick = { app.confirmPendingRoot() }) { Text("确认") } },
                    dismissButton = { TextButton(onClick = { app.pendingRootPath = null }) { Text("取消") } },
                )
            }

            // 首次最小化到托盘提示
            if (app.closeToTrayPrompt) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { app.closeToTrayPrompt = false },
                    title = { Text("已最小化到系统托盘") },
                    text = { Text("播放仍在后台继续。点击任务栏托盘图标可恢复窗口；也可在设置中关闭「播放中最小化到托盘」。") },
                    confirmButton = {
                        Button(onClick = {
                            app.closeToTrayPrompt = false
                            app.services.settings.update { it.copy(closeToTrayPromptShown = true) }
                        }) { Text("知道了") }
                    },
                )
            }
        }
    }
}

fun isSystemDarkTheme(): Boolean {
    return runCatching {
        val res = com.sun.jna.platform.win32.Advapi32Util.registryGetIntValue(
            com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER,
            "Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
            "AppsUseLightTheme",
        )
        res == 0
    }.getOrDefault(false)
}

@Composable
private fun NavigationRail(current: NavDestination, onNavigate: (NavDestination) -> Unit) {
    Surface(color = kiiteColors.card, modifier = Modifier.width(KiiteDim.navRailWidth).fillMaxHeight()) {
        Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text("Kiite", style = KiiteType.titleLarge, color = kiiteColors.accent, modifier = Modifier.padding(Spacing.sm))
            Spacer(Modifier.height(Spacing.md))
            NavItem("首页", current == NavDestination.HOME) { onNavigate(NavDestination.HOME) }
            NavItem("曲库", current == NavDestination.LIBRARY) { onNavigate(NavDestination.LIBRARY) }
            NavItem("正在播放", current == NavDestination.PLAYER) { onNavigate(NavDestination.PLAYER) }
            NavItem("设置", current == NavDestination.SETTINGS) { onNavigate(NavDestination.SETTINGS) }
        }
    }
}

@Composable
private fun NavItem(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = kiiteColors
    Box(
        modifier = Modifier.fillMaxWidth()
            .background(if (selected) c.accentSoft else c.card, RoundedCornerShape(Radius.card))
            .clickable(onClick = onClick)
            .heightIn(min = KiiteDim.touchTarget)
            .padding(horizontal = Spacing.lg)
            .semantics { contentDescription = "导航到$label" },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, style = KiiteType.bodyStrong, color = if (selected) c.textPrimary else c.textSecondary)
    }
}

@Composable
private fun RootOfflineBanner(app: AppState) {
    Surface(color = kiiteColors.warningBg, modifier = Modifier.fillMaxWidth().height(KiiteDim.bannerHeight)) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (app.rootStatus.health == RootHealth.OFFLINE) "曲库根离线：仅可浏览已有索引与资料，已冻结清理、重定位与删除。"
                else "磁盘卷标识不一致：已暂停自动扫描与重定位。",
                style = KiiteType.caption, color = kiiteColors.warningText, modifier = Modifier.weight(1f), maxLines = 1,
            )
            TextButton(onClick = { app.requestChooseRoot(isRebind = true) }) { Text("重指根位置", color = kiiteColors.warningText) }
        }
    }
}

@Composable
private fun BottomPlayerBar(app: AppState, onOpenPlayer: () -> Unit) {
    val snap = app.playerState.value
    val player = app.services.player
    Surface(color = kiiteColors.card, modifier = Modifier.fillMaxWidth().height(KiiteDim.playerBarHeight)) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Column(modifier = Modifier.weight(1f).clickable(onClick = onOpenPlayer)) {
                Text(snap.title.ifBlank { "未在播放" }, style = KiiteType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${formatMs(snap.positionMs)} / ${formatMs(snap.durationMs)} · ${snap.playMode.label}", style = KiiteType.caption, color = kiiteColors.textSecondary)
            }
            TextButton(onClick = { player.previous(); app.refreshPlayerSnapshot() }) { Text("上一首") }
            Button(onClick = { player.togglePlayPause(); app.refreshPlayerSnapshot() }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) {
                Text(if (snap.isPlaying) "暂停" else "播放")
            }
            TextButton(onClick = { player.next(); app.refreshPlayerSnapshot() }) { Text("下一首") }
            KSecondaryButton(onClick = onOpenPlayer, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text("播放页") }
        }
    }
}
