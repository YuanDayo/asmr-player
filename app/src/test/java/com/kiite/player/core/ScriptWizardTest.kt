package com.kiite.player.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 台本匹配向导的纯逻辑：候选排序、首句预览、批量套用同规则。 */
class ScriptWizardTest {

    private val sep = File.separator
    private val root = "C:" + sep + "lib"
    private val project = root + sep + "RJ123456"
    private val audioDir = project + sep + "audio"
    private val scriptDir = project + sep + "台本"

    private fun track(
        folder: String = audioDir,
        name: String,
        scripts: List<ScriptAttachment> = emptyList(),
    ) = TrackEntry(
        path = folder + sep + name,
        name = name,
        folderPath = folder,
        folderName = folder.substringAfterLast(sep),
        sizeBytes = 1000,
        modifiedMs = 0,
        scripts = scripts,
    )

    private fun script(folder: String = scriptDir, name: String) = ScriptRef(
        path = folder + sep + name,
        name = name,
        folderPath = folder,
        format = ScriptFormat.of(name),
        sizeBytes = 100,
        modifiedMs = 0,
    )

    @Test
    fun `候选按分数从高到低，同项目同编号排在无关文件前`() {
        val scripts = listOf(
            script(name = "99 无关.txt"),
            script(name = "01 台本.txt"),
            script(folder = audioDir, name = "01 序章.txt"),
        )
        val ranked = ScriptWizard.rank(track(name = "01 序章.mp3"), scripts, root)
        assertEquals("01 序章.txt", ranked.first().script.name)
        assertTrue(ranked.zipWithNext().all { (a, b) -> a.score >= b.score })
        assertTrue("无关文件不该排进来", ranked.none { it.script.name == "99 无关.txt" })
    }

    @Test
    fun `已经挂在该曲目上的台本不再出现在候选里`() {
        val attached = ScriptAttachment(
            scriptPath = audioDir + sep + "01 序章.txt",
            scriptName = "01 序章.txt",
            format = ScriptFormat.TXT,
            score = 900,
            reason = "同名",
        )
        val scripts = listOf(script(folder = audioDir, name = "01 序章.txt"), script(name = "01 台本.txt"))
        val ranked = ScriptWizard.rank(track(name = "01 序章.mp3", scripts = listOf(attached)), scripts, root)
        assertTrue(ranked.none { it.script.name == "01 序章.txt" })
    }

    @Test
    fun `置信度阈值分三档`() {
        assertEquals("高", ScriptWizard.confidenceLabel(900))
        assertEquals("高", ScriptWizard.confidenceLabel(880))
        assertEquals("中", ScriptWizard.confidenceLabel(879))
        assertEquals("中", ScriptWizard.confidenceLabel(700))
        assertEquals("低", ScriptWizard.confidenceLabel(699))
    }

    @Test
    fun `批量套用跳过已有台本和已选过的曲目`() {
        val chosen = track(name = "01 序章.mp3")
        val missing = track(name = "02 雨声.mp3")
        val hasScript = track(
            name = "03 终章.mp3",
            scripts = listOf(
                ScriptAttachment(
                    scriptPath = scriptDir + sep + "03 终章.txt",
                    scriptName = "03 终章.txt",
                    format = ScriptFormat.TXT,
                    score = 900,
                    reason = "同名",
                ),
            ),
        )
        val scripts = listOf(
            script(name = "01 序章.txt"),
            script(name = "02 雨声.txt"),
            script(name = "03 终章.txt"),
        )
        val plan = ScriptWizard.batchPlan(
            tracks = listOf(chosen, missing, hasScript),
            scripts = scripts,
            rootPath = root,
            alreadyChosen = mapOf(chosen.path to scripts[0].path),
        )
        assertEquals(1, plan.size)
        assertTrue(missing.path in plan)
        assertTrue(chosen.path !in plan)
        assertTrue(hasScript.path !in plan)
    }

    @Test
    fun `批量套用的门槛太低的候选宁可留空`() {
        val scripts = listOf(script(name = "毫不相干的名字.txt"))
        val plan = ScriptWizard.batchPlan(
            tracks = listOf(track(name = "01 序章.mp3")),
            scripts = scripts,
            rootPath = root,
            minScore = Int.MAX_VALUE,
        )
        assertTrue(plan.isEmpty())
    }

    @Test
    fun `首句预览优先取第一句时间轴台词并压缩空白`() {
        val timed = ParsedScript(
            format = ScriptFormat.LRC,
            plainText = "plain",
            timedLines = listOf(
                TimedLine(0L, 1000L, "  「  第一句  台词 」  "),
                TimedLine(1000L, 2000L, "第二句"),
            ),
        )
        assertEquals("「 第一句 台词 」", ScriptWizard.firstLine(timed))
    }

    @Test
    fun `纯文本的首句预览取第一行非空正文并截断`() {
        val plain = ParsedScript(
            format = ScriptFormat.TXT,
            plainText = "\n\n  第一行正文  \n第二行",
        )
        assertEquals("第一行正文", ScriptWizard.firstLine(plain))
        val long = ParsedScript(format = ScriptFormat.TXT, plainText = "一".repeat(100))
        val preview = ScriptWizard.firstLine(long, maxChars = 10)
        assertEquals(10, preview.length)
        assertTrue(preview.endsWith("…"))
    }

    @Test
    fun `全部台本去重汇总孤儿与已挂载的台本`() {
        val orphan = script(folder = root + sep + "orphan", name = "孤儿.txt")
        val attachedDir = audioDir
        val t = track(
            name = "01 序章.mp3",
            scripts = listOf(
                ScriptAttachment(
                    scriptPath = attachedDir + sep + "01 序章.txt",
                    scriptName = "01 序章.txt",
                    format = ScriptFormat.TXT,
                    score = 900,
                    reason = "同名",
                ),
            ),
        )
        val all = ScriptWizard.allScripts(listOf(t), listOf(orphan, orphan))
        assertTrue(all.any { it.path == orphan.path })
        assertTrue(all.any { it.path == attachedDir + sep + "01 序章.txt" })
        assertEquals(2, all.size)
    }

    @Test
    fun `并列候选在向导里也标记出来`() {
        val scripts = listOf(script(name = "01 剧情.txt"), script(name = "01 译文.txt"))
        val ranked = ScriptWizard.rank(track(name = "01 序章.mp3"), scripts, root)
        assertEquals(2, ranked.size)
        assertTrue(ranked.all { it.ambiguous })
    }

    @Test
    fun `同名多格式不标并列候选`() {
        val scripts = listOf(script(name = "01 序章.txt"), script(name = "01 序章.lrc"))
        val ranked = ScriptWizard.rank(track(name = "01 序章.mp3"), scripts, root)
        assertTrue(ranked.none { it.ambiguous })
    }
}
