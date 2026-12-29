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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.LocalBottomBarInset
import com.kiite.player.ui.theme.LocalTopBarMetrics
import com.kiite.player.ui.theme.Spacing

/**
 * 底部一级页「云端」：收藏中心、独立的云端发现入口、DLsite 已购与下载任务。
 * DLsite / kikoeru 的探索、来源与搜索统一收进 [CloudDiscoverScreen]。
 */
@Composable
fun CloudScreen(
    vm: MainViewModel,
    onOpenCloudSearch: (source: String, query: String?) -> Unit,
    onOpenDownloads: () -> Unit,
    onOverlayChange: (Boolean) -> Unit,
    onOpenProfile: () -> Unit = {},
) {
    val cloudNav = rememberCloudNavState()
    val tasks by vm.downloadTasks.collectAsStateWithLifecycle()
    val favState by vm.cloudFavoritesState.collectAsStateWithLifecycle()
    var showAllTasks by remember { mutableStateOf(false) }
    LaunchedEffect(cloudNav.stack) { onOverlayChange(cloudNav.isOpen) }
    DisposableEffect(Unit) { onDispose { onOverlayChange(false) } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.md,
                end = Spacing.md,
                top = LocalTopBarMetrics.current.total + Spacing.md,
                bottom = LocalBottomBarInset.current + Spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.itemGap),
        ) {
            item(key = "cloud-header") {
                Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs)) {
                    Text(
                        "云端",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "DLsite · kikoeru（asmr.one）发现、收藏与下载",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "cloud-kikoeru-account") {
                TapCard(onClick = onOpenProfile) {
                    Row(
                        Modifier.fillMaxWidth().padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Person,
                            null,
                            Modifier.size(IconSize.md),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Column(Modifier.weight(1f)) {
                            Text("kikoeru（asmr.one）账号", style = MaterialTheme.typography.titleSmall)
                            val expired = !favState.asmrLoggedIn && !favState.asmrError.isNullOrBlank()
                            Text(
                                when {
                                    favState.asmrLoggedIn -> "已登录 · " + (favState.asmrAccountName ?: "账号") + " · 同步收藏"
                                    expired -> "登录已失效 · 点击重新登录"
                                    else -> "未登录 · 点击登录并同步喜欢与歌单"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            if (favState.asmrLoggedIn) "账号" else "登录",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "cloud-discover-entry") {
                TapCard(onClick = { cloudNav.openDiscover() }) {
                    Row(
                        Modifier.fillMaxWidth().padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Cloud,
                            null,
                            Modifier.size(IconSize.md),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Column(Modifier.weight(1f)) {
                            Text("云端发现", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "DLsite / kikoeru 热门探索 · 搜索入口 · 来源浏览",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "cloud-quick-favorites") {
                TapCard(onClick = { cloudNav.openFavorites() }) {
                    Row(
                        Modifier.fillMaxWidth().padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Favorite,
                            null,
                            Modifier.size(IconSize.md),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Column(Modifier.weight(1f)) {
                            Text("收藏中心", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "本机收藏 · DLsite 收藏 · kikoeru 喜欢与歌单",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "cloud-purchases") {
                TapCard(onClick = { onOpenCloudSearch("dlsite", null) }) {
                    Row(
                        Modifier.fillMaxWidth().padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.ShoppingCart,
                            null,
                            Modifier.size(IconSize.md),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Column(Modifier.weight(1f)) {
                            Text("DLsite 已购作品", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "登录 DLsite 后查看已购，并可直接下载到本地",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "cloud-downloads") {
                AsmrCard {
                    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "下载任务",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onOpenDownloads) {
                                Icon(
                                    Icons.Default.Download,
                                    "下载管理",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (tasks.isEmpty()) {
                            Text(
                                "暂无下载任务",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = Spacing.sm),
                            )
                        } else {
                            val visibleTasks = if (showAllTasks) tasks else tasks.take(5)
                            visibleTasks.forEachIndexed { index, task ->
                                if (index > 0) {
                                    Spacer(Modifier.height(Spacing.sm))
                                }
                                DownloadTaskRow(
                                    task = task,
                                    onPause = { vm.pauseDownloadTask(task.id) },
                                    onResume = { vm.resumeDownloadTask(task.id) },
                                    onCancel = { vm.cancelDownloadTask(task.id) },
                                    onRemove = { vm.removeDownloadTask(task.id) },
                                    onExtract = { vm.extractDownloaded(task.id) },
                                )
                            }
                            if (tasks.size > 5) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    IconButton(onClick = { showAllTasks = !showAllTasks }) {
                                        Icon(
                                            if (showAllTasks) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            if (showAllTasks) "收起下载任务" else "展开全部下载任务（共 " + tasks.size + " 项）",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // 二级 / 三级页（发现 / 收藏 / 详情 / 网页 / 选文件）整页推入推出
        androidx.compose.animation.AnimatedVisibility(
            visible = cloudNav.isOpen,
            enter = com.kiite.player.ui.theme.pagePushIn(),
            exit = com.kiite.player.ui.theme.pagePushOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                CloudNavHost(
                    vm = vm,
                    nav = cloudNav,
                    onOpenCloudSearch = { source, query ->
                        cloudNav.clear()
                        onOpenCloudSearch(source, query)
                    },
                )
            }
        }
    }
}
