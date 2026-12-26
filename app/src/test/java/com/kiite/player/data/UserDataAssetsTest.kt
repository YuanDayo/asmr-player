package com.kiite.player.data

import java.io.File
import java.util.Base64
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A2：统一数据资产清单、备份 / 换机范围、二进制资产往返与旧路径重写。 */
class UserDataAssetsTest {

    private fun tmpDir(prefix: String): File {
        val dir = File(System.getProperty("java.io.tmpdir"), "kiite-" + prefix + "-" + UUID.randomUUID())
        dir.mkdirs()
        return dir
    }

    @Test
    fun `资产清单无重复且备份与换机白名单从同一来源派生`() {
        val paths = UserDataAssets.ASSETS.map { it.path }
        assertEquals(paths.size, paths.toSet().size)
        assertTrue(UserDataAssets.ASSETS.all { it.label.isNotBlank() })
        assertTrue(UserDataAssets.ASSETS.any { it.isDirectory && it.path.endsWith("/") })

        val derivedFiles = UserDataAssets.ASSETS
            .filter { it.backup && !it.isDirectory && it.kind == UserDataAssets.Kind.APP_DATA }
            .map { AppDataAssets.Spec(it.path, it.label) }
        assertEquals(derivedFiles, AppDataAssets.FILES)
        assertTrue(derivedFiles.any { it.name == "cloud-local-favorites.json" })
        assertTrue(derivedFiles.any { it.name == "cloud-play-queue.json" })

        for (asset in UserDataAssets.ASSETS) {
            val probe = if (asset.isDirectory) asset.path + "sample.bin" else asset.path
            if (asset.backup) {
                assertTrue(asset.path, AppDataAssets.allowed(probe))
            }
            if (asset.transfer) {
                assertTrue(asset.path, UserDataAssets.isTransferPath(probe))
            }
        }
        // 不进入任何白名单的敏感 / 缓存文件
        assertFalse(UserDataAssets.isBackupPath("asmr-account-credentials.enc"))
        assertFalse(UserDataAssets.isTransferPath("asmr-account-credentials.enc"))
        assertFalse(UserDataAssets.isBackupPath("cloud-favorites-cache.json"))
        assertFalse(UserDataAssets.isBackupPath("app-log.txt"))
        // 目录型资产按前缀匹配，拒绝目录穿越
        assertTrue(UserDataAssets.isBackupPath("custom-covers/abc.jpg"))
        assertTrue(UserDataAssets.isTransferPath("imported-scripts/a.txt"))
        assertFalse(UserDataAssets.isBackupPath("custom-covers/../evil.txt"))
        assertFalse(UserDataAssets.isBackupPath("../custom-covers.json"))
        assertFalse(UserDataAssets.isBackupPath("/custom-covers.json"))
    }

    @Test
    fun `换机清单包含云端本地收藏与云端队列及二进制目录`() {
        for (path in listOf(
            "cloud-local-favorites.json",
            "cloud-play-queue.json",
            "custom-background.img",
            "custom-covers/",
            "imported-scripts/",
            "avatar.jpg",
            "dlsite-purchases.json",
        )) {
            val asset = UserDataAssets.ASSETS.firstOrNull { it.path == path }
            assertTrue("缺少换机资产：" + path, asset != null && asset.transfer)
        }
        assertTrue(UserDataAssets.ASSETS.first { it.path == "dlsite-cookies.json" }.credential)
    }

    @Test
    fun `采集备份包含自定义封面背景与导入台本并超限提示`() {
        val dir = tmpDir("assets-collect")
        try {
            File(dir, "history.json").writeText("{\"records\":[]}")
            File(dir, "custom-covers").mkdirs()
            val cover = byteArrayOf(1, 2, 3, 4, 5)
            File(dir, "custom-covers/a.jpg").writeBytes(cover)
            File(dir, "custom-background.img").writeBytes(byteArrayOf(7, 8, 9))
            File(dir, "imported-scripts").mkdirs()
            File(dir, "imported-scripts/脚本.txt").writeText("台本内容")
            File(dir, "custom-covers/huge.jpg").writeBytes(ByteArray(64) { 1 })

            val collected = AppDataAssets.collectForBackup(
                dir,
                maxBinaryFileBytes = 32,
                maxBinaryTotalBytes = 1024,
            )
            assertEquals("{\"records\":[]}", collected.appData["history.json"])
            assertEquals(
                Base64.getEncoder().encodeToString(cover),
                collected.appData["custom-covers/a.jpg"],
            )
            assertTrue(collected.appData.containsKey("custom-background.img"))
            assertTrue(collected.appData.containsKey("imported-scripts/脚本.txt"))
            assertFalse(collected.appData.containsKey("custom-covers/huge.jpg"))
            assertTrue(collected.warnings.any { it.contains("huge.jpg") })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `导出到另一目录恢复后二进制资产逐字节一致`() {
        val src = tmpDir("assets-src")
        val dst = tmpDir("assets-dst")
        try {
            File(src, "history.json").writeText("{\"records\":[1]}")
            File(src, "custom-covers").mkdirs()
            val cover = byteArrayOf(10, 20, 30, 40)
            File(src, "custom-covers/abc.png").writeBytes(cover)
            val bg = byteArrayOf(99, 98, 97)
            File(src, "custom-background.img").writeBytes(bg)
            File(src, "imported-scripts").mkdirs()
            File(src, "imported-scripts/s.txt").writeText("脚本")

            val collected = AppDataAssets.collectForBackup(src)
            val backup = BackupStore.buildV2(
                exportedAt = 1L,
                appVersion = "test",
                settings = AppSettings(),
                avatarBase64 = null,
                dlsiteCookies = emptyMap(),
                includesCredentials = false,
                dlsitePurchases = emptyList(),
                works = emptyList(),
                appData = collected.appData,
                warnings = collected.warnings,
            )
            val validation = BackupStore.validate(backup)
            assertTrue(validation.errors.toString(), validation.compatible)
            assertFalse(validation.warnings.contains("清单包含不支持的数据文件：custom-covers/abc.png"))

            val plan = BackupRestore.plan(backup, dst, RestoreMode.MERGE)
            val result = BackupRestore.applyAppData(backup, dst, plan)
            assertTrue(result.error ?: "", result.ok)
            assertTrue(File(dst, "custom-covers/abc.png").readBytes().contentEquals(cover))
            assertTrue(File(dst, "custom-background.img").readBytes().contentEquals(bg))
            assertEquals("脚本", File(dst, "imported-scripts/s.txt").readText())
            assertEquals("{\"records\":[1]}", File(dst, "history.json").readText())

            // 覆盖恢复被改坏的二进制内容应无法通过校验
            val tampered = backup.copy(appData = backup.appData + ("custom-covers/abc.png" to "AAAA"))
            assertFalse(BackupStore.validate(tampered).compatible)
        } finally {
            src.deleteRecursively()
            dst.deleteRecursively()
        }
    }

    @Test
    fun `恢复自定义封面映射后旧路径重写为新目录并可用`() {
        val oldFiles = "/data/old/files"
        val newFiles = tmpDir("assets-rewrite")
        try {
            File(newFiles, "custom-covers").mkdirs()
            File(newFiles, "custom-covers/abc.png").writeBytes(byteArrayOf(1))
            val oldCover = oldFiles + "/custom-covers/abc.png"
            val mixed = """{"code:RJ001":"$oldCover","code:RJ002":"/nowhere/files/custom-covers/missing.png"}"""
            val result = UserDataPaths.rewriteJsonText(
                mixed,
                PathRewriteContext(newFilesDir = newFiles.absolutePath),
            )
            val obj = kotlinx.serialization.json.Json.parseToJsonElement(result.text)
                as kotlinx.serialization.json.JsonObject
            val mapped = (obj["code:RJ001"] as kotlinx.serialization.json.JsonPrimitive).content
            assertEquals(File(newFiles, "custom-covers/abc.png").absolutePath, mapped)
            assertTrue(File(mapped).isFile)
            assertEquals(1, result.unmapped.size)
            // 无法映射的记录保留
            assertEquals(
                "/nowhere/files/custom-covers/missing.png",
                (obj["code:RJ002"] as kotlinx.serialization.json.JsonPrimitive).content,
            )
        } finally {
            newFiles.deleteRecursively()
        }
    }

    @Test
    fun `手动台本与曲库路径随曲库根目录重写`() {
        val ctx = PathRewriteContext(
            oldRoot = "/storage/emulated/0/OldLib",
            newRoot = "/storage/emulated/0/NewLib",
            newFilesDir = "/data/user/0/com.kiite.player/files",
        )
        val text = """{"links":{"/storage/emulated/0/OldLib/RJ001/01.mp3":"/data/user/0/com.kiite.player/files/imported-scripts/s.txt"}}"""
        val result = UserDataPaths.rewriteJsonText(text, ctx)
        assertTrue(result.unmapped.isEmpty())
        assertTrue(result.text.contains("/storage/emulated/0/NewLib/RJ001/01.mp3"))
        assertTrue(result.text.contains("/data/user/0/com.kiite.player/files/imported-scripts/s.txt"))
    }

    @Test
    fun `恢复计划对写入的路径数据执行重写并回报无法映射项`() {
        val dir = tmpDir("assets-apply-rewrite")
        try {
            val oldRoot = "/storage/old-lib"
            val newRoot = "/storage/new-lib"
            val oldCoverDir = "/data/old/files"
            File(dir, "custom-covers").mkdirs()
            File(dir, "custom-covers/a.jpg").writeBytes(byteArrayOf(5))
            val covers = """{"code:RJ1":"$oldCoverDir/custom-covers/a.jpg"}"""
            val links = """{"links":{"$oldRoot/RJ1/track.mp3":"/unmapped/script.txt"}}"""
            val backup = BackupStore.buildV2(
                exportedAt = 1L,
                appVersion = "test",
                settings = AppSettings(rootPath = oldRoot),
                avatarBase64 = null,
                dlsiteCookies = emptyMap(),
                includesCredentials = false,
                dlsitePurchases = emptyList(),
                works = emptyList(),
                appData = mapOf(
                    "custom-covers/a.jpg" to Base64.getEncoder().encodeToString(byteArrayOf(5)),
                    "custom-covers.json" to covers,
                    "manual-links.json" to links,
                ),
            )
            val plan = BackupRestore.plan(backup, dir, RestoreMode.MERGE)
            val ctx = PathRewriteContext(oldRoot = oldRoot, newRoot = newRoot, newFilesDir = dir.absolutePath)
            val result = BackupRestore.applyAppData(backup, dir, plan, ctx)
            assertTrue(result.error ?: "", result.ok)
            val coverObj = kotlinx.serialization.json.Json.parseToJsonElement(
                File(dir, "custom-covers.json").readText(),
            ) as kotlinx.serialization.json.JsonObject
            assertEquals(
                File(dir, "custom-covers/a.jpg").absolutePath,
                (coverObj["code:RJ1"] as kotlinx.serialization.json.JsonPrimitive).content,
            )
            val linksObj = kotlinx.serialization.json.Json.parseToJsonElement(
                File(dir, "manual-links.json").readText(),
            ) as kotlinx.serialization.json.JsonObject
            val linkMap = linksObj["links"] as kotlinx.serialization.json.JsonObject
            assertEquals(
                "/unmapped/script.txt",
                (linkMap["$newRoot/RJ1/track.mp3"] as kotlinx.serialization.json.JsonPrimitive).content,
            )
            assertTrue(result.warnings.any { it.contains("无法自动重写") })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `设置里的自定义背景与播放路径随目录重写`() {
        val ctx = PathRewriteContext(
            oldRoot = "/old/lib",
            newRoot = "/new/lib",
            newFilesDir = "/data/new/files",
        )
        val settings = AppSettings(
            rootPath = "/new/lib",
            backgroundImage = "/old/lib/custom-background.img",
            lastTrackPath = "/old/lib/RJ1/a.mp3",
            playQueue = "/old/lib/RJ1/a.mp3\n/old/lib/RJ1/b.mp3",
            playQueueCurrent = "/old/lib/RJ1/b.mp3",
        )
        val out = UserDataPaths.rewriteSettings(settings, ctx)
        assertEquals("/new/lib/RJ1/a.mp3", out.lastTrackPath)
        assertEquals("/new/lib/RJ1/a.mp3\n/new/lib/RJ1/b.mp3", out.playQueue)
        assertEquals("/new/lib/RJ1/b.mp3", out.playQueueCurrent)
    }
}
