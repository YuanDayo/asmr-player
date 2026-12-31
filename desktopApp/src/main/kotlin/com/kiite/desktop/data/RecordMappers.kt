package com.kiite.desktop.data

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** 统一的 SQLite 行 -> 领域模型映射（只输出 ID 与相对路径）。 */
class RecordMappers(private val db: Database) {

    private val json = Json { ignoreUnknownKeys = true }

    fun readStrings(encoded: String): List<String> =
        runCatching { json.decodeFromString(ListSerializer(String.serializer()), encoded) }.getOrDefault(emptyList())

    fun mapWork(r: ResultSetRow): WorkSummary {
        val custom = r.strOrNull("custom_title")?.takeIf { it.isNotBlank() }
        val folderName = r.str("folder_name").ifBlank { r.str("rel_dir").substringAfterLast('/') }
            .ifBlank { r.strOrNull("code") ?: "曲库作品" }
        val formats = readStrings(r.str("formats_json"))
        val scriptCount = r.int("script_count")
        return WorkSummary(
            instanceId = r.str("instance_id"),
            workId = r.str("work_id"),
            rootId = r.str("root_id"),
            relDir = r.str("rel_dir"),
            code = r.strOrNull("code"),
            title = custom ?: folderName,
            customTitle = custom,
            intro = r.str("intro"),
            rating = r.int("rating"),
            tags = readStrings(r.str("tags_json")),
            hidden = r.bool("hidden"),
            removed = r.bool("removed"),
            coverRel = r.strOrNull("cover_rel"),
            trackCount = r.int("track_count"),
            scriptCount = scriptCount,
            hasScript = r.bool("has_script") || scriptCount > 0,
            formats = formats,
            revision = r.long("revision"),
            updatedAtMs = r.long("updated_at_ms"),
        )
    }

    fun mapTrack(r: ResultSetRow): TrackSummary {
        val scripts = loadTrackScripts(r.str("track_id"))
        val alts = loadTrackAlts(r)
        return TrackSummary(
            trackId = r.str("track_id"),
            instanceId = r.str("instance_id"),
            rootId = r.str("root_id"),
            relPath = r.str("rel_path"),
            name = r.str("name"),
            ext = r.str("ext"),
            durationMs = r.longOrNull("duration_ms"),
            sizeBytes = r.long("size_bytes"),
            modifiedMs = r.long("modified_ms"),
            hasEmbeddedLyrics = !r.strOrNull("embedded_lyrics").isNullOrBlank(),
            scripts = scripts,
            altRelPaths = alts,
            chapterRel = r.str("chapter_rel"),
            missing = r.bool("missing"),
            positionMs = r.intOrNull("position_ms")?.toLong() ?: runCatching { r.long("position_ms") }.getOrDefault(0L),
        )
    }

    fun mapTrackById(trackId: String): TrackSummary? {
        val r = db.queryFirstOrNull(
            "SELECT t.*, COALESCE(p.position_ms, 0) AS position_ms FROM tracks t LEFT JOIN progress p ON p.track_id=t.track_id WHERE t.track_id=?",
            trackId,
        ) ?: return null
        return mapTrack(r)
    }

    fun listTracksOfInstance(instanceId: String): List<TrackSummary> =
        db.queryRows(
            "SELECT t.*, COALESCE(p.position_ms, 0) AS position_ms FROM tracks t LEFT JOIN progress p ON p.track_id=t.track_id WHERE t.instance_id=? ORDER BY t.rel_path",
            instanceId,
        ).map { mapTrack(it) }

    fun loadTrackScripts(trackId: String): List<ScriptAttachmentSummary> =
        db.queryRows("SELECT * FROM track_scripts WHERE track_id=? ORDER BY ordinal ASC, score DESC", trackId).map { r ->
            ScriptAttachmentSummary(
                scriptId = r.str("script_id"),
                relPath = r.str("rel_path"),
                format = r.str("format"),
                score = r.int("score"),
                reason = r.str("reason"),
                manual = r.bool("manual"),
                ambiguous = r.bool("ambiguous"),
            )
        }

    /** 同名多格式备选曲目（复用 core `LibraryScanner` 的合并归组口径：抹掉格式目录后按 baseName 分组）。 */
    private fun loadTrackAlts(r: ResultSetRow): List<String> {
        val instanceId = r.str("instance_id")
        val primaryRel = r.str("rel_path")
        val base = r.str("name").substringBeforeLast('.')
        val chapterKey = normalizeFormatFolder(r.str("chapter_rel"))
        val fromStored = runCatching { readStrings(r.str("alt_paths_json")) }.getOrDefault(emptyList()).filter { it != primaryRel }
        val fromSiblings = db.queryRows("SELECT track_id, rel_path, name, chapter_rel FROM tracks WHERE instance_id=? ORDER BY rel_path", instanceId)
            .filter { other ->
                val otherBase = other.str("name").substringBeforeLast('.')
                other.str("track_id") != r.str("track_id") &&
                    otherBase.equals(base, ignoreCase = true) &&
                    normalizeFormatFolder(other.str("chapter_rel")) == chapterKey
            }
            .map { it.str("rel_path") }
        return (fromStored + fromSiblings).distinct().sorted()
    }

    private fun normalizeFormatFolder(dir: String): String {
        val fmt = setOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "opus", "wma", "ape")
        return dir.split('/').filter { it.isNotBlank() && it.lowercase() !in fmt }.joinToString("/").lowercase()
    }

    companion object {
        fun writeStrings(list: Collection<String>): String {
            val distinct = list.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            return Json.encodeToString(ListSerializer(String.serializer()), distinct)
        }
    }
}
