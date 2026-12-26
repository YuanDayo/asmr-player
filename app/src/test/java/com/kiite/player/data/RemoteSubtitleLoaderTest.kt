package com.kiite.player.data

import com.kiite.player.core.RemoteSubtitleRef
import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteSubtitleLoaderTest {

    private val vtt = "WEBVTT\n\n1\n00:00:01.000 --> 00:00:02.500\nこんにちは\n\n2\n00:00:03.000 --> 00:00:04.000\n二行目\n"

    @Test
    fun `same origin subtitle sends guest bearer and parses webvtt`() = runBlocking {
        val srv = TestHttpServer { req ->
            when (req.path) {
                "/api/health" -> TestResponse(200, "OK")
                "/api/auth/me" -> TestResponse(200, """{"token":"guest-tok"}""")
                "/api/media/download/243448/vtt" ->
                    if (req.headers["authorization"] == "Bearer guest-tok") TestResponse(200, vtt, listOf("Content-Type" to "text/vtt"))
                    else TestResponse(401, """{"error":"invalid token"}""")
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val loader = RemoteSubtitleLoader(api, AsmrGuestTokenProvider(api))
            val parsed = loader.load(RemoteSubtitleRef(path = "mp3/Tr1.wav.vtt", url = "/api/media/download/243448/vtt"))
            assertEquals(2, parsed.timedLines.size)
            assertEquals("こんにちは", parsed.timedLines[0].text)
            val subReq = srv.requests.first { it.path.contains("/api/media/download/243448/vtt") }
            assertEquals("Bearer guest-tok", subReq.headers["authorization"])
        } finally {
            srv.close()
        }
    }

    @Test
    fun `cross origin subtitle never receives bearer`() = runBlocking {
        val other = TestHttpServer { TestResponse(200, vtt) }
        val srv = TestHttpServer { req ->
            when (req.path) {
                "/api/health" -> TestResponse(200, "OK")
                "/api/auth/me" -> TestResponse(200, """{"token":"guest-tok"}""")
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val loader = RemoteSubtitleLoader(api, AsmrGuestTokenProvider(api))
            val parsed = loader.load(RemoteSubtitleRef(path = "sub.vtt", url = other.base + "/sub.vtt"))
            assertEquals(2, parsed.timedLines.size)
            assertNull(other.requests.single().headers["authorization"])
        } finally {
            other.close()
            srv.close()
        }
    }

    @Test
    fun `oversized subtitle rejected`() = runBlocking {
        val srv = TestHttpServer { req ->
            when (req.path) {
                "/api/health" -> TestResponse(200, "OK")
                "/api/auth/me" -> TestResponse(200, """{"token":"t"}""")
                "/sub.vtt" -> TestResponse(200, vtt)
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val loader = RemoteSubtitleLoader(api, AsmrGuestTokenProvider(api), maxBytes = 10)
            try {
                loader.load(RemoteSubtitleRef(path = "sub.vtt", url = "/sub.vtt"))
                throw AssertionError("expected size failure")
            } catch (e: IOException) {
                assertTrue(e.message.orEmpty().contains("大小上限"))
            }
        } finally {
            srv.close()
        }
    }

    @Test
    fun `http error propagates`() = runBlocking {
        val srv = TestHttpServer { req ->
            when (req.path) {
                "/api/health" -> TestResponse(200, "OK")
                "/api/auth/me" -> TestResponse(200, """{"token":"t"}""")
                "/missing.vtt" -> TestResponse(404, "nope")
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val loader = RemoteSubtitleLoader(api, AsmrGuestTokenProvider(api))
            try {
                loader.load(RemoteSubtitleRef(path = "missing.vtt", url = "/missing.vtt"))
                throw AssertionError("expected http failure")
            } catch (e: IOException) {
                assertTrue(e.message.orEmpty().contains("404"))
            }
        } finally {
            srv.close()
        }
    }

    @Test
    fun `dlsite subtitle resolves signed metadata url without cookie and parses webvtt json`() = runBlocking {
        val reqs = Collections.synchronizedList(mutableListOf<HttpRequest>())
        val transport = HttpTransport { req ->
            reqs.add(req)
            when {
                req.url.contains("/sign/url") -> HttpResponse(200, emptyMap(), """{"url":"https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/","params":{"Key-Pair-Id":"k","Policy":"p","Signature":"s"},"expires":"2030-01-01T00:00:00+09:00"}""".toByteArray())
                req.url.contains("ziptree.json") -> HttpResponse(200, emptyMap(), """{"workno":"RJ01688387","revision":"rev1","tree":[],"playfile":{"b.vtt":{"type":"vtt","vtt":{"optimized":{"name":"sub1.json","length":5}}}}}""".toByteArray())
                req.url.contains("/optimized/sub1.json") -> HttpResponse(200, emptyMap(), """{"webvtt":[{"start_time":"00:00:01.000","end_time":"00:00:02.000","subtitles":["一行目"]}]}""".toByteArray())
                else -> HttpResponse(404, emptyMap(), ByteArray(0))
            }
        }
        val play = DlsitePlayClient(transport = transport, sidProvider = { "aaaaaaaaaaaaaaaa" })
        val api = AsmrOneApi(bases = listOf("http://127.0.0.1:1"))
        val loader = RemoteSubtitleLoader(api, AsmrGuestTokenProvider(api), transport = transport, dlsitePlay = play)
        val parsed = loader.load(
            RemoteSubtitleRef(path = "本編/01_雨.wav.vtt", dlsiteCode = "RJ01688387", optimizedName = "sub1.json"),
        )
        assertEquals(1, parsed.timedLines.size)
        assertEquals("一行目", parsed.timedLines.first().text)
        val mediaReq = reqs.first { it.url.contains("/optimized/sub1.json") }
        assertNull(mediaReq.headers["Cookie"])
        assertFalse(mediaReq.headers.keys.any { it.equals("Cookie", ignoreCase = true) })
    }

    @Test
    fun `dlsite webvtt json converted and parsed`() = runBlocking {
        val srv = TestHttpServer { req ->
            when (req.path) {
                "/api/health" -> TestResponse(200, "OK")
                "/api/auth/me" -> TestResponse(200, """{"token":"t"}""")
                "/sub.json" -> TestResponse(200, """{"webvtt":[{"start_time":"00:00:01.200","end_time":"00:00:03.400","subtitles":["一行目"]}]}""")
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val loader = RemoteSubtitleLoader(api, AsmrGuestTokenProvider(api))
            val parsed = loader.load(RemoteSubtitleRef(path = "sub.vtt", url = "/sub.json"))
            assertEquals(1, parsed.timedLines.size)
            assertEquals("一行目", parsed.timedLines.first().text)
        } finally {
            srv.close()
        }
    }
}

class RemoteSubtitleCacheTest {
    @get:org.junit.Rule
    val tmp = org.junit.rules.TemporaryFolder()

    @Test
    fun `second subtitle load uses disk cache without network`() = runBlocking {
        val vtt = "WEBVTT\n\n1\n00:00:01.000 --> 00:00:02.000\nキャッシュ\n"
        val srv = TestHttpServer { req ->
            when (req.path) {
                "/api/health" -> TestResponse(200, "OK")
                "/api/auth/me" -> TestResponse(200, """{"token":"t"}""")
                "/sub.vtt" -> TestResponse(200, vtt)
                else -> TestResponse(404, "no")
            }
        }
        try {
            val cacheDir = java.io.File(tmp.root, "remote-subtitles")
            val api = AsmrOneApi(bases = listOf(srv.base))
            val tokens = AsmrGuestTokenProvider(api)
            val loader = RemoteSubtitleLoader(api, tokens, cacheDir = cacheDir)
            val ref = RemoteSubtitleRef(path = "sub.vtt", url = "/sub.vtt")
            val first = loader.load(ref)
            assertEquals("キャッシュ", first.timedLines.first().text)
            assertTrue(cacheDir.listFiles()!!.any { it.isFile && it.length() > 0 })
            val reqCount = srv.requests.size
            val second = RemoteSubtitleLoader(api, tokens, cacheDir = cacheDir).load(ref)
            assertEquals("キャッシュ", second.timedLines.first().text)
            // 不发起任何新网络请求（包括 health / auth）
            assertEquals(reqCount, srv.requests.size)
            // 目录可被整目录清理（设置页缓存清理口径）
            assertTrue(cacheDir.deleteRecursively())
            assertTrue(RemoteSubtitleLoader(api, tokens, cacheDir = cacheDir).load(ref).timedLines.isNotEmpty())
            assertTrue(srv.requests.size > reqCount)
        } finally {
            srv.close()
        }
    }
}
