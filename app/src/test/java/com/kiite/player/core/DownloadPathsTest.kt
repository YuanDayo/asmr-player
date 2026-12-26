package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A3：下载 / 解压落盘路径纯函数。 */
class DownloadPathsTest {

    @Test
    fun `DLsite 默认落在曲库根目录下的 DLsite 子目录`() {
        assertEquals("/storage/lib/DLsite", DownloadPaths.dlsiteTarget(null, "/storage/lib"))
        assertEquals("/storage/lib/DLsite", DownloadPaths.dlsiteTarget("", "/storage/lib"))
        assertEquals("/storage/lib/DLsite", DownloadPaths.dlsiteTarget("   ", "/storage/lib/"))
    }

    @Test
    fun `DLsite 自定义下载目录优先于曲库根目录`() {
        assertEquals(
            "/storage/dl/DLsite",
            DownloadPaths.dlsiteTarget("/storage/dl", "/storage/lib"),
        )
        assertEquals(
            "/storage/dl/DLsite",
            DownloadPaths.dlsiteTarget("/storage/dl/", "/storage/lib"),
        )
    }

    @Test
    fun `已经指向 DLsite 目录时不再重复追加`() {
        assertEquals(
            "/storage/dl/DLsite",
            DownloadPaths.dlsiteTarget("/storage/dl/DLsite", "/storage/lib"),
        )
        assertEquals(
            "/storage/dl/dlsite",
            DownloadPaths.dlsiteTarget("/storage/dl/dlsite/", "/storage/lib"),
        )
    }

    @Test
    fun `没有任何根目录时返回空`() {
        assertNull(DownloadPaths.dlsiteTarget(null, null))
        assertNull(DownloadPaths.dlsiteTarget("", "  "))
        assertNull(DownloadPaths.asmrOneTarget(null, "RJ001 标题"))
        assertNull(DownloadPaths.asmrOneTarget("  ", "RJ001 标题"))
        assertNull(DownloadPaths.asmrOneTarget("/storage/lib", "   "))
    }

    @Test
    fun `asmr one 与解压目标固定随曲库根目录`() {
        assertEquals(
            "/storage/lib/RJ001 标题",
            DownloadPaths.asmrOneTarget("/storage/lib/", "RJ001 标题"),
        )
        assertEquals(
            "/storage/lib/RJ001 标题",
            DownloadPaths.extractTarget("/storage/lib", "RJ001 标题"),
        )
        assertEquals(
            "/storage/lib/RJ001 标题",
            DownloadPaths.extractTarget("/storage/lib/", "/RJ001 标题/"),
        )
    }

    @Test
    fun `判断自定义下载目录是否位于曲库外`() {
        assertFalse(DownloadPaths.isOutsideLibrary(null, "/storage/lib"))
        assertFalse(DownloadPaths.isOutsideLibrary("/storage/lib", "/storage/lib"))
        assertFalse(DownloadPaths.isOutsideLibrary("/storage/lib/DLsite", "/storage/lib"))
        assertTrue(DownloadPaths.isOutsideLibrary("/storage/other", "/storage/lib"))
        assertTrue(DownloadPaths.isOutsideLibrary("/storage/lib2", "/storage/lib"))
        assertTrue(DownloadPaths.isOutsideLibrary("/storage/other", null))
    }
}
