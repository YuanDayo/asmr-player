package com.kiite.desktop.tools

import com.kiite.desktop.bootstrap.AppServices
import com.kiite.desktop.data.Database
import com.kiite.desktop.data.SettingsStore
import com.kiite.desktop.data.SmartFilter
import com.kiite.player.core.ReadingPosition
import java.io.File
import java.sql.DriverManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * 供 `scripts/verify_upgrade_matrix.py` 调用的种子/校验/表快照工具（仅测试源码集，不进生产包）。
 * 种子使用生产装配 AppServices 与真实 VolumeProbe 生成 ID 与映射，保证安装版 Kiite.exe 可直接读取。
 */
object UpgradeFixtureTool {
    private val json = Json { prettyPrint = true; encodeDefaults = true }
    private val tables = listOf(
        "roots", "path_map", "works", "tracks", "track_scripts", "track_manual_script",
        "reading_positions", "calibration", "bookmarks", "progress", "history",
        "listening_daily", "entity_aliases", "smart_collections", "scan_meta", "path_conflicts",
    )

    @JvmStatic
    fun main(args: Array<String>) {
        val code = try {
            when (args.firstOrNull()) {
                "seed" -> seed(File(args[1]), File(args[2]))
                "verify" -> verify(File(args[1]), File(args[2]))
                "dump" -> dump(File(args[1]), File(args[2]))
                else -> error("usage: UpgradeFixtureTool seed|verify|dump <dataDir> ...")
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            2
        }
        // 确保任何守护/非守护线程都不阻碍测试子进程退出
        kotlin.system.exitProcess(code)
    }

    private fun seed(dataDir: File, mediaRoot: File): Int {
        val s = AppServices.create(dataDir)
        try {
            val reg = s.library.registerRoot(mediaRoot.absolutePath)
            val outcome = s.library.scan()
            check(outcome.completed) { "种子扫描失败：${outcome.message}" }

            val workA = s.library.listWorks().first { it.code == "RJ123456" }
            val tracksA = s.library.listTracks(workA.instanceId)
            val track1 = tracksA.first { it.name == "01.wav" }
            val track2 = tracksA.first { it.name == "02.wav" }
            val workB = s.library.listWorks().first { it.code == "RJ234567" }

            val meta = s.organizer.updateWorkMetadata(
                workA.instanceId, expectedRevision = 1,
                customTitle = "升级保留自定义标题", intro = "升级保留简介：进度书签校准均不可丢",
                rating = 5, tags = listOf("升级标签", "精选"),
            )
            check(meta.isSuccess) { "元数据写入失败：${meta.exceptionOrNull()?.message}" }

            val coll = s.organizer.saveSmartCollection("升级精选集合", SmartFilter(minRating = 4, tags = listOf("升级标签"), hasScript = true))
            check(coll.isSuccess) { "智能集合保存失败：${coll.exceptionOrNull()?.message}" }
            val collectionId = coll.getOrThrow().collectionId

            val view = s.scriptService.loadScriptForTrack(track1.trackId).getOrThrow()
            check(view.lines.size >= 3) { "台本应至少 3 行，实际 ${view.lines.size}" }
            val bm = s.scriptService.addBookmark(
                track1.trackId, view.scriptId, 1, view.lines[1].startMs,
                excerpt = view.lines[1].text, note = "升级书签备注-请勿丢失", tag = "重点",
            )
            s.scriptService.shiftOffset(track1.trackId, view.scriptId, 450L, view.parsed.timedLines)
            val calAfter = s.scriptService.loadCalibration(track1.trackId, view.scriptId, view.parsed.timedLines.size)
            s.scriptService.saveReadingPosition(
                track1.trackId, view.scriptId,
                ReadingPosition(fingerprint = "fp-seed", lineCount = view.lines.size, lineIndex = 1, ratio = 0.35f),
            )

            // 第二首手动指定台本
            val manualRel = workB.relDir + "/手动指定.txt"
            val manualSet = s.scriptService.setManualScript(track2.trackId, manualRel)
            check(manualSet.isSuccess) { "手动指定台本失败：${manualSet.exceptionOrNull()?.message}" }

            // 播放进度、历史与收听统计（按真实 trackId 写入）
            s.db.execute("INSERT OR REPLACE INTO progress(track_id, position_ms, duration_ms, updated_at_ms) VALUES(?,?,?,?)", track1.trackId, 23_456L, track1.durationMs ?: 60_000L, 1_700_000_100_000L)
            s.db.execute("INSERT OR REPLACE INTO progress(track_id, position_ms, duration_ms, updated_at_ms) VALUES(?,?,?,?)", track2.trackId, 9_876L, track2.durationMs ?: 60_000L, 1_700_000_100_100L)
            s.db.execute("INSERT OR REPLACE INTO history(track_id, position_ms, duration_ms, last_played_at_ms, played_count, finished_at_ms) VALUES(?,?,?,?,?,0)", track1.trackId, 23_456L, track1.durationMs ?: 60_000L, 1_700_000_100_000L, 3)
            s.db.execute("INSERT OR REPLACE INTO listening_daily(day, ms) VALUES(?,?)", "2026-12-30", 185_000L)

            s.settings.update { it.copy(themeMode = "DARK", playbackSpeed = 1.5f, volume = 63, windowWidth = 1366, windowHeight = 768) }

            val expected = buildJsonObject {
                put("rootId", reg.rootId)
                put("rootAbs", mediaRoot.absolutePath)
                put("workAInstanceId", workA.instanceId)
                put("workAWorkId", workA.workId)
                put("workBInstanceId", workB.instanceId)
                put("track1Id", track1.trackId)
                put("track2Id", track2.trackId)
                put("scriptId", view.scriptId)
                put("bookmarkId", bm.bookmarkId)
                put("bookmarkPositionMs", bm.positionMs)
                put("bookmarkNote", bm.note)
                put("calOffsetMs", calAfter.offsetMs)
                put("collectionId", collectionId)
                put("progressMs", 23_456L)
                put("customTitle", "升级保留自定义标题")
                put("themeMode", "DARK")
                put("playbackSpeed", 1.5)
                put("volume", 63)
                put("counts", dumpTables(s.db, includeVolatileTimestamps = true))
            }
            File(dataDir, "upgrade-expected.json").writeText(json.encodeToString(JsonObject.serializer(), expected), Charsets.UTF_8)
            File(dataDir, "upgrade-baseline-dump.json").writeText(json.encodeToString(JsonObject.serializer(), dumpAll(s.db)), Charsets.UTF_8)
            println("SEED_OK dataDir=${dataDir.absolutePath}")
            return 0
        } finally {
            s.close()
        }
    }

    private fun verify(dataDir: File, expectedFile: File): Int {
        val expected = json.parseToJsonElement(expectedFile.readText(Charsets.UTF_8)).jsonObject
        val db = Database(File(dataDir, "kiite.db"), File(dataDir, "snapshots")).apply { open() }
        val settings = SettingsStore(File(dataDir, "settings.json"))
        val checks = mutableListOf<Pair<String, Boolean>>()
        try {
            fun q(sql: String, vararg p: Any?) = db.queryFirstOrNull(sql, *p)
            fun s(key: String) = expected[key]!!.jsonPrimitive.content

            val integrity = q("PRAGMA integrity_check")?.str("integrity_check")
            checks += "integrityCheckOk" to (integrity == "ok")
            checks += "schemaVersion=${db.schemaVersion()}" to (db.schemaVersion() == db.currentSchemaVersion)

            val wa = q("SELECT custom_title, intro, rating, tags_json, work_id FROM works WHERE instance_id=?", s("workAInstanceId"))
            checks += "workAExists" to (wa != null)
            checks += "workAWorkIdKept" to (wa?.str("work_id") == s("workAWorkId"))
            checks += "customTitleKept" to (wa?.str("custom_title") == s("customTitle"))
            checks += "ratingKept" to (wa?.int("rating") == 5)
            val tagsText = wa?.str("tags_json").orEmpty()
            checks += "tagsKept" to (tagsText.contains("升级标签") && tagsText.contains("精选"))

            val p1 = q("SELECT position_ms FROM progress WHERE track_id=?", s("track1Id"))
            checks += "progress1Kept" to (p1?.long("position_ms") == s("progressMs").toLong())
            val p2 = q("SELECT position_ms FROM progress WHERE track_id=?", s("track2Id"))
            checks += "progress2Kept" to (p2?.long("position_ms") == 9_876L)

            val bm = q("SELECT excerpt, note, tag FROM bookmarks WHERE bookmark_id=?", s("bookmarkId"))
            checks += "bookmarkKept" to (bm != null && bm.str("note") == s("bookmarkNote"))

            val cal = q("SELECT offset_ms FROM calibration WHERE track_id=? AND script_id=?", s("track1Id"), s("scriptId"))
            checks += "calibrationKept" to (cal != null && cal.long("offset_ms") == s("calOffsetMs").toLong())

            val rp = q("SELECT line_index FROM reading_positions WHERE track_id=? AND script_id=?", s("track1Id"), s("scriptId"))
            checks += "readingPositionKept" to (rp != null && rp.int("line_index") == 1)

            val ms = q("SELECT script_rel FROM track_manual_script WHERE track_id=? AND cleared=0", s("track2Id"))
            checks += "manualScriptKept" to (ms?.strOrNull("script_rel") != null)

            val sc = q("SELECT name, rules_json FROM smart_collections WHERE collection_id=?", s("collectionId"))
            checks += "smartCollectionKept" to (sc != null && sc.str("name") == "升级精选集合")

            val hist = q("SELECT played_count FROM history WHERE track_id=?", s("track1Id"))
            checks += "historyKept" to (hist != null && hist.int("played_count") >= 3)

            val pm = q("SELECT abs_path FROM path_map WHERE root_id=?", s("rootId"))
            checks += "pathMappingKept" to (pm?.str("abs_path")?.replace('/', '\\')?.trimEnd('\\')?.lowercase() == s("rootAbs").replace('/', '\\').trimEnd('\\').lowercase())

            checks += "themeModeKept" to (settings.current.themeMode == s("themeMode"))
            checks += "playbackSpeedKept" to (kotlin.math.abs(settings.current.playbackSpeed - s("playbackSpeed").toFloat()) < 0.001f)
            checks += "volumeKept" to (settings.current.volume == s("volume").toInt())

            val failures = checks.filter { !it.second }.map { it.first }
            val report = buildJsonObject {
                put("ok", JsonPrimitive(failures.isEmpty()))
                put("schemaVersion", JsonPrimitive(db.schemaVersion()))
                put("checks", buildJsonObject { for ((k, v) in checks) put(k, JsonPrimitive(v)) })
                put("failures", buildJsonArray { for (f in failures) add(f) })
            }
            File(dataDir, "upgrade-verify-last.json").writeText(json.encodeToString(JsonObject.serializer(), report), Charsets.UTF_8)
            println("VERIFY_RESULT=" + json.encodeToString(JsonObject.serializer(), report))
            return if (failures.isEmpty()) 0 else 1
        } finally {
            db.close()
        }
    }

    private fun dump(dataDir: File, out: File): Int {
        val db = Database(File(dataDir, "kiite.db"), File(dataDir, "snapshots")).apply { open() }
        try {
            out.writeText(json.encodeToString(JsonObject.serializer(), dumpAll(db)), Charsets.UTF_8)
            println("DUMP_OK")
            return 0
        } finally {
            db.close()
        }
    }

    private fun dumpAll(db: Database): JsonObject = dumpTables(db, includeVolatileTimestamps = false)

    private fun dumpTables(db: Database, includeVolatileTimestamps: Boolean): JsonObject = buildJsonObject {
        val volatileCols = setOf("updated_at_ms", "last_played_at_ms")
        for (t in tables) {
            val cols = db.queryRows("PRAGMA table_info($t)").map { it.str("name") }
                .filter { includeVolatileTimestamps || it !in volatileCols }
            val orderBy = cols.indices.joinToString(",") { (it + 1).toString() }
            val rows: List<JsonArray> = db.queryRows("SELECT * FROM $t ORDER BY $orderBy").map { row ->
                buildJsonArray {
                    for (c in cols) {
                        val v = row.strOrNull(c)
                        if (v == null) add(JsonPrimitive(null as String?)) else add(JsonPrimitive(v))
                    }
                }
            }
            put(t, JsonArray(rows))
        }
    }
}
