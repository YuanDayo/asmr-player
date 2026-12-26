package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DlsiteWishlistParseTest {

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/stage0/dlsite/$name")
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: error("missing fixture $name")

    @Test
    fun `parses real wishlist dom fixture`() {
        val html = fixture("wishlist_worklist.html")
        val items = DlsiteWishlistParse.parse(html)
        assertEquals(1, items.size)
        val item = items.single()
        assertEquals("RJ01688387", item.work.sourceId)
        assertEquals("work:dlsite:RJ01688387", item.work.key)
        assertEquals(CloudSource.DLSITE, item.work.source)
        assertTrue(item.work.title.contains("実録オナニー"))
        assertEquals("ひよっこみるくせーき", item.work.circleName)
        assertEquals("2.02", item.work.priceText)
        assertEquals("4.54 RMB", item.originalPriceText)
        assertTrue(item.discount)
        assertTrue(item.work.coverUrl!!.startsWith("https://img.dlsite.jp/"))
        assertEquals(5.0, item.work.rateAverage!!, 0.001)
        assertEquals(21, item.work.reviewCount)
        assertNull(item.folder)
        assertFalse(item.work.isR18)
    }

    @Test
    fun `missing container throws instead of returning empty`() {
        try {
            DlsiteWishlistParse.parse("<html><body>改版后的页面</body></html>")
            throw AssertionError("expected parse exception")
        } catch (_: DlsiteWishlistParseException) {
        }
    }

    @Test
    fun `explicit empty wishlist returns empty list`() {
        val html = """<div id="wishlist_work" class="_wishlist_work_list"><p>收藏夹内没有作品</p></div>"""
        assertTrue(DlsiteWishlistParse.parse(html).isEmpty())
    }

    @Test
    fun `folder name extracted when present`() {
        val html = fixture("wishlist_worklist.html").replace(
            Regex("""(<dd[^>]*class="folder_name_wrap"[^>]*>)[\s\S]*?(</dd>)"""),
        ) { m -> m.groupValues[1] + "文件夹A" + m.groupValues[2] }
        assertEquals("文件夹A", DlsiteWishlistParse.parse(html).single().folder)
    }

    @Test
    fun `backup whitelist contains cloud local favorites`() {
        assertTrue(com.kiite.player.data.AppDataAssets.allowed("cloud-local-favorites.json"))
        assertTrue(com.kiite.player.data.AppDataAssets.FILES.any { it.name == "cloud-local-favorites.json" })
        assertFalse(com.kiite.player.data.AppDataAssets.allowed("asmr-account-credentials.enc"))
        assertFalse(com.kiite.player.data.AppDataAssets.allowed("cloud-favorites-cache.json"))
    }
}
