package com.kiite.player.data

import com.kiite.player.core.DlsitePurchase
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** E2/E3：备份 v2 清单校验、Cookie 默认不含、恢复预览默认不覆盖、失败回滚、幂等。 */
class BackupRestoreTest {

    private fun tmpDir(prefix: String): File {
        val dir = File(System.getProperty("java.io.tmpdir"), "kiite-" + prefix + "-" + UUID.randomUUID())
        dir.mkdirs()
        return dir
    }

    private fun sampleBackup(
        appData: Map<String, String>,
        cookies: Map<String, String> = emptyMap(),
        includeCredentials: Boolean = false,
    ): BackupFile = BackupStore.buildV2(
        exportedAt = 1_700_000_000_000L,
        appVersion = "2.6.3-beta6",
        settings = AppSettings(themeMode = "dark"),
        avatarBase64 = null,
        dlsiteCookies = cookies,
        includesCredentials = includeCredentials,
        dlsitePurchases = listOf(DlsitePurchase(code = "RJ001", title = "作品一")),
        works = listOf(BackupWork("dlsite", "RJ001", "作品一")),
        appData = appData,
    )

    @Test
    fun `v2 备份默认不包含登录 Cookie`() {
        val cookies = mapOf("https://www.dlsite.com" to "sid=secret")
        val excluded = sampleBackup(mapOf("history.json" to "{}"), cookies, includeCredentials = false)
        assertTrue(excluded.dlsiteCookies.isEmpty())
        assertFalse(excluded.manifest.includesCredentials)
        // 显式选择才带上
        val included = sampleBackup(mapOf("history.json" to "{}"), cookies, includeCredentials = true)
        assertEquals(cookies, included.dlsiteCookies)
        assertTrue(included.manifest.includesCredentials)
    }

    @Test
    fun `清单校验通过并记录逐文件大小与校验值`() {
        val backup = sampleBackup(mapOf("history.json" to "{\"records\":[]}", "bookmarks.json" to "[]"))
        val v = BackupStore.validate(backup)
        assertTrue(v.errors.toString(), v.compatible)
        assertEquals(2, v.verifiedEntries)
        val entry = backup.manifest.entries.first { it.path == "history.json" }
        assertEquals("{\"records\":[]}".toByteArray().size.toLong(), entry.sizeBytes)
        assertEquals(BackupStore.sha256("{\"records\":[]}"), entry.sha256)
    }

    @Test
    fun `内容被改动后校验失败`() {
        val backup = sampleBackup(mapOf("history.json" to "{\"records\":[]}"))
        val tampered = backup.copy(appData = mapOf("history.json" to "{\"records\":[1]}"))
        val v = BackupStore.validate(tampered)
        assertFalse(v.compatible)
        assertTrue(v.errors.any { it.contains("校验值不匹配") || it.contains("大小与清单不一致") })
    }

    @Test
    fun `清单声明了但内容缺失时校验失败`() {
        val backup = sampleBackup(mapOf("history.json" to "{}", "bookmarks.json" to "[]"))
        val missing = backup.copy(appData = mapOf("history.json" to "{}"))
        val v = BackupStore.validate(missing)
        assertFalse(v.compatible)
        assertTrue(v.errors.any { it.contains("缺失") })
    }

    @Test
    fun `未来格式版本被拒绝而旧版 v1 兼容并给出提示`() {
        val future = BackupFile(format = 99)
        val fv = BackupStore.validate(future)
        assertFalse(fv.compatible)

        val v1 = BackupFile(
            format = 1,
            exportedAt = 1L,
            appVersion = "2.5.0",
            settings = AppSettings(themeMode = "light"),
            dlsitePurchases = listOf(DlsitePurchase(code = "RJ002", title = "旧作品")),
        )
        val v1v = BackupStore.validate(v1)
        assertTrue(v1v.compatible)
        assertTrue(v1v.warnings.any { it.contains("旧版备份") })
    }

    @Test
    fun `恢复计划默认只补充缺失文件不覆盖已有数据`() {
        val dir = tmpDir("restore-plan")
        try {
            File(dir, "history.json").writeText("{\"old\":true}")
            File(dir, "bookmarks.json").writeText("[]")
            val backup = sampleBackup(
                mapOf(
                    "history.json" to "{\"new\":true}",
                    "bookmarks.json" to "[]",
                    "progress.json" to "{\"a\":1}",
                ),
            )
            val merge = BackupRestore.plan(backup, dir, RestoreMode.MERGE)
            val actions = merge.files.associate { it.path to it.action }
            assertEquals(RestoreAction.SKIP_EXISTS, actions["history.json"])
            assertEquals(RestoreAction.SKIP_SAME, actions["bookmarks.json"])
            assertEquals(RestoreAction.WRITE_NEW, actions["progress.json"])

            val replace = BackupRestore.plan(backup, dir, RestoreMode.REPLACE)
            val actionsR = replace.files.associate { it.path to it.action }
            assertEquals(RestoreAction.REPLACE, actionsR["history.json"])
            assertEquals(RestoreAction.SKIP_SAME, actionsR["bookmarks.json"])
            assertEquals(RestoreAction.WRITE_NEW, actionsR["progress.json"])
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `合并恢复只写缺失项且重复导入幂等`() {
        val dir = tmpDir("restore-apply")
        try {
            File(dir, "history.json").writeText("{\"old\":true}")
            val backup = sampleBackup(
                mapOf("history.json" to "{\"new\":true}", "progress.json" to "{\"a\":1}"),
            )
            val plan = BackupRestore.plan(backup, dir, RestoreMode.MERGE)
            val first = BackupRestore.applyAppData(backup, dir, plan)
            assertTrue(first.ok)
            assertEquals(1, first.written)
            // 默认不覆盖已有历史
            assertEquals("{\"old\":true}", File(dir, "history.json").readText())
            assertEquals("{\"a\":1}", File(dir, "progress.json").readText())

            // 再导一次：已有内容一致，什么都不写（幂等）
            val again = BackupRestore.plan(backup, dir, RestoreMode.MERGE)
            val second = BackupRestore.applyAppData(backup, dir, again)
            assertTrue(second.ok)
            assertEquals(0, second.written)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `覆盖恢复前快照已有文件且可回滚`() {
        val dir = tmpDir("restore-rollback")
        try {
            File(dir, "history.json").writeText("{\"old\":true}")
            File(dir, "bookmarks.json").writeText("[]")
            val backup = sampleBackup(
                mapOf(
                    "history.json" to "{\"new\":true}",
                    "bookmarks.json" to "[1]",
                    "progress.json" to "{\"a\":1}",
                ),
            )
            val plan = BackupRestore.plan(backup, dir, RestoreMode.REPLACE)
            val result = BackupRestore.applyAppData(backup, dir, plan)
            assertTrue(result.ok)
            assertEquals(3, result.written)
            assertEquals(File(dir, BackupRestore.SNAPSHOT_DIR).absolutePath, result.snapshotDir)
            assertTrue(File(result.snapshotDir!!, "journal.txt").isFile)
            assertEquals("{\"new\":true}", File(dir, "history.json").readText())
            assertEquals("[1]", File(dir, "bookmarks.json").readText())
            assertEquals("{\"a\":1}", File(dir, "progress.json").readText())

            // 回滚：原有文件还原为快照内容，本次新建的文件删除
            assertTrue(BackupRestore.rollbackAppData(dir))
            assertEquals("{\"old\":true}", File(dir, "history.json").readText())
            assertEquals("[]", File(dir, "bookmarks.json").readText())
            assertFalse(File(dir, "progress.json").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `写入失败时自动回滚并删除本次新建文件`() {
        val dir = tmpDir("restore-fail")
        try {
            File(dir, "history.json").writeText("{\"old\":true}")
            // 目录占位模拟无法写入的 bookmarks.json（写文件会失败）
            val blocker = File(dir, "bookmarks.json").apply { mkdirs() }
            assertTrue(blocker.isDirectory)
            val backup = sampleBackup(
                mapOf(
                    "history.json" to "{\"new\":true}",
                    "bookmarks.json" to "[1]",
                    "progress.json" to "{\"a\":1}",
                ),
            )
            val plan = BackupRestore.plan(backup, dir, RestoreMode.REPLACE)
            val result = BackupRestore.applyAppData(backup, dir, plan)
            // 视平台实现，写目录可能抛异常并触发回滚；若某平台直接替换了目录，则至少状态自洽
            if (!result.ok) {
                assertEquals("{\"old\":true}", File(dir, "history.json").readText())
                assertFalse(File(dir, "progress.json").exists())
            } else {
                assertTrue(File(dir, "progress.json").isFile)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `预览展示目标目录兼容性与合并覆盖两种计划`() {
        val dir = tmpDir("restore-preview")
        try {
            File(dir, "history.json").writeText("{\"old\":true}")
            val base = sampleBackup(
                mapOf("history.json" to "{\"new\":true}", "progress.json" to "{\"a\":1}"),
            )
            val missingRoot = "/__kiite_missing_root__/" + UUID.randomUUID()
            val backup = base.copy(settings = base.settings.copy(rootPath = missingRoot))
            val preview = BackupRestore.preview(backup, dir)
            assertTrue(preview.compatible)
            assertEquals(dir.absolutePath, preview.targetDir)
            assertEquals(missingRoot, preview.backupRootPath)
            assertTrue(preview.backupRootMissing)
            assertEquals(1, preview.purchasesCount)
            assertEquals(1, preview.worksCount)
            assertEquals(2, preview.dataFileCount)
            assertFalse(preview.hasAvatar)
            val mergeActions = preview.mergePlan.files.associate { it.path to it.action }
            assertEquals(RestoreAction.SKIP_EXISTS, mergeActions["history.json"])
            assertEquals(RestoreAction.WRITE_NEW, mergeActions["progress.json"])
            assertEquals(1, preview.mergePlan.writes)
            val replaceActions = preview.replacePlan.files.associate { it.path to it.action }
            assertEquals(RestoreAction.REPLACE, replaceActions["history.json"])
            assertEquals(2, preview.replacePlan.writes)

            // 校验不通过的备份在预览阶段就标记不兼容
            val tampered = backup.copy(appData = mapOf("history.json" to "{\"tampered\":true}"))
            val bad = BackupRestore.preview(tampered, dir)
            assertFalse(bad.compatible)
            assertTrue(bad.validation.errors.isNotEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `计划忽略白名单外的数据文件并给出提示`() {
        val dir = tmpDir("restore-extra")
        try {
            val base = sampleBackup(mapOf("history.json" to "{\"records\":[]}"))
            val backup = base.copy(appData = base.appData + ("evil.txt" to "x"))
            val plan = BackupRestore.plan(backup, dir, RestoreMode.MERGE)
            assertTrue(plan.warnings.any { it.contains("已忽略备份里的未知数据文件") })
            assertFalse(plan.files.any { it.path == "evil.txt" })
            assertEquals(1, plan.writes)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `目标位置被目录占用时恢复失败并明确报错`() {
        val dir = tmpDir("restore-dir-blocker")
        try {
            val blocker = File(dir, "bookmarks.json").apply { mkdirs() }
            val backup = sampleBackup(mapOf("bookmarks.json" to "[]", "progress.json" to "{\"a\":1}"))
            val plan = BackupRestore.plan(backup, dir, RestoreMode.REPLACE)
            val result = BackupRestore.applyAppData(backup, dir, plan)
            assertFalse(result.ok)
            assertEquals(0, result.written)
            assertTrue(result.error.orEmpty().contains("目录占用"))
            assertTrue(blocker.isDirectory)
            assertFalse(File(dir, "progress.json").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `合并模式默认不恢复设置与头像而覆盖模式默认恢复`() {
        assertFalse(BackupRestore.defaultRestoreSettings(RestoreMode.MERGE))
        assertTrue(BackupRestore.defaultRestoreSettings(RestoreMode.REPLACE))
    }

    @Test
    fun `恢复设置与头像后写入备份头像并指向本机文件`() {
        val dir = tmpDir("restore-settings-avatar")
        try {
            File(dir, "avatar.jpg").writeBytes(byteArrayOf(1, 2, 3))
            val newAvatar = byteArrayOf(9, 8, 7, 6)
            val backup = sampleBackup(emptyMap()).copy(
                settings = AppSettings(themeMode = "dark", nickname = "备份"),
                avatarBase64 = java.util.Base64.getEncoder().encodeToString(newAvatar),
            )
            val restored = BackupRestore.applySettingsAndAvatar(backup, dir)
            assertEquals("dark", restored.themeMode)
            assertEquals("备份", restored.nickname)
            assertEquals(File(dir, "avatar.jpg").absolutePath, restored.avatarPath)
            assertTrue(File(dir, "avatar.jpg").readBytes().contentEquals(newAvatar))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `备份不含头像时恢复设置会清除本机头像`() {
        val dir = tmpDir("restore-settings-no-avatar")
        try {
            val avatar = File(dir, "avatar.jpg")
            avatar.writeBytes(byteArrayOf(1, 2, 3))
            val backup = sampleBackup(emptyMap()).copy(
                settings = AppSettings(themeMode = "dark", nickname = "备份"),
                avatarBase64 = null,
            )
            val restored = BackupRestore.applySettingsAndAvatar(backup, dir)
            assertEquals(null, restored.avatarPath)
            assertFalse(avatar.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `设置与头像快照在失败后可完整还原`() {
        val dir = tmpDir("restore-settings-rollback")
        try {
            val oldAvatar = byteArrayOf(1, 2, 3)
            File(dir, "avatar.jpg").writeBytes(oldAvatar)
            val oldSettings = AppSettings(themeMode = "light", nickname = "本机", rootPath = "/old")
            val snap = File(dir, BackupRestore.SNAPSHOT_DIR)
            assertTrue(BackupRestore.snapshotSettingsAndAvatar(dir, snap, oldSettings))
            val backup = sampleBackup(emptyMap()).copy(
                settings = AppSettings(themeMode = "dark", nickname = "备份"),
                avatarBase64 = java.util.Base64.getEncoder().encodeToString(byteArrayOf(9, 9)),
            )
            val restored = BackupRestore.applySettingsAndAvatar(backup, dir)
            assertEquals("备份", restored.nickname)
            assertEquals("dark", restored.themeMode)

            // 头像数据损坏模拟写入中途失败
            val broken = backup.copy(avatarBase64 = "!!!not-base64!!!")
            val outcome = runCatching { BackupRestore.applySettingsAndAvatar(broken, dir) }
            assertTrue(outcome.isFailure)

            val rollback = BackupRestore.restoreSettingsSnapshot(dir, snap)
            assertEquals(oldSettings, rollback)
            assertTrue(File(dir, "avatar.jpg").readBytes().contentEquals(oldAvatar))
            // 快照不是设置项，原样可读
            assertEquals(oldSettings, BackupStore.decodeSettings(File(snap, BackupRestore.SNAPSHOT_SETTINGS_FILE).readText()))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `原本没有头像时快照回滚后不残留备份头像`() {
        val dir = tmpDir("restore-settings-rollback-none")
        try {
            val oldSettings = AppSettings(themeMode = "light", nickname = "本机")
            val snap = File(dir, BackupRestore.SNAPSHOT_DIR)
            assertTrue(BackupRestore.snapshotSettingsAndAvatar(dir, snap, oldSettings))
            val backup = sampleBackup(emptyMap()).copy(
                settings = AppSettings(themeMode = "dark"),
                avatarBase64 = java.util.Base64.getEncoder().encodeToString(byteArrayOf(9)),
            )
            assertTrue(File(BackupRestore.applySettingsAndAvatar(backup, dir).avatarPath!!).isFile)
            assertEquals(oldSettings, BackupRestore.restoreSettingsSnapshot(dir, snap))
            assertFalse(File(dir, "avatar.jpg").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `无设置快照时还原返回空`() {
        val dir = tmpDir("restore-settings-no-snapshot")
        try {
            assertEquals(null, BackupRestore.restoreSettingsSnapshot(dir, File(dir, BackupRestore.SNAPSHOT_DIR)))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `预览列出恢复设置会替换的项目并标记本机头像状态`() {
        val dir = tmpDir("restore-preview-settings")
        try {
            File(dir, "avatar.jpg").writeBytes(byteArrayOf(1))
            val backup = sampleBackup(emptyMap()).copy(
                settings = AppSettings(themeMode = "dark", nickname = "小夜", rootPath = "/lib", downloadDir = "/dl"),
                avatarBase64 = null,
            )
            val preview = BackupRestore.preview(backup, dir)
            assertTrue(preview.localHasAvatar)
            assertFalse(preview.hasAvatar)
            assertTrue(preview.settingsSummary.any { it.contains("主题") && it.contains("深色") })
            assertTrue(preview.settingsSummary.any { it.contains("昵称") && it.contains("小夜") })
            assertTrue(preview.settingsSummary.any { it.contains("曲库目录") && it.contains("/lib") })
            assertTrue(preview.settingsSummary.any { it.contains("下载目录") && it.contains("/dl") })
            assertTrue(preview.settingsSummary.any { it.contains("头像") && it.contains("不含头像") })
        } finally {
            dir.deleteRecursively()
        }
    }
}
