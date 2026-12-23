package com.kiite.player.domain

import androidx.compose.runtime.mutableStateOf
import com.kiite.player.core.ParsedScript
import com.kiite.player.core.ScanResult
import com.kiite.player.core.ScriptFormat
import com.kiite.player.data.AppSettings
import com.kiite.player.data.LibraryDataSource
import java.io.File
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** C1：扫描失败要有可见报告（scanError），成功后清空；取消不算失败。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LibraryScanErrorTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private class FakeRepo(
        var result: () -> ScanResult,
        var onScan: () -> Unit = {},
    ) : LibraryDataSource {
        override suspend fun scan(
            root: File,
            isCancelled: () -> Boolean,
            onProgress: ((com.kiite.player.core.ScanProgress) -> Unit)?,
            previous: ScanResult?,
        ): ScanResult {
            onScan()
            return result()
        }

        override suspend fun loadCache(): ScanResult? = null
        override suspend fun parseScript(path: String): ParsedScript = ParsedScript(ScriptFormat.UNKNOWN, "")
        override suspend fun readEmbeddedLyrics(trackPath: String): String? = null
        override suspend fun countAudioFiles(dir: File): Int = 0
        override fun extractZip(archivePath: String, intoDir: File?): Int = 0
        override suspend fun loadManualLinks(): Map<String, String> = emptyMap()
        override suspend fun saveManualLink(trackPath: String, scriptPath: String) = Unit
        override suspend fun clearManualLink(trackPath: String) = Unit
    }

    @Test
    fun `扫描失败时记录原因且成功后清空`() {
        val root = tmp.newFolder("lib")
        val ok = ScanResult(rootPath = root.path, scannedAtMs = 1)
        val repo = FakeRepo({ ok }, onScan = { error("磁盘读取失败") })
        val scope = TestScope()
        val controller = LibraryController(
            repo = repo,
            scope = scope,
            settings = { AppSettings(rootPath = root.path) },
            notify = {},
            setBusy = { _, _ -> },
            onScanReady = {},
        )

        controller.rescan()
        // 失败会自动重试一次，两次都失败
        scope.runCurrent()
        assertNotNull(controller.scanError.value)
        assertEquals("磁盘读取失败", controller.scanError.value)

        // 修好之后再次扫描：错误报告清空
        repo.onScan = {}
        controller.rescan()
        scope.runCurrent()
        assertNull(controller.scanError.value)
    }
}
