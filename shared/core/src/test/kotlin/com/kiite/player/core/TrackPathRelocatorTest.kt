package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** E4：曲目 / 作品路径变化后的保守重定位。 */
class TrackPathRelocatorTest {

    private fun track(
        path: String,
        folderPath: String,
        folderName: String,
        name: String = path.substringAfterLast('/'),
        altPaths: List<String> = emptyList(),
    ): TrackEntry = TrackEntry(
        path = path,
        name = name,
        folderPath = folderPath,
        folderName = folderName,
        sizeBytes = 100L,
        modifiedMs = 1L,
        altPaths = altPaths,
    )

    private fun project(path: String, name: String, code: String? = TextUtils.workCode(name)): ProjectEntry =
        ProjectEntry(path = path, name = name, code = code, trackCount = 1, scriptCount = 0)

    private fun scan(root: String, projects: List<ProjectEntry>, tracks: List<TrackEntry>): ScanResult =
        ScanResult(rootPath = root, scannedAtMs = 1L, projects = projects, tracks = tracks)

    @Test
    fun `换曲库根目录后按作品内相对路径重定位`() {
        val oldRoot = "/old/ASMR"
        val oldProject = "$oldRoot/RJ001 作品A"
        val oldTrack = "$oldProject/01 第一章/a.mp3"
        val newRoot = "/new/ASMR"
        val newProject = "$newRoot/RJ001 作品A"
        val newTrack = "$newProject/01 第一章/a.mp3"
        val scan = scan(
            newRoot,
            listOf(project(newProject, "RJ001 作品A")),
            listOf(track(newTrack, "$newProject/01 第一章", "01 第一章")),
        )
        val result = TrackPathRelocator.plan(mapOf(oldTrack to oldProject), scan)
        val move = result.moves[oldTrack]
        assertEquals(newTrack, move?.newPath)
        assertEquals(newProject, move?.newProjectPath)
        assertEquals("RJ001 作品A", move?.newProjectName)
        assertTrue(result.projects.containsKey(oldProject))
    }

    @Test
    fun `作品文件夹改名但编号不变时仍能重定位`() {
        val oldProject = "/old/ASMR/RJ123456 旧名字"
        val oldTrack = "$oldProject/第1章/x.mp3"
        val newRoot = "/new/ASMR"
        val newProject = "$newRoot/RJ123456 新名字"
        val newTrack = "$newProject/第1章/x.mp3"
        val scan = scan(
            newRoot,
            listOf(project(newProject, "RJ123456 新名字")),
            listOf(track(newTrack, "$newProject/第1章", "第1章")),
        )
        val result = TrackPathRelocator.plan(mapOf(oldTrack to oldProject), scan)
        assertEquals(newTrack, result.moves[oldTrack]?.newPath)
        assertEquals(newProject, result.moves[oldTrack]?.newProjectPath)
        assertEquals("RJ123456 新名字", result.moves[oldTrack]?.newProjectName)
    }

    @Test
    fun `路径仍在原位时不产生移动`() {
        val projectPath = "/lib/RJ001 作品A"
        val trackPath = "$projectPath/a.mp3"
        val scan = scan(
            "/lib",
            listOf(project(projectPath, "RJ001 作品A")),
            listOf(track(trackPath, projectPath, "RJ001 作品A")),
        )
        val result = TrackPathRelocator.plan(mapOf(trackPath to projectPath), scan)
        assertTrue(result.isEmpty)
    }

    @Test
    fun `没有作品线索时按父文件夹名加文件名全库唯一匹配`() {
        val newRoot = "/lib"
        val projectPath = "$newRoot/RJ001 作品A"
        val newTrack = "$projectPath/第1章/01.mp3"
        val scan = scan(
            newRoot,
            listOf(project(projectPath, "RJ001 作品A")),
            listOf(track(newTrack, "$projectPath/第1章", "第1章")),
        )
        val oldTrack = "/old/RJ001 作品A/第1章/01.mp3"
        val result = TrackPathRelocator.plan(mapOf(oldTrack to ""), scan)
        assertEquals(newTrack, result.moves[oldTrack]?.newPath)
    }

    @Test
    fun `全库存在同名同文件夹曲目时保持不动避免误配`() {
        val newRoot = "/lib"
        val p1 = "$newRoot/RJ001 甲"
        val p2 = "$newRoot/RJ002 乙"
        val t1 = "$p1/第1章/01.mp3"
        val t2 = "$p2/第1章/01.mp3"
        val scan = scan(
            newRoot,
            listOf(project(p1, "RJ001 甲"), project(p2, "RJ002 乙")),
            listOf(
                track(t1, "$p1/第1章", "第1章"),
                track(t2, "$p2/第1章", "第1章"),
            ),
        )
        val result = TrackPathRelocator.plan(mapOf("/old/某作品/第1章/01.mp3" to ""), scan)
        assertTrue(result.isEmpty)
    }

    @Test
    fun `作品内同名文件有歧义时不猜`() {
        val oldProject = "/old/RJ001 作品"
        val oldTrack = "$oldProject/01.mp3"
        val newRoot = "/new"
        val newProject = "$newRoot/RJ001 作品"
        val scan = scan(
            newRoot,
            listOf(project(newProject, "RJ001 作品")),
            listOf(
                track("$newProject/A/01.mp3", "$newProject/A", "A"),
                track("$newProject/B/01.mp3", "$newProject/B", "B"),
            ),
        )
        val result = TrackPathRelocator.plan(mapOf(oldTrack to oldProject), scan)
        assertFalse(result.moves.containsKey(oldTrack))
    }

    @Test
    fun `旧路径是备选格式时按现有曲目的主路径跳过`() {
        val projectPath = "/lib/RJ001 作品A"
        val main = "$projectPath/a.mp3"
        val alt = "$projectPath/a.wav"
        val scan = scan(
            "/lib",
            listOf(project(projectPath, "RJ001 作品A")),
            listOf(track(main, projectPath, "RJ001 作品A", altPaths = listOf(alt))),
        )
        val result = TrackPathRelocator.plan(mapOf(alt to projectPath), scan)
        assertTrue(result.isEmpty)
    }
}
