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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CloudFavoritesUiState(
    val asmrLoggedIn: Boolean = false,
    val asmrAccountName: String? = null,
    val asmrAccountEmail: String? = null,
    val asmrAccountKey: String = "asmr:guest",
    val asmrLastSyncMs: Long = 0L,
    val asmrSelectedTotal: Int = 0,
    val asmrLikedTotal: Int = 0,
    val asmrSelectedComplete: Boolean = false,
    val asmrLikedComplete: Boolean = false,
    val asmrPlaylistCounts: Map<String, Int> = emptyMap(),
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
    /** 分页大小与重试参数可注入，便于单测构造多页 / 限流场景。 */
    private val pageSize: Int = 50,
    private val retryBaseDelayMs: Long = 300L,
    private val maxRetries: Int = 3,
) {
    private val _state = MutableStateFlow(CloudFavoritesUiState())
    val state: StateFlow<CloudFavoritesUiState> = _state.asStateFlow()
    private var job: Job? = null
    private var cache: CloudFavoritesCache = cacheStore.load() ?: CloudFavoritesCache()

    init {
        // 冷启动直接从加密凭据与缓存恢复展示态，账号页不用等先打开收藏中心才知道登录状态。
        val record = accountStore.load()
        val loggedIn = !record?.token.isNullOrBlank()
        val accountKey = if (loggedIn) {
            "asmr:" + (record?.userId ?: record?.name ?: "user")
        } else {
            "asmr:guest"
        }
        val cached = if (loggedIn) cache.asmrByAccount[accountKey] else null
        _state.value = _state.value.copy(
            asmrLoggedIn = loggedIn,
            asmrAccountName = record?.name,
            asmrAccountEmail = record?.email,
            asmrAccountKey = accountKey,
            asmrLastSyncMs = cache.asmrSavedAtMs,
            asmrPlaylists = cached?.playlists.orEmpty(),
            asmrSelectedPlaylistId = cached?.selectedPlaylistId,
            asmrWorks = cached?.works.orEmpty(),
            asmrSelectedTotal = cached?.selectedTotal ?: 0,
            asmrSelectedComplete = cached != null &&
                cached.schemaVersion >= CACHE_SCHEMA_VERSION && cached.selectedComplete,
            asmrLikedTotal = cache.asmrLikedTotal,
            asmrLikedComplete = cached != null &&
                cached.schemaVersion >= CACHE_SCHEMA_VERSION && cached.likedComplete,
            asmrPlaylistCounts = cached?.playlistCounts.orEmpty(),
            asmrFavoriteWorks = cache.asmrLikedWorks,
            asmrLikedKeys = cache.asmrLikedWorks.map { it.key }.toSet(),
            dlsiteWorks = cache.dlsiteWorks,
            dlsiteSavedAtMs = cache.dlsiteSavedAtMs,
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
                asmrAccountEmail = record?.email,
                asmrAccountKey = "asmr:guest",
                asmrLoading = false,
                asmrPlaylists = emptyList(),
                asmrWorks = emptyList(),
                asmrFavoriteWorks = emptyList(),
                asmrSelectedPlaylistId = null,
                asmrLikedKeys = emptySet(),
                asmrSelectedTotal = 0,
                asmrLikedTotal = 0,
                asmrSelectedComplete = false,
                asmrLikedComplete = false,
                asmrPlaylistCounts = emptyMap(),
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
                _state.value = _state.value.copy(
                    asmrBusy = false,
                    asmrAccountName = record.name,
                    asmrAccountEmail = record.email,
                )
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
        rawWorksByPlaylist.clear()
        job?.cancel()
        accountStore.dropToken()
        val record = accountStore.load()
        _state.value = _state.value.copy(
            asmrLoggedIn = false,
            asmrAccountName = record?.name,
            asmrAccountEmail = record?.email,
            asmrAccountKey = "asmr:guest",
            asmrLastSyncMs = 0L,
            asmrPlaylists = emptyList(),
            asmrWorks = emptyList(),
            asmrFavoriteWorks = emptyList(),
            asmrSelectedPlaylistId = null,
            asmrLikedKeys = emptySet(),
            asmrError = null,
            asmrLoading = false,
            asmrSelectedTotal = 0,
            asmrLikedTotal = 0,
            asmrSelectedComplete = false,
            asmrLikedComplete = false,
            asmrPlaylistCounts = emptyMap(),
        )
        cache = cache.copy(asmrLikedWorks = emptyList())
        cacheStore.save(cache)
        notify("已退出 asmr.one 账号")
    }

    private suspend fun <T> withRetry(block: suspend () -> T): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val retryable = e is AsmrOneHttpException && (e.status == 429 || e.status in 500..599)
                if (!retryable || attempt >= maxRetries) throw e
                attempt++
                kotlinx.coroutines.delay(retryBaseDelayMs * (1L shl (attempt - 1)))
            }
        }
    }

    private suspend fun fetchAllPlaylists(token: String): List<AsmrPlaylist> {
        val all = LinkedHashMap<String, AsmrPlaylist>()
        var page = 1
        while (page <= MAX_PAGES) {
            val resp = withRetry { api.playlistsPage(token, page, pageSize) }
            val items = resp.playlists
            items.forEach { pl -> if (pl.id.isNotBlank()) all.putIfAbsent(pl.id, pl) }
            val serverTotal = resp.pagination?.totalCount?.takeIf { it > 0 }
            val done = when {
                items.isEmpty() -> true
                serverTotal != null -> all.size >= serverTotal
                else -> items.size < pageSize
            }
            if (done) break
            page++
        }
        return all.values.toList()
    }

    /** 每个歌单未经过滤的原始作品（用于本地切换「隐藏 R18」，无需重新网络分页）。 */
    private val rawWorksByPlaylist = HashMap<String, List<CloudWork>>()

    /**
     * 分页拉全一个歌单的作品：按 work.key 去重，直到服务端 totalCount / 本页为空 / 短页 / 页数上限。
     * 每页通过 [onProgress] 回报累计结果与完成标记，供首屏优先展示与缓存进度。
     * 开启「隐藏 R18」时，完成后的 total 用可见数量，避免「已同步 M / 共 N」永远对不上。
     */
    private suspend fun loadPlaylistWorksPaged(
        token: String,
        playlistId: String,
        onProgress: suspend (List<CloudWork>, Int, Boolean) -> Unit,
    ): List<CloudWork> {
        val acc = LinkedHashMap<String, CloudWork>()
        val rawAcc = LinkedHashMap<String, CloudWork>()
        var page = 1
        var total = 0
        var rawFetched = 0
        var complete = false
        while (page <= MAX_PAGES) {
            val resp = withRetry { api.playlistWorks(token, playlistId, page = page, pageSize = pageSize) }
            rawFetched += resp.works.size
            val mapped = resp.works.map { it.toCloudWork() }
            mapped.forEach { rawAcc.putIfAbsent(it.key, it) }
            rawWorksByPlaylist[playlistId] = rawAcc.values.toList()
            val visible = if (hideR18()) mapped.filter { !it.isR18 } else mapped
            visible.forEach { acc.putIfAbsent(it.key, it) }
            val serverTotal = resp.pagination?.totalCount?.takeIf { it > 0 }
            if (serverTotal != null) total = serverTotal
            val reachedTotal = serverTotal == null || rawFetched >= serverTotal
            complete = when {
                resp.works.isEmpty() -> reachedTotal
                serverTotal != null -> rawFetched >= serverTotal
                else -> resp.works.size < pageSize
            }
            val list = acc.values.toList()
            val reportedTotal = if (complete) list.size else maxOf(total, list.size)
            onProgress(list, reportedTotal, complete)
            if (complete) break
            page++
        }
        if (!complete) {
            val list = acc.values.toList()
            onProgress(list, maxOf(total, list.size), false)
        }
        return acc.values.toList()
    }

    fun refreshAsmr() {
        job?.cancel()
        val token = token()
        val record = accountStore.load()
        if (token == null) {
            _state.value = _state.value.copy(
                asmrLoggedIn = false,
                asmrAccountName = record?.name,
                asmrAccountEmail = record?.email,
                asmrAccountKey = "asmr:guest",
                asmrLoading = false,
                asmrPlaylists = emptyList(),
                asmrWorks = emptyList(),
                asmrSelectedPlaylistId = null,
                asmrSelectedTotal = 0,
                asmrLikedTotal = 0,
                asmrSelectedComplete = false,
                asmrLikedComplete = false,
                asmrPlaylistCounts = emptyMap(),
                asmrLikedKeys = emptySet(),
                asmrError = if (record?.name != null) "登录已过期，请重新登录" else null,
            )
            return
        }
        _state.value = _state.value.copy(asmrLoading = true, asmrError = null)
        job = scope.launch {
            try {
                val me = withRetry { api.validateToken(api.resolveBase(), token) }
                val user = me.user
                val accountKey = "asmr:" + (user?.id?.toString() ?: user?.name ?: record?.userId ?: record?.name ?: "user")
                val playlists = fetchAllPlaylists(token)
                val prevSelected = _state.value.asmrSelectedPlaylistId
                val likedId = playlists.firstOrNull { it.name == "__SYS_PLAYLIST_LIKED" }?.id
                val selectedId = prevSelected?.takeIf { id -> playlists.any { it.id == id } }
                    ?: likedId ?: playlists.firstOrNull()?.id
                val syncedAt = clock()
                val counts = LinkedHashMap<String, Int>()
                playlists.forEach { pl -> if (pl.worksCount > 0) counts[pl.id] = pl.worksCount }
                var works = emptyList<CloudWork>()
                var likedWorks = emptyList<CloudWork>()
                var selectedTotal = playlists.firstOrNull { it.id == selectedId }?.worksCount ?: 0
                var likedTotal = playlists.firstOrNull { it.id == likedId }?.worksCount ?: 0
                var selectedComplete = selectedId == null
                var likedComplete = likedId == null

                _state.value = _state.value.copy(
                    asmrLoggedIn = true,
                    asmrAccountName = user?.name ?: record?.name,
                    asmrAccountEmail = user?.email ?: record?.email,
                    asmrAccountKey = accountKey,
                    asmrPlaylists = playlists,
                    asmrSelectedPlaylistId = selectedId,
                    asmrLoading = true,
                    asmrError = null,
                )

                if (selectedId != null && selectedId == likedId) {
                    loadPlaylistWorksPaged(token, selectedId) { acc, total, done ->
                        works = acc
                        likedWorks = acc
                        selectedTotal = total
                        likedTotal = total
                        selectedComplete = done
                        likedComplete = done
                        counts[selectedId] = acc.size
                        saveAsmrCache(
                            accountKey, playlists, selectedId, acc, acc,
                            selectedTotal = total, likedTotal = total,
                            selectedComplete = done, likedComplete = done,
                            playlistCounts = counts,
                            flush = done,
                        )
                        _state.value = _state.value.copy(
                            asmrWorks = acc,
                            asmrFavoriteWorks = acc,
                            asmrLikedKeys = acc.map { it.key }.toSet(),
                            asmrSelectedTotal = total,
                            asmrLikedTotal = total,
                            asmrSelectedComplete = done,
                            asmrLikedComplete = done,
                            asmrPlaylistCounts = counts.toMap(),
                        )
                    }
                } else {
                    if (selectedId != null) {
                        loadPlaylistWorksPaged(token, selectedId) { acc, total, done ->
                            works = acc
                            selectedTotal = total
                            selectedComplete = done
                            counts[selectedId] = acc.size
                            saveAsmrCache(
                                accountKey, playlists, selectedId, acc, likedWorks,
                                selectedTotal = total, likedTotal = likedTotal,
                                selectedComplete = done, likedComplete = likedComplete,
                                playlistCounts = counts,
                                flush = done,
                            )
                            _state.value = _state.value.copy(
                                asmrWorks = acc,
                                asmrSelectedTotal = total,
                                asmrSelectedComplete = done,
                                asmrPlaylistCounts = counts.toMap(),
                            )
                        }
                    }
                    if (likedId != null) {
                        loadPlaylistWorksPaged(token, likedId) { acc, total, done ->
                            likedWorks = acc
                            likedTotal = total
                            likedComplete = done
                            counts[likedId] = acc.size
                            saveAsmrCache(
                                accountKey, playlists, selectedId, works, acc,
                                selectedTotal = selectedTotal, likedTotal = total,
                                selectedComplete = selectedComplete, likedComplete = done,
                                playlistCounts = counts,
                                flush = done,
                            )
                            _state.value = _state.value.copy(
                                asmrFavoriteWorks = acc,
                                asmrLikedKeys = acc.map { it.key }.toSet(),
                                asmrLikedTotal = total,
                                asmrLikedComplete = done,
                                asmrPlaylistCounts = counts.toMap(),
                            )
                        }
                    }
                }

                // 先落盘最终快照，再把 loading / 完成态发布出去，避免 UI 看到完成但缓存还没写完
                saveAsmrCache(
                    accountKey, playlists, selectedId, works, likedWorks,
                    selectedTotal = selectedTotal, likedTotal = likedTotal,
                    selectedComplete = selectedComplete, likedComplete = likedComplete,
                    playlistCounts = counts,
                    flush = true,
                )
                _state.value = _state.value.copy(
                    asmrLoggedIn = true,
                    asmrAccountName = user?.name ?: record?.name,
                    asmrAccountEmail = user?.email ?: record?.email,
                    asmrAccountKey = accountKey,
                    asmrLoading = false,
                    asmrPlaylists = playlists,
                    asmrSelectedPlaylistId = selectedId,
                    asmrWorks = works,
                    asmrFavoriteWorks = likedWorks,
                    asmrLikedKeys = likedWorks.map { it.key }.toSet(),
                    asmrSelectedTotal = selectedTotal,
                    asmrLikedTotal = likedTotal,
                    asmrSelectedComplete = selectedComplete,
                    asmrLikedComplete = likedComplete,
                    asmrPlaylistCounts = counts.toMap(),
                    asmrLastSyncMs = syncedAt,
                    asmrError = null,
                )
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

    private suspend fun saveAsmrCache(
        accountKey: String,
        playlists: List<AsmrPlaylist>,
        selectedId: String?,
        works: List<CloudWork>,
        likedWorks: List<CloudWork>,
        selectedTotal: Int = works.size,
        likedTotal: Int = likedWorks.size,
        selectedComplete: Boolean = true,
        likedComplete: Boolean = true,
        playlistCounts: Map<String, Int> = emptyMap(),
        flush: Boolean = false,
    ) {
        val now = clock()
        val prev = cache.asmrByAccount[accountKey]
        val likedId = playlists.firstOrNull { it.name == "__SYS_PLAYLIST_LIKED" }?.id
        val syncedAtMap = LinkedHashMap<String, Long>(prev?.playlistSyncedAtMs.orEmpty())
        if (selectedId != null && selectedComplete) syncedAtMap[selectedId] = now
        if (likedId != null && likedComplete) syncedAtMap[likedId] = now
        val counts = LinkedHashMap<String, Int>()
        playlists.forEach { pl -> if (pl.worksCount > 0) counts[pl.id] = pl.worksCount }
        prev?.playlistCounts?.forEach { (k, v) -> if (!counts.containsKey(k)) counts[k] = v }
        counts.putAll(playlistCounts)
        val allComplete = (selectedId == null || selectedComplete) && (likedId == null || likedComplete)
        cache = cache.copy(
            schemaVersion = CACHE_SCHEMA_VERSION,
            asmrByAccount = cache.asmrByAccount + (accountKey to AsmrFavoritesCache(
                schemaVersion = CACHE_SCHEMA_VERSION,
                accountKey = accountKey,
                playlists = playlists,
                selectedPlaylistId = selectedId,
                works = works,
                selectedTotal = selectedTotal,
                selectedComplete = selectedComplete,
                likedComplete = likedComplete,
                playlistCounts = counts,
                playlistSyncedAtMs = syncedAtMap,
            )),
            asmrLikedWorks = likedWorks,
            asmrLikedTotal = likedTotal,
            asmrSavedAtMs = if (allComplete) now else cache.asmrSavedAtMs,
        )
        if (flush) {
            val snapshot = cache
            withContext(Dispatchers.IO) { cacheStore.save(snapshot) }
        }
    }

    fun selectAsmrPlaylist(playlistId: String) {
        val token = token() ?: return
        val startState = _state.value
        // 清空上一个歌单的作品，避免加载中 / 失败时顶着新歌单标题显示旧内容
        _state.value = startState.copy(
            asmrSelectedPlaylistId = playlistId,
            asmrLoading = true,
            asmrError = null,
            asmrWorks = emptyList(),
            asmrSelectedComplete = false,
            asmrSelectedTotal = startState.asmrPlaylistCounts[playlistId] ?: 0,
        )
        job?.cancel()
        job = scope.launch {
            var complete = false
            try {
                val likedId = _state.value.asmrPlaylists
                    .firstOrNull { it.name == "__SYS_PLAYLIST_LIKED" }?.id
                val isLiked = playlistId == likedId
                loadPlaylistWorksPaged(token, playlistId) { acc, total, done ->
                    complete = done
                    val cur = _state.value
                    val nextCounts = cur.asmrPlaylistCounts + (playlistId to acc.size)
                    val nextLikedWorks = if (isLiked) acc else cur.asmrFavoriteWorks
                    val nextLikedTotal = if (isLiked) total else cur.asmrLikedTotal
                    val nextLikedComplete = if (isLiked) done else cur.asmrLikedComplete
                    saveAsmrCache(
                        cur.asmrAccountKey, cur.asmrPlaylists, playlistId, acc, nextLikedWorks,
                        selectedTotal = total,
                        likedTotal = nextLikedTotal,
                        selectedComplete = done,
                        likedComplete = nextLikedComplete,
                        playlistCounts = nextCounts,
                        flush = done,
                    )
                    _state.value = cur.copy(
                        asmrLoading = !done,
                        asmrWorks = acc,
                        asmrSelectedPlaylistId = playlistId,
                        asmrSelectedTotal = total,
                        asmrSelectedComplete = done,
                        asmrPlaylistCounts = nextCounts,
                        asmrFavoriteWorks = nextLikedWorks,
                        asmrLikedKeys = if (isLiked) acc.map { it.key }.toSet() else cur.asmrLikedKeys,
                        asmrLikedTotal = nextLikedTotal,
                        asmrLikedComplete = nextLikedComplete,
                    )
                }
                _state.value = _state.value.copy(asmrLoading = false, asmrSelectedComplete = complete)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!handleAsmrAuthFailure(e)) {
                    _state.value = _state.value.copy(
                        asmrLoading = false,
                        asmrSelectedComplete = false,
                        asmrError = "加载歌单失败：" + readable(e),
                    )
                }
            }
        }
    }

    fun applyR18FilterToCached() {
        val st = _state.value
        if (!st.asmrLoggedIn) return
        val playlistId = st.asmrSelectedPlaylistId ?: return
        val raw = rawWorksByPlaylist[playlistId]
        if (raw == null) {
            // 冷启动后还没有原始列表（缓存已按上次过滤结果落盘）：这时才需要拉一次
            selectAsmrPlaylist(playlistId)
            return
        }
        val visible = if (hideR18()) raw.filter { !it.isR18 } else raw
        val likedId = st.asmrPlaylists.firstOrNull { it.name == "__SYS_PLAYLIST_LIKED" }?.id
        val isLiked = playlistId == likedId
        val total = visible.size
        _state.value = st.copy(
            asmrWorks = visible,
            asmrSelectedTotal = total,
            asmrSelectedComplete = true,
            asmrPlaylistCounts = st.asmrPlaylistCounts + (playlistId to total),
            asmrFavoriteWorks = if (isLiked) visible else st.asmrFavoriteWorks,
            asmrLikedKeys = if (isLiked) visible.map { it.key }.toSet() else st.asmrLikedKeys,
            asmrLikedTotal = if (isLiked) total else st.asmrLikedTotal,
            asmrLikedComplete = if (isLiked) true else st.asmrLikedComplete,
        )
        val cur = _state.value
        scope.launch {
            saveAsmrCache(
                cur.asmrAccountKey, cur.asmrPlaylists, playlistId, visible, cur.asmrFavoriteWorks,
                selectedTotal = total,
                likedTotal = cur.asmrLikedTotal,
                selectedComplete = cur.asmrSelectedComplete,
                likedComplete = cur.asmrLikedComplete,
                playlistCounts = cur.asmrPlaylistCounts,
                flush = true,
            )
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
        const val CACHE_SCHEMA_VERSION = 2
        const val MAX_PAGES = 200

        fun progressLabel(progress: AsmrProgress): String = when (progress) {
            AsmrProgress.MARKED -> "想听"
            AsmrProgress.LISTENING -> "在听"
            AsmrProgress.LISTENED -> "听过"
            AsmrProgress.REPLAY -> "重听"
            AsmrProgress.POSTPONED -> "搁置"
        }
    }
}
