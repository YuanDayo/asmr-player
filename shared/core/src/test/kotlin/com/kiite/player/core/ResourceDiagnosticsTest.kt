package com.kiite.player.core

import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** B6：资源诊断分类与编码只读检查。 */
class ResourceDiagnosticsTest {

    private fun timed(
        name: String = "01 序章.lrc",
        format: ScriptFormat = ScriptFormat.LRC,
        exists: Boolean = true,
        lines: Int = 10,
        plain: Int = 0,
        warning: String? = null,
        encoding: String? = null,
        manual: Boolean = false,
        ambiguous: Boolean = false,
    ) = ScriptInspect(
        name = name,
        format = format,
        exists = exists,
        manual = manual,
        ambiguous = ambiguous,
        parseWarning = warning,
        timedLineCount = lines,
        plainChars = plain,
        encodingIssue = encoding,
    )

    private fun probe(
        track: String = "01.wav",
        script: ScriptInspect? = timed(),
        exists: Boolean = true,
        projectScripts: Int = 3,
        manualPath: String? = null,
        ignored: Boolean = false,
        embedded: Boolean = false,
        fallback: String? = null,
    ) = TrackProbe(
        trackPath = "/p/$track",
        trackName = track,
        trackExists = exists,
        projectScriptFiles = projectScripts,
        manualScriptPath = manualPath,
        ignoredScript = ignored,
        embeddedLyrics = embedded,
        primaryScript = script,
        fallbackScriptName = fallback,
    )

    @Test
    fun `正常匹配带时间轴不报问题`() {
        val report = ResourceDiagnostics.diagnose(listOf(probe()))
        assertTrue(report.clean)
        assertTrue(report.items.isEmpty())
        assertEquals(1, report.totalTracks)
    }

    @Test
    fun `未找到台本区分有没有台本文件`() {
        val noFiles = ResourceDiagnostics.diagnose(listOf(probe(script = null, projectScripts = 0)))
        assertEquals(DiagType.SCRIPT_NOT_FOUND, noFiles.items.single().type)
        assertTrue(noFiles.items.single().detail.contains("没有找到台本文件"))

        val hasFiles = ResourceDiagnostics.diagnose(listOf(probe(script = null, projectScripts = 4)))
        assertEquals(DiagType.SCRIPT_NOT_FOUND, hasFiles.items.single().type)
        assertTrue(hasFiles.items.single().detail.contains("4 份台本"))
        assertFalse(hasFiles.clean)
    }

    @Test
    fun `标记无台本或内嵌台本不报未找到`() {
        assertTrue(
            ResourceDiagnostics.diagnose(listOf(probe(script = null, ignored = true))).items.isEmpty(),
        )
        assertTrue(
            ResourceDiagnostics.diagnose(listOf(probe(script = null, embedded = true))).items.isEmpty(),
        )
    }

    @Test
    fun `音频或台本文件缺失单独分类`() {
        val noTrack = ResourceDiagnostics.diagnose(listOf(probe(exists = false)))
        assertTrue(noTrack.items.any { it.type == DiagType.TRACK_FILE_MISSING })

        val missingScript = ResourceDiagnostics.diagnose(
            listOf(
                probe(
                    script = timed(exists = false, manual = true, lines = 0),
                    manualPath = "/p/01.lrc",
                    fallback = "01 备用.lrc",
                ),
            ),
        )
        val item = missingScript.items.single()
        assertEquals(DiagType.SCRIPT_FILE_MISSING, item.type)
        assertTrue(item.detail.contains("手动指定"))
        assertTrue(item.detail.contains("01 备用.lrc"))

        val missingManualWithoutAttachment = ResourceDiagnostics.diagnose(
            listOf(probe(script = null, manualPath = "/p/gone.lrc")),
        )
        assertEquals(DiagType.SCRIPT_FILE_MISSING, missingManualWithoutAttachment.items.single().type)
    }

    @Test
    fun `未知扩展名报格式不支持且不重复报时间轴`() {
        val report = ResourceDiagnostics.diagnose(
            listOf(probe(script = timed(name = "01.epub", format = ScriptFormat.UNKNOWN, lines = 0, plain = 10))),
        )
        val item = report.items.single()
        assertEquals(DiagType.FORMAT_UNSUPPORTED, item.type)
        assertTrue(item.detail.contains("扩展名不在支持范围"))
    }

    @Test
    fun `解析警告与空台本区分开`() {
        val failed = ResourceDiagnostics.diagnose(
            listOf(probe(script = timed(name = "01.pdf", format = ScriptFormat.PDF, lines = 0, plain = 0, warning = "无法从 PDF 提取文本（可能是扫描件）"))),
        )
        assertEquals(DiagType.PARSE_FAILED, failed.items.single().type)

        val empty = ResourceDiagnostics.diagnose(
            listOf(probe(script = timed(name = "01.txt", format = ScriptFormat.TXT, lines = 0, plain = 0))),
        )
        assertEquals(DiagType.EMPTY_SCRIPT, empty.items.single().type)
    }

    @Test
    fun `时间轴格式没解析出句子报时间轴无效`() {
        val report = ResourceDiagnostics.diagnose(
            listOf(probe(script = timed(name = "01.srt", format = ScriptFormat.SRT, lines = 0, plain = 120))),
        )
        val item = report.items.single()
        assertEquals(DiagType.TIMELINE_INVALID, item.type)
        assertTrue(item.detail.contains("有效时间轴"))
    }

    @Test
    fun `纯文本台本只报无时间轴提示不算问题`() {
        val report = ResourceDiagnostics.diagnose(
            listOf(probe(script = timed(name = "01.txt", format = ScriptFormat.TXT, lines = 0, plain = 500))),
        )
        assertEquals(DiagType.NO_TIMELINE, report.items.single().type)
        assertTrue(report.clean)
        assertEquals(1, report.notices.size)
        assertTrue(report.problems.isEmpty())
    }

    @Test
    fun `编码异常与并列候选分别提示`() {
        val report = ResourceDiagnostics.diagnose(
            listOf(
                probe(
                    track = "01.wav",
                    script = timed(encoding = "检测到非 UTF-8 编码（已按 GBK 兼容解码）"),
                ),
                probe(
                    track = "02.wav",
                    script = timed(name = "02.lrc", ambiguous = true),
                ),
            ),
        )
        assertTrue(report.items.any { it.type == DiagType.ENCODING_ISSUE })
        val ambiguous = report.items.single { it.type == DiagType.MATCH_AMBIGUOUS }
        assertEquals(DiagSeverity.INFO, ambiguous.type.severity)
        assertEquals(1, report.problems.size)
        assertEquals(1, report.notices.size)
    }

    @Test
    fun `手动指定时不再提示并列候选`() {
        val report = ResourceDiagnostics.diagnose(
            listOf(probe(script = timed(ambiguous = true, manual = true))),
        )
        assertTrue(report.items.isEmpty())
    }

    @Test
    fun `问题排在提示前面并按分类计数`() {
        val report = ResourceDiagnostics.diagnose(
            listOf(
                probe(track = "a.wav", script = null, projectScripts = 1),
                probe(track = "b.wav", script = timed(name = "b.txt", format = ScriptFormat.TXT, lines = 0, plain = 10)),
                probe(track = "c.wav", script = timed(exists = false, lines = 0)),
            ),
        )
        val severities = report.items.map { it.type.severity.ordinal }
        assertEquals(severities.sorted(), severities)
        assertEquals(3, report.counts.values.sum())
        assertEquals(2, report.problems.size)
        assertEquals(1, report.notices.size)
    }

    // ---------- 编码检查 ----------

    @Test
    fun `正常 UTF-8 与空内容不报编码异常`() {
        assertNull(EncodingDiagnostics.inspect(ByteArray(0)))
        assertNull(EncodingDiagnostics.inspect("第一章 雨夜\n[00:01] 你好".toByteArray(Charsets.UTF_8)))
        assertNull(EncodingDiagnostics.inspect("汉字内容".toByteArray(Charsets.UTF_8) + "。".toByteArray(Charsets.UTF_8), truncated = false))
    }

    @Test
    fun `GBK 编码被识别为编码异常`() {
        val gbk = "第一章 雨夜，你好。".toByteArray(Charset.forName("GBK"))
        val issue = EncodingDiagnostics.inspect(gbk)
        assertNotNull(issue)
        assertTrue(issue!!.contains("GBK") || issue.contains("无法解码"))
    }

    @Test
    fun `截断读取末尾半个汉字不误判`() {
        val bytes = "你好世界".toByteArray(Charsets.UTF_8)
        // 去掉最后一个字节：末尾汉字不完整
        val cut = bytes.copyOfRange(0, bytes.size - 1)
        assertNull(EncodingDiagnostics.inspect(cut, truncated = true))
    }

    @Test
    fun `NUL 字节与异常控制字符被识别`() {
        val nul = ByteArray(64) { 0 }
        assertNotNull(EncodingDiagnostics.inspect(nul))
        val control = ByteArray(64) { 0x01 }
        assertNotNull(EncodingDiagnostics.inspect(control))
    }

    @Test
    fun `UTF-16 带 BOM 的合法文本不误报`() {
        val text = "第一章 雨夜"
        val payload = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        assertNull(EncodingDiagnostics.inspect(payload))
        // 缺少 BOM 的 UTF-16 会出现大量 NUL
        assertNotNull(EncodingDiagnostics.inspect(text.toByteArray(Charsets.UTF_16LE)))
    }
}
