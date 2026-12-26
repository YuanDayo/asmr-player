package com.kiite.player.playback

import com.kiite.player.core.CloudKeys
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CredentialKind
import com.kiite.player.core.RemoteTrackDescriptor
import com.kiite.player.data.AsmrGuestTokenProvider
import com.kiite.player.data.AsmrOneApi
import com.kiite.player.data.AsmrOneHttpException
import com.kiite.player.data.DlsitePlayClient
import com.kiite.player.data.HttpRequest
import com.kiite.player.data.HttpResponse
import com.kiite.player.data.HttpTransport
import com.kiite.player.data.TestHttpServer
import com.kiite.player.data.TestResponse
import java.util.Collections
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteStreamResolverTest {

    private val treeJson = """[
      {"type":"folder","title":"mp3","children":[
        {"type":"audio","hash":"243448/51934","title":"Tr1.mp3",
         "mediaStreamUrl":"https://cdn.example.com/stream/Tr1.mp3",
         "mediaDownloadUrl":"https://cdn.example.com/download/Tr1.mp3",
         "streamLowQualityUrl":"","duration":317.5,"size":1000},
        {"type":"audio","hash":"243448/51935","title":"Tr2.mp3",
         "mediaStreamUrl":"https://cdn.example.com/stream/Tr2.mp3",
         "streamLowQualityUrl":"https://fast.example.com/stream/Tr2.m4a"}
      ]}
    ]"""

    @Test
    fun `guest 401 refreshes token once and does not send bearer to cross origin cdn`() = runBlocking {
        var logins = 0
        var trackCalls = 0
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/health" -> TestResponse(200, "OK")
                req.path == "/api/auth/me" -> {
                    logins++
                    TestResponse(200, """{"token":"tok$logins"}""")
                }
                req.path.startsWith("/api/tracks/243448") -> {
                    trackCalls++
                    if (req.headers["authorization"] != "Bearer tok2") {
                        TestResponse(401, """{"error":"invalid token"}""")
                    } else {
                        TestResponse(200, treeJson)
                    }
                }
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val guest = AsmrGuestTokenProvider(api)
            val resolver = RemoteStreamResolver(api, dlsitePlay = null, asmrGuestTokens = guest, registry = RemoteTrackRegistry())
            val resolved = resolver.resolve("remote:asmr:243448:51934")
            assertEquals("https://cdn.example.com/stream/Tr1.mp3", resolved.url)
            assertTrue(resolved.headers.isEmpty())
            assertEquals(2, logins)
            assertEquals(2, trackCalls)
        } finally {
            srv.close()
        }
    }

    @Test
    fun `low quality preference uses low stream url`() = runBlocking {
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/health" -> TestResponse(200, "OK")
                req.path == "/api/auth/me" -> TestResponse(200, """{"token":"t"}""")
                req.path.startsWith("/api/tracks/") -> TestResponse(200, treeJson)
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val resolver = RemoteStreamResolver(
                api, null, AsmrGuestTokenProvider(api), registry = RemoteTrackRegistry(),
                lowQualityPreferred = { true },
            )
            val resolved = resolver.resolve("remote:asmr:243448:51935")
            assertEquals("https://fast.example.com/stream/Tr2.m4a", resolved.url)
        } finally {
            srv.close()
        }
    }

    @Test
    fun `low quality uses sibling format low stream without changing selected track`() = runBlocking {
        val siblingTree = """[
          {"type":"folder","title":"MP3","children":[
            {"type":"audio","hash":"243448/51934","title":"Tr1.mp3",
             "mediaStreamUrl":"https://cdn.example.com/stream/Tr1.mp3"}
          ]},
          {"type":"folder","title":"WAV","children":[
            {"type":"audio","hash":"243448/51936","title":"Tr1.wav",
             "mediaStreamUrl":"https://cdn.example.com/stream/Tr1.wav",
             "streamLowQualityUrl":"https://fast.example.com/stream/Tr1-low.m4a"}
          ]}
        ]"""
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/health" -> TestResponse(200, "OK")
                req.path == "/api/auth/me" -> TestResponse(200, """{"token":"t"}""")
                req.path.startsWith("/api/tracks/") -> TestResponse(200, siblingTree)
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val lowResolver = RemoteStreamResolver(
                api, null, AsmrGuestTokenProvider(api), registry = RemoteTrackRegistry(),
                lowQualityPreferred = { true },
            )
            assertEquals(
                "https://fast.example.com/stream/Tr1-low.m4a",
                lowResolver.resolve("remote:asmr:243448:51934").url,
            )
            val normalResolver = RemoteStreamResolver(
                api, null, AsmrGuestTokenProvider(api), registry = RemoteTrackRegistry(),
                lowQualityPreferred = { false },
            )
            assertEquals(
                "https://cdn.example.com/stream/Tr1.mp3",
                normalResolver.resolve("remote:asmr:243448:51934").url,
            )
        } finally {
            srv.close()
        }
    }

    @Test
    fun `formal token 401 does not silently fall back to guest`() = runBlocking {
        var logins = 0
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/health" -> TestResponse(200, "OK")
                req.path == "/api/auth/me" -> {
                    logins++
                    TestResponse(200, """{"token":"guest"}""")
                }
                req.path.startsWith("/api/tracks/") -> TestResponse(401, """{"error":"invalid token"}""")
                else -> TestResponse(404, "no")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val registry = RemoteTrackRegistry()
            val key = "remote:asmr:243448:51934"
            registry.register(
                RemoteTrackDescriptor(
                    stableKey = key, source = CloudSource.ASMR_ONE, title = "t", artist = null,
                    workKey = "work:asmr:243448", coverUrl = null, durationHintMs = null,
                    credentialKind = CredentialKind.ASMR_USER_JWT,
                ),
            )
            val resolver = RemoteStreamResolver(
                api, null, AsmrGuestTokenProvider(api),
                asmrUserTokenProvider = { "user-token" },
                registry = registry,
            )
            try {
                resolver.resolve(key)
                throw AssertionError("expected 401")
            } catch (e: AsmrOneHttpException) {
                assertEquals(401, e.status)
            }
            assertEquals(0, logins)
        } finally {
            srv.close()
        }
    }

    @Test
    fun `dlsite resolve returns signed url without any headers`() = runBlocking {
        val requests = Collections.synchronizedList(mutableListOf<HttpRequest>())
        val transport = HttpTransport { req ->
            requests.add(req)
            val body = when {
                req.url.contains("/api/v4/download/sign/url") ->
                    """{"url":"https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/","params":{"Key-Pair-Id":"k","Policy":"p","Signature":"sig"},"expires":"2030-01-01T00:00:00+09:00"}"""
                req.url.contains("ziptree.json") ->
                    """{"version":"1.1","workno":"RJ01688387","revision":"rev9","tree":[{"type":"folder","name":"MP3","children":[{"type":"file","name":"01.mp3","hashname":"h1.mp3"}]}],"playfile":{"h1.mp3":{"type":"audio","audio":{"optimized":{"name":"opt.mp3","duration":10.0,"length":10}}}}}"""
                else -> "{}"
            }
            HttpResponse(200, emptyMap(), body.toByteArray())
        }
        val play = DlsitePlayClient(transport = transport, sidProvider = { "aaaaaaaaaaaaaaaa" })
        val api = AsmrOneApi(bases = listOf("http://127.0.0.1:1"))
        val resolver = RemoteStreamResolver(api, play, AsmrGuestTokenProvider(api), registry = RemoteTrackRegistry())
        val resolved = resolver.resolve(CloudKeys.dlsiteTrack("RJ01688387", "opt.mp3"))
        assertTrue(resolved.url.contains("/optimized/opt.mp3?v=rev9&"))
        assertTrue(resolved.headers.isEmpty())
        val zipReq = requests.first { it.url.contains("ziptree.json") }
        assertNull(zipReq.headers["Cookie"])
        assertFalse(zipReq.headers.keys.any { it.equals("Cookie", ignoreCase = true) })
        val signed = requests.first { it.url.contains("sign/url") }
        assertTrue(signed.headers["Cookie"]?.contains("__DLsite_SID=") == true)
    }

    @Test
    fun `error messages classify remote failures`() {
        assertEquals(RemotePlaybackErrors.LOCAL_MESSAGE, RemotePlaybackErrors.message(false, "HTTP 403"))
        assertTrue(RemotePlaybackErrors.message(true, "HTTP 403").contains("授权"))
        assertTrue(RemotePlaybackErrors.message(true, "HTTP 404").contains("不存在"))
        assertTrue(RemotePlaybackErrors.message(true, "unable to resolve host").contains("网络"))
        assertTrue(RemotePlaybackErrors.message(true, "weird").contains("稍后重试"))
        assertTrue(RemotePlaybackErrors.isSignatureFailure("HTTP 403"))
        assertTrue(RemotePlaybackErrors.isSignatureFailure("HTTP 401"))
        assertFalse(RemotePlaybackErrors.isSignatureFailure("timeout"))
    }

    @Test
    fun `resolveAfterForbidden invalidates dlsite signature and re-signs`() = runBlocking {
        var signCalls = 0
        var zipCalls = 0
        val requests = Collections.synchronizedList(mutableListOf<HttpRequest>())
        val transport = HttpTransport { req ->
            requests.add(req)
            val body = when {
                req.url.contains("/api/v4/download/sign/url") -> {
                    signCalls++
                    """{"url":"https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/","params":{"Key-Pair-Id":"k","Policy":"p","Signature":"sig$signCalls"},"expires":"2030-01-01T00:00:00+09:00"}"""
                }
                req.url.contains("ziptree.json") -> {
                    zipCalls++
                    """{"version":"1.1","workno":"RJ01688387","revision":"rev9","tree":[],"playfile":{"h1.mp3":{"type":"audio","audio":{"optimized":{"name":"opt.mp3","duration":10.0,"length":10}}}}}"""
                }
                else -> "{}"
            }
            HttpResponse(200, emptyMap(), body.toByteArray())
        }
        val play = DlsitePlayClient(transport = transport, sidProvider = { "aaaaaaaaaaaaaaaa" })
        val api = AsmrOneApi(bases = listOf("http://127.0.0.1:1"))
        val resolver = RemoteStreamResolver(api, play, AsmrGuestTokenProvider(api), registry = RemoteTrackRegistry())
        val key = CloudKeys.dlsiteTrack("RJ01688387", "opt.mp3")
        val first = resolver.resolve(key)
        assertTrue(first.url.contains("Signature=sig1"))
        val second = resolver.resolveAfterForbidden(key)
        assertTrue(second.url.contains("Signature=sig2"))
        assertEquals(2, signCalls)
        assertEquals(2, zipCalls)
    }
}
