package com.kiite.player.domain

import com.kiite.player.core.AsmrOneTree
import com.kiite.player.core.AsmrOneTreeNode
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
import com.kiite.player.core.DlsitePlayUnauthorizedException
import com.kiite.player.core.DlsiteWork
import com.kiite.player.core.RemoteSubtitleRef
import com.kiite.player.core.asmrOneLooksR18
import com.kiite.player.data.AsmrGuestTokenProvider
import com.kiite.player.data.AsmrOneApi
import com.kiite.player.data.DlsitePlayClient
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val DLSITE_SUBTITLE_TAG = "dlsite:"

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
) {
    private val _detail = MutableStateFlow(CloudDetailState())
    val detail: StateFlow<CloudDetailState> = _detail.asStateFlow()
    private var job: Job? = null

    fun loadAsmr(workId: Long, lowQuality: Boolean = false) {
        job?.cancel()
        _detail.value = CloudDetailState(source = CloudSource.ASMR_ONE, id = workId.toString(), loading = true)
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

    fun loadDlsite(code: String) {
        job?.cancel()
        val normalized = CloudKeys.normalizeDlsiteCode(code) ?: code.trim().uppercase()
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
            lowQualityPreferred = lowQuality,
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
