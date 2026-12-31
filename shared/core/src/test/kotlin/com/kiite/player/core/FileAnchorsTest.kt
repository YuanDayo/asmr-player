package com.kiite.player.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileAnchorsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `内容不变时改名目录变化不影响指纹`() {
        val root = tmp.newFolder("root")
        val a = File(root, "a.txt").apply { writeText("same content") }
        val b = File(root, "sub").apply { mkdirs() }.resolve("b.txt").apply { writeText("same content") }
        val fa = FileAnchors.fingerprint(a)!!
        val fb = FileAnchors.fingerprint(b)!!
        assertEquals(fa, fb)
        assertEquals(64, fa.length)
    }

    @Test
    fun `同大小但内容不同指纹不同`() {
        val root = tmp.newFolder("root")
        val a = File(root, "a.txt").apply { writeText("abcdef") }
        val b = File(root, "b.txt").apply { writeText("abcdeg") }
        assertEquals(a.length(), b.length())
        assertNotEquals(FileAnchors.fingerprint(a), FileAnchors.fingerprint(b))
    }

    @Test
    fun `大文件只采样头尾且能识别首尾与大小变化`() {
        val root = tmp.newFolder("root")
        val big = ByteArray(300_000) { (it % 251).toByte() }
        val f = File(root, "big.bin").apply { writeBytes(big) }
        val fa = FileAnchors.fingerprint(f)!!
        // 改中间（采样外）指纹不变：这是有意的采样代价
        val middle = big.copyOf().also { it[150_000] = (it[150_000] + 1).toByte() }
        val fMiddle = File(root, "mid.bin").apply { writeBytes(middle) }
        assertEquals(fa, FileAnchors.fingerprint(fMiddle))
        // 改尾部（采样内）指纹变化
        val tail = big.copyOf().also { it[it.size - 10] = (it[it.size - 10] + 1).toByte() }
        val fTail = File(root, "tail.bin").apply { writeBytes(tail) }
        assertNotEquals(fa, FileAnchors.fingerprint(fTail))
        // 改头部（采样内）指纹变化
        val head = big.copyOf().also { it[10] = (it[10] + 1).toByte() }
        val fHead = File(root, "head.bin").apply { writeBytes(head) }
        assertNotEquals(fa, FileAnchors.fingerprint(fHead))
    }

    @Test
    fun `相对路径只在根目录内有效`() {
        val root = tmp.newFolder("root")
        val inside = File(root, "workA/台本/01.txt").apply {
            parentFile.mkdirs()
            writeText("x")
        }
        val outside = File(tmp.root, "imported/01.txt").apply {
            parentFile.mkdirs()
            writeText("x")
        }
        assertEquals("workA" + File.separator + "台本" + File.separator + "01.txt", FileAnchors.relPath(root.path, inside.path))
        assertEquals("", FileAnchors.relPath(root.path, outside.path))
        assertEquals("", FileAnchors.relPath("", inside.path))
    }

    @Test
    fun `capture 缺失文件返回 null 并能记录大小与指纹`() {
        val root = tmp.newFolder("root")
        assertNull(FileAnchors.capture(File(root, "nope.txt").path, root.path))
        val f = File(root, "a.txt").apply { writeText("anchor-me") }
        val a = FileAnchors.capture(f.path, root.path)!!
        assertEquals(root.path, a.rootPath)
        assertEquals("a.txt", a.relPath)
        assertEquals("a.txt", a.name)
        assertEquals(f.length(), a.sizeBytes)
        assertEquals(FileAnchors.fingerprint(f), a.fingerprint)
        assertEquals(f.lastModified(), a.modifiedMs)
    }

    @Test
    fun `matches 校验大小 指纹 缺失 空指纹`() {
        val root = tmp.newFolder("root")
        val f = File(root, "a.txt").apply { writeText("hello") }
        val anchor = FileAnchors.capture(f.path, root.path)!!
        assertTrue(FileAnchors.matches(f.path, anchor))
        assertFalse(FileAnchors.matches(File(root, "missing.txt").path, anchor))
        val other = File(root, "b.txt").apply { writeText("world") }
        assertFalse(FileAnchors.matches(other.path, anchor))
        val longer = File(root, "c.txt").apply { writeText("hello!") }
        assertFalse(FileAnchors.matches(longer.path, anchor))
        assertFalse(FileAnchors.matches(f.path, anchor.copy(fingerprint = "")))
    }
}
