package com.kiite.player.update

import com.kiite.player.data.UpdateInfo
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * 更新下载器端到端（JVM）：本地 HttpServer 扮演 Release 资产，
 * 覆盖整包校验、Range 续传、服务端忽略 Range 时从头覆盖、摘要不一致删包拒绝安装、
 * 缺校验信息拒绝下载、暂停保留 .part 再继续。
 */
class UpdateDownloaderTest {

    private lateinit var dir: File
    private lateinit var scope: CoroutineScope
    private val fixtures = mutableListOf<Fixture>()

    @Before
    fun setUp() {
        dir = File.createTempFile("kiite-upd", "").let {
            it.delete()
            it.mkdirs()
            it
        }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @After
    fun tearDown() {
        scope.cancel()
        fixtures.forEach { it.stop() }
        dir.deleteRecursively()
    }

    private fun fixture(
        payload: ByteArray,
        supportRange: Boolean = true,
        chunkSize: Int = 16 * 1024,
        delayMs: Long = 0L,
    ): Fixture = Fixture(payload, supportRange, chunkSize, delayMs).also { fixtures += it }

    private fun info(url: String, sha: String?, tag: String = "v2.7.0") = UpdateInfo(
        tag = tag,
        url = "https://example.com/releases",
        apkUrl = url,
        sha256 = sha,
    )

    private fun await(
        dl: UpdateDownloader,
        timeoutMs: Long = 8_000,
        pred: (UpdateDownloadState) -> Boolean,
    ): UpdateDownloadState {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val s = dl.state.value
            if (pred(s)) return s
            Thread.sleep(10)
        }
        fail("等待状态超时，当前状态=" + dl.state.value)
        throw AssertionError()
    }

    @Test
    fun downloadsVerifiesAndStoresApk() {
        val payload = ByteArray(300_000) { (it * 13 + 5).toByte() }
        val sha = UpdateCore.sha256Hex(payload)
        val fx = fixture(payload)
        val dl = UpdateDownloader(dir, scope, requireHttps = false)
        dl.start(info(fx.url, sha))

        val st = await(dl) { it is UpdateDownloadState.Verified } as UpdateDownloadState.Verified
        assertEquals("v2.7.0", st.tag)
        assertEquals(sha, st.sha256)
        assertEquals(payload.size.toLong(), st.sizeBytes)
        val apk = File(dir, "kiite-player-v2.7.0.apk")
        assertTrue(apk.isFile)
        assertEquals(apk.absolutePath, st.path)
        assertArrayEquals(payload, apk.readBytes())
        assertFalse(File(dir, "kiite-player-v2.7.0.apk.part").exists())
        assertEquals(1, fx.ranges.size)
        assertEquals("", fx.ranges[0])
    }

    @Test
    fun resumesFromPartialWithRange() {
        val payload = ByteArray(400_000) { (it * 7 + 1).toByte() }
        val sha = UpdateCore.sha256Hex(payload)
        val part = File(dir, "kiite-player-v2.7.0.apk.part")
        part.writeBytes(payload.copyOfRange(0, 150_000))
        val fx = fixture(payload)
        val dl = UpdateDownloader(dir, scope, requireHttps = false)
        dl.start(info(fx.url, sha))

        val st = await(dl) { it is UpdateDownloadState.Verified } as UpdateDownloadState.Verified
        assertEquals(payload.size.toLong(), st.sizeBytes)
        assertArrayEquals(payload, File(dir, "kiite-player-v2.7.0.apk").readBytes())
        assertEquals(listOf("bytes=150000-"), fx.ranges.toList())
    }

    @Test
    fun serverIgnoringRangeRestartsFromScratch() {
        val payload = ByteArray(260_000) { (it * 3 + 9).toByte() }
        val sha = UpdateCore.sha256Hex(payload)
        val part = File(dir, "kiite-player-v2.7.0.apk.part")
        part.writeBytes(payload.copyOfRange(0, 100_000))
        // 服务端不支持 Range：回 200 整包，客户端必须截断重写而不是接在半截后面
        val fx = fixture(payload, supportRange = false)
        val dl = UpdateDownloader(dir, scope, requireHttps = false)
        dl.start(info(fx.url, sha))

        await(dl) { it is UpdateDownloadState.Verified }
        assertArrayEquals(payload, File(dir, "kiite-player-v2.7.0.apk").readBytes())
        assertEquals(listOf("bytes=100000-"), fx.ranges.toList())
    }

    @Test
    fun shaMismatchDeletesFilesAndNeverVerifies() {
        val payload = ByteArray(180_000) { it.toByte() }
        val wrongSha = UpdateCore.sha256Hex("something else".toByteArray())
        val fx = fixture(payload)
        val dl = UpdateDownloader(dir, scope, requireHttps = false)
        dl.start(info(fx.url, wrongSha))

        val st = await(dl) { it is UpdateDownloadState.Failed } as UpdateDownloadState.Failed
        assertTrue(st.reason.contains("SHA-256"))
        assertFalse(File(dir, "kiite-player-v2.7.0.apk").exists())
        assertFalse(File(dir, "kiite-player-v2.7.0.apk.part").exists())
    }

    @Test
    fun refusesHttpUrlByDefault() {
        val dl = UpdateDownloader(dir, scope)
        val payload = ByteArray(16) { 1 }
        dl.start(info("http://example.invalid/app.apk", UpdateCore.sha256Hex(payload)))
        assertTrue(dl.state.value is UpdateDownloadState.Failed)
        assertFalse(File(dir, "kiite-player-v2.7.0.apk").exists())
    }

    @Test
    fun refusesMissingOrInvalidShaWithoutTouchingNetwork() {
        val fx = fixture(ByteArray(16) { 1 })
        val dl = UpdateDownloader(dir, scope, requireHttps = false)
        dl.start(info(fx.url, null))
        assertTrue(dl.state.value is UpdateDownloadState.Failed)
        dl.start(info(fx.url, "not-a-sha"))
        assertTrue(dl.state.value is UpdateDownloadState.Failed)
        assertTrue(fx.ranges.isEmpty())
    }

    @Test
    fun reusesExistingVerifiedApkWithoutNetwork() {
        val payload = ByteArray(50_000) { (it * 5).toByte() }
        val sha = UpdateCore.sha256Hex(payload)
        File(dir, "kiite-player-v2.7.0.apk").writeBytes(payload)
        val fx = fixture(payload)
        val dl = UpdateDownloader(dir, scope, requireHttps = false)
        dl.start(info(fx.url, sha))

        await(dl) { it is UpdateDownloadState.Verified }
        assertTrue(fx.ranges.isEmpty())
    }

    @Test
    fun existingApkWithWrongDigestIsReplaced() {
        val old = ByteArray(1000) { 7 }
        val payload = ByteArray(120_000) { (it * 11).toByte() }
        val sha = UpdateCore.sha256Hex(payload)
        File(dir, "kiite-player-v2.7.0.apk").writeBytes(old)
        val fx = fixture(payload)
        val dl = UpdateDownloader(dir, scope, requireHttps = false)
        dl.start(info(fx.url, sha))

        await(dl) { it is UpdateDownloadState.Verified }
        assertArrayEquals(payload, File(dir, "kiite-player-v2.7.0.apk").readBytes())
        assertEquals(1, fx.ranges.size)
    }

    @Test
    fun pauseKeepsPartAndResumeFinishes() {
        val payload = ByteArray(512_000) { (it * 17 + 3).toByte() }
        val sha = UpdateCore.sha256Hex(payload)
        val fx = fixture(payload, chunkSize = 16 * 1024, delayMs = 20L)
        val dl = UpdateDownloader(dir, scope, requireHttps = false)
        dl.start(info(fx.url, sha))

        await(dl) { it is UpdateDownloadState.Downloading && it.bytes > 0 }
        dl.cancel()
        val paused = await(dl, 2_000) { it is UpdateDownloadState.Paused } as UpdateDownloadState.Paused
        assertEquals("v2.7.0", paused.tag)
        val part = File(dir, "kiite-player-v2.7.0.apk.part")
        assertTrue(part.isFile)
        val kept = part.length()
        assertTrue("暂停后应保留已下载的部分（实际 $kept）", kept > 0 && kept < payload.size)

        dl.start(info(fx.url, sha))
        await(dl, 15_000) { it is UpdateDownloadState.Verified }
        assertArrayEquals(payload, File(dir, "kiite-player-v2.7.0.apk").readBytes())
        assertTrue(fx.ranges.size >= 2)
        assertTrue(fx.ranges[1].startsWith("bytes="))
    }

    // ---------------- 本地 HTTP 夹具 ----------------

    /**
     * 极简 HTTP/1.1 夹具：android.jar 的单元测试 classpath 里没有 jdk.httpserver，
     * 这里用 ServerSocket 直接说够用的那几条协议（GET、Range、Content-Length、Connection: close）。
     */
    private class Fixture(
        private val payload: ByteArray,
        private val supportRange: Boolean,
        private val chunkSize: Int,
        private val delayMs: Long,
    ) {
        val ranges: CopyOnWriteArrayList<String> = CopyOnWriteArrayList()
        private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        @Volatile
        private var running = true

        val url: String = "http://127.0.0.1:" + server.localPort + "/app.apk"

        init {
            Thread {
                while (running) {
                    try {
                        val sock = server.accept()
                        Thread { handle(sock) }.apply { isDaemon = true }.start()
                    } catch (_: IOException) {
                        // stop() 关闭 server
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }
        }

        private fun handle(sock: Socket) {
            try {
                sock.soTimeout = 5_000
                val inp = sock.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                inp.readLine() ?: return
                var range = ""
                while (true) {
                    val line = inp.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.lowercase().startsWith("range:")) range = line.substringAfter(":").trim()
                }
                ranges.add(range)
                var start = 0
                if (supportRange && range.startsWith("bytes=")) {
                    val n = range.removePrefix("bytes=").substringBefore("-").toIntOrNull()
                    if (n != null && n in 1 until payload.size) start = n
                }
                val len = payload.size - start
                val header = buildString {
                    if (start > 0) append("HTTP/1.1 206 Partial Content\r\n") else append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: application/octet-stream\r\n")
                    append("Content-Length: ").append(len).append("\r\n")
                    if (start > 0) {
                        append("Content-Range: bytes ").append(start).append("-")
                            .append(payload.size - 1).append("/").append(payload.size).append("\r\n")
                    }
                    append("Connection: close\r\n\r\n")
                }
                val out = sock.getOutputStream()
                out.write(header.toByteArray(Charsets.ISO_8859_1))
                var off = start
                while (off < payload.size) {
                    val n = minOf(chunkSize, payload.size - off)
                    out.write(payload, off, n)
                    out.flush()
                    off += n
                    if (delayMs > 0L) Thread.sleep(delayMs)
                }
            } catch (_: IOException) {
                // 客户端暂停/断开
            } finally {
                runCatching { sock.close() }
            }
        }

        fun stop() {
            running = false
            runCatching { server.close() }
        }
    }
}
