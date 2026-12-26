package com.kiite.player.domain

import com.kiite.player.core.AsmrOneWork
import com.kiite.player.core.AsmrPlaylist
import com.kiite.player.core.AsmrProgress
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudWork
import com.kiite.player.core.WishlistEntry
import com.kiite.player.core.asmrOneLooksR18
import com.kiite.player.data.AsmrAccountRecord
import com.kiite.player.data.AsmrOneAccountStore
import com.kiite.player.data.AsmrOneApi
import com.kiite.player.data.AsmrOneHttpException
import com.kiite.player.data.AsmrFavoritesCache
import com.kiite.player.data.CloudFavoritesCache
import com.kiite.player.data.CloudFavoritesCacheStore
import com.kiite.player.data.DlsiteWishlistClient
import com.kiite.player.data.DlsiteWishlistNotLoggedInException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CloudFavoritesUiState(
    val asmrLoggedIn: Boolean = false,
    val asmrAccountName: String? = null,
    val asmrAccountKey: String = "asmr:guest",
    val asmrLoading: Boolean = false,
    val asmrError: String? = null,
    val asmrPlaylists: List<AsmrPlaylist> = emptyList(),
    val asmrSelectedPlaylistId: String? = null,
    val asmrWorks: List<CloudWork> = emptyList(),
    /** asmr.one「喜欢」歌单的完整作品列表（曲库页的在线收藏用）。 */
    val asmrFavoriteWorks: List<CloudWork> = emptyList(),
    val asmrLikedKeys: Set<String> = emptySet(),
    val asmrBusy: Boolean = false,
    val dlsiteLoggedIn: Boolean = false,
    val dlsiteLoading: Boolean = false,
    val dlsiteError: String? = null,
    val dlsiteWorks: List<WishlistEntry> = emptyList(),
    val dlsiteSavedAtMs: Long = 0L,
) {
    val asmrLikedPlaylistId: String? get() = asmrPlaylists.firstOrNull { it.name == "__SYS_PLAYLIST_LIKED" }?.id
}

/**
 * 统一收藏中心的平台侧数据：asmr.one 正式账号（喜欢 / 歌单 / 标记 / 评分）与 DLsite 收藏夹只读缓存。
 * 本机收藏由 [com.kiite.player.data.LocalFavoriteStore] 独立维护，不在本控制器内混存。
 */
class CloudFavoritesController(
    private val api: AsmrOneApi,
    private val accountStore: AsmrOneAccountStore,
    private val cacheStore: CloudFavoritesCacheStore,
    private val dlsiteWishlist: DlsiteWishlistClient,
    private val scope: CoroutineScope,
    private val hideR18: () -> Boolean,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val notify: (String) -> Unit = {},
) {
    private val _state = MutableStateFlow(CloudFavoritesUiState())
    val state: StateFlow<CloudFavoritesUiState> = _state.asStateFlow()
    private var job: Job? = null
    private var cache: CloudFavoritesCache = cacheStore.load() ?: CloudFavoritesCache()

    init {
        _state.value = _state.value.copy(
            dlsiteWorks = cache.dlsiteWorks,
            dlsiteSavedAtMs = cache.dlsiteSavedAtMs,
            asmrFavoriteWorks = cache.asmrLikedWorks,
        )
    }

    private fun token(): String? = accountStore.load()?.token?.takeIf { it.isNotBlank() }

    private fun handleAsmrAuthFailure(e: Throwable): Boolean {
        if (e is AsmrOneHttpException && (e.status == 401 || e.status == 403)) {
            accountStore.dropToken()
            val record = accountStore.load()
            _state.value = _state.value.copy(
                asmrLoggedIn = false,
                asmrAccountName = record?.name,
                asmrAccountKey = "asmr:guest",
                asmrLoading = false,
                asmrPlaylists = emptyList(),
                asmrWorks = emptyList(),
                asmrFavoriteWorks = emptyList(),
                asmrSelectedPlaylistId = null,
                asmrLikedKeys = emptySet(),
                asmrError = "asmr.one 登录已过期，请重新登录",
            )
            notify("asmr.one 登录已过期，请重新登录")
            return true
        }
        return false
    }

    fun loginAsmr(name: String, password: String) {
        val account = name.trim()
        if (account.isEmpty() || password.isEmpty()) {
            notify("请输入 asmr.one 账号和密码")
            return
        }
        scope.launch {
            _state.value = _state.value.copy(asmrBusy = true, asmrError = null)
            try {
                val (token, auth) = api.loginUser(account, password)
                val user = auth.user
                val record = AsmrAccountRecord(
                    token = token,
                    userId = user?.id?.toString() ?: user?.name ?: account,
                    name = user?.name ?: account,
                    email = user?.email,
                    recommenderUuid = user?.recommenderUuid,
                )
                if (!accountStore.save(record)) {
                    _state.value = _state.value.copy(asmrBusy = false, asmrError = "加密保存登录凭据失败")
                    notify("asmr.one 登录凭据保存失败")
                    return@launch
                }
                _state.value = _state.value.copy(asmrBusy = false)
                notify("asmr.one 已登录：" + record.name)
                refreshAsmr()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(asmrBusy = false, asmrError = "asmr.one 登录失败：" + readable(e))
                notify("asmr.one 登录失败：" + readable(e))
            }
        }
    }

    fun logoutAsmr() {
        job?.cancel()
        accountStore.dropToken()
        val record = accountStore.load()
        _state.value = _state.value.copy(
            asmrLoggedIn = false,
            asmrAccountName = record?.name,
            asmrAccountKey = "asmr:guest",
            asmrPlaylists = emptyList(),
            asmrWorks = emptyList(),
            asmrFavoriteWorks = emptyList(),
            asmrSelectedPlaylistId = null,
            asmrLikedKeys = emptySet(),
            asmrError = null,
            asmrLoading = false,
        )
        cache = cache.copy(asmrLikedWorks = emptyList())
        cacheStore.save(cache)
        notify("已退出 asmr.one 账号")
    }

    fun refreshAsmr() {
        job?.cancel()
        val token = token()
        val record = accountStore.load()
        if (token == null) {
            _state.value = _state.value.copy(
                asmrLoggedIn = false,
                asmrAccountName = record?.name,
                asmrAccountKey = "asmr:guest",
                asmrLoading = false,
                asmrPlaylists = emptyList(),
                asmrWorks = emptyList(),
                asmrSelectedPlaylistId = null,
                asmrLikedKeys = emptySet(),
                asmrError = if (record?.name != null) "登录已过期，请重新登录" else null,
            )
            return
        }
        _state.value = _state.value.copy(asmrLoading = true, asmrError = null)
        job = scope.launch {
            try {
                val me = api.validateToken(api.resolveBase(), token)
                val user = me.user
                val accountKey = "asmr:" + (user?.id?.toString() ?: user?.name ?: record?.userId ?: record?.name ?: "user")
                val playlists = api.playlists(token)
                val prevSelected = _state.value.asmrSelectedPlaylistId
                val likedId = playlists.firstOrNull { it.name == "__SYS_PLAYLIST_LIKED" }?.id
                val selectedId = prevSelected?.takeIf { id -> playlists.any { it.id == id } }
                    ?: likedId ?: playlists.firstOrNull()?.id
                val works = selectedId?.let { loadPlaylistWorks(token, it) } ?: emptyList()
                val likedWorks = when {
                    likedId == null -> emptyList()
                    selectedId == likedId -> works
                    else -> loadPlaylistWorks(token, likedId)
                }
                val likedKeys = likedWorks.map { it.key }.toSet()
                _state.value = _state.value.copy(
                    asmrLoggedIn = true,
                    asmrAccountName = user?.name ?: record?.name,
                    asmrAccountKey = accountKey,
                    asmrLoading = false,
                    asmrPlaylists = playlists,
                    asmrSelectedPlaylistId = selectedId,
                    asmrWorks = works,
                    asmrFavoriteWorks = likedWorks,
                    asmrLikedKeys = likedKeys,
                    asmrError = null,
                )
                saveAsmrCache(accountKey, playlists, selectedId, works, likedWorks)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!handleAsmrAuthFailure(e)) {
                    _state.value = _state.value.copy(
                        asmrLoggedIn = token().let { it != null && _state.value.asmrLoggedIn },
                        asmrLoading = false,
                        asmrError = "asmr.one 同步失败：" + readable(e),
                    )
                }
            }
        }
    }

    private suspend fun loadPlaylistWorks(token: String, playlistId: String): List<CloudWork> {
        val page = api.playlistWorks(token, playlistId, page = 1, pageSize = 100)
        val list = page.works.map { it.toCloudWork() }
        return if (hideR18()) list.filter { !it.isR18 } else list
    }

    private fun saveAsmrCache(
        accountKey: String,
        playlists: List<AsmrPlaylist>,
        selectedId: String?,
        works: List<CloudWork>,
        likedWorks: List<CloudWork>,
    ) {
        cache = cache.copy(
            asmrByAccount = cache.asmrByAccount + (accountKey to AsmrFavoritesCache(
                accountKey = accountKey,
                playlists = playlists,
                selectedPlaylistId = selectedId,
                works = works,
            )),
            asmrLikedWorks = likedWorks,
        )
        cacheStore.save(cache)
    }

    fun selectAsmrPlaylist(playlistId: String) {
        val token = token() ?: return
        _state.value = _state.value.copy(asmrSelectedPlaylistId = playlistId, asmrLoading = true, asmrError = null)
        job?.cancel()
        job = scope.launch {
            try {
                val works = loadPlaylistWorks(token, playlistId)
                _state.value = _state.value.copy(
                    asmrLoading = false,
                    asmrWorks = works,
                    asmrSelectedPlaylistId = playlistId,
                )
                val st = _state.value
                saveAsmrCache(st.asmrAccountKey, st.asmrPlaylists, playlistId, works, st.asmrFavoriteWorks)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!handleAsmrAuthFailure(e)) {
                    _state.value = _state.value.copy(asmrLoading = false, asmrError = "加载歌单失败：" + readable(e))
                }
            }
        }
    }

    fun applyR18FilterToCached() {
        val st = _state.value
        if (!st.asmrLoggedIn) return
        val token = token() ?: return
        val playlistId = st.asmrSelectedPlaylistId ?: return
        scope.launch {
            runCatching { loadPlaylistWorks(token, playlistId) }.onSuccess { works ->
                _state.value = _state.value.copy(asmrWorks = works)
            }
        }
    }

    /** 乐观切换「喜欢」：先更新 UI，失败回滚并提示。 */
    fun toggleLiked(work: CloudWork) {
        val token = token() ?: run { notify("请先登录 asmr.one 账号"); return }
        val numericId = work.numericId ?: return
        val st = _state.value
        val likedId = st.asmrLikedPlaylistId ?: run { notify("未找到喜欢歌单"); return }
        val wasLiked = work.key in st.asmrLikedKeys
        val optimisticKeys = if (wasLiked) st.asmrLikedKeys - work.key else st.asmrLikedKeys + work.key
        val selectedIsLiked = st.asmrSelectedPlaylistId == likedId
        val optimisticWorks = if (selectedIsLiked) {
            if (wasLiked) st.asmrWorks.filterNot { it.key == work.key } else (listOf(work) + st.asmrWorks).distinctBy { it.key }
        } else st.asmrWorks
        val optimisticFavorites = if (wasLiked) {
            st.asmrFavoriteWorks.filterNot { it.key == work.key }
        } else {
            (listOf(work) + st.asmrFavoriteWorks).distinctBy { it.key }
        }
        _state.value = st.copy(
            asmrLikedKeys = optimisticKeys,
            asmrWorks = optimisticWorks,
            asmrFavoriteWorks = optimisticFavorites,
            asmrBusy = true,
            asmrError = null,
        )
        scope.launch {
            try {
                if (wasLiked) {
                    api.removeFromPlaylist(token, likedId, listOf(numericId))
                } else {
                    val code = work.sourceId.trim().uppercase()
                    if (code.isEmpty()) throw IOException("作品编号缺失")
                    api.addToPlaylist(token, likedId, listOf(code))
                }
                _state.value = _state.value.copy(asmrBusy = false)
                cache = cache.copy(asmrLikedWorks = optimisticFavorites)
                cacheStore.save(cache)
                notify(if (wasLiked) "已取消喜欢" else "已添加到喜欢")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    asmrLikedKeys = st.asmrLikedKeys,
                    asmrWorks = st.asmrWorks,
                    asmrFavoriteWorks = st.asmrFavoriteWorks,
                    asmrBusy = false,
                    asmrError = "更新喜欢失败：" + readable(e),
                )
                notify("更新喜欢失败：" + readable(e))
                if (handleAsmrAuthFailure(e)) return@launch
            }
        }
    }

    fun setRating(work: CloudWork, rating: Int?) {
        val token = token() ?: run { notify("请先登录 asmr.one 账号"); return }
        val numericId = work.numericId ?: return
        scope.launch {
            try {
                api.putReviewRating(token, numericId, rating)
                notify(if (rating == null) "已清除评分" else "已评分：$rating 星")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!handleAsmrAuthFailure(e)) notify("评分更新失败：" + readable(e))
            }
        }
    }

    fun setProgress(work: CloudWork, progress: AsmrProgress?) {
        val token = token() ?: run { notify("请先登录 asmr.one 账号"); return }
        val numericId = work.numericId ?: return
        scope.launch {
            try {
                api.putReviewProgress(token, numericId, progress)
                notify(if (progress == null) "已清除收听标记" else "已标记：" + progressLabel(progress))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!handleAsmrAuthFailure(e)) notify("收听标记更新失败：" + readable(e))
            }
        }
    }

    suspend fun playlistsContaining(work: CloudWork): Set<String> {
        val token = token() ?: return emptySet()
        val numericId = work.numericId ?: return emptySet()
        return runCatching { api.workExistStatus(token, numericId).map { it.id }.toSet() }.getOrDefault(emptySet())
    }

    fun addToPlaylist(playlistId: String, work: CloudWork) {
        val token = token() ?: run { notify("请先登录 asmr.one 账号"); return }
        val code = work.sourceId.trim().uppercase()
        if (code.isEmpty()) { notify("作品编号缺失"); return }
        scope.launch {
            try {
                api.addToPlaylist(token, playlistId, listOf(code))
                notify("已加入歌单")
                if (_state.value.asmrSelectedPlaylistId == playlistId) selectAsmrPlaylist(playlistId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!handleAsmrAuthFailure(e)) notify("加入歌单失败：" + readable(e))
            }
        }
    }

    fun removeFromPlaylist(playlistId: String, work: CloudWork) {
        val token = token() ?: run { notify("请先登录 asmr.one 账号"); return }
        val numericId = work.numericId ?: return
        scope.launch {
            try {
                api.removeFromPlaylist(token, playlistId, listOf(numericId))
                if (playlistId == _state.value.asmrLikedPlaylistId) {
                    val favs = _state.value.asmrFavoriteWorks.filterNot { it.key == work.key }
                    _state.value = _state.value.copy(
                        asmrLikedKeys = _state.value.asmrLikedKeys - work.key,
                        asmrFavoriteWorks = favs,
                    )
                    cache = cache.copy(asmrLikedWorks = favs)
                    cacheStore.save(cache)
                }
                if (_state.value.asmrSelectedPlaylistId == playlistId) {
                    _state.value = _state.value.copy(asmrWorks = _state.value.asmrWorks.filterNot { it.key == work.key })
                }
                notify("已从歌单移除")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!handleAsmrAuthFailure(e)) notify("移除歌单失败：" + readable(e))
            }
        }
    }

    fun refreshDlsite() {
        val st = _state.value
        if (st.dlsiteLoading) return
        _state.value = st.copy(dlsiteLoading = true, dlsiteError = null)
        scope.launch {
            try {
                val list = dlsiteWishlist.fetch()
                val now = clock()
                cache = cache.copy(dlsiteWorks = list, dlsiteSavedAtMs = now)
                cacheStore.save(cache)
                _state.value = _state.value.copy(
                    dlsiteLoggedIn = true,
                    dlsiteLoading = false,
                    dlsiteWorks = list,
                    dlsiteSavedAtMs = now,
                    dlsiteError = null,
                )
                notify("DLsite 收藏已同步：" + list.size + " 部")
            } catch (e: CancellationException) {
                throw e
            } catch (e: DlsiteWishlistNotLoggedInException) {
                _state.value = _state.value.copy(
                    dlsiteLoggedIn = false,
                    dlsiteLoading = false,
                    dlsiteError = null,
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    dlsiteLoading = false,
                    dlsiteError = "DLsite 收藏同步失败，当前显示上次缓存：" + readable(e),
                )
            }
        }
    }

    private fun readable(e: Throwable): String = e.message ?: e.javaClass.simpleName

    companion object {
        fun progressLabel(progress: AsmrProgress): String = when (progress) {
            AsmrProgress.MARKED -> "想听"
            AsmrProgress.LISTENING -> "在听"
            AsmrProgress.LISTENED -> "听过"
            AsmrProgress.REPLAY -> "重听"
            AsmrProgress.POSTPONED -> "搁置"
        }
    }
}
