package com.kiite.player.playback

import com.kiite.player.core.AsmrOneTree
import com.kiite.player.core.CloudKeys
import com.kiite.player.core.CloudTrackSelector
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CredentialKind
import com.kiite.player.core.ParsedCloudKey
import com.kiite.player.core.RemoteQueueEntry
import com.kiite.player.core.RemoteTrackDescriptor
import com.kiite.player.data.AsmrGuestTokenProvider
import com.kiite.player.data.AsmrOneApi
import com.kiite.player.data.AsmrOneHttpException
import com.kiite.player.data.DlsitePlayClient
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

data class ResolvedStream(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

/** 播放服务内的远端曲目注册表：只保存元数据，不保存临时流地址或凭据。 */
class RemoteTrackRegistry {
    private val map = LinkedHashMap<String, RemoteTrackDescriptor>()

    @Synchronized
    fun register(descriptor: RemoteTrackDescriptor) {
        map[descriptor.stableKey] = descriptor
    }

    @Synchronized
    fun registerAll(descriptors: List<RemoteTrackDescriptor>) {
        descriptors.forEach { map[it.stableKey] = it }
    }

    @Synchronized
    fun find(stableKey: String): RemoteTrackDescriptor? = map[stableKey]

    @Synchronized
    fun remove(stableKey: String) {
        map.remove(stableKey)
    }

    @Synchronized
    fun snapshot(): List<RemoteTrackDescriptor> = map.values.toList()

    @Synchronized
    fun clear() = map.clear()
}

/**
 * stableKey → 临时流地址。asmr.one 按作品拉文件树后取对应节点；DLsite 走签名缓存（提前 120 秒重签）。
 *
 * 返回值里的 Authorization 只在目标 URL 与 asmr.one 当前镜像同源时出现；跨域 CDN 地址永远空头。
 * 正式账号 401 直接抛出，不静默降级 guest；guest 401 强制刷新一次重试。
 */
class RemoteStreamResolver(
    private val asmrApi: AsmrOneApi,
    private val dlsitePlay: DlsitePlayClient?,
    private val asmrGuestTokens: AsmrGuestTokenProvider,
    private val asmrUserTokenProvider: (() -> String?)? = null,
    private val registry: RemoteTrackRegistry = RemotePlaybackRuntime.registry,
    private val lowQualityPreferred: () -> Boolean = { false },
) {
    fun resolveBlocking(stableKey: String): ResolvedStream =
        runBlocking(Dispatchers.IO) { resolve(stableKey) }

    @Throws(IOException::class)
    suspend fun resolve(stableKey: String): ResolvedStream {
        val parsed = CloudKeys.parseTrack(stableKey)
            ?: throw IOException("无效的远端曲目 key")
        return when (parsed.source) {
            CloudSource.ASMR_ONE -> resolveAsmr(parsed)
            CloudSource.DLSITE -> resolveDlsite(parsed)
            CloudSource.LOCAL -> throw IOException("本地曲目不需要远端解析")
        }
    }

    /** 播放中途 403 / 签名失效：作废签名后重新解析（调用方自行恢复播放位置）。 */
    suspend fun resolveAfterForbidden(stableKey: String): ResolvedStream {
        val parsed = CloudKeys.parseTrack(stableKey) ?: throw IOException("无效的远端曲目 key")
        val code = parsed.dlsiteCode
        if (parsed.source == CloudSource.DLSITE && code != null) {
            dlsitePlay?.invalidate(code)
        }
        return resolve(stableKey)
    }

    private suspend fun resolveAsmr(parsed: ParsedCloudKey.Track): ResolvedStream {
        val workId = parsed.asmrWorkId ?: throw IOException("缺少 asmr.one 作品 id")
        val fileId = parsed.asmrFileId ?: throw IOException("缺少 asmr.one 文件 id")
        val descriptor = registry.find(parsed.workKey.let { "remote:asmr:$workId:$fileId" })
        val useUser = descriptor?.credentialKind == CredentialKind.ASMR_USER_JWT &&
            !asmrUserTokenProvider?.invoke().isNullOrBlank()
        var token = if (useUser) asmrUserTokenProvider?.invoke().orEmpty() else asmrGuestTokens.token(false)
        var lastError: AsmrOneHttpException? = null
        for (attempt in 0..1) {
            try {
                val (raw, _) = asmrApi.tracksRaw(workId, token)
                val base = asmrApi.activeBase ?: asmrApi.resolveBase()
                val tree = AsmrOneTree.parseRoot(raw, json)
                val leaves = AsmrOneTree.leaves(tree)
                val node = leaves.firstOrNull { it.fileId == fileId }
                    ?: throw IOException("asmr.one 文件树里找不到目标音频")
                val low = lowQualityPreferred()
                // 省流优先：优先目标节点自己的低码率流；节点没有时找同一轨的其他格式节点
                // （例如 MP3 是原流、WAV 节点带低码率 m4a），只换流地址、不换选中的音轨文件。
                val lowUrl = if (!low) {
                    null
                } else {
                    node.lowStreamUrl ?: run {
                        val group = CloudTrackSelector.variantGroup(node.relPath ?: node.displayName)
                        leaves.firstOrNull { leaf ->
                            !leaf.lowStreamUrl.isNullOrBlank() &&
                                CloudTrackSelector.variantGroup(leaf.relPath ?: leaf.displayName) == group
                        }?.lowStreamUrl
                    }
                }
                val rawUrl = when {
                    !lowUrl.isNullOrBlank() -> lowUrl
                    !node.streamUrl.isNullOrBlank() -> node.streamUrl
                    !node.hash.isNullOrBlank() -> base.trimEnd('/') + "/api/media/stream/" + node.hash
                    !node.downloadUrl.isNullOrBlank() -> node.downloadUrl
                    else -> null
                } ?: throw IOException("asmr.one 节点没有可用播放地址")
                val absolute = resolveAgainstBase(rawUrl, base)
                val headers = asmrApi.authHeadersFor(absolute, base, token)
                return ResolvedStream(absolute, headers)
            } catch (e: AsmrOneHttpException) {
                lastError = e
                if (e.status == 401 && !useUser && attempt == 0) {
                    token = asmrGuestTokens.token(true)
                    continue
                }
                throw e
            }
        }
        throw lastError ?: IOException("asmr.one 解析失败")
    }

    private fun resolveAgainstBase(rawUrl: String, base: String): String = when {
        rawUrl.startsWith("http://") || rawUrl.startsWith("https://") -> rawUrl
        rawUrl.startsWith("/") -> base.trimEnd('/') + rawUrl
        else -> base.trimEnd('/') + "/" + rawUrl.trimStart('/')
    }

    private suspend fun resolveDlsite(parsed: ParsedCloudKey.Track): ResolvedStream {
        val client = dlsitePlay ?: throw IOException("DLsite Play 客户端未初始化")
        val code = parsed.dlsiteCode ?: throw IOException("缺少 DLsite 作品编号")
        val fileName = parsed.dlsiteFileName ?: throw IOException("缺少 DLsite 文件名")
        val signed = client.streamUrl(code, fileName)
        return ResolvedStream(signed.url, emptyMap())
    }

    /** 从持久化队列条目重建远端描述（不恢复临时 URL；播放时由本解析器重新签名 / 拉树）。 */
    fun descriptorFromQueueEntry(entry: RemoteQueueEntry): RemoteTrackDescriptor? {
        val parsed = CloudKeys.parseTrack(entry.key) ?: return null
        return when (parsed.source) {
            CloudSource.ASMR_ONE -> RemoteTrackDescriptor(
                stableKey = entry.key,
                source = CloudSource.ASMR_ONE,
                title = entry.title.ifBlank { parsed.asmrFileId.orEmpty() },
                artist = entry.artist,
                workKey = parsed.workKey,
                coverUrl = entry.coverUrl,
                durationHintMs = entry.durationHintMs,
                credentialKind = CredentialKind.ASMR_GUEST_JWT,
                fileName = parsed.asmrFileId,
            )
            CloudSource.DLSITE -> RemoteTrackDescriptor(
                stableKey = entry.key,
                source = CloudSource.DLSITE,
                title = entry.title.ifBlank { parsed.dlsiteFileName.orEmpty() },
                artist = entry.artist,
                workKey = parsed.workKey,
                coverUrl = entry.coverUrl,
                durationHintMs = entry.durationHintMs,
                credentialKind = CredentialKind.DLSITE_SIGNED_URL,
                workCode = parsed.dlsiteCode,
                fileName = parsed.dlsiteFileName,
            )
            CloudSource.LOCAL -> null
        }
    }

    private companion object {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }
    }
}
