package com.kiite.player.domain

import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudWork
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CloudFavoritesControllerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private class FakeCipher : SecretCipher {
        override fun encrypt(plain: ByteArray): ByteArray = plain.reversedArray()
        override fun decrypt(blob: ByteArray): ByteArray = blob.reversedArray()
    }

    @Test
    fun `login loads asmr playlists filters r18 optimistic rollback and logout clears account data`() = runBlocking {
        val srv = TestHttpServer { req ->
            when {
                req.path == "/api/health" -> TestResponse(200, "OK")
                req.path == "/api/auth/me" && req.method == "POST" ->
                    TestResponse(200, """{"token":"ut","user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path == "/api/auth/me" ->
                    TestResponse(200, """{"user":{"id":7,"name":"alice","loggedIn":true}}""")
                req.path.startsWith("/api/playlist/get-playlists") ->
                    TestResponse(200, """{"playlists":[{"id":"liked","name":"__SYS_PLAYLIST_LIKED","works_count":2},{"id":"pl2","name":"my playlist","works_count":0}]}""")
                req.path.startsWith("/api/playlist/get-playlist-works") && req.path.contains("id=liked") ->
                    TestResponse(200, """{"works":[{"id":123,"title":"Work A","source_id":"RJ123456","age_category_string":"general","price":0},{"id":124,"title":"Adult B","source_id":"RJ654321","age_category_string":"adult","price":0}]}""")
                req.path.startsWith("/api/playlist/get-playlist-works") ->
                    TestResponse(200, """{"works":[]}""")
                req.path == "/api/playlist/add-works-to-playlist" || req.path == "/api/playlist/remove-works-from-playlist" -> TestResponse(500, "boom")
                else -> TestResponse(200, "{}")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val cipher = FakeCipher()
            val accountStore = AsmrOneAccountStore(File(tmp.root, "creds.enc"), cipher)
            val cacheStore = CloudFavoritesCacheStore(File(tmp.root, "fav-cache.json"))
            // 预置一条 DLsite 缓存，验证初始化恢复
            cacheStore.save(
                CloudFavoritesCache(
                    dlsiteWorks = listOf(
                        com.kiite.player.core.WishlistEntry(
                            work = CloudWork("work:dlsite:RJ111111", CloudSource.DLSITE, sourceId = "RJ111111", title = "缓存作品"),
                        ),
                    ),
                    dlsiteSavedAtMs = 123L,
                ),
            )
            val scope = CoroutineScope(coroutineContext)
            val controller = CloudFavoritesController(
                api = api,
                accountStore = accountStore,
                cacheStore = cacheStore,
                dlsiteWishlist = DlsiteWishlistClient(cookieProvider = { null }),
                scope = scope,
                hideR18 = { true },
                notify = {},
            )
            assertEquals(1, controller.state.value.dlsiteWorks.size)
            assertFalse(controller.state.value.asmrLoggedIn)

            controller.loginAsmr("alice", "secret")
            val loaded = withTimeout(3000) {
                controller.state.first { it.asmrLoggedIn && it.asmrWorks.isNotEmpty() }
            }
            assertEquals("alice", loaded.asmrAccountName)
            assertEquals("asmr:7", loaded.asmrAccountKey)
            assertEquals(listOf("Work A"), loaded.asmrWorks.map { it.title })
            assertEquals(listOf("Work A"), loaded.asmrFavoriteWorks.map { it.title })
            assertTrue(loaded.asmrPlaylists.any { it.name == "__SYS_PLAYLIST_LIKED" && it.displayName == "喜欢" })
            assertEquals("ut", accountStore.load()?.token)
            assertEquals(listOf("Work A"), cacheStore.load()?.asmrLikedWorks?.map { it.title })

            val work = loaded.asmrWorks.single()
            controller.toggleLiked(work)
            val rolledBack = withTimeout(3000) {
                controller.state.first { !it.asmrBusy && it.asmrError?.contains("更新喜欢失败") == true }
            }
            assertTrue(work.key in rolledBack.asmrLikedKeys)
            assertEquals(listOf("Work A"), rolledBack.asmrWorks.map { it.title })
            assertEquals(listOf("Work A"), rolledBack.asmrFavoriteWorks.map { it.title })

            controller.logoutAsmr()
            val out = controller.state.value
            assertFalse(out.asmrLoggedIn)
            assertTrue(out.asmrWorks.isEmpty())
            assertTrue(out.asmrFavoriteWorks.isEmpty())
            assertTrue(out.asmrPlaylists.isEmpty())
            assertTrue(out.asmrLikedKeys.isEmpty())
            assertNull(accountStore.load()?.token)
            assertEquals("alice", out.asmrAccountName)
            assertTrue(cacheStore.load()?.asmrLikedWorks.isNullOrEmpty())
        } finally {
            srv.close()
        }
    }

    @Test
    fun `cached liked works restore on init for library shelf`() {
        val cacheStore = CloudFavoritesCacheStore(File(tmp.root, "fav-cache.json"))
        cacheStore.save(
            CloudFavoritesCache(
                asmrLikedWorks = listOf(
                    CloudWork("work:asmr:55", CloudSource.ASMR_ONE, numericId = 55, sourceId = "RJ123456", title = "缓存喜欢"),
                ),
            ),
        )
        val api = AsmrOneApi(bases = listOf("http://127.0.0.1:1"))
        val controller = CloudFavoritesController(
            api = api,
            accountStore = AsmrOneAccountStore(File(tmp.root, "creds.enc"), FakeCipher()),
            cacheStore = cacheStore,
            dlsiteWishlist = DlsiteWishlistClient(cookieProvider = { null }),
            scope = CoroutineScope(Dispatchers.Unconfined),
            hideR18 = { true },
            notify = {},
        )
        assertEquals(listOf("缓存喜欢"), controller.state.value.asmrFavoriteWorks.map { it.title })
    }

    @Test
    fun `blank login input keeps logged out and notifies hint without saving credentials`() = runBlocking {
        val notes = mutableListOf<String>()
        val tmpCreds = File(tmp.root, "creds.enc")
        val controller = CloudFavoritesController(
            api = AsmrOneApi(bases = listOf("http://127.0.0.1:1")),
            accountStore = AsmrOneAccountStore(tmpCreds, FakeCipher()),
            cacheStore = CloudFavoritesCacheStore(File(tmp.root, "fav-cache.json")),
            dlsiteWishlist = DlsiteWishlistClient(cookieProvider = { null }),
            scope = CoroutineScope(coroutineContext),
            hideR18 = { true },
            notify = { notes.add(it) },
        )
        controller.loginAsmr("   ", "secret")
        controller.loginAsmr("alice", "")
        assertEquals(listOf("请输入 asmr.one 账号和密码", "请输入 asmr.one 账号和密码"), notes)
        assertFalse(controller.state.value.asmrLoggedIn)
        assertNull(controller.state.value.asmrError)
        assertFalse(tmpCreds.exists())
    }
}
