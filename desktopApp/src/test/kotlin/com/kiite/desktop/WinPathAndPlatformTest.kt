package com.kiite.desktop

import com.kiite.desktop.platform.AppLogger
import com.kiite.desktop.platform.LogSanitizer
import com.kiite.desktop.platform.WinPath
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import org.junit.Assert.*
import org.junit.Test

class WinPathAndPlatformTest {

    @Test
    fun normalize_and_relative_and_casefold() {
        assertEquals("C:\\Music\\Test", WinPath.normalizeWin32("\\\\?\\c:\\Music\\Test"))
        assertEquals("C:\\music\\test", WinPath.normalizeWin32("c:/music/./test"))
        assertEquals("a/b/c.mp3", WinPath.relativeTo("C:\\Root", "c:\\root\\a\\b\\c.mp3"))
        assertNull(WinPath.relativeTo("C:\\Root", "D:\\Other\\c.mp3"))
        assertNull(WinPath.relativeTo("C:\\Root", "C:\\RootSibling\\a.mp3"))
        assertEquals("C:\\Root\\a\\b.txt", WinPath.resolveWin("C:\\Root", "a/b.txt"))
        assertEquals("c:\\root\\a", WinPath.caseFoldKey("C:\\Root\\A"))
    }

    @Test
    fun validateRelPath_rejects_traversal_ads_reserved_and_trailing_dots() {
        assertEquals("a/b.txt", WinPath.validateRelPath("a/b.txt"))
        val bad = listOf(
            "", " ", "../x.mp3", "a/../../x", "a/./b", "/abs/x.mp3", "\\\\server\\share\\a.mp3", "C:/x.mp3",
            "c:evil.mp3", "a/b.txt:secret", "dir./file.mp3", "file.mp3.", "CON.txt", "LPT1.mp3", "a/NUL", "a\u0000b",
        )
        for (s in bad) {
            assertThrows("应拒绝非法相对路径: <$s>", IllegalArgumentException::class.java) {
                WinPath.validateRelPath(s)
            }
        }
    }

    @Test
    fun longPath_native_boundary_only_over_240_and_roundtrip() {
        val short = "C:\\Root\\" + "a".repeat(50)
        assertEquals(short, WinPath.forNativeApiBoundary(short))
        val long = "C:\\LongDir\\" + "深".repeat(260)
        val boundary = WinPath.forNativeApiBoundary(long)
        assertTrue(boundary.startsWith("\\\\?\\"))
        assertEquals(long, WinPath.fromNativeApiBoundary(boundary))
        val uncLong = "\\\\nas\\share\\" + "b".repeat(260)
        assertTrue(WinPath.forNativeApiBoundary(uncLong).startsWith("\\\\?\\UNC\\"))
        assertEquals(uncLong, WinPath.fromNativeApiBoundary(WinPath.forNativeApiBoundary(uncLong)))
    }

    @Test
    fun real_paths_long_over_260_work_with_native_api_boundary() {
        val tmp = Files.createTempDirectory("kiite-long-").toFile()
        try {
            val deep = File(tmp, "作品RJ012345/" + "超长目录片段".repeat(20))
            deep.mkdirs()
            val f = File(deep, "音轨01.wav")
            TestEnv.writeWav(f, 1.0)
            assertTrue(f.length() > 0L)
            // Java NIO 在 JDK17 默认开启长路径支持，确认 normalize 与 isSafelyInsideRoot 正常
            val rootNorm = WinPath.normalizeWin32(tmp.absolutePath)
            assertTrue(WinPath.isSafelyInsideRoot(rootNorm, WinPath.normalizeWin32(f.absolutePath)))
            assertFalse(WinPath.isSafelyInsideRoot(rootNorm, WinPath.normalizeWin32(tmp.parentFile!!.absolutePath)))
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun log_sanitizer_redacts_paths_and_secrets() {
        val raw = "打开 D:\\曲库\\RJ0123456\\track01.mp3 失败；\\\\nas\\share\\x.flac token=abcdef123456 cookie=session123 Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.abcdef"
        val clean = LogSanitizer.redact(raw)
        assertFalse("不应泄漏完整盘符路径：$clean", clean.contains("D:\\曲库"))
        assertFalse("不应泄漏 UNC：$clean", clean.contains("\\\\nas\\share"))
        assertFalse("不应泄漏 token：$clean", clean.contains("abcdef123456"))
        assertTrue(clean.contains("track01.mp3"))

        val logDir = Files.createTempDirectory("kiite-logs").toFile()
        try {
            val logger = AppLogger(logDir)
            logger.info("Test", "测试路径 D:\\secret\\track.mp3")
            val text = logger.readSanitizedLogs()
            assertTrue(text.isNotEmpty())
            assertFalse(text.contains("D:\\secret"))
        } finally {
            logDir.deleteRecursively()
        }
    }
}
