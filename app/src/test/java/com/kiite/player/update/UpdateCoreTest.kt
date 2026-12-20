package com.kiite.player.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCoreTest {

    // —— SHA-256 规范化 ——

    @Test fun normalizePlainHex() {
        val h = "A".repeat(64)
        assertEquals("a".repeat(64), UpdateCore.normalizeSha256(h))
    }

    @Test fun normalizeStripsPrefixAndWhitespace() {
        val h = "0123456789ABCDEF".repeat(4)
        assertEquals(h.lowercase(), UpdateCore.normalizeSha256("  sha256:" + h + "  "))
    }

    @Test fun normalizeRejectsWrongLength() {
        assertNull(UpdateCore.normalizeSha256("a".repeat(63)))
        assertNull(UpdateCore.normalizeSha256("a".repeat(65)))
        assertNull(UpdateCore.normalizeSha256(""))
        assertNull(UpdateCore.normalizeSha256(null))
    }

    @Test fun normalizeRejectsNonHex() {
        assertNull(UpdateCore.normalizeSha256("g".repeat(64)))
        assertNull(UpdateCore.normalizeSha256("a".repeat(63) + "-"))
        assertNull(UpdateCore.normalizeSha256("a".repeat(63) + " "))
    }

    @Test fun digestKnownVectors() {
        // NIST 向量：SHA-256("abc")
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            UpdateCore.sha256Hex("abc".toByteArray(Charsets.UTF_8)),
        )
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            UpdateCore.sha256Hex(ByteArray(0)),
        )
    }

    @Test fun digestOfFileMatchesBytes() {
        val f = File.createTempFile("kiite-sha", ".bin")
        try {
            val data = ByteArray(200_000) { (it * 31 + 7).toByte() }
            f.writeBytes(data)
            assertEquals(UpdateCore.sha256Hex(data), UpdateCore.sha256Hex(f))
        } finally {
            f.delete()
        }
    }

    @Test fun verifyAcceptsCaseAndPrefixDifferences() {
        val a = "ab".repeat(32)
        assertTrue(UpdateCore.verify(a, a.uppercase()))
        assertTrue(UpdateCore.verify(a, "sha256:" + a))
        assertTrue(UpdateCore.verify(a.uppercase(), a))
    }

    @Test fun verifyRejectsMismatchAndMissing() {
        val a = "ab".repeat(32)
        val b = "ab".repeat(31) + "ac"
        assertFalse(UpdateCore.verify(a, b))
        assertFalse(UpdateCore.verify(a, null))
        assertFalse(UpdateCore.verify(null, a))
        assertFalse(UpdateCore.verify(a, "not-a-sha"))
        assertFalse(UpdateCore.verify("short", "short"))
    }

    // —— URL 与文件命名 ——

    @Test fun onlyHttpsUrlsAccepted() {
        assertTrue(UpdateCore.isHttpsUrl("https://github.com/x/y.apk"))
        assertFalse(UpdateCore.isHttpsUrl("http://github.com/x/y.apk"))
        assertFalse(UpdateCore.isHttpsUrl("https://"))
        assertFalse(UpdateCore.isHttpsUrl("file:///sdcard/x.apk"))
        assertFalse(UpdateCore.isHttpsUrl("javascript:alert(1)"))
        assertFalse(UpdateCore.isHttpsUrl(null))
        assertFalse(UpdateCore.isHttpsUrl(" "))
    }

    @Test fun sanitizeTagKeepsNormalTags() {
        assertEquals("v2.7.0", UpdateCore.sanitizeTag("v2.7.0"))
        assertEquals("v2.7.0-beta1", UpdateCore.sanitizeTag("v2.7.0-beta1"))
    }

    @Test fun sanitizeTagBlocksPathTraversal() {
        val evil = UpdateCore.sanitizeTag("../../etc/passwd")
        assertFalse(evil.contains('/'))
        assertFalse(evil.contains(".."))
        assertTrue(evil.isNotEmpty())
        val win = UpdateCore.sanitizeTag("..\\..\\windows")
        assertFalse(win.contains('\\'))
        assertFalse(win.contains(".."))
    }

    @Test fun sanitizeTagHandlesBlank() {
        assertEquals("update", UpdateCore.sanitizeTag(""))
        assertEquals("update", UpdateCore.sanitizeTag("..."))
        assertEquals("update", UpdateCore.sanitizeTag("   "))
    }

    @Test fun fileNamesCarryTagAndExtensions() {
        assertEquals("kiite-player-v2.7.0-beta1.apk", UpdateCore.apkFileName("v2.7.0-beta1"))
        assertEquals("kiite-player-v2.7.0-beta1.apk.part", UpdateCore.partFileName("v2.7.0-beta1"))
    }

    // —— 断点续传判定 ——

    @Test fun appendOnlyWhenPartialAnd206() {
        assertTrue(UpdateCore.shouldAppend(1024, 206))
        assertFalse(UpdateCore.shouldAppend(0, 206))
        assertFalse(UpdateCore.shouldAppend(1024, 200))
        assertFalse(UpdateCore.shouldAppend(0, 200))
        assertFalse(UpdateCore.shouldAppend(1024, 416))
    }

    // —— 进度 / 空间 / 文案 ——

    @Test fun progressFractionClamps() {
        assertEquals(0f, UpdateCore.progressFraction(0, 100), 0.0001f)
        assertEquals(0.5f, UpdateCore.progressFraction(50, 100), 0.0001f)
        assertEquals(1f, UpdateCore.progressFraction(120, 100), 0.0001f)
        assertEquals(0f, UpdateCore.progressFraction(50, 0), 0.0001f)
        assertEquals(0f, UpdateCore.progressFraction(50, -1), 0.0001f)
    }

    @Test fun spaceCheckReservesMargin() {
        val need = 100L * 1024L * 1024L
        assertTrue(UpdateCore.hasEnoughSpace(need + UpdateCore.RESERVE_BYTES + 1, need))
        assertFalse(UpdateCore.hasEnoughSpace(need + UpdateCore.RESERVE_BYTES - 1, need))
        assertFalse(UpdateCore.hasEnoughSpace(0, 0))
        assertFalse(UpdateCore.hasEnoughSpace(1L shl 60, -1))
        // 溢出边界：极大 need 不能被算成「够」
        assertFalse(UpdateCore.hasEnoughSpace(1L shl 60, Long.MAX_VALUE))
    }

    @Test fun speedAndEtaText() {
        assertEquals("", UpdateCore.speedText(0))
        assertEquals("", UpdateCore.speedText(-5))
        assertTrue(UpdateCore.speedText(1024L * 1024L).endsWith("/s"))

        assertNull(UpdateCore.etaText(1000, 0))
        assertNull(UpdateCore.etaText(0, 100))
        assertEquals("0:01", UpdateCore.etaText(1, 10))
        assertEquals("1:05", UpdateCore.etaText(65, 1))
        assertEquals("1:00:00", UpdateCore.etaText(3600, 1))
        // 99 小时封顶
        assertEquals("99:00:00", UpdateCore.etaText(1_000_000_000, 1))
    }
}
