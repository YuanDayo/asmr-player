package com.kiite.player.ai.asr

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmFormatTest {

    @Test
    fun pcm16StereoDownmixesToMonoAverage() {
        // 两帧立体声：(+16384, -16384) → 0；(32767, 32767) → ~1
        val bb = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        bb.putShort(16384).putShort((-16384).toShort()).putShort(32767).putShort(32767)
        val mono = PcmConverter.pcm16ToMonoFloat(bb.array(), 0, 8, 2)
        assertEquals(2, mono.size)
        assertEquals(0f, mono[0], 1e-6f)
        assertEquals(1f, mono[1], 1e-4f)
    }

    @Test
    fun pcm16OffsetAndLengthRespected() {
        val bb = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        bb.putShort(0).putShort(16384)
        val mono = PcmConverter.pcm16ToMonoFloat(bb.array(), 2, 2, 1)
        assertEquals(1, mono.size)
        assertEquals(0.5f, mono[0], 1e-4f)
    }

    @Test
    fun pcmFloatLittleEndian() {
        val bb = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
        bb.putFloat(0.25f).putFloat(-0.75f).putFloat(0.5f).putFloat(0.5f)
        val mono = PcmConverter.pcmFloatToMonoFloat(bb.array(), 0, 16, 2)
        assertEquals(2, mono.size)
        assertEquals(-0.25f, mono[0], 1e-6f)
        assertEquals(0.5f, mono[1], 1e-6f)
    }

    @Test
    fun pcm8UnsignedCentered() {
        val bytes = byteArrayOf(128.toByte(), 255.toByte(), 0, 64)
        val mono = PcmConverter.pcm8ToMonoFloat(bytes, 0, 4, 1)
        assertEquals(0f, mono[0], 1e-3f)
        assertEquals(127f / 128f, mono[1], 1e-3f)
        assertEquals(-1f, mono[2], 1e-3f)
        assertEquals(-0.5f, mono[3], 1e-3f)
    }

    @Test
    fun resamplerPassthroughWhenSameRate() {
        val input = floatArrayOf(0.1f, -0.2f, 0.3f, -0.4f)
        val out = ArrayList<Float>()
        val r = StreamingResampler(16000, 16000)
        r.process(input) { out.addAll(it.toList()) }
        assertEquals(input.toList(), out)
    }

    @Test
    fun resamplerDownsamples32kTo16kByHalf() {
        val input = FloatArray(16) { it.toFloat() }
        val out = ArrayList<Float>()
        val r = StreamingResampler(32000, 16000)
        r.process(input) { out.addAll(it.toList()) }
        assertEquals(listOf(0f, 2f, 4f, 6f, 8f, 10f, 12f, 14f), out)
    }

    @Test
    fun resamplerProducesExpectedLengthFor44100() {
        val input = FloatArray(44100) { 1f }
        var count = 0
        val r = StreamingResampler(44100, 16000)
        r.process(input) { chunk ->
            count += chunk.size
            chunk.forEach { assertTrue(abs(it - 1f) < 1e-5f) }
        }
        assertTrue("期望约 16000 输出，实际 $count", count in 15995..16005)
    }

    @Test
    fun resamplerChunkedResultMatchesSingleChunk() {
        val input = FloatArray(20000) { i -> (i % 100) / 100f }
        val single = ArrayList<Float>()
        StreamingResampler(32000, 16000).apply {
            process(input) { single.addAll(it.toList()) }
        }
        val chunked = ArrayList<Float>()
        StreamingResampler(32000, 16000).apply {
            var off = 0
            while (off < input.size) {
                val n = minOf(777, input.size - off)
                process(input.copyOfRange(off, off + n)) { chunked.addAll(it.toList()) }
                off += n
            }
        }
        assertTrue("长度应一致：${single.size} vs ${chunked.size}", abs(single.size - chunked.size) <= 1)
        val n = minOf(single.size, chunked.size)
        for (i in 0 until n) {
            assertEquals("第 $i 个样本", single[i], chunked[i], 1e-4f)
        }
    }
}
