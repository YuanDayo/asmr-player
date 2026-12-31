package com.kiite.player.ui

import com.kiite.player.core.TrackEntry
import com.kiite.player.domain.ai.ScriptCoverage

/**
 * 作品页 AI 多选处理的纯逻辑：哪些音轨可勾选、怎么切换、确认按钮怎么文案。
 *
 * 放在 Compose 外面便于单测；作品页的台本卡片与「AI 处理」弹层共用这一套规则。
 */
internal object WorkScriptBatch {

    /** 正在排队、运行或读取中的音轨不参与新的批量勾选。 */
    fun isBusy(trackKey: String, activeKeys: Set<String>, runningKey: String?): Boolean =
        trackKey in activeKeys || trackKey == runningKey

    /** 已有台本且未完成（可继续翻译）或尚无台本（可识别），且没有报错、不在忙：才可勾选。 */
    fun selectable(state: ScriptCoverage?, busy: Boolean): Boolean =
        state != null && state.error == null && !state.complete && !busy

    /** 点击一行：可勾选时反转选中态，不可勾选时保持原样。 */
    fun toggle(picked: Set<String>, trackKey: String, selectable: Boolean): Set<String> =
        if (!selectable) picked else if (trackKey in picked) picked - trackKey else picked + trackKey

    /** 当前可勾选的音轨路径（用于「全选」与统计）。 */
    fun selectablePaths(
        tracks: List<TrackEntry>,
        states: Map<String, ScriptCoverage>,
        busyKeys: Set<String>,
    ): List<String> = tracks.map { it.path }.filter { selectable(states[it], it in busyKeys) }

    /** 已勾选且仍可处理的音轨（确认时再过滤一次，避免状态变化后把已完成 / 报错的重新排队）。 */
    fun effectiveSelection(
        tracks: List<TrackEntry>,
        states: Map<String, ScriptCoverage>,
        busyKeys: Set<String>,
        picked: Set<String>,
    ): List<Pair<TrackEntry, ScriptCoverage>> = tracks.mapNotNull { track ->
        val state = states[track.path] ?: return@mapNotNull null
        if (track.path in picked && selectable(state, track.path in busyKeys)) track to state else null
    }

    /** 确认按钮文案：纯翻译 / 纯识别 / 混合处理。 */
    fun actionLabel(selected: List<ScriptCoverage>): String {
        val n = selected.size
        return when {
            n == 0 -> "选择要处理的音轨"
            selected.all { it.available } -> "翻译所选（$n）"
            selected.none { it.available } -> "识别所选（$n）"
            else -> "处理所选（$n）"
        }
    }

    /** 弹层里单个动作类型：翻译 / 识别 / 混合处理。 */
    fun actionName(selected: List<ScriptCoverage>): String = when {
        selected.isNotEmpty() && selected.all { it.available } -> "翻译"
        selected.isNotEmpty() && selected.none { it.available } -> "识别"
        else -> "处理"
    }
}
