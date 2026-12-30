package com.kiite.player.data.ai

import com.kiite.player.data.TestHttpServer
import com.kiite.player.data.TestResponse
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiModelDownloaderTest {

    private val tempDirs = mutableListOf<File>()

    private fun newRoot(): File {
        val dir = Files.createTempDirectory("kiite-ai-model-test").toFile()
        tempDirs.add(dir)
        return dir
    }

    @After
    fun cleanup() {
        tempDirs.forEach { runCatching { it.deleteRecursively() } }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun catalogOf(urls: List<String>, content: String, declareSize: Long = content.length.toLong()): AiModelCatalog =
        AiModelCatalog(
            schemaVersion = 1,
            models = listOf(
                AiModelEntry(
                    modelId = "m1",
                    displayName = "Model 1",
                    kind = AiModelKinds.ASR,
                    sizeBytes = declareSize,
                    licenseId = "MIT",
                    licenseTextAsset = "licenses/test.txt",
                    files = listOf(
                        AiModelFile(
                            path = "model.bin",
                            sizeBytes = declareSize,
                            sha256 = sha256(content),
                            urls = urls,
                        ),
                    ),
                ),
            ),
        )

    @Test
    fun downloadsAndActivatesVerifiedFile() {
        val content = "hello-model-payload-0123456789"
        TestHttpServer { TestResponse(200, content) }.use { srv ->
            val root = newRoot()
            val manager = AiModelManager(root)
            val catalog = catalogOf(listOf("${srv.base}/model.bin"), content)
            runBlocking {
                val downloader = AiModelDownloader(catalog, manager, this, requireHttps = false, spaceCheck = { _, _ -> true })
                downloader.start("m1")
                val state = withTimeout(5_000) {
                    downloader.states.first { it["m1"] is AiDownloadState.Done || it["m1"] is AiDownloadState.Failed }["m1"]
                }
                assertTrue("应下载成功，实际 $state", state is AiDownloadState.Done)
            }
            val final = File(root, "m1/model.bin")
            assertTrue(final.isFile)
            assertEquals(content, final.readText())
            assertTrue(manager.isReady(catalog.require("m1")))
            assertTrue(manager.verifyInstalled(catalog.require("m1")))
            assertEquals(1, srv.requests.size)
            assertEquals("/model.bin", srv.requests[0].path)
            // 临时 .part 已被移走，正式目录写入 manifest
            assertFalse(manager.partFile(catalog.require("m1"), catalog.require("m1").files[0]).exists())
            assertTrue(manager.readManifest(catalog.require("m1")) != null)
        }
    }

    @Test
    fun resumesFromPartialPartWith206() {
        val content = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        TestHttpServer { req ->
            val range = req.headers["range"]
            if (range != null && range.startsWith("bytes=")) {
                val start = range.removePrefix("bytes=").substringBefore("-").toInt()
                TestResponse(
                    status = 206,
                    body = content.substring(start),
                    headers = listOf("Content-Range" to "bytes $start-${content.length - 1}/${content.length}"),
                )
            } else {
                TestResponse(200, content)
            }
        }.use { srv ->
            val root = newRoot()
            val manager = AiModelManager(root)
            val catalog = catalogOf(listOf("${srv.base}/model.bin"), content)
            val model = catalog.require("m1")
            val file = model.files[0]
            manager.ensureDirs(model)
            manager.partFile(model, file).writeText(content.substring(0, 20))

            runBlocking {
                val downloader = AiModelDownloader(catalog, manager, this, requireHttps = false, spaceCheck = { _, _ -> true })
                downloader.start("m1")
                val state = withTimeout(5_000) {
                    downloader.states.first { it["m1"] is AiDownloadState.Done || it["m1"] is AiDownloadState.Failed }["m1"]
                }
                assertTrue("应续传成功，实际 $state", state is AiDownloadState.Done)
            }
            assertEquals(1, srv.requests.size)
            assertEquals("bytes=20-", srv.requests[0].headers["range"])
            assertEquals(content, manager.fileOf(model, file).readText())
        }
    }

    @Test
    fun serverIgnoringRangeReturns200RestartsFromScratch() {
        val content = "the-server-ignores-range-and-sends-everything"
        TestHttpServer { TestResponse(200, content) }.use { srv ->
            val root = newRoot()
            val manager = AiModelManager(root)
            val catalog = catalogOf(listOf("${srv.base}/model.bin"), content)
            val model = catalog.require("m1")
            val file = model.files[0]
            manager.ensureDirs(model)
            manager.partFile(model, file).writeText("stale-partial-bytes")

            runBlocking {
                val downloader = AiModelDownloader(catalog, manager, this, requireHttps = false, spaceCheck = { _, _ -> true })
                downloader.start("m1")
                val state = withTimeout(5_000) {
                    downloader.states.first { it["m1"] is AiDownloadState.Done || it["m1"] is AiDownloadState.Failed }["m1"]
                }
                assertTrue("应成功，实际 $state", state is AiDownloadState.Done)
            }
            assertEquals(content, manager.fileOf(model, file).readText())
        }
    }

    @Test
    fun hashMismatchIsRejectedAndNotActivated() {
        val declared = "expected-content-1234567890"
        val served = "tampered-content-1234567890"
        assertEquals(declared.length, served.length)
        TestHttpServer { TestResponse(200, served) }.use { srv ->
            val root = newRoot()
            val manager = AiModelManager(root)
            val catalog = catalogOf(listOf("${srv.base}/model.bin"), declared)
            runBlocking {
                val downloader = AiModelDownloader(catalog, manager, this, requireHttps = false, spaceCheck = { _, _ -> true })
                downloader.start("m1")
                val state = withTimeout(5_000) {
                    downloader.states.first { it["m1"] is AiDownloadState.Done || it["m1"] is AiDownloadState.Failed }["m1"]
                }
                assertTrue("应校验失败，实际 $state", state is AiDownloadState.Failed)
                assertTrue((state as AiDownloadState.Failed).reason.contains("SHA-256"))
            }
            val model = catalog.require("m1")
            assertFalse("篡改文件不得进入正式目录", manager.fileOf(model, model.files[0]).exists())
            assertFalse("校验失败应删除 .part", manager.partFile(model, model.files[0]).exists())
            assertFalse(manager.isReady(model))
        }
    }

    @Test
    fun fallsBackToNextUrlWhenFirstFails() {
        val content = "fallback-works-fine"
        TestHttpServer { req ->
            if (req.path == "/missing") TestResponse(404, "nope") else TestResponse(200, content)
        }.use { srv ->
            val root = newRoot()
            val manager = AiModelManager(root)
            val catalog = catalogOf(listOf("${srv.base}/missing", "${srv.base}/ok"), content)
            runBlocking {
                val downloader = AiModelDownloader(catalog, manager, this, requireHttps = false, spaceCheck = { _, _ -> true })
                downloader.start("m1")
                val state = withTimeout(5_000) {
                    downloader.states.first { it["m1"] is AiDownloadState.Done || it["m1"] is AiDownloadState.Failed }["m1"]
                }
                assertTrue("第二个源应成功，实际 $state", state is AiDownloadState.Done)
            }
            assertEquals(content, File(root, "m1/model.bin").readText())
            assertEquals(listOf("/missing", "/ok"), srv.requests.map { it.path })
        }
    }

    @Test
    fun sizeMismatchFailsWithoutTouchingFormalDir() {
        val content = "short"
        TestHttpServer { TestResponse(200, content) }.use { srv ->
            val root = newRoot()
            val manager = AiModelManager(root)
            val catalog = catalogOf(listOf("${srv.base}/model.bin"), content, declareSize = content.length + 5L)
            runBlocking {
                val downloader = AiModelDownloader(catalog, manager, this, requireHttps = false, spaceCheck = { _, _ -> true })
                downloader.start("m1")
                val state = withTimeout(5_000) {
                    downloader.states.first { it["m1"] is AiDownloadState.Done || it["m1"] is AiDownloadState.Failed }["m1"]
                }
                assertTrue("大小不符应失败，实际 $state", state is AiDownloadState.Failed)
                assertTrue((state as AiDownloadState.Failed).reason.contains("大小不符"))
            }
            val model = catalog.require("m1")
            assertFalse(manager.fileOf(model, model.files[0]).exists())
        }
    }

    @Test
    fun rejectsHttpWhenHttpsRequired() {
        TestHttpServer { TestResponse(200, "data") }.use { srv ->
            val root = newRoot()
            val manager = AiModelManager(root)
            val catalog = catalogOf(listOf("${srv.base}/model.bin"), "data")
            runBlocking {
                // requireHttps 默认 true，但目录里是 http URL（单测构造绕过 parse 校验）
                val downloader = AiModelDownloader(catalog, manager, this, spaceCheck = { _, _ -> true })
                downloader.start("m1")
                val state = withTimeout(5_000) {
                    downloader.states.first { it["m1"] is AiDownloadState.Done || it["m1"] is AiDownloadState.Failed }["m1"]
                }
                assertTrue("明文 HTTP 应被拒绝，实际 $state", state is AiDownloadState.Failed)
                assertTrue((state as AiDownloadState.Failed).reason.contains("HTTPS"))
            }
            assertTrue(srv.requests.isEmpty())
        }
    }

    @Test
    fun emitsSpaceFailureWhenCheckRejects() {
        val content = "needsspace"
        TestHttpServer { TestResponse(200, content) }.use { srv ->
            val root = newRoot()
            val manager = AiModelManager(root)
            val catalog = catalogOf(listOf("${srv.base}/model.bin"), content)
            runBlocking {
                val downloader = AiModelDownloader(catalog, manager, this, requireHttps = false, spaceCheck = { _, _ -> false })
                downloader.start("m1")
                val state = withTimeout(5_000) {
                    downloader.states.first { it["m1"] is AiDownloadState.Done || it["m1"] is AiDownloadState.Failed }["m1"]
                }
                assertTrue(state is AiDownloadState.Failed)
                assertTrue((state as AiDownloadState.Failed).reason.contains("存储空间不足"))
            }
            assertTrue(srv.requests.isEmpty())
        }
    }

}
