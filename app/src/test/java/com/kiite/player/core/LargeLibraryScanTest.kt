package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * C1：大目录扫描不重复、可取消；重算分组时复用外部头图查找结果。
 */
class LargeLibraryScanTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** 建 [projects] 部作品，每部 [tracks] 首音频 + 1 个台本。 */
    private fun makeLibrary(root: File, projects: Int, tracks: Int) {
        repeat(projects) { p ->
            val dir = File(root, "RJ%06d 作品%d".format(p + 1, p + 1))
            dir.mkdirs()
            repeat(tracks) { t ->
                File(dir, "%02d track.wav".format(t + 1)).writeBytes(ByteArray(8))
            }
            File(dir, "story.txt").writeText("第一行台词内容\n第二行台词内容")
        }
    }

    @Test
    fun `大曲库扫描不制造重复项目或重复曲目`() {
        val root = tmp.newFolder("big")
        makeLibrary(root, projects = 40, tracks = 8)

        val first = LibraryScanner().scan(root)
        assertEquals(40, first.projectCount)
        assertEquals(320, first.trackCount)
        assertEquals(320, first.tracks.map { it.path }.distinct().size)
        assertEquals(40, first.projects.map { it.path }.distinct().size)
        assertTrue("每个项目都应归到自己的目录", first.projects.all { p -> p.trackCount == 8 })

        // 重复扫描（快照未变）必须复用同一批对象，而不是多出一份作品
        val second = LibraryScanner().scan(root, previous = first)
        assertEquals(40, second.projectCount)
        assertEquals(320, second.trackCount)
        assertEquals(first.tracks, second.tracks)

        // 新增一个文件后重扫：仍然只有 40 部作品、321 首（没有把旧的重复算一遍）
        Thread.sleep(5)
        File(File(root, "RJ000001 作品1"), "09 track.wav").writeBytes(ByteArray(8))
        val third = LibraryScanner().scan(root, previous = second)
        assertEquals(40, third.projectCount)
        assertEquals(321, third.trackCount)
        assertEquals(321, third.tracks.map { it.path }.distinct().size)
    }

    @Test
    fun `扫描开始前取消会抛出取消异常`() {
        val root = tmp.newFolder("cancel")
        makeLibrary(root, projects = 2, tracks = 1)

        var thrown: Throwable? = null
        try {
            LibraryScanner().scan(root, isCancelled = { true })
        } catch (e: Throwable) {
            thrown = e
        }
        assertNotNull("应抛出 ScanCancelledException", thrown)
        assertTrue(thrown is ScanCancelledException)
    }

    @Test
    fun `目录数多时进度回调会收到计数`() {
        val root = tmp.newFolder("progress")
        makeLibrary(root, projects = 30, tracks = 1)
        val seen = mutableListOf<ScanProgress>()
        LibraryScanner().scan(root, onProgress = { seen.add(it) })
        // 每 25 个目录回调一次：30 部作品 = 31 个目录，至少会回调一次
        assertTrue(seen.isNotEmpty())
        assertTrue(seen.last().dirsVisited >= 25)
    }

    @Test
    fun `重新分组时使用调用方提供的头图查找结果`() {
        val root = tmp.newFolder("group")
        val projectDir = File(root, "RJ000123 作品")
        projectDir.mkdirs()
        val track = TrackEntry(
            path = File(projectDir, "01.wav").path,
            name = "01.wav",
            folderPath = projectDir.path,
            folderName = projectDir.name,
            sizeBytes = 8,
            modifiedMs = 0,
        )
        var lookups = 0
        val projects = ProjectGrouper.group(root.path, listOf(track)) { path ->
            lookups++
            "/cached/$path.jpg"
        }
        assertEquals(1, projects.size)
        assertEquals(1, lookups)
        assertTrue(projects.first().coverPath!!.startsWith("/cached/"))
    }
}
