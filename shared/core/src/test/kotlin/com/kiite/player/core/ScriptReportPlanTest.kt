package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 台本匹配报告计划：一次计算、每条音频只排一次候选、批量方案与原逐卡算法一致。 */
class ScriptReportPlanTest {

    private val sep = File.separator
    private fun path(vararg parts: String): String = parts.joinToString(sep)

    private fun project(path: String, name: String) = ProjectEntry(
        path = path,
        name = name,
        trackCount = 0,
        scriptCount = 0,
    )

    private fun track(path: String, folder: String, name: String, scripts: List<ScriptAttachment> = emptyList()) =
        TrackEntry(
            path = path,
            name = name,
            folderPath = folder,
            folderName = File(folder).name,
            sizeBytes = 100,
            modifiedMs = 0,
            scripts = scripts,
        )

    private fun orphan(fullPath: String, folder: String, name: String) =
        ScriptRef(fullPath, name, folder, ScriptFormat.LRC, 10L, 1L)

    @Test
    fun `无待匹配曲目时返回空计划`() {
        val root = path("lib")
        val p = project(path(root, "RJ001"), "RJ001")
        val plan = ScriptReportPlanner.plan(
            projects = listOf(p),
            tracksOf = { emptyList() },
            ignored = emptySet(),
            orphans = emptyList(),
            rootPath = root,
        )
        assertTrue(plan.isEmpty)
        assertEquals(0, plan.pendingCount)
    }

    @Test
    fun `忽略清单里的曲目不再出现在报告里`() {
        val folder = path("lib", "RJ001", "audio")
        val t1 = track(path(folder, "01.mp3"), folder, "01.mp3")
        val t2 = track(path(folder, "02.mp3"), folder, "02.mp3")
        val plan = ScriptReportPlanner.plan(
            projects = listOf(project(path("lib", "RJ001"), "RJ001")),
            tracksOf = { listOf(t1, t2) },
            ignored = setOf(t1.path),
            orphans = emptyList(),
            rootPath = path("lib"),
        )
        assertEquals(1, plan.pendingCount)
        assertEquals(listOf(t2.path), plan.entries.map { it.track.path })
    }

    @Test
    fun `候选与批量方案一次算出且不包含当前曲目自己`() {
        val root = path("lib")
        val work = path("lib", "RJ001")
        val folder = path(work, "audio")
        val scriptDir = path(work, "script")
        val s1 = path(scriptDir, "01.lrc")
        val s2 = path(scriptDir, "02.lrc")
        val orphans = listOf(
            orphan(s1, scriptDir, "01.lrc"),
            orphan(s2, scriptDir, "02.lrc"),
        )
        val t1 = track(path(folder, "01.mp3"), folder, "01.mp3")
        val t2 = track(path(folder, "02.mp3"), folder, "02.mp3")
        val t3 = track(path(folder, "03.mp3"), folder, "03.mp3")
        val plan = ScriptReportPlanner.plan(
            projects = listOf(project(work, "RJ001")),
            tracksOf = { listOf(t1, t2, t3) },
            ignored = emptySet(),
            orphans = orphans,
            rootPath = root,
        )
        assertEquals(3, plan.pendingCount)
        val byTrack = plan.entries.associateBy { it.track.path }
        // 01 的首选是 01.lrc；本作品其余有把握的 02 可套用同规则，03 没有候选不硬塞
        assertEquals(s1, byTrack.getValue(t1.path).candidates.first().script.path)
        assertEquals(mapOf(t2.path to s2), byTrack.getValue(t1.path).batch)
        assertEquals(mapOf(t1.path to s1), byTrack.getValue(t2.path).batch)
        assertTrue(byTrack.getValue(t3.path).candidates.isEmpty())
        // 03 自己没有候选，但作品里 01/02 有把握，所以「其余 2 首套用」仍可用
        assertEquals(mapOf(t1.path to s1, t2.path to s2), byTrack.getValue(t3.path).batch)
    }

    @Test
    fun `已有台本的曲目与孤儿台本共同参与候选但不进入待处理`() {
        val root = path("lib")
        val work = path("lib", "RJ002")
        val folder = path(work, "audio")
        val scriptDir = path(work, "script")
        val attached = path(folder, "01.lrc")
        val orphanPath = path(scriptDir, "01.lrc")
        val t1 = track(path(folder, "01.mp3"), folder, "01.mp3")
        val t2 = track(
            path(folder, "02.mp3"),
            folder,
            "02.mp3",
            scripts = listOf(
                ScriptAttachment(
                    scriptPath = attached,
                    scriptName = "01.lrc",
                    format = ScriptFormat.LRC,
                    score = 400,
                    reason = "整项目共用台本",
                ),
            ),
        )
        val t3 = track(path(folder, "03.mp3"), folder, "03.mp3")
        val plan = ScriptReportPlanner.plan(
            projects = listOf(project(work, "RJ002")),
            tracksOf = { listOf(t1, t2, t3) },
            ignored = emptySet(),
            orphans = listOf(orphan(orphanPath, scriptDir, "01.lrc")),
            rootPath = root,
        )
        assertEquals(listOf(t1.path, t3.path), plan.entries.map { it.track.path })
        // 已挂在别的曲目上的台本与孤儿台本都在候选池里；已有台本的 t2 本身不进待处理
        assertTrue(plan.entries.first().candidates.any { it.script.path == attached })
        assertTrue(plan.entries.first().candidates.any { it.script.path == orphanPath })
    }
}
