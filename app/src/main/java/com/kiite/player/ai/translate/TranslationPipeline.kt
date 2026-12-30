package com.kiite.player.ai.translate

import com.kiite.player.data.ai.CloudAiHttpException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** 整篇翻译结果：成功行按 index 映射；失败行保留错误原因（原文保留由调用方处理）。 */
data class TranslationOutcome(
    val translations: Map<Int, String>,
    val failed: Map<Int, String>,
)

/**
 * 分批 + 严格对齐 + 降级重试的翻译编排（本地与云端共用，见计划书 §9.2）。
 *
 * 1. 按 [SubtitleBatcher] 切成 8–12 句 / 字符封顶的批次；
 * 2. 每批严格校验 `␟序号␟` 对齐，失败则对半拆批各重试一次；
 * 3. 仍失败的行逐句单独重试（最多 2 次）；
 * 4. 仍失败的行记入 [TranslationOutcome.failed]，绝不拿原文或拒答文案硬凑。
 *
 * 云端 `429` / `5xx` 做指数退避重试；`401/403`（[CloudAiHttpException.authError]）立即中止整个任务。
 */
class TranslationPipeline(
    private val maxLines: Int = 8,
    private val maxChars: Int = SubtitleBatcher.DEFAULT_MAX_CHARS,
    /** 退避基数（毫秒）：2s、4s；单测可传 0。 */
    private val retryBaseDelayMs: Long = 2_000L,
) {

    suspend fun translateAll(
        provider: TranslationProvider,
        lines: List<TranslationLine>,
        sourceLang: String,
        targetLang: String,
        options: MtOptions = MtOptions(),
        onLinesTranslated: (List<TranslationLine>) -> Unit = {},
    ): TranslationOutcome {
        val translations = LinkedHashMap<Int, String>()
        val failed = LinkedHashMap<Int, String>()
        if (lines.isEmpty()) return TranslationOutcome(translations, failed)

        for (batch in SubtitleBatcher.batches(lines, maxLines, maxChars)) {
            val pending = LinkedHashSet(batch.map { it.index })
            if (batch.size == 1) {
                // 单行批次直接按「单句最多 2 次尝试」处理，不额外重复整批
                retrySingle(provider, batch[0], sourceLang, targetLang, options, translations, failed, pending, onLinesTranslated)
                continue
            }
            val direct = tryTranslate(provider, batch, sourceLang, targetLang, options, retries = 1)
            if (direct != null) {
                accept(direct, translations, pending, onLinesTranslated)
                continue
            }
            // 对半拆批各重试一次
            for (half in SubtitleBatcher.splitHalf(batch)) {
                if (half.size == 1) {
                    // 半批只剩一句：直接走单句重试（最多 2 次尝试）
                    retrySingle(provider, half[0], sourceLang, targetLang, options, translations, failed, pending, onLinesTranslated)
                    continue
                }
                val halfOut = tryTranslate(provider, half, sourceLang, targetLang, options, retries = 1)
                if (halfOut != null) {
                    accept(halfOut, translations, pending, onLinesTranslated)
                } else {
                    // 子批仍失败 → 逐句重试（每句最多 2 次尝试）
                    for (line in half) {
                        retrySingle(provider, line, sourceLang, targetLang, options, translations, failed, pending, onLinesTranslated)
                    }
                }
            }
            // 兜底：任何仍未翻译也未记失败的行标记失败
            for (idx in pending) {
                if (idx !in failed && idx !in translations) failed[idx] = lastError ?: "翻译失败"
            }
        }
        return TranslationOutcome(translations, failed)
    }

    private var lastError: String? = null

    private fun accept(
        out: List<TranslationLine>,
        translations: MutableMap<Int, String>,
        pending: MutableSet<Int>,
        onLinesTranslated: (List<TranslationLine>) -> Unit,
    ) {
        out.forEach {
            translations[it.index] = it.text
            pending.remove(it.index)
        }
        onLinesTranslated(out)
    }

    private suspend fun retrySingle(
        provider: TranslationProvider,
        line: TranslationLine,
        sourceLang: String,
        targetLang: String,
        options: MtOptions,
        translations: MutableMap<Int, String>,
        failed: MutableMap<Int, String>,
        pending: MutableSet<Int>,
        onLinesTranslated: (List<TranslationLine>) -> Unit,
    ) {
        val single = tryTranslate(provider, listOf(line), sourceLang, targetLang, options, retries = 1, retryAlignment = true)
        if (single != null) {
            accept(single, translations, pending, onLinesTranslated)
        } else {
            failed[line.index] = lastError ?: "翻译失败"
            pending.remove(line.index)
        }
    }

    /**
     * 尝试翻译一个批次；成功返回严格校验过的行，失败返回 null（原因记在 [lastError]）。
     * 可重试错误（429 / 5xx / 超时等 CloudAiHttpException.retryable）按 [retries] 退避重试；
     * 401/403 立即抛出中止整个任务。
     */
    private suspend fun tryTranslate(
        provider: TranslationProvider,
        batch: List<TranslationLine>,
        sourceLang: String,
        targetLang: String,
        options: MtOptions,
        retries: Int,
        retryAlignment: Boolean = false,
    ): List<TranslationLine>? {
        var attempt = 0
        while (true) {
            try {
                val out = provider.translateBatch(batch, sourceLang, targetLang, options)
                validateStrict(batch, out)
                lastError = null
                return out
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudAiHttpException) {
                if (e.authError) throw e
                lastError = e.message
                if (e.retryable && attempt < retries) {
                    attempt++
                    if (retryBaseDelayMs > 0) delay(retryBaseDelayMs * (1L shl (attempt - 1)))
                    continue
                }
                return null
            } catch (e: AlignmentException) {
                lastError = e.message ?: "对齐失败"
                if (retryAlignment && attempt < retries) {
                    attempt++
                    if (retryBaseDelayMs > 0) delay(retryBaseDelayMs)
                    continue
                }
                return null
            } catch (e: Exception) {
                lastError = e.message ?: "翻译失败"
                return null
            }
        }
    }

    /** 校验 provider 返回值：行数、序号、顺序、文本非空必须与请求完全一致。 */
    private fun validateStrict(request: List<TranslationLine>, out: List<TranslationLine>) {
        if (out.size != request.size) {
            throw AlignmentException("返回行数 ${out.size} 与请求 ${request.size} 不一致")
        }
        for (i in request.indices) {
            if (out[i].index != request[i].index) throw AlignmentException("返回序号与请求不一致")
            if (out[i].text.isBlank()) throw AlignmentException("第 ${request[i].index} 行译文为空")
        }
    }
}
