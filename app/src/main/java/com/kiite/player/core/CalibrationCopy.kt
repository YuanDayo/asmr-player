package com.kiite.player.core

/** 跨集复制整体偏移时的一集目标（同一作品内、已有时间轴台本的其它集）。 */
data class CalibrationCopyTarget(
    /** 校准键：台本路径（内嵌歌词则是音频路径）。 */
    val key: String,
    /** 曲目显示名（第几集）。 */
    val title: String,
    /** 台本文件名（同一集多份台本时区分）。 */
    val scriptName: String,
    val current: ScriptCalibration = ScriptCalibration(),
)

/** 预览行：把「应用后会发生什么」摊开给用户确认。 */
data class CalibrationCopyRow(
    val key: String,
    val title: String,
    val scriptName: String,
    val currentOffsetMs: Long,
    val nextOffsetMs: Long,
    /** 目标集原有的单句微调句数：跨集只复制整体偏移，这些微调原样保留。 */
    val keptLineTweakCount: Int,
    /** 目标集当前是否已有校准（含偏移或单句微调）。 */
    val hadCalibration: Boolean,
) {
    val offsetChanged: Boolean get() = currentOffsetMs != nextOffsetMs

    /** 目标已有非零偏移，应用后会覆盖它（可撤销）。 */
    val overwritesOffset: Boolean get() = currentOffsetMs != 0L && offsetChanged
}

data class CalibrationCopyPlan(
    val sourceOffsetMs: Long,
    val rows: List<CalibrationCopyRow>,
) {
    val changedRows: List<CalibrationCopyRow> get() = rows.filter { it.offsetChanged }
    val overwriteCount: Int get() = rows.count { it.overwritesOffset }
    val keptLineTweakTotal: Int get() = changedRows.sumOf { it.keptLineTweakCount }
}

data class CalibrationCopyResult(
    val next: Map<String, ScriptCalibration>,
    /** 实际改动过的键 → 改动前值（原先不存在为 null），撤销时按它恢复。 */
    val previous: Map<String, ScriptCalibration?>,
    val appliedKeys: List<String>,
)

/**
 * 跨集复用「整体偏移」的纯逻辑（计划 B2）。
 *
 * 规则：
 *  - 只复制 `offsetMs`；**绝不复制单句微调**（`lines` / `lineCount` 原样保留），
 *    目标自己的微调不受影响，源集的句级调整也不会被未经确认地套到别集；
 *  - 目标已有的非零偏移会被覆盖，但预览里明确标出「将覆盖原偏移」，
 *    整批可撤销、原值保存在 previous；
 *  - 已经是目标偏移的目标不算改动，不会写进 previous。
 */
object CalibrationCopy {

    fun clamp(offsetMs: Long): Long =
        offsetMs.coerceIn(-CalibrationMath.MAX_OFFSET_MS, CalibrationMath.MAX_OFFSET_MS)

    fun plan(sourceOffsetMs: Long, targets: List<CalibrationCopyTarget>): CalibrationCopyPlan {
        val target = clamp(sourceOffsetMs)
        val rows = targets.distinctBy { it.key }.map { t ->
            CalibrationCopyRow(
                key = t.key,
                title = t.title,
                scriptName = t.scriptName,
                currentOffsetMs = t.current.offsetMs,
                nextOffsetMs = target,
                keptLineTweakCount = t.current.adjustedLineCount,
                hadCalibration = !t.current.isEmpty,
            )
        }
        return CalibrationCopyPlan(target, rows)
    }

    /** 按 [selectedKeys] 应用偏移。不在 existing 里的键按空校准处理；只写 offsetMs。 */
    fun apply(
        sourceOffsetMs: Long,
        selectedKeys: Collection<String>,
        existing: Map<String, ScriptCalibration>,
    ): CalibrationCopyResult {
        val target = clamp(sourceOffsetMs)
        val next = existing.toMutableMap()
        val previous = LinkedHashMap<String, ScriptCalibration?>()
        val applied = ArrayList<String>()
        for (key in selectedKeys.distinct()) {
            val cur = existing[key] ?: ScriptCalibration()
            if (cur.offsetMs == target) continue
            previous[key] = existing[key]
            // 只动 offsetMs：目标自己的 lines / lineCount 保持不变，源的句级微调不会跨集
            val updated = cur.copy(offsetMs = target)
            if (updated.isEmpty) next.remove(key) else next[key] = updated
            applied.add(key)
        }
        return CalibrationCopyResult(next, previous, applied)
    }

    /** 撤销：只回滚 previous 里记录的键；期间对其它键的修改保持不动。 */
    fun undo(
        previous: Map<String, ScriptCalibration?>,
        current: Map<String, ScriptCalibration>,
    ): Map<String, ScriptCalibration> {
        if (previous.isEmpty()) return current
        val out = current.toMutableMap()
        for ((key, old) in previous) {
            if (old == null) out.remove(key) else out[key] = old
        }
        return out
    }
}
