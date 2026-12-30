package com.kiite.player.ai.asr

import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.Closeable
import java.io.File
import kotlin.math.min

/** 一个 VAD 语音段（时间轴为相对流起点的毫秒）。 */
data class VadSegment(
    val startMs: Long,
    val endMs: Long,
    val samples: FloatArray,
) {
    val durationMs: Long get() = endMs - startMs
}

/** VAD 分段器的抽象接口（便于任务编排的单测注入假实现）。 */
interface AudioSegmenter : Closeable {
    /** 喂入任意长度 PCM，返回本次新产生的语音段。 */
    fun accept(samples: FloatArray): List<VadSegment>

    /** 流结束，返回剩余语音段。 */
    fun finish(): List<VadSegment>
}

/**
 * Silero VAD 流式分段器。
 *
 * **必须按 512 样本窗口分块调用 `acceptWaveform`**：P0 真机实测（2026-12-30）证明 sherpa-onnx 2.0.4
 * 整段一次性传入大数组时只检出尾部 314 ms 假片段；本类内部自带累积缓冲，调用方可任意长度喂入。
 */
class VadSegmenter(
    modelPath: File,
    threshold: Float = DEFAULT_THRESHOLD,
    minSilenceDuration: Float = 0.4f,
    minSpeechDuration: Float = 0.25f,
    maxSpeechDuration: Float = 15.0f,
) : AudioSegmenter {

    private val windowSize = WINDOW_SIZE
    private val vad: Vad = Vad(
        null,
        VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = modelPath.absolutePath,
                threshold = threshold,
                minSilenceDuration = minSilenceDuration,
                minSpeechDuration = minSpeechDuration,
                windowSize = windowSize,
                maxSpeechDuration = maxSpeechDuration,
            ),
            sampleRate = SAMPLE_RATE,
            numThreads = 1,
            provider = "cpu",
            debug = false,
        ),
    )
    private var pending = FloatArray(0)
    private var fedSamples = 0L
    private var closed = false

    override fun accept(samples: FloatArray): List<VadSegment> = accept(samples, 0, samples.size)

    /** 喂入任意长度 PCM（16kHz 单声道）；返回本次新产生的完整语音段。 */
    fun accept(samples: FloatArray, offset: Int, length: Int): List<VadSegment> {
        check(!closed) { "VadSegmenter 已关闭" }
        if (length <= 0) return drain()
        val merged = if (pending.isEmpty()) {
            samples.copyOfRange(offset, offset + length)
        } else {
            val out = FloatArray(pending.size + length)
            pending.copyInto(out, 0)
            samples.copyInto(out, pending.size, offset, offset + length)
            out
        }
        var pos = 0
        while (merged.size - pos >= windowSize) {
            feedWindow(merged, pos)
            pos += windowSize
        }
        pending = if (pos >= merged.size) FloatArray(0) else merged.copyOfRange(pos, merged.size)
        return drain()
    }

    /** 流结束：把余下的尾部样本（不足 512）补零喂入并 flush，取出所有段。 */
    override fun finish(): List<VadSegment> {
        check(!closed) { "VadSegmenter 已关闭" }
        if (pending.isNotEmpty()) {
            val padded = FloatArray(windowSize)
            pending.copyInto(padded, 0, 0, min(pending.size, windowSize))
            feedWindow(padded, 0)
            pending = FloatArray(0)
        }
        vad.flush()
        return drain()
    }

    private fun feedWindow(buf: FloatArray, pos: Int) {
        val chunk = buf.copyOfRange(pos, pos + windowSize)
        fedSamples += windowSize
        vad.acceptWaveform(chunk)
    }

    private fun drain(): List<VadSegment> {
        val out = ArrayList<VadSegment>()
        while (!vad.empty()) {
            val seg = vad.front()
            vad.pop()
            val startMs = seg.start * 1000L / SAMPLE_RATE
            val endMs = startMs + seg.samples.size * 1000L / SAMPLE_RATE
            out.add(VadSegment(startMs, endMs, seg.samples))
        }
        return out
    }

    val totalFedSamples: Long get() = fedSamples

    override fun close() {
        if (closed) return
        closed = true
        runCatching { vad.release() }
    }

    companion object {
        const val SAMPLE_RATE = 16000
        const val WINDOW_SIZE = 512
        const val DEFAULT_THRESHOLD = 0.35f
    }
}
