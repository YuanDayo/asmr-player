package com.kiite.player.ai.translate

/** 本地 / 云端共用的提示词构造（分隔符协议见 [SubtitleAligner]）。 */
object TranslationPrompts {

    /** 只取本批文本里真实命中的术语，节省 token。 */
    fun matchedGlossary(lines: List<TranslationLine>, glossary: Map<String, String>): Map<String, String> {
        if (glossary.isEmpty()) return emptyMap()
        val joined = lines.joinToString("\n") { it.text }
        return glossary.filterKeys { it.isNotBlank() && joined.contains(it) }
    }

    fun glossaryText(hits: Map<String, String>): String =
        hits.entries.joinToString("\n") { "「${it.key}」→「${it.value}」" }

    /** 云端 system prompt。 */
    fun systemPrompt(
        targetLang: String,
        options: MtOptions,
        glossaryHits: Map<String, String> = emptyMap(),
    ): String {
        val sb = StringBuilder()
        sb.append("你是专业的字幕翻译引擎。请把用户给出的每一行字幕准确、完整、自然地翻译为")
        sb.append(AiLanguages.displayName(targetLang)).append("。\n")
        sb.append("必须按与输入完全相同的顺序和数量输出，每行格式为 `␟序号␟译文`，序号与原文一一对应；")
        sb.append("不解释、不合并、不拆分、不增删行，不要输出分隔符以外的任何内容。\n")
        sb.append("译文口语化，保留语气、称呼、拟声词与角色口癖；不做道德说教，不省略任何原文内容。")
        if (options.style.isNotBlank()) sb.append("\n文风要求：").append(options.style)
        if (glossaryHits.isNotEmpty()) {
            sb.append("\n术语表（必须采用固定译法）：\n").append(glossaryText(glossaryHits))
        }
        if (options.contextLines.isNotEmpty()) {
            sb.append("\n前文上下文（仅供理解，不要翻译也不要输出）：\n")
            sb.append(options.contextLines.joinToString("\n"))
        }
        return sb.toString()
    }

    /** 云端 user prompt：`␟序号␟原文` 逐行。 */
    fun userPrompt(lines: List<TranslationLine>): String = SubtitleAligner.formatInput(lines)

    /**
     * 本地 Hy-MT3 默认单条 user prompt（官方默认无 system prompt）：
     * 指令 + 文风 / 命中术语 / 上下文 + 待翻译行。
     */
    fun localUserPrompt(
        lines: List<TranslationLine>,
        targetLang: String,
        options: MtOptions,
        glossaryHits: Map<String, String> = emptyMap(),
    ): String {
        val sb = StringBuilder()
        sb.append("请把下面的字幕逐行翻译为").append(AiLanguages.displayName(targetLang)).append("。\n")
        sb.append("每行已带 `␟序号␟` 前缀，输出必须保留相同序号与顺序，格式为 `␟序号␟译文`；")
        sb.append("不解释、不合并、不拆分、不增删行。保留语气、称呼、拟声词与角色口癖，不省略任何内容。\n")
        if (options.style.isNotBlank()) sb.append("文风要求：").append(options.style).append("\n")
        if (glossaryHits.isNotEmpty()) sb.append("术语表（必须采用固定译法）：\n").append(glossaryText(glossaryHits)).append("\n")
        if (options.contextLines.isNotEmpty()) {
            sb.append("前文上下文（仅供理解，不要翻译或输出）：\n")
            sb.append(options.contextLines.joinToString("\n")).append("\n")
        }
        sb.append("待翻译字幕：\n").append(userPrompt(lines))
        return sb.toString()
    }
}
