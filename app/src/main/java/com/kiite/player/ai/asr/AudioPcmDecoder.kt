package com.kiite.player.ai.asr

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File

/**
 * 用系统 `MediaExtractor` + `MediaCodec` 把本地音频/视频文件的音轨流式解码为
 * **16kHz 单声道 float PCM**，不落大临时 WAV、不依赖 FFmpeg。
 *
 * 输出通过 [decode] 的回调按块给出（约几千到几万个样本），调用方可直接喂
 * `VadSegmenter` 做流式 VAD 分段。
 */
class AudioPcmDecoder {

    /**
     * 解码 [file] 的第一条音轨，回调输出 16k 单声道 float PCM。
     * @return 解码产出的 16k 样本对应的时长（毫秒）。
     */
    fun decode(file: File, onPcm16kMono: (FloatArray) -> Unit): Long {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            val trackIndex = findAudioTrack(extractor)
            require(trackIndex >= 0) { "文件中没有可解码的音轨：${file.name}" }
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalArgumentException("音轨缺少 MIME 信息")
            extractor.selectTrack(trackIndex)

            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            var srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var resampler = StreamingResampler(srcRate, SAMPLE_RATE)
            var totalOutSamples = 0L

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var idlePolls = 0

            fun emit(mono: FloatArray) {
                if (mono.isEmpty()) return
                resampler.process(mono) { chunk ->
                    if (chunk.isNotEmpty()) {
                        totalOutSamples += chunk.size
                        onPcm16kMono(chunk)
                    }
                }
            }

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inputBuf = decoder.getInputBuffer(inIdx)
                        if (inputBuf != null) {
                            val sampleSize = extractor.readSampleData(inputBuf, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = decoder.outputFormat
                        val newRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        val newCh = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        pcmEncoding = if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else {
                            AudioFormat.ENCODING_PCM_16BIT
                        }
                        if (newRate != srcRate) {
                            srcRate = newRate
                            resampler = StreamingResampler(srcRate, SAMPLE_RATE)
                        }
                        channels = newCh
                        idlePolls = 0
                    }
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (inputDone) {
                            idlePolls++
                            if (idlePolls > MAX_IDLE_POLLS) throw java.io.IOException("解码器无响应，超时退出")
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> Unit
                    outIdx >= 0 -> {
                        idlePolls = 0
                        if (info.size > 0) {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null) {
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val bytes = ByteArray(info.size)
                                outBuf.get(bytes)
                                val mono = when (pcmEncoding) {
                                    AudioFormat.ENCODING_PCM_FLOAT ->
                                        PcmConverter.pcmFloatToMonoFloat(bytes, 0, bytes.size, channels)
                                    AudioFormat.ENCODING_PCM_8BIT ->
                                        PcmConverter.pcm8ToMonoFloat(bytes, 0, bytes.size, channels)
                                    else ->
                                        PcmConverter.pcm16ToMonoFloat(bytes, 0, bytes.size, channels)
                                }
                                emit(mono)
                            }
                        }
                        val eos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        decoder.releaseOutputBuffer(outIdx, false)
                        if (eos) outputDone = true
                    }
                }
            }
            resampler.finish { }
            return totalOutSamples * 1000L / SAMPLE_RATE
        } finally {
            if (codec != null) {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }
            runCatching { extractor.release() }
        }
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    companion object {
        const val SAMPLE_RATE = 16000
        private const val TIMEOUT_US = 10_000L
        private const val MAX_IDLE_POLLS = 500
    }
}
