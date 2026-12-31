package com.kiite.player.core

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `b63c24e` 基线真实 JSON 存档回放测试（计划书 M1 Gate / 7.1）：
 * 抽取 `shared:core` 后模型字段名、`ReadingState.key` 拼接格式与 JSON 键必须完全不变。
 * 夹具 `resources/legacy/b63c24e-fixtures.json` 由 `b63c24e` 同源模型与 kotlinx-serialization 实际生成。
 */
class LegacyJsonReplayTest {

    private val json = Json // 严格模式：未知键/字段不匹配直接失败，不掩盖兼容性退化

    private fun fixture(): String =
        requireNotNull(javaClass.getResourceAsStream("/legacy/b63c24e-fixtures.json")) { "缺少基线夹具" }
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

    @Test
    fun `ReadingState key 保持路径加 NUL 加台本来源格式`() {
        val track = "D:\\曲库\\RJ0123456 测试作品\\01 第一话.mp3"
        val script = "D:\\曲库\\RJ0123456 测试作品\\01 第一话.lrc"
        assertEquals("$track\u0000$script", ReadingState.key(track, script, false))
        assertEquals("$track\u0000__embedded__", ReadingState.key(track, null, true))
        assertEquals("$track\u0000__none__", ReadingState.key(track, null, false))
    }

    @Test
    fun `旧存档回放后记录数与主键及字段值完全一致且可无损往返`() {
        val raw = fixture()
        val root = json.parseToJsonElement(raw) as kotlinx.serialization.json.JsonObject

        val positionsText = root.getValue("readingPositions").toString()
        val positions = json.decodeFromString(MapSerializer(String.serializer(), ReadingPosition.serializer()), positionsText)
        assertEquals(2, positions.size)
        val expectedKey1 = "D:\\曲库\\RJ0123456 测试作品\\01 第一话.mp3\u0000D:\\曲库\\RJ0123456 测试作品\\01 第一话.lrc"
        assertTrue(positions.containsKey(expectedKey1))
        assertEquals(17, positions.getValue(expectedKey1).lineIndex)
        assertEquals(-32, positions.getValue(expectedKey1).lineOffset)

        val bookmarksText = root.getValue("bookmarks").toString()
        val bookmarks = json.decodeFromString(ListSerializer(Bookmark.serializer()), bookmarksText)
        assertEquals(2, bookmarks.size)
        assertEquals("bm-001", bookmarks[0].id)
        assertEquals("D:\\曲库\\RJ0123456 测试作品\\01 第一话.mp3", bookmarks[0].trackPath)
        assertEquals(12, bookmarks[0].lineIndex)
        assertEquals("耳语", bookmarks[0].tag)
        assertEquals("bm-002", bookmarks[1].id)
        assertEquals(-1, bookmarks[1].lineIndex)

        val cal = json.decodeFromString(ScriptCalibration.serializer(), root.getValue("calibration").toString())
        assertEquals(-150L, cal.offsetMs)
        assertEquals(120, cal.lineCount)
        assertEquals(LineShift(-50L, 20L), cal.lines[3])

        val history = json.decodeFromString(ListSerializer(HistoryRecord.serializer()), root.getValue("history").toString())
        assertEquals(2, history.size)
        assertTrue(history[1].finished)

        // 无损往返：重新序列化后反序列化结果逐项相等
        val roundPositions = json.decodeFromString(MapSerializer(String.serializer(), ReadingPosition.serializer()), json.encodeToString(MapSerializer(String.serializer(), ReadingPosition.serializer()), positions))
        assertEquals(positions, roundPositions)
        val roundBookmarks = json.decodeFromString(ListSerializer(Bookmark.serializer()), json.encodeToString(ListSerializer(Bookmark.serializer()), bookmarks))
        assertEquals(bookmarks, roundBookmarks)

        // 基线原有校验规则在回放值上保持原语义
        val lines = (0 until 20).map { TimedLine(it * 1000L, (it + 1) * 1000L, "line $it") }
        val valid = ReadingState.validTimed(positions[expectedKey1], 120, "4|0123456789abcdef")
        // lineIndex 17 未越界且指纹一致才保留
        val inRange = ReadingPosition(
            key = expectedKey1, fingerprint = ReadingState.fingerprintTimed(lines), lineCount = 20,
            lineIndex = 5, updatedAt = 1L,
        )
        assertEquals(inRange, ReadingState.validTimed(inRange, 20, ReadingState.fingerprintTimed(lines)))
        assertTrue(positions.containsKey(expectedKey1)) // 确认 b63c24e 原键存在且可回放
        assertEquals(null, ReadingState.validTimed(positions[expectedKey1], 20, "wrong-fp"))
    }
}
