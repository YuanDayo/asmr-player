package com.kiite.player.ui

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

    val current: CloudRoute? get() = stack.current
    val isOpen: Boolean get() = stack.isOpen

    fun openFavorites() {
        stack = stack.openFavorites()
    }

    fun openDetail(source: CloudSource, id: String) {
        stack = stack.openDetail(source, id)
    }

    fun openWeb(code: String, url: String) {
        stack = stack.openWeb(code, url)
    }

    fun openPicker(work: AsmrOneWork) {
        stack = stack.openPicker(work)
    }

    fun back() {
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
fun CloudNavHost(vm: MainViewModel, nav: CloudNavState) {
    val route = nav.current ?: return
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
    holder.SaveableStateProvider(route.stateKey()) {
        when (route) {
            CloudRoute.Favorites -> CloudFavoritesScreen(
                vm = vm,
                onBack = { nav.back() },
                onOpenAsmrDetail = { nav.openDetail(CloudSource.ASMR_ONE, it.toString()) },
                onOpenDlsiteDetail = { nav.openDetail(CloudSource.DLSITE, it) },
            )
            is CloudRoute.Detail -> CloudWorkDetailScreen(
                vm = vm,
                source = route.source,
                id = route.id,
                onBack = { nav.back() },
                onDownloadAsmr = { nav.openPicker(it) },
                onOpenDlsiteWeb = { code, url -> nav.openWeb(code, url) },
            )
            is CloudRoute.DlsiteWeb -> DlsiteDownloadScreen(
                vm = vm,
                code = route.code,
                owned = false,
                startUrl = route.url,
                heading = "DLsite 官方页面 · " + route.code,
                hint = "官方页面用于查看、验证或试听；完成后返回云端详情继续",
            ) { nav.back() }
            is CloudRoute.AsmrPicker -> AsmrOnePickerScreen(vm, route.work) { nav.back() }
        }
    }
}
