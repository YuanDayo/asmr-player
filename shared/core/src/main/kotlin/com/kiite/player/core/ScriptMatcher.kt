package com.kiite.player.core

import java.io.File

/**
 * 把台本文件自动关联到音频。
 *
 * 关系分三档（越近分越高）：
 *  - SAME_DIR      同一目录
 *  - ADJACENT      父子目录（台本/、script/ 等）
 *  - SAME_PROJECT  同一「总项目」下的不同子文件夹（音频/ 与 台本/ 并列时靠这一档）
 *
 * 匹配方式：主名完全相同 > 开头编号相同 > 名称包含 > 相似度；
 * 以上都不中时，若整个项目里只有若干「看起来是整目录共用」的台本，就摊给没有强匹配的曲目。
 *
 * 规则边界：
 *  - 硬边界是「同一个总项目」（曲库根目录下同一个第一级目录），跨作品一律不匹配；
 *  - 双方开头编号不同时，相似度/包含兜底失效，避免 01 串到 02；
 *  - 手动指定在 [ManualLinks] 层覆盖这里的结果，优先级最高；
 *  - 同分且主名不同的候选会被标成 [ScriptAttachment.ambiguous]，界面降级为低置信并提示核对，
 *    不再由排序悄悄替用户选一个。
 */
class ScriptMatcher(
    private val minAttachScore: Int = 300,
    private val strongMatchScore: Int = 600,
    private val maxAttachmentsPerTrack: Int = 4,
) {

    private enum class Relation { SAME_DIR, ADJACENT, SAME_PROJECT, UNRELATED }

    /** 命中的名字证据类型，用来生成可解释的匹配依据。 */
    private enum class Basis { EXACT, NUMBER, CONTAINS, SIMILAR, SHARED }

    private data class Scored(val score: Int, val basis: Basis, val relation: Relation)

    private val scriptDirNames = setOf(
        "台本", "台本集", "脚本", "文本", "字幕", "文档", "原文",
        "script", "scripts", "transcript", "transcripts", "subtitle", "subtitles", "subs", "text", "docs", "doc",
    )

    /** 这些名字更像说明文档，不作为「整项目共用台本」摊给所有曲目。 */
    private val docLikeNames = listOf(
        "readme", "license", "licence", "notice", "changelog",
        "说明", "説明", "概要", "注意", "注意事項", "免責", "収録", "トラックリスト", "曲目", "目录",
    )

    /** 三档关系对应的基准分：同目录 > 父子目录 > 同项目。 */
    private fun tier(rel: Relation): Int = when (rel) {
        Relation.SAME_DIR -> 0
        Relation.ADJACENT -> 1
        else -> 2
    }

    fun associate(
        tracks: List<DiscoveredTrack>,
        scripts: List<ScriptRef>,
        rootPath: String = "",
    ): Pair<List<TrackEntry>, List<ScriptRef>> {
        if (tracks.isEmpty()) return emptyList<TrackEntry>() to scripts

        val candidates = HashMap<String, MutableList<ScriptAttachment>>()
        val scriptStrongMatch = HashMap<String, Int>()

        for (track in tracks) {
            for (script in scripts) {
                val matched = evaluate(track, script, rootPath) ?: continue
                val score = matched.score
                if (score < minAttachScore) continue
                candidates.getOrPut(track.path) { ArrayList() }.add(
                    ScriptAttachment(
                        scriptPath = script.path,
                        scriptName = script.name,
                        format = script.format,
                        score = score,
                        reason = reasonFor(matched.basis, matched.relation),
                    )
                )
                if (score >= strongMatchScore) {
                    val prev = scriptStrongMatch[script.path] ?: 0
                    if (score > prev) scriptStrongMatch[script.path] = score
                }
            }
        }

        // 兜底：整项目共用的台本，摊给「自身没有强匹配」的曲目
        val scriptsPerDir = scripts.groupingBy { it.folderPath }.eachCount()
        for (track in tracks) {
            val own = candidates[track.path] ?: emptyList()
            if (own.any { it.score >= strongMatchScore }) continue

            val nearby = scripts.filter { s ->
                val rel = relation(track, s, rootPath)
                rel == Relation.SAME_DIR || rel == Relation.ADJACENT || rel == Relation.SAME_PROJECT
            }
            if (nearby.isEmpty()) continue

            val shared = nearby.filter { s ->
                (scriptStrongMatch[s.path] ?: 0) < strongMatchScore &&
                    !isDocLike(s.name) &&
                    (
                        // 与音频同目录的台本一律算本曲目的台本
                        relation(track, s, rootPath) == Relation.SAME_DIR ||
                            inScriptDir(s) ||
                            (scriptsPerDir[s.folderPath] ?: 0) == 1
                        )
            }
            if (shared.isEmpty()) continue

            val bucket = candidates.getOrPut(track.path) { ArrayList() }
            for (s in shared) {
                if (bucket.any { it.scriptPath == s.path }) continue
                bucket.add(
                    ScriptAttachment(
                        scriptPath = s.path,
                        scriptName = s.name,
                        format = s.format,
                        score = 420,
                        reason = "整项目共用台本",
                    )
                )
            }
        }

        val result = tracks.map { track ->
            val ranked = (candidates[track.path] ?: emptyList())
                .sortedWith(compareByDescending<ScriptAttachment> { it.score }.thenBy { it.scriptName.lowercase() })
                .take(maxAttachmentsPerTrack)
            val atts = markAmbiguous(ranked)
            TrackEntry(
                path = track.path,
                name = track.name,
                folderPath = track.folderPath,
                folderName = track.folderName,
                sizeBytes = track.sizeBytes,
                modifiedMs = track.modifiedMs,
                scripts = atts,
            )
        }

        val usedScripts = result.flatMap { it.scripts }.map { it.scriptPath }.toHashSet()
        val orphans = scripts.filter { it.path !in usedScripts }
        return result to orphans
    }

    /** 曲目卡片 / 匹配向导复用同一套打分：同目录、同编号、相似名称的优先级全部一致。 */
    fun scoreFor(track: TrackEntry, script: ScriptRef, rootPath: String): Int =
        evaluate(
            DiscoveredTrack(
                path = track.path,
                name = track.name,
                folderPath = track.folderPath,
                folderName = track.folderName,
                sizeBytes = track.sizeBytes,
                modifiedMs = track.modifiedMs,
            ),
            script,
            rootPath,
        )?.score ?: 0

    private fun isUnder(root: String, folder: String): Boolean {
        val sep = File.separator
        return folder == root || folder.startsWith(root + sep)
    }

    /** 同一「总项目」= 曲库根目录下同一个第一级子目录。 */
    private fun sameProject(rootPath: String, a: String, b: String): Boolean {
        val root = rootPath.trimEnd(File.separatorChar)
        if (root.isEmpty()) return false
        if (!isUnder(root, a) || !isUnder(root, b)) return false
        return ProjectGrouper.projectRootOf(root, a) == ProjectGrouper.projectRootOf(root, b)
    }

    private fun relation(track: DiscoveredTrack, script: ScriptRef, rootPath: String): Relation {
        val sep = File.separator
        val tf = track.folderPath
        val sf = script.folderPath
        if (tf == sf) return Relation.SAME_DIR
        if (sf.startsWith(tf + sep) && !sf.removePrefix(tf + sep).contains(sep)) return Relation.ADJACENT
        if (tf.startsWith(sf + sep) && !tf.removePrefix(sf + sep).contains(sep)) return Relation.ADJACENT
        if (sameProject(rootPath, tf, sf)) return Relation.SAME_PROJECT
        return Relation.UNRELATED
    }

    private fun inScriptDir(script: ScriptRef): Boolean {
        val parts = script.folderPath.split(File.separatorChar)
        return parts.any { it.lowercase() in scriptDirNames }
    }

    private fun isDocLike(name: String): Boolean {
        val n = name.lowercase()
        return docLikeNames.any { n.contains(it) }
    }

    private fun evaluate(track: DiscoveredTrack, script: ScriptRef, rootPath: String): Scored? {
        val rel = relation(track, script, rootPath)
        if (rel == Relation.UNRELATED) return null
        val t = tier(rel)

        val trackNorm = TextUtils.normalizeForMatch(track.name)
        val scriptNorm = TextUtils.normalizeForMatch(script.name)

        var score = 0
        var basis: Basis? = null

        if (trackNorm.isNotEmpty() && trackNorm == scriptNorm) {
            score = intArrayOf(1000, 940, 880)[t]
            basis = Basis.EXACT
        }

        val trackNumber = TextUtils.leadingNumber(track.name)
        val scriptNumber = TextUtils.leadingNumber(script.baseName)
        // 双方都有编号且不同（01 对 02）→ 不同曲目，相似度兜底必须失效
        val numbersConflict = trackNumber != null && scriptNumber != null && trackNumber != scriptNumber

        if (basis == null && !numbersConflict && trackNumber != null && trackNumber == scriptNumber) {
            score = intArrayOf(880, 840, 790)[t]
            basis = Basis.NUMBER
        }

        if (basis == null && !numbersConflict) {
            if (trackNorm.isNotEmpty() && scriptNorm.isNotEmpty()) {
                val shorter = if (trackNorm.length <= scriptNorm.length) trackNorm else scriptNorm
                val longer = if (shorter == trackNorm) scriptNorm else trackNorm
                if (shorter.length >= 4 && longer.contains(shorter)) {
                    score = intArrayOf(820, 780, 730)[t]
                    basis = Basis.CONTAINS
                } else {
                    val sim = TextUtils.similarity(trackNorm, scriptNorm)
                    if (sim >= 0.70) {
                        score = intArrayOf(500, 450, 400)[t] + (sim * 100).toInt()
                        basis = Basis.SIMILAR
                    }
                }
            }
        }

        if (basis == null) return null

        if (script.format.isTimed) score += 40
        if (inScriptDir(script)) score += 30
        if (isMainScriptName(script.name)) score += 25
        return Scored(score, basis, rel)
    }

    /**
     * 并列候选检测：找分数与第一名相差不超过 [AMBIGUOUS_MARGIN]、且**主名（去扩展名）不同**的候选。
     * 同名不同格式（如 01.lrc 与 01.txt）是同一份台本的两种形态，按时间轴优先取即可，不算歧义。
     * 命中时把第一名与所有贴近的不同主名候选都标成 ambiguous，避免界面把第一名当唯一答案。
     */
    private fun markAmbiguous(ranked: List<ScriptAttachment>): List<ScriptAttachment> {
        if (ranked.size < 2) return ranked
        val top = ranked.first()
        val topBase = nameKey(top.scriptName)
        val rival = ranked.drop(1).firstOrNull { nameKey(it.scriptName) != topBase } ?: return ranked
        if (rival.score < top.score - AMBIGUOUS_MARGIN) return ranked
        return ranked.map { a ->
            if (a === top || (nameKey(a.scriptName) != topBase && a.score >= top.score - AMBIGUOUS_MARGIN)) {
                a.copy(ambiguous = true)
            } else {
                a
            }
        }
    }

    private fun isMainScriptName(name: String): Boolean {
        val n = name.lowercase()
        return n.contains("台本") || n.contains("script") || n.contains("原文") || n.contains("全篇") || n.contains("全文")
    }

    /** 匹配依据 = 名字证据 + 目录关系，例如「同编号 · 同目录」「同名文件 · 同项目」。 */
    private fun reasonFor(basis: Basis, relation: Relation): String {
        val b = when (basis) {
            Basis.EXACT -> "同名文件"
            Basis.NUMBER -> "同编号"
            Basis.CONTAINS -> "名称包含"
            Basis.SIMILAR -> "名称相似"
            Basis.SHARED -> "整项目共用台本"
        }
        val r = when (relation) {
            Relation.SAME_DIR -> "同目录"
            Relation.ADJACENT -> "父子目录"
            Relation.SAME_PROJECT -> "同项目"
            Relation.UNRELATED -> ""
        }
        return if (r.isEmpty()) b else b + " · " + r
    }

    companion object {
        /** 与第一名分数差在这个范围内、主名不同的候选视为「同样可信」，必须提示核对。 */
        const val AMBIGUOUS_MARGIN = 30

        /** 归一化后的「主名」：去扩展名再走统一匹配归一化，用来判断两个候选是不是同一份台本的不同格式。 */
        internal fun nameKey(fileName: String): String =
            TextUtils.normalizeForMatch(fileName.substringBeforeLast('.', fileName))
    }
}
