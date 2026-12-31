package com.kiite.desktop

import com.kiite.desktop.data.BackupService
import com.kiite.desktop.data.Database
import com.kiite.desktop.data.RecordMappers
import com.kiite.desktop.organize.LibraryOrganizer
import com.kiite.desktop.playback.PlayerController
import com.kiite.desktop.script.ScriptService
import java.awt.image.BufferedImage
import java.io.File
import java.net.URL
import java.nio.charset.Charset
import java.nio.file.Files
import java.sql.DriverManager
import java.util.concurrent.TimeUnit
import java.util.jar.JarFile
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 子进程入口：提交 40 条事务后，另起 JDBC 连接开启未提交事务，然后 Runtime.halt(0) 强杀（不 close、不 checkpoint WAL）。
 * 供父测试模拟断电/任务管理器强制结束进程后的 WAL 恢复与未提交事务回滚。
 */
object M4HaltChild {
    @JvmStatic
    fun main(args: Array<String>) {
        val dir = File(args[0])
        val db = Database(File(dir, "kiite.db"), File(dir, "snapshots"))
        db.open()
        db.execute("CREATE TABLE IF NOT EXISTS halt_probe(id INTEGER PRIMARY KEY, val TEXT NOT NULL)")
        db.inTransaction {
            for (i in 1..40) db.execute("INSERT INTO halt_probe(id, val) VALUES(?,?)", i, "committed-$i")
        }
        // 第二条原生 JDBC 连接持有未提交写事务，强杀后这些帧不得进入已提交视图
        val raw = DriverManager.getConnection("jdbc:sqlite:" + File(dir, "kiite.db").absolutePath)
        raw.autoCommit = false
        raw.createStatement().use { st ->
            for (i in 1000..1024) st.executeUpdate("INSERT INTO halt_probe(id, val) VALUES($i, 'uncommitted-$i')")
        }
        Runtime.getRuntime().halt(0)
    }
}

class M4BoundaryAndDurabilityTest {

    private fun tempDir(prefix: String): File = Files.createTempDirectory(prefix).toFile()

    private fun sha256(f: File): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(f.readBytes())
            .joinToString("") { "%02x".format(it) }

    private fun hashTree(root: File): Map<String, String> =
        Files.walk(root.toPath()).use { s ->
            s.filter { Files.isRegularFile(it) && !Files.isSymbolicLink(it) }
                .map { root.toPath().relativize(it).toString().replace('\\', '/') + "=" + sha256(it.toFile()) }
                .sorted().toList().toTypedArray()
        }.associate {
            val idx = it.indexOf('=')
            it.substring(0, idx) to it.substring(idx + 1)
        }

    private fun createJunction(link: File, target: File): Boolean {
        if (!System.getProperty("os.name").lowercase().contains("win")) return false
        val cmd = "mklink /J \"${link.absolutePath}\" \"${target.absolutePath}\""
        val p = ProcessBuilder("cmd.exe", "/c", cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        val ok = p.waitFor(15, TimeUnit.SECONDS) && p.exitValue() == 0 && link.exists()
        if (!ok) println("mklink /J failed: $out")
        return ok
    }

    private fun removeJunction(link: File) {
        if (!link.exists()) return
        // rd 只移除 junction 自身，不删除目标目录内容
        ProcessBuilder("cmd.exe", "/c", "rd \"${link.absolutePath}\"").redirectErrorStream(true).start().waitFor()
    }

    // ── 1. 根内 junction 指向根外目录 / 环状 junction：桌面适配层拒绝越界索引 ──

    @Test
    fun junctionEscape_andLoop_areExcludedWithoutTouchingExternalFiles() {
        val base = tempDir("kiite-junc-base-")
        val root = File(base, "root").apply { mkdirs() }
        val outside = File(base, "outside").apply { mkdirs() }
        val linkOut = File(root, "99_外链目录")
        val realWorkDir = File(root, "RJ123456_正常作品")
        val linkLoop = File(realWorkDir, "zz_loop")
        try {
            TestEnv.writeWav(File(root, "RJ123456_正常作品/01.wav"), 1.0, filler = 3)
            File(root, "RJ123456_正常作品/01.lrc").writeText("[00:00.50]真实曲目台词", Charsets.UTF_8)
            TestEnv.writeWav(File(outside, "99.mp3.wav"), 1.0, filler = 9)
            val outsideHashBefore = hashTree(outside)

            assumeTrue("当前环境不支持创建 NTFS junction", createJunction(linkOut, outside))
            assumeTrue("无法创建环状 junction", createJunction(linkLoop, realWorkDir))

            val env = TestEnv(File(base, "env"))
            try {
                env.library.registerRoot(root.absolutePath)
                val outcome = env.library.scan()
                assertTrue("扫描应正常完成：${outcome.message}", outcome.completed)

                val works = env.library.listWorks()
                val relDirs = works.map { w -> env.db.queryFirstOrNull("SELECT rel_dir FROM works WHERE instance_id=?", w.instanceId)!!.str("rel_dir") }
                assertTrue("根外目录经 junction 不得入库：$relDirs", relDirs.none { it.startsWith("99_外链目录") })
                assertTrue("正常作品仍应入库：$relDirs", relDirs.any { it.startsWith("RJ123456") })

                // 库内所有 rel_path 都不得经环状 junction 重复展开成 zz_loop/zz_loop/... 多份
                val trackRels = env.db.queryRows("SELECT rel_path FROM tracks").map { it.str("rel_path") }
                assertEquals("环状 junction 不应产生重复路径副本：$trackRels", 1, trackRels.size)
                assertEquals("RJ123456_正常作品/01.wav", trackRels.single())
                assertEquals("根外源文件内容必须保持不变", outsideHashBefore, hashTree(outside))

                // 二次增量扫描同样保持过滤且不重复
                val outcome2 = env.library.scan()
                assertTrue(outcome2.completed)
                assertEquals(1, env.library.listTracks(works.first { it.code == "RJ123456" }.instanceId).size)
            } finally {
                env.library.close()
                env.close()
            }
        } finally {
            removeJunction(linkLoop)
            removeJunction(linkOut)
            base.deleteRecursively()
        }
    }

    // ── 2. 人工标注金标准夹具 + 零字节/损坏/压缩包忽略 ──

    @Test
    fun goldenFixture_chaptersCodesVariants_andBrokenArchives() {
        val base = tempDir("kiite-gold-base-")
        val root = File(base, "gold-root")
        val env = TestEnv(File(base, "env"))
        try {
            // 金标准人工标注：
            // A: RJ123456，2 个章节（本目录 1 首 + 子目录 1 首），另有同曲 mp3/wav 多格式合并 1 条（主格式 flac/wav 之一，含 alt）
            TestEnv.writeWav(File(root, "RJ123456_晨间物语/00_导读.wav"), 2.0, filler = 1)
            TestEnv.writeWav(File(root, "RJ123456_晨间物语/01_第一章/01_开场.wav"), 3.0, filler = 2)
            TestEnv.writeWav(File(root, "RJ123456_晨间物语/01_第一章/01_开场.flac"), 3.0, filler = 2)
            // B: 无编号作品名 -> code 应为 null，两个独立曲目
            TestEnv.writeWav(File(root, "无编号_雨声疗愈/01_小雨.wav"), 4.0, filler = 3)
            TestEnv.writeWav(File(root, "无编号_雨声疗愈/02_中雨.wav"), 5.0, filler = 4)
            // C: 零字节与截断损坏文件、空 txt 台本、未解压 zip 压缩包
            File(root, "RJ234567_异常样本/01_zero.wav").apply { parentFile.mkdirs(); writeBytes(ByteArray(0)) }
            File(root, "RJ234567_异常样本/02_broken.mp3").writeBytes(byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00) + ByteArray(200) { 0xFF.toByte() })
            File(root, "RJ234567_异常样本/empty.lrc").writeBytes(ByteArray(0))
            ZipOutputStream(File(root, "RJ234567_异常样本/未解压包.zip").outputStream()).use { z ->
                z.putNextEntry(ZipEntry("inside/99_不应入库.wav"))
                z.write(ByteArray(64))
                z.closeEntry()
            }

            env.library.registerRoot(root.absolutePath)
            val outcome = env.library.scan()
            assertTrue(outcome.message, outcome.completed)

            val works = env.library.listWorks()
            assertEquals("金标准应有 3 个作品：${works.map { it.relDir }}", 3, works.size)
            val wA = works.single { it.code == "RJ123456" }
            val wB = works.single { it.relDir.startsWith("无编号") }
            val wC = works.single { it.code == "RJ234567" }
            assertNull("无编号作品 code 必须为 null", wB.code)

            val tracksA = env.library.listTracks(wA.instanceId)
            // 00_导读.wav 与 01_开场（wav/flac 同名跨格式合并为 1 条，非格式目录名仍按曲目录入）
            assertTrue("作品 A 至少包含 00 与 01 两首：${tracksA.map { it.relPath }}", tracksA.any { it.name.startsWith("00_导读") } && tracksA.any { it.name.startsWith("01_开场") })
            assertEquals(2, tracksA.size)

            val tracksB = env.library.listTracks(wB.instanceId)
            assertEquals(2, tracksB.size)
            assertEquals(listOf("01_小雨.wav", "02_中雨.wav"), tracksB.map { it.name }.sorted())

            val tracksC = env.library.listTracks(wC.instanceId)
            assertEquals("压缩包内文件绝不得入库，仅目录内 2 个真实文件入库", 2, tracksC.size)
            assertTrue("压缩包内文件名不得出现在 tracks：${tracksC.map { it.name }}", tracksC.none { it.name.contains("99_") })
            // 解压行为不得发生：磁盘上不应生成 inside 目录
            assertFalse(File(root, "RJ234567_异常样本/inside").exists())
        } finally {
            env.library.close()
            env.close()
            base.deleteRecursively()
        }
    }

    // ── 3. 台本边界样本：损坏 DOCX / GBK 与混合乱码 / 空文件 / 超大截断 / 多台本歧义 ──

    @Test
    fun scriptEdges_corruptDocx_gbkMixed_empty_oversize_andAmbiguousAttachment() {
        val base = tempDir("kiite-sedge-")
        val root = tempDir("kiite-sedge-root-")
        val env = TestEnv(File(base, "env"))
        try {
            val ss = ScriptService(env.db, absPathForRel = { _, rel -> File(root, rel).absolutePath })

            // 损坏 docx（非 zip 字节）
            val badDocx = File(base, "坏掉.docx").apply { writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 1, 2, 3, 9, 8, 7)) }
            val badDocxRes = ss.parseFile(badDocx)
            assertEquals(com.kiite.player.core.ScriptFormat.DOCX, badDocxRes.format)
            assertTrue("损坏 DOCX 必须有明确 warning 且不抛异常：${badDocxRes.warning}", badDocxRes.isEmpty && !badDocxRes.warning.isNullOrBlank())

            // GBK 编码中文台本
            val gbk = File(base, "gbk.txt").apply { writeBytes("第一句：这是国标编码的台本内容。\n第二句：晚上好。\n第三句：好梦。".toByteArray(Charset.forName("GBK"))) }
            val gbkRes = ss.parseFile(gbk)
            assertFalse("GBK 台本应降级可读：${gbkRes.warning}", gbkRes.isEmpty)
            assertTrue(gbkRes.plainText, gbkRes.plainText.contains("国标编码"))

            // UTF-8 与 GBK 混合字节：不抛异常，给出可读结果或提示
            val mixedBytes = "第一句：中文 UTF8 正常行。\n".toByteArray(Charsets.UTF_8) + "第二句：GBK 字节混入。\n".toByteArray(Charset.forName("GBK")) + byteArrayOf(0xC0.toByte(), 0xAF.toByte(), 0xFF.toByte())
            val mixedFile = File(base, "mixed.txt").apply { writeBytes(mixedBytes) }
            val mixedRes = ss.parseFile(mixedFile)
            assertTrue(mixedRes.isEmpty || mixedRes.plainText.isNotBlank())

            // 空文件 txt / lrc
            for (ext in listOf("txt", "lrc")) {
                val empty = File(base, "empty.$ext").apply { writeBytes(ByteArray(0)) }
                val r = ss.parseFile(empty)
                assertTrue("$ext 空文件应为空台本", r.isEmpty)
            }

            // 超大文本（1.2MB，超过 maxChars=400000 截断保护）
            val huge = File(base, "huge.txt").apply {
                writeText("这是一句很长的台本文本用于测试截断保护机制是否正常生效。\n".repeat(25_000), Charsets.UTF_8)
            }
            val t0 = System.currentTimeMillis()
            val hugeRes = ss.parseFile(huge)
            val dt = System.currentTimeMillis() - t0
            assertFalse(hugeRes.isEmpty)
            assertTrue("超大文本应截断到上限附近，实际 ${hugeRes.plainText.length}", hugeRes.plainText.length <= 410_000)
            assertTrue("截断应给出提示后缀：${hugeRes.plainText.takeLast(30)}", hugeRes.plainText.contains("已截断"))
            assertTrue("超大台本解析应在 5 秒内完成，实际 ${dt}ms", dt < 5000)

            // 同一作品内两个同分不同主名候选 -> 歧义不静默
            TestEnv.writeWav(File(root, "RJ888888_歧义测试/01.wav"), 10.0)
            File(root, "RJ888888_歧义测试/01_版本甲.lrc").writeText("[00:01.00]甲版本第一句\n[00:03.00]甲版本第二句", Charsets.UTF_8)
            File(root, "RJ888888_歧义测试/01_版本乙.lrc").writeText("[00:01.00]乙版本第一句\n[00:03.00]乙版本第二句", Charsets.UTF_8)
            env.library.registerRoot(root.absolutePath)
            assertTrue(env.library.scan().completed)
            val ambCount = env.db.queryFirstOrNull("SELECT COUNT(*) AS c FROM track_scripts WHERE ambiguous=1")!!.long("c")
            assertTrue("同分且主名不同的两台本必须标 ambiguous=1，实际 $ambCount", ambCount >= 2)
        } finally {
            env.library.close()
            env.close()
            base.deleteRecursively()
            root.deleteRecursively()
        }
    }

    // ── 4. 备份：白名单不含窗口/托盘偏好 + 重复恢复两次幂等 + 并发写入一致性 ──

    @Test
    fun backup_whitelistDoubleRestoreIdempotency_andConcurrentWrites() {
        val base = tempDir("kiite-bk-m4-")
        val root = File(base, "root")
        val env = TestEnv(File(base, "env"))
        try {
            TestEnv.writeWav(File(root, "RJ555555_备份样本/01.wav"), 5.0)
            env.library.registerRoot(root.absolutePath)
            assertTrue(env.library.scan().completed)
            val w = env.library.listWorks().single()
            val org = LibraryOrganizer(env.db, env.library)
            org.updateWorkMetadata(w.instanceId, expectedRevision = 1, rating = 5, tags = listOf("放松", "雨声"))

            env.settings.update {
                it.copy(
                    windowX = 333, windowY = 222, windowWidth = 1440, windowHeight = 900,
                    windowMaximized = true, closeToTrayWhenPlaying = false, closeToTrayPromptShown = true,
                    themeMode = "DARK", playbackSpeed = 1.25f,
                )
            }
            val backup = BackupService(env.db, env.settings, File(base, "bwork"), "0.9.0-test")
            val zip = File(base, "backup.zip")

            // 并发更新评分/标签与导出备份并行，验证 VACUUM INTO 快照一致
            val stopWriter = java.util.concurrent.atomic.AtomicBoolean(false)
            val writer = Thread {
                var r = 1
                while (!stopWriter.get()) {
                    org.setRating(w.instanceId, (r % 5) + 1)
                    r++
                    Thread.sleep(2)
                }
            }
            writer.isDaemon = true
            writer.start()
            try {
                Thread.sleep(30)
                backup.exportBackup(zip)
            } finally {
                stopWriter.set(true)
                writer.join(2000)
            }
            assertTrue(zip.isFile)
            assertTrue(File(zip.absolutePath + ".sha256").isFile)

            ZipFile(zip).use { zf ->
                val names = zf.entries().toList().map { it.name }.toSet()
                assertEquals(setOf("manifest.json", "snapshot.db", "settings.json"), names)
                val settingsJson = zf.getInputStream(zf.getEntry("settings.json")).bufferedReader(Charsets.UTF_8).readText()
                val forbiddenKeys = listOf("windowX", "windowY", "windowWidth", "windowHeight", "windowMaximized", "closeToTrayWhenPlaying", "closeToTrayPromptShown", "rootId")
                for (k in forbiddenKeys) assertFalse("备份 settings.json 不得含 $k", settingsJson.contains("\"$k\""))
            }

            // 修改当前库评分后恢复备份，再改评分再恢复同一备份两次 -> 逐表内容完全一致
            org.setRating(w.instanceId, 1)
            val r1 = backup.restoreDirect(zip)
            assertTrue("首次恢复成功：${r1.message}", r1.success)
            val snapshot1 = dumpBusinessTables(env.db)
            org.setRating(w.instanceId, 2)
            env.settings.update { it.copy(windowX = 999) }
            val r2 = backup.restoreDirect(zip)
            assertTrue("第二次恢复成功：${r2.message}", r2.success)
            val snapshot2 = dumpBusinessTables(env.db)
            assertEquals("同一备份重复恢复两次，业务表逻辑内容必须完全一致", snapshot1, snapshot2)

            // 白名单恢复不改窗口位置（恢复前刚把 windowX 改成 999，备份里 windowX 是 333 且属于非白名单）
            assertEquals(999, env.settings.current.windowX)
            assertEquals("DARK", env.settings.current.themeMode)
        } finally {
            env.library.close()
            env.close()
            base.deleteRecursively()
        }
    }

    private fun dumpBusinessTables(db: Database): Map<String, List<List<Pair<String, String?>>>> {
        val tables = listOf(
            "works", "tracks", "track_scripts", "track_manual_script", "reading_positions",
            "calibration", "bookmarks", "progress", "smart_collections", "entity_aliases",
        )
        return tables.filter { t ->
            db.queryFirstOrNull("SELECT name FROM sqlite_master WHERE type='table' AND name=?", t) != null
        }.associateWith { t ->
            val cols = db.queryRows("PRAGMA table_info($t)").map { it.str("name") }
            db.queryRows("SELECT * FROM $t ORDER BY 1, 2, 3").map { row ->
                cols.map { c -> c to row.strOrNull(c) }
            }
        }
    }

    // ── 5. Runtime.halt(0) 强杀后 WAL 恢复与未提交事务回滚 ──

    @Test
    fun crashHalt_processKilledWithHotWal_recoversCommittedAndRollsBackUncommitted() {
        val dir = tempDir("kiite-halt-db-")
        try {
            val javaBin = File(System.getProperty("java.home"), "bin/java.exe").let {
                if (it.isFile) it.absolutePath else "java"
            }
            val pb = ProcessBuilder(javaBin, "-cp", childClasspath(), M4HaltChild::class.java.name, dir.absolutePath)
            pb.redirectErrorStream(true)
            val logFile = File(dir.parentFile, dir.name + "-child.log")
            pb.redirectOutput(logFile)
            val p = pb.start()
            val exited = p.waitFor(45, TimeUnit.SECONDS)
            if (!exited) p.destroyForcibly()
            assertTrue("子进程应在超时内自行 halt 退出，日志：${logFile.readText(Charsets.UTF_8)}", exited)
            assertEquals("halt(0) 退出码应为 0", 0, p.exitValue())

            val dbFile = File(dir, "kiite.db")
            val walFile = File(dir, "kiite.db-wal")
            assertTrue("强杀后 WAL 文件应遗留在磁盘上（未正常 close checkpoint）", walFile.isFile && walFile.length() > 0)

            val reopened = Database(dbFile, File(dir, "snapshots"))
            reopened.open()
            try {
                val ic = reopened.queryFirstOrNull("PRAGMA integrity_check")
                assertEquals("ok", ic?.str("integrity_check"))
                val committed = reopened.queryFirstOrNull("SELECT COUNT(*) AS c FROM halt_probe")!!.long("c")
                assertEquals("40 条已提交事务必须全部保留、25 条未提交事务必须全部回滚", 40L, committed)
                val uncommittedLeft = reopened.queryFirstOrNull("SELECT COUNT(*) AS c FROM halt_probe WHERE id>=1000")!!.long("c")
                assertEquals(0L, uncommittedLeft)
            } finally {
                reopened.close()
            }
            logFile.delete()
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun childClasspath(): String {
        val cp = System.getProperty("java.class.path").split(File.pathSeparator).filter { it.isNotBlank() }
        val extra = LinkedHashSet<String>()
        for (entry in cp) {
            val f = File(entry)
            if (f.isFile && f.name.endsWith(".jar", ignoreCase = true)) {
                runCatching {
                    JarFile(f).use { jf ->
                        val m = jf.manifest?.mainAttributes?.getValue("Class-Path")
                        if (!m.isNullOrBlank()) {
                            for (part in m.split("\\s+".toRegex())) {
                                val u = URL("file:///" + f.parentFile.absolutePath.replace('\\', '/') + "/" + part)
                                val target = File(u.toURI())
                                if (target.exists()) extra.add(target.absolutePath)
                            }
                        }
                    }
                }
            }
        }
        return (cp + extra).distinct().joinToString(File.pathSeparator)
    }

    // ── 6. 7.5 全链路源文件只读：扫描→播放进度→标签/评分→书签→校准→备份 前后 SHA-256 完全一致 ──

    @Test
    fun fullPipelineReadOnly_sourceMediaCoverAndScriptHashesUnchanged() {
        val base = tempDir("kiite-ro-chain-")
        val root = File(base, "ro-root")
        val env = TestEnv(File(base, "env"))
        var pc: PlayerController? = null
        try {
            TestEnv.writeWav(File(root, "RJ777777_只读全链路/01.wav"), 20.0, filler = 5)
            TestEnv.writeWav(File(root, "RJ777777_只读全链路/02.wav"), 20.0, filler = 6)
            File(root, "RJ777777_只读全链路/01.lrc").writeText("[00:01.00]第一句只读歌词\n[00:05.00]第二句只读歌词\n[00:10.00]第三句只读歌词\n", Charsets.UTF_8)
            val coverImg = BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB)
            ImageIO.write(coverImg, "png", File(root, "RJ777777_只读全链路/cover.png"))

            val hashesBefore = hashTree(root)
            assertTrue(hashesBefore.size >= 4)

            env.library.registerRoot(root.absolutePath)
            assertTrue(env.library.scan().completed)
            val work = env.library.listWorks().single { it.code == "RJ777777" }
            val track = env.library.listTracks(work.instanceId).first { it.name == "01.wav" }

            val mappers = RecordMappers(env.db)
            val engine = FakePlaybackEngine()
            val nowRef = longArrayOf(1_700_000_000_000L)
            pc = PlayerController(
                engine = engine,
                db = env.db,
                settings = env.settings,
                trackLookup = { mappers.mapTrackById(it) },
                trackAbsPath = { tid ->
                    env.db.queryFirstOrNull("SELECT rel_path FROM tracks WHERE track_id=?", tid)
                        ?.let { File(root, it.str("rel_path")).absolutePath }
                },
                clockMs = { nowRef[0] },
                autoTick = false,
                altAbsPath = { _, rel -> File(root, rel).absolutePath },
            )
            assertTrue(pc!!.playQueue(listOf(track.trackId, env.library.listTracks(work.instanceId).first { it.name == "02.wav" }.trackId)).isSuccess)
            engine.pos = 6500L
            nowRef[0] += 6500L
            pc!!.tick(6500L)
            pc!!.pause()
            pc!!.seekTo(5000L)

            val org = LibraryOrganizer(env.db, env.library)
            assertTrue(org.updateWorkMetadata(work.instanceId, expectedRevision = 1, customTitle = "只读标题", intro = "只读简介", rating = 4, tags = listOf("测试标签")).isSuccess)

            val ss = ScriptService(env.db, absPathForRel = { _, rel -> File(root, rel).absolutePath })
            val view = ss.loadScriptForTrack(track.trackId).getOrThrow()
            assertTrue(view.lines.isNotEmpty())
            assertEquals(1, ss.activeLineIndex(view.lines, 5500L))
            val bm = ss.addBookmark(track.trackId, view.scriptId, 1, 5000, "第二句只读歌词")
            assertNotNull(bm.bookmarkId)
            ss.shiftOffset(track.trackId, view.scriptId, 300L, view.parsed.timedLines)
            ss.saveReadingPosition(track.trackId, view.scriptId, com.kiite.player.core.ReadingPosition(fingerprint = "fp", lineCount = view.lines.size, lineIndex = 1))

            val backup = BackupService(env.db, env.settings, File(base, "bkwork"), "0.9.0-test")
            backup.exportBackup(File(base, "out.zip"))
            assertTrue(File(base, "out.zip").isFile)

            assertEquals("扫描→播放→标签/评分→书签→校准→备份全链路后源媒体、封面、台本哈希与目录文件清单必须完全不变", hashesBefore, hashTree(root))
        } finally {
            runCatching { pc?.release() }
            env.library.close()
            env.close()
            base.deleteRecursively()
        }
    }
}
