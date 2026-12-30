package com.kiite.player.ai.asr

import java.io.Closeable
import java.io.File

/** 一段识别结果（时间轴为原始媒体时间，毫秒）。 */
data class AsrSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val tokens: List<String> = emptyList(),
    val tokenTimestampsMs: List<Long> = emptyList(),
    val language: String? = null,
    val emotion: String? = null,
    val event: String? = null,
)

data class AsrConfig(
    val modelDir: File,
    /** `auto` / `ja` / `zh` / `en` / `ko` / `yue`。 */
    val language: String = "auto",
    val useItn: Boolean = true,
    val threads: Int = 2,
    /** 识别引擎：`sensevoice`（默认）或 `qwen3`（Qwen3-ASR-0.6B 可选包）。 */
    val engine: String = ENGINE_SENSEVOICE,
    /** Qwen3-ASR 热词（ASCII 逗号分隔，UTF-8）；其它引擎忽略。 */
    val hotwords: String = "",
) {
    companion object {
        const val ENGINE_SENSEVOICE = "sensevoice"
        const val ENGINE_QWEN3 = "qwen3"
    }
}

/** 本地语音识别引擎接口（只在本机运行，音频不出设备）。 */
interface AsrEngine : Closeable {
    fun load(config: AsrConfig)

    /**
     * 识别一段 16kHz 单声道 PCM（float，取值 [-1, 1]）。
     * [offsetMs] 是该段在原始媒体时间轴上的起点；无有效文本时返回 null。
     */
    fun transcribe(samples: FloatArray, offsetMs: Long): AsrSegment?

    override fun close()
}
