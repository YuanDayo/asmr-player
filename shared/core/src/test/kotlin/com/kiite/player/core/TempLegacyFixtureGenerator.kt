package com.kiite.player.core

import java.io.File
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Test

class TempLegacyFixtureGenerator {
    @Test
    fun generate() {
        val json = Json { encodeDefaults = true; prettyPrint = true }
        val track1 = "D:\\曲库\\RJ0123456 测试作品\\01 第一话.mp3"
        val script1 = "D:\\曲库\\RJ0123456 测试作品\\01 第一话.lrc"
        val track2 = "D:\\曲库\\RJ0123456 测试作品\\02 第二话.wav"
        val pos1Key = ReadingState.key(track1, script1, false)
        val pos2Key = ReadingState.key(track2, null, true)
        val positions = linkedMapOf(
            pos1Key to ReadingPosition(
                key = pos1Key, fingerprint = "4|0123456789abcdef", lineCount = 120,
                lineIndex = 17, lineOffset = -32, ratio = 0.2f, manual = false, updatedAt = 1735000000000L,
            ),
            pos2Key to ReadingPosition(
                key = pos2Key, fingerprint = "882|fedcba9876543210", lineCount = 0,
                lineIndex = 0, lineOffset = 0, ratio = 0.625f, manual = true, updatedAt = 1735000123456L,
            ),
        )
        val bookmarks = listOf(
            Bookmark(
                id = "bm-001", trackPath = track1, trackName = "01 第一话.mp3",
                projectPath = "D:\\曲库\\RJ0123456 测试作品", projectName = "RJ0123456 测试作品",
                positionMs = 45678L, note = "重听这句", createdAtMs = 1735001000000L,
                lineIndex = 12, lineText = "こんばんは、お元気ですか？",
                scriptFingerprint = "120|abcdef0123456789", prevLineText = "前一句", nextLineText = "次の句",
                tag = "耳语",
            ),
            Bookmark(
                id = "bm-002", trackPath = track2, trackName = "02 第二话.wav",
                projectPath = "D:\\曲库\\RJ0123456 测试作品", projectName = "RJ0123456 测试作品",
                positionMs = 91000L, note = "", createdAtMs = 1735002000000L, lineIndex = -1,
            ),
        )
        val calibration = ScriptCalibration(
            offsetMs = -150L, lineCount = 120,
            lines = mapOf(3 to LineShift(-50L, 20L), 9 to LineShift(0L, 75L)),
        )
        val history = listOf(
            HistoryRecord(track1, "01 第一话.mp3", "D:\\曲库\\RJ0123456 测试作品", "RJ0123456 测试作品", 45678L, 180000L, 1735001100000L, 3, 0L),
            HistoryRecord(track2, "02 第二话.wav", "D:\\曲库\\RJ0123456 测试作品", "RJ0123456 测试作品", 180000L, 180000L, 1735001200000L, 1, 1735001200500L),
        )
        val root = buildString {
            append("{\n")
            append("  \"readingPositions\": ").append(json.encodeToString(MapSerializer(String.serializer(), ReadingPosition.serializer()), positions)).append(",\n")
            append("  \"bookmarks\": ").append(json.encodeToString(ListSerializer(Bookmark.serializer()), bookmarks)).append(",\n")
            append("  \"calibration\": ").append(json.encodeToString(ScriptCalibration.serializer(), calibration)).append(",\n")
            append("  \"history\": ").append(json.encodeToString(ListSerializer(HistoryRecord.serializer()), history)).append("\n")
            append("}\n")
        }
        val out = File(".tmp/b63c24e-fixtures.json")
        out.parentFile.mkdirs()
        out.writeText(root, Charsets.UTF_8)
        println("WROTE " + out.absolutePath)
    }
}
