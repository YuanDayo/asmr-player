package com.kiite.player.core

/** 台本匹配报告里一条待处理音频：候选与「本作品其余曲目套用同规则」的预计算结果。 */
data class ScriptReportEntry(
    val projectName: String,
    val track: TrackEntry,
    val candidates: List<ScriptCandidate>,
    val batch: Map<String, String>,
)

/** 整份报告的计划：entries 顺序与曲库作品/曲目顺序一致。 */
data class ScriptReportPlan(
    val entries: List<ScriptReportEntry>,
    val pendingCount: Int,
) {
    val isEmpty: Boolean get() = entries.isEmpty()
}

/**
 * 台本匹配报告的计算部分（计划书 B1 性能修复）：
 * 以前这些工作在组合里做，而且每张卡都重算一遍本作品的批量方案 —— 几百首未匹配时
 * 复杂度是 O(作品内待匹配数² × 台本总数)，打开报告会把主线程卡住十几秒。
 * 现在整份报告一次算完（可在后台线程调用）：每条待匹配音频只排一次候选，
 * 每条曲目的批量方案从同一份最优候选结果派生。
 */
object ScriptReportPlanner {

    fun plan(
        projects: List<ProjectEntry>,
        tracksOf: (String) -> List<TrackEntry>,
        ignored: Set<String>,
        orphans: List<ScriptRef>,
        rootPath: String,
    ): ScriptReportPlan {
        val allTracks = ArrayList<TrackEntry>()
        val pendingByProject = ArrayList<Pair<ProjectEntry, List<TrackEntry>>>()
        var pendingCount = 0
        for (project in projects) {
            val tracks = tracksOf(project.path)
            allTracks.addAll(tracks)
            val missing = tracks.filter { !it.hasScript && it.path !in ignored }
            if (missing.isNotEmpty()) {
                pendingByProject.add(project to missing)
                pendingCount += missing.size
            }
        }
        if (pendingByProject.isEmpty()) return ScriptReportPlan(emptyList(), 0)

        val allScripts = ScriptWizard.allScripts(allTracks, orphans)
        val entries = ArrayList<ScriptReportEntry>(pendingCount)
        for ((project, missing) in pendingByProject) {
            val ranked = ScriptWizard.rankAll(missing, allScripts, rootPath)
            // 每条待匹配音频的最优候选：达到套用门槛才进入「其余 N 首套用同规则」
            val best = HashMap<String, String>(missing.size)
            for (track in missing) {
                val top = ranked[track.path]?.firstOrNull() ?: continue
                if (top.score >= ScriptWizard.BATCH_MIN_SCORE) best[track.path] = top.script.path
            }
            for (track in missing) {
                val batch = if (best.size <= 1) {
                    emptyMap()
                } else {
                    best.filterKeys { it != track.path }
                }
                entries.add(
                    ScriptReportEntry(
                        projectName = project.name,
                        track = track,
                        candidates = ranked[track.path].orEmpty(),
                        batch = batch,
                    ),
                )
            }
        }
        return ScriptReportPlan(entries, pendingCount)
    }
}
