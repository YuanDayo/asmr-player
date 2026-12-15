package com.kiite.player.domain

import com.kiite.player.core.CalibrationMath
import com.kiite.player.core.ParsedScript
import com.kiite.player.core.ScriptAttachment
import com.kiite.player.core.ScriptFormat
import com.kiite.player.core.TimedLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 播放页台本状态胶囊：只输出人话状态，细节留给展开详情。 */
class ScriptStatusTest {

    private val timed = ParsedScript(
        format = ScriptFormat.VTT,
        plainText = "第一句\n第二句",
        timedLines = listOf(
            TimedLine(1_000L, 2_000L, "第一句"),
            TimedLine(3_000L, 4_000L, "第二句"),
        ),
    )

    @Test
    fun `有时间轴是已同步，纯文本是纯文本，没有台本是未匹配`() {
        assertEquals(
            ScriptSyncKind.SYNCED,
            ScriptStatus.of(ScriptUi(parsed = timed)).kind,
        )
        assertEquals(
            ScriptSyncKind.PLAIN,
            ScriptStatus.of(ScriptUi(parsed = ParsedScript(ScriptFormat.TXT, "纯文本"))).kind,
        )
        assertEquals(
            ScriptSyncKind.UNMATCHED,
            ScriptStatus.of(ScriptUi()).kind,
        )
    }

    @Test
    fun `手动指定时来源说手动指定，格式名是人话`() {
        val att = ScriptAttachment(
            scriptPath = "/a/01.vtt",
            scriptName = "01.vtt",
            format = ScriptFormat.VTT,
            score = 900,
            reason = "同编号",
            manual = true,
        )
        val info = ScriptStatus.of(
            ScriptUi(
                attachment = att,
                parsed = timed,
                confidence = CalibrationMath.MatchConfidence.MANUAL,
            ),
        )
        assertEquals("手动指定", info.source)
        assertEquals("WebVTT 字幕时间轴", info.format)
        assertEquals("手动指定", info.confidenceText)
    }

    @Test
    fun `当前句取最后一个不晚于播放位置的行`() {
        assertEquals("第一句", ScriptStatus.currentLineText(timed, 500L))
        assertEquals("第一句", ScriptStatus.currentLineText(timed, 2_500L))
        assertEquals("第二句", ScriptStatus.currentLineText(timed, 3_000L))
        assertEquals("第二句", ScriptStatus.currentLineText(timed, 99_000L))
    }

    @Test
    fun `没有台本时当前句为空`() {
        assertNull(ScriptStatus.currentLineText(null, 1_000L))
        assertNull(ScriptStatus.currentLineText(ParsedScript(ScriptFormat.TXT, "  \n "), 0L))
    }
}
