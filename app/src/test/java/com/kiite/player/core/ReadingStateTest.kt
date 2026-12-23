package com.kiite.player.core

import com.kiite.player.data.ReadingPositionStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** B4：阅读位置纯逻辑与持久化。 */
class ReadingStateTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun lines(vararg texts: String): List<TimedLine> =
        texts.mapIndexed { i, t -> TimedLine(i * 1000L, (i + 1) * 1000L, t) }

    @Test
    fun `不同台本或曲目生成不同键`() {
        val a = ReadingState.key("/a/01.mp3", "/a/01.lrc", false)
        val b = ReadingState.key("/a/01.mp3", "/a/01 中文.lrc", false)
        val c = ReadingState.key("/a/02.mp3", "/a/01.lrc", false)
        val d = ReadingState.key("/a/01.mp3", null, true)
        val e = ReadingState.key("/a/01.mp3", null, false)
        assertEquals(5, setOf(a, b, c, d, e).size)
        assertTrue(d.endsWith(ReadingState.EMBEDDED))
        assertTrue(e.endsWith(ReadingState.NONE))
    }

    @Test
    fun `时间轴台本位置在内容不变时恢复并夹住负偏移`() {
        val ls = lines("一", "二", "三")
        val fp = ReadingState.fingerprintTimed(ls)
        val saved = ReadingPosition(
            key = "k", fingerprint = fp, lineCount = 3, lineIndex = 2, lineOffset = -10, manual = true,
        )
        val restored = ReadingState.validTimed(saved, 3, fp)
        assertNotNull(restored)
        assertEquals(2, restored!!.lineIndex)
        assertEquals(0, restored.lineOffset)
        assertTrue(restored.manual)
    }

    @Test
    fun `台本内容变了旧位置作废`() {
        val fp = ReadingState.fingerprintTimed(lines("一", "二"))
        val changed = ReadingState.fingerprintTimed(lines("一", "二改"))
        val saved = ReadingPosition(key = "k", fingerprint = fp, lineCount = 2, lineIndex = 1)
        assertNull(ReadingState.validTimed(saved, 2, changed))
        assertNotEquals(fp, changed)
    }

    @Test
    fun `行数变少后越界位置作废`() {
        val ls = lines("一", "二", "三")
        val fp = ReadingState.fingerprintTimed(ls)
        val saved = ReadingPosition(key = "k", fingerprint = fp, lineCount = 3, lineIndex = 2)
        assertNull(ReadingState.validTimed(saved, 2, fp))
        // 同一指纹但传入行数为 0 也不恢复
        assertNull(ReadingState.validTimed(saved, 0, fp))
    }

    @Test
    fun `纯文本阅读比例恢复并夹到 0 到 1`() {
        val fp = ReadingState.fingerprintPlain("正文")
        assertEquals(
            0.35f,
            ReadingState.validPlain(
                ReadingPosition(key = "k", fingerprint = fp, ratio = 0.35f),
                fp,
            )!!.ratio,
            0.0001f,
        )
        assertEquals(
            1f,
            ReadingState.validPlain(
                ReadingPosition(key = "k", fingerprint = fp, ratio = 3f),
                fp,
            )!!.ratio,
            0.0001f,
        )
        assertNull(
            ReadingState.validPlain(
                ReadingPosition(key = "k", fingerprint = fp, ratio = 0.5f),
                ReadingState.fingerprintPlain("改过的正文"),
            ),
        )
    }

    @Test
    fun `行内容或行数变化都会改变指纹`() {
        assertNotEquals(
            ReadingState.fingerprintTimed(lines("a", "b")),
            ReadingState.fingerprintTimed(lines("a", "b ") + TimedLine(10, 20, "")),
        )
    }

    @Test
    fun `超过条数上限时丢弃最旧的`() {
        var map = emptyMap<String, ReadingPosition>()
        for (i in 1..5) {
            map = ReadingState.put(
                map,
                ReadingPosition(key = "k$i", updatedAt = i * 10L),
                maxEntries = 3,
            )
        }
        assertEquals(setOf("k3", "k4", "k5"), map.keys)
        // 更新旧键后它变成最新，淘汰另一个
        map = ReadingState.put(map, ReadingPosition(key = "k3", updatedAt = 100L), maxEntries = 3)
        assertEquals(setOf("k3", "k4", "k5"), map.keys)
        map = ReadingState.put(map, ReadingPosition(key = "k6", updatedAt = 60L), maxEntries = 3)
        assertEquals(setOf("k3", "k5", "k6"), map.keys)
    }

    @Test
    fun `存储写入后读回一致且损坏文件回退空表`() {
        val file = File(tmp.root, "reading_positions.json")
        val store = ReadingPositionStore(file)
        assertTrue(store.load().isEmpty())

        val pos = ReadingPosition(
            key = "t\u0000s",
            fingerprint = "abc",
            lineCount = 10,
            lineIndex = 4,
            lineOffset = 20,
            manual = true,
            updatedAt = 1234L,
        )
        store.save(mapOf(pos.key to pos))
        assertTrue(file.isFile)
        val loaded = store.load()
        assertEquals(pos, loaded[pos.key])

        file.writeText("{broken json")
        assertTrue(store.load().isEmpty())

        store.save(emptyMap())
        assertTrue(!file.exists())
    }
}
