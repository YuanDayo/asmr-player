package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** F：曲库列表展示文案的纯函数规则（从 LibraryScreen 抽出）。 */
class ProjectTextsTest {

    private fun script(
        name: String = "story.txt",
        format: ScriptFormat = ScriptFormat.TXT,
        manual: Boolean = false,
    ) = ScriptAttachment(
        scriptPath = "/lib/RJ001/$name",
        scriptName = name,
        format = format,
        score = 100,
        reason = "test",
        manual = manual,
    )

    private fun track(scripts: List<ScriptAttachment>) = TrackEntry(
        path = "/lib/RJ001/01.wav",
        name = "01.wav",
        folderPath = "/lib/RJ001",
        folderName = "RJ001",
        sizeBytes = 8,
        modifiedMs = 0,
        scripts = scripts,
    )

    @Test
    fun `未匹配到台本`() {
        assertEquals("未匹配到台本", ProjectTexts.scriptSummary(track(emptyList())))
    }

    @Test
    fun `台本概要包含手动标记 时间轴与多份数量`() {
        assertEquals(
            "文本 · story.txt",
            ProjectTexts.scriptSummary(track(listOf(script()))),
        )
        assertEquals(
            "手动 · 歌词(时间轴) · lyric.lrc · 可逐句同步",
            ProjectTexts.scriptSummary(track(listOf(script("lyric.lrc", ScriptFormat.LRC, manual = true)))),
        )
        assertEquals(
            "字幕(时间轴) · a.srt 等 3 份 · 可逐句同步",
            ProjectTexts.scriptSummary(
                track(
                    listOf(
                        script("a.srt", ScriptFormat.SRT),
                        script("b.txt"),
                        script("c.txt"),
                    ),
                ),
            ),
        )
    }

    @Test
    fun `没有磁盘台本时已有 AI 字幕稿不再显示未匹配`() {
        val t = track(emptyList())
        assertEquals(
            "AI 字幕 · 原文 · 可逐句同步",
            ProjectTexts.scriptSummary(t, aiScriptLines = 3),
        )
        assertEquals(
            "AI 字幕 · 已翻译 · 可逐句同步",
            ProjectTexts.scriptSummary(t, aiScriptLines = 3, aiScriptTranslated = true),
        )
        // 空稿（无有效句）仍算未匹配
        assertEquals(
            "未匹配到台本",
            ProjectTexts.scriptSummary(t, aiScriptLines = 0, aiScriptTranslated = true),
        )
        // 已有磁盘台本时沿用磁盘台本概要
        assertEquals(
            "文本 · story.txt",
            ProjectTexts.scriptSummary(
                track(listOf(script())),
                aiScriptLines = 3,
                aiScriptTranslated = true,
            ),
        )
    }

    @Test
    fun `作品摘要展示章节 曲目 台本 压缩包与分级`() {
        val project = ProjectEntry(
            path = "/lib/RJ001",
            name = "RJ001",
            code = "RJ001",
            trackCount = 8,
            scriptCount = 2,
            chapters = listOf(ChapterEntry("a", "第一章", 4), ChapterEntry("b", "第二章", 4)),
        )
        assertEquals("2 章 · 8 首 · 2 份台本", ProjectTexts.projectMeta(project))

        val withArchive = project.copy(archiveCount = 2)
        assertEquals(
            "2 章 · 8 首 · 2 份台本 · 含压缩包 2 个 · 成人",
            ProjectTexts.projectMeta(withArchive, WorkRating.R18),
        )
        assertEquals(
            "2 章 · 8 首 · 2 份台本 · 全年龄",
            ProjectTexts.projectMeta(project, WorkRating.ALL),
        )
    }

    @Test
    fun `保存头图文件名优先 DLsite 编号与标题`() {
        val project = ProjectEntry(
            path = "/lib/某作品文件夹",
            name = "某作品文件夹",
            code = "RJ123456",
            trackCount = 1,
            scriptCount = 0,
        )
        assertEquals("RJ123456_某作品文件夹", ProjectTexts.coverFileName(project, null))
        assertEquals(
            "RJ999999_标题",
            ProjectTexts.coverFileName(project, DlsiteWork(code = "RJ999999", title = "标题")),
        )
        // 标题是空白时退回 DLsite 编号 + 文件夹名
        assertEquals(
            "RJ999999_某作品文件夹",
            ProjectTexts.coverFileName(project, DlsiteWork(code = "RJ999999", title = "   ")),
        )
        // 都没有时用兜底名
        assertEquals("kiite-cover", ProjectTexts.coverFileName(null, null))
    }
}
