package com.kiite.player.ai.translate

import java.io.Closeable
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 本地翻译后端：Hy-MT3-1.8B Q4_K_M（GGUF）+ llama.cpp 薄 JNI（`libkiite_mt.so`）。
 *
 * 默认采样参数按 P0 实测与官方 `generation_config.json` 对齐：
 * `temperature=0.7, topP=0.8, topK=20, repetitionPenalty=1.05, seed=42, nCtx=4096`。
 * 调用方必须在使用后 [close]（确定性释放 native 内存，不靠 GC）。
 */
class LlamaMtProvider(
    private val modelPath: String,
    private val nCtx: Int = 4096,
    private val threads: Int = 4,
    private val maxNewTokens: Int = 512,
    private val temperature: Float = 0.7f,
    private val topP: Float = 0.8f,
    private val topK: Int = 20,
    private val repeatPenalty: Float = 1.05f,
    private val seed: Int = 42,
) : TranslationProvider, Closeable {

    override val id: String = "local:hymt3"

    private val lock = Any()
    private var handle = 0L

    fun ensureLoaded() {
        synchronized(lock) {
            if (handle != 0L) return
            val h = LlamaMtNative.nativeLoad(modelPath, nCtx, threads)
            if (h == 0L) throw IOException("Hy-MT3 模型加载失败：$modelPath")
            handle = h
        }
    }

    /** 从任意线程请求取消当前推理（在下一个 token 边界安全中止）。 */
    fun cancelCurrent() {
        synchronized(lock) {
            if (handle != 0L) runCatching { LlamaMtNative.nativeCancel(handle) }
        }
    }

    override suspend fun translateBatch(
        lines: List<TranslationLine>,
        sourceLang: String,
        targetLang: String,
        options: MtOptions,
    ): List<TranslationLine> {
        if (lines.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            ensureLoaded()
            val hits = TranslationPrompts.matchedGlossary(lines, options.glossary)
            val user = TranslationPrompts.localUserPrompt(lines, targetLang, options, hits)
            val prompt = HyMt3ChatTemplate.render(
                listOf(HyMt3ChatTemplate.Message.user(user)),
                addGenerationPrompt = true,
            )
            val stats = IntArray(4)
            val text: String
            synchronized(lock) {
                val h = handle
                if (h == 0L) throw IOException("本地翻译模型已关闭")
                text = LlamaMtNative.nativeGenerate(
                    h, prompt, maxNewTokens, temperature, topP, topK, repeatPenalty, seed, stats,
                )
            }
            when (stats.getOrElse(2) { 0 }) {
                2 -> throw CancellationException("本地翻译已取消")
                1 -> throw AlignmentException("模型输出达到最大长度被截断（maxNewTokens=$maxNewTokens）")
                3 -> throw IOException("本地模型推理出错")
            }
            try {
                SubtitleAligner.toLines(text, lines)
            } catch (e: AlignmentException) {
                val reason = if (SubtitleAligner.looksLikeRefusal(text)) {
                    "模型未按分隔符格式输出（疑似拒答或格式漂移）"
                } else {
                    e.message ?: "对齐失败"
                }
                throw AlignmentException(reason)
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            val h = handle
            handle = 0L
            if (h != 0L) runCatching { LlamaMtNative.nativeFree(h) }
        }
    }
}
