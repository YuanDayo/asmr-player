package com.kiite.player.data

import java.io.File
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AsmrOneApiTest {

    @Test
    fun `health failover picks next mirror when first fails`() = runBlocking {
        val bad = TestHttpServer { TestResponse(503, "down") }
        val good = TestHttpServer { TestResponse(200, "OK") }
        try {
            val api = AsmrOneApi(bases = listOf(bad.base, good.base))
            val chosen = api.resolveBase()
            assertEquals(good.base, chosen)
            assertEquals(good.base, api.activeBase)
            assertEquals(1, good.requests.size)
        } finally {
            bad.close()
            good.close()
        }
    }

    @Test
    fun `bearer attached only to same origin requests`() = runBlocking {
        val apiSrv = TestHttpServer { TestResponse(200, "{}") }
        val other = TestHttpServer { TestResponse(200, "{}") }
        try {
            val api = AsmrOneApi(bases = listOf(apiSrv.base))
            api.request(apiSrv.base, "/api/auth/me", token = "guest-token")
            api.request(apiSrv.base, other.base + "/media/stream/1", token = "guest-token")
            assertEquals("Bearer guest-token", apiSrv.requests.single().headers["authorization"])
            assertNull(other.requests.single().headers["authorization"])
        } finally {
            apiSrv.close()
            other.close()
        }
    }

    @Test
    fun `cross origin redirect strips authorization and cookie`() = runBlocking {
        val other = TestHttpServer { TestResponse(200, "media") }
        val apiSrv = TestHttpServer { req ->
            if (req.path == "/api/media/stream/1") {
                TestResponse(302, "", listOf("Location" to other.base + "/cdn/1.mp3"))
            } else {
                TestResponse(200, "{}")
            }
        }
        try {
            val api = AsmrOneApi(bases = listOf(apiSrv.base))
            val resp = api.request(
                apiSrv.base,
                "/api/media/stream/1",
                token = "guest-token",
                headers = mapOf("Cookie" to "sid=abc"),
            )
            assertEquals(200, resp.status)
            assertEquals("Bearer guest-token", apiSrv.requests.first().headers["authorization"])
            assertNull(other.requests.single().headers["authorization"])
            assertNull(other.requests.single().headers["cookie"])
        } finally {
            apiSrv.close()
            other.close()
        }
    }

    @Test
    fun `guest login parses token and user`() = runBlocking {
        val srv = TestHttpServer { req ->
            assertEquals("/api/auth/me", req.path)
            TestResponse(
                200,
                """{"token":"t0","user":{"loggedIn":true,"name":"guest","group":"user","email":"e@x"}}""",
            )
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val (token, auth) = api.loginGuest(srv.base)
            assertEquals("t0", token)
            assertEquals(true, auth.user?.loggedIn)
            assertEquals("guest", auth.user?.name)
        } finally {
            srv.close()
        }
    }

    @Test
    fun `tracks parse through AsmrOneTree`() = runBlocking {
        val srv = TestHttpServer {
            TestResponse(
                200,
                """[{"type":"folder","title":"mp3","children":[{"type":"audio","hash":"9/0","title":"a.mp3","mediaStreamUrl":"https://cdn/a.mp3"}]}]""",
            )
        }
        try {
            val api = AsmrOneApi(bases = listOf(srv.base))
            val tree = api.tracks(9, "t")
            val audio = tree.children.single().children.single()
            assertEquals("https://cdn/a.mp3", audio.streamUrl)
            assertEquals("0", audio.fileId)
        } finally {
            srv.close()
        }
    }

    @Test
    fun `health cache expires with ttl`() = runBlocking {
        var calls = 0
        val srv = TestHttpServer {
            calls++
            TestResponse(200, "OK")
        }
        var now = 1_000L
        try {
            val api = AsmrOneApi(bases = listOf(srv.base), clock = { now }, healthTtlMs = 100L)
            api.resolveBase()
            now += 50
            api.resolveBase()
            assertEquals(1, calls)
            now += 200
            api.resolveBase()
            assertEquals(2, calls)
        } finally {
            srv.close()
        }
    }
}

class AsmrOneAccountStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private class XorCipher(private val key: Byte = 0x5A) : SecretCipher {
        override fun encrypt(plain: ByteArray): ByteArray = plain.map { (it.toInt() xor key.toInt()).toByte() }.toByteArray()
        override fun decrypt(blob: ByteArray): ByteArray {
            if (blob.size < 2 || blob[0] != (key.toInt() xor 1).toByte() || blob[1] != (key.toInt() xor 2).toByte()) {
                throw IllegalArgumentException("bad ciphertext")
            }
            return blob.drop(2).map { (it.toInt() xor key.toInt()).toByte() }.toByteArray()
        }
    }

    private class TaggedXorCipher : SecretCipher {
        private val delegate = XorCipher()
        override fun encrypt(plain: ByteArray) = byteArrayOf((0x5A xor 1).toByte(), (0x5A xor 2).toByte()) + delegate.encrypt(plain)
        override fun decrypt(blob: ByteArray): ByteArray {
            if (blob.size < 2 || blob[0] != (0x5A xor 1).toByte() || blob[1] != (0x5A xor 2).toByte()) {
                throw IllegalArgumentException("bad ciphertext")
            }
            return blob.drop(2).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        }
    }

    @Test
    fun `save and load encrypted record roundtrip`() {
        val file = File(tmp.root, "creds.enc")
        val store = AsmrOneAccountStore(file, TaggedXorCipher())
        val rec = AsmrAccountRecord(token = "jwt-1", userId = "u1", name = "alice", email = "a@x", recommenderUuid = "uuid")
        assertTrue(store.save(rec))
        assertTrue(file.isFile)
        assertFalse(file.readText().contains("jwt-1"))
        assertEquals(rec, store.load())
        assertTrue(store.hasToken())
    }

    @Test
    fun `dropToken keeps profile and clears token`() {
        val file = File(tmp.root, "creds.enc")
        val store = AsmrOneAccountStore(file, TaggedXorCipher())
        store.save(AsmrAccountRecord(token = "jwt-1", userId = "u1", name = "alice"))
        val after = store.dropToken()
        assertEquals("u1", after?.userId)
        assertNull(after?.token)
        val loaded = store.load()
        assertNull(loaded?.token)
        assertEquals("alice", loaded?.name)
        assertFalse(store.hasToken())
    }

    @Test
    fun `corrupt ciphertext deletes file and returns null`() {
        val file = File(tmp.root, "creds.enc")
        file.writeBytes(byteArrayOf(1, 2, 3))
        val store = AsmrOneAccountStore(file, TaggedXorCipher())
        assertNull(store.load())
        assertFalse(file.exists())
    }

    @Test
    fun `clear removes file`() {
        val file = File(tmp.root, "creds.enc")
        val store = AsmrOneAccountStore(file, TaggedXorCipher())
        store.save(AsmrAccountRecord(token = "t"))
        store.clear()
        assertFalse(file.exists())
        assertNull(store.load())
    }
}
