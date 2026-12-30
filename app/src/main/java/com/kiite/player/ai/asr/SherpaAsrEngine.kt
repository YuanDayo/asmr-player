package com.kiite.player.ai.asr

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineQwen3AsrModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import java.io.File

/**
 * sherpa-onnx 本地识别实现（sherpa-onnx v2.0.4 静态 AAR）：
 * - SenseVoiceSmall INT8（默认，`model.int8.onnx` + `tokens.txt`，token 级时间戳）；
 * - Qwen3-ASR-0.6B INT8（可选高精度包，`conv_frontend.onnx` + `encoder/decoder.int8.onnx` + `tokenizer/`，
 *   无词级时间戳，时间轴按 VAD 句级边界，支持热词）。
 */
class SherpaAsrEngine : AsrEngine {

    private var recognizer: OfflineRecognizer? = null
    private var loadedLanguage: String = "auto"

    override fun load(config: AsrConfig) {
        close()
        val qwen = config.engine == AsrConfig.ENGINE_QWEN3 ||
            File(config.modelDir, QWEN3_CONV_FRONTEND).isFile
        val rc = if (qwen) {
            val conv = File(config.modelDir, QWEN3_CONV_FRONTEND)
            val encoder = File(config.modelDir, QWEN3_ENCODER)
            val decoder = File(config.modelDir, QWEN3_DECODER)
            val tokenizerDir = File(config.modelDir, QWEN3_TOKENIZER_DIR)
            require(conv.isFile) { "缺少 Qwen3-ASR 模型文件：${conv.absolutePath}" }
            require(encoder.isFile) { "缺少 Qwen3-ASR 模型文件：${encoder.absolutePath}" }
            require(decoder.isFile) { "缺少 Qwen3-ASR 模型文件：${decoder.absolutePath}" }
            require(tokenizerDir.isDirectory) { "缺少 Qwen3-ASR tokenizer 目录：${tokenizerDir.absolutePath}" }
            OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    qwen3Asr = OfflineQwen3AsrModelConfig(
                        convFrontend = conv.absolutePath,
                        encoder = encoder.absolutePath,
                        decoder = decoder.absolutePath,
                        tokenizer = tokenizerDir.absolutePath,
                        hotwords = config.hotwords,
                    ),
                    tokens = "",
                    numThreads = config.threads,
                    provider = "cpu",
                    debug = false,
                ),
                decodingMethod = "greedy_search",
            )
        } else {
            val modelFile = File(config.modelDir, MODEL_FILE)
            val tokensFile = File(config.modelDir, TOKENS_FILE)
            require(modelFile.isFile) { "缺少 SenseVoice 模型文件：${modelFile.absolutePath}" }
            require(tokensFile.isFile) { "缺少 SenseVoice tokens 文件：${tokensFile.absolutePath}" }
            OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    senseVoice = OfflineSenseVoiceModelConfig(
                        model = modelFile.absolutePath,
                        language = config.language,
                        useInverseTextNormalization = config.useItn,
                    ),
                    tokens = tokensFile.absolutePath,
                    numThreads = config.threads,
                    provider = "cpu",
                    debug = false,
                ),
                decodingMethod = "greedy_search",
            )
        }
        recognizer = OfflineRecognizer(null, rc)
        loadedLanguage = config.language
    }

    override fun transcribe(samples: FloatArray, offsetMs: Long): AsrSegment? {
        val r = recognizer ?: throw IllegalStateException("AsrEngine 尚未加载")
        if (samples.isEmpty()) return null
        val stream = r.createStream()
        try {
            stream.acceptWaveform(samples, SAMPLE_RATE)
            r.decode(stream)
            val res = r.getResult(stream)
            val text = AsrTextPostProcessor.stripControlTags(res.text ?: "")
            if (!AsrTextPostProcessor.isMeaningful(text)) return null
            val tokens = (res.tokens ?: emptyArray()).toList()
            val tsMs = (res.timestamps ?: FloatArray(0)).map { offsetMs + (it * 1000f).toLong() }
            val segDurationMs = samples.size * 1000L / SAMPLE_RATE
            val segEndMs = offsetMs + segDurationMs
            // Qwen3-ASR 输出无词时间戳（timestamps 为空）→ 时间轴取 VAD 段边界
            val startMs = tsMs.minOrNull()?.coerceIn(offsetMs, segEndMs) ?: offsetMs
            return AsrSegment(
                startMs = startMs,
                endMs = segEndMs,
                text = text,
                tokens = tokens,
                tokenTimestampsMs = tsMs,
                language = AsrTextPostProcessor.normalizeTag(res.lang)
                    ?: loadedLanguage.takeIf { it != "auto" },
                emotion = AsrTextPostProcessor.normalizeTag(res.emotion),
                event = AsrTextPostProcessor.normalizeTag(res.event),
            )
        } finally {
            runCatching { stream.release() }
        }
    }

    override fun close() {
        val r = recognizer ?: return
        recognizer = null
        runCatching { r.release() }
    }

    companion object {
        const val SAMPLE_RATE = 16000
        const val MODEL_FILE = "model.int8.onnx"
        const val TOKENS_FILE = "tokens.txt"
        const val QWEN3_CONV_FRONTEND = "conv_frontend.onnx"
        const val QWEN3_ENCODER = "encoder.int8.onnx"
        const val QWEN3_DECODER = "decoder.int8.onnx"
        const val QWEN3_TOKENIZER_DIR = "tokenizer"
    }
}
