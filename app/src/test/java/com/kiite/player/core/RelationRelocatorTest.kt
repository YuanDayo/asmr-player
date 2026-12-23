package com.kiite.player.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * B3：重命名 / 移动 / 换根目录后，手动指定与校准能按锚点安全找回；
 * 同作品内唯一指纹才自动改，跨作品、有歧义、有冲突时一律保留原记录。
 */
class RelationRelocatorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun write(file: File, text: String): File {
        file.parentFile?.mkdirs()
        file.writeText(text)
        return file
    }

    private fun tr(file: File) = TrackEntry(
        path = file.path,
        name = file.name,
        folderPath = file.parentFile.path,
        folderName = file.parentFile.name,
        sizeBytes = file.length(),
        modifiedMs = 0,
    )

    private fun sr(file: File) = ScriptRef(
        path = file.path,
        name = file.name,
        folderPath = file.parentFile.path,
        format = ScriptFormat.of(file.name),
        sizeBytes = file.length(),
        modifiedMs = 0,
    )

    private fun anchor(file: File, root: File): FileAnchor = FileAnchors.capture(file.path, root.path)!!

    private fun scriptCal(offset: Long = 1000L, lines: Map<Int, LineShift> = emptyMap()) =
        ScriptCalibration(offsetMs = offset, lineCount = 5, lines = lines)

    // ---------- 同作品内改名 / 移动 ----------

    @Test
    fun `同作品内台本改名：手动指定与校准一起重定位`() {
        val root = tmp.newFolder("root")
        val audio = write(File(root, "workA/audio/01.mp3"), "audio-a1")
        val audio2 = write(File(root, "workA/audio/02.mp3"), "audio-a2")
        val script = write(File(root, "workA/台本/01.txt"), "script-a1")
        val otherScript = write(File(root, "workA/台本/02.txt"), "script-a2")
        val otherWorkScript = write(File(root, "workB/台本/01.txt"), "script-b1")
        val offsetCal = scriptCal(1200L, mapOf(1 to LineShift(startDelta = 200L)))
        val links = mapOf(audio.path to script.path)
        val cals = mapOf(script.path to offsetCal)
        val anchors = RelationAnchors(
            tracks = mapOf(audio.path to anchor(audio, root)),
            scripts = mapOf(script.path to anchor(script, root)),
        )

        val moved = File(root, "workA/台本/01_台本.txt")
        assertTrue(script.renameTo(moved))
        val tracks = listOf(tr(audio), tr(audio2))
        val scripts = listOf(sr(moved), sr(otherScript), sr(otherWorkScript))

        val res = RelationRelocator.reconcile(root.path, tracks, scripts, links, cals, anchors)
        assertEquals(mapOf(audio.path to moved.path), res.manualLinks)
        assertEquals(mapOf(moved.path to offsetCal), res.calibrations)
        assertTrue(res.manualLinksChanged)
        assertTrue(res.calibrationsChanged)
        assertTrue(res.relocated.any { it.kind == RelationKind.MANUAL_SCRIPT && it.oldPath == script.path && it.newPath == moved.path && it.how == RelocationHow.SAME_WORK })
        assertTrue(res.relocated.any { it.kind == RelationKind.CALIBRATION && it.oldPath == script.path && it.newPath == moved.path })
        assertTrue(res.skipped.isEmpty())
        // 锚点跟着搬到新路径
        assertTrue(res.anchors.scripts.containsKey(moved.path))
        assertFalse(res.anchors.scripts.containsKey(script.path))

        // 再跑一遍应幂等（没有任何可改的）
        val again = RelationRelocator.reconcile(root.path, tracks, scripts, res.manualLinks, res.calibrations, res.anchors)
        assertTrue(again.relocated.isEmpty())
        assertEquals(res.manualLinks, again.manualLinks)
        assertEquals(res.calibrations, again.calibrations)
    }

    @Test
    fun `同作品内音频改名：手动键与内嵌校准键重定位`() {
        val root = tmp.newFolder("root")
        val audio = write(File(root, "workA/audio/01.mp3"), "audio-a1")
        val script = write(File(root, "workA/台本/01.txt"), "script-a1")
        val scriptCal = scriptCal(500L)
        val embeddedCal = ScriptCalibration(offsetMs = 300L, lineCount = 3, lines = mapOf(0 to LineShift(startDelta = 100L)))
        val links = mapOf(audio.path to script.path)
        val cals = mapOf(audio.path to embeddedCal, script.path to scriptCal)
        val anchors = RelationAnchors(
            tracks = mapOf(audio.path to anchor(audio, root)),
            scripts = mapOf(script.path to anchor(script, root)),
        )
        val moved = File(root, "workA/audio/01_本番.mp3")
        assertTrue(audio.renameTo(moved))
        val tracks = listOf(tr(moved))
        val scripts = listOf(sr(script))

        val res = RelationRelocator.reconcile(root.path, tracks, scripts, links, cals, anchors)
        assertEquals(mapOf(moved.path to script.path), res.manualLinks)
        assertEquals(mapOf(moved.path to embeddedCal, script.path to scriptCal), res.calibrations)
        assertTrue(res.relocated.any { it.kind == RelationKind.MANUAL_TRACK && it.newPath == moved.path })
        // 内嵌歌词校准键跟着音频走（恢复成 track 锚点，而不是当成台本）
        assertTrue(res.relocated.any { it.kind == RelationKind.CALIBRATION && it.oldPath == audio.path && it.newPath == moved.path })
        assertTrue(res.anchors.tracks.containsKey(moved.path))
    }

    // ---------- 绝不能跨作品误关联 ----------

    @Test
    fun `原作品还在时同名同内容台本在其他作品里也不会被挪过去`() {
        val root = tmp.newFolder("root")
        val audio = write(File(root, "workA/audio/01.mp3"), "audio-a1")
        val oldScript = write(File(root, "workA/台本/01.txt"), "shared script body")
        val sameInB = write(File(root, "workB/台本/01.txt"), "shared script body")
        val link = mapOf(audio.path to oldScript.path)
        val cal = mapOf(oldScript.path to scriptCal(900L))
        val anchors = RelationAnchors(
            tracks = mapOf(audio.path to anchor(audio, root)),
            scripts = mapOf(oldScript.path to anchor(oldScript, root)),
        )
        // workA 的台本被删，但 workA 仍有音频；workB 有一份内容完全相同的台本
        assertTrue(oldScript.delete())
        val tracks = listOf(tr(audio))
        val scripts = listOf(sr(sameInB))

        val res = RelationRelocator.reconcile(root.path, tracks, scripts, link, cal, anchors)
        assertEquals("不得把 workA 的手动指定挪到 workB 的台本", link, res.manualLinks)
        assertEquals("不得把 workA 的校准挪到 workB 的台本", cal, res.calibrations)
        assertTrue(res.relocated.isEmpty())
        assertTrue(res.skipped.any { it.contains("同作品") })
    }

    @Test
    fun `同作品内同名但内容不同的文件不会被当替代`() {
        val root = tmp.newFolder("root")
        val oldScript = write(File(root, "workA/台本/01.txt"), "old script")
        val replacement = write(File(root, "workA/台本/01_新.txt"), "completely different script")
        val anchors = RelationAnchors(scripts = mapOf(oldScript.path to anchor(oldScript, root)))
        val cals = mapOf(oldScript.path to scriptCal(700L))
        assertTrue(oldScript.delete())

        val res = RelationRelocator.reconcile(
            root.path,
            tracks = listOf(tr(write(File(root, "workA/audio/01.mp3"), "a"))),
            scripts = listOf(sr(replacement)),
            manualLinks = emptyMap(),
            calibrations = cals,
            anchors = anchors,
        )
        assertEquals(cals, res.calibrations)
        assertTrue(res.relocated.isEmpty())
        assertTrue(res.skipped.isNotEmpty())
    }

    @Test
    fun `同作品有多个同指纹候选时不自动选`() {
        val root = tmp.newFolder("root")
        val oldScript = write(File(root, "workA/台本/01.txt"), "same body")
        val anchors = RelationAnchors(scripts = mapOf(oldScript.path to anchor(oldScript, root)))
        val cals = mapOf(oldScript.path to scriptCal(400L))
        assertTrue(oldScript.delete())
        val copy1 = write(File(root, "workA/台本/副本A.txt"), "same body")
        val copy2 = write(File(root, "workA/台本/副本B.txt"), "same body")

        val res = RelationRelocator.reconcile(
            root.path,
            tracks = listOf(tr(write(File(root, "workA/audio/01.mp3"), "a"))),
            scripts = listOf(sr(copy1), sr(copy2)),
            manualLinks = emptyMap(),
            calibrations = cals,
            anchors = anchors,
        )
        assertEquals(cals, res.calibrations)
        assertTrue(res.relocated.isEmpty())
        assertTrue(res.skipped.any { it.contains("2 个内容一致的候选") })
    }

    // ---------- 整目录迁移 / 换根目录 ----------

    @Test
    fun `整个作品文件夹改名时按作品内相对路径加指纹重定位`() {
        val root = tmp.newFolder("root")
        val audio = write(File(root, "workA/audio/01.mp3"), "audio-a1")
        val script = write(File(root, "workA/台本/01.txt"), "script-a1")
        val decoy = write(File(root, "workB/台本/01.txt"), "different-b")
        val cal = scriptCal(2200L)
        val links = mapOf(audio.path to script.path)
        val cals = mapOf(script.path to cal)
        val anchors = RelationAnchors(
            tracks = mapOf(audio.path to anchor(audio, root)),
            scripts = mapOf(script.path to anchor(script, root)),
        )
        val oldWork = File(root, "workA")
        val newWork = File(root, "workA_改名")
        assertTrue(oldWork.renameTo(newWork))
        val newAudio = File(newWork, "audio/01.mp3")
        val newScript = File(newWork, "台本/01.txt")

        val res = RelationRelocator.reconcile(
            root.path,
            tracks = listOf(tr(newAudio)),
            scripts = listOf(sr(newScript), sr(decoy)),
            manualLinks = links,
            calibrations = cals,
            anchors = anchors,
        )
        assertEquals(mapOf(newAudio.path to newScript.path), res.manualLinks)
        assertEquals(mapOf(newScript.path to cal), res.calibrations)
        assertTrue(res.relocated.any { it.kind == RelationKind.MANUAL_TRACK && it.how == RelocationHow.WHOLE_WORK })
        assertTrue(res.relocated.any { it.kind == RelationKind.MANUAL_SCRIPT && it.how == RelocationHow.WHOLE_WORK })
        assertTrue(res.relocated.any { it.kind == RelationKind.CALIBRATION && it.how == RelocationHow.WHOLE_WORK })
    }

    @Test
    fun `曲库根目录换位置时按相对路径重定位`() {
        val root1 = tmp.newFolder("root1")
        val audio = write(File(root1, "workA/audio/01.mp3"), "audio-a1")
        val script = write(File(root1, "workA/台本/01.txt"), "script-a1")
        val cal = scriptCal(800L)
        val links = mapOf(audio.path to script.path)
        val cals = mapOf(script.path to cal)
        val anchors = RelationAnchors(
            tracks = mapOf(audio.path to anchor(audio, root1)),
            scripts = mapOf(script.path to anchor(script, root1)),
        )
        val root2 = tmp.newFolder("root2")
        // 模拟整库搬到新位置（旧根不再存在）：复制到新根后删掉旧根
        root1.copyRecursively(root2, overwrite = true)
        assertTrue(root1.deleteRecursively())
        val newAudio = File(root2, "workA/audio/01.mp3")
        val newScript = File(root2, "workA/台本/01.txt")

        val res = RelationRelocator.reconcile(
            root2.path,
            tracks = listOf(tr(newAudio)),
            scripts = listOf(sr(newScript)),
            manualLinks = links,
            calibrations = cals,
            anchors = anchors,
        )
        assertEquals(mapOf(newAudio.path to newScript.path), res.manualLinks)
        assertEquals(mapOf(newScript.path to cal), res.calibrations)
        assertTrue(res.relocated.all { it.how == RelocationHow.REL_PATH })
        // 锚点根路径刷新到新根
        assertEquals(root2.path, res.anchors.tracks[newAudio.path]!!.rootPath)
        assertEquals(root2.path, res.anchors.scripts[newScript.path]!!.rootPath)
    }

    // ---------- 冲突 / 老数据 ----------

    @Test
    fun `重定位目标已被另一条手动指定占用时不覆盖`() {
        val root = tmp.newFolder("root")
        val oldAudio = write(File(root, "workA/audio/01.mp3"), "shared audio content")
        val keepAudio = write(File(root, "workA/audio/02.mp3"), "shared audio content")
        val script1 = write(File(root, "workA/台本/01.txt"), "script-1")
        val script2 = write(File(root, "workA/台本/02.txt"), "script-2")
        val links = mapOf(oldAudio.path to script1.path, keepAudio.path to script2.path)
        val anchors = RelationAnchors(tracks = mapOf(oldAudio.path to anchor(oldAudio, root)))
        assertTrue(oldAudio.delete())
        // 只剩 keepAudio 一个同指纹候选，旧音频会想挪到 keepAudio.path——但它已有手动指定
        val res = RelationRelocator.reconcile(
            root.path,
            tracks = listOf(tr(keepAudio)),
            scripts = listOf(sr(script1), sr(script2)),
            manualLinks = links,
            calibrations = emptyMap(),
            anchors = anchors,
        )
        assertEquals(links, res.manualLinks)
        assertTrue(res.relocated.none { it.kind == RelationKind.MANUAL_TRACK })
        assertTrue(res.skipped.any { it.contains("已被占用") })
    }

    @Test
    fun `老数据没有锚点时先补锚点不改路径`() {
        val root = tmp.newFolder("root")
        val audio = write(File(root, "workA/audio/01.mp3"), "audio-a1")
        val script = write(File(root, "workA/台本/01.txt"), "script-a1")
        val links = mapOf(audio.path to script.path)
        val cals = mapOf(script.path to scriptCal(300L))

        val res = RelationRelocator.reconcile(
            root.path,
            tracks = listOf(tr(audio)),
            scripts = listOf(sr(script)),
            manualLinks = links,
            calibrations = cals,
            anchors = RelationAnchors(),
        )
        assertEquals(links, res.manualLinks)
        assertEquals(cals, res.calibrations)
        assertTrue(res.relocated.isEmpty())
        assertTrue(res.anchors.tracks.containsKey(audio.path))
        assertTrue(res.anchors.scripts.containsKey(script.path))
        assertEquals("workA" + File.separator + "台本" + File.separator + "01.txt", res.anchors.scripts[script.path]!!.relPath)
    }

    @Test
    fun `锚点缺失的失效关系不会乱猜`() {
        val root = tmp.newFolder("root")
        val sameNameOther = write(File(root, "workA/台本/01.txt"), "another script")
        val missing = File(root, "workA/台本/gone.txt").path
        val cals = mapOf(missing to scriptCal(300L))
        val res = RelationRelocator.reconcile(
            root.path,
            tracks = listOf(tr(write(File(root, "workA/audio/01.mp3"), "a"))),
            scripts = listOf(sr(sameNameOther)),
            manualLinks = emptyMap(),
            calibrations = cals,
            anchors = RelationAnchors(),
        )
        assertEquals(cals, res.calibrations)
        assertTrue(res.relocated.isEmpty())
        assertTrue(res.skipped.any { it.contains("没有身份锚点") })
    }

    @Test
    fun `主路径变成另一条曲目的备选格式时映射到其主曲目键`() {
        val root = tmp.newFolder("root")
        val mp3 = write(File(root, "workA/audio/01.mp3"), "audio-a1")
        val wav = write(File(root, "workA/audio/01.wav"), "audio-a1-wav")
        val script = write(File(root, "workA/台本/01.txt"), "script-a1")
        // 之前主键是 wav，现在扫描把 mp3 当主曲目、wav 落进 altPaths
        val links = mapOf(wav.path to script.path)
        val anchors = RelationAnchors(tracks = mapOf(wav.path to anchor(wav, root)))
        val track = tr(mp3).copy(altPaths = listOf(wav.path))
        val res = RelationRelocator.reconcile(
            root.path,
            tracks = listOf(track),
            scripts = listOf(sr(script)),
            manualLinks = links,
            calibrations = emptyMap(),
            anchors = anchors,
        )
        assertEquals(mapOf(mp3.path to script.path), res.manualLinks)
        assertTrue(res.relocated.any { it.kind == RelationKind.MANUAL_TRACK && it.newPath == mp3.path })
    }
}
