package com.kiite.player.domain

import com.kiite.player.data.AsmrAccountRecord
import com.kiite.player.data.AsmrFavoritesCache
import com.kiite.player.data.AsmrOneAccountStore
import com.kiite.player.data.AsmrOneApi
import com.kiite.player.data.CloudFavoritesCache
import com.kiite.player.data.CloudFavoritesCacheStore
import com.kiite.player.data.DlsiteWishlistClient
import com.kiite.player.data.SecretCipher
import com.kiite.player.data.TestHttpServer
import com.kiite.player.data.TestResponse
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CloudFavoritesPaginationTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private class FakeCipher : SecretCipher {
        override fun encrypt(plain: ByteArray): ByteArray = plain.reversedArray()
        override fun decrypt(blob: ByteArray): ByteArray = blob.reversedArray()
    }

    private fun queryInt(path: String, name: String, fallback: Int): Int =
        Regex("[?&]$name=(\\d+)").find(path)?.groupValues?.get(1)?.toIntOrNull() ?: fallback

    private fun pagination(page: Int, size: Int, total: Int): String =
        """"pagination":{"currentPage":$page,"pageSize":$size,"totalCount":$total}"""

    @Test
    fun `分页拉全 105 个歌单与 105 首喜欢作品`() = runBlocking {
        val allPlaylists = (1..105).map { i ->
            if (i == 1) {
                """{"id":"liked","name":"__SYS_PLAYLIST_LIKED","works_count":105}"""
            } else {
                """{"id":"pl$i","name":"歌单 $i","works_count":0}"""
            }
        }
        val allWorks = (1..105).map { i ->
            """{"id":${1000 + i},"title":"Work $i","source_id":"RJ${100000 + i}","age_category_string":"general","price":0}"""
        }
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/auth/me" && req.method == "POST" ->
                    TestResponse(200, """{"token":"ut","user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path == "/api/auth/me" ->
                    TestResponse(200, """{"user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path.startsWith("/api/playlist/get-playlists") -> {
                    val page = queryInt(req.path, "page", 1)
                    val size = queryInt(req.path, "pageSize", 50)
                    val items = allPlaylists.drop((page - 1) * size).take(size)
                    TestResponse(
                        200,
                        """{"playlists":[${items.joinToString(",")}],${pagination(page, size, allPlaylists.size)}}""",
                    )
                }
                req.path.startsWith("/api/playlist/get-playlist-works") && req.path.contains("id=liked") -> {
                    val page = queryInt(req.path, "page", 1)
                    val size = queryInt(req.path, "pageSize", 50)
                    val items = allWorks.drop((page - 1) * size).take(size)
                    TestResponse(
                        200,
                        """{"works":[${items.joinToString(",")}],${pagination(page, size, allWorks.size)}}""",
                    )
                }
                req.path.startsWith("/api/playlist/get-playlist-works") ->
                    TestResponse(200, """{"works":[]}""")
                else -> TestResponse(200, "{}")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val accountStore = AsmrOneAccountStore(File(tmp.root, "creds.enc"), FakeCipher())
            val cacheStore = CloudFavoritesCacheStore(File(tmp.root, "fav-cache.json"))
            val controller = CloudFavoritesController(
                api = api,
                accountStore = accountStore,
                cacheStore = cacheStore,
                dlsiteWishlist = DlsiteWishlistClient(cookieProvider = { null }),
                scope = CoroutineScope(coroutineContext),
                hideR18 = { false },
                notify = {},
                pageSize = 50,
                retryBaseDelayMs = 1L,
            )
            controller.loginAsmr("alice", "secret")
            val loaded = withTimeout(8000) {
                controller.state.first {
                    it.asmrLoggedIn && !it.asmrLoading &&
                        it.asmrSelectedComplete && it.asmrLikedComplete && it.asmrWorks.size == 105
                }
            }
            assertEquals(105, loaded.asmrPlaylists.size)
            assertEquals(105, loaded.asmrWorks.size)
            assertEquals(105, loaded.asmrFavoriteWorks.size)
            assertEquals(105, loaded.asmrSelectedTotal)
            assertEquals(105, loaded.asmrLikedTotal)
            assertEquals(105, loaded.asmrWorks.map { it.key }.distinct().size)

            val cached = cacheStore.load()
            assertEquals(105, cached?.asmrByAccount?.get("asmr:7")?.playlists?.size)
            assertEquals(CloudFavoritesController.CACHE_SCHEMA_VERSION, cached?.asmrByAccount?.get("asmr:7")?.schemaVersion)
            assertTrue(cached?.asmrByAccount?.get("asmr:7")?.selectedComplete == true)
            assertTrue(cached?.asmrByAccount?.get("asmr:7")?.likedComplete == true)
            assertEquals(105, cached?.asmrByAccount?.get("asmr:7")?.playlistCounts?.get("liked"))
            assertTrue((cached?.asmrByAccount?.get("asmr:7")?.playlistSyncedAtMs?.containsKey("liked")) == true)

            val workPages = srv.requests
                .filter { it.path.startsWith("/api/playlist/get-playlist-works") && it.path.contains("id=liked") }
                .map { queryInt(it.path, "page", 1) }
            assertTrue(workPages.containsAll(listOf(1, 2, 3)))
            val playlistPages = srv.requests
                .filter { it.path.startsWith("/api/playlist/get-playlists") }
                .map { queryInt(it.path, "page", 1) }
            assertTrue(playlistPages.containsAll(listOf(1, 2, 3)))
        } finally {
            srv.close()
        }
    }

    @Test
    fun `pagination 缺失时以空页或短页结束且不无限循环`() = runBlocking {
        var workCalls = 0
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/auth/me" && req.method == "POST" ->
                    TestResponse(200, """{"token":"ut","user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path == "/api/auth/me" ->
                    TestResponse(200, """{"user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path.startsWith("/api/playlist/get-playlists") ->
                    TestResponse(200, """{"playlists":[{"id":"liked","name":"__SYS_PLAYLIST_LIKED","works_count":2}]}""")
                req.path.startsWith("/api/playlist/get-playlist-works") && req.path.contains("id=liked") -> {
                    workCalls++
                    val page = queryInt(req.path, "page", 1)
                    if (page == 1) {
                        TestResponse(
                            200,
                            """{"works":[{"id":1,"title":"A","source_id":"RJ100001","age_category_string":"general"},{"id":2,"title":"B","source_id":"RJ100002","age_category_string":"general"}]}""",
                        )
                    } else {
                        TestResponse(200, """{"works":[]}""")
                    }
                }
                req.path.startsWith("/api/playlist/get-playlist-works") -> TestResponse(200, """{"works":[]}""")
                else -> TestResponse(200, "{}")
            }
        }
        try {
            val controller = CloudFavoritesController(
                api = AsmrOneApi(bases = listOf(srv.base)),
                accountStore = AsmrOneAccountStore(File(tmp.root, "creds2.enc"), FakeCipher()),
                cacheStore = CloudFavoritesCacheStore(File(tmp.root, "fav-cache2.json")),
                dlsiteWishlist = DlsiteWishlistClient(cookieProvider = { null }),
                scope = CoroutineScope(coroutineContext),
                hideR18 = { false },
                notify = {},
                pageSize = 2,
                retryBaseDelayMs = 1L,
            )
            controller.loginAsmr("alice", "secret")
            val loaded = withTimeout(5000) {
                controller.state.first { it.asmrLoggedIn && !it.asmrLoading && it.asmrSelectedComplete }
            }
            assertEquals(2, loaded.asmrWorks.size)
            assertEquals(2, loaded.asmrSelectedTotal)
            assertEquals(2, workCalls)
        } finally {
            srv.close()
        }
    }

    @Test
    fun `429 有限重试后成功 401 触发登录失效`() = runBlocking {
        var throttledOnce = false
        var unauthorized = false
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/auth/me" && req.method == "POST" ->
                    TestResponse(200, """{"token":"ut","user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path == "/api/auth/me" ->
                    TestResponse(200, """{"user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path.startsWith("/api/playlist/get-playlists") ->
                    TestResponse(200, """{"playlists":[{"id":"liked","name":"__SYS_PLAYLIST_LIKED","works_count":1}]}""")
                req.path.startsWith("/api/playlist/get-playlist-works") && unauthorized ->
                    TestResponse(401, "unauthorized")
                req.path.startsWith("/api/playlist/get-playlist-works") && !throttledOnce -> {
                    throttledOnce = true
                    TestResponse(429, "rate limited")
                }
                req.path.startsWith("/api/playlist/get-playlist-works") ->
                    TestResponse(200, """{"works":[{"id":1,"title":"A","source_id":"RJ100001","age_category_string":"general"}]}""")
                else -> TestResponse(200, "{}")
            }
        }
        try {
            val controller = CloudFavoritesController(
                api = AsmrOneApi(bases = listOf(srv.base)),
                accountStore = AsmrOneAccountStore(File(tmp.root, "creds3.enc"), FakeCipher()),
                cacheStore = CloudFavoritesCacheStore(File(tmp.root, "fav-cache3.json")),
                dlsiteWishlist = DlsiteWishlistClient(cookieProvider = { null }),
                scope = CoroutineScope(coroutineContext),
                hideR18 = { false },
                notify = {},
                pageSize = 50,
                retryBaseDelayMs = 1L,
                maxRetries = 2,
            )
            controller.loginAsmr("alice", "secret")
            val loaded = withTimeout(5000) {
                controller.state.first { it.asmrLoggedIn && !it.asmrLoading && it.asmrWorks.size == 1 }
            }
            assertTrue(throttledOnce)
            assertEquals(1, loaded.asmrWorks.size)

            unauthorized = true
            controller.refreshAsmr()
            val expired = withTimeout(5000) {
                controller.state.first { !it.asmrLoggedIn && it.asmrError?.contains("过期") == true }
            }
            assertFalse(expired.asmrLoggedIn)
            assertTrue(expired.asmrWorks.isEmpty())
        } finally {
            srv.close()
        }
    }

    @Test
    fun `旧缓存可读但标记不完整`() {
        val cacheStore = CloudFavoritesCacheStore(File(tmp.root, "fav-cache-old.json"))
        cacheStore.save(
            CloudFavoritesCache(
                schemaVersion = 1,
                asmrByAccount = mapOf(
                    "asmr:7" to AsmrFavoritesCache(
                        schemaVersion = 1,
                        accountKey = "asmr:7",
                        selectedPlaylistId = "liked",
                        works = emptyList(),
                    ),
                ),
                asmrLikedWorks = emptyList(),
            ),
        )
        val accountStore = AsmrOneAccountStore(File(tmp.root, "creds-old.enc"), FakeCipher())
        accountStore.save(AsmrAccountRecord(token = "ut", userId = "7", name = "alice"))
        val controller = CloudFavoritesController(
            api = AsmrOneApi(bases = listOf("http://127.0.0.1:1")),
            accountStore = accountStore,
            cacheStore = cacheStore,
            dlsiteWishlist = DlsiteWishlistClient(cookieProvider = { null }),
            scope = CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),
            hideR18 = { true },
            notify = {},
        )
        val state = controller.state.value
        assertTrue(state.asmrLoggedIn)
        assertEquals("alice", state.asmrAccountName)
        assertFalse(state.asmrSelectedComplete)
        assertFalse(state.asmrLikedComplete)
    }

    @Test
    fun `切换歌单先清空旧作品 失败后不残留`() = runBlocking {
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/auth/me" && req.method == "POST" ->
                    TestResponse(200, """{"token":"ut","user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path == "/api/auth/me" ->
                    TestResponse(200, """{"user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path.startsWith("/api/playlist/get-playlists") ->
                    TestResponse(
                        200,
                        """{"playlists":[{"id":"liked","name":"__SYS_PLAYLIST_LIKED","works_count":1},{"id":"pl2","name":"第二个","works_count":1}],"pagination":{"currentPage":1,"pageSize":50,"totalCount":2}}""",
                    )
                req.path.startsWith("/api/playlist/get-playlist-works") && req.path.contains("id=liked") ->
                    TestResponse(
                        200,
                        """{"works":[{"id":1,"title":"A","source_id":"RJ100001","age_category_string":"general"}],"pagination":{"currentPage":1,"pageSize":50,"totalCount":1}}""",
                    )
                req.path.startsWith("/api/playlist/get-playlist-works") && req.path.contains("id=pl2") ->
                    TestResponse(500, """{"error":"boom"}""")
                else -> TestResponse(200, "{}")
            }
        }
        try {
            val controller = CloudFavoritesController(
                api = AsmrOneApi(bases = listOf(srv.base)),
                accountStore = AsmrOneAccountStore(File(tmp.root, "creds-switch.enc"), FakeCipher()),
                cacheStore = CloudFavoritesCacheStore(File(tmp.root, "fav-cache-switch.json")),
                dlsiteWishlist = DlsiteWishlistClient(cookieProvider = { null }),
                scope = CoroutineScope(coroutineContext),
                hideR18 = { false },
                notify = {},
                pageSize = 50,
                retryBaseDelayMs = 1L,
            )
            controller.loginAsmr("alice", "secret")
            withTimeout(5000) {
                controller.state.first { it.asmrLoggedIn && !it.asmrLoading && it.asmrWorks.size == 1 }
            }
            controller.selectAsmrPlaylist("pl2")
            val failed = withTimeout(5000) {
                controller.state.first { it.asmrSelectedPlaylistId == "pl2" && !it.asmrLoading && it.asmrError != null }
            }
            assertTrue(failed.asmrWorks.isEmpty())
        } finally {
            srv.close()
        }
    }

    @Test
    fun `隐藏 R18 本地过滤不重新请求网络`() = runBlocking {
        var hide = false
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/auth/me" && req.method == "POST" ->
                    TestResponse(200, """{"token":"ut","user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path == "/api/auth/me" ->
                    TestResponse(200, """{"user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path.startsWith("/api/playlist/get-playlists") ->
                    TestResponse(200, """{"playlists":[{"id":"liked","name":"__SYS_PLAYLIST_LIKED","works_count":2}]}""")
                req.path.startsWith("/api/playlist/get-playlist-works") ->
                    TestResponse(
                        200,
                        """{"works":[{"id":1,"title":"A","source_id":"RJ100001","age_category_string":"general"},{"id":2,"title":"B","source_id":"RJ100002","age_category_string":"adult"}],"pagination":{"currentPage":1,"pageSize":50,"totalCount":2}}""",
                    )
                else -> TestResponse(200, "{}")
            }
        }
        try {
            val controller = CloudFavoritesController(
                api = AsmrOneApi(bases = listOf(srv.base)),
                accountStore = AsmrOneAccountStore(File(tmp.root, "creds-r18.enc"), FakeCipher()),
                cacheStore = CloudFavoritesCacheStore(File(tmp.root, "fav-cache-r18.json")),
                dlsiteWishlist = DlsiteWishlistClient(cookieProvider = { null }),
                scope = CoroutineScope(coroutineContext),
                hideR18 = { hide },
                notify = {},
                pageSize = 50,
                retryBaseDelayMs = 1L,
            )
            controller.loginAsmr("alice", "secret")
            val loaded = withTimeout(5000) {
                controller.state.first { it.asmrLoggedIn && !it.asmrLoading && it.asmrWorks.size == 2 }
            }
            assertEquals(2, loaded.asmrSelectedTotal)
            val before = srv.requests.count { it.path.startsWith("/api/playlist/get-playlist-works") }
            hide = true
            controller.applyR18FilterToCached()
            assertEquals(1, controller.state.value.asmrWorks.size)
            assertEquals(1, controller.state.value.asmrSelectedTotal)
            hide = false
            controller.applyR18FilterToCached()
            assertEquals(2, controller.state.value.asmrWorks.size)
            assertEquals(2, controller.state.value.asmrSelectedTotal)
            val after = srv.requests.count { it.path.startsWith("/api/playlist/get-playlist-works") }
            assertEquals(before, after)
        } finally {
            srv.close()
        }
    }
}
