package com.kiite.player.domain

import com.kiite.player.core.AsmrOneWork
import com.kiite.player.core.CloudKeys
import com.kiite.player.core.CloudSource

/**
 * 云端二级页路由（B1/B2）：首页与曲库共用同一套导航模型。
 *  - [Favorites]：收藏中心；
 *  - [Detail]：云端作品详情；
 *  - [DlsiteWeb]：详情里打开的 DLsite 官方页面（内嵌 WebView）；
 *  - [AsmrPicker]：详情里打开的 asmr.one 文件选择页。
 */
sealed interface CloudRoute {
    data object Discover : CloudRoute
    data object Favorites : CloudRoute
    data class Detail(val source: CloudSource, val id: String) : CloudRoute
    data class DlsiteWeb(val code: String, val url: String) : CloudRoute
    data class AsmrPicker(val work: AsmrOneWork) : CloudRoute
}

/** 路由的保存状态键：SaveableStateHolder 按它恢复各层的 tab / 滚动位置。 */
fun CloudRoute.stateKey(): String = when (this) {
    CloudRoute.Discover -> "cloud:discover"
    CloudRoute.Favorites -> "cloud:favorites"
    is CloudRoute.Detail -> "cloud:detail:" + source.name + ":" + id
    is CloudRoute.DlsiteWeb -> "cloud:web:" + code + ":" + url.hashCode()
    is CloudRoute.AsmrPicker -> "cloud:picker:" + work.id
}

/**
 * 云端二级导航纯栈逻辑（不依赖 Compose，单测覆盖）：
 * 打开详情 / 官方页 / 文件选择页都是入栈，返回只弹出栈顶，下层状态不受影响。
 */
data class CloudRouteStack(val routes: List<CloudRoute> = emptyList()) {
    val current: CloudRoute? get() = routes.lastOrNull()
    val isOpen: Boolean get() = routes.isNotEmpty()

    fun openFavorites(): CloudRouteStack =
        if (current == CloudRoute.Favorites) this else push(CloudRoute.Favorites)

    fun openDiscover(): CloudRouteStack =
        if (current == CloudRoute.Discover) this else push(CloudRoute.Discover)

    fun openDetail(source: CloudSource, id: String): CloudRouteStack {
        val normalized = when (source) {
            CloudSource.DLSITE -> CloudKeys.normalizeDlsiteCode(id) ?: id.trim().uppercase()
            else -> id.trim()
        }
        val route = CloudRoute.Detail(source, normalized)
        return if (current == route) this else push(route)
    }

    fun openWeb(code: String, url: String): CloudRouteStack {
        val normalized = CloudKeys.normalizeDlsiteCode(code) ?: code.trim().uppercase()
        return push(CloudRoute.DlsiteWeb(normalized, url))
    }

    fun openPicker(work: AsmrOneWork): CloudRouteStack = push(CloudRoute.AsmrPicker(work))

    fun back(): CloudRouteStack = if (routes.isEmpty()) this else copy(routes = routes.dropLast(1))

    fun clear(): CloudRouteStack = CloudRouteStack()

    private fun push(route: CloudRoute): CloudRouteStack = copy(routes = routes + route)
}
