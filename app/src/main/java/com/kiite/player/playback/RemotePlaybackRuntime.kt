package com.kiite.player.playback

import com.kiite.player.core.AsmrOneTree
import com.kiite.player.core.CloudFileCandidate
import com.kiite.player.core.CloudKeys
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudTrack
import com.kiite.player.core.CloudTrackSelector
import com.kiite.player.core.CloudWork
import com.kiite.player.core.CredentialKind
import com.kiite.player.core.DlsitePlayTree
import com.kiite.player.core.RemoteTrackDescriptor
import com.kiite.player.data.AsmrGuestTokenProvider
import com.kiite.player.data.AsmrOneApi
import com.kiite.player.data.DlsitePlayClient
import com.kiite.player.data.dlsitePlaySid
import java.io.IOException

/**
 * 播放服务与 UI / debug 入口共享的远端播放依赖（进程内单例）。
 *
 * MediaSessionService 与 MainViewModel 在同一进程，播放服务构造 ExoPlayer 时从这里取解析器；
 * 未初始化时按默认依赖装配（asmr.one 多镜像 + guest token 内存缓存 + DLsite Play 会话读取）。
 */
object RemotePlaybackRuntime {
    val registry = RemoteTrackRegistry()

    @Volatile
    var lowQualityPreferred: Boolean = false

    @Volatile
    var resolver: RemoteStreamResolver? = null
        private set

    @Volatile
    var api: AsmrOneApi? = null
        private set

    @Volatile
    var guestTokens: AsmrGuestTokenProvider? = null
        private set

    @Volatile
    var dlsitePlay: DlsitePlayClient? = null
        private set

    @Synchronized
    fun ensureConfigured() {
        if (resolver != null) return
        val asmr = AsmrOneApi()
        val guest = AsmrGuestTokenProvider(asmr)
        val play = DlsitePlayClient(sidProvider = { dlsitePlaySid() })
        api = asmr
        guestTokens = guest
        dlsitePlay = play
        resolver = RemoteStreamResolver(
            asmrApi = asmr,
            dlsitePlay = play,
            asmrGuestTokens = guest,
            registry = registry,
            lowQualityPreferred = { lowQualityPreferred },
        )
    }

    fun requireResolver(): RemoteStreamResolver {
        ensureConfigured()
        return resolver ?: error("远端播放未初始化")
    }

    /** 详情页选好的曲目 → 播放描述符（封面 / 艺术家来自作品元数据，不写任何临时 URL / token）。 */
    fun descriptorsFor(work: CloudWork, tracks: List<CloudTrack>): List<RemoteTrackDescriptor> =
        tracks.mapNotNull { track ->
            val parsed = CloudKeys.parseTrack(track.stableKey) ?: return@mapNotNull null
            val isAsmr = work.source == CloudSource.ASMR_ONE
            RemoteTrackDescriptor(
                stableKey = track.stableKey,
                source = work.source,
                title = track.title,
                artist = work.circleName,
                workKey = work.key,
                coverUrl = work.coverUrl,
                durationHintMs = track.durationMs ?: (work.durationSec?.let { it * 1000L }),
                credentialKind = if (isAsmr) CredentialKind.ASMR_GUEST_JWT else CredentialKind.DLSITE_SIGNED_URL,
                workCode = if (isAsmr) null else parsed.dlsiteCode,
                fileName = parsed.asmrFileId ?: parsed.dlsiteFileName,
            )
        }

    /**
     * debug 入口：拉取 asmr.one 文件树 → 选轨 → 生成远端描述（stableKey 为唯一持久化 ID）。
     * 流地址不写进描述符，真正播放时由 [RemoteStreamResolver] 重新拉树解析。
     */
    suspend fun buildAsmrQueue(workId: Long, lowQuality: Boolean = false): List<RemoteTrackDescriptor> {
        ensureConfigured()
        val asmr = api ?: throw IOException("asmr.one 客户端未初始化")
        val guest = guestTokens ?: throw IOException("asmr.one token 未初始化")
        val token = guest.token(false)
        val tree = asmr.tracks(workId, token)
        val leaves = AsmrOneTree.leaves(tree).filter { AsmrOneTree.isAudio(it) }
        val candidates = leaves.map { node ->
            CloudFileCandidate(
                path = node.relPath ?: node.displayName,
                streamUrl = node.streamUrl ?: node.downloadUrl,
                downloadUrl = node.downloadUrl,
                lowStreamUrl = node.lowStreamUrl,
                durationMs = node.duration?.let { (it * 1000.0).toLong() },
                sizeBytes = node.size,
                format = AsmrOneTree.extOf(node),
            )
        }
        val selection = CloudTrackSelector.select(candidates, lowQualityPreferred = lowQuality)
        val byPath = leaves.associateBy { it.relPath ?: it.displayName }
        return selection.queue(false).mapNotNull { slot ->
            val node = byPath[slot.relativePath] ?: return@mapNotNull null
            val fileId = node.fileId ?: return@mapNotNull null
            RemoteTrackDescriptor(
                stableKey = CloudKeys.asmrTrack(workId, fileId),
                source = CloudSource.ASMR_ONE,
                title = slot.title,
                artist = node.workTitle,
                workKey = CloudKeys.asmrWork(workId),
                coverUrl = null,
                durationHintMs = slot.selected.durationMs,
                credentialKind = CredentialKind.ASMR_GUEST_JWT,
                fileName = fileId,
            )
        }
    }

    /**
     * debug 入口：已购音声（指定编号或账号下第一部可播的音声）→ 签名 ziptree → 选轨 → 描述。
     */
    suspend fun buildDlsiteQueue(code: String? = null): List<RemoteTrackDescriptor> {
        ensureConfigured()
        val play = dlsitePlay ?: throw IOException("DLsite Play 客户端未初始化")
        var target: String? = code?.let { CloudKeys.normalizeDlsiteCode(it) }
        if (code != null && target == null) throw IOException("非法 DLsite 作品编号：$code")
        if (target == null) {
            val sales = play.sales(0)
            val works = play.works(sales.map { it.workno })
            target = works.firstOrNull { it.isAudio && it.playable != false }?.workno
                ?.let { CloudKeys.normalizeDlsiteCode(it) }
                ?: throw IOException("没有可在线播放的已购音声")
        }
        val normalizedCode = target
        val zip = play.ziptree(normalizedCode)
        val entries = DlsitePlayTree.audioEntries(zip)
        val selection = CloudTrackSelector.select(DlsitePlayTree.toCloudCandidates(entries))
        val byPath = entries.associateBy { it.relativePath }
        return selection.queue(false).mapNotNull { slot ->
            val entry = byPath[slot.relativePath] ?: return@mapNotNull null
            RemoteTrackDescriptor(
                stableKey = CloudKeys.dlsiteTrack(normalizedCode, entry.optimizedName),
                source = CloudSource.DLSITE,
                title = entry.title,
                artist = null,
                workKey = CloudKeys.dlsiteWork(normalizedCode),
                coverUrl = null,
                durationHintMs = entry.durationMs,
                credentialKind = CredentialKind.DLSITE_SIGNED_URL,
                workCode = normalizedCode,
                revision = zip.revision,
                fileName = entry.optimizedName,
            )
        }
    }
}

object RemotePlaybackErrors {
    const val LOCAL_MESSAGE = "无法播放这首音频（文件可能已被移动、删除或损坏）"

    fun isSignatureFailure(causeMessage: String?): Boolean {
        val text = causeMessage.orEmpty()
        return text.contains("HTTP 401") || text.contains("HTTP 403") ||
            text.contains("401") || text.contains("403")
    }

    fun message(isRemote: Boolean, causeMessage: String?): String {
        if (!isRemote) return LOCAL_MESSAGE
        val text = causeMessage.orEmpty().lowercase()
        return when {
            text.contains("401") || text.contains("403") ->
                "云端播放授权已失效，请重新登录或稍后重试"
            text.contains("404") -> "云端音频不存在或已下架"
            text.contains("timeout") || text.contains("timed out") || text.contains("failed to connect") ||
                text.contains("unable to resolve host") || text.contains("unknownhost") ||
                text.contains("network") || text.contains("connect") ->
                "网络异常，无法连接云端，请检查网络后重试"
            else -> "无法播放云端音频，请稍后重试"
        }
    }
}
