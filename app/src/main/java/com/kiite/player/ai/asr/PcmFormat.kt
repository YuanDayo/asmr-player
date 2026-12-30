package com.kiite.player.ai.asr

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** PCM 字节 -> 单声道 float 的纯 Kotlin 工具（可在 JVM 单测中验证）。 */
object PcmConverter {

    /** 16-bit little-endian PCM → 单声道 float（多声道取平均）。 */
    fun pcm16ToMonoFloat(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset, channels: Int): FloatArray {
        require(channels >= 1) { "channels 必须 ≥ 1" }
        val frameBytes = 2 * channels
        val frames = length / frameBytes
        val out = FloatArray(frames)
        var p = offset
        for (i in 0 until frames) {
            var acc = 0f
            for (c in 0 until channels) {
                val lo = bytes[p].toInt() and 0xFF
                val hi = bytes[p + 1].toInt()
                val v = ((hi shl 8) or lo).toShort()
                acc += v / 32768f
                p += 2
            }
            out[i] = acc / channels
        }
        return out
    }

    /** 32-bit float little-endian PCM（ENCODING_PCM_FLOAT）→ 单声道 float。 */
    fun pcmFloatToMonoFloat(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset, channels: Int): FloatArray {
        require(channels >= 1) { "channels 必须 ≥ 1" }
        val frameBytes = 4 * channels
        val frames = length / frameBytes
        val out = FloatArray(frames)
        val bb = ByteBuffer.wrap(bytes, offset, length).order(ByteOrder.LITTLE_ENDIAN)
        val fbuf = bb.asFloatBuffer()
        for (i in 0 until frames) {
            var acc = 0f
            for (c in 0 until channels) acc += fbuf.get(i * channels + c)
            out[i] = acc / channels
        }
        return out
    }

    /** 8-bit unsigned PCM → 单声道 float。 */
    fun pcm8ToMonoFloat(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset, channels: Int): FloatArray {
        require(channels >= 1) { "channels 必须 ≥ 1" }
        val frames = length / channels
        val out = FloatArray(frames)
        var p = offset
        for (i in 0 until frames) {
            var acc = 0f
            for (c in 0 until channels) {
                acc += ((bytes[p].toInt() and 0xFF) - 128) / 128f
                p++
            }
            out[i] = acc / channels
        }
        return out
    }
}

/**
 * 流式线性插值重采样器（源采样率 → 16kHz），内存有界、不缓存整段音频。
 * 用法：`process(monoChunk) { outChunk -> ... }`，结束后调用 [finish]。
 */
class StreamingResampler(
    private val srcRate: Int,
    private val dstRate: Int = 16000,
) {
    init {
        require(srcRate > 0 && dstRate > 0) { "采样率必须为正：src=$srcRate dst=$dstRate" }
    }

    private val ratio: Double = srcRate.toDouble() / dstRate
    private var buf = FloatArray(4096)
    private var bufSize = 0
    private var pos = 0.0
    private var lastEmitted: Float? = null

    val passthrough: Boolean get() = srcRate == dstRate

    fun process(input: FloatArray, offset: Int = 0, length: Int = input.size - offset, out: (FloatArray) -> Unit) {
        if (length <= 0) return
        append(input, offset, length)
        if (passthrough) {
            out(input.copyOfRange(offset, offset + length))
            bufSize = 0
            pos = 0.0
            return
        }
        val result = ArrayList<Float>()
        while (pos + 1.0 < bufSize.toDouble() + 1e-9) {
            val i = pos.toInt()
            val frac = (pos - i).toFloat()
            val sample = if (i + 1 < bufSize) buf[i] * (1f - frac) + buf[i + 1] * frac else buf[i]
            result.add(sample)
            pos += ratio
        }
        compact()
        if (result.isNotEmpty()) out(result.toFloatArray())
    }

    /** 结束：丢掉不足一个源样本的尾巴（线性插值无法再产生新点）。 */
    fun finish(out: (FloatArray) -> Unit) {
        bufSize = 0
        pos = 0.0
    }

    private fun append(input: FloatArray, offset: Int, length: Int) {
        if (bufSize + length > buf.size) {
            var newSize = maxOf(buf.size * 2, bufSize + length)
            buf = buf.copyOf(newSize)
        }
        input.copyInto(buf, bufSize, offset, offset + length)
        bufSize += length
    }

    private fun compact() {
        val drop = pos.toInt().coerceAtMost(bufSize)
        if (drop > 0) {
            val remain = bufSize - drop
            if (remain > 0) System.arraycopy(buf, drop, buf, 0, remain)
            bufSize = remain
            pos -= drop
        }
        // 防止缓冲区无限增长：bufSize 最多为一个 ratio + 输入 chunk；若 pos 卡在末尾，丢弃末尾前的数据
        if (bufSize > 1_000_000) {
            val keepDrop = maxOf(0, bufSize - 4)
            System.arraycopy(buf, keepDrop, buf, 0, bufSize - keepDrop)
            bufSize -= keepDrop
            pos = (pos - keepDrop).coerceAtLeast(0.0)
        }
    }
}
