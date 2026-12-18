package com.kiite.player.transfer

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferProtocolTest {

    @Test
    fun safeRelativeRejectsTraversalAndAbsolutePaths() {
        assertEquals("RJ123/track 01.mp3", TransferProtocol.safeRelative("RJ123/track 01.mp3"))
        assertEquals("a/b/c.json", TransferProtocol.safeRelative("./a//b/./c.json"))
        assertEquals("a/b.txt", TransferProtocol.safeRelative("a\\b.txt"))
        assertNull(TransferProtocol.safeRelative("../etc/passwd"))
        assertNull(TransferProtocol.safeRelative("a/../../b"))
        assertNull(TransferProtocol.safeRelative("/data/data/x"))
        assertNull(TransferProtocol.safeRelative("C:/Windows/x"))
        assertNull(TransferProtocol.safeRelative(""))
        assertNull(TransferProtocol.safeRelative(".."))
        assertNull(TransferProtocol.safeRelative("a/\u0000b"))
    }

    @Test
    fun framesRoundTripAndRejectGarbageLength() {
        val out = ByteArrayOutputStream()
        TransferProtocol.writeFrame(out, "第一帧")
        TransferProtocol.writeFrame(out, "{\"ok\":true}")
        val input = ByteArrayInputStream(out.toByteArray())
        assertEquals("第一帧", TransferProtocol.readFrame(input))
        assertEquals("{\"ok\":true}", TransferProtocol.readFrame(input))
        assertNull(TransferProtocol.readFrame(input))

        // 长度超出上限的畸形帧必须直接失败，而不是试图分配内存
        val bad = ByteArrayOutputStream()
        val data = java.io.DataOutputStream(bad)
        data.writeInt(Integer.MAX_VALUE)
        var failed = false
        try {
            TransferProtocol.readFrame(ByteArrayInputStream(bad.toByteArray()))
        } catch (e: IOException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun beaconRoundTrip() {
        val text = TransferProtocol.encodeBeacon(
            TransferProtocol.Beacon(deviceName = "Pixel 9", port = 47821, appVersion = "9.9.9"),
        )
        val b = TransferProtocol.decodeBeacon(text)
        assertNotNull(b)
        assertEquals("Pixel 9", b!!.deviceName)
        assertEquals(47821, b.port)
        assertNull(TransferProtocol.decodeBeacon("hello"))
    }

    @Test
    fun codeIsAlwaysSixDigits() {
        repeat(200) {
            val code = TransferProtocol.randomCode()
            assertEquals(TransferProtocol.CODE_LENGTH, code.length)
            assertTrue(code.all { it.isDigit() })
        }
    }

    @Test
    fun serveAndReceiveCopiesLibraryAndAppData() = runBlocking {
        val tmp = File(System.getProperty("java.io.tmpdir"), "kiite-transfer-test-" + UUID.randomUUID())
        val oldRoot = File(tmp, "old-root").apply { mkdirs() }
        val oldFilesDir = File(tmp, "old-files").apply { mkdirs() }
        val newRoot = File(tmp, "new-root")
        val newFilesDir = File(tmp, "new-files").apply { mkdirs() }
        try {
            // 模拟旧机曲库：两首「音频」+ 子目录 + 一个不该被收集的隐藏文件
            File(oldRoot, "RJ000001").mkdirs()
            val t1 = File(oldRoot, "RJ000001/track01.txt").apply { writeText("hello asmr") }
            val t2 = File(oldRoot, "RJ000001/sub/track02.txt").apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(300_000) { (it % 251).toByte() })
            }
            File(oldRoot, ".hidden").writeText("skip me")
            // 整机存储当曲库时，顶层 Android/ 是别的应用的数据，不该跨机搬（隐藏项同理）
            File(oldRoot, "Android/data/other-app.bin").apply { parentFile?.mkdirs(); writeText("not a work") }
            val appData = File(oldFilesDir, "bookmarks.json").apply { writeText("{\"v\":1}") }

            val libraryFiles = TransferEngine.collectLibraryFiles(oldRoot)
            assertEquals(listOf(t1.name, t2.name).sorted(), libraryFiles.map { it.name }.sorted())
            assertTrue(libraryFiles.none { it.absolutePath.contains("Android") })
            val fileEntries = libraryFiles.map {
                TransferProtocol.Entry(TransferEngine.relativePath(oldRoot, it), it.length())
            }
            val appEntries = listOf(TransferProtocol.Entry("bookmarks.json", appData.length()))
            val manifest = TransferProtocol.Manifest(
                backupJson = "{\"format\":1}",
                deviceName = "OldPhone",
                appVersion = "test",
                files = fileEntries,
                appData = appEntries,
                totalBytes = fileEntries.sumOf { it.size } + appEntries.sumOf { it.size },
            )
            assertEquals(2, manifest.files.size)
            assertEquals(1, manifest.appData.size)
            val payload = TransferPayload(manifest, libraryFiles, listOf(appData))

            val port = 47921
            val code = "654321"
            val server = launch(Dispatchers.Default) {
                TransferEngine.serve(payload = payload, code = code, port = port)
            }
            delay(400)

            val result = TransferEngine.receive(
                host = "127.0.0.1",
                port = port,
                code = code,
                deviceName = "NewPhone",
                libraryRoot = newRoot,
                filesDir = newFilesDir,
                onProgress = {},
            )
            server.join()

            assertEquals("OldPhone", result.manifest.deviceName)
            assertEquals("hello asmr", File(newRoot, "RJ000001/track01.txt").readText())
            assertTrue(File(newRoot, "RJ000001/sub/track02.txt").readBytes().contentEquals(t2.readBytes()))
            assertEquals("{\"v\":1}", File(newFilesDir, "bookmarks.json").readText())
            assertTrue(!File(newRoot, ".hidden").exists())
            assertEquals(3, result.filesWritten)

            // 再收一次：同名同大小文件应全部跳过
            val server2 = launch(Dispatchers.Default) {
                TransferEngine.serve(payload = payload, code = code, port = port)
            }
            delay(400)
            val again = TransferEngine.receive(
                host = "127.0.0.1",
                port = port,
                code = code,
                deviceName = "NewPhone",
                libraryRoot = newRoot,
                filesDir = newFilesDir,
                onProgress = {},
            )
            server2.join()
            assertEquals(0, again.filesWritten)
            assertEquals(3, again.skippedFiles)
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun wrongCodeIsRejectedAndServerKeepsWaiting() = runBlocking {
        val tmp = File(System.getProperty("java.io.tmpdir"), "kiite-transfer-code-" + UUID.randomUUID())
        val newRoot = File(tmp, "root").apply { mkdirs() }
        val newFilesDir = File(tmp, "files").apply { mkdirs() }
        try {
            val manifest = TransferProtocol.Manifest(
                deviceName = "OldPhone",
                backupJson = "{}",
            )
            val port = 47922
            val server = launch(Dispatchers.Default) {
                TransferEngine.serve(
                    payload = TransferPayload(manifest, emptyList(), emptyList()),
                    code = "111111",
                    port = port,
                )
            }
            delay(400)
            var message = ""
            try {
                TransferEngine.receive(
                    host = "127.0.0.1",
                    port = port,
                    code = "222222",
                    deviceName = "NewPhone",
                    libraryRoot = newRoot,
                    filesDir = newFilesDir,
                    onProgress = {},
                )
            } catch (e: IOException) {
                message = e.message.orEmpty()
            }
            assertTrue("应提示配对码不正确，实际：$message", message.contains("配对码"))
            // 配对码错了之后服务器还在等，换正确的码能连上
            val ok = TransferEngine.receive(
                host = "127.0.0.1",
                port = port,
                code = "111111",
                deviceName = "NewPhone",
                libraryRoot = newRoot,
                filesDir = newFilesDir,
                onProgress = {},
            )
            server.join()
            assertEquals("OldPhone", ok.manifest.deviceName)
        } finally {
            tmp.deleteRecursively()
        }
    }
}
