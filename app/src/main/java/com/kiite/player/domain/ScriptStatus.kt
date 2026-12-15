package com.kiite.player.domain

import com.kiite.player.core.CalibrationMath

/**
 * 播放页台本状态胶囊的**人类可读**摘要。
 *
 * 主卡片上不再常驻「WebVTT(时间轴) · 同编号 · 精确匹配」这类工程日志：
 * 状态只说三件事之一——已同步台本 / 纯文本台本 / 未匹配；
 * 来源、格式、置信度放进展开后的详情里。
 */
enum class ScriptSyncKind(val label: String) {
    SYNCED("已同步台本"),
    PLAIN("纯文本台本"),
    UNMATCHED("未匹配"),
}

data class ScriptStatusInfo(
    val kind: ScriptSyncKind,
    /** 匹配来源（手动指定 / 同名文件 / 同编号 / 音频内嵌 / 未匹配）。 */
    val source: String,
    /** 人类可读的格式名（展开详情才显示）。 */
    val format: String,
    /** 置信度的人话版本（展开详情才显示）。 */
    val confidenceText: String,
    val hint: String?,
)

object ScriptStatus {

    fun of(ui: ScriptUi): ScriptStatusInfo {
        val parsed = ui.parsed
        val kind = when {
            parsed == null || parsed.timedLines.isEmpty() && parsed.plainText.isBlank() -> ScriptSyncKind.UNMATCHED
            parsed.timedLines.isNotEmpty() -> ScriptSyncKind.SYNCED
            else -> ScriptSyncKind.PLAIN
        }
        val att = ui.attachment
        val source = when {
            ui.fromEmbedded -> "音频内嵌"
            att == null -> "未匹配"
            att.manual -> "手动指定"
            att.reason.isNotBlank() -> att.reason
            else -> "自动匹配"
        }
        val format = when {
            ui.fromEmbedded -> "音频内嵌文本"
            att != null -> formatLabel(att.format)
            else -> "—"
        }
        val confidenceText = when (ui.confidence) {
            CalibrationMath.MatchConfidence.EXACT -> "较高（自动匹配）"
            CalibrationMath.MatchConfidence.STRONG -> "中等（自动匹配）"
            CalibrationMath.MatchConfidence.LOOSE -> "偏低（建议核对）"
            CalibrationMath.MatchConfidence.MANUAL -> "手动指定"
            CalibrationMath.MatchConfidence.EMBEDDED -> "音频内嵌"
            CalibrationMath.MatchConfidence.NONE -> "未匹配"
        }
        return ScriptStatusInfo(
            kind = kind,
            source = source,
            format = format,
            confidenceText = confidenceText,
            hint = ui.confidenceHint,
        )
    }

    /** 当前播放位置对应的台本句（伴睡形态/歌词式展示用）；无时间轴时取第一行非空正文。 */
    fun currentLineText(parsed: com.kiite.player.core.ParsedScript?, positionMs: Long): String? {
        if (parsed == null) return null
        if (parsed.timedLines.isNotEmpty()) {
            var hit = parsed.timedLines.first().text
            for (line in parsed.timedLines) {
                if (line.startMs <= positionMs) hit = line.text else break
            }
            return hit.takeIf { it.isNotBlank() }
        }
        return parsed.plainText.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
    }

    /** 格式的人类可读名：工程缩写只出现在详情里，且带上它是干什么的。 */
    fun formatLabel(format: com.kiite.player.core.ScriptFormat): String = when (format) {
        com.kiite.player.core.ScriptFormat.TXT -> "TXT 纯文本"
        com.kiite.player.core.ScriptFormat.MD -> "Markdown 文本"
        com.kiite.player.core.ScriptFormat.LRC -> "LRC 歌词时间轴"
        com.kiite.player.core.ScriptFormat.SRT -> "SRT 字幕时间轴"
        com.kiite.player.core.ScriptFormat.VTT -> "WebVTT 字幕时间轴"
        com.kiite.player.core.ScriptFormat.ASS -> "ASS 字幕时间轴"
        com.kiite.player.core.ScriptFormat.DOCX -> "Word 文档"
        com.kiite.player.core.ScriptFormat.PDF -> "PDF 文档"
        com.kiite.player.core.ScriptFormat.UNKNOWN -> "未知格式"
    }
}
