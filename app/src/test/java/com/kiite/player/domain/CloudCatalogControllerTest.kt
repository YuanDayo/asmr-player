package com.kiite.player.domain

import com.kiite.player.core.AsmrOneWork
import com.kiite.player.core.CloudSource
import com.kiite.player.core.DlsiteWork
import com.kiite.player.data.AsmrGuestTokenProvider
import com.kiite.player.data.AsmrOneApi
import com.kiite.player.data.TestHttpServer
import com.kiite.player.data.TestResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudCatalogControllerTest {

    private val workJson = """{
      "id": 243448,
      "title": "测试作品",
      "name": "测试社团",
      "release": "2020-01-02",
      "dl_count": 100,
      "price": 0,
      "review_count": 5,
      "rate_average_2dp": 4.5,
      "duration": 100,
      "age_category_string": "general",
      "nsfw": false,
      "has_subtitle": true,
      "source_id": "RJ243448",
      "circle": {"name": "测试社团"},
      "vas": [{"name": "声优A"}],
      "tags": [{"id": 1, "name": "耳かき"}],
      "thumbnailCoverUrl": "https://img.example.com/t.jpg",
      "mainCoverUrl": "https://img.example.com/m.jpg"
    }"""

    private val treeJson = """[
      {"type":"folder","title":"MP3","children":[
        {"type":"audio","hash":"243448/101","title":"Tr1.mp3","mediaStreamUrl":"https://cdn.example.com/Tr1.mp3","mediaDownloadUrl":"https://cdn.example.com/download/Tr1.mp3","streamLowQualityUrl":"","duration":60.5,"size":1000,"workTitle":"测试作品"},
        {"type":"audio","hash":"243448/102","title":"Tr10.mp3","mediaStreamUrl":"https://cdn.example.com/Tr10.mp3","mediaDownloadUrl":"https://cdn.example.com/download/Tr10.mp3","streamLowQualityUrl":"","duration":70.0,"size":1200,"workTitle":"测试作品"},
        {"type":"audio","hash":"243448/103","title":"Tr2.mp3","mediaStreamUrl":"https://cdn.example.com/Tr2.mp3","mediaDownloadUrl":"https://cdn.example.com/download/Tr2.mp3","streamLowQualityUrl":"","duration":65.0,"size":1100,"workTitle":"测试作品"}
      ]},
      {"type":"folder","title":"WAV","children":[
        {"type":"audio","hash":"243448/201","title":"Tr1.wav","mediaStreamUrl":"https://cdn.example.com/Tr1.wav","mediaDownloadUrl":"https://cdn.example.com/download/Tr1.wav","streamLowQualityUrl":"https://fast.example.com/Tr1.m4a","duration":60.5,"size":10000,"workTitle":"测试作品"}
      ]},
      {"type":"folder","title":"特典","children":[
        {"type":"audio","hash":"243448/301","title":"omake.mp3","mediaStreamUrl":"https://cdn.example.com/omake.mp3","mediaDownloadUrl":"https://cdn.example.com/download/omake.mp3","duration":20.0,"size":300,"workTitle":"测试作品"}
      ]},
      {"type":"folder","title":"MP3","children":[
        {"type":"text","hash":"243448/401","title":"Tr1.wav.vtt","mediaDownloadUrl":"/api/media/download/243448/vtt","workTitle":"测试作品"}
      ]}
    ]"""

    @Test
    fun `asmr detail maps work tracks subtitles and bonus separation`() = runBlocking {
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/health" -> TestResponse(200, "OK")
                req.path == "/api/auth/me" -> TestResponse(200, """{"token":"guest-t"}""")
                req.path == "/api/work/243448" -> TestResponse(200, workJson)
                req.path == "/api/tracks/243448" -> TestResponse(200, treeJson)
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val controller = CloudCatalogController(api, AsmrGuestTokenProvider(api), CoroutineScope(Dispatchers.Unconfined))
            val state = controller.fetchAsmrDetail(243448)
            assertEquals(CloudSource.ASMR_ONE, state.source)
            assertNotNull(state.work)
            val work = state.work!!
            assertEquals("work:asmr:243448", work.key)
            assertEquals("测试作品", work.title)
            assertEquals("测试社团", work.circleName)
            assertEquals(listOf("声优A"), work.vas)
            assertEquals(listOf("耳かき"), work.tags)
            assertEquals("免费", work.priceText)
            assertFalse(work.isR18)
            assertTrue(work.hasSubtitle)

            // 跨 MP3/WAV 合并后自然排序：Tr1, Tr2, Tr10；特典单独放 bonus
            assertEquals(listOf("Tr1", "Tr2", "Tr10"), state.mainTracks.map { it.title })
            assertEquals("remote:asmr:243448:101", state.mainTracks[0].stableKey)
            assertEquals("https://cdn.example.com/Tr1.mp3", state.mainTracks[0].streamSourceUrl)
            assertEquals(60_500L, state.mainTracks[0].durationMs)
            assertEquals(1, state.bonusTracks.size)
            assertEquals("omake", state.bonusTracks.single().title)
            assertTrue(state.bonusTracks.single().isBonus)

            val sub = state.mainTracks[0].subtitleRef
            assertNotNull(sub)
            assertEquals("/api/media/download/243448/vtt", sub!!.url)
            assertEquals("MP3/Tr1.wav.vtt", sub.path)
            assertTrue(state.mainTracks[1].subtitleRef == null)
        } finally {
            srv.close()
        }
    }

    @Test
    fun `asmr work r18 mapping`() {
        val adult = AsmrOneWork(id = 1, title = "x", ageCategory = "adult", nsfw = true, sourceId = "RJ000001")
        val mapped = adult.toCloudWork()
        assertTrue(mapped.isR18)
        assertEquals("work:asmr:1", mapped.key)
        assertTrue(adult.copy(ageCategory = "general", nsfw = false).toCloudWork().isR18.not())
        assertTrue(adult.copy(ageCategory = "R18", nsfw = false).toCloudWork().isR18)
    }

    @Test
    fun `dlsite basic detail maps metadata without tracks`() = runBlocking {
        val api = AsmrOneApi(bases = listOf("http://127.0.0.1:1"))
        val controller = CloudCatalogController(
            api = api,
            guestTokens = AsmrGuestTokenProvider(api),
            scope = CoroutineScope(Dispatchers.Unconfined),
            dlsiteFetcher = { code ->
                DlsiteWork(
                    code = code,
                    title = "DL 作品",
                    circle = "社团",
                    tags = listOf("ASMR"),
                    voiceActors = listOf("CV"),
                    releaseDate = "2026-01-01",
                    r18 = true,
                    owned = true,
                )
            },
        )
        val state = controller.fetchDlsiteDetail("rj01688387")
        assertEquals(CloudSource.DLSITE, state.source)
        assertEquals("work:dlsite:RJ01688387", state.work!!.key)
        assertEquals("DL 作品", state.work!!.title)
        assertTrue(state.work!!.isR18)
        assertTrue(state.mainTracks.isEmpty())
    }
}
