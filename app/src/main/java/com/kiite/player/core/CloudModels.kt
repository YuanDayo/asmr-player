package com.kiite.player.core

import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 云端作品来源；LOCAL 仅用于统一 UI 模型，不参与远端 key 编解码。 */
@Serializable
enum class CloudSource { LOCAL, ASMR_ONE, DLSITE }

/** asmr.one / Kikoeru 收听标记的 API 取值。 */
@Serializable
enum class AsmrProgress(val apiValue: String) {
    MARKED("marked"),
    LISTENING("listening"),
    LISTENED("listened"),
    REPLAY("replay"),
    POSTPONED("postponed"),
}

/** 远端曲目在播放时需要的凭证类型；URL / token 本身不进入 MediaItem 或持久化队列。 */
@Serializable
enum class CredentialKind { ANONYMOUS, ASMR_GUEST_JWT, ASMR_USER_JWT, DLSITE_SIGNED_URL }

@Serializable
data class AsmrPlaylist(
    val id: String = "",
    val name: String = "",
    @SerialName("works_count") val worksCount: Int = 0,
    val description: String? = null,
    val privacy: Int? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
) {
    /** 系统歌单内部枚举映射给用户看的名称。 */
    val displayName: String
        get() = when (name) {
            "__SYS_PLAYLIST_LIKED" -> "喜欢"
            "__SYS_PLAYLIST_MARKED" -> "想听"
            "__SYS_PLAYLIST_LISTENING" -> "在听"
            "__SYS_PLAYLIST_LISTENED" -> "听过"
            "__SYS_PLAYLIST_REPLAY" -> "重听"
            "__SYS_PLAYLIST_POSTPONED" -> "搁置"
            else -> name
        }
}

@Serializable
data class RemoteSubtitleRef(
    val path: String? = null,
    val url: String? = null,
    val language: String? = null,
    /** DLsite Play 字幕：运行时通过签名接口换取临时地址，绝不在此字段存签名 URL。 */
    val dlsiteCode: String? = null,
    val optimizedName: String? = null,
)

@Serializable
data class CloudWork(
    val key: String,
    val source: CloudSource,
    val numericId: Long? = null,
    val sourceId: String = "",
    val title: String = "",
    val circleName: String? = null,
    val vas: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val coverUrl: String? = null,
    val ageCategory: String? = null,
    val isR18: Boolean = false,
    val priceText: String? = null,
    val discountRate: Int? = null,
    val rateAverage: Double? = null,
    val reviewCount: Int? = null,
    val dlCount: Long? = null,
    val releaseDate: String? = null,
    val durationSec: Long? = null,
    val hasSubtitle: Boolean = false,
    val dlsitePlaySupported: Boolean? = null,
    val purchased: Boolean? = null,
    /** 作品简介（DLsite 详情页可提供；asmr.one 列表接口暂无此字段）。 */
    val synopsis: String? = null,
)

/**
 * 远端曲目（仅内存模型）。
 * [streamSourceUrl] 等地址不标记 Serializable，避免被误写进队列或缓存文件。
 */
data class CloudTrack(
    val stableKey: String,
    val workKey: String,
    val title: String,
    val relativePath: String,
    val streamSourceUrl: String = "",
    val downloadSourceUrl: String? = null,
    val lowStreamSourceUrl: String? = null,
    val durationMs: Long? = null,
    val sizeBytes: Long? = null,
    val format: String? = null,
    val variantGroup: String = "",
    val subtitleRef: RemoteSubtitleRef? = null,
    val isBonus: Boolean = false,
)

data class RemoteTrackDescriptor(
    val stableKey: String,
    val source: CloudSource,
    val title: String,
    val artist: String?,
    val workKey: String,
    val coverUrl: String?,
    val durationHintMs: Long?,
    val credentialKind: CredentialKind,
    val workCode: String? = null,
    val revision: String? = null,
    val fileName: String? = null,
)

/** 远端稳定 key 的解析结果；编解码只依赖字符串，与临时 URL / 签名无关。 */
sealed interface ParsedCloudKey {
    val source: CloudSource

    data class Work(
        override val source: CloudSource,
        val asmrId: Long? = null,
        val dlsiteCode: String? = null,
    ) : ParsedCloudKey

    data class Track(
        override val source: CloudSource,
        val workKey: String,
        val asmrWorkId: Long? = null,
        val asmrFileId: String? = null,
        val dlsiteCode: String? = null,
        val dlsiteFileName: String? = null,
    ) : ParsedCloudKey
}

object CloudKeys {
    private val DLSITE_CODE = Regex("(RJ|VJ|BJ)\\d{6}(\\d{2})?")
    const val REMOTE_URI_PREFIX = "kiite-remote://track/"

    fun normalizeDlsiteCode(code: String): String? {
        val upper = code.trim().uppercase()
        return upper.takeIf { DLSITE_CODE.matches(it) }
    }

    fun asmrWork(numericId: Long): String {
        require(numericId > 0) { "asmr.one 作品 id 必须为正数" }
        return "work:asmr:$numericId"
    }

    fun dlsiteWork(code: String): String {
        val normalized = normalizeDlsiteCode(code) ?: throw IllegalArgumentException("非法 DLsite 作品编号：$code")
        return "work:dlsite:$normalized"
    }

    fun asmrTrack(workId: Long, fileId: String): String {
        val clean = fileId.trim().trim('/')
        require(workId > 0) { "asmr.one 作品 id 必须为正数" }
        require(clean.isNotEmpty() && ':' !in clean) { "非法 asmr.one 文件标识：$fileId" }
        return "remote:asmr:$workId:$clean"
    }

    fun dlsiteTrack(code: String, fileName: String): String {
        val normalized = normalizeDlsiteCode(code) ?: throw IllegalArgumentException("非法 DLsite 作品编号：$code")
        val clean = fileName.trim().trim('/')
        require(clean.isNotEmpty() && ':' !in clean) { "非法 DLsite 文件名：$fileName" }
        return "remote:dlsite:$normalized:$clean"
    }

    fun isRemoteTrackKey(key: String): Boolean = parseTrack(key) != null

    fun parseWork(key: String): ParsedCloudKey.Work? {
        if (!key.startsWith("work:")) return null
        val parts = key.split(':')
        if (parts.size != 3) return null
        return when (parts[1]) {
            "asmr" -> {
                val id = parts[2].toLongOrNull()?.takeIf { it > 0 } ?: return null
                ParsedCloudKey.Work(CloudSource.ASMR_ONE, asmrId = id)
            }
            "dlsite" -> {
                val code = normalizeDlsiteCode(parts[2]) ?: return null
                ParsedCloudKey.Work(CloudSource.DLSITE, dlsiteCode = code)
            }
            else -> null
        }
    }

    fun parseTrack(key: String): ParsedCloudKey.Track? {
        if (!key.startsWith("remote:")) return null
        val parts = key.split(':', limit = 4)
        if (parts.size != 4) return null
        return when (parts[1]) {
            "asmr" -> {
                val workId = parts[2].toLongOrNull()?.takeIf { it > 0 } ?: return null
                val fileId = parts[3].takeIf { it.isNotBlank() && ':' !in it } ?: return null
                ParsedCloudKey.Track(
                    source = CloudSource.ASMR_ONE,
                    workKey = asmrWork(workId),
                    asmrWorkId = workId,
                    asmrFileId = fileId,
                )
            }
            "dlsite" -> {
                val code = normalizeDlsiteCode(parts[2]) ?: return null
                val fileName = parts[3].takeIf { it.isNotBlank() } ?: return null
                ParsedCloudKey.Track(
                    source = CloudSource.DLSITE,
                    workKey = dlsiteWork(code),
                    dlsiteCode = code,
                    dlsiteFileName = fileName,
                )
            }
            else -> null
        }
    }

    /** 生成 MediaItem 用的占位 URI；真实流地址由 ResolvingDataSource 在播放时解析。 */
    fun encodeRemoteUri(stableKey: String): String =
        REMOTE_URI_PREFIX + URLEncoder.encode(stableKey, Charsets.UTF_8.name()).replace("+", "%20")

    fun decodeRemoteUri(uri: String): String? {
        if (!uri.startsWith(REMOTE_URI_PREFIX)) return null
        val raw = uri.removePrefix(REMOTE_URI_PREFIX).substringBefore('?')
        return runCatching { URLDecoder.decode(raw, Charsets.UTF_8.name()) }.getOrNull()
            ?.takeIf { isRemoteTrackKey(it) }
    }
}


/**
 * 云端统一模型 → asmr.one 旧接口模型。
 *
 * 曲库在线收藏里点下载 / 打开详情仍走既有 asmr.one 下载器与详情页，
 * 它们需要 AsmrOneWork；asmr.one 来源才带数值作品 id，其余来源返回 null。
 */
fun CloudWork.toAsmrOneWork(): AsmrOneWork? {
    if (source != CloudSource.ASMR_ONE) return null
    val id = numericId ?: return null
    return AsmrOneWork(
        id = id,
        title = title.takeIf { it.isNotBlank() },
        name = circleName,
        sourceId = sourceId.takeIf { it.isNotBlank() },
        ageCategory = ageCategory,
        nsfw = isR18,
        hasSubtitle = hasSubtitle,
        mainCoverUrl = coverUrl,
        thumbnailCoverUrl = coverUrl,
    )
}

/** 远端曲目在原生播放页里的展示适配（不落盘、不代表本地文件）；path 只放稳定 key。 */
fun RemoteTrackDescriptor.toDisplayTrackEntry(): TrackEntry {
    val ext = fileName?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() }
        ?: stableKey.substringAfterLast('.', "").takeIf { it.length in 2..5 && it.all { c -> c.isLetterOrDigit() } }
    val name = if (ext != null) title + "." + ext else title
    return TrackEntry(
        path = stableKey,
        name = name,
        folderPath = "",
        folderName = artist?.takeIf { it.isNotBlank() } ?: "云端曲目",
        sizeBytes = 0L,
        modifiedMs = 0L,
        durationMs = durationHintMs,
    )
}
