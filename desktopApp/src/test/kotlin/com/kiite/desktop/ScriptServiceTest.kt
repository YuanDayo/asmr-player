package com.kiite.desktop

import com.kiite.desktop.script.ScriptService
import com.kiite.player.core.ReadingPosition
import com.kiite.player.core.ReadingState
import com.kiite.player.core.TimedLine
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.junit.Assert.*
import org.junit.Test

class ScriptServiceTest {

    private fun writePdf(file: File, lines: List<String>, password: String? = null) {
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.LETTER)
            doc.addPage(page)
            val font = PDType1Font(Standard14Fonts.FontName.HELVETICA)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(font, 12f)
                var y = 720f
                for (l in lines) {
                    cs.newLineAtOffset(50f, if (y == 720f) 0f else -18f)
                    if (y != 720f) cs.newLineAtOffset(0f, -18f) // keep spacing
                    cs.showText(l)
                    y -= 18f
                }
                cs.endText()
            }
            if (password != null) {
                doc.protect(StandardProtectionPolicy("owner-$password", password, org.apache.pdfbox.pdmodel.encryption.AccessPermission()))
            }
            doc.save(file)
        }
    }

    @Test
    fun eightFormats_parse_and_pdfDegradesGracefully() {
        val dir = Files.createTempDirectory("kiite-scripts-").toFile()
        val root = Files.createTempDirectory("kiite-sroot-").toFile()
        val env = TestEnv(File(dir, "env"))
        try {
            val plain = "第一句：欢迎来到测试作品。\n第二句：今天的声音很轻柔。\n第三句：晚安，好梦。"
            val files = listOf(
                "台本.txt" to plain,
                "台本.md" to "# 标题\n\n**第一句**：欢迎来到测试作品\n\n第二句：今天的声音很轻柔",
                "台本.lrc" to "[00:01.00]第一句\n[00:03.50]第二句\n[00:06.00]第三句",
                "台本.srt" to "1\n00:00:01,000 --> 00:00:03,000\n第一句字幕\n\n2\n00:00:03,500 --> 00:00:06,000\n第二句字幕\n",
                "台本.vtt" to "WEBVTT\n\n00:01.000 --> 00:03.000\n第一句VTT\n\n00:03.500 --> 00:06.000\n第二句VTT\n",
                "台本.ass" to "[Script Info]\nScriptType: v4.00+\n\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\nDialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,{\\pos(1,1)}第一句ASS\nDialogue: 0,0:00:03.50,0:00:06.00,Default,,0,0,0,,第二句ASS\n",
            )
            val scriptService = ScriptService(
                env.db,
                absPathForRel = { _, rel -> File(root, rel).absolutePath },
            )
            files.forEach { (name, content) ->
                val f = File(dir, name)
                f.writeText(content, Charsets.UTF_8)
                val parsed = scriptService.parseFile(f)
                assertFalse("$name 解析不应为空：${parsed.warning}", parsed.isEmpty)
            }

            // docx
            val docx = File(dir, "台本.docx")
            ZipOutputStream(docx.outputStream()).use { z ->
                z.putNextEntry(ZipEntry("word/document.xml"))
                z.write("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body><w:p><w:r><w:t>第一句DOCX</w:t></w:r></w:p><w:p><w:r><w:t>第二句DOCX</w:t></w:r></w:p></w:body></w:document>".toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
            val docxParsed = scriptService.parseFile(docx)
            assertEquals(com.kiite.player.core.ScriptFormat.DOCX, docxParsed.format)
            assertTrue(docxParsed.plainText.contains("第一句DOCX"))

            // 正常 PDF（文字型）
            val pdf = File(dir, "台本.pdf")
            writePdf(pdf, listOf("First PDF script sentence.", "Second PDF script sentence."))
            val pdfParsed = scriptService.parseFile(pdf)
            assertFalse("文字 PDF 应能抽出正文：${pdfParsed.warning}", pdfParsed.isEmpty)
            assertTrue(pdfParsed.plainText.contains("First PDF script"))

            // 加密 PDF -> 降级返回 null/warning，不抛异常
            val encPdf = File(dir, "加密.pdf")
            writePdf(encPdf, listOf("Secret content"), password = "abc123")
            val encParsed = scriptService.parseFile(encPdf)
            assertTrue(encParsed.isEmpty)
            assertNotNull(encParsed.warning)

            // 空白扫描型 PDF -> 降级 warning
            val blankPdf = File(dir, "空白扫描.pdf")
            PDDocument().use { d -> d.addPage(PDPage()); d.save(blankPdf) }
            val blankParsed = scriptService.parseFile(blankPdf)
            assertTrue(blankParsed.isEmpty)
            assertNotNull(blankParsed.warning)
        } finally {
            env.close()
            dir.deleteRecursively()
            root.deleteRecursively()
        }
    }

    @Test
    fun manualScript_readingFingerprint_calibration_and_historicalBookmarks() {
        val root = Files.createTempDirectory("kiite-sroot2-").toFile()
        val envDir = Files.createTempDirectory("kiite-senv2-").toFile()
        val env = TestEnv(File(envDir, "env"))
        try {
            TestEnv.writeWav(File(root, "RJ0654321/01.wav"), 30.0)
            val s1 = File(root, "RJ0654321/字幕A.lrc")
            s1.writeText("[00:01.00]Alpha line\n[00:03.00]Beta line\n[00:05.00]Gamma line\n[00:08.00]Delta line\n", Charsets.UTF_8)
            val s2 = File(root, "RJ0654321/字幕B.txt")
            s2.writeText("纯文本第一行\n纯文本第二行\n", Charsets.UTF_8)
            env.library.registerRoot(root.absolutePath)
            assertTrue(env.library.scan().completed)
            val work = env.library.listWorks().single()
            val track = env.library.listTracks(work.instanceId).single()
            val scriptSvc = ScriptService(env.db, { rid, rel -> File(env.library.rootAbsForInternalCheck(rid)!!, rel).absolutePath })

            // 自动匹配已挂上字幕A；手动指定字幕B后 manual=1 置顶
            assertTrue(track.scripts.isNotEmpty())
            val setRes = scriptSvc.setManualScript(track.trackId, "RJ0654321/字幕B.txt")
            assertTrue(setRes.isSuccess)
            val sidB = setRes.getOrThrow()
            assertEquals("RJ0654321/字幕B.txt", scriptSvc.manualScriptRel(track.trackId))
            val viewB = scriptSvc.loadScriptForTrack(track.trackId).getOrThrow()
            assertEquals(sidB, viewB.scriptId)
            assertFalse(viewB.parsed.isEmpty)

            // 阅读位置指纹校验：同内容恢复成功，内容改动后 validPlain 返回 null
            val fpPlain = ReadingState.fingerprintPlain(viewB.parsed.plainText)
            scriptSvc.saveReadingPosition(track.trackId, sidB, ReadingPosition(lineCount = 2, ratio = 0.65f, manual = true, fingerprint = fpPlain, updatedAt = 10L))
            val restored = scriptSvc.loadPlainReadingPosition(track.trackId, sidB, viewB.parsed.plainText)
            assertNotNull(restored)
            assertEquals(0.65f, restored!!.ratio, 0.001f)
            assertNull(scriptSvc.loadPlainReadingPosition(track.trackId, sidB, "被改过的正文"))

            // 手动指定时间轴台本 -> 校准整体偏移、单句起点与范围平移
            val sidA = scriptSvc.setManualScript(track.trackId, "RJ0654321/字幕A.lrc").getOrThrow()
            val viewA = scriptSvc.loadScriptForTrack(track.trackId).getOrThrow()
            val raw = viewA.parsed.timedLines
            assertTrue(raw.size >= 4)
            scriptSvc.shiftOffset(track.trackId, sidA, 1000L, raw)
            assertEquals(1000L, scriptSvc.loadCalibration(track.trackId, sidA, raw.size).offsetMs)
            scriptSvc.nudgeLineStart(track.trackId, sidA, 1, 500L, raw)
            val calAfter = scriptSvc.loadCalibration(track.trackId, sidA, raw.size)
            assertTrue(calAfter.lines[1]?.startDelta == 500L)
            scriptSvc.shiftRange(track.trackId, sidA, 2, 3, 800L, raw)
            val calRange = scriptSvc.loadCalibration(track.trackId, sidA, raw.size)
            assertEquals(800L, calRange.lines[2]!!.startDelta)
            assertEquals(800L, calRange.lines[3]!!.startDelta)
            assertEquals(0L, calRange.lines[0]?.startDelta ?: 0L)
            // 行数变化时旧微调作废
            assertEquals(0L, scriptSvc.loadCalibration(track.trackId, sidA, raw.size + 1).offsetMs)

            // 书签绑定 ScriptId：切到另一台本后书签变历史版本且拒绝跳行
            val bm = scriptSvc.addBookmark(track.trackId, sidA, 1, 4500L, "Beta line", "Alpha line", "Gamma line")
            val listCurrent = scriptSvc.listBookmarks(track.trackId, sidA)
            assertFalse(listCurrent.single().historicalScript)
            assertEquals(1, scriptSvc.bookmarkJumpLine(bm, raw.size))

            val listOther = scriptSvc.listBookmarks(track.trackId, sidB)
            assertTrue("ScriptId 不同必须标为历史台本书签", listOther.single().historicalScript)
            assertNull("历史台本书签绝不按旧行号跳行", scriptSvc.bookmarkJumpLine(listOther.single(), 10))

            // 清除手动指定 -> 标记 cleared，下次扫描恢复自动匹配
            scriptSvc.clearManualScript(track.trackId)
            assertNull(scriptSvc.manualScriptRel(track.trackId))
            assertTrue(env.library.scan().completed)
            assertTrue(env.library.listTracks(work.instanceId).single().scripts.none { it.manual })
        } finally {
            env.close()
            root.deleteRecursively()
            envDir.deleteRecursively()
        }
    }
}
