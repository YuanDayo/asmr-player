package com.kiite.player.core

/** 匹配向导里的一个候选项：[score] 与自动匹配同一套评分。 */
data class ScriptCandidate(
    val script: ScriptRef,
    val score: Int,
    /** 有另一个主名不同的候选与它分数接近：界面要提示「有相近候选」，不能当唯一答案。 */
    val ambiguous: Boolean = false,
) {
    /** 人类可读的置信度：高 / 中 / 低。 */
    val confidenceLabel: String get() = ScriptWizard.confidenceLabel(score)
}

/**
 * 台本匹配向导的纯逻辑：候选项排序、首句预览、批量套用规则。
 *
 * 复用 [ScriptMatcher.scoreFor] 的评分，避免「自动匹配觉得同目录优先、向导却把相似名称排第一」
 * 这种两套口径。所有函数只做列表计算，不碰文件，单测直接覆盖。
 */
object ScriptWizard {

    const val MAX_CANDIDATES = 4

    /** 低于这个分数不参与「套用同规则」的自动分配（只有 低置信 的相似名称才到 400 档）。 */
    const val BATCH_MIN_SCORE = 400

    /**
     * 给一条未匹配音频挑候选项：同目录 / 同编号 / 相似名称按分数从高到低排；
     * 同分时同目录更近、带时间轴的格式、名称短的优先。
     */
    fun rank(
        track: TrackEntry,
        scripts: List<ScriptRef>,
        rootPath: String,
        max: Int = MAX_CANDIDATES,
    ): List<ScriptCandidate> = rankWith(ScriptMatcher(), track, scripts, rootPath, max)

    /**
     * 一次给多条未匹配音频排候选：共用同一个 [ScriptMatcher]，报告页一次算几百首时
     * 不必每条都新建打分器。返回值按曲目路径索引，顺序与 [tracks] 一致。
     */
    fun rankAll(
        tracks: List<TrackEntry>,
        scripts: List<ScriptRef>,
        rootPath: String,
        max: Int = MAX_CANDIDATES,
    ): Map<String, List<ScriptCandidate>> {
        if (tracks.isEmpty()) return emptyMap()
        val matcher = ScriptMatcher()
        val out = LinkedHashMap<String, List<ScriptCandidate>>(tracks.size)
        for (track in tracks) {
            out[track.path] = rankWith(matcher, track, scripts, rootPath, max)
        }
        return out
    }

    private fun rankWith(
        matcher: ScriptMatcher,
        track: TrackEntry,
        scripts: List<ScriptRef>,
        rootPath: String,
        max: Int,
    ): List<ScriptCandidate> {
        val already = track.scripts.map { it.scriptPath }.toSet()
        val ordered = scripts.asSequence()
            .filter { it.path !in already }
            .map { ScriptCandidate(it, matcher.scoreFor(track, it, rootPath)) }
            .filter { it.score > 0 }
            .sortedWith(
                compareByDescending<ScriptCandidate> { it.score }
                    .thenByDescending { it.script.folderPath == track.folderPath }
                    .thenByDescending { it.script.format.isTimed }
                    .thenBy { it.script.name.lowercase() },
            )
            .take(max)
            .toList()
        return markAmbiguous(ordered)
    }

    /** 与 ScriptMatcher 同一口径：主名不同且分差不超过 AMBIGUOUS_MARGIN 才算并列候选。 */
    private fun markAmbiguous(ranked: List<ScriptCandidate>): List<ScriptCandidate> {
        if (ranked.size < 2) return ranked
        val top = ranked.first()
        val topBase = ScriptMatcher.nameKey(top.script.name)
        val rival = ranked.drop(1).firstOrNull { ScriptMatcher.nameKey(it.script.name) != topBase } ?: return ranked
        if (rival.score < top.score - ScriptMatcher.AMBIGUOUS_MARGIN) return ranked
        return ranked.map { c ->
            if (c === top || (ScriptMatcher.nameKey(c.script.name) != topBase && c.score >= top.score - ScriptMatcher.AMBIGUOUS_MARGIN)) {
                c.copy(ambiguous = true)
            } else {
                c
            }
        }
    }

    fun confidenceLabel(score: Int): String = when {
        score >= 880 -> "高"
        score >= 700 -> "中"
        else -> "低"
    }

    /** 候选台本的第一句（带时间轴取第一句台词，否则取第一行非空正文），压成单行短预览。 */
    fun firstLine(parsed: ParsedScript, maxChars: Int = 48): String {
        val raw = if (parsed.timedLines.isNotEmpty()) {
            parsed.timedLines.first().text
        } else {
            parsed.plainText.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        }
        val one = raw.replace(Regex("\\s+"), " ").trim()
        return if (one.length <= maxChars) one else one.take((maxChars - 1).coerceAtLeast(1)) + "…"
    }

    /**
     * 「本作品剩余音频套用同规则」：对每条还没台本的音频独立取最高分候选，
     * 低于 [BATCH_MIN_SCORE] 的不硬塞（宁可留空让用户手动选，也不制造错配）。
     */
    fun batchPlan(
        tracks: List<TrackEntry>,
        scripts: List<ScriptRef>,
        rootPath: String,
        alreadyChosen: Map<String, String> = emptyMap(),
        minScore: Int = BATCH_MIN_SCORE,
    ): Map<String, String> {
        val chosen = HashMap<String, String>()
        for (track in tracks) {
            if (track.hasScript || track.path in alreadyChosen) continue
            val best = rank(track, scripts, rootPath, 1).firstOrNull() ?: continue
            if (best.score >= minScore) chosen[track.path] = best.script.path
        }
        return chosen
    }

    /** 把全部台本引用收成去重列表：报告里既包含孤儿台本，也包含已挂在别的曲目上的台本。 */
    fun allScripts(tracks: List<TrackEntry>, orphans: List<ScriptRef>): List<ScriptRef> {
        val seen = LinkedHashMap<String, ScriptRef>()
        orphans.forEach { seen[it.path] = it }
        tracks.forEach { t ->
            t.scripts.forEach { att ->
                if (att.scriptPath !in seen) {
                    val file = java.io.File(att.scriptPath)
                    seen[att.scriptPath] = ScriptRef(
                        path = att.scriptPath,
                        name = att.scriptName,
                        folderPath = file.parent ?: "",
                        format = att.format,
                        sizeBytes = file.length().coerceAtLeast(0L),
                        modifiedMs = file.lastModified(),
                    )
                }
            }
        }
        return seen.values.toList()
    }
}
