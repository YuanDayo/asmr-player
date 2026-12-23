package com.kiite.player.core

import com.kiite.player.data.AppDataAssets
import com.kiite.player.data.AppSettings
import com.kiite.player.data.BackupStore
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * F：可重复的纯 JVM 性能基线（不是严格 benchmark，只钉住数量级，防止回归）。
 *
 * 输出 `PERF ...` 行方便脚本 / 报告摘录；阈值放得很宽（约慢一个数量级才会失败），
 * 避免 CI 机器性能抖动造成误报。真机扫描/滚动/内存/帧率见 docs/performance-report.md
 * 与设备端 `scripts/perf_probe.sh`（本机无设备时保持待验证）。
 */
class PerformanceBaselineTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun makeLibrary(root: File, projects: Int, tracks: Int) {
        repeat(projects) { p ->
            val dir = File(root, "RJ%06d 作品%d".format(p + 1, p + 1))
            dir.mkdirs()
            repeat(tracks) { t ->
                File(dir, "%02d track.wav".format(t + 1)).writeBytes(ByteArray(8))
            }
            File(dir, "story.txt").writeText("第一行台词内容\n第二行台词内容")
            File(dir, "cover.jpg").writeBytes(ByteArray(16))
        }
    }

    private fun ms(block: () -> Unit): Long {
        val t0 = System.nanoTime()
        block()
        return (System.nanoTime() - t0) / 1_000_000L
    }

    @Test
    fun `大曲库扫描与无变化重扫耗时基线`() {
        val root = tmp.newFolder("perf-scan")
        makeLibrary(root, projects = 60, tracks = 10)

        lateinit var first: ScanResult
        val firstMs = ms { first = LibraryScanner().scan(root) }
        val rescanMs = ms { LibraryScanner().scan(root, previous = first) }
        println("PERF scan_600_tracks_first_ms=$firstMs")
        println("PERF scan_600_tracks_unchanged_rescan_ms=$rescanMs")

        assertTrue(first.projectCount == 60)
        assertTrue(first.trackCount == 600)
        // 宽松上限：只拦截「复杂度写坏」级别的回归
        assertTrue("首次扫描 600 首耗时异常：${firstMs}ms", firstMs < 15_000L)
        assertTrue("无变化重扫耗时异常：${rescanMs}ms", rescanMs < 15_000L)
    }

    @Test
    fun `备份清单生成 校验 编解码耗时基线`() {
        val payload = buildString {
            // 单文件约 64KB，覆盖白名单 19 个文件
            val line = "{\"id\":1,\"note\":\"" + "x".repeat(80) + "\"},\n"
            repeat(800) { append(line) }
        }
        val appData = AppDataAssets.FILES.associate { it.name to payload }
        val backup = BackupStore.buildV2(
            exportedAt = 1_700_000_000_000L,
            appVersion = "test",
            settings = AppSettings(),
            avatarBase64 = "A".repeat(16 * 1024),
            dlsiteCookies = emptyMap(),
            includesCredentials = false,
            dlsitePurchases = emptyList(),
            works = emptyList(),
            appData = appData,
        )
        val validateMs = ms { BackupStore.validate(backup) }
        lateinit var encoded: String
        val encodeMs = ms { encoded = BackupStore.encode(backup) }
        val decodeMs = ms { BackupStore.decode(encoded) }
        println("PERF backup_validate_19_files_ms=$validateMs")
        println("PERF backup_encode_19_files_ms=$encodeMs")
        println("PERF backup_decode_19_files_ms=$decodeMs")
        println("PERF backup_encoded_bytes=${encoded.length}")
        assertTrue(BackupStore.validate(backup).compatible)
        assertTrue("备份校验耗时异常：${validateMs}ms", validateMs < 8_000L)
        assertTrue("备份编码耗时异常：${encodeMs}ms", encodeMs < 8_000L)
        assertTrue("备份解码耗时异常：${decodeMs}ms", decodeMs < 8_000L)
    }

    @Test
    fun `台本匹配 500 首规模单轮耗时基线`() {
        val dir = "/lib/RJ001"
        val scripts = (0 until 50).map {
            ScriptRef(
                path = "$dir/story$it.txt",
                name = "story$it.txt",
                folderPath = dir,
                format = ScriptFormat.TXT,
                sizeBytes = 128,
                modifiedMs = 0,
            )
        }
        val tracks = (0 until 500).map { i ->
            DiscoveredTrack(
                path = "$dir/%03d track.wav".format(i + 1),
                name = "%03d track.wav".format(i + 1),
                folderPath = dir,
                folderName = "RJ001",
                sizeBytes = 8,
                modifiedMs = 0,
            )
        }
        var matched = 0
        val matchMs = ms {
            matched = ScriptMatcher().associate(tracks, scripts, "/lib").first.count { it.hasScript }
        }
        println("PERF script_match_500_tracks_vs_50_scripts_ms=$matchMs")
        assertTrue(matchMs < 8_000L)
        assertTrue(matched in 0..500)
    }
}
