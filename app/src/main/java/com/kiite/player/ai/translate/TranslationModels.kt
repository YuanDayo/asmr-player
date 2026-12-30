package com.kiite.player.ai.translate

/** 一行待翻译字幕；[index] 由调用方给定（通常是原字幕行号，从 1 开始），翻译结果必须原样带回。 */
data class TranslationLine(val index: Int, val text: String)

data class MtOptions(
    /** 术语表：原文 -> 固定译法（只注入本批命中的条目）。 */
    val glossary: Map<String, String> = emptyMap(),
    /** 文风指令，例如「自然口语」「亲昵称呼」「忠实直译」。 */
    val style: String = "",
    /** 上下文参考行（只读、不翻译、不输出）。 */
    val contextLines: List<String> = emptyList(),
)

/** 翻译服务返回的内容与请求行数 / 序号对不上（绝不能按下标硬对齐）。 */
class AlignmentException(message: String) : Exception(message)

/** 翻译后端（本地 Hy-MT3 或云端 OpenAI 兼容 API）。 */
interface TranslationProvider {
    val id: String

    /**
     * 翻译一批字幕行。约定：返回的行数、[TranslationLine.index] 必须与请求严格一致且顺序相同，
     * 否则抛 [AlignmentException]（由上层拆批 / 单句重试 / 标记失败行）。
     */
    suspend fun translateBatch(
        lines: List<TranslationLine>,
        sourceLang: String,
        targetLang: String,
        options: MtOptions = MtOptions(),
    ): List<TranslationLine>
}

object AiLanguages {
    const val AUTO = "auto"
    const val ZH_CN = "zh-CN"
    const val ZH_TW = "zh-TW"
    const val JA = "ja"
    const val EN = "en"
    const val KO = "ko"
    const val YUE = "yue"

    /** 给提示词与 UI 用的中文名称。 */
    fun displayName(code: String): String = when (code) {
        AUTO -> "自动识别"
        ZH_CN, "zh", "zh-Hans" -> "简体中文"
        ZH_TW, "zh-Hant" -> "繁体中文"
        JA, "ja-JP" -> "日语"
        EN, "en-US" -> "英语"
        KO, "ko-KR" -> "韩语"
        YUE -> "粤语"
        else -> code
    }

    /** 校验目标语言是否受支持（Hy-MT3 支持 102 种语言；这里只拦明显非法的空串/控制字符）。 */
    fun isValidTarget(code: String): Boolean {
        val c = code.trim()
        if (c.length !in 2..16) return false
        return c.all { it.isLetterOrDigit() || it == '-' || it == '_' }
    }
}
