package com.kiite.player.ai.translate

import com.kiite.player.data.SecretCipher
import com.kiite.player.data.TestHttpServer
import com.kiite.player.data.TestResponse
import com.kiite.player.data.ai.CleartextMode
import com.kiite.player.data.ai.CloudAiConfigStore
import com.kiite.player.data.ai.CloudAiHttpClient
import com.kiite.player.data.ai.CloudAiHttpException
import com.kiite.player.data.ai.CloudAiProfile
import com.kiite.player.data.ai.CloudHttpGate
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudAiServicesTest {

    private val tempDirs = mutableListOf<File>()

    private fun newDir(): File {
        val d = Files.createTempDirectory("kiite-cloud-test").toFile()
        tempDirs.add(d)
        return d
    }

    @After
    fun cleanup() {
        tempDirs.forEach { runCatching { it.deleteRecursively() } }
    }

    private class XorCipher : SecretCipher {
        override fun encrypt(plain: ByteArray): ByteArray = ByteArray(plain.size) { (plain[it].toInt() xor 0x5A).toByte() }
        override fun decrypt(blob: ByteArray): ByteArray = ByteArray(blob.size) { (blob[it].toInt() xor 0x5A).toByte() }
    }

    private fun chatResponse(content: String, finishReason: String = "stop", refusal: String? = null): String {
        val escaped = content.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        val refusalPart = if (refusal != null) ",\"refusal\":\"${refusal.replace("\"", "\\\"")}\"" else ""
        return """{"id":"x","choices":[{"index":0,"message":{"role":"assistant","content":"$escaped"$refusalPart},"finish_reason":"$finishReason"}]}"""
    }

    // ── CloudAiConfigStore ──────────────────────────────────────────────

    @Test
    fun profileAndEncryptedKeyRoundTrip() {
        val dir = newDir()
        val store = CloudAiConfigStore(dir, XorCipher())
        val p = CloudAiProfile(id = "p1", name = "DeepSeek", baseUrl = "https://api.deepseek.com", model = "deepseek-chat")
        assertTrue(store.upsertProfile(p))
        assertEquals(p, store.activeProfile())
        assertTrue(store.saveApiKey("p1", "sk-secret-123456"))
        assertEquals("sk-secret-123456", store.loadApiKey("p1"))
        val enc = store.credentialFile("p1").readBytes()
        assertFalse("密文不得包含明文 Key", String(enc, Charsets.ISO_8859_1).contains("sk-secret"))
        assertEquals("****3456", CloudAiConfigStore.maskKey("sk-secret-123456"))
        assertTrue(store.removeProfile("p1"))
        assertNull(store.loadApiKey("p1"))
        assertFalse(store.credentialFile("p1").exists())
        assertTrue(store.load().profiles.isEmpty())
    }

    @Test
    fun rejectsUnsafeProfileId() {
        val store = CloudAiConfigStore(newDir(), XorCipher())
        assertFalse(CloudAiConfigStore.isSafeProfileId("../evil"))
        assertFalse(CloudAiConfigStore.isSafeProfileId("a/b"))
        assertFalse(CloudAiConfigStore.isSafeProfileId(""))
        assertFalse(store.saveApiKey("../evil", "sk-x"))
        assertNull(store.loadApiKey("../evil"))
        assertFalse(store.credentialFile("../evil").exists())
    }

    @Test
    fun activeProfileSwitchesOnRemove() {
        val store = CloudAiConfigStore(newDir(), XorCipher())
        store.upsertProfile(CloudAiProfile("a", "A", baseUrl = "https://a", model = "m"))
        store.upsertProfile(CloudAiProfile("b", "B", baseUrl = "https://b", model = "m"))
        assertEquals("a", store.load().activeProfileId)
        assertTrue(store.setActive("b"))
        assertEquals("b", store.load().activeProfileId)
        store.removeProfile("b")
        assertEquals("a", store.load().activeProfileId)
    }

    // ── Endpoint normalization ──────────────────────────────────────────

    @Test
    fun endpointNormalization() {
        assertEquals("https://api.deepseek.com/chat/completions", OpenAiCompatibleMtProvider.endpointUrl("https://api.deepseek.com"))
        assertEquals("https://api.deepseek.com/chat/completions", OpenAiCompatibleMtProvider.endpointUrl("https://api.deepseek.com/"))
        assertEquals("https://api.openai.com/v1/chat/completions", OpenAiCompatibleMtProvider.endpointUrl("https://api.openai.com/v1"))
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            OpenAiCompatibleMtProvider.endpointUrl("https://api.openai.com/v1/chat/completions"),
        )
        assertEquals("http://127.0.0.1:11434/v1/models", OpenAiCompatibleMtProvider.modelsUrl("http://127.0.0.1:11434/v1"))
        assertTrue(OpenAiCompatibleMtProvider.estimateMaxTokens(listOf(TranslationLine(1, "短"))) >= 256)
    }

    // ── CloudAiHttpClient ───────────────────────────────────────────────

    @Test
    fun httpClientPostsJsonAndSendsBearer() {
        TestHttpServer { req ->
            assertEquals("POST", req.method)
            assertEquals("/v1/chat/completions", req.path)
            assertEquals("Bearer sk-test", req.headers["authorization"])
            TestResponse(200, """{"ok":true}""")
        }.use { srv ->
            val client = CloudAiHttpClient(CloudHttpGate())
            val body = client.postJson("${srv.base}/v1/chat/completions", "sk-test", """{"x":1}""")
            assertEquals("""{"ok":true}""", body)
            assertEquals(1, srv.requests.size)
        }
    }

    @Test
    fun httpClientRejectsCleartextNonLoopbackByGate() {
        val client = CloudAiHttpClient(CloudHttpGate(CleartextMode.SECURE))
        val err = runCatching { client.postJson("http://192.168.1.50:11434/v1/chat/completions", "k", "{}") }.exceptionOrNull()
        assertTrue(err is CloudAiHttpException)
        assertTrue(err!!.message.orEmpty().contains("明文 HTTP"))
        // LAN 模式下私网 IP 放行（这里只验证不会在闸门被拦）
        assertTrue(CloudHttpGate(CleartextMode.LAN).isAllowed("http://192.168.1.50:11434/v1/chat/completions"))
    }

    @Test
    fun httpClientMaps429And401() {
        TestHttpServer { req ->
            if (req.path.contains("limit")) TestResponse(429, "slow down") else TestResponse(401, "bad key")
        }.use { srv ->
            val client = CloudAiHttpClient(CloudHttpGate())
            val e1 = runCatching { client.postJson("${srv.base}/limit", "k", "{}") }.exceptionOrNull() as CloudAiHttpException
            assertTrue(e1.retryable)
            assertEquals(429, e1.statusCode)
            val e2 = runCatching { client.postJson("${srv.base}/auth", "k", "{}") }.exceptionOrNull() as CloudAiHttpException
            assertTrue(e2.authError)
            assertFalse(e2.retryable)
        }
    }

    @Test
    fun httpClientRejectsOversizedResponse() {
        TestHttpServer { TestResponse(200, "x".repeat(500)) }.use { srv ->
            val client = CloudAiHttpClient(CloudHttpGate(), maxResponseBytes = 100)
            val err = runCatching { client.getJson("${srv.base}/models", "k") }.exceptionOrNull()
            assertTrue(err is CloudAiHttpException)
            assertTrue(err!!.message.orEmpty().contains("上限"))
        }
    }

    @Test
    fun httpClientRejectsRedirectOnPost() {
        TestHttpServer { TestResponse(302, "", headers = listOf("Location" to "http://127.0.0.1:1/evil")) }.use { srv ->
            val client = CloudAiHttpClient(CloudHttpGate())
            val err = runCatching { client.postJson("${srv.base}/v1/chat/completions", "k", "{}") }.exceptionOrNull()
            assertTrue(err is CloudAiHttpException)
            assertTrue(err!!.message.orEmpty().contains("重定向"))
        }
    }

    @Test
    fun httpClientRejectsHttpsToHttpRedirectForGet() {
        // 用回环 http 无法模拟 https→http，直接验证 gate 层与重定向逻辑：GET 302 到未授权非回环 HTTP 会被闸门拦
        TestHttpServer { TestResponse(302, "", headers = listOf("Location" to "http://192.168.1.99:11434/models")) }.use { srv ->
            val client = CloudAiHttpClient(CloudHttpGate(CleartextMode.SECURE))
            val err = runCatching { client.getJson("${srv.base}/models", "") }.exceptionOrNull()
            assertTrue(err is CloudAiHttpException)
            assertTrue(err!!.message.orEmpty().contains("明文 HTTP"))
        }
    }

    // ── OpenAiCompatibleMtProvider ─────────────────────────────────────

    @Test
    fun cloudProviderTranslatesAndAligns() = runBlocking {
        TestHttpServer { req ->
            assertTrue(req.body.contains("\"stream\":false"))
            assertTrue(req.body.contains("␟1␟おやすみ"))
            TestResponse(200, chatResponse("␟1␟晚安\n␟2␟明天见"))
        }.use { srv ->
            val provider = OpenAiCompatibleMtProvider(
                http = CloudAiHttpClient(CloudHttpGate()),
                baseUrl = "${srv.base}/v1",
                model = "test-model",
                apiKeyProvider = { "sk-abc" },
            )
            val out = provider.translateBatch(
                listOf(TranslationLine(1, "おやすみ"), TranslationLine(2, "また明日")),
                "ja", "zh-CN",
            )
            assertEquals(listOf(TranslationLine(1, "晚安"), TranslationLine(2, "明天见")), out)
            assertEquals("/v1/chat/completions", srv.requests[0].path)
        }
    }

    @Test
    fun cloudProviderRejectsMissingMarker() = runBlocking {
        TestHttpServer { TestResponse(200, chatResponse("抱歉，我无法翻译这段内容。")) }.use { srv ->
            val provider = OpenAiCompatibleMtProvider(
                CloudAiHttpClient(CloudHttpGate()), "${srv.base}/v1", "m", { "sk" },
            )
            val err = runCatching {
                provider.translateBatch(listOf(TranslationLine(1, "a"), TranslationLine(2, "b")), "ja", "zh-CN")
            }.exceptionOrNull()
            assertTrue(err is AlignmentException)
            assertTrue(err!!.message!!.contains("拒绝"))
        }
    }

    @Test
    fun cloudProviderRejectsTruncation() = runBlocking {
        TestHttpServer { TestResponse(200, chatResponse("␟1␟你好", finishReason = "length")) }.use { srv ->
            val provider = OpenAiCompatibleMtProvider(CloudAiHttpClient(CloudHttpGate()), "${srv.base}/v1", "m", { "sk" })
            val err = runCatching { provider.translateBatch(listOf(TranslationLine(1, "a")), "ja", "zh-CN") }.exceptionOrNull()
            assertTrue(err is AlignmentException)
            assertTrue(err!!.message!!.contains("截断"))
        }
    }

    @Test
    fun cloudProviderRejectsRefusalField() = runBlocking {
        TestHttpServer { TestResponse(200, chatResponse("", refusal = "I cannot help with that")) }.use { srv ->
            val provider = OpenAiCompatibleMtProvider(CloudAiHttpClient(CloudHttpGate()), "${srv.base}/v1", "m", { "sk" })
            val err = runCatching { provider.translateBatch(listOf(TranslationLine(1, "a")), "ja", "zh-CN") }.exceptionOrNull()
            assertTrue(err is AlignmentException)
            assertTrue(err!!.message!!.contains("审核"))
        }
    }

    @Test
    fun cloudProviderRequiresApiKey() = runBlocking {
        val provider = OpenAiCompatibleMtProvider(CloudAiHttpClient(CloudHttpGate()), "http://127.0.0.1:1/v1", "m", { null })
        val err = runCatching { provider.translateBatch(listOf(TranslationLine(1, "a")), "ja", "zh-CN") }.exceptionOrNull()
        assertTrue(err is CloudAiHttpException)
        assertTrue(err!!.message.orEmpty().contains("API Key"))
    }

    @Test
    fun cloudProviderRejectsMissingLine() = runBlocking {
        TestHttpServer { TestResponse(200, chatResponse("␟1␟你好")) }.use { srv ->
            val provider = OpenAiCompatibleMtProvider(CloudAiHttpClient(CloudHttpGate()), "${srv.base}/v1", "m", { "sk" })
            val err = runCatching {
                provider.translateBatch(listOf(TranslationLine(1, "a"), TranslationLine(2, "b")), "ja", "zh-CN")
            }.exceptionOrNull()
            assertTrue(err is AlignmentException)
            assertNotNull(err)
        }
    }
}
