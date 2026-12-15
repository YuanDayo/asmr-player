package com.kiite.player.core

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 书签的句子快照、定位当前句、轻量标签与旧数据兼容。 */
class BookmarkSnapshotTest {

    @Test
    fun `没有时间轴时定位不到句子`() {
        assertEquals(null, BookmarkMath.lineIndexAt(emptyList(), 5_000L))
    }

    @Test
    fun `第一句之前归到第一句，句间与句首归到所在句`() {
        val starts = listOf(1_000L, 4_000L, 9_000L)
        assertEquals(0, BookmarkMath.lineIndexAt(starts, 0L))
        assertEquals(0, BookmarkMath.lineIndexAt(starts, 1_000L))
        assertEquals(1, BookmarkMath.lineIndexAt(starts, 4_000L))
        assertEquals(1, BookmarkMath.lineIndexAt(starts, 8_999L))
        assertEquals(2, BookmarkMath.lineIndexAt(starts, 100_000L))
    }

    @Test
    fun `标签只接受预设值，空串清除`() {
        val bm = Bookmark(id = "1", trackPath = "/a/01.mp3", positionMs = 1_000L)
        var list = listOf(bm)
        list = BookmarkMath.setTag(list, "1", "耳语")
        assertEquals("耳语", list.first().tag)
        list = BookmarkMath.setTag(list, "1", "随便写的")
        assertEquals("", list.first().tag)
        list = BookmarkMath.setTag(list, "1", "入睡点")
        assertEquals("入睡点", list.first().tag)
        list = BookmarkMath.setTag(list, "1", "")
        assertEquals("", list.first().tag)
    }

    @Test
    fun `同一句再次添加时保留前后句快照与标签`() {
        val first = Bookmark(
            id = "1",
            trackPath = "/a/01.mp3",
            positionMs = 10_000L,
            lineIndex = 2,
            lineText = "第三句",
            prevLineText = "第二句",
            nextLineText = "第四句",
            tag = "剧情",
            createdAtMs = 100L,
        )
        val merged = BookmarkMath.add(
            listOf(first),
            Bookmark(
                id = "2",
                trackPath = "/a/01.mp3",
                positionMs = 12_000L,
                lineIndex = 2,
                lineText = "第三句",
                createdAtMs = 200L,
            ),
        )
        assertTrue(merged.merged)
        val out = merged.bookmarks.single()
        assertEquals("第二句", out.prevLineText)
        assertEquals("第四句", out.nextLineText)
        assertEquals("剧情", out.tag)
        assertEquals(12_000L, out.positionMs)
    }

    @Test
    fun `旧版 bookmarks json 没有快照字段也能读出默认值`() {
        val legacy = """{"id":"x","trackPath":"/a/01.mp3","positionMs":1000}"""
        val bm = Json { ignoreUnknownKeys = true }.decodeFromString<Bookmark>(legacy)
        assertEquals("", bm.prevLineText)
        assertEquals("", bm.nextLineText)
        assertEquals("", bm.tag)
        assertEquals(1_000L, bm.positionMs)
    }
}
