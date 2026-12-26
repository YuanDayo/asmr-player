package com.kiite.player.domain

import com.kiite.player.core.AsmrOneWork
import com.kiite.player.core.CloudSource
import com.kiite.player.core.DlsiteWork
import com.kiite.player.data.AsmrGuestTokenProvider
import com.kiite.player.data.AsmrOneApi
import com.kiite.player.data.DlsitePlayClient
import com.kiite.player.data.HttpRequest
import com.kiite.player.data.HttpResponse
import com.kiite.player.data.HttpTransport
import com.kiite.player.data.TestHttpServer
import com.kiite.player.data.TestResponse
import java.util.Collections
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
                    synopsis = "这是一段作品简介。",
                )
            },
        )
        val state = controller.fetchDlsiteDetail("rj01688387")
        assertEquals(CloudSource.DLSITE, state.source)
        assertEquals("work:dlsite:RJ01688387", state.work!!.key)
        assertEquals("DL 作品", state.work!!.title)
        assertEquals("这是一段作品简介。", state.work!!.synopsis)
        assertTrue(state.work!!.isR18)
        assertTrue(state.mainTracks.isEmpty())
    }

    private fun scriptedTransport(requests: MutableList<HttpRequest>, handler: (HttpRequest) -> HttpResponse) =
        HttpTransport { req ->
            requests.add(req)
            handler(req)
        }

    private fun jsonResp(body: String, status: Int = 200, headers: Map<String, List<String>> = emptyMap()) =
        HttpResponse(status, headers, body.toByteArray())

    private val dlsiteZip = """{"version":"1.1","workno":"RJ01688387","revision":"rev1","hash":"h","updated_at":"","tree":[{"type":"folder","name":"RJ01688387","children":[{"type":"folder","name":"本編","children":[{"type":"file","name":"01_雨.wav","hashname":"a1.wav"},{"type":"file","name":"01_雨.wav.vtt","hashname":"b1.vtt"},{"type":"file","name":"02_夜.wav","hashname":"a2.wav"}]}]}],"playfile":{"a1.wav":{"type":"audio","length":10,"audio":{"optimized":{"name":"opt1.mp3","duration":12.5,"length":10}}},"a2.wav":{"type":"audio","length":20,"audio":{"optimized":{"name":"opt2.mp3","duration":20.0,"length":20}}},"b1.vtt":{"type":"vtt","length":5,"vtt":{"optimized":{"name":"sub1.json","length":5}}}}}"""

    private fun playClient(requests: MutableList<HttpRequest>, worksBody: String, authorizeBody: String = """{"customer_id":"SFT1"}"""): DlsitePlayClient {
        return DlsitePlayClient(
            transport = scriptedTransport(requests) { req ->
                when {
                    req.url.contains("/api/authorize") -> jsonResp(authorizeBody)
                    req.url.contains("/api/v4/content/sales") -> jsonResp("""[{"workno":"RJ01688387","sales_date":"2026-01-01T00:00:00Z"}]""")
                    req.url.contains("/api/ignore") -> jsonResp("""{"works":[]}""")
                    req.url.contains("/api/v4/content/works") -> jsonResp(worksBody)
                    req.url.contains("/api/v4/download/sign/url") ->
                        jsonResp("""{"url":"https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/","params":{"Key-Pair-Id":"k","Policy":"p","Signature":"s"},"expires":"2030-01-01T00:00:00+09:00"}""")
                    req.url.contains("ziptree.json") -> jsonResp(dlsiteZip)
                    else -> jsonResp("{}", 404)
                }
            },
            sidProvider = { "aaaaaaaaaaaaaaaa" },
        )
    }

    @Test
    fun `dlsite owned playable work builds tracks and subtitle refs via signed ziptree`() = runBlocking {
        val api = AsmrOneApi(bases = listOf("http://127.0.0.1:1"))
        val requests = Collections.synchronizedList(mutableListOf<HttpRequest>())
        val play = playClient(requests, """{"works":[{"workno":"RJ01688387","work_type":"SOU","app_type":"sound","playable":true}]}""")
        val controller = CloudCatalogController(
            api = api,
            guestTokens = AsmrGuestTokenProvider(api),
            scope = CoroutineScope(Dispatchers.Unconfined),
            dlsiteFetcher = { code -> DlsiteWork(code = code, title = "DL 音声") },
            dlsitePlay = play,
        )
        val state = controller.fetchDlsiteDetail("RJ01688387")
        assertEquals(true, state.dlsiteOwned)
        assertEquals(true, state.dlsitePlayable)
        assertTrue(state.dlsitePlayError.isNullOrBlank())
        assertEquals(true, state.work?.purchased)
        assertEquals(true, state.work?.dlsitePlaySupported)
        assertEquals(listOf("01_雨", "02_夜"), state.mainTracks.map { it.title })
        val first = state.mainTracks.first()
        assertEquals("remote:dlsite:RJ01688387:opt1.mp3", first.stableKey)
        val sub = first.subtitleRef
        assertNotNull(sub)
        assertEquals("RJ01688387", sub!!.dlsiteCode)
        assertEquals("sub1.json", sub.optimizedName)
        assertTrue(sub.url == null)
        assertTrue(state.mainTracks[1].subtitleRef == null)
        // 未调用非 Play 的商店接口；授权通过后才请求 sales/works/sign/ziptree
        assertTrue(requests.any { it.url.contains("/api/authorize") })
        assertTrue(requests.any { it.url.contains("/api/v4/download/sign/url") })
    }

    @Test
    fun `dlsite unowned work never requests signed stream`() = runBlocking {
        val api = AsmrOneApi(bases = listOf("http://127.0.0.1:1"))
        val requests = Collections.synchronizedList(mutableListOf<HttpRequest>())
        val play = playClient(requests, """{"works":[{"workno":"RJ999999","work_type":"SOU","playable":true}]}""")
        val controller = CloudCatalogController(
            api = api,
            guestTokens = AsmrGuestTokenProvider(api),
            scope = CoroutineScope(Dispatchers.Unconfined),
            dlsiteFetcher = { code -> DlsiteWork(code = code, title = "DL 音声") },
            dlsitePlay = play,
        )
        val state = controller.fetchDlsiteDetail("RJ01688387")
        assertEquals(false, state.dlsiteOwned)
        assertEquals(false, state.dlsitePlayable)
        assertTrue(state.mainTracks.isEmpty())
        assertFalse(requests.any { it.url.contains("sign/url") || it.url.contains("ziptree") })
    }

    @Test
    fun `dlsite non audio work or not playable never builds tracks`() = runBlocking {
        val api = AsmrOneApi(bases = listOf("http://127.0.0.1:1"))
        val requests = Collections.synchronizedList(mutableListOf<HttpRequest>())
        val play = playClient(requests, """{"works":[{"workno":"RJ01688387","work_type":"MNG","app_type":"library","playable":true}]}""")
        val controller = CloudCatalogController(
            api = api,
            guestTokens = AsmrGuestTokenProvider(api),
            scope = CoroutineScope(Dispatchers.Unconfined),
            dlsiteFetcher = { code -> DlsiteWork(code = code, title = "DL 漫画") },
            dlsitePlay = play,
        )
        val state = controller.fetchDlsiteDetail("RJ01688387")
        assertEquals(true, state.dlsiteOwned)
        assertEquals(false, state.dlsitePlayable)
        assertTrue(state.mainTracks.isEmpty())
        assertFalse(requests.any { it.url.contains("ziptree") })
    }

    @Test
    fun `dlsite missing session or unauthorized requires login`() = runBlocking {
        val api = AsmrOneApi(bases = listOf("http://127.0.0.1:1"))
        val noSessionReq = Collections.synchronizedList(mutableListOf<HttpRequest>())
        val noSession = DlsitePlayClient(
            transport = scriptedTransport(noSessionReq) { jsonResp("{}") },
            sidProvider = { null },
        )
        val c1 = CloudCatalogController(
            api, AsmrGuestTokenProvider(api), CoroutineScope(Dispatchers.Unconfined),
            dlsiteFetcher = { DlsiteWork(code = it, title = "t") }, dlsitePlay = noSession,
        )
        val s1 = c1.fetchDlsiteDetail("RJ01688387")
        assertTrue(s1.dlsiteLoginRequired)
        assertTrue(noSessionReq.isEmpty())

        val unauthReq = Collections.synchronizedList(mutableListOf<HttpRequest>())
        val unauth = playClient(unauthReq, """{"works":[]}""", authorizeBody = "{}")
        val c2 = CloudCatalogController(
            api, AsmrGuestTokenProvider(api), CoroutineScope(Dispatchers.Unconfined),
            dlsiteFetcher = { DlsiteWork(code = it, title = "t") }, dlsitePlay = unauth,
        )
        val s2 = c2.fetchDlsiteDetail("RJ01688387")
        assertTrue(s2.dlsiteLoginRequired)
        assertFalse(unauthReq.any { it.url.contains("sales") })
    }

    private suspend fun waitUntil(timeoutMs: Long = 3_000L, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!cond() && System.currentTimeMillis() < end) kotlinx.coroutines.delay(20)
        assertTrue(cond())
    }

    @Test
    fun `explore facets load and circle filter passes ascending order`() = runBlocking {
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/health" -> TestResponse(200, "OK")
                req.path == "/api/tags/" -> TestResponse(200, """[{"id":1,"name":"tag","count":2}]""")
                req.path == "/api/circles/" -> TestResponse(200, """[{"id":37739,"name":"C","count":2}]""")
                req.path == "/api/vas/" -> TestResponse(200, """[{"id":"u1","name":"V","count":2}]""")
                req.path.startsWith("/api/circles/37739/works") -> TestResponse(
                    200,
                    """{"works":[{"id":11,"title":"T","source_id":"RJ000011","age_category_string":"general","nsfw":false}],"pagination":{"currentPage":1,"pageSize":20,"totalCount":1}}""",
                )
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val controller = CloudCatalogController(api, AsmrGuestTokenProvider(api), CoroutineScope(Dispatchers.Unconfined))
            controller.loadExploreFacets()
            waitUntil { !controller.exploreFacets.value.loading && controller.exploreFacets.value.loaded }
            assertEquals("C", controller.exploreFacets.value.circles.single().name)
            assertEquals("tag", controller.exploreFacets.value.tags.single().name)
            assertEquals("u1", controller.exploreFacets.value.vas.single().id)

            controller.openExplore(
                CloudSource.ASMR_ONE,
                sort = "rating",
                ascending = true,
                circleId = 37739,
                circleName = "C",
            )
            waitUntil { !controller.explore.value.loading && controller.explore.value.items.size == 1 }
            val req = srv.requests.first { it.path.startsWith("/api/circles/37739/works") }
            assertTrue(req.path.contains("order=rate_average_2dp"))
            assertTrue(req.path.contains("sort=asc"))
            assertTrue(req.path.contains("page=1"))
            val st = controller.explore.value
            assertEquals("work:asmr:11", st.items.single().key)
            assertTrue(st.ascending)
            assertEquals(37739L, st.circleId)
            assertEquals("C", st.circleName)
        } finally {
            srv.close()
        }
    }

    @Test
    fun `explore keyword search honors ascending direction`() = runBlocking {
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/health" -> TestResponse(200, "OK")
                req.path.startsWith("/api/search/") -> TestResponse(
                    200,
                    """{"works":[{"id":22,"title":"S","source_id":"RJ000022","age_category_string":"general","nsfw":false}],"pagination":{"currentPage":1,"pageSize":20,"totalCount":1}}""",
                )
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val controller = CloudCatalogController(api, AsmrGuestTokenProvider(api), CoroutineScope(Dispatchers.Unconfined))
            controller.openExplore(CloudSource.ASMR_ONE, query = "测试", sort = "price", ascending = true)
            waitUntil { !controller.explore.value.loading && controller.explore.value.items.size == 1 }
            val req = srv.requests.first { it.path.startsWith("/api/search/") }
            assertTrue(req.path.contains("order=price"))
            assertTrue(req.path.contains("sort=asc"))
            assertEquals("work:asmr:22", controller.explore.value.items.single().key)
        } finally {
            srv.close()
        }
    }

    @Test
    fun `dlsite cloudflare challenge maps to dedicated state`() = runBlocking {
        val api = AsmrOneApi(bases = listOf("http://127.0.0.1:1"))
        val reqs = Collections.synchronizedList(mutableListOf<HttpRequest>())
        val play = DlsitePlayClient(
            transport = scriptedTransport(reqs) { HttpResponse(403, mapOf("cf-mitigated" to listOf("challenge")), ByteArray(0)) },
            sidProvider = { "aaaaaaaaaaaaaaaa" },
        )
        val controller = CloudCatalogController(
            api, AsmrGuestTokenProvider(api), CoroutineScope(Dispatchers.Unconfined),
            dlsiteFetcher = { DlsiteWork(code = it, title = "t") }, dlsitePlay = play,
        )
        val state = controller.fetchDlsiteDetail("RJ01688387")
        assertTrue(state.dlsiteCloudflareChallenge)
        assertFalse(state.dlsiteLoginRequired)
        assertTrue(state.mainTracks.isEmpty())
    }
}
