package com.kiite.player.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** E1：临时文件 + 原子替换写盘、失败不动原文件、坏文件隔离留证。 */
class AtomicFilesTest {

    @Test
    fun `写入成功后内容完整且不残留临时文件`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "kiite-atomic-" + System.nanoTime())
        dir.mkdirs()
        try {
            val file = File(dir, "data.json")
            assertTrue(AtomicFiles.writeText(file, "{\"a\":1}"))
            assertEquals("{\"a\":1}", file.readText())
            val leftovers = dir.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }
            assertTrue("不应残留临时文件：$leftovers", leftovers.isEmpty())

            // 覆盖写：新内容完整替换旧内容
            assertTrue(AtomicFiles.writeText(file, "{\"a\":2,\"b\":3}"))
            assertEquals("{\"a\":2,\"b\":3}", file.readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `解码失败的坏文件被隔离而不是被静默覆盖`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "kiite-atomic-bad-" + System.nanoTime())
        dir.mkdirs()
        try {
            val file = File(dir, "bookmarks.json")
            file.writeText("{broken")
            val got = AtomicFiles.readOrQuarantine(file) { throw IllegalArgumentException("坏 JSON") }
            assertNull(got)
            assertFalse("原坏文件应已被移走", file.exists())
            val corrupt = dir.listFiles().orEmpty().firstOrNull { it.name.startsWith("bookmarks.json.corrupt") }
            assertTrue("应保留坏文件副本", corrupt != null && corrupt.readText() == "{broken")

            // 后续正常保存不会覆盖坏文件副本
            assertTrue(AtomicFiles.writeText(file, "[]"))
            assertEquals("[]", file.readText())
            assertTrue(corrupt!!.isFile)
            assertEquals("{broken", corrupt.readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `文件不存在时返回 null 且不创建文件`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "kiite-atomic-missing-" + System.nanoTime())
        dir.mkdirs()
        try {
            val file = File(dir, "none.json")
            assertNull(AtomicFiles.readOrQuarantine(file) { it })
            assertFalse(file.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `目标父路径不可创建时写入失败且不抛异常`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "kiite-atomic-fail-" + System.nanoTime())
        dir.mkdirs()
        try {
            val blocker = File(dir, "not-a-dir").apply { writeText("x") }
            val target = File(blocker, "child.json")
            assertFalse(AtomicFiles.writeText(target, "{}"))
            assertEquals("x", blocker.readText())
        } finally {
            dir.deleteRecursively()
        }
    }
}
