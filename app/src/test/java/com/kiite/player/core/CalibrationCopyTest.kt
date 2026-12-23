package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** B2 跨集复制整体偏移：只带偏移、保留目标微调、覆盖前有预览数据、可整批撤销。 */
class CalibrationCopyTest {

    private fun target(key: String, title: String, cal: ScriptCalibration = ScriptCalibration()) =
        CalibrationCopyTarget(key = key, title = title, scriptName = title + ".lrc", current = cal)

    private fun cal(offset: Long = 0L, lines: Map<Int, LineShift> = emptyMap(), lineCount: Int = 0) =
        ScriptCalibration(offsetMs = offset, lineCount = lineCount, lines = lines)

    private val twoTweaks = mapOf(
        0 to LineShift(startDelta = 200L),
        2 to LineShift(startDelta = -100L, endDelta = 100L),
    )

    // ---------- 预览 ----------

    @Test
    fun `预览标出新增 覆盖 保留微调与未变`() {
        val targets = listOf(
            target("/s/02.lrc", "02 雨声"),
            target("/s/03.lrc", "03 终章", cal(offset = 1000L, lineCount = 5)),
            target("/s/04.lrc", "04 尾声", cal(lines = twoTweaks, lineCount = 5)),
            target("/s/05.lrc", "05 附赠", cal(offset = 2500L)),
        )
        val plan = CalibrationCopy.plan(2500L, targets)
        assertEquals(2500L, plan.sourceOffsetMs)
        assertEquals(4, plan.rows.size)
        assertTrue(plan.rows[0].offsetChanged)
        assertFalse(plan.rows[0].overwritesOffset)
        assertFalse(plan.rows[0].hadCalibration)
        assertTrue("已有非零偏移要标成覆盖", plan.rows[1].overwritesOffset)
        assertTrue(plan.rows[2].offsetChanged)
        assertFalse(plan.rows[2].overwritesOffset)
        assertEquals(2, plan.rows[2].keptLineTweakCount)
        assertFalse("已经是目标偏移不算改动", plan.rows[3].offsetChanged)
        assertEquals(3, plan.changedRows.size)
        assertEquals(1, plan.overwriteCount)
        assertEquals(2, plan.keptLineTweakTotal)
    }

    @Test
    fun `预览对重复键去重`() {
        val t = target("/s/02.lrc", "02")
        val plan = CalibrationCopy.plan(500L, listOf(t, t.copy(title = "重复")))
        assertEquals(1, plan.rows.size)
    }

    @Test
    fun `预览的偏移量按上限夹住`() {
        val plan = CalibrationCopy.plan(CalibrationMath.MAX_OFFSET_MS + 9_999L, listOf(target("/s/02.lrc", "02")))
        assertEquals(CalibrationMath.MAX_OFFSET_MS, plan.sourceOffsetMs)
        assertEquals(CalibrationMath.MAX_OFFSET_MS, plan.rows[0].nextOffsetMs)
    }

    // ---------- 应用 ----------

    @Test
    fun `未校准的目标只写入偏移`() {
        val res = CalibrationCopy.apply(1200L, listOf("/s/02.lrc"), emptyMap())
        assertEquals(listOf("/s/02.lrc"), res.appliedKeys)
        assertEquals(cal(offset = 1200L), res.next["/s/02.lrc"])
        assertNull(res.previous["/s/02.lrc"])
        assertFalse(res.next.containsKey("/s/02.lrc") && res.next["/s/02.lrc"]!!.lines.isNotEmpty())
    }

    @Test
    fun `源集的单句微调不会被复制到目标集`() {
        val source = cal(offset = 800L, lines = twoTweaks, lineCount = 3)
        // 目标集原本没有校准：只应拿到 offset，不应出现任何 lines
        val res = CalibrationCopy.apply(source.offsetMs, listOf("/s/02.lrc"), emptyMap())
        val got = res.next["/s/02.lrc"]!!
        assertEquals(800L, got.offsetMs)
        assertTrue("单句微调不得跨集套用", got.lines.isEmpty())
        assertEquals(0, got.lineCount)
    }

    @Test
    fun `目标集原有的单句微调在覆盖偏移时保持不变`() {
        val existingTarget = cal(offset = -500L, lines = twoTweaks, lineCount = 7)
        val res = CalibrationCopy.apply(1500L, listOf("/s/03.lrc"), mapOf("/s/03.lrc" to existingTarget))
        val got = res.next["/s/03.lrc"]!!
        assertEquals(1500L, got.offsetMs)
        assertEquals(twoTweaks, got.lines)
        assertEquals(7, got.lineCount)
        // 撤销后恢复完整原值（旧偏移 + 微调 + 行数）
        assertEquals(existingTarget, res.previous["/s/03.lrc"])
    }

    @Test
    fun `已经是目标偏移的集不进改动列表也不进撤销快照`() {
        val same = cal(offset = 600L, lines = twoTweaks, lineCount = 3)
        val res = CalibrationCopy.apply(600L, listOf("/s/03.lrc"), mapOf("/s/03.lrc" to same))
        assertTrue(res.appliedKeys.isEmpty())
        assertTrue(res.previous.isEmpty())
        assertEquals(same, res.next["/s/03.lrc"])
    }

    @Test
    fun `只选中的集会被改，其它集原样`() {
        val untouched = cal(offset = 300L, lineCount = 2)
        val res = CalibrationCopy.apply(900L, listOf("/s/02.lrc"), mapOf("/s/09.lrc" to untouched))
        assertEquals(900L, res.next["/s/02.lrc"]!!.offsetMs)
        assertEquals(untouched, res.next["/s/09.lrc"])
        assertEquals(setOf("/s/02.lrc"), res.previous.keys)
    }

    @Test
    fun `复制 0 偏移会清掉纯偏移校准但保留目标微调`() {
        val onlyOffset = cal(offset = 500L)
        val withLines = ScriptCalibration(lineCount = 4, lines = twoTweaks)
        val res = CalibrationCopy.apply(0L, listOf("/s/a.lrc", "/s/b.lrc"), mapOf("/s/a.lrc" to onlyOffset, "/s/b.lrc" to withLines))
        assertFalse("纯偏移目标恢复为空校准后应移除键", res.next.containsKey("/s/a.lrc"))
        assertTrue(res.next.containsKey("/s/b.lrc"))
        assertEquals(0L, res.next["/s/b.lrc"]!!.offsetMs)
        assertEquals(twoTweaks, res.next["/s/b.lrc"]!!.lines)
    }

    @Test
    fun `空选择没有改动`() {
        val existing = mapOf("/s/02.lrc" to cal(offset = 100L))
        val res = CalibrationCopy.apply(900L, emptyList(), existing)
        assertTrue(res.appliedKeys.isEmpty())
        assertEquals(existing, res.next)
    }

    // ---------- 撤销 ----------

    @Test
    fun `撤销恢复原有偏移与微调并移除新建的校准`() {
        val existing = mapOf(
            "/s/03.lrc" to cal(offset = -500L, lines = twoTweaks, lineCount = 7),
            "/s/09.lrc" to cal(offset = 300L),
        )
        val res = CalibrationCopy.apply(1500L, listOf("/s/02.lrc", "/s/03.lrc"), existing)
        assertEquals(1500L, res.next["/s/02.lrc"]!!.offsetMs)
        val undone = CalibrationCopy.undo(res.previous, res.next)
        assertFalse("原先没有校准的目标要被移除", undone.containsKey("/s/02.lrc"))
        assertEquals(existing["/s/03.lrc"], undone["/s/03.lrc"])
        assertEquals(existing["/s/09.lrc"], undone["/s/09.lrc"])
        assertEquals(existing, undone)
    }

    @Test
    fun `撤销只回滚记录过的键，不覆盖中途对其它键的修改`() {
        val res = CalibrationCopy.apply(1000L, listOf("/s/02.lrc"), emptyMap())
        val modified = res.next + ("/s/others.lrc" to cal(offset = 777L, lineCount = 2))
        val undone = CalibrationCopy.undo(res.previous, modified)
        assertFalse(undone.containsKey("/s/02.lrc"))
        assertEquals(cal(offset = 777L, lineCount = 2), undone["/s/others.lrc"])
    }

    @Test
    fun `没有可撤销记录时撤销是空操作`() {
        val cur = mapOf("/s/02.lrc" to cal(offset = 100L))
        assertEquals(cur, CalibrationCopy.undo(emptyMap(), cur))
    }
}
