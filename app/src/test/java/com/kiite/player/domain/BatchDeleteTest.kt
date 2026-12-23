package com.kiite.player.domain

import androidx.compose.runtime.mutableStateOf
import com.kiite.player.core.ParsedScript
import com.kiite.player.core.ScanResult
import com.kiite.player.core.ScriptFormat
import com.kiite.player.core.TrackEntry
import com.kiite.player.data.AppSettings
import com.kiite.player.data.LibraryDataSource
import java.io.File
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** C5：批量删除给出部分失败报告；批量恢复只写一次隐藏集合。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class BatchDeleteTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private class FakeRepo(
        private val result: ScanResult,
        private val failDelete: Boolean = false,
    ) : LibraryDataSource {
        var saveHiddenCalls = 0
        var savedHidden: Set<String> = emptySet()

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
        override suspend fun loadHiddenProjects(): Set<String> = savedHidden
        override suspend fun saveHiddenProjects(paths: Set<String>) {
            saveHiddenCalls++
            savedHidden = paths
        }
        override suspend fun deleteProjectFiles(path: String): Boolean = !failDelete
    }

    private fun setup(root: File, project: File, failDelete: Boolean = false): Triple<TestScope, LibraryController, FakeRepo> {
        val rootPath = root.canonicalPath
        val projectPath = project.canonicalPath
        val track = TrackEntry(
            path = File(projectPath, "01.mp3").path,
            name = "01.mp3",
            folderPath = projectPath,
            folderName = project.name,
            sizeBytes = 10,
            modifiedMs = 0,
        )
        val result = ScanResult(rootPath = rootPath, scannedAtMs = 0, tracks = listOf(track))
        val repo = FakeRepo(result, failDelete)
        val scope = TestScope()
        val controller = LibraryController(
            repo = repo,
            scope = scope,
            settings = { AppSettings(rootPath = rootPath) },
            notify = {},
            setBusy = { _, _ -> },
            onScanReady = {},
        )
        controller.rescan()
        scope.runCurrent()
        return Triple(scope, controller, repo)
    }

    @Test
    fun `批量移除报告无效路径部分失败并保留成功项`() = runTest {
        val root = tmp.newFolder("lib")
        val project = tmp.newFolder("lib", "RJ001 A")
        val outside = tmp.newFolder("outside", "RJ002 B")
        val (scope, controller, repo) = setup(root, project)
        val removed = LinkedHashSet<String>()
        val failures = mutableListOf<BatchDeleteFailure>()
        controller.deleteProjects(
            paths = listOf(project.canonicalPath, outside.canonicalPath, root.canonicalPath),
            deleteFiles = false,
            onDone = { removed.addAll(it) },
            onFailed = { failures.addAll(it) },
        )
        scope.runCurrent()

        assertEquals(setOf(project.canonicalPath), removed)
        assertEquals(2, failures.size)
        assertEquals("不在曲库目录内或不是作品目录", failures.first().reason)
        assertEquals("RJ002 B", failures.first { it.path.contains("RJ002") }.name)
        // 移除后只重算一次，曲库为空；隐藏集合里只有成功的那一部
        assertEquals(0, controller.scan.value!!.projects.size)
        assertEquals(setOf(project.canonicalPath), repo.savedHidden)
    }

    @Test
    fun `删除文件失败时报告原因且不移除索引`() = runTest {
        val root = tmp.newFolder("lib2")
        val project = tmp.newFolder("lib2", "RJ003 C")
        val (scope, controller, _) = setup(root, project, failDelete = true)
        val removed = mutableListOf<Set<String>>()
        val failures = mutableListOf<BatchDeleteFailure>()
        controller.deleteProjects(
            paths = listOf(project.canonicalPath),
            deleteFiles = true,
            onDone = { removed.add(it) },
            onFailed = { failures.addAll(it) },
        )
        scope.runCurrent()
        assertTrue(removed.single().isEmpty())
        assertEquals(1, failures.size)
        assertTrue(failures.single().reason.contains("删除文件失败"))
        assertEquals("失败项仍留在曲库", 1, controller.scan.value!!.projects.size)
    }

    @Test
    fun `批量恢复一次写回隐藏集合`() = runTest {
        val root = tmp.newFolder("lib3")
        val project = tmp.newFolder("lib3", "RJ004 D")
        val (scope, controller, repo) = setup(root, project)
        controller.deleteProject(project.canonicalPath, deleteFiles = false)
        scope.runCurrent()
        assertEquals(0, controller.scan.value!!.projects.size)
        val callsBefore = repo.saveHiddenCalls

        controller.restoreProjects(listOf(project.canonicalPath))
        scope.runCurrent()
        assertEquals(1, controller.scan.value!!.projects.size)
        assertEquals(1, repo.saveHiddenCalls - callsBefore)
        assertTrue(repo.savedHidden.isEmpty())
    }
}
