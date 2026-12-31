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

    /** 仅音声（SOU）/ 音乐（MUS）且 Play 标记可播时进入原生音频播放；漫画/游戏等走官方页。 */
    val isNativeAudioPlayable: Boolean
        get() = workType in setOf("SOU", "MUS") && playable != false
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
    val vtt: DlsiteVttWrap? = null,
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

@Serializable
data class DlsiteVttWrap(val optimized: DlsiteOptimizedVtt? = null)

@Serializable
data class DlsiteOptimizedVtt(
    val name: String = "",
    val length: Long? = null,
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
                        val record = zip.playfile[hashname] ?: continue
                        val textOptimized = record.text?.optimized
                        val vttOptimized = record.vtt?.optimized
                        if (textOptimized != null && textOptimized.name.isNotBlank()) {
                            out.add(
                                DlsitePlayTextEntry(
                                    relativePath = path,
                                    hashname = hashname,
                                    optimizedName = textOptimized.name,
                                    encoding = textOptimized.encoding,
                                    length = textOptimized.length,
                                    isWebvttJson = false,
                                ),
                            )
                        } else if (vttOptimized != null && vttOptimized.name.isNotBlank()) {
                            out.add(
                                DlsitePlayTextEntry(
                                    relativePath = path,
                                    hashname = hashname,
                                    optimizedName = vttOptimized.name,
                                    encoding = "UTF-8",
                                    length = vttOptimized.length,
                                    isWebvttJson = vttOptimized.name.endsWith(".json", ignoreCase = true),
                                ),
                            )
                        }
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
    /** `.vtt` 文件在 Play 清单里以 `vtt.optimized` 提供、内容是 `.json` 包装的 WebVTT。 */
    val isWebvttJson: Boolean = false,
)

/**
 * DLsite Play 字幕 `.json` → 标准 WebVTT。
 *
 * 真实结构（`playfile.<hash>.type=vtt` → `optimized/<hash>.json`）：
 * `{"webvtt":[{"start_time":"00:00:01.200","end_time":"00:00:03.400","subtitles":["一行目"]}]}`。
 * 标签（如 `<v 青葉>`）在转成 VTT 文本时去掉；无效/缺开始时间的 cue 跳过；按开始时间排序。
 */
object DlsiteSubtitleVtt {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val CLOCK = Regex("(?:(\\d{1,3}):)?(\\d{1,2}):(\\d{1,2})[.,](\\d{1,3})")
    private val TAG = Regex("<[^>]{0,200}>")

    fun fromJson(raw: String): String {
        val root = json.parseToJsonElement(raw)
        val cuesElement: JsonElement? = when (root) {
            is JsonArray -> root
            is JsonObject -> listOf("webvtt", "body", "cues", "subtitles", "captions", "lines")
                .firstNotNullOfOrNull { root[it] as? JsonArray }
            else -> null
        }
        val cues: JsonArray = (cuesElement as? JsonArray)
            ?: throw DlsitePlayException("字幕 JSON 格式无法识别")
        data class Cue(val start: Long, val end: Long, val text: String)
        val parsed = ArrayList<Cue>()
        for (cue in cues) {
            if (cue !is JsonObject) continue
            val start = timeOf(cue["start_time"] ?: cue["startTime"] ?: cue["start"] ?: cue["from"]) ?: continue
            val rawEnd = timeOf(cue["end_time"] ?: cue["endTime"] ?: cue["end"] ?: cue["to"])
            val end = if (rawEnd == null || rawEnd <= start) start + 5_000L else rawEnd
            val text = subtitleText(cue["subtitles"] ?: cue["text"] ?: cue["content"] ?: cue["caption"])
                ?.replace(TAG, "")
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: continue
            parsed.add(Cue(start, end, text))
        }
        parsed.sortBy { it.start }
        val sb = StringBuilder("WEBVTT\n\n")
        parsed.forEachIndexed { index, cue ->
            sb.append(index + 1).append('\n')
            sb.append(vttTime(cue.start)).append(" --> ").append(vttTime(cue.end)).append('\n')
            sb.append(cue.text).append("\n\n")
        }
        return sb.toString()
    }

    private fun subtitleText(element: JsonElement?): String? = when (element) {
        is JsonPrimitive -> element.contentOrNull
        is JsonArray -> element.mapNotNull { subtitleText(it) }.joinToString(" ").takeIf { it.isNotBlank() }
        else -> null
    }

    private fun timeOf(element: JsonElement?): Long? {
        val primitive = element as? JsonPrimitive ?: return null
        val content = primitive.contentOrNull?.trim() ?: return null
        if (primitive.isString) {
            val match = CLOCK.matchEntire(content) ?: return null
            val hours = match.groupValues[1].toLongOrNull() ?: 0L
            val minutes = match.groupValues[2].toLongOrNull() ?: return null
            val seconds = match.groupValues[3].toLongOrNull() ?: return null
            val fraction = match.groupValues[4].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
            return ((hours * 60 + minutes) * 60 + seconds) * 1000 + fraction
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
