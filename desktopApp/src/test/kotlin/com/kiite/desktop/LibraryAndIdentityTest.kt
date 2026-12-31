package com.kiite.desktop

import com.kiite.desktop.data.Database
import com.kiite.desktop.data.PathMappingStore
import com.kiite.desktop.data.SettingsStore
import com.kiite.desktop.library.CoreScanner
import com.kiite.desktop.library.DefaultCoreScanner
import com.kiite.desktop.library.LibraryService
import com.kiite.desktop.library.RootHealth
import com.kiite.player.core.ScanProgress
import com.kiite.player.core.ScanResult
import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class LibraryAndIdentityTest {

    private fun makeRootDir(name: String = "root"): File {
        val dir = Files.createTempDirectory("kiite-$name-").toFile()
        return dir
    }

    private fun seedTwoWorks(root: File) {
        TestEnv.writeWav(File(root, "RJ0123456 测试作品/01 第一章.wav"), 2.0)
        TestEnv.writeWav(File(root, "RJ0123456 测试作品/02 第二章.wav"), 1.5)
        File(root, "RJ0123456 测试作品/01 第一章.txt").writeText("第一句台词\n第二句台词\n", Charsets.UTF_8)
        TestEnv.writeWav(File(root, "无编号同人作品/trackA.wav"), 1.0)
        TestEnv.writeWav(File(root, "无编号同人作品/trackB.wav"), 1.0)
        // 压缩包绝不入库
        File(root, "RJ0123456 测试作品/pack.zip").writeBytes(byteArrayOf(0x50, 0x4B, 3, 4, 0))
    }

    @Test
    fun scan_persists_ids_and_rel_paths_only_and_never_archives() {
        val root = makeRootDir()
        val envDir = Files.createTempDirectory("kiite-env-").toFile()
        val env = TestEnv(envDir)
        try {
            seedTwoWorks(root)
            env.library.registerRoot(root.absolutePath)
            val outcome = env.library.scan()
            assertTrue(outcome.message, outcome.completed)
            assertTrue(outcome.workCount >= 2)
            assertEquals(4, outcome.trackCount)
            assertFalse(env.db.queryRows("SELECT rel_path FROM tracks").any { it.str("rel_path").endsWith(".zip") })

            // 业务表绝不出现盘符或反斜杠绝对路径
            for (table in listOf("works", "tracks", "track_scripts")) {
                val col = if (table == "works") "rel_dir" else "rel_path"
                val rows = env.db.queryRows("SELECT $col AS v FROM $table")
                assertTrue(rows.isNotEmpty())
                assertTrue(rows.none { r ->
                    val v = r.str("v")
                    Regex("^[A-Za-z]:[\\\\/]").containsMatchIn(v) || v.startsWith("\\\\")
                })
            }
            val works = env.library.listWorks()
            assertEquals(2, works.size)
            assertTrue(works.all { it.trackCount >= 1 })
            // 同一 RJ 编号的重名标签/标题等
            val rjWork = works.first { it.code == "RJ0123456" }
            assertTrue(rjWork.hasScript)
            val tracks = env.library.listTracks(rjWork.instanceId)
            assertEquals(2, tracks.size)
            assertEquals(2000L, tracks[0].durationMs)
        } finally {
            env.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }

    @Test
    fun workFolderRename_keepsInstanceId_and_trackRename_migratesProgressViaAlias() {
        val root = makeRootDir()
        val envDir = Files.createTempDirectory("kiite-env-").toFile()
        val env = TestEnv(envDir)
        try {
            env.library.registerRoot(root.absolutePath)
            TestEnv.writeWav(File(root, "旧作品目录/01 主音轨.wav"), 3.0, filler = 7)
            TestEnv.writeWav(File(root, "旧作品目录/02 次音轨.wav"), 1.0, filler = 8)
            assertTrue(env.library.scan().completed)

            val oldWork = env.library.listWorks().single()
            val oldTracks = env.library.listTracks(oldWork.instanceId)
            val mainOld = oldTracks.first { it.name.startsWith("01") }
            val now = System.currentTimeMillis()
            env.db.execute("INSERT INTO progress(track_id, position_ms, duration_ms, updated_at_ms) VALUES(?,?,?,?)", mainOld.trackId, 1234L, 3000L, now)
            env.db.execute("INSERT INTO bookmarks(bookmark_id, track_id, script_id, line_index, position_ms, excerpt, created_at_ms) VALUES('bm1',?,?,0,1234,'mark',?)", mainOld.trackId, "s:test", now)
            env.organizeWork(oldWork.instanceId, oldWork.revision, tags = listOf("助眠", "耳语"))

            // 1. 作品目录改名 -> instanceId 不变，标签保持
            File(root, "旧作品目录").renameTo(File(root, "新作品目录"))
            assertTrue(env.library.scan().completed)
            val renamedWorks = env.library.listWorks()
            assertEquals(1, renamedWorks.size)
            assertEquals(oldWork.instanceId, renamedWorks[0].instanceId)
            assertEquals(listOf("助眠", "耳语"), renamedWorks[0].tags)

            // 2. 文件改名（内容不变，锚点相同）-> TrackId 可迁移或原 ID 保持，进度绝不丢失
            File(root, "新作品目录/01 主音轨.wav").renameTo(File(root, "新作品目录/01 主音轨_改名.wav"))
            assertTrue(env.library.scan().completed)
            val afterTracks = env.library.listTracks(oldWork.instanceId)
            val newMain = afterTracks.first { it.name.contains("改名") }
            val prog = env.db.queryFirstOrNull("SELECT position_ms FROM progress WHERE track_id=?", newMain.trackId)
            assertNotNull("进度必须迁移到新 TrackId", prog)
            assertEquals(1234L, prog!!.long("position_ms"))
            assertEquals(0, env.db.queryFirstOrNull("SELECT COUNT(*) AS c FROM tracks WHERE missing=1")!!.int("c"))
            assertEquals(1, env.db.queryFirstOrNull("SELECT COUNT(*) AS c FROM bookmarks WHERE track_id=?", newMain.trackId)!!.int("c"))
        } finally {
            env.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }

    private fun TestEnv.organizeWork(iid: String, rev: Long, tags: List<String>) {
        val organizer = com.kiite.desktop.organize.LibraryOrganizer(db, library)
        assertTrue(organizer.updateWorkMetadata(iid, rev, tags = tags).isSuccess)
    }

    @Test
    fun multiCopy_sameWorkId_differentInstanceIdAndTrackIds() {
        val root = makeRootDir()
        val envDir = Files.createTempDirectory("kiite-env-").toFile()
        val env = TestEnv(envDir)
        try {
            env.library.registerRoot(root.absolutePath)
            TestEnv.writeWav(File(root, "RJ0777777 原名/01.mp3"), 1.0, filler = 1)
            TestEnv.writeWav(File(root, "RJ0777777 原名 副本/01.mp3"), 1.0, filler = 1)
            assertTrue(env.library.scan().completed)
            val works = env.library.listWorks().filter { it.code == "RJ0777777" }
            assertEquals(2, works.size)
            assertEquals(2, works.map { it.instanceId }.distinct().size)
            assertEquals("同一 RJ 编号共享逻辑 WorkId", 1, works.map { it.workId }.distinct().size)
            assertTrue(works.all { it.workId == "w:code:RJ0777777" })
            val allTids = works.flatMap { w -> env.library.listTracks(w.instanceId).map { it.trackId } }
            assertEquals(2, allTids.distinct().size)
        } finally {
            env.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }

    @Test
    fun offlineRoot_freezesWrites_missingFlags_and_relocation() {
        val root = makeRootDir()
        val envDir = Files.createTempDirectory("kiite-env-").toFile()
        val env = TestEnv(envDir)
        try {
            env.library.registerRoot(root.absolutePath)
            TestEnv.writeWav(File(root, "RJ0123456/01.mp3"), 1.0)
            assertTrue(env.library.scan().completed)
            val countBefore = env.db.tableCount("tracks")

            env.probe.online = false
            assertEquals(RootHealth.OFFLINE, env.library.activeRootStatus().health)
            val offOutcome = env.library.scan()
            assertTrue(offOutcome.offlineSkipped)
            assertEquals(countBefore, env.db.tableCount("tracks"))
            assertEquals(0L, env.db.queryFirstOrNull("SELECT COUNT(*) AS c FROM tracks WHERE missing=1")!!.long("c"))
            assertFalse(env.library.canModifyFiles(env.library.activeRootStatus().rootId!!).first)

            // 模拟重定位在离线根时拒绝
            val tid = env.db.queryFirstOrNull("SELECT track_id FROM tracks LIMIT 1")!!.str("track_id")
            assertTrue(env.library.relocateTrackManually(tid, File(root, "RJ0123456/02.mp3").absolutePath).isFailure)

            // 卷序列号漂移 -> VOLUME_MISMATCH 并暂停扫描
            env.probe.online = true
            env.probe.serial = "VOL-CHANGED"
            assertEquals(RootHealth.VOLUME_MISMATCH, env.library.activeRootStatus().health)
            assertTrue(env.library.scan().offlineSkipped)
            assertTrue(env.library.confirmVolumeDrift() != null)
            assertEquals(RootHealth.ONLINE, env.library.activeRootStatus().health)
        } finally {
            env.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }

    @Test
    fun crossRestart_incremental_scan_receives_nonNull_previous() {
        val root = makeRootDir()
        val envDir = Files.createTempDirectory("kiite-env-").toFile()
        val settings = SettingsStore(File(envDir, "settings.json"))
        val db = Database(File(envDir, "kiite.db"), File(envDir, "snapshots")).apply { open() }
        val m = PathMappingStore(db)
        val probe = FakeVolumeProbe()
        val first = LibraryService(db, settings, m, probe, DefaultCoreScanner())
        first.registerRoot(root.absolutePath)
        TestEnv.writeWav(File(root, "RJ0111111/01.mp3"), 1.0)
        assertTrue(first.scan().completed)
        db.close()

        // 重启进程后：新 Database + 新 Service，快照从 SQLite 重建
        val spyPrev = arrayOfNulls<ScanResult>(1)
        var called = 0
        val spyScanner = object : CoreScanner {
            override fun scan(root: File, isCancelled: () -> Boolean, onProgress: ((ScanProgress) -> Unit)?, previous: ScanResult?): ScanResult {
                called++
                spyPrev[0] = previous
                return DefaultCoreScanner().scan(root, isCancelled, onProgress, previous)
            }
        }
        val db2 = Database(File(envDir, "kiite.db"), File(envDir, "snapshots")).apply { open() }
        val svc2 = LibraryService(db2, settings, PathMappingStore(db2), probe, spyScanner)
        try {
            val out = svc2.scan()
            assertTrue(out.message, out.completed)
            assertEquals(1, called)
            assertNotNull("跨重启增量扫描必须传入 previous", spyPrev[0])
            assertTrue(spyPrev[0]!!.snapshot.isNotEmpty())
        } finally {
            db2.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }
}
