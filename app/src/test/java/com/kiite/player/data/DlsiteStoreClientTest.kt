package com.kiite.player.data

import com.kiite.player.core.CloudSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DlsiteStoreClientTest {

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("fixtures/stage0/dlsite/$name")
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: error("missing fixture $name")

    @Test
    fun `extract codes dedupes and limits`() {
        val html = "RJ123456 RJ123456 RJ654321 RJ01018238"
        assertEquals(listOf("RJ123456", "RJ654321"), DlsiteStoreClient.extractCodes(html, 2))
        assertEquals(listOf("RJ123456", "RJ654321", "RJ01018238"), DlsiteStoreClient.extractCodes(html, 10))
    }

    @Test
    fun `parse info ajax maps store fields and dlsiteplay flag`() {
        val root = Json.parseToJsonElement(fixture("product_info_ajax.json")).jsonObject
        val firstKey = root.keys.first()
        val obj = root[firstKey] as JsonObject
        val work = DlsiteStoreClient.parseInfo(firstKey, obj)
        assertEquals(CloudSource.DLSITE, work.source)
        assertEquals(firstKey, work.sourceId)
        assertEquals(obj["work_name"]?.toString()?.trim('"'), work.title)
        assertNotNull(work.coverUrl)
        assertTrue(work.coverUrl!!.startsWith("https://img.dlsite.jp/"))
        assertEquals(false, work.dlsitePlaySupported)
        assertTrue(work.priceText != null)
        assertTrue(work.dlCount != null)
        assertTrue(work.rateAverage != null)
        // 其他条目里含 dlsiteplay_work=true 的情况
        val all = root.values.filterIsInstance<JsonObject>().map { DlsiteStoreClient.parseInfo("RJ000001", it) }
        assertTrue(all.isNotEmpty())
    }

    @Test
    fun `parse info handles adult age and discount`() {
        val obj = Json.parseToJsonElement(
            """{"work_name":"测试音声","work_image":"//img.dlsite.jp/x.jpg","age_category":3,"price":990,"official_price":1980,"discount_rate":50,"rate_average_2dp":4.5,"dl_count":123,"dlsiteplay_work":true,"price_str":"990"}""",
        ).jsonObject
        val work = DlsiteStoreClient.parseInfo("RJ123456", obj)
        assertTrue(work.isR18)
        assertEquals("990", work.priceText)
        assertEquals(50, work.discountRate)
        assertEquals(true, work.dlsitePlaySupported)
        assertEquals("https://img.dlsite.jp/x.jpg", work.coverUrl)
        assertEquals("RJ123456", work.sourceId)
    }
}
