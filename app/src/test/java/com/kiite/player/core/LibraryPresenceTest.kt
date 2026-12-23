package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** C6：路径变化按作品编号关联、缺失只报告不删数据、相似标题不自动合并。 */
class LibraryPresenceTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun ref(path: String, name: String, code: String? = null) = ProjectRef(path, name, code)

    @Test
    fun `路径未变时没有变化报告`() {
        val before = listOf(ref("/lib/RJ001 作品", "RJ001 作品", "RJ001"))
        val after = listOf(ref("/lib/RJ001 作品", "RJ001 作品", "RJ001"))
        assertTrue(LibraryPresence.compare(before, after).empty)
    }

    @Test
    fun `作品编号相同而路径变化记为疑似移动`() {
        val before = listOf(ref("/lib/RJ001 旧名", "RJ001 旧名", "RJ001"))
        val after = listOf(ref("/lib/RJ001 新名", "RJ001 新名", "RJ001"))
        val report = LibraryPresence.compare(before, after)
        assertTrue(report.missing.isEmpty())
        assertEquals(1, report.moved.size)
        assertEquals("作品编号", report.moved.first().matchedBy)
        assertEquals("/lib/RJ001 新名", report.moved.first().current.path)
    }

    @Test
    fun `编号缺失时按同名文件夹报告疑似移动`() {
        val before = listOf(ref("/lib/雨音作品", "雨音作品"))
        val after = listOf(ref("/lib/整理/雨音作品", "雨音作品"))
        val report = LibraryPresence.compare(before, after)
        assertTrue(report.missing.isEmpty())
        assertEquals(1, report.moved.size)
        assertEquals("文件夹名", report.moved.first().matchedBy)
    }

    @Test
    fun `找不到对应项时记为未见到而不是删除`() {
        val before = listOf(
            ref("/lib/A", "A", "RJ001"),
            ref("/lib/B", "B", "RJ002"),
        )
        val after = listOf(ref("/lib/B", "B", "RJ002"))
        val report = LibraryPresence.compare(before, after)
        assertEquals(1, report.missing.size)
        assertEquals("/lib/A", report.missing.first().path)
        assertTrue(report.moved.isEmpty())
    }

    @Test
    fun `相似标题的不同作品不合并`() {
        // 两个不同一级目录、标题相同的作品仍然是两个项目（只按路径分组，不按标题合并）
        val root = tmp.newFolder("lib")
        val dirA = tmp.newFolder("lib", "WorksA", "雨音")
        val dirB = tmp.newFolder("lib", "WorksB", "雨音")
        fun track(folder: File) = TrackEntry(
            path = File(folder, "01.mp3").path,
            name = "01.mp3",
            folderPath = folder.path,
            folderName = folder.name,
            sizeBytes = 100,
            modifiedMs = 0,
        )
        val tracks = listOf(track(dirA), track(dirB))
        val projects = ProjectGrouper.group(root.path, tracks)
        assertEquals(2, projects.size)
        // 名字相同/相近的两组曲目分别归到各自的一级目录，不按标题合并
        assertEquals(listOf("WorksA", "WorksB"), projects.map { it.name })
        assertEquals(2, projects.map { it.path }.distinct().size)
    }

    @Test
    fun `重复识别只按曲目文件 不依赖作品标题`() {
        val projectA = ProjectEntry("/lib/A", "同名作品", trackCount = 1, scriptCount = 0)
        val projectB = ProjectEntry("/lib/B", "同名作品", trackCount = 1, scriptCount = 0)
        val audit = LibraryAudit.audit(listOf(projectA, projectB)) { p ->
            val file = if (p.path == "/lib/A") "01 雨.mp3" else "01 雨.wav"
            listOf(
                TrackEntry(
                    path = p.path + "/" + file,
                    name = file,
                    folderPath = p.path,
                    folderName = p.name,
                    sizeBytes = 3_000_000,
                    modifiedMs = 0,
                ),
            )
        }
        // 仅作品标题相同、曲目文件名不同 → 不算重复
        assertTrue(audit.duplicates.isEmpty())

        val sameAudit = LibraryAudit.audit(listOf(projectA, projectB)) { p ->
            val file = "01 雨.mp3"
            listOf(
                TrackEntry(
                    path = p.path + "/" + file,
                    name = file,
                    folderPath = p.path,
                    folderName = p.name,
                    sizeBytes = 3_000_000,
                    modifiedMs = 0,
                ),
            )
        }
        assertEquals(1, sameAudit.duplicates.size)
        assertEquals(LibraryAudit.DuplicateBasis.STRONG_SAME_NAME_AND_SIZE, sameAudit.duplicates.first().basis)
        assertTrue(sameAudit.duplicates.first().strong)

        val weakAudit = LibraryAudit.audit(listOf(projectA, projectB)) { p ->
            val file = "01 雨.mp3"
            listOf(
                TrackEntry(
                    path = p.path + "/" + file,
                    name = file,
                    folderPath = p.path,
                    folderName = p.name,
                    sizeBytes = if (p.path == "/lib/A") 3_000_000 else 2_000_000,
                    modifiedMs = 0,
                ),
            )
        }
        assertEquals(1, weakAudit.duplicates.size)
        assertEquals(LibraryAudit.DuplicateBasis.CANDIDATE_SAME_NAME, weakAudit.duplicates.first().basis)
        assertFalse(weakAudit.duplicates.first().strong)
    }
}
