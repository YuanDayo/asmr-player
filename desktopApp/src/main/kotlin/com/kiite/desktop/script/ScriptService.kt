package com.kiite.desktop.script

import com.kiite.desktop.data.BookmarkItem
import com.kiite.desktop.data.Database
import com.kiite.desktop.data.IdentityIds
import com.kiite.desktop.data.ReadingPositionRecord
import com.kiite.desktop.platform.WinPath
import com.kiite.player.core.CalibrationMath
import com.kiite.player.core.LineShift
import com.kiite.player.core.ParsedScript
import com.kiite.player.core.ReadingPosition
import com.kiite.player.core.ReadingState
import com.kiite.player.core.ScriptCalibration
import com.kiite.player.core.ScriptParser
import java.io.File
import java.util.UUID
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** 台本对外视图模型：只暴露 scriptId 与相对路径。 */
data class ScriptContentView(
    val trackId: String,
    val scriptId: String,
    val relPath: String, // "__embedded__" 表示内嵌歌词/台本
    val fromEmbedded: Boolean,
    val parsed: ParsedScript,
    val lines: List<com.kiite.player.core.TimedLine>, // 已应用校准的有效时间轴
    val calibration: ScriptCalibration,
)

/**
 * 台本解析、阅读位置、校准与书签服务（计划书 4.2）。
 * - 8 种格式复用 `core.ScriptParser`（pdf 抽取由 [JvmPdfTextExtractor] 注入）；
 * - 所有文件绝对路径仅在入参/出参回调边界出现，数据库与返回模型只存 ID 与相对路径；
 * - 阅读位置按 `TrackId + ScriptId` 存取并做指纹校验；台本内容变化（ScriptId 变化）后旧书签标记历史版本，只展示摘录不跳行。
 */
class ScriptService(
    private val db: Database,
    private val absPathForRel: (rootId: String, relPath: String) -> String,
    private val fileExists: (absPath: String) -> Boolean = { File(it).isFile },
    private val pdfExtractor: JvmPdfTextExtractor = JvmPdfTextExtractor(),
) {
    private val parser = ScriptParser(pdfExtractor = pdfExtractor)
    private val json = Json { ignoreUnknownKeys = true }

    // ── 解析与当前台本装载 ──────────────────────────────────────────────────────

    fun parseFile(file: File): ParsedScript = parser.parse(file)

    /** 根据曲目与选中的 ScriptId（或内嵌标记）解析并叠加校准后的台本内容。 */
    fun loadScriptForTrack(trackId: String, requestedScriptId: String? = null, fromEmbedded: Boolean = false): Result<ScriptContentView> {
        val trackRow = db.queryFirstOrNull("SELECT root_id, instance_id, name, embedded_lyrics FROM tracks WHERE track_id=?", trackId)
            ?: return Result.failure(IllegalArgumentException("曲目不存在"))
        val rootId = trackRow.str("root_id")
        val instanceId = trackRow.str("instance_id")

        if (fromEmbedded || requestedScriptId == ReadingState.EMBEDDED) {
            val lyrics = trackRow.strOrNull("embedded_lyrics")
                ?: return Result.failure(IllegalStateException("该曲目没有内嵌歌词/台本"))
            val parsed = parser.parseText(trackRow.str("name") + ".txt", lyrics)
            val sid = IdentityIds.scriptIdFromBytes(instanceId, lyrics.toByteArray(Charsets.UTF_8))
            val cal = loadCalibration(trackId, sid, if (parsed.isTimed) parsed.timedLines.size else parsed.plainText.length)
            return Result.success(
                ScriptContentView(trackId, sid, ReadingState.EMBEDDED, true, parsed, calibrateLines(parsed, cal), cal),
            )
        }

        val scripts = db.queryRows("SELECT * FROM track_scripts WHERE track_id=? ORDER BY manual DESC, ordinal ASC, score DESC", trackId)
        if (scripts.isEmpty()) return Result.failure(IllegalStateException("该曲目尚未关联台本，可在详情页手动指定台本文件"))

        val chosen = (if (requestedScriptId != null) scripts.firstOrNull { it.str("script_id") == requestedScriptId }
            else scripts.firstOrNull { it.bool("manual") } ?: scripts.firstOrNull { !it.bool("ambiguous") } ?: scripts.firstOrNull())
            ?: return Result.failure(IllegalStateException("未找到指定台本"))

        val sid = chosen.str("script_id")
        val rel = chosen.str("rel_path")
        val abs = absPathForRel(rootId, rel)
        if (!fileExists(abs)) return Result.failure(IllegalStateException("台本文件当前不可访问（可能移动或根离线），播放不受影响"))
        val parsed = parser.parse(File(abs))
        val lineCount = if (parsed.isTimed) parsed.timedLines.size else parsed.plainText.length
        val cal = loadCalibration(trackId, sid, lineCount)
        return Result.success(ScriptContentView(trackId, sid, rel, false, parsed, calibrateLines(parsed, cal), cal))
    }

    private fun calibrateLines(parsed: ParsedScript, cal: ScriptCalibration): List<com.kiite.player.core.TimedLine> =
        if (parsed.isTimed) CalibrationMath.apply(parsed.timedLines, cal) else emptyList()

    /** 当前播放位置对应的句下标（已应用校准的时间轴）。 */
    fun activeLineIndex(lines: List<com.kiite.player.core.TimedLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].startMs <= positionMs) idx = i else break
        }
        return idx.coerceAtLeast(if (positionMs >= lines[0].startMs) 0 else -1)
    }

    // ── 手动指定 / 清除台本 ─────────────────────────────────────────────────────

    fun setManualScript(trackId: String, scriptRelPath: String): Result<String> {
        val t = db.queryFirstOrNull("SELECT root_id, instance_id FROM tracks WHERE track_id=?", trackId)
            ?: return Result.failure(IllegalArgumentException("曲目不存在"))
        val cleanRel = try { WinPath.validateRelPath(scriptRelPath) } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("台本路径不合法：${e.message}"))
        }
        val abs = absPathForRel(t.str("root_id"), cleanRel)
        if (!fileExists(abs)) return Result.failure(IllegalArgumentException("台本文件不存在或不可读"))
        val bytes = runCatching { File(abs).readBytes() }.getOrElse {
            return Result.failure(IllegalArgumentException("台本读取失败：${it.message}"))
        }
        val sid = IdentityIds.scriptIdFromShaHex(t.str("instance_id"), IdentityIds.sha256Hex(bytes))
        val format = com.kiite.player.core.ScriptFormat.of(cleanRel)
        if (format == com.kiite.player.core.ScriptFormat.UNKNOWN) {
            return Result.failure(IllegalArgumentException("不支持的台本格式（支持 txt/md/lrc/srt/vtt/ass/docx/pdf）"))
        }
        val now = System.currentTimeMillis()
        db.inTransaction {
            db.execute("INSERT OR REPLACE INTO track_manual_script(track_id, script_rel, cleared, updated_at_ms) VALUES(?,?,0,?)", trackId, cleanRel, now)
            db.execute("DELETE FROM track_scripts WHERE track_id=? AND (manual=1 OR script_id=?)", trackId, sid)
            db.execute("UPDATE track_scripts SET ordinal=ordinal+1 WHERE track_id=?", trackId)
            db.execute(
                "INSERT INTO track_scripts(track_id, script_id, rel_path, format, score, reason, manual, ambiguous, ordinal) VALUES(?,?,?,?,1000000,'手动指定',1,0,0)",
                trackId, sid, cleanRel, format.name,
            )
        }
        return Result.success(sid)
    }

    fun clearManualScript(trackId: String) {
        val now = System.currentTimeMillis()
        db.inTransaction {
            db.execute("INSERT OR REPLACE INTO track_manual_script(track_id, script_rel, cleared, updated_at_ms) VALUES(?,NULL,1,?)", trackId, now)
            db.execute("DELETE FROM track_scripts WHERE track_id=? AND manual=1", trackId)
            db.execute("UPDATE track_scripts SET ordinal = ordinal - 1 WHERE track_id=? AND ordinal > 0", trackId)
        }
    }

    fun manualScriptRel(trackId: String): String? =
        db.queryFirstOrNull("SELECT script_rel, cleared FROM track_manual_script WHERE track_id=?", trackId)
            ?.takeIf { !it.bool("cleared") }?.strOrNull("script_rel")

    // ── 阅读位置（TrackId + ScriptId + 内容指纹校验） ─────────────────────────────

    fun saveReadingPosition(trackId: String, scriptId: String, position: ReadingPosition) {
        val now = System.currentTimeMillis()
        db.inTransaction {
            db.execute(
                """INSERT INTO reading_positions(track_id, script_id, fingerprint, line_count, line_index, line_offset, ratio, manual, updated_at_ms)
                   VALUES(?,?,?,?,?,?,?,?,?)
                   ON CONFLICT(track_id, script_id) DO UPDATE SET fingerprint=excluded.fingerprint, line_count=excluded.line_count,
                     line_index=excluded.line_index, line_offset=excluded.line_offset, ratio=excluded.ratio, manual=excluded.manual, updated_at_ms=excluded.updated_at_ms""",
                trackId, scriptId, position.fingerprint, position.lineCount, position.lineIndex,
                position.lineOffset, position.ratio.toDouble(), if (position.manual) 1 else 0, if (position.updatedAt > 0) position.updatedAt else now,
            )
            db.execute("DELETE FROM reading_positions WHERE rowid NOT IN (SELECT rowid FROM reading_positions ORDER BY updated_at_ms DESC LIMIT 2000)")
        }
    }

    fun loadTimedReadingPosition(trackId: String, scriptId: String, lines: List<com.kiite.player.core.TimedLine>): ReadingPosition? {
        val saved = loadRawPosition(trackId, scriptId) ?: return null
        return ReadingState.validTimed(saved, lines.size, ReadingState.fingerprintTimed(lines))
    }

    fun loadPlainReadingPosition(trackId: String, scriptId: String, plainText: String): ReadingPosition? {
        val saved = loadRawPosition(trackId, scriptId) ?: return null
        return ReadingState.validPlain(saved, ReadingState.fingerprintPlain(plainText))
    }

    private fun loadRawPosition(trackId: String, scriptId: String): ReadingPosition? {
        val r = db.queryFirstOrNull("SELECT * FROM reading_positions WHERE track_id=? AND script_id=?", trackId, scriptId) ?: return null
        return ReadingPosition(
            key = trackId + "\u0000" + scriptId,
            fingerprint = r.str("fingerprint"),
            lineCount = r.int("line_count"),
            lineIndex = r.int("line_index"),
            lineOffset = r.int("line_offset"),
            ratio = r.float("ratio"),
            manual = r.bool("manual"),
            updatedAt = r.long("updated_at_ms"),
        )
    }

    // ── 时间轴校准（整体偏移、单句起止、范围平移） ──────────────────────────────────

    fun loadCalibration(trackId: String, scriptId: String, currentLineCount: Int): ScriptCalibration {
        val r = db.queryFirstOrNull("SELECT * FROM calibration WHERE track_id=? AND script_id=?", trackId, scriptId) ?: return ScriptCalibration(lineCount = currentLineCount)
        val shifts: Map<Int, LineShift> = runCatching {
            json.decodeFromString(MapSerializer(Int.serializer(), LineShift.serializer()), r.str("lines_json"))
        }.getOrDefault(emptyMap())
        val cal = ScriptCalibration(offsetMs = r.long("offset_ms"), lineCount = currentLineCount, lines = shifts)
        // 行数不一致时丢弃旧单句微调，避免错句
        return if (r.int("line_count") != currentLineCount) ScriptCalibration(lineCount = currentLineCount) else cal
    }

    fun saveCalibration(trackId: String, scriptId: String, cal: ScriptCalibration): ScriptCalibration {
        val encoded = json.encodeToString(MapSerializer(Int.serializer(), LineShift.serializer()), cal.lines)
        db.execute(
            """INSERT INTO calibration(track_id, script_id, offset_ms, line_count, lines_json, updated_at_ms) VALUES(?,?,?,?,?,?)
               ON CONFLICT(track_id, script_id) DO UPDATE SET offset_ms=excluded.offset_ms, line_count=excluded.line_count, lines_json=excluded.lines_json, updated_at_ms=excluded.updated_at_ms""",
            trackId, scriptId, cal.offsetMs, cal.lineCount, encoded, System.currentTimeMillis(),
        )
        return cal
    }

    fun shiftOffset(trackId: String, scriptId: String, deltaMs: Long, rawLines: List<com.kiite.player.core.TimedLine>): ScriptCalibration {
        val cur = loadCalibration(trackId, scriptId, rawLines.size)
        return saveCalibration(trackId, scriptId, CalibrationMath.shiftOffset(cur, deltaMs, rawLines.size))
    }

    fun nudgeLineStart(trackId: String, scriptId: String, index: Int, deltaMs: Long, rawLines: List<com.kiite.player.core.TimedLine>): ScriptCalibration {
        val cur = loadCalibration(trackId, scriptId, rawLines.size)
        return saveCalibration(trackId, scriptId, CalibrationMath.nudgeLineStart(rawLines, cur, index, deltaMs))
    }

    fun nudgeLineEnd(trackId: String, scriptId: String, index: Int, deltaMs: Long, rawLines: List<com.kiite.player.core.TimedLine>): ScriptCalibration {
        val cur = loadCalibration(trackId, scriptId, rawLines.size)
        return saveCalibration(trackId, scriptId, CalibrationMath.nudgeLineEnd(rawLines, cur, index, deltaMs))
    }

    fun shiftRange(trackId: String, scriptId: String, from: Int, to: Int, deltaMs: Long, rawLines: List<com.kiite.player.core.TimedLine>): ScriptCalibration {
        val cur = loadCalibration(trackId, scriptId, rawLines.size)
        val range = CalibrationMath.normalizeRange(rawLines.size, from, to) ?: return cur
        return saveCalibration(trackId, scriptId, CalibrationMath.shiftRange(rawLines, cur, range, deltaMs).calibration)
    }

    fun resetCalibration(trackId: String, scriptId: String, lineCount: Int): ScriptCalibration =
        saveCalibration(trackId, scriptId, ScriptCalibration(lineCount = lineCount))

    // ── 书签（绑定 BookmarkId + TrackId + ScriptId；ScriptId 变化后仅显示摘录） ─────

    fun addBookmark(
        trackId: String,
        scriptId: String,
        lineIndex: Int,
        positionMs: Long,
        excerpt: String,
        prevText: String = "",
        nextText: String = "",
        note: String = "",
        tag: String = "",
    ): BookmarkItem {
        require(excerpt.isNotBlank()) { "书签摘录不能为空" }
        val item = BookmarkItem(
            bookmarkId = UUID.randomUUID().toString(),
            trackId = trackId,
            scriptId = scriptId,
            lineIndex = lineIndex,
            positionMs = positionMs.coerceAtLeast(0L),
            excerpt = excerpt.take(500),
            note = note.take(1000),
            tag = tag.take(40),
            prevText = prevText.take(300),
            nextText = nextText.take(300),
            createdAtMs = System.currentTimeMillis(),
            historicalScript = false,
        )
        db.execute(
            "INSERT INTO bookmarks(bookmark_id, track_id, script_id, line_index, position_ms, excerpt, note, tag, prev_text, next_text, created_at_ms) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
            item.bookmarkId, item.trackId, item.scriptId, item.lineIndex, item.positionMs, item.excerpt,
            item.note, item.tag, item.prevText, item.nextText, item.createdAtMs,
        )
        return item
    }

    fun listBookmarks(trackId: String, currentScriptId: String?): List<BookmarkItem> {
        return db.queryRows("SELECT * FROM bookmarks WHERE track_id=? ORDER BY position_ms ASC, created_at_ms DESC", trackId).map { r ->
            val sid = r.str("script_id")
            BookmarkItem(
                bookmarkId = r.str("bookmark_id"),
                trackId = r.str("track_id"),
                scriptId = sid,
                lineIndex = r.int("line_index"),
                positionMs = r.long("position_ms"),
                excerpt = r.str("excerpt"),
                note = r.str("note"),
                tag = r.str("tag"),
                prevText = r.str("prev_text"),
                nextText = r.str("next_text"),
                createdAtMs = r.long("created_at_ms"),
                historicalScript = currentScriptId != null && sid != currentScriptId,
            )
        }
    }

    fun updateBookmarkNoteTag(bookmarkId: String, note: String, tag: String) {
        db.execute("UPDATE bookmarks SET note=?, tag=? WHERE bookmark_id=?", note.take(1000), tag.take(40), bookmarkId)
    }

    fun deleteBookmark(bookmarkId: String) {
        db.execute("DELETE FROM bookmarks WHERE bookmark_id=?", bookmarkId)
    }

    /**
     * 书签点击跳转目标解析：历史台本书签一律返回 null（UI 只展示摘录与上下文，不跳错行）；
     * 当前台本书签也只返回未越界的行号。
     */
    fun bookmarkJumpLine(bookmark: BookmarkItem, lineCount: Int): Int? {
        if (bookmark.historicalScript) return null
        return bookmark.lineIndex.takeIf { it in 0 until lineCount }
    }
}
