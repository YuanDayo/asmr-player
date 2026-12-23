package com.kiite.player.domain

import com.kiite.player.core.ParsedScript
import com.kiite.player.core.ProjectEntry
import com.kiite.player.core.ScanResult
import com.kiite.player.core.ScriptFormat
import com.kiite.player.data.AppSettings
import com.kiite.player.data.LibraryDataSource
import java.io.File
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** C6：扫描结果变化时控制器生成「缺失 / 疑似移动」报告（不删任何数据）。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LibraryPresenceFlowTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private class FakeRepo(var result: ScanResult) : LibraryDataSource {
        override suspend fun scan(
            root: File,
            isCancelled: () -> Boolean,
            onProgress: ((com.kiite.player.core.ScanProgress) -> Unit)?,
            previous: ScanResult?,
        ): ScanResult = result
        override suspend fun loadCache(): ScanResult? = null
        override suspend fun parseScript(path: String): ParsedScript = ParsedScript(ScriptFormat.UNKNOWN, "")
        override suspend fun readEmbeddedLyrics(trackPath: String): String? = null
        override suspend fun countAudioFiles(dir: File): Int = 0
        override fun extractZip(archivePath: String, intoDir: File?): Int = 0
        override suspend fun loadManualLinks(): Map<String, String> = emptyMap()
        override suspend fun saveManualLink(trackPath: String, scriptPath: String) = Unit
        override suspend fun clearManualLink(trackPath: String) = Unit
    }

    private fun result(root: String, projects: List<ProjectEntry>) =
        ScanResult(rootPath = root, scannedAtMs = 0, projects = projects)

    private fun project(path: String, name: String, code: String? = null) =
        ProjectEntry(path = path, name = name, code = code, trackCount = 1, scriptCount = 0)

    @Test
    fun `第二次扫描报告作品移动与缺失`() {
        val root = tmp.newFolder("lib").canonicalPath
        val repo = FakeRepo(
            result(
                root,
                listOf(
                    project("$root/RJ001 旧名", "RJ001 旧名", "RJ001"),
                    project("$root/RJ002 消失", "RJ002 消失", "RJ002"),
                ),
            ),
        )
        val scope = TestScope()
        val controller = LibraryController(
            repo = repo,
            scope = scope,
            settings = { AppSettings(rootPath = root) },
            notify = {},
            setBusy = { _, _ -> },
            onScanReady = {},
        )
        controller.rescan()
        scope.runCurrent()
        assertTrue("首次扫描没有可对比的历史", controller.presence.value.empty)

        // 第二次：RJ001 搬到新路径，RJ002 不见了
        repo.result = result(
            root,
            listOf(project("$root/RJ001 新名", "RJ001 新名", "RJ001")),
        )
        controller.rescan()
        scope.runCurrent()
        val presence = controller.presence.value
        assertEquals(1, presence.moved.size)
        assertEquals("作品编号", presence.moved.first().matchedBy)
        assertEquals("$root/RJ001 旧名", presence.moved.first().previous.path)
        assertEquals(1, presence.missing.size)
        assertEquals("$root/RJ002 消失", presence.missing.first().path)
        // 缺失作品未被从曲库数据里删除（rawScan 只有新结果；旧路径的元数据由各 Store 按编号保存）
        assertFalse(controller.presence.value.empty)
    }
}
