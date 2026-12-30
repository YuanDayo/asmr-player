package com.kiite.player.ai.translate

/**
 * `libkiite_mt.so` 的薄 JNI 封装（llama.cpp CPU 推理）。
 *
 * 只暴露 load / tokenize / generate / cancel / free 五个入口；句柄 0 表示无效。
 * 调用方必须保证同一句柄上的 load/free 与 generate 不同时进行；
 * [cancel] 可从任意线程调用，会在下一个 token 边界（或 prompt 解码中经 abort 回调）中止。
 */
object LlamaMtNative {

    init {
        System.loadLibrary("kiite_mt")
    }

    /** 加载模型，返回句柄；失败返回 0。 */
    external fun nativeLoad(modelPath: String, nCtx: Int, nThreads: Int): Long

    /**
     * 渲染后的 prompt → token ID。
     * Hy-MT3 必须 `addSpecial = false, parseSpecial = true`，否则全角竖线特殊 token 会被当普通文本拆开。
     */
    external fun nativeTokenize(
        handle: Long,
        text: String,
        addSpecial: Boolean,
        parseSpecial: Boolean,
    ): IntArray

    /**
     * 生成回复文本（不含停止 token）。
     * [outStats] 长度 ≥ 4 时写回 `[promptTokens, generatedTokens, finishReason, finalPos]`；
     * finishReason：0 = 命中 EOS/EOT，1 = 达到 maxNewTokens，2 = 被取消，3 = 错误。
     */
    external fun nativeGenerate(
        handle: Long,
        prompt: String,
        maxNewTokens: Int,
        temperature: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float,
        seed: Int,
        outStats: IntArray,
    ): String

    external fun nativeCancel(handle: Long)

    external fun nativeFree(handle: Long)
}
