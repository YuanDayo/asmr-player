package com.kiite.desktop

import com.kiite.player.core.FileAnchors
import java.io.File
import java.lang.management.ManagementFactory
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * M0 性能门禁基准：5,000 文件「元数据 + 锚点」扫描吞吐、跨重启增量扫描与 FileAnchors 后台补算速率。
 *
 * 开启方式：JAVA_TOOL_OPTIONS="-Dkiite.benchmark.out=<结果 json 路径>"
 */
class LibraryScanBenchmarkTest {

    @Test
    fun benchmark5000FilesFullAndIncrementalScan() {
        val outProp = System.getProperty("kiite.benchmark.out")
        assumeTrue("未设置 kiite.benchmark.out，跳过 5000 文件基准", !outProp.isNullOrBlank())

        val benchRoot = Files.createTempDirectory("kiite-bench-5000-").toFile()
        val workLib = File(benchRoot, "library").apply { mkdirs() }
        try {
            val genStart = System.currentTimeMillis()
            // 100 个作品目录 × 每个 50 首 = 5,000 个 WAV
            for (w in 0 until 100) {
                val wd = File(workLib, "RJ%07d 作品%03d".format(w, w))
                for (t in 0 until 50) {
                    val f = File(wd, "track_%03d.wav".format(t))
                    TestEnv.writeWav(f, durationSec = 0.25, sampleRate = 8000, filler = (w + t).toByte())
                }
            }
            val genMs = System.currentTimeMillis() - genStart

            val envDir = File(benchRoot, "appdata").apply { mkdirs() }
            val osBean = ManagementFactory.getOperatingSystemMXBean()
            val cpuModel = System.getenv("PROCESSOR_IDENTIFIER") ?: osBean.arch

            val env1 = TestEnv(envDir)
            val rootRec = env1.library.registerRoot(workLib.absolutePath)
            val t1 = System.currentTimeMillis()
            val full1 = env1.library.scan(fullRescan = true)
            val fullMs = System.currentTimeMillis() - t1
            val workCount = env1.library.listWorks().size
            val trackCount = env1.db.queryFirstOrNull("SELECT COUNT(*) AS c FROM tracks")?.long("c") ?: 0L
            val anchoredCount = env1.db.queryFirstOrNull("SELECT COUNT(*) AS c FROM tracks WHERE anchor_fp != ''")?.long("c") ?: 0L

            // 增量扫描（未改动）
            val t2 = System.currentTimeMillis()
            env1.library.scan(fullRescan = false)
            val incrCleanMs = System.currentTimeMillis() - t2
            env1.close()

            // 跨重启后再次增量扫描（验证 previous 快照重建与数据库索引一致）
            val env2 = TestEnv(envDir)
            val t3 = System.currentTimeMillis()
            env2.library.scan(fullRescan = false)
            val incrRestartMs = System.currentTimeMillis() - t3

            // 修改 100 个文件后的增量扫描
            for (i in 0 until 100) {
                TestEnv.writeWav(File(workLib, "RJ%07d 作品%03d/track_010.wav".format(i, i)), durationSec = 0.3, filler = (i + 9).toByte())
            }
            val t4 = System.currentTimeMillis()
            env2.library.scan(fullRescan = false)
            val incrDirty100Ms = System.currentTimeMillis() - t4
            env2.close()

            // FileAnchors 后台分阶段补算独立吞吐抽样（500 文件）
            val anchorFiles = (0 until 10).flatMap { wd ->
                File(workLib, "RJ%07d 作品%03d".format(wd, wd)).listFiles()?.filter { it.extension == "wav" }?.take(50) ?: emptyList()
            }.distinct().take(500)
            val aStart = System.nanoTime()
            var nonNullAnchors = 0
            for (f in anchorFiles) {
                if (!FileAnchors.fingerprint(f).isNullOrBlank()) nonNullAnchors++
            }
            val anchorSec = (System.nanoTime() - aStart) / 1_000_000_000.0
            val anchorBytes = anchorFiles.sumOf { it.length() }
            assertEquals(anchorFiles.size, nonNullAnchors)

            val json = buildString {
                appendLine("{")
                appendLine("  \"cpu\": \"${cpuModel.replace("\\", "\\\\").replace("\"", "'")}\",")
                appendLine("  \"cores\": ${Runtime.getRuntime().availableProcessors()},")
                appendLine("  \"javaVersion\": \"${System.getProperty("java.version")}\",")
                appendLine("  \"generate5000FilesMs\": $genMs,")
                appendLine("  \"fullScanWithMetadataAndAnchorsMs\": $fullMs,")
                appendLine("  \"incrementalCleanMs\": $incrCleanMs,")
                appendLine("  \"incrementalAfterRestartMs\": $incrRestartMs,")
                appendLine("  \"incrementalDirty100Ms\": $incrDirty100Ms,")
                appendLine("  \"worksPersisted\": $workCount,")
                appendLine("  \"tracksPersisted\": $trackCount,")
                appendLine("  \"anchoredTracks\": $anchoredCount,")
                appendLine("  \"fullScanFilesPerSec\": ${(5000.0 * 1000.0 / fullMs).toInt()},")
                appendLine("  \"anchorSampleCount\": ${anchorFiles.size},")
                appendLine("  \"anchorSampleBytes\": $anchorBytes,")
                appendLine("  \"anchorSampleSeconds\": $anchorSec,")
                appendLine("  \"anchorFilesPerSec\": ${(anchorFiles.size / anchorSec).toInt()},")
                appendLine("  \"passBudget60s\": ${fullMs <= 60_000L}")
                appendLine("}")
            }
            val outFile = File(outProp)
            outFile.parentFile?.mkdirs()
            outFile.writeText(json, Charsets.UTF_8)
            println("[BENCH]\n$json")

            assertEquals(5000L, trackCount)
            assertEquals(5000L, anchoredCount)
            assertTrue("5,000 首含元数据与锚点全量扫描耗时 ${fullMs}ms 超过 60 秒预算", fullMs <= 60_000L)
            assertEquals(100, workCount)
        } finally {
            benchRoot.deleteRecursively()
        }
    }
}
