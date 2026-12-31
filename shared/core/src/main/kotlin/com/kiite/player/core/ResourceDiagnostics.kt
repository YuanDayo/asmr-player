package com.kiite.player.core

import java.nio.charset.Charset

/** 诊断条目的严重程度（列表排序与配色用）。 */
enum class DiagSeverity(val label: String) {
    ERROR("问题"),
    WARN("注意"),
    INFO("提示"),
}

/** 资源诊断分类：用户能直接区分「未找到 / 格式不支持 / 时间轴无效 / 编码异常…」。 */
enum class DiagType(val label: String, val severity: DiagSeverity) {
    TRACK_FILE_MISSING("音频文件缺失", DiagSeverity.ERROR),
    SCRIPT_FILE_MISSING("台本文件缺失", DiagSeverity.ERROR),
    SCRIPT_NOT_FOUND("未找到台本", DiagSeverity.WARN),
    FORMAT_UNSUPPORTED("格式不支持", DiagSeverity.WARN),
    PARSE_FAILED("台本解析失败", DiagSeverity.WARN),
    EMPTY_SCRIPT("台本为空", DiagSeverity.WARN),
    TIMELINE_INVALID("时间轴无效", DiagSeverity.WARN),
    NO_TIMELINE("无时间轴", DiagSeverity.INFO),
    ENCODING_ISSUE("编码异常", DiagSeverity.WARN),
    MATCH_AMBIGUOUS("并列候选", DiagSeverity.INFO),
}

/** 一条曲目在诊断前的只读探针结果（由 App 层读盘/解析后填入，核心逻辑不碰磁盘）。 */
data class TrackProbe(
    val trackPath: String,
    val trackName: String,
    val trackExists: Boolean = true,
    /** 同一作品内发现的台本文件总数。 */
    val projectScriptFiles: Int = 0,
    val manualScriptPath: String? = null,
    val manualScriptExists: Boolean? = null,
    /** 用户已在匹配向导里标记「这一集没有台本」。 */
    val ignoredScript: Boolean = false,
    /** 音频里有内嵌歌词/台本。 */
    val embeddedLyrics: Boolean = false,
    val primaryScript: ScriptInspect? = null,
    /** 主台本缺失时，是否还有其它存在的候选可用。 */
    val fallbackScriptName: String? = null,
)

/** 对当前主台本的只读检查结果。 */
data class ScriptInspect(
    val name: String,
    val format: ScriptFormat,
    val exists: Boolean,
    val manual: Boolean = false,
    val ambiguous: Boolean = false,
    val parseWarning: String? = null,
    val timedLineCount: Int = 0,
    val plainChars: Int = 0,
    val encodingIssue: String? = null,
)

data class DiagnosticItem(
    val type: DiagType,
    val trackName: String,
    val detail: String,
    val path: String? = null,
)

data class DiagnosticReport(
    val totalTracks: Int,
    val items: List<DiagnosticItem>,
) {
    val problems: List<DiagnosticItem> get() = items.filter { it.type.severity != DiagSeverity.INFO }
    val notices: List<DiagnosticItem> get() = items.filter { it.type.severity == DiagSeverity.INFO }
    val counts: Map<DiagType, Int> get() = items.groupingBy { it.type }.eachCount()
    /** 没有 ERROR/WARN；只有 NO_TIMELINE / 并列候选这类提示时仍算通过。 */
    val clean: Boolean get() = problems.isEmpty()
}

/**
 * 资源诊断（B6）：把「未找到 / 格式不支持 / 解析失败 / 台本为空 / 时间轴无效 / 无时间轴 /
 * 编码异常 / 文件缺失 / 并列候选」分开报给用户。
 *
 * 纯函数、只读：不写任何文件，也不修改扫描结果、手动指定或校准。
 */
object ResourceDiagnostics {

    fun diagnose(probes: List<TrackProbe>): DiagnosticReport {
        val items = ArrayList<DiagnosticItem>()
        for (p in probes) {
            diagnoseOne(p, items)
        }
        items.sortWith(
            compareBy<DiagnosticItem> { it.type.severity.ordinal }
                .thenBy { it.type.ordinal }
                .thenBy { it.trackName }
                .thenBy { it.detail },
        )
        return DiagnosticReport(totalTracks = probes.size, items = items)
    }

    private fun diagnoseOne(p: TrackProbe, out: MutableList<DiagnosticItem>) {
        if (!p.trackExists) {
            out += DiagnosticItem(
                DiagType.TRACK_FILE_MISSING,
                p.trackName,
                "音频文件不存在（可能被移动、重命名或删除）；可重新扫描曲库或在匹配报告里核对",
                p.trackPath,
            )
        }

        val script = p.primaryScript
        if (script == null) {
            if (!p.manualScriptPath.isNullOrBlank()) {
                out += DiagnosticItem(
                    DiagType.SCRIPT_FILE_MISSING,
                    p.trackName,
                    "手动指定的台本文件不存在：" + p.manualScriptPath,
                    p.manualScriptPath,
                )
            } else if (!p.embeddedLyrics && !p.ignoredScript) {
                val detail = if (p.projectScriptFiles <= 0) {
                    "作品内没有找到台本文件，音频里也没有内嵌台本；可手动选择台本"
                } else {
                    "作品内有 " + p.projectScriptFiles + " 份台本文件，但没有匹配到这一集；可在匹配向导或「选择台本」里指定"
                }
                out += DiagnosticItem(DiagType.SCRIPT_NOT_FOUND, p.trackName, detail, p.trackPath)
            }
            return
        }

        val scriptPath = p.manualScriptPath ?: script.name
        if (!script.exists) {
            val head = if (script.manual) "手动指定的台本文件不存在" else "匹配到的台本文件不存在"
            val tail = p.fallbackScriptName?.let { "；可改用其他候选：" + it }.orEmpty()
            out += DiagnosticItem(
                DiagType.SCRIPT_FILE_MISSING,
                p.trackName,
                head + "：" + script.name + tail,
                scriptPath,
            )
            return
        }

        // 有内容可读时才继续判断时间轴，否则按「空 / 解析失败」收口，避免同类问题报两遍
        if (script.encodingIssue != null) {
            out += DiagnosticItem(
                DiagType.ENCODING_ISSUE,
                p.trackName,
                "「" + script.name + "」" + script.encodingIssue,
                scriptPath,
            )
        }

        val warning = script.parseWarning?.trim().orEmpty()
        if (script.format == ScriptFormat.UNKNOWN) {
            val extra = if (warning.isNotEmpty()) "（" + warning + "）" else ""
            out += DiagnosticItem(
                DiagType.FORMAT_UNSUPPORTED,
                p.trackName,
                "「" + script.name + "」扩展名不在支持范围（txt/md/lrc/srt/vtt/ass/docx/pdf），已尝试按纯文本读取" + extra,
                scriptPath,
            )
            return
        }

        val hasContent = script.timedLineCount > 0 || script.plainChars > 0
        if (!hasContent) {
            if (warning.isNotEmpty()) {
                out += DiagnosticItem(
                    DiagType.PARSE_FAILED,
                    p.trackName,
                    "「" + script.name + "」" + warning,
                    scriptPath,
                )
            } else {
                out += DiagnosticItem(
                    DiagType.EMPTY_SCRIPT,
                    p.trackName,
                    "「" + script.name + "」没有可显示的文本（空文件或只有元数据）",
                    scriptPath,
                )
            }
            return
        }
        if (warning.isNotEmpty() && script.timedLineCount == 0) {
            // 有正文但带解析警告（例如 PDF 只抽到部分文本）：仍提示，但不拦阅读
            out += DiagnosticItem(
                DiagType.PARSE_FAILED,
                p.trackName,
                "「" + script.name + "」" + warning,
                scriptPath,
            )
        }

        if (script.format.isTimed && script.timedLineCount == 0) {
            out += DiagnosticItem(
                DiagType.TIMELINE_INVALID,
                p.trackName,
                "「" + script.name + "」是 " + script.format.label + " 格式，但没有解析出有效时间轴（检查时间标签格式）",
                scriptPath,
            )
        } else if (!script.format.isTimed && script.timedLineCount == 0 && warning.isEmpty()) {
            out += DiagnosticItem(
                DiagType.NO_TIMELINE,
                p.trackName,
                "「" + script.name + "」是纯文本台本（" + script.format.label + "），没有时间轴：按播放进度比例跟随，无法逐句高亮/校准",
                scriptPath,
            )
        }

        if (script.ambiguous && !script.manual) {
            out += DiagnosticItem(
                DiagType.MATCH_AMBIGUOUS,
                p.trackName,
                "有多个相近候选台本，当前选中的是「" + script.name + "」；建议在匹配向导里核对或手动指定",
                scriptPath,
            )
        }
    }
}

/**
 * 台本编码只读检查：BOM、UTF-16、UTF-8 非法字节、GBK 回退、NUL 与控制字符。
 * 返回 null 表示没发现异常；返回文案直接给诊断报告展示。
 */
object EncodingDiagnostics {

    /** 只检查文件开头这么多字节，避免超大台本拖慢诊断。 */
    const val SAMPLE_BYTES = 256 * 1024

    fun inspect(bytes: ByteArray, truncated: Boolean = false): String? {
        if (bytes.isEmpty()) return null
        // UTF-16 BOM
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            val text = String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            return inspectDecoded(text, "UTF-16LE")
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            val text = String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            return inspectDecoded(text, "UTF-16BE")
        }
        val offset = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) 3 else 0
        val body = if (offset > 0) bytes.copyOfRange(offset, bytes.size) else bytes
        val sample = if (truncated) body.copyOfRange(0, completeUtf8Prefix(body)) else body
        if (sample.isEmpty()) return null

        val nulCount = sample.count { it == 0.toByte() }
        if (nulCount * 20 > sample.size) {
            return "包含较多 NUL 字节（可能是缺少 BOM 的 UTF-16，或不是纯文本文件）"
        }

        val utf8 = String(sample, Charsets.UTF_8)
        val bad = utf8.count { it == '\uFFFD' }
        if (bad > 0) {
            val gbk = runCatching { String(sample, Charset.forName("GBK")) }.getOrNull()
            val gbkTrimmed = if (truncated && gbk != null) gbk.trimEnd('\uFFFD') else gbk
            val gbkBad = gbkTrimmed?.count { it == '\uFFFD' } ?: Int.MAX_VALUE
            return when {
                gbkTrimmed != null && gbkBad == 0 ->
                    "检测到非 UTF-8 编码（已按 GBK 兼容解码），如仍显示乱码建议另存为 UTF-8"
                gbkTrimmed != null && gbkBad < bad ->
                    "部分字节无法解码（UTF-8/GBK 均有替换字符），文件可能损坏或编码混杂"
                else -> "包含无法解码的字节（" + bad + " 个替换字符），可能存在乱码"
            }
        }
        val control = utf8.count { c -> c.code < 0x20 && c != '\n' && c != '\r' && c != '\t' }
        if (control * 50 > utf8.length) {
            return "包含较多异常控制字符，可能不是纯文本或编码已损坏"
        }
        return null
    }

    private fun inspectDecoded(text: String, label: String): String? {
        val bad = text.count { it == '\uFFFD' }
        if (bad > 0) return label + " 内容里出现 " + bad + " 个替换字符，可能存在乱码或文件已损坏"
        val control = text.count { c -> c.code < 0x20 && c != '\n' && c != '\r' && c != '\t' }
        if (text.isNotEmpty() && control * 50 > text.length) {
            return label + " 内容包含较多异常控制字符，可能不是纯文本"
        }
        return null
    }

    /** 截断读取时去掉末尾不完整的 UTF-8 字符，避免把半个汉字误判成非法字节。 */
    private fun completeUtf8Prefix(bytes: ByteArray): Int {
        if (bytes.isEmpty()) return 0
        var i = bytes.size - 1
        var cont = 0
        while (i >= 0 && (bytes[i].toInt() and 0xC0) == 0x80 && cont < 4) {
            i--
            cont++
        }
        if (i < 0) return bytes.size
        val lead = bytes[i].toInt() and 0xFF
        val expected = when {
            lead and 0x80 == 0 -> 1
            lead and 0xE0 == 0xC0 -> 2
            lead and 0xF0 == 0xE0 -> 3
            lead and 0xF8 == 0xF0 -> 4
            else -> 1
        }
        return if (bytes.size - i < expected) i else bytes.size
    }
}
