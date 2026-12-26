package com.kiite.player.data

import com.kiite.player.core.DlsitePlayCloudflareChallengeException
import com.kiite.player.core.DlsitePlayException
import com.kiite.player.core.DlsitePlayUnauthorizedException
import com.kiite.player.core.DlsiteSubtitleVtt
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DlsitePlayClientTest {

    private val sid = "aaaaaaaaaaaaaaaa"

    private class ScriptedTransport(
        val onRequest: (HttpRequest) -> HttpResponse,
    ) : HttpTransport {
        val requests: MutableList<HttpRequest> = Collections.synchronizedList(mutableListOf())
        override fun execute(request: HttpRequest): HttpResponse {
            requests.add(request)
            return onRequest(request)
        }
    }

    private fun json(body: String, status: Int = 200, headers: Map<String, List<String>> = emptyMap()) =
        HttpResponse(status, headers, body.toByteArray(Charsets.UTF_8))

    @Test
    fun `play api carries sid and accumulates session cookies while media has no cookie`() = runBlocking {
        var signCalls = 0
        var zipCalls = 0
        val transport = ScriptedTransport { req ->
            val url = req.url
            when {
                url.contains("/api/v4/download/sign/url") -> {
                    signCalls++
                    json("""{"url":"https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/","params":{"Key-Pair-Id":"k","Policy":"p","Signature":"s"},"expires":"2030-01-01T00:00:00+09:00"}""")
                }
                url.contains("ziptree.json") -> {
                    zipCalls++
                    json(
                        """{"version":"1.1","workno":"RJ01688387","revision":"rev1","hash":"h","updated_at":"","tree":[{"type":"folder","name":"MP3","children":[{"type":"file","name":"01.mp3","hashname":"h1.mp3"}]}],"playfile":{"h1.mp3":{"type":"audio","length":10,"size":"10B","audio":{"optimized":{"name":"opt.mp3","duration":12.5,"bit_rate":128000,"length":10,"size":"10B"}}}}}""",
                    )
                }
                url.contains("/api/authorize") -> json(
                    """{"customer_id":"SFT1","account_id":1}""",
                    headers = mapOf("Set-Cookie" to listOf("play_session=ps123; Path=/; HttpOnly", "XSRF-TOKEN=xsrf1; Path=/")),
                )
                else -> json("{}")
            }
        }
        val client = DlsitePlayClient(transport = transport, apiBase = "https://play.dlsite.com", sidProvider = { sid })
        val auth = client.authorize()
        assertTrue(auth.isAuthorized)
        val first = transport.requests.first()
        assertTrue(first.headers["Cookie"]?.contains("__DLsite_SID=$sid") == true)
        assertTrue(client.sessionCookieNames().containsAll(setOf("play_session", "XSRF-TOKEN")))

        val stream = client.streamUrl("rj01688387", "opt.mp3")
        assertTrue(stream.url.startsWith("https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/optimized/opt.mp3?v=rev1&"))
        val zipReq = transport.requests.first { it.url.contains("ziptree.json") }
        assertNull(zipReq.headers["Cookie"])
        assertFalse(zipReq.headers.keys.any { it.equals("Cookie", ignoreCase = true) })
        val signReq = transport.requests.first { it.url.contains("/api/v4/download/sign/url") }
        assertTrue(signReq.headers["Cookie"]?.contains("play_session=ps123") == true)
        assertEquals(1, signCalls)
        assertEquals(1, zipCalls)
    }

    @Test
    fun `api errors map to typed exceptions`() = runBlocking {
        val cf = TestHttpServer {
            TestResponse(403, "blocked", listOf("cf-mitigated" to "challenge"))
        }
        try {
            val client = DlsitePlayClient(apiBase = cf.base, sidProvider = { sid })
            try {
                client.authorize()
                throw AssertionError("expected challenge exception")
            } catch (_: DlsitePlayCloudflareChallengeException) {
            }
        } finally {
            cf.close()
        }

        val unauthorized = TestHttpServer { TestResponse(401, """{"message":"Unauthorized"}""") }
        try {
            val client = DlsitePlayClient(apiBase = unauthorized.base, sidProvider = { sid })
            try {
                client.count()
                throw AssertionError("expected unauthorized")
            } catch (_: DlsitePlayUnauthorizedException) {
            }
        } finally {
            unauthorized.close()
        }

        val emptyAuth = TestHttpServer { TestResponse(200, "{}") }
        try {
            val client = DlsitePlayClient(apiBase = emptyAuth.base, sidProvider = { sid })
            try {
                client.authorize()
                throw AssertionError("expected unauthorized for empty customer_id")
            } catch (_: DlsitePlayUnauthorizedException) {
            }
        } finally {
            emptyAuth.close()
        }
    }

    @Test
    fun `post requests include origin referer and content type`() = runBlocking {
        val transport = ScriptedTransport { req ->
            when {
                req.url.endsWith("/api/v4/content/works") ->
                    json("""{"works":[{"workno":"RJ01688387","work_type":"SOU"}]}""")
                req.url.contains("/api/v4/content/sales") ->
                    json("""[{"workno":"RJ01688387","sales_date":"2026-01-01T00:00:00Z"}]""")
                else -> json("{}")
            }
        }
        val client = DlsitePlayClient(transport = transport, apiBase = "https://play.dlsite.com", sidProvider = { sid })
        val works = client.works(listOf("rj01688387"))
        assertEquals("RJ01688387", works.single().workno)
        val sales = client.sales(3)
        assertEquals("RJ01688387", sales.single().workno)
        val get = transport.requests.first { it.url.contains("/sales") }
        assertTrue(get.url.endsWith("?last=3"))
        val post = transport.requests.first { it.url.endsWith("/api/v4/content/works") }
        assertEquals("POST", post.method)
        assertEquals("https://play.dlsite.com", post.headers["Origin"])
        assertEquals("https://play.dlsite.com/", post.headers["Referer"])
        assertEquals("application/json", post.headers["Content-Type"])
        assertTrue(post.body?.toString(Charsets.UTF_8)?.contains("\"worknos\":[\"RJ01688387\"]") == true)
        assertTrue(post.headers["Cookie"]?.contains("__DLsite_SID=$sid") == true)
    }

    @Test
    fun `tiny server transport still parses api responses`() = runBlocking {
        val srv = TestHttpServer { req ->
            when {
                req.path.startsWith("/api/v4/content/works") -> TestResponse(200, """{"works":[{"workno":"RJ01688387","work_type":"SOU"}]}""")
                req.path.startsWith("/api/v4/content/sales") -> TestResponse(200, """[{"workno":"RJ01688387","sales_date":"2026-01-01T00:00:00Z"}]""")
                else -> TestResponse(200, "{}")
            }
        }
        try {
            val client = DlsitePlayClient(apiBase = srv.base, sidProvider = { sid })
            assertEquals("RJ01688387", client.works(listOf("RJ01688387")).single().workno)
            assertEquals("RJ01688387", client.sales(0).single().workno)
            val post = srv.requests.first { it.method == "POST" }
            assertEquals("application/json", post.headers["content-type"])
            assertTrue(post.body.contains("\"worknos\":[\"RJ01688387\"]"))
            assertTrue(post.headers["cookie"]?.contains("__DLsite_SID=$sid") == true)
        } finally {
            srv.close()
        }
    }

    @Test
    fun `sign cache expires 120 seconds early and concurrent sign is single flight`() = runBlocking {
        var now = 1_000_000L
        var signCalls = 0
        val transport = ScriptedTransport { req ->
            if (req.url.contains("/api/v4/download/sign/url")) {
                signCalls++
                Thread.sleep(40)
                // 600 秒有效（相对秒数）
                json("""{"url":"https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/","params":{"Key-Pair-Id":"k","Policy":"p","Signature":"sig$signCalls"},"expires":"600"}""")
            } else {
                json("{}")
            }
        }
        val client = DlsitePlayClient(transport = transport, clock = { now }, sidProvider = { sid })
        val results = listOf(
            async(Dispatchers.Default) { client.sign("RJ01688387") },
            async(Dispatchers.Default) { client.sign("RJ01688387") },
        ).awaitAll()
        assertEquals(1, signCalls)
        assertEquals(results[0].params["Signature"], results[1].params["Signature"])
        // 距过期还有 120 秒时仍视为有效（600s - 120s - 1s = 479s）
        now += 479_000L
        client.sign("RJ01688387")
        assertEquals(1, signCalls)
        // 到 120 秒边界必须重签
        now += 1_000L
        client.sign("RJ01688387")
        assertEquals(2, signCalls)
    }

    @Test
    fun `ziptree 403 invalidates signature and retries exactly once`() = runBlocking {
        var signCalls = 0
        var zipCalls = 0
        val transport = ScriptedTransport { req ->
            when {
                req.url.contains("/api/v4/download/sign/url") -> {
                    signCalls++
                    json("""{"url":"https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/","params":{"Key-Pair-Id":"k","Policy":"p","Signature":"sig$signCalls"},"expires":"2030-01-01T00:00:00+09:00"}""")
                }
                req.url.contains("ziptree.json") -> {
                    zipCalls++
                    if (zipCalls == 1) json("""{"message":"expired"}""", status = 403)
                    else json("""{"version":"1.1","workno":"RJ01688387","revision":"rev1","tree":[],"playfile":{}}""")
                }
                else -> json("{}")
            }
        }
        val client = DlsitePlayClient(transport = transport, sidProvider = { sid })
        val tree = client.ziptree("RJ01688387")
        assertEquals("rev1", tree.revision)
        assertEquals(2, signCalls)
        assertEquals(2, zipCalls)
    }

    @Test
    fun `unexpected redirect is rejected instead of followed with credentials`() = runBlocking {
        val transport = ScriptedTransport {
            HttpResponse(302, mapOf("Location" to listOf("https://evil.example/steal")), ByteArray(0))
        }
        val client = DlsitePlayClient(transport = transport, sidProvider = { sid })
        try {
            client.count()
            throw AssertionError("expected redirect rejection")
        } catch (e: DlsitePlayException) {
            assertEquals(302, e.status)
        }
        assertTrue(transport.requests.single().url.startsWith("https://play.dlsite.com/api/v4/content/count"))
    }

    @Test
    fun `stream url accepts text and vtt optimized names and owned works filter ignored`() = runBlocking {
        val reqs = Collections.synchronizedList(mutableListOf<HttpRequest>())
        val transport = HttpTransport { req ->
            reqs.add(req)
            when {
                req.url.contains("/api/v4/content/sales") -> json("""[{"workno":"RJ111111"},{"workno":"RJ222222"}]""")
                req.url.contains("/api/ignore") -> json("""{"works":["RJ222222"]}""")
                req.url.contains("/api/v4/content/works") -> json("""{"works":[{"workno":"RJ111111","work_type":"SOU","playable":true}]}""")
                req.url.contains("/sign/url") -> json("""{"url":"https://play.dl.dlsite.com/content/work/doujin/RJ01110000/RJ111111/","params":{"Key-Pair-Id":"k","Policy":"p","Signature":"s"},"expires":"2030-01-01T00:00:00+09:00"}""")
                req.url.contains("ziptree.json") -> json("""{"workno":"RJ111111","revision":"rev1","tree":[],"playfile":{"a.wav":{"type":"audio","audio":{"optimized":{"name":"a.mp3","duration":1.0,"length":1}}},"b.vtt":{"type":"vtt","vtt":{"optimized":{"name":"b.json","length":2}}}}}""")
                else -> json("{}")
            }
        }
        val client = DlsitePlayClient(transport = transport, sidProvider = { "aaaaaaaaaaaaaaaa" })
        val owned = client.ownedWorks()
        assertEquals(listOf("RJ111111"), owned.map { it.workno })
        val worksReq = reqs.firstOrNull { it.url.contains("/api/v4/content/works") }
            ?: error("REQS=" + reqs.joinToString { it.method + " " + it.url })
        assertFalse(worksReq.body?.toString(Charsets.UTF_8)?.contains("RJ222222") == true)
        val textStream = client.streamUrl("RJ111111", "b.json")
        assertTrue(textStream.url.contains("/optimized/b.json?v=rev1&"))
        val zipReq = reqs.firstOrNull { it.url.contains("ziptree.json") }
            ?: error("REQS2=" + reqs.joinToString { it.method + " " + it.url })
        assertNull(zipReq.headers["Cookie"])
        assertTrue(client.hasSession())
    }

    @Test
    fun `play sid format validation and cookie extraction helpers`() {
        assertEquals("aaaaaaaaaaaaaaaa", validDlsitePlaySid(" aaaaaaaaaaaaaaaa "))
        assertNull(validDlsitePlaySid("short"))
        assertNull(validDlsitePlaySid("bad value with space"))
        val header = "foo=1; __DLsite_SID=abc123; play_session=zzz"
        assertEquals("abc123", cookieValueFrom(header, "__DLsite_SID"))
        assertEquals("zzz", cookieValueFrom(header, "play_session"))
        assertNull(cookieValueFrom(header, "missing"))
    }
}

class DlsitePlayParserTest {

    @Test
    fun `signed url validation rejects wrong host prefix query and code`() {
        val ok = "https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/"
        assertEquals(ok, DlsitePlayClient.validateSignedUrl(ok, "rj01688387"))
        for (bad in listOf(
            "http://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/",
            "https://evil.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/",
            "https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/../other/",
            "https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01689999/",
            ok + "?x=1",
        )) {
            try {
                DlsitePlayClient.validateSignedUrl(bad, "RJ01688387")
                throw AssertionError("should reject $bad")
            } catch (_: DlsitePlayException) {
            }
        }
    }

    @Test
    fun `expires parses iso epoch seconds milliseconds and relative seconds`() {
        val now = 1_700_000_000_000L
        val iso = DlsitePlayClient.parseExpiry("2020-01-01T09:00:00+09:00", now)
        assertEquals(1_577_836_800_000L, iso)
        assertEquals(1_700_000_000_123L, DlsitePlayClient.parseExpiry("1700000000.123", now))
        assertEquals(1_700_000_050_000L, DlsitePlayClient.parseExpiry("1700000050", now))
        assertEquals(now + 600_000L, DlsitePlayClient.parseExpiry("600", now))
        try {
            DlsitePlayClient.parseExpiry("not-a-time", now)
            throw AssertionError("expected failure")
        } catch (_: DlsitePlayException) {
        }
    }

    @Test
    fun `webvtt conversion produces parseable cues`() {
        val raw = """{"webvtt":[{"start_time":"00:00:04.500","end_time":"00:00:06.000","subtitles":["<v 青葉>二行目","つづき"]},{"start_time":"00:00:01.200","end_time":"00:00:03.400","subtitles":["一行目"]},{"start_time":"bad","subtitles":["lost"]},"junk"]}"""
        val vtt = DlsiteSubtitleVtt.fromJson(raw)
        assertTrue(vtt.startsWith("WEBVTT"))
        assertTrue(vtt.contains("00:00:01.200 --> 00:00:03.400\n一行目"))
        assertTrue(vtt.contains("00:00:04.500 --> 00:00:06.000\n二行目 つづき"))
        assertFalse(vtt.contains("<v"))
        assertFalse(vtt.contains("lost"))
        assertTrue(vtt.indexOf("00:00:01.200") < vtt.indexOf("00:00:04.500"))
    }

    @Test
    fun `tree includes vtt entries as subtitle json`() {
        val zip = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }.decodeFromString(
            com.kiite.player.core.DlsiteZipTree.serializer(),
            """{"workno":"RJ01000001","revision":"r2","tree":[{"type":"folder","name":"RJ01000001","children":[{"type":"folder","name":"本編","children":[{"type":"file","name":"01_雨.wav","hashname":"aaa.wav"},{"type":"file","name":"01_雨.wav.vtt","hashname":"bbb.vtt"}]}]}],"playfile":{"aaa.wav":{"type":"audio","length":10,"audio":{"optimized":{"name":"aaa.mp3","duration":1.0,"length":10}}},"bbb.vtt":{"type":"vtt","length":20,"vtt":{"optimized":{"name":"bbb.json","length":20}}}}}""",
        )
        val texts = com.kiite.player.core.DlsitePlayTree.textEntries(zip)
        assertEquals(1, texts.size)
        assertEquals("RJ01000001/本編/01_雨.wav.vtt", texts.single().relativePath)
        assertEquals("bbb.json", texts.single().optimizedName)
        assertTrue(texts.single().isWebvttJson)
    }
}
