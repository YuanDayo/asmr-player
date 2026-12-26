package com.kiite.player.core

import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

class DlsitePlayException(message: String, val status: Int? = null) : Exception(message)
class DlsitePlayUnauthorizedException(message: String = "DLsite Play 登录已失效") : Exception(message)
class DlsitePlayCloudflareChallengeException(message: String = "DLsite Play 需要完成人机验证") : Exception(message)

@Serializable
data class DlsitePlayAuthorize(
    @SerialName("account_id") val accountId: Long? = null,
    @SerialName("customer_id") val customerId: String? = null,
    @SerialName("production_id") val productionId: Long? = null,
    @SerialName("is_super_user") val isSuperUser: Boolean? = null,
    @SerialName("login_id") val loginId: String? = null,
    @SerialName("can_use_manga_translation") val canUseMangaTranslation: Boolean? = null,
) {
    val isAuthorized: Boolean get() = !customerId.isNullOrBlank()
}

@Serializable
data class DlsitePlayCount(
    val user: Int = 0,
    val production: Int = 0,
    @SerialName("page_limit") val pageLimit: Int = 0,
    val concurrency: Int = 0,
)

@Serializable
data class DlsitePlaySale(
    val workno: String = "",
    @SerialName("sales_date") val salesDate: String? = null,
)

@Serializable
data class DlsitePlayWorksResponse(
    val works: List<DlsitePlayWork> = emptyList(),
)

@Serializable
data class DlsitePlayWork(
    val workno: String = "",
    @SerialName("work_type") val workType: String? = null,
    @SerialName("app_type") val appType: String? = null,
    val playable: Boolean? = null,
    val downloadable: Boolean? = null,
    val encodable: Boolean? = null,
    @SerialName("file_type") val fileType: String? = null,
    @SerialName("play_encode_type") val playEncodeType: String? = null,
    val age: String? = null,
    val name: Map<String, String> = emptyMap(),
    @SerialName("genre_ids") val genreIds: List<Int> = emptyList(),
    @SerialName("pc_file_size") val pcFileSize: Long? = null,
    @SerialName("sp_file_size") val spFileSize: Long? = null,
    @SerialName("maker") val maker: JsonElement? = null,
    @SerialName("tags") val tags: JsonElement? = null,
    @SerialName("images") val images: JsonElement? = null,
) {
    fun displayName(locale: String = "ja_JP"): String =
        name[locale] ?: name["ja_JP"] ?: name["en_US"] ?: name.values.firstOrNull().orEmpty()

    val isAudio: Boolean
        get() = workType in setOf("SOU", "MUS") || appType == "sound"
}

@Serializable
data class DlsitePlayIgnore(val works: List<String> = emptyList())

@Serializable
data class DlsitePlayGenre(
    val id: Int = 0,
    @SerialName("category_id") val categoryId: Int? = null,
    val sort: Int? = null,
    val name: Map<String, String> = emptyMap(),
) {
    fun displayName(locale: String = "zh_CN"): String =
        name[locale] ?: name["zh-cn"] ?: name["ja-jp"] ?: name["ja"] ?: name["en"] ?: name.values.firstOrNull().orEmpty()
}

@Serializable
data class DlsitePlayGenresResponse(
    val genres: List<DlsitePlayGenre> = emptyList(),
    val categories: JsonElement? = null,
)

@Serializable
data class DlsitePlaySign(
    val url: String = "",
    val params: Map<String, String> = emptyMap(),
    val expires: String = "",
)

@Serializable
data class DlsiteZipTree(
    val version: String? = null,
    val workno: String = "",
    val revision: String = "",
    val hash: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    val tree: List<DlsiteZipNode> = emptyList(),
    val playfile: Map<String, DlsitePlayFile> = emptyMap(),
)

@Serializable
data class DlsiteZipNode(
    val type: String? = null,
    val name: String? = null,
    val path: String? = null,
    val hashname: String? = null,
    val children: List<DlsiteZipNode> = emptyList(),
)

@Serializable
data class DlsitePlayFile(
    val type: String? = null,
    val length: Long? = null,
    val size: String? = null,
    val audio: DlsiteAudioWrap? = null,
    val text: DlsiteTextWrap? = null,
)

@Serializable
data class DlsiteAudioWrap(val optimized: DlsiteOptimizedAudio? = null)

@Serializable
data class DlsiteOptimizedAudio(
    val name: String = "",
    val duration: Double? = null,
    @SerialName("bit_rate") val bitRate: Long? = null,
    val length: Long? = null,
    val size: String? = null,
)

@Serializable
data class DlsiteTextWrap(val optimized: DlsiteOptimizedText? = null)

@Serializable
data class DlsiteOptimizedText(
    val name: String = "",
    val encoding: String? = null,
    val length: Long? = null,
    val size: String? = null,
)

/** DLsite Play 文件树里的一个可播放音频（tree 路径 ↔ playfile.optimized）。 */
data class DlsitePlayAudioEntry(
    val relativePath: String,
    val title: String,
    val hashname: String,
    val optimizedName: String,
    val durationMs: Long?,
    val sizeBytes: Long?,
    val bitRate: Long?,
)

object DlsitePlayTree {

    fun audioEntries(zip: DlsiteZipTree): List<DlsitePlayAudioEntry> {
        val out = ArrayList<DlsitePlayAudioEntry>()
        fun walk(nodes: List<DlsiteZipNode>, prefix: String) {
            for (node in nodes) {
                val name = node.name.orEmpty()
                val path = if (prefix.isEmpty()) name else "$prefix/$name"
                when (node.type?.lowercase(Locale.ROOT)) {
                    "folder" -> walk(node.children, path)
                    "file" -> {
                        val hashname = node.hashname ?: continue
                        val optimized = zip.playfile[hashname]?.audio?.optimized ?: continue
                        if (optimized.name.isBlank()) continue
                        out.add(
                            DlsitePlayAudioEntry(
                                relativePath = path,
                                title = name.substringBeforeLast('.', name),
                                hashname = hashname,
                                optimizedName = optimized.name,
                                durationMs = optimized.duration?.let { (it * 1000.0).toLong() },
                                sizeBytes = optimized.length,
                                bitRate = optimized.bitRate,
                            ),
                        )
                    }
                }
            }
        }
        walk(zip.tree, "")
        return out
    }

    fun textEntries(zip: DlsiteZipTree): List<DlsitePlayTextEntry> {
        val out = ArrayList<DlsitePlayTextEntry>()
        fun walk(nodes: List<DlsiteZipNode>, prefix: String) {
            for (node in nodes) {
                val name = node.name.orEmpty()
                val path = if (prefix.isEmpty()) name else "$prefix/$name"
                when (node.type?.lowercase(Locale.ROOT)) {
                    "folder" -> walk(node.children, path)
                    "file" -> {
                        val hashname = node.hashname ?: continue
                        val optimized = zip.playfile[hashname]?.text?.optimized ?: continue
                        if (optimized.name.isBlank()) continue
                        out.add(
                            DlsitePlayTextEntry(
                                relativePath = path,
                                hashname = hashname,
                                optimizedName = optimized.name,
                                encoding = optimized.encoding,
                                length = optimized.length,
                            ),
                        )
                    }
                }
            }
        }
        walk(zip.tree, "")
        return out
    }

    fun toCloudCandidates(entries: List<DlsitePlayAudioEntry>): List<CloudFileCandidate> =
        entries.map { e ->
            CloudFileCandidate(
                path = e.relativePath,
                streamUrl = "",
                downloadUrl = null,
                lowStreamUrl = null,
                durationMs = e.durationMs,
                sizeBytes = e.sizeBytes,
                format = e.optimizedName.substringAfterLast('.', "").lowercase(),
            )
        }

    /** 把选轨结果里的每个槽位映射回 playfile 的 optimizedName / hashname。 */
    fun mapSelection(selection: CloudSelection, entries: List<DlsitePlayAudioEntry>): Map<String, DlsitePlayAudioEntry> {
        val byRelative = entries.associateBy { it.relativePath }
        return selection.main.associate { slot ->
            slot.relativePath to (byRelative[slot.relativePath] ?: entries.first { it.optimizedName == slot.selected.path })
        }
    }
}

data class DlsitePlayTextEntry(
    val relativePath: String,
    val hashname: String,
    val optimizedName: String,
    val encoding: String?,
    val length: Long?,
)

/**
 * DLsite Play 字幕 `.json` → 标准 WebVTT。
 *
 * 阶段 0 实测的两个已购音声都不含字幕文件，这里按常见的 `body/cues` 数组与
 * `startTime/endTime`（毫秒）字段做了容错实现；拿到真实字幕样本后需补充 fixture 再收敛。
 */
object DlsiteSubtitleVtt {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun fromJson(raw: String): String {
        val root = json.parseToJsonElement(raw)
        val cuesElement: JsonElement? = when (root) {
            is JsonArray -> root
            is JsonObject -> listOf("body", "cues", "subtitles", "captions", "lines")
                .firstNotNullOfOrNull { root[it] as? JsonArray }
            else -> null
        }
        val cues: JsonArray = (cuesElement as? JsonArray)
            ?: throw DlsitePlayException("字幕 JSON 格式无法识别")
        val sb = StringBuilder("WEBVTT\n\n")
        var index = 0
        for (cue in cues) {
            if (cue !is JsonObject) continue
            val text = textOf(cue["text"] ?: cue["content"] ?: cue["caption"]) ?: continue
            val start = timeOf(cue["startTime"] ?: cue["start"] ?: cue["from"])
            val end = timeOf(cue["endTime"] ?: cue["end"] ?: cue["to"])
            if (start == null || end == null || end <= start) continue
            index++
            sb.append(index).append('\n')
            sb.append(vttTime(start)).append(" --> ").append(vttTime(end)).append('\n')
            sb.append(text.replace("\r", "").trim()).append("\n\n")
        }
        return sb.toString()
    }

    private fun textOf(element: JsonElement?): String? = when (element) {
        is JsonPrimitive -> element.contentOrNull
        is JsonArray -> element.mapNotNull { textOf(it) }.joinToString("\n").takeIf { it.isNotBlank() }
        else -> null
    }

    private fun timeOf(element: JsonElement?): Long? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive.isString && primitive.contentOrNull?.contains(':') == true) {
            val parts = primitive.contentOrNull.orEmpty().split(':')
            if (parts.size == 3) {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].replace(',', '.').toDoubleOrNull() ?: return null
                return ((h * 3600 + m * 60) * 1000 + (s * 1000).toLong())
            }
        }
        return primitive.longOrNull
    }

    private fun vttTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val h = safe / 3_600_000
        val m = (safe / 60_000) % 60
        val s = (safe / 1000) % 60
        val milli = safe % 1000
        return String.format(Locale.ROOT, "%02d:%02d:%02d.%03d", h, m, s, milli)
    }
}
