package com.kiite.desktop

import com.kiite.desktop.data.BackupService
import com.kiite.desktop.data.Database
import com.kiite.desktop.data.PathMappingStore
import com.kiite.desktop.data.SettingsStore
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class MigrationAndBackupTest {

    @Test
    fun migration_v1_to_v2_creates_snapshot_and_preserves_rows() {
        val dir = Files.createTempDirectory("kiite-mig-").toFile()
        val dbFile = File(dir, "kiite.db")
        try {
            val v1Migrations = Database.defaultMigrations().filter { it.version == 1 }
            val db1 = Database(dbFile, File(dir, "snapshots"), v1Migrations)
            db1.open()
            assertEquals(1, db1.schemaVersion())
            db1.execute("INSERT INTO roots(root_id, display_name, volume_type, created_at_ms) VALUES('r1','测试根','FIXED',100)")
            db1.execute("INSERT INTO path_map(root_id, abs_path, abs_key) VALUES('r1','Z:\\不存在的旧盘符','z:\\不存在的旧盘符')")
            db1.execute("INSERT INTO works(instance_id, work_id, root_id, rel_dir, code, rating, tags_json, updated_at_ms) VALUES('i1','w:code:RJ0000001','r1','作品A','RJ0000001',4,'[\"收藏\"]',100)")
            db1.execute("INSERT INTO tracks(track_id, instance_id, root_id, rel_path, name, ext, size_bytes, modified_ms) VALUES('t1','i1','r1','作品A/a.wav','a.wav','wav',100,100)")
            db1.close()

            val db2 = Database(dbFile, File(dir, "snapshots"))
            db2.open()
            assertEquals(db2.currentSchemaVersion, db2.schemaVersion())
            assertEquals(1, db2.tableCount("works"))
            assertEquals(4, db2.queryFirstOrNull("SELECT rating FROM works WHERE instance_id='i1'")!!.int("rating"))
            assertTrue(db2.queryFirstOrNull("SELECT tags_json FROM works WHERE instance_id='i1'")!!.str("tags_json").contains("收藏"))
            assertTrue(db2.queryFirstOrNull("SELECT has_script, track_count FROM works WHERE instance_id='i1'")!!.int("track_count") == 0)
            assertTrue("迁移前应自动生成 VACUUM INTO 快照", File(dir, "snapshots").listFiles().orEmpty().any { it.name.contains("pre-migration") })
            db2.close()

            // 高版本库拒绝降级打开
            val raw = java.sql.DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
            raw.createStatement().use { it.execute("PRAGMA user_version=99") }
            raw.close()
            assertThrows(IllegalStateException::class.java) {
                Database(dbFile, File(dir, "snapshots")).open()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun backup_export_preview_restore_overwrite_and_window_not_restored() {
        val root = Files.createTempDirectory("kiite-broot-").toFile()
        val dir = Files.createTempDirectory("kiite-bak-").toFile()
        val env = TestEnv(File(dir, "env"))
        try {
            File(root, "RJ0123456").mkdirs()
            TestEnv.writeWav(File(root, "RJ0123456/01.wav"), 1.0)
            env.library.registerRoot(root.absolutePath)
            assertTrue(env.library.scan().completed)
            val work = env.library.listWorks().single()
            val org = com.kiite.desktop.organize.LibraryOrganizer(env.db, env.library)
            assertTrue(org.setRating(work.instanceId, 5).isSuccess)
            env.settings.update { it.copy(themeMode = "DARK", windowWidth = 1600, windowHeight = 950) }

            val backup = BackupService(env.db, env.settings, File(dir, "work"), "0.9.0-beta")
            val zip = backup.exportBackup(File(dir, "backup.zip"))
            assertTrue(zip.isFile)
            assertTrue(File(zip.absolutePath + ".sha256").isFile)
            ZipFile(zip).use { z -> assertEquals(setOf("manifest.json", "snapshot.db", "settings.json"), z.entries().toList().map { it.name }.toSet()) }

            // 修改当前数据后恢复：整机覆盖回 5 星备份态，且窗口尺寸保持当前本机值不被覆盖
            env.settings.update { it.copy(themeMode = "LIGHT", windowWidth = 1000, windowHeight = 700) }
            assertTrue(org.setRating(work.instanceId, 1).isSuccess)
            val pv = backup.preview(zip)
            assertTrue(pv.warnings.any { it.contains("覆盖") })
            val out = backup.restoreByToken(pv.token)
            assertTrue(out.message, out.success)
            assertFalse(out.rolledBack)
            assertEquals(5, env.db.queryFirstOrNull("SELECT rating FROM works WHERE instance_id=?", work.instanceId)!!.int("rating"))
            assertEquals("DARK", env.settings.current.themeMode)
            assertEquals(1000, env.settings.current.windowWidth)
            assertEquals(700, env.settings.current.windowHeight)

            // 同一备份重复恢复幂等
            val out2 = backup.restoreDirect(zip)
            assertTrue(out2.success)
            assertEquals(1, env.db.tableCount("works"))

            // 故障注入：替换后抛异常 -> 自动回滚到当前 5 星状态（不丢数据）
            val org2 = com.kiite.desktop.organize.LibraryOrganizer(env.db, env.library)
            assertTrue(org2.setRating(work.instanceId, 2).isSuccess)
            val failed = backup.restoreDirect(zip) { stage ->
                if (stage == "afterReplace") throw IllegalStateException("注入故障")
            }
            assertFalse(failed.success)
            assertTrue("失败必须回滚：${failed.message}", failed.rolledBack)
            assertEquals(2, env.db.queryFirstOrNull("SELECT rating FROM works WHERE instance_id=?", work.instanceId)!!.int("rating"))
        } finally {
            env.close()
            root.deleteRecursively()
            dir.deleteRecursively()
        }
    }

    @Test
    fun backup_tamper_extraEntry_and_rootRebind_flags() {
        val root = Files.createTempDirectory("kiite-broot2-").toFile()
        val dir = Files.createTempDirectory("kiite-bak2-").toFile()
        val env = TestEnv(File(dir, "env"))
        try {
            env.library.registerRoot(root.absolutePath)
            assertTrue(env.library.scan().completed)
            val backup = BackupService(env.db, env.settings, File(dir, "work"), "0.9.0-beta")
            val zip = backup.exportBackup(File(dir, "ok.zip"))

            // 1. 篡改 snapshot.db -> SHA-256 校验拒绝
            val tampered = File(dir, "tampered.zip")
            ZipFile(zip).use { src ->
                ZipOutputStream(tampered.outputStream()).use { out ->
                    src.entries().toList().forEach { e ->
                        out.putNextEntry(java.util.zip.ZipEntry(e.name))
                        if (e.name == "snapshot.db") out.write("corrupted".toByteArray()) else src.getInputStream(e).use { it.copyTo(out) }
                        out.closeEntry()
                    }
                }
            }
            assertThrows(IllegalArgumentException::class.java) { backup.preview(tampered) }

            // 2. 多余 zip 条目（路径穿越）拒绝
            val extraZip = File(dir, "extra.zip")
            ZipFile(zip).use { src ->
                ZipOutputStream(extraZip.outputStream()).use { out ->
                    src.entries().toList().forEach { e ->
                        out.putNextEntry(java.util.zip.ZipEntry(e.name))
                        src.getInputStream(e).use { it.copyTo(out) }
                        out.closeEntry()
                    }
                    out.putNextEntry(java.util.zip.ZipEntry("../evil.txt"))
                    out.write(1)
                    out.closeEntry()
                }
            }
            assertThrows(IllegalArgumentException::class.java) { backup.preview(extraZip) }

            // 3. 备份后原根路径被删除/移走（模拟换机盘符不存在）-> requiresRootRebind=true，绝不盲扫
            val movedRoot = File(root.parentFile, root.name + "-moved")
            assertTrue(root.renameTo(movedRoot))
            try {
                val res = backup.restoreDirect(zip)
                assertTrue(res.success)
                assertTrue("根路径不存在时必须标记需要重绑定根", res.requiresRootRebind)
                assertEquals(com.kiite.desktop.library.RootHealth.OFFLINE, env.library.activeRootStatus().health)
                assertTrue(env.library.scan().offlineSkipped)
            } finally {
                movedRoot.renameTo(root)
            }
        } finally {
            env.close()
            root.deleteRecursively()
            dir.deleteRecursively()
        }
    }
}
