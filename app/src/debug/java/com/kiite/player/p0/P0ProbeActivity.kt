package com.kiite.player.p0

import android.app.Activity
import android.app.ActivityManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.view.WindowManager
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.SpeechSegment
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import com.kiite.player.ai.translate.HyMt3ChatTemplate
import com.kiite.player.ai.translate.LlamaMtNative
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.roundToLong

/**
 * P0 真机探针（仅 debug 源集，不进 release 包）。
 *
 * 通过 adb 启动，结果写到 `Android/data/com.kiite.player/files/p0/result_<action>.json`：
 *   adb shell am start -n com.kiite.player/com.kiite.player.p0.P0ProbeActivity --es action asr
 *   adb shell am start -n com.kiite.player/com.kiite.player.p0.P0ProbeActivity --es action mt
 *
 * 模型放在 `Android/data/com.kiite.player/files/ai-models/`：
 *   silero_vad.onnx
 *   sensevoice/model.int8.onnx、sensevoice/tokens.txt
 *   hymt3/Hy-MT3-1.8B-Q4_K_M.gguf
 */
class P0ProbeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val action = intent?.getStringExtra("action") ?: "info"
        Thread({
            val out = JSONObject()
            out.put("action", action)
            out.put("startedAt", System.currentTimeMillis())
            try {
                out.put("device", deviceInfo())
                when (action) {
                    "asr" -> runAsr(out)
                    "mt" -> runMt(out)
                    "all" -> {
                        runAsr(out)
                        runMt(out)
                    }
                    else -> out.put("deviceOnly", true)
                }
            } catch (t: Throwable) {
                Log.e(TAG, "probe failed", t)
                out.put("error", Log.getStackTraceString(t))
            } finally {
                out.put("finishedAt", System.currentTimeMillis())
                val dir = File(getExternalFilesDir(null), "p0").apply { mkdirs() }
                val file = File(dir, "result_$action.json")
                file.writeText(out.toString(2))
                Log.i(TAG, "result written: ${file.absolutePath}")
                runOnUiThread { finish() }
            }
        }, "kiite-p0-$action").start()
    }

    private fun deviceInfo(): JSONObject = JSONObject()
        .put("model", Build.MODEL)
        .put("manufacturer", Build.MANUFACTURER)
        .put("device", Build.DEVICE)
        .put("release", Build.VERSION.RELEASE)
        .put("sdkInt", Build.VERSION.SDK_INT)
        .put("abis", Build.SUPPORTED_ABIS.joinToString(","))
        .put("display", Build.DISPLAY)

    // ── 内存快照 ────────────────────────────────────────────────────────────────
    private fun procMem(): JSONObject {
        val map = HashMap<String, Long>()
        runCatching {
            File("/proc/self/status").forEachLine { line ->
                val key = line.substringBefore(':')
                if (key.startsWith("Vm")) {
                    val kb = line.substringAfter(':').trim().split(Regex("\\s+")).firstOrNull()?.toLongOrNull() ?: 0L
                    map[key] = kb * 1024
                }
            }
        }
        val am = getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val pmi = am.getProcessMemoryInfo(intArrayOf(Process.myPid())).firstOrNull()
        return JSONObject()
            .put("rssMb", mb(map["VmRSS"] ?: 0))
            .put("peakRssMb", mb(map["VmHWM"] ?: 0))
            .put("totalPssMb", (pmi?.totalPss ?: 0) / 1024.0)
            .put("nativePssMb", (pmi?.nativePss ?: 0) / 1024.0)
            .put("sysAvailMb", mi.availMem / 1_048_576L)
            .put("sysTotalMb", mi.totalMem / 1_048_576L)
    }

    private fun mb(bytes: Long): Double = (bytes / 1_048_576.0 * 10).roundToLong() / 10.0

    // ── WAV 读取（PCM16）────────────────────────────────────────────────────────
    private data class Pcm(val samples: FloatArray, val sampleRate: Int, val channels: Int) {
        val durationMs: Long get() = samples.size * 1000L / sampleRate
    }

    private fun readWav(file: File): Pcm {
        val bytes = file.readBytes()
        require(bytes.size > 44) { "WAV 太小: $file" }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var fmtTag = 0
        var ch = 1
        var sr = 16000
        var bits = 16
        var dataOff = -1
        var dataLen = 0
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = bb.getInt(pos + 4)
            if (id == "fmt ") {
                fmtTag = bb.getShort(pos + 8).toInt() and 0xFFFF
                ch = bb.getShort(pos + 10).toInt() and 0xFFFF
                sr = bb.getInt(pos + 12)
                bits = bb.getShort(pos + 22).toInt() and 0xFFFF
            } else if (id == "data") {
                dataOff = pos + 8
                dataLen = minOf(size, bytes.size - dataOff)
                break
            }
            pos += 8 + size + (size and 1)
        }
        require(fmtTag == 1 && bits == 16 && dataOff > 0) { "仅支持 PCM16 WAV: $file fmt=$fmtTag bits=$bits" }
        val shorts = ShortArray(dataLen / 2)
        bb.position(dataOff)
        bb.asShortBuffer().get(shorts)
        val frames = shorts.size / ch
        val out = FloatArray(frames)
        for (i in 0 until frames) {
            var acc = 0f
            for (c in 0 until ch) acc += shorts[i * ch + c] / 32768f
            out[i] = acc / ch
        }
        return Pcm(out, sr, ch)
    }

    // ── ASR：Silero VAD + SenseVoiceSmall INT8 ──────────────────────────────────
    private fun runAsr(out: JSONObject) {
        val base = File(getExternalFilesDir(null), "ai-models").absolutePath
        val vadModel = "$base/silero_vad.onnx"
        val svModel = "$base/sensevoice/model.int8.onnx"
        val tokens = "$base/sensevoice/tokens.txt"
        val wavDir = File(getExternalFilesDir(null), "p0/audio")
        val wavNames = intent.getStringArrayListExtra("wavs")
            ?: wavDir.list { _, name -> name.endsWith(".wav") }?.sorted()
            ?: emptyList()
        val thresholds = intent.getFloatArrayExtra("thresholds") ?: floatArrayOf(0.35f, 0.4f, 0.5f)
        val threads = intent.getIntExtra("threads", 2)
        val repeat = intent.getIntExtra("repeat", 1)

        out.put("memBefore", procMem())
        out.put("wavs", JSONArray(wavNames))
        out.put(
            "fsCheck",
            JSONObject()
                .put("extDir", getExternalFilesDir(null)?.absolutePath)
                .put("svExists", File(svModel).exists())
                .put("tokensExists", File(tokens).exists())
                .put("vadExists", File(vadModel).exists())
                .put("svReadable", File(svModel).canRead())
                .put("listing", JSONArray(File(base).walkTopDown().take(20).map { it.absolutePath }.toList())),
        )

        val t0 = System.nanoTime()
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
            modelConfig = OfflineModelConfig(
                senseVoice = OfflineSenseVoiceModelConfig(
                    model = svModel,
                    language = "ja",
                    useInverseTextNormalization = true,
                ),
                tokens = tokens,
                numThreads = threads,
                provider = "cpu",
                debug = false,
            ),
            decodingMethod = "greedy_search",
        )
        val recognizer = OfflineRecognizer(null, config)
        out.put("asrLoadMs", msSince(t0))
        out.put("memAfterAsrLoad", procMem())
        out.put("threads", threads)

        val results = JSONArray()
        for (name in wavNames) {
            val pcm = readWav(File(wavDir, name))
            for (thr in thresholds) {
                val vadT0 = System.nanoTime()
                val vadConfig = VadModelConfig(
                    sileroVadModelConfig = SileroVadModelConfig(
                        model = vadModel,
                        threshold = thr,
                        minSilenceDuration = 0.4f,
                        minSpeechDuration = 0.25f,
                        windowSize = 512,
                        maxSpeechDuration = 15.0f,
                    ),
                    sampleRate = 16000,
                    numThreads = 1,
                    provider = "cpu",
                    debug = false,
                )
                val vad = Vad(null, vadConfig)
                // 必须按 512 样本窗口分块喂入（与流式一致）；整段一次 acceptWaveform 在 sherpa 2.0.4 实测只检出尾部 314ms 假片段
                var off = 0
                while (off < pcm.samples.size) {
                    val end = minOf(off + 512, pcm.samples.size)
                    vad.acceptWaveform(pcm.samples.copyOfRange(off, end))
                    off = end
                }
                vad.flush()
                val segments = ArrayList<SpeechSegment>()
                while (!vad.empty()) {
                    segments.add(vad.front())
                    vad.pop()
                }
                val vadMs = msSince(vadT0)
                vad.release()

                var decodeNs = 0L
                var genTokens = 0
                var tsTotal = 0
                val segArr = JSONArray()
                val runs = ArrayList<Double>()
                repeat(repeat) { runIdx ->
                    if (runIdx == 1) decodeNs = 0
                    var gen = 0
                    for ((i, seg) in segments.withIndex()) {
                        val st = System.nanoTime()
                        val stream = recognizer.createStream()
                        stream.acceptWaveform(seg.samples, 16000)
                        recognizer.decode(stream)
                        val r = recognizer.getResult(stream)
                        stream.release()
                        decodeNs += System.nanoTime() - st
                        gen += r.tokens?.size ?: 0
                        if (runIdx == 0) {
                            tsTotal += r.timestamps?.size ?: 0
                            genTokens += r.tokens?.size ?: 0
                            segArr.put(
                                JSONObject()
                                    .put("startMs", seg.start / 16)
                                    .put("durMs", seg.samples.size * 1000L / 16000)
                                    .put("text", r.text)
                                    .put("tokens", r.tokens?.size ?: 0)
                                    .put("tsCount", r.timestamps?.size ?: 0)
                                    .put("tsHead", r.timestamps?.take(6)?.joinToString(",") { String.format(Locale.US, "%.2f", it) } ?: "")
                                    .put("lang", r.lang)
                                    .put("emotion", r.emotion)
                                    .put("event", r.event),
                            )
                        }
                        if (i == 0 && runIdx == 0) out.put("firstSegmentTokensSample", JSONArray((r.tokens ?: emptyArray()).take(12).toList()))
                    }
                    runs.add(decodeNs / 1e6 / pcm.durationMs)
                }
                results.put(
                    JSONObject()
                        .put("wav", name)
                        .put("threshold", thr.toDouble())
                        .put("audioMs", pcm.durationMs)
                        .put("vadMs", vadMs)
                        .put("segmentCount", segments.size)
                        .put("totalGenTokens", genTokens)
                        .put("totalTimestamps", tsTotal)
                        .put("segments", segArr)
                        .put("decodeMs", decodeNs / 1e6)
                        .put("rtf", runs.last())
                        .put("rtfAllRuns", JSONArray(runs)),
                )
            }
        }
        out.put("results", results)
        out.put("memPeakAsr", procMem())
        recognizer.release()
        System.gc()
        Thread.sleep(800)
        out.put("memAfterAsrRelease", procMem())
    }

    // ── MT：Hy-MT3-1.8B Q4_K_M via llama.cpp JNI ────────────────────────────────
    private val jaLines = listOf(
        "お兄さん、おやすみなさい。",
        "今日も一日お疲れ様でした。",
        "ゆっくり休んでくださいね。",
        "耳元で小さくささやきます。",
        "眠くなるまで、そばにいます。",
        "深呼吸して、力を抜いて。",
        "明日もいい一日になりますように。",
        "おやすみなさい、また明日。",
        "頭を撫でてあげますね。",
        "いい夢を見てください。",
        "朝までここにいるから、安心してね。",
        "大好きだよ、お兄さん。",
    )

    private val markerSystemPrompt =
        "你是专业的日语字幕翻译。请把用户给出的每一行日语准确、完整、口语化地翻译为简体中文。" +
            "必须按相同顺序、相同数量逐行输出，每行格式为 `␟序号␟译文`，序号与原文一一对应；" +
            "不解释、不合并、不拆分、不省略任何一行，也不要输出分隔符以外的标记。"

    private fun markerUserPrompt(lines: List<String>): String =
        lines.mapIndexed { i, s -> "␟${i + 1}␟$s" }.joinToString("\n")

    private fun officialUserPrompt(lines: List<String>): String =
        "请将以下文本准确翻译为 `简体中文`。\n" +
            "你必须在译文中**保留等量的分隔符，绝对不可遗漏、转义或翻译该符号，并注意分隔符的位置**。\n\n" +
            lines.joinToString("\n")

    private fun runMt(out: JSONObject) {
        val base = File(getExternalFilesDir(null), "ai-models").absolutePath
        val modelPath = "$base/hymt3/Hy-MT3-1.8B-Q4_K_M.gguf"
        val nCtx = intent.getIntExtra("nCtx", 4096)
        val threads = intent.getIntExtra("threads", 4)
        val maxNew = intent.getIntExtra("maxNewTokens", 512)
        val temp = intent.getFloatExtra("temperature", 0.7f)
        val topP = intent.getFloatExtra("topP", 0.8f)
        val topK = intent.getIntExtra("topK", 20)
        val repPenalty = intent.getFloatExtra("repeatPenalty", 1.05f)
        val seed = intent.getIntExtra("seed", 42)

        out.put("memBefore", procMem())
        out.put("params", JSONObject().put("nCtx", nCtx).put("threads", threads).put("maxNewTokens", maxNew)
            .put("temperature", temp.toDouble()).put("topP", topP.toDouble()).put("topK", topK)
            .put("repeatPenalty", repPenalty.toDouble()).put("seed", seed))

        val t0 = System.nanoTime()
        val h = LlamaMtNative.nativeLoad(modelPath, nCtx, threads)
        out.put("loadMs", msSince(t0))
        out.put("handle", h)
        out.put("memAfterLoad", procMem())
        if (h == 0L) {
            out.put("error", "nativeLoad failed")
            return
        }

        // golden tokenize（与 JVM 侧 HyMt3ChatTemplate golden 字符串对应）
        val p1 = HyMt3ChatTemplate.renderSingleTurn(null, "你好")
        val p2 = HyMt3ChatTemplate.render(
            listOf(HyMt3ChatTemplate.Message.system("系统"), HyMt3ChatTemplate.Message.user("おはよう")),
        )
        val ids1 = LlamaMtNative.nativeTokenize(h, p1, false, true)
        val ids2 = LlamaMtNative.nativeTokenize(h, p2, false, true)
        val ids1Plain = LlamaMtNative.nativeTokenize(h, p1, false, false)
        out.put(
            "golden",
            JSONObject()
                .put("prompt1", p1).put("ids1", JSONArray(ids1.toList()))
                .put("prompt2", p2).put("ids2", JSONArray(ids2.toList()))
                .put("ids1Plain", JSONArray(ids1Plain.toList())),
        )

        val batches = ArrayList<Pair<String, List<String>>>()
        batches.add("marker-1" to jaLines.take(1))
        batches.add("marker-8" to jaLines.take(8))
        batches.add("marker-12" to jaLines)
        batches.add("official-8" to jaLines.take(8))
        batches.add("official-12" to jaLines)

        val batchResults = JSONArray()
        for ((label, lines) in batches) {
            val isMarker = label.startsWith("marker")
            val messages = if (isMarker) {
                listOf(
                    HyMt3ChatTemplate.Message.system(markerSystemPrompt),
                    HyMt3ChatTemplate.Message.user(markerUserPrompt(lines)),
                )
            } else {
                listOf(HyMt3ChatTemplate.Message.user(officialUserPrompt(lines)))
            }
            val prompt = HyMt3ChatTemplate.render(messages, addGenerationPrompt = true)
            val stats = IntArray(4)
            val bt0 = System.nanoTime()
            val text = LlamaMtNative.nativeGenerate(h, prompt, maxNew, temp, topP, topK, repPenalty, seed, stats)
            val genMs = msSince(bt0)
            val markerHits = Regex("␟(\\d+)␟").findAll(text).map { it.groupValues[1].toInt() }.toList()
            val nonEmptyLines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            batchResults.put(
                JSONObject()
                    .put("label", label)
                    .put("lineCount", lines.size)
                    .put("promptTokens", stats[0])
                    .put("generatedTokens", stats[1])
                    .put("finishReason", stats[2])
                    .put("finalPos", stats[3])
                    .put("genMs", genMs)
                    .put("tokensPerSec", if (genMs > 0) (stats[1] * 1000.0 / genMs) else 0.0)
                    .put("output", text)
                    .put("markerIndices", JSONArray(markerHits))
                    .put("nonEmptyLineCount", nonEmptyLines.size)
                    .put("aligned", if (isMarker) markerHits == (1..lines.size).toList() else nonEmptyLines.size == lines.size),
            )
            Log.i(TAG, "mt $label: gen=${stats[1]} tok in ${genMs}ms")
        }
        out.put("batches", batchResults)
        out.put("memPeakMt", procMem())

        // 取消测试：生成过程中 30ms 后 cancel，应在 token 边界停下（finishReason=2 或已自然结束）
        val cancelStats = IntArray(4)
        val prompt = HyMt3ChatTemplate.render(
            listOf(HyMt3ChatTemplate.Message.user(markerUserPrompt(jaLines))),
        )
        val cancelResult = JSONObject()
        val worker = Thread {
            val ct0 = System.nanoTime()
            val text = LlamaMtNative.nativeGenerate(h, prompt, 512, temp, topP, topK, repPenalty, seed, cancelStats)
            cancelResult.put("textLen", text.length)
            cancelResult.put("elapsedMs", msSince(ct0))
            cancelResult.put("stats", JSONArray(cancelStats.toList()))
        }
        worker.start()
        Thread.sleep(30)
        val cancelT0 = System.nanoTime()
        LlamaMtNative.nativeCancel(h)
        worker.join(60_000)
        cancelResult.put("cancelCallLatencyMs", msSince(cancelT0))
        cancelResult.put("workerAlive", worker.isAlive)
        out.put("cancelTest", cancelResult)

        // 释放并观察内存回落
        val freeT0 = System.nanoTime()
        LlamaMtNative.nativeFree(h)
        out.put("freeMs", msSince(freeT0))
        out.put("memAfterFree", procMem())
        System.gc()
        Thread.sleep(1500)
        out.put("memAfterFreeGc", procMem())
    }

    private fun msSince(t0: Long): Double = ((System.nanoTime() - t0) / 1_000_000.0 * 10).roundToLong() / 10.0

    companion object {
        private const val TAG = "KiiteP0"
    }
}
