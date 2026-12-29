package com.kiite.player.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import com.kiite.player.core.AsmrOneWork
import com.kiite.player.core.CloudSource
import com.kiite.player.domain.CloudRoute
import com.kiite.player.domain.CloudRouteStack
import com.kiite.player.domain.stateKey

/** Compose 侧的云端二级导航状态：包装纯栈逻辑，变化触发重组。 */
@Stable
class CloudNavState(initial: CloudRouteStack = CloudRouteStack()) {
    var stack by mutableStateOf(initial)
        private set

    /** 最近一次导航方向：入栈 = true（前进），出栈 = false（返回）。 */
    var forward by mutableStateOf(true)
        private set

    val current: CloudRoute? get() = stack.current
    val isOpen: Boolean get() = stack.isOpen

    fun openFavorites() {
        forward = true
        stack = stack.openFavorites()
    }

    fun openDiscover() {
        forward = true
        stack = stack.openDiscover()
    }

    fun openDetail(source: CloudSource, id: String) {
        forward = true
        stack = stack.openDetail(source, id)
    }

    fun openWeb(code: String, url: String) {
        forward = true
        stack = stack.openWeb(code, url)
    }

    fun openPicker(work: AsmrOneWork) {
        forward = true
        stack = stack.openPicker(work)
    }

    fun back() {
        forward = false
        stack = stack.back()
    }

    fun clear() {
        stack = stack.clear()
    }
}

@Composable
fun rememberCloudNavState(): CloudNavState = remember { CloudNavState() }

/**
 * 云端二级页统一宿主（B1/B2）。
 *
 * 首页「云端发现 / 收藏中心」与曲库「搜索 / 在线收藏 / 播放页直达」都走这里：
 *  - 详情动作统一：asmr.one 下载→文件选择页、DLsite 官方页→内嵌 WebView、登录、播放；
 *  - 嵌套页用显式栈表示，返回只弹栈顶；
 *  - 每层用 [SaveableStateHolder] 按路由保存状态，返回时 tab / 滚动位置还在；
 *  - 收藏中心的首次刷新由宿主触发，从详情返回不再重复请求。
 */
@Composable
fun CloudNavHost(
    vm: MainViewModel,
    nav: CloudNavState,
    onOpenCloudSearch: (String, String?) -> Unit = { _, _ -> },
) {
    val current = nav.current
    // 退场动画期间 nav.current 已经为空：保留最后一次有效路由，退出动画才有内容可滑出
    var lastRoute by remember { mutableStateOf<CloudRoute?>(current) }
    if (current != null) lastRoute = current
    val route = current ?: lastRoute ?: return
    val holder = rememberSaveableStateHolder()
    var favoritesRefreshed by rememberSaveable { mutableStateOf(false) }
    if (route is CloudRoute.Favorites) {
        LaunchedEffect(Unit) {
            if (!favoritesRefreshed) {
                favoritesRefreshed = true
                vm.refreshAsmrFavorites()
                vm.refreshDlsiteWishlist()
            }
        }
    }
    androidx.compose.animation.AnimatedContent(
        targetState = route,
        transitionSpec = {
            if (nav.forward) {
                com.kiite.player.ui.theme.pagePushIn() togetherWith com.kiite.player.ui.theme.pagePushOut()
            } else {
                com.kiite.player.ui.theme.pagePopIn() togetherWith com.kiite.player.ui.theme.pagePopOut()
            }
        },
        modifier = androidx.compose.ui.Modifier.fillMaxSize(),
        label = "cloudRoute",
    ) { target ->
        holder.SaveableStateProvider(target.stateKey()) {
            when (target) {
                CloudRoute.Discover -> CloudDiscoverScreen(
                    vm = vm,
                    onBack = { nav.back() },
                    onOpenFavorites = { nav.openFavorites() },
                    onOpenDetail = { source, id -> nav.openDetail(source, id) },
                )
                CloudRoute.Favorites -> CloudFavoritesScreen(
                    vm = vm,
                    onBack = { nav.back() },
                    onOpenAsmrDetail = { nav.openDetail(CloudSource.ASMR_ONE, it.toString()) },
                    onOpenDlsiteDetail = { nav.openDetail(CloudSource.DLSITE, it) },
                )
                is CloudRoute.Detail -> CloudWorkDetailScreen(
                    vm = vm,
                    source = target.source,
                    id = target.id,
                    onBack = { nav.back() },
                    onDownloadAsmr = { nav.openPicker(it) },
                    onOpenDlsiteWeb = { code, url -> nav.openWeb(code, url) },
                )
                is CloudRoute.DlsiteWeb -> DlsiteDownloadScreen(
                    vm = vm,
                    code = target.code,
                    owned = false,
                    startUrl = target.url,
                    heading = "DLsite 官方页面 · " + target.code,
                    hint = "官方页面用于查看、验证或试听；完成后返回云端详情继续",
                ) { nav.back() }
                is CloudRoute.AsmrPicker -> AsmrOnePickerScreen(vm, target.work) { nav.back() }
            }
        }
    }
}
