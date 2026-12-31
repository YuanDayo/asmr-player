package com.kiite.desktop.data

/** 对外领域模型：只包含稳定 ID 与相对路径，绝不含绝对路径/盘符/UNC。 */

data class RootRecord(
    val rootId: String,
    val displayName: String,
    val volumeSerial: String?,
    val volumeType: String,
    val createdAtMs: Long,
)

data class WorkSummary(
    val instanceId: String,
    val workId: String,
    val rootId: String,
    val relDir: String, // 相对曲库根（/ 分隔，根自身为 ""）
    val code: String?,
    val title: String,
    val customTitle: String?,
    val intro: String,
    val rating: Int, // 0..5 星
    val tags: List<String>,
    val hidden: Boolean,
    val removed: Boolean,
    val coverRel: String?,
    val trackCount: Int,
    val scriptCount: Int,
    val hasScript: Boolean,
    val formats: List<String>,
    val revision: Long,
    val updatedAtMs: Long,
)

data class TrackSummary(
    val trackId: String,
    val instanceId: String,
    val rootId: String,
    val relPath: String,
    val name: String,
    val ext: String,
    val durationMs: Long?,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val hasEmbeddedLyrics: Boolean,
    val scripts: List<ScriptAttachmentSummary>,
    val altRelPaths: List<String>,
    val chapterRel: String,
    val missing: Boolean,
    val positionMs: Long = 0L,
)

data class ScriptAttachmentSummary(
    val scriptId: String,
    val relPath: String,
    val format: String,
    val score: Int,
    val reason: String,
    val manual: Boolean = false,
    val ambiguous: Boolean = false,
    val isEmbedded: Boolean = false,
)

data class BookmarkItem(
    val bookmarkId: String,
    val trackId: String,
    val scriptId: String,
    val lineIndex: Int,
    val positionMs: Long,
    val excerpt: String,
    val note: String,
    val tag: String,
    val prevText: String,
    val nextText: String,
    val createdAtMs: Long,
    /** 绑定台本 ScriptId 与当前 ScriptId 不一致时为 true：不直接按旧行号跳转，防错行。 */
    val historicalScript: Boolean = false,
)

data class ReadingPositionRecord(
    val trackId: String,
    val scriptId: String,
    val fingerprint: String,
    val lineCount: Int,
    val lineIndex: Int,
    val lineOffset: Int,
    val ratio: Float,
    val manual: Boolean,
    val updatedAtMs: Long,
)

data class HistoryItem(
    val trackId: String,
    val title: String,
    val instanceId: String,
    val positionMs: Long,
    val durationMs: Long,
    val lastPlayedAtMs: Long,
    val playedCount: Int,
    val finishedAtMs: Long,
)

data class ListeningStats(
    val todayMs: Long,
    val weekMs: Long,
    val totalMs: Long,
    val daily: Map<String, Long>,
    val hourly: Map<Int, Long>,
    val activeDays: Int,
)

@kotlinx.serialization.Serializable
data class SmartFilter(
    val tags: List<String> = emptyList(), // 每个标签都必须存在
    val minRating: Int? = null,
    val maxRating: Int? = null,
    val hasCode: Boolean? = null,
    val hasScript: Boolean? = null,
    val format: String? = null, // 音频格式扩展名，如 mp3 / flac
    val hidden: Boolean? = null, // null = 默认只看未隐藏；true/false = 明确指定隐藏状态
    val includeRemoved: Boolean = false,
) {
    companion object {
        val EMPTY = SmartFilter()
    }
}

data class SmartCollection(
    val collectionId: String,
    val name: String,
    val filter: SmartFilter,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

data class LibraryQuery(
    val search: String = "",
    val tag: String? = null,
    val minRating: Int? = null,
    val hasCode: Boolean? = null,
    val hasScript: Boolean? = null,
    val format: String? = null,
    val showHidden: Boolean = false,
    val showRemoved: Boolean = false,
    val sortBy: SortOrder = SortOrder.NATURAL,
) {
    enum class SortOrder { NATURAL, TITLE, RATING_DESC, RECENT_ADDED, CODE }
}
