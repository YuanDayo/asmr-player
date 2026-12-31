package com.kiite.desktop.tools

import com.kiite.desktop.data.Database
import com.kiite.desktop.data.LibraryQuery
import com.kiite.desktop.data.PathMappingStore
import com.kiite.desktop.data.SettingsStore
import com.kiite.desktop.library.LibraryService
import com.kiite.desktop.platform.JnaVolumeProbe
import com.kiite.desktop.playback.EngineState
import com.kiite.desktop.playback.LibVlcPlaybackEngine
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.management.OperatingSystemMXBean
import java.io.File
import java.lang.management.ManagementFactory
import kotlin.math.abs
import kotlin.system.exitProcess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 独立进程内测量 M4 性能预算（libvlc 全进程单实例，结束时仅 release 一次）。 */
object PerformanceProbeTool {
    private interface PsapiApi : com.sun.jna.Library {
        fun GetProcessMemoryInfo(hProcess: Pointer, counters: Memory, cb: Int): Boolean
    }

    private val psapi: PsapiApi by lazy { Native.load("psapi", PsapiApi::class.java) }
    private val cpuBean = ManagementFactory.getOperatingSystemMXBean() as OperatingSystemMXBean

    @JvmStatic
    fun main(args: Array<String>) {
        val rc = try {
            when (args.firstOrNull()) {
                "hot-index" -> hotIndex(File(args[1]), args[2].toInt(), args[3].toInt(), File(args[4]))
                "audio-perf" -> audioPerf(File(args[1]), File(args[2]), File(args[3]), File(args[4]))
                else -> error("usage: hot-index|audio-perf")
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            2
        }
        exitProcess(rc)
    }

    private fun processMemoryMb(): Pair<Double, Double> {
        val buf = Memory(80)
        buf.setInt(0, 72)
        return if (psapi.GetProcessMemoryInfo(Kernel32.INSTANCE.GetCurrentProcess().pointer, buf, 72)) {
            val workingSetMb = buf.getLong(16) / (1024.0 * 1024.0)
            val privateMb = buf.getLong(56) / (1024.0 * 1024.0)
            workingSetMb to privateMb
        } else -1.0 to -1.0
    }

    private fun cpuPercentOver(wallNs: Long, cpuNs: Long): Double {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        return (cpuNs.toDouble() / wallNs.toDouble()) / cores * 100.0
    }

    private fun sha256(f: File): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(f.readBytes())
            .joinToString("") { "%02x".format(it) }

    private fun seedIndex(db: Database, library: LibraryService, rootId: String, worksCount: Int, tracksPerWork: Int) {
        db.inTransaction {
            for (w in 0 until worksCount) {
                val iid = "iid_bench_$w"
                db.execute(
                    """INSERT INTO works(instance_id, work_id, root_id, rel_dir, code, custom_title, intro, rating, tags_json, hidden, removed, cover_rel, revision, updated_at_ms, track_count, script_count, has_script, formats_json, folder_name)
                       VALUES(?,?,?,?,NULL,NULL,'',0,'[]',0,0,NULL,1,?,?,0,0,'["mp3"]',?)""",
                    iid, "w_$w", rootId, "作品_$w", 1700000000000L, w, "作品_$w",
                )
                for (t in 0 until tracksPerWork) {
                    val tid = "${iid}_t$t"
                    db.execute(
                        """INSERT INTO tracks(track_id, instance_id, root_id, rel_path, name, ext, duration_ms, size_bytes, modified_ms, embedded_lyrics, chapter_rel, missing, anchor_fp, alt_paths_json)
                           VALUES(?,?,?,?,?,'mp3',180000,3000000,1700000000000,NULL,'',0,'', '[]')""",
                        tid, iid, rootId, "作品_$w/曲_$t.mp3", "曲_$t.mp3",
                    )
                }
            }
        }
    }

    private fun hotIndex(dbDir: File, worksCount: Int, tracksPerWork: Int, outJson: File): Int {
        dbDir.mkdirs()
        val db = Database(File(dbDir, "kiite.db"), File(dbDir, "snapshots")).apply { open() }
        val settings = SettingsStore(File(dbDir, "settings.json"))
        val mappings = PathMappingStore(db)
        val library = LibraryService(db = db, settings = settings, mappings = mappings, probe = JnaVolumeProbe())
        try {
            val benchRoot = File(dbDir.parentFile, "bench-root").apply { mkdirs() }
            library.registerRoot(benchRoot.absolutePath)
            seedIndex(db, library, settings.current.rootId!!, worksCount, tracksPerWork)
            // 预热 2 次 JIT / SQLite 页缓存
            repeat(2) { library.listWorks(LibraryQuery()) }

            val openRunsMs = (1..7).map {
                val t0 = System.nanoTime()
                val list = library.listWorks(LibraryQuery())
                val ms = (System.nanoTime() - t0) / 1_000_000.0
                check(list.size == worksCount) { "预期返回 $worksCount 作品，实际 ${list.size}" }
                ms
            }.sorted()

            // 打开全部 10,000 曲目明细映射（模拟曲库列表全部加载）
            val tTracks0 = System.nanoTime()
            val allTracks = (0 until worksCount).flatMap { library.listTracks("iid_bench_$it") }
            val allTracksMs = (System.nanoTime() - tTracks0) / 1_000_000.0
            check(allTracks.size == worksCount * tracksPerWork)

            val report = buildJsonObject {
                put("worksCount", worksCount)
                put("trackCount", worksCount * tracksPerWork)
                put("listWorksMedianMs", openRunsMs[openRunsMs.size / 2])
                put("listWorksMaxMs", openRunsMs.last())
                put("listWorksRunsMs", buildJsonArray { openRunsMs.forEach { add(JsonPrimitive(it)) } })
                put("allTracksLoadMs", allTracksMs)
                put("hotIndexBudgetMs", 1500)
                put("hotIndexPass", openRunsMs[openRunsMs.size / 2] <= 1500.0)
            }
            outJson.parentFile?.mkdirs()
            outJson.writeText(Json { prettyPrint = true }.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), report), Charsets.UTF_8)
            println("HOT_INDEX_OK medianMs=${openRunsMs[openRunsMs.size / 2]}")
            return 0
        } finally {
            library.close()
            db.close()
        }
    }

    private fun waitPlayingAdvance(engine: LibVlcPlaybackEngine, timeoutMs: Long = 5000L): Long {
        val t0 = System.nanoTime()
        var lastPos = -1L
        val deadline = t0 + timeoutMs * 1_000_000L
        while (System.nanoTime() < deadline) {
            val st = engine.state
            val pos = engine.positionMs
            if (st == EngineState.PLAYING && pos > 0 && lastPos >= 0 && pos > lastPos) {
                return (System.nanoTime() - t0) / 1_000_000L
            }
            if (st == EngineState.PLAYING) lastPos = pos
            Thread.sleep(5)
        }
        return -1L
    }

    /**
     * seek 响应代理：seek 后 libvlc 的 get_time 会立刻回报目标时间（并不代表已恢复解码出声），
     * 因此先确认报告位置落到目标附近（±450ms），再等到播放时钟从该基线继续推进 [advanceMs] 毫秒，
     * 返回「总耗时 − advanceMs」作为 seek 后恢复推进的延迟。
     */
    private fun waitSeek(engine: LibVlcPlaybackEngine, targetMs: Long, advanceMs: Long = 100L, toleranceMs: Long = 450L, timeoutMs: Long = 3000L): Long {
        val t0 = System.nanoTime()
        engine.seekTo(targetMs)
        val deadline = t0 + timeoutMs * 1_000_000L
        var baseline = -1L
        while (System.nanoTime() < deadline) {
            val pos = engine.positionMs
            if (engine.state == EngineState.PLAYING) {
                if (baseline < 0L) {
                    if (abs(pos - targetMs) <= toleranceMs) baseline = pos
                } else if (pos >= baseline + advanceMs) {
                    val elapsed = (System.nanoTime() - t0) / 1_000_000L
                    return (elapsed - advanceMs).coerceAtLeast(0L)
                }
            }
            Thread.sleep(4)
        }
        return -1L
    }

    private fun audioPerf(libvlcDir: File, mediaDir: File, workDir: File, outJson: File): Int {
        workDir.mkdirs()
        val longWav = File(mediaDir, "long90.wav")
        val switchFiles = listOf("tone12.wav", "sample.mp3", "sample.flac", "sample.m4a").map { File(mediaDir, it) }
        val watched = (switchFiles + listOf(longWav, File(mediaDir, "video.mp4"))).filter { it.isFile }
        val hashesBefore = watched.associate { it.name to sha256(it) }

        // 10,000 曲目内存索引（真实 TrackSummary 对象常驻）
        val dbDir = File(workDir, "index-db")
        val db = Database(File(dbDir, "kiite.db"), File(dbDir, "snapshots")).apply { open() }
        val settings = SettingsStore(File(dbDir, "settings.json"))
        val mappings = PathMappingStore(db)
        val library = LibraryService(db = db, settings = settings, mappings = mappings, probe = JnaVolumeProbe())
        val loadedIndex: List<Any>
        try {
            val benchRoot = File(workDir, "bench-root").apply { mkdirs() }
            library.registerRoot(benchRoot.absolutePath)
            seedIndex(db, library, settings.current.rootId!!, worksCount = 2000, tracksPerWork = 5)
            loadedIndex = (0 until 2000).flatMap { library.listTracks("iid_bench_$it") }
            check(loadedIndex.size == 10000)
        } finally {
            library.close()
            db.close()
        }

        // 单进程只创建这一个 libvlc 引擎实例，finally 中 release 一次
        val engine = LibVlcPlaybackEngine(libVlcDir = libvlcDir)
        val result = mutableMapOf<String, Any?>()
        try {
            // 1. 空闲 CPU 60 秒均值
            val idleCpu0 = cpuBean.processCpuTime
            val idleWall0 = System.nanoTime()
            Thread.sleep(60_000L)
            val idleCpuPct = cpuPercentOver(System.nanoTime() - idleWall0, cpuBean.processCpuTime - idleCpu0)
            val idleMem = processMemoryMb()

            // 2. 冷打开首次出声代理指标 + 5 次曲目切换延迟
            engine.open(longWav.absolutePath, 0L, 1.0f)
            val tCold0 = System.nanoTime()
            engine.play()
            val coldStartMs = waitPlayingAdvance(engine)
            result["coldOpenToAudibleProxyMs"] = coldStartMs

            val switchMs = mutableListOf<Long>()
            for (f in switchFiles) {
                val t0 = System.nanoTime()
                engine.open(f.absolutePath, 0L, 1.0f).getOrThrow()
                engine.play().getOrThrow()
                val dt = waitPlayingAdvance(engine)
                val measured = if (dt >= 0) dt else (System.nanoTime() - t0) / 1_000_000L
                switchMs.add(measured)
            }

            // 3. seek 响应延迟
            engine.open(longWav.absolutePath, 0L, 1.0f).getOrThrow()
            engine.play().getOrThrow()
            waitPlayingAdvance(engine)
            val seekTargets = listOf(45_000L, 12_000L, 70_000L, 25_000L, 55_000L, 8_000L)
            val seekMs = seekTargets.map { target ->
                Thread.sleep(600)
                waitSeek(engine, target)
            }
            result["seekTargetsMs"] = seekTargets
            result["seekLatenciesMs"] = seekMs

            // 4. 播放中输出设备切换
            val outputs = engine.listAudioOutputs()
            result["audioOutputCount"] = outputs.size
            result["audioOutputs"] = outputs.map { "${it.id} | ${it.name}" }
            var deviceSwitchContinues = false
            if (outputs.isNotEmpty()) {
                engine.seekTo(20_000L)
                Thread.sleep(600)
                val orig = outputs.firstOrNull() ?: null
                val alt = outputs.getOrNull(1) ?: orig
                val posBefore = engine.positionMs
                engine.selectAudioOutput(alt)
                Thread.sleep(1500)
                val posMid = engine.positionMs
                engine.selectAudioOutput(orig)
                Thread.sleep(1500)
                val posAfter = engine.positionMs
                deviceSwitchContinues = posMid > posBefore && posAfter > posMid
                result["deviceSwitchPositionsMs"] = listOf(posBefore, posMid, posAfter)
            }

            // 5. 纯音频播放 60 秒 CPU 与内存趋势（已载入 10,000 曲目索引）
            engine.open(longWav.absolutePath, 0L, 1.0f).getOrThrow()
            engine.seekTo(0L)
            engine.setVolume(60)
            engine.play().getOrThrow()
            waitPlayingAdvance(engine)
            val wsSamples = mutableListOf<Double>()
            val privSamples = mutableListOf<Double>()
            val playCpu0 = cpuBean.processCpuTime
            val playWall0 = System.nanoTime()
            for (i in 0 until 12) {
                Thread.sleep(5000L)
                val (ws, pv) = processMemoryMb()
                wsSamples.add(ws)
                privSamples.add(pv)
            }
            val playCpuPct = cpuPercentOver(System.nanoTime() - playWall0, cpuBean.processCpuTime - playCpu0)
            val earlyWs = wsSamples.take(3).average()
            val lateWs = wsSamples.takeLast(3).average()
            result["indexObjectsHeldInMemory"] = loadedIndex.size
            result["idleCpuPercent60s"] = idleCpuPct
            result["idleWorkingSetMb"] = idleMem.first
            result["idlePrivateMb"] = idleMem.second
            result["playbackCpuPercent60s"] = playCpuPct
            result["playbackWorkingSetSamplesMb"] = wsSamples.map { (it * 10).toInt() / 10.0 }
            result["playbackWorkingSetMaxMb"] = wsSamples.maxOrNull() ?: -1.0
            result["playbackPrivateMaxMb"] = privSamples.maxOrNull() ?: -1.0
            result["playbackWorkingSetDriftMb"] = lateWs - earlyWs
            result["deviceSwitchContinues"] = deviceSwitchContinues
            result["trackSwitchLatenciesMs"] = switchMs
            result["trackSwitchMedianMs"] = switchMs.sorted()[switchMs.size / 2]
            result["trackSwitchMaxMs"] = switchMs.maxOrNull() ?: -1

            val hashesAfter = watched.associate { it.name to sha256(it) }
            result["sourceMediaHashesUnchanged"] = (hashesBefore == hashesAfter)

            // 预算判定（7.4）
            val switchMedian = result["trackSwitchMedianMs"] as Long
            val seekValid = seekMs.filter { it >= 0 }
            val seekMedian = if (seekValid.isNotEmpty()) seekValid.sorted()[seekValid.size / 2] else -1L
            result["seekMedianMs"] = seekMedian
            val budgets = buildJsonObject {
                put("switchMedianLe500", JsonPrimitive(switchMedian in 1..500))
                put("seekMedianLe300", JsonPrimitive(seekMedian in 0..300))
                put("idleCpuLe1Percent", JsonPrimitive(idleCpuPct <= 1.0))
                put("playbackCpuLe5Percent", JsonPrimitive(playCpuPct <= 5.0))
                put("memoryLe600Mb", JsonPrimitive((result["playbackWorkingSetMaxMb"] as Double) <= 600.0))
                put("noMonotonicMemoryGrowthOver60s", JsonPrimitive((result["playbackWorkingSetDriftMb"] as Double) < 30.0))
                put("deviceSwitchContinues", JsonPrimitive(deviceSwitchContinues))
                put("sourceMediaHashesUnchanged", JsonPrimitive(hashesBefore == hashesAfter))
            }
            result["budgets"] = budgets
            val allPass = budgets.entries.all { (it.value as JsonPrimitive).content == "true" }
            result["allBudgetsPass"] = allPass
            outJson.parentFile?.mkdirs()
            outJson.writeText(Json { prettyPrint = true; encodeDefaults = true }.let { j ->
                // 使用序列化 Any 不便，直接用简单 JSON 编码器写出
                buildJsonText(result)
            }, Charsets.UTF_8)
            println("AUDIO_PERF_DONE allBudgetsPass=$allPass switchMedian=$switchMedian seekMedian=$seekMedian")
            return if (allPass) 0 else 1
        } finally {
            runCatching { engine.release() }
        }
    }

    private fun buildJsonText(map: Map<String, Any?>, indent: String = ""): String {
        val sb = StringBuilder("{\n")
        val entries = map.entries.toList()
        for ((idx, e) in entries.withIndex()) {
            sb.append(indent).append("  \"").append(e.key).append("\": ").append(valueToJson(e.value, indent + "  "))
            if (idx != entries.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append(indent).append('}')
        return sb.toString()
    }

    @Suppress("UNCHECKED_CAST")
    private fun valueToJson(v: Any?, indent: String): String = when (v) {
        null -> "null"
        is Boolean -> v.toString()
        is Number -> v.toString()
        is String -> "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
        is Map<*, *> -> buildJsonText(v as Map<String, Any?>, indent)
        is Iterable<*> -> v.joinToString(prefix = "[", postfix = "]", separator = ", ") { valueToJson(it, indent) }
        else -> "\"$v\""
    }
}
