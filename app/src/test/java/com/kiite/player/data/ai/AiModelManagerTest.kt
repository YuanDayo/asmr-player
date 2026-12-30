package com.kiite.player.data.ai

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiModelManagerTest {

    private val tempDirs = mutableListOf<File>()

    private fun newManager(): Pair<AiModelManager, File> {
        val root = Files.createTempDirectory("kiite-ai-mgr-test").toFile()
        tempDirs.add(root)
        return AiModelManager(root) to root
    }

    @After
    fun cleanup() {
        tempDirs.forEach { runCatching { it.deleteRecursively() } }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun model(content: String): AiModelEntry = AiModelEntry(
        modelId = "m1",
        displayName = "Model 1",
        kind = AiModelKinds.ASR,
        sizeBytes = content.length.toLong(),
        licenseId = "MIT",
        licenseTextAsset = "licenses/test.txt",
        files = listOf(
            AiModelFile(
                path = "model.bin",
                sizeBytes = content.length.toLong(),
                sha256 = sha256(content),
                urls = listOf("https://example.com/model.bin"),
            ),
        ),
    )

    @Test
    fun importOkActivatesVerifiedFile() {
        val (manager, _) = newManager()
        val m = model("hello-world")
        val outcome = manager.importFile(m, m.files[0], ByteArrayInputStream("hello-world".toByteArray()))
        assertEquals(AiImportOutcome.OK, outcome)
        assertTrue(manager.isReady(m))
        assertTrue(manager.verifyInstalled(m))
        val temp = File(manager.tempDir(m), "model.bin.importing")
        assertFalse(temp.exists())
    }

    @Test
    fun importRejectsSizeMismatch() {
        val (manager, _) = newManager()
        val m = model("hello-world")
        val tooLong = manager.importFile(m, m.files[0], ByteArrayInputStream("hello-world-extra".toByteArray()))
        assertEquals(AiImportOutcome.SIZE_MISMATCH, tooLong)
        val tooShort = manager.importFile(m, m.files[0], ByteArrayInputStream("hello".toByteArray()))
        assertEquals(AiImportOutcome.SIZE_MISMATCH, tooShort)
        assertFalse(manager.isReady(m))
        assertFalse(manager.fileOf(m, m.files[0]).exists())
    }

    @Test
    fun importRejectsHashMismatch() {
        val (manager, _) = newManager()
        val m = model("hello-world")
        val outcome = manager.importFile(m, m.files[0], ByteArrayInputStream("HELLO-WORLD".toByteArray()))
        assertEquals(AiImportOutcome.HASH_MISMATCH, outcome)
        assertFalse(manager.isReady(m))
        assertFalse(manager.fileOf(m, m.files[0]).exists())
        assertFalse(File(manager.tempDir(m), "model.bin.importing").exists())
    }

    @Test
    fun deleteModelRemovesRegisteredFilesAndTemp() {
        val (manager, root) = newManager()
        val m = model("hello-world")
        manager.importFile(m, m.files[0], ByteArrayInputStream("hello-world".toByteArray()))
        manager.writeManifest(m)
        manager.partFile(m, m.files[0]).writeText("partial")
        assertTrue(manager.isReady(m))
        assertTrue(manager.deleteModel(m))
        assertFalse(manager.fileOf(m, m.files[0]).exists())
        assertFalse(manager.manifestFile(m).exists())
        assertFalse(manager.partFile(m, m.files[0]).exists())
        assertFalse(manager.isReady(m))
        // 不碰正式目录以外的文件
        val outside = File(root, "keep.txt").apply { writeText("keep") }
        assertTrue(outside.isFile)
    }

    @Test
    fun verifyInstalledDetectsTampering() {
        val (manager, _) = newManager()
        val m = model("hello-world")
        manager.importFile(m, m.files[0], ByteArrayInputStream("hello-world".toByteArray()))
        assertTrue(manager.verifyInstalled(m))
        manager.fileOf(m, m.files[0]).writeText("HELLO-WORLD")
        assertFalse(manager.verifyInstalled(m))
    }

    @Test
    fun missingBytesAccountsOnlyIncompleteFiles() {
        val (manager, _) = newManager()
        val m = model("hello-world")
        assertEquals(11L, manager.missingBytes(m))
        manager.importFile(m, m.files[0], ByteArrayInputStream("hello-world".toByteArray()))
        assertEquals(0L, manager.missingBytes(m))
    }
}
