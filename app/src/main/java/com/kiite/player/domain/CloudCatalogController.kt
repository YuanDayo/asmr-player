package com.kiite.player.domain

import com.kiite.player.core.AsmrOneCircleItem
import com.kiite.player.core.AsmrOneTagItem
import com.kiite.player.core.AsmrOneTree
import com.kiite.player.core.AsmrOneTreeNode
import com.kiite.player.core.AsmrOneVaItem
import com.kiite.player.core.AsmrOneWork
import com.kiite.player.core.CloudFileCandidate
import com.kiite.player.core.CloudKeys
import com.kiite.player.core.CloudSelection
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudSubtitleCandidate
import com.kiite.player.core.CloudTrack
import com.kiite.player.core.CloudTrackSelector
import com.kiite.player.core.CloudTrackSlot
import com.kiite.player.core.CloudWork
import com.kiite.player.core.DlsitePlayCloudflareChallengeException
import com.kiite.player.core.DlsitePlayException
import com.kiite.player.core.DlsitePlayTree
import com.kiite.player.core.DlsitePlayWork
import com.kiite.player.core.DlsitePlayUnauthorizedException
import com.kiite.player.core.DlsiteWork
import com.kiite.player.core.RemoteSubtitleRef
import com.kiite.player.core.asmrOneLooksR18
import com.kiite.player.data.AsmrGuestTokenProvider
import com.kiite.player.data.AsmrOneApi
import com.kiite.player.data.DlsiteClient
import com.kiite.player.data.DlsiteListKind
import com.kiite.player.data.DlsitePlayClient
import com.kiite.player.data.DlsiteStoreClient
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
import kotlinx.serialization.json.contentOrNull

private const val PAGE_SIZE = 20
private const val DLSITE_SUBTITLE_TAG = "dlsite:"

data class CloudHomeFeedState(
    val loading: Boolean = false,
    val asmr: List<CloudWork> = emptyList(),
    val dlsite: List<CloudWork> = emptyList(),
    val error: String? = null,
    /** 刷新失败但保留了上次数据（界面标「缓存数据」）。 */
    val stale: Boolean = false,
)

data class CloudExploreState(
    val source: CloudSource = CloudSource.ASMR_ONE,
    val query: String = "",
    val sort: String = "dl_count",
    val subtitleOnly: Boolean = false,
    val loading: Boolean = false,
    val items: List<CloudWork> = emptyList(),
    val rawPage: Int = 0,
    val hasMore: Boolean = false,
    val error: String? = null,
    val generation: Int = 0,
    /** 排序方向：true = 升序（asc），false = 降序（desc）。仅 kikoeru 生效。 */
    val ascending: Boolean = false,
    /** 分类筛选（单选）：标签 / 社团 / 声优，三选一。 */
    val tagId: Long? = null,
    val circleId: Long? = null,
    val vaId: String? = null,
    val tagName: String? = null,
    val circleName: String? = null,
    val vaName: String? = null,
)

/** 云端探索的分类候选（标签 / 社团 / 声优），公开接口一次性拉取后缓存。 */
data class CloudExploreFacetsState(
    val loading: Boolean = false,
    val tags: List<AsmrOneTagItem> = emptyList(),
    val circles: List<AsmrOneCircleItem> = emptyList(),
    val vas: List<AsmrOneVaItem> = emptyList(),
    val error: String? = null,
) {
    val loaded: Boolean get() = tags.isNotEmpty() || circles.isNotEmpty() || vas.isNotEmpty()
}

data class CloudDetailState(
    val source: CloudSource? = null,
    val id: String? = null,
    val work: CloudWork? = null,
    val asmrWork: AsmrOneWork? = null,
    val mainTracks: List<CloudTrack> = emptyList(),
    val bonusTracks: List<CloudTrack> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    // DLsite Play 状态（stage 3）
    val dlsiteLoginRequired: Boolean = false,
    val dlsiteCloudflareChallenge: Boolean = false,
    val dlsiteOwned: Boolean? = null,
    val dlsitePlayable: Boolean? = null,
    val dlsitePlayError: String? = null,
) {
    /** R18 详情不能展示标题 / 封面 / 曲目（hideR18 开启时）。 */
    val isBlockedByR18: Boolean get() = work?.isR18 == true
}

/**
 * 云端目录：作品详情聚合（元数据 + 文件树 → 选轨 + 字幕引用）。
 *
 * asmr.one 走 guest token 拉 `/api/work/{id}` 与 `/api/tracks/{id}`；
 * DLsite 首期只做基础详情展示（元数据来自现有 [DlsiteClient.fetch]，曲目 / 在线播放仍走应用内下载 / 官方 Play）。
 * R18 过滤在 UI 层依据 hideR18 做展示阻断；选轨与字幕匹配复用纯函数 [CloudTrackSelector]。
 */
class CloudCatalogController(
    private val api: AsmrOneApi,
    private val guestTokens: AsmrGuestTokenProvider,
    private val scope: CoroutineScope,
    private val dlsiteFetcher: suspend (String) -> DlsiteWork? = { null },
    private val dlsitePlay: DlsitePlayClient? = null,
    private val dlsiteStore: DlsiteStoreClient? = null,
    private val hideR18: () -> Boolean = { false },
) {
    private val _detail = MutableStateFlow(CloudDetailState())
    val detail: StateFlow<CloudDetailState> = _detail.asStateFlow()
    private var job: Job? = null

    private val _homeFeed = MutableStateFlow(CloudHomeFeedState())
    val homeFeed: StateFlow<CloudHomeFeedState> = _homeFeed.asStateFlow()
    private var feedJob: Job? = null

    private val _explore = MutableStateFlow(CloudExploreState())
    val explore: StateFlow<CloudExploreState> = _explore.asStateFlow()
    private var exploreJob: Job? = null
    private var exploreGeneration = 0

    private val _exploreFacets = MutableStateFlow(CloudExploreFacetsState())
    val exploreFacets: StateFlow<CloudExploreFacetsState> = _exploreFacets.asStateFlow()
    private var facetsJob: Job? = null

    /** 拉取 kikoeru 的分类候选（标签 / 社团 / 声优）。已有数据且非 force 时不重复请求。 */
    fun loadExploreFacets(force: Boolean = false) {
        val cur = _exploreFacets.value
        if (cur.loading) return
        if (!force && cur.loaded) return
        facetsJob?.cancel()
        _exploreFacets.value = cur.copy(loading = true, error = null)
        facetsJob = scope.launch {
            try {
                val tags = api.tags()
                val circles = api.circles()
                val vas = api.vas()
                _exploreFacets.value = CloudExploreFacetsState(
                    loading = false,
                    tags = tags,
                    circles = circles,
                    vas = vas,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _exploreFacets.value = _exploreFacets.value.copy(
                    loading = false,
                    error = "加载分类失败：" + readable(e),
                )
            }
        }
    }

    fun loadHomeFeed() {
        feedJob?.cancel()
        val prev = _homeFeed.value
        _homeFeed.value = prev.copy(loading = true, error = null)
        feedJob = scope.launch {
            var asmr = prev.asmr
            var dlsite = prev.dlsite
            var asmrErr: String? = null
            var dlsiteErr: String? = null
            try {
                val list = fetchAsmrFiltered(keyword = null, order = "dl_count", startPage = 1, target = 12)
                asmr = list
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                asmrErr = readable(e)
            }
            try {
                val store = dlsiteStore ?: throw IOException("商店客户端未初始化")
                val owned: List<CloudWork> = dlsitePlay?.takeIf { it.hasSession() }?.let { play ->
                    runCatching { play.authorize(); play.ownedWorks().map { it.toCloudWork() } }.getOrNull()
                }.orEmpty()
                val base: List<CloudWork> = if (owned.isNotEmpty()) owned else store.fetchList(DlsiteListKind.FREE, 12)
                dlsite = if (hideR18()) base.filter { !it.isR18 } else base
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                dlsiteErr = readable(e)
            }
            val bothFailed = asmrErr != null && dlsiteErr != null
            _homeFeed.value = CloudHomeFeedState(
                loading = false,
                asmr = asmr,
                dlsite = dlsite,
                error = if (bothFailed) "云端内容加载失败：" + (asmrErr ?: dlsiteErr) else null,
                stale = (asmrErr != null && prev.asmr.isNotEmpty()) || (dlsiteErr != null && prev.dlsite.isNotEmpty()),
            )
        }
    }

    fun openExplore(
        source: CloudSource,
        query: String = "",
        sort: String = "",
        subtitleOnly: Boolean = false,
        ascending: Boolean = false,
        tagId: Long? = null,
        circleId: Long? = null,
        vaId: String? = null,
        tagName: String? = null,
        circleName: String? = null,
        vaName: String? = null,
    ) {
        val initialSort = sort.ifBlank { if (source == CloudSource.DLSITE) "new" else "dl_count" }
        exploreJob?.cancel()
        val gen = ++exploreGeneration
        _explore.value = CloudExploreState(
            source = source,
            query = query,
            sort = initialSort,
            subtitleOnly = subtitleOnly,
            loading = true,
            generation = gen,
            ascending = ascending,
            tagId = tagId,
            circleId = circleId,
            vaId = vaId,
            tagName = tagName,
            circleName = circleName,
            vaName = vaName,
        )
        exploreJob = scope.launch {
            try {
                val items = fetchExplorePage(
                    gen, source, query, initialSort, subtitleOnly, 1,
                    ascending = ascending, tagId = tagId, circleId = circleId, vaId = vaId,
                )
                if (gen != exploreGeneration) return@launch
                val st = _explore.value
                val filtered = filterR18(items)
                val exhausted = source == CloudSource.DLSITE || items.isEmpty() || items.size < PAGE_SIZE
                _explore.value = st.copy(
                    loading = false,
                    items = filtered,
                    rawPage = 1,
                    hasMore = !exhausted,
                    error = if (filtered.isEmpty()) "没有找到云端作品" else null,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == exploreGeneration) {
                    _explore.value = _explore.value.copy(loading = false, error = "加载失败：" + readable(e), hasMore = false)
                }
            }
        }
    }

    fun loadMoreExplore() {
        val st = _explore.value
        if (st.loading || !st.hasMore) return
        val gen = exploreGeneration
        _explore.value = st.copy(loading = true, error = null)
        exploreJob = scope.launch {
            try {
                val items = fetchExplorePage(
                    gen, st.source, st.query, st.sort, st.subtitleOnly, st.rawPage + 1,
                    ascending = st.ascending, tagId = st.tagId, circleId = st.circleId, vaId = st.vaId,
                )
                if (gen != exploreGeneration) return@launch
                val merged = (st.items + filterR18(items)).distinctBy { it.key }
                _explore.value = _explore.value.copy(
                    loading = false,
                    items = merged,
                    rawPage = st.rawPage + 1,
                    hasMore = items.isNotEmpty() && items.size >= PAGE_SIZE && st.source != CloudSource.DLSITE,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == exploreGeneration) {
                    _explore.value = _explore.value.copy(loading = false, error = "加载更多失败：" + readable(e))
                }
            }
        }
    }

    private fun filterR18(list: List<CloudWork>): List<CloudWork> =
        if (hideR18()) list.filter { !it.isR18 && !asmrOneLooksR18(it.ageCategory) } else list

    private suspend fun fetchAsmrFiltered(keyword: String?, order: String, startPage: Int, target: Int): List<CloudWork> {
        val out = ArrayList<CloudWork>()
        var page = startPage
        var tries = 0
        while (out.size < target && tries < 3) {
            tries++
            val resp = if (keyword.isNullOrBlank()) {
                api.worksPage(page = page, pageSize = PAGE_SIZE, order = order, sort = "desc", subtitle = 0)
            } else {
                api.searchPaged(keyword = keyword, page = page, pageSize = PAGE_SIZE, order = order, sort = "desc")
            }
            val mapped = filterR18(resp.works.map { it.toCloudWork() })
            out.addAll(mapped.filter { w -> out.none { it.key == w.key } })
            val total = resp.pagination?.totalCount ?: 0
            if (resp.works.isEmpty() || (total > 0 && page * PAGE_SIZE >= total)) break
            page++
        }
        return out
    }

    private suspend fun fetchExplorePage(
        gen: Int,
        source: CloudSource,
        query: String,
        sort: String,
        subtitleOnly: Boolean,
        page: Int,
        ascending: Boolean = false,
        tagId: Long? = null,
        circleId: Long? = null,
        vaId: String? = null,
    ): List<CloudWork> {
        return if (source == CloudSource.ASMR_ONE) {
            val order = when (sort) {
                "new" -> "create_date"
                "rating" -> "rate_average_2dp"
                "release" -> "release"
                "review" -> "review_count"
                "price" -> "price"
                "random" -> "random"
                else -> "dl_count"
            }
            val sortDir = when {
                order == "random" -> "desc"
                ascending -> "asc"
                else -> "desc"
            }
            val sub = if (subtitleOnly) 1 else 0
            val facetKind = when {
                tagId != null -> "tags"
                circleId != null -> "circles"
                !vaId.isNullOrBlank() -> "vas"
                else -> null
            }
            val facetId = when {
                tagId != null -> tagId.toString()
                circleId != null -> circleId.toString()
                !vaId.isNullOrBlank() -> vaId
                else -> null
            }
            val resp = when {
                facetKind != null && facetId != null -> api.facetWorks(
                    kind = facetKind,
                    id = facetId,
                    page = page,
                    pageSize = PAGE_SIZE,
                    order = order,
                    sort = sortDir,
                    subtitle = sub,
                    keyword = query,
                )
                query.isBlank() -> api.worksPage(
                    page = page,
                    pageSize = PAGE_SIZE,
                    order = order,
                    sort = sortDir,
                    subtitle = sub,
                )
                else -> api.searchPaged(
                    keyword = query,
                    page = page,
                    pageSize = PAGE_SIZE,
                    order = order,
                    sort = sortDir,
                    subtitle = sub,
                )
            }
            resp.works.map { it.toCloudWork() }
        } else {
            if (page > 1) return emptyList()
            val store = dlsiteStore ?: throw IOException("商店客户端未初始化")
            if (query.isNotBlank()) {
                val hits = withContext(Dispatchers.IO) { DlsiteClient.search(query).getOrThrow() }
                val codes = hits.map { it.code }
                withContext(Dispatchers.IO) { store.fetchByCodes(codes) }
            } else if (sort == "owned") {
                val play = dlsitePlay ?: throw IOException("DLsite Play 未初始化")
                if (!play.hasSession()) throw IOException("请先登录 DLsite 后查看已购作品")
                play.authorize()
                play.ownedWorks().map { it.toCloudWork() }.distinctBy { it.key }
            } else {
                val kind = when (sort) {
                    "ranking" -> DlsiteListKind.RANKING
                    "discount" -> DlsiteListKind.DISCOUNT
                    "free" -> DlsiteListKind.FREE
                    else -> DlsiteListKind.NEW
                }
                withContext(Dispatchers.IO) { store.fetchList(kind, PAGE_SIZE) }
            }
        }
    }

    fun loadAsmr(workId: Long, lowQuality: Boolean = false, force: Boolean = false) {
        val key = workId.toString()
        val current = _detail.value
        // 同一作品已有结果（或正在加载）时直接复用：嵌套页返回不重拉。手动刷新走 force。
        if (!force && current.source == CloudSource.ASMR_ONE && current.id == key &&
            (current.loading || current.work != null)
        ) {
            return
        }
        job?.cancel()
        _detail.value = CloudDetailState(source = CloudSource.ASMR_ONE, id = key, loading = true)
        job = scope.launch {
            val next = try {
                fetchAsmrDetail(workId, lowQuality)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                CloudDetailState(
                    source = CloudSource.ASMR_ONE,
                    id = workId.toString(),
                    error = "加载云端详情失败：" + readable(e),
                )
            }
            _detail.value = next
        }
    }

    fun loadDlsite(code: String, force: Boolean = false) {
        val normalized = CloudKeys.normalizeDlsiteCode(code) ?: code.trim().uppercase()
        val current = _detail.value
        if (!force && current.source == CloudSource.DLSITE && current.id == normalized &&
            (current.loading || current.work != null)
        ) {
            return
        }
        job?.cancel()
        _detail.value = CloudDetailState(source = CloudSource.DLSITE, id = normalized, loading = true)
        job = scope.launch {
            val next = try {
                fetchDlsiteDetail(normalized)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                CloudDetailState(source = CloudSource.DLSITE, id = normalized, error = "加载 DLsite 详情失败：" + readable(e))
            }
            _detail.value = next
        }
    }

    fun clear() {
        job?.cancel()
        job = null
        _detail.value = CloudDetailState()
    }

    suspend fun fetchAsmrDetail(workId: Long, lowQuality: Boolean = false): CloudDetailState {
        val token = guestTokens.token(false)
        val work = api.work(workId)
        val tree = api.tracks(workId, token)
        val cloud = work.toCloudWork()
        val leaves = AsmrOneTree.leaves(tree)
        val audioLeaves = leaves.filter { AsmrOneTree.isAudio(it) }
        val pathOf = { node: AsmrOneTreeNode -> node.relPath ?: node.displayName }
        val candidates = audioLeaves.map { node ->
            CloudFileCandidate(
                path = pathOf(node),
                streamUrl = node.streamUrl ?: node.downloadUrl,
                downloadUrl = node.downloadUrl,
                lowStreamUrl = node.lowStreamUrl,
                durationMs = node.duration?.let { (it * 1000.0).toLong() },
                sizeBytes = node.size,
                format = AsmrOneTree.extOf(node),
            )
        }
        val subtitleCandidates = ArrayList<CloudSubtitleCandidate>()
        for (node in leaves) {
            if (AsmrOneTree.isAudio(node)) continue
            val path = pathOf(node)
            if (!CloudTrackSelector.isSubtitlePath(path)) continue
            val url = subtreeMediaSpec(workId, node) ?: continue
            subtitleCandidates.add(CloudSubtitleCandidate(path = path, url = url))
        }
        val selection: CloudSelection = CloudTrackSelector.select(
            files = candidates,
            subtitles = subtitleCandidates,
        )
        val byPath = audioLeaves.associateBy { pathOf(it) }
        fun mapSlots(slots: List<CloudTrackSlot>): List<CloudTrack> = slots.mapNotNull { slot ->
            val node = byPath[slot.relativePath] ?: return@mapNotNull null
            val fileId = node.fileId ?: return@mapNotNull null
            val subtitle = slot.subtitle?.let { sub ->
                RemoteSubtitleRef(
                    path = sub.path,
                    url = sub.url,
                    language = CloudTrackSelector.subtitleLanguage(sub.path, sub.language),
                )
            }
            CloudTrack(
                stableKey = CloudKeys.asmrTrack(workId, fileId),
                workKey = cloud.key,
                title = slot.title,
                relativePath = slot.relativePath,
                streamSourceUrl = slot.selected.streamUrl.orEmpty(),
                downloadSourceUrl = slot.selected.downloadUrl,
                lowStreamSourceUrl = slot.selected.lowStreamUrl,
                durationMs = slot.selected.durationMs,
                sizeBytes = slot.selected.sizeBytes,
                format = slot.selected.format,
                variantGroup = slot.variantGroup,
                subtitleRef = subtitle,
                isBonus = slot.isBonus,
            )
        }
        return CloudDetailState(
            source = CloudSource.ASMR_ONE,
            id = workId.toString(),
            work = cloud,
            asmrWork = work,
            mainTracks = mapSlots(selection.main),
            bonusTracks = mapSlots(selection.bonuses),
        )
    }

    suspend fun fetchDlsiteDetail(code: String): CloudDetailState {
        val normalized = CloudKeys.normalizeDlsiteCode(code)
            ?: throw IOException("非法 DLsite 作品编号：$code")
        val fetched = runCatching { dlsiteFetcher(normalized) }.getOrNull()
        val cloud = if (fetched != null) {
            CloudWork(
                key = CloudKeys.dlsiteWork(normalized),
                source = CloudSource.DLSITE,
                numericId = null,
                sourceId = normalized,
                title = fetched.title.orEmpty().ifBlank { normalized },
                circleName = fetched.circle,
                vas = fetched.voiceActors,
                tags = fetched.tags,
                coverUrl = fetched.coverUrl,
                ageCategory = if (fetched.r18) "adult" else "all",
                isR18 = fetched.r18,
                releaseDate = fetched.releaseDate,
                hasSubtitle = false,
                purchased = fetched.owned,
                synopsis = fetched.synopsis,
            )
        } else {
            CloudWork(
                key = CloudKeys.dlsiteWork(normalized),
                source = CloudSource.DLSITE,
                numericId = null,
                sourceId = normalized,
                title = normalized,
            )
        }
        val base = CloudDetailState(source = CloudSource.DLSITE, id = normalized, work = cloud, loading = false)
        val play = dlsitePlay ?: return base
        if (!play.hasSession()) return base.copy(dlsiteLoginRequired = true)
        return try {
            play.authorize()
            val owned = play.ownedWorks()
            val match = owned.firstOrNull { CloudKeys.normalizeDlsiteCode(it.workno) == normalized }
            if (match == null) {
                return base.copy(
                    work = cloud.copy(purchased = false, dlsitePlaySupported = false),
                    dlsiteOwned = false,
                    dlsitePlayable = false,
                )
            }
            val playable = match.isNativeAudioPlayable
            val work = cloud.copy(
                title = cloud.title.takeIf { it.isNotBlank() && it != normalized } ?: match.displayName().ifBlank { normalized },
                purchased = true,
                dlsitePlaySupported = playable,
            )
            if (!playable) {
                return base.copy(work = work, dlsiteOwned = true, dlsitePlayable = false)
            }
            val zip = play.ziptree(normalized)
            val entries = DlsitePlayTree.audioEntries(zip)
            val subtitleCandidates = DlsitePlayTree.textEntries(zip)
                .filter { it.isWebvttJson || CloudTrackSelector.isSubtitlePath(it.relativePath) }
                .map { entry ->
                    CloudSubtitleCandidate(
                        path = entry.relativePath,
                        url = DLSITE_SUBTITLE_TAG + entry.optimizedName,
                        language = CloudTrackSelector.subtitleLanguage(entry.relativePath),
                    )
                }
            val selection = CloudTrackSelector.select(
                files = DlsitePlayTree.toCloudCandidates(entries),
                subtitles = subtitleCandidates,
            )
            val byPath = entries.associateBy { it.relativePath }
            fun mapSlots(slots: List<CloudTrackSlot>): List<CloudTrack> = slots.mapNotNull { slot ->
                val entry = byPath[slot.relativePath] ?: return@mapNotNull null
                val subtitle = slot.subtitle?.let { sub ->
                    RemoteSubtitleRef(
                        path = sub.path,
                        url = null,
                        language = CloudTrackSelector.subtitleLanguage(sub.path, sub.language),
                        dlsiteCode = normalized,
                        optimizedName = sub.url.removePrefix(DLSITE_SUBTITLE_TAG),
                    )
                }
                CloudTrack(
                    stableKey = CloudKeys.dlsiteTrack(normalized, entry.optimizedName),
                    workKey = work.key,
                    title = slot.title,
                    relativePath = slot.relativePath,
                    streamSourceUrl = "",
                    downloadSourceUrl = null,
                    lowStreamSourceUrl = null,
                    durationMs = entry.durationMs,
                    sizeBytes = entry.sizeBytes,
                    format = entry.optimizedName.substringAfterLast('.', "").lowercase(),
                    variantGroup = slot.variantGroup,
                    subtitleRef = subtitle,
                    isBonus = slot.isBonus,
                )
            }
            base.copy(
                work = work,
                mainTracks = mapSlots(selection.main),
                bonusTracks = mapSlots(selection.bonuses),
                dlsiteOwned = true,
                dlsitePlayable = true,
            )
        } catch (e: DlsitePlayCloudflareChallengeException) {
            base.copy(dlsiteCloudflareChallenge = true, dlsitePlayError = "DLsite Play 需要完成人机验证")
        } catch (e: DlsitePlayUnauthorizedException) {
            base.copy(dlsiteLoginRequired = true, dlsitePlayError = "DLsite 登录已失效，请重新登录")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            base.copy(dlsitePlayError = "DLsite Play 检查失败：" + readable(e))
        }
    }

    private fun subtreeMediaSpec(workId: Long, node: AsmrOneTreeNode): String? {
        node.downloadUrl?.let { return it }
        val src = node.source?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            src.startsWith("http://") || src.startsWith("https://") || src.startsWith("/") -> src
            src.startsWith(AsmrOneTree.HASH_TAG) ->
                "/api/media/download/" + src.removePrefix(AsmrOneTree.HASH_TAG)
            else -> "/api/media/$workId/" + src.trim('/')
        }
    }

    private fun readable(e: Throwable): String = e.message ?: e.javaClass.simpleName
}

fun AsmrOneWork.toCloudWork(): CloudWork = CloudWork(
    key = CloudKeys.asmrWork(id),
    source = CloudSource.ASMR_ONE,
    numericId = id,
    sourceId = sourceId.orEmpty(),
    title = title.orEmpty().ifBlank { "#" + id },
    circleName = circleName,
    vas = vaNames,
    tags = tags.mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } },
    coverUrl = coverUrl,
    ageCategory = ageCategory,
    isR18 = asmrOneLooksR18(ageCategory) || nsfw == true,
    priceText = when {
        price == null -> null
        price == 0 -> "免费"
        else -> price.toString()
    },
    rateAverage = rateAverage,
    reviewCount = reviewCount ?: rateCount,
    dlCount = dlCount,
    releaseDate = release,
    durationSec = duration?.toLong(),
    hasSubtitle = hasSubtitle == true,
    dlsitePlaySupported = null,
    purchased = null,
)


/** DLsite Play 已购作品（v4 works）→ 统一云端模型。 */
fun DlsitePlayWork.toCloudWork(): CloudWork {
    val code = CloudKeys.normalizeDlsiteCode(workno) ?: workno.uppercase()
    val makerName = (maker as? kotlinx.serialization.json.JsonObject)?.get("name")?.let { el ->
        when (el) {
            is kotlinx.serialization.json.JsonObject -> el.values.firstOrNull()?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
            is kotlinx.serialization.json.JsonPrimitive -> el.contentOrNull
            else -> null
        }
    }
    return CloudWork(
        key = CloudKeys.dlsiteWork(code),
        source = CloudSource.DLSITE,
        numericId = null,
        sourceId = code,
        title = displayName().ifBlank { code },
        circleName = makerName,
        ageCategory = age,
        isR18 = age?.contains("r18", true) == true || age?.contains("adult", true) == true,
        hasSubtitle = false,
        dlsitePlaySupported = playable,
        purchased = true,
    )
}
