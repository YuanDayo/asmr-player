package com.kiite.player.core

import java.io.File

/** 重新定位的方式，给提示 / 日志用。 */
enum class RelocationHow(val label: String) {
    REL_PATH("相对路径"),
    SAME_WORK("同作品内容指纹"),
    WHOLE_WORK("整目录迁移"),
}

enum class RelationKind { MANUAL_TRACK, MANUAL_SCRIPT, CALIBRATION }

data class RelocatedRelation(
    val kind: RelationKind,
    val oldPath: String,
    val newPath: String,
    val how: RelocationHow,
)

data class RelationReconcileResult(
    val manualLinks: Map<String, String>,
    val calibrations: Map<String, ScriptCalibration>,
    val anchors: RelationAnchors,
    val relocated: List<RelocatedRelation>,
    /** 未能自动处理的说明（冲突 / 多个同指纹候选 / 缺锚点），只用于日志与提示，不改动原数据。 */
    val skipped: List<String>,
) {
    val manualLinksChanged: Boolean
        get() = relocated.any { it.kind == RelationKind.MANUAL_TRACK || it.kind == RelationKind.MANUAL_SCRIPT }

    val calibrationsChanged: Boolean
        get() = relocated.any { it.kind == RelationKind.CALIBRATION }

    val movedCount: Int get() = relocated.size
}

/**
 * 台本匹配关系的路径重定位（B3）。
 *
 * 输入当前扫描到的音频 / 台本、现有的手动指定（track→script）与校准表（键=台本或内嵌音频路径），
 * 以及锚点表（见 [RelationAnchors]）。输出重定位后的新映射、新锚点表与变更明细。
 *
 * 安全边界（不能把台本错误关联到其他作品）：
 * 1. 先用「新的曲库根目录 + 旧相对路径」精确找回（换根目录 / 整库搬迁）；
 * 2. 否则只在**同一个总项目**里按内容指纹找唯一候选（文件重命名 / 同作品内移动）；
 * 3. 旧项目目录整个消失时，才允许按「作品内相对子路径 + 内容指纹」全库唯一匹配（整目录迁移）；
 * 4. 多个同指纹候选、目标键已被占用 / 两条关系撞到同一目标 → 跳过并记入 skipped，不静默覆盖；
 * 5. 没有锚点或指纹不匹配 → 宁可不改（保留旧路径），交给用户手动「更换台本」。
 */
object RelationRelocator {

    private data class Cand(val key: String, val files: List<String>, val work: String)
    private data class Relocation(val newPath: String, val how: RelocationHow)

    fun reconcile(
        rootPath: String,
        tracks: List<TrackEntry>,
        scripts: List<ScriptRef>,
        manualLinks: Map<String, String>,
        calibrations: Map<String, ScriptCalibration>,
        anchors: RelationAnchors,
    ): RelationReconcileResult {
        val cleanRoot = rootPath.trimEnd(File.separatorChar)
        val trackCands = tracks.map {
            Cand(
                key = it.path,
                files = listOf(it.path) + it.altPaths,
                work = ProjectGrouper.projectRootOf(cleanRoot, it.folderPath),
            )
        }
        val scriptCands = scripts.distinctBy { it.path }.map {
            Cand(
                key = it.path,
                files = listOf(it.path),
                work = ProjectGrouper.projectRootOf(cleanRoot, it.folderPath),
            )
        }
        val trackKeys = trackCands.mapTo(HashSet()) { it.key }
        val scriptKeys = scriptCands.mapTo(HashSet()) { it.key }
        // 「原作品是否还在当前曲库里」要同时看音频与台本：只要还有任一类文件，
        // 就不能把缺失的台本当成整目录迁移去别的作品里找同内容文件
        val currentWorks = HashSet<String>()
        trackCands.forEach { currentWorks.add(it.work) }
        scriptCands.forEach { currentWorks.add(it.work) }

        val trackAnchors = anchors.tracks.toMutableMap()
        val scriptAnchors = anchors.scripts.toMutableMap()

        // ---- 0) 给仍存在的现有关系补/刷锚点（老数据首次迁移、换根目录或文件被改写后刷新）----
        fun refreshAnchor(path: String, isTrack: Boolean) {
            val map = if (isTrack) trackAnchors else scriptAnchors
            val old = map[path]
            val f = File(path)
            if (!f.isFile) return
            if (old == null || old.rootPath != rootPath || old.sizeBytes != f.length() ||
                old.modifiedMs != f.lastModified() || old.fingerprint.isEmpty()
            ) {
                FileAnchors.capture(path, rootPath)?.let { map[path] = it }
            }
        }
        for ((track, script) in manualLinks) {
            if (track in trackKeys || trackAnchors.containsKey(track) || File(track).isFile) refreshAnchor(track, true)
            refreshAnchor(script, false)
        }
        for (key in calibrations.keys) {
            val isTrack = key in trackKeys || trackAnchors.containsKey(key)
            refreshAnchor(key, isTrack)
        }

        val trackCache = HashMap<String, Pair<Relocation?, String?>>()
        val scriptCache = HashMap<String, Pair<Relocation?, String?>>()

        fun resolveTrack(oldPath: String): Pair<Relocation?, String?> {
            if (oldPath in trackKeys) return null to null
            // 旧主路径可能变成了另一条曲目的备选格式（同名 mp3/wav 合并时主格式切换）
            val alias = trackCands.firstOrNull { oldPath in it.files }
            if (alias != null) return Relocation(alias.key, RelocationHow.SAME_WORK) to null
            // 文件还在原位、只是不在当前扫描集（被隐藏的作品 / 导入的内部文件）：不需要动
            if (File(oldPath).isFile) return null to null
            return trackCache.getOrPut(oldPath) {
                val anchor = trackAnchors[oldPath]
                if (anchor == null) {
                    null to ("音频 " + File(oldPath).name + " 没有身份锚点，无法自动重新定位")
                } else {
                    locate(oldPath, anchor, true, rootPath, trackCands) { it in currentWorks }
                }
            }
        }

        fun resolveScript(oldPath: String): Pair<Relocation?, String?> {
            if (oldPath in scriptKeys) return null to null
            if (File(oldPath).isFile) return null to null
            return scriptCache.getOrPut(oldPath) {
                val anchor = scriptAnchors[oldPath]
                if (anchor == null) {
                    null to ("台本 " + File(oldPath).name + " 没有身份锚点，无法自动重新定位")
                } else {
                    locate(oldPath, anchor, false, rootPath, scriptCands) { it in currentWorks }
                }
            }
        }

        val relocated = ArrayList<RelocatedRelation>()
        val skipped = LinkedHashSet<String>()

        // ---- 1) 手动指定：音频键与台本值分别尝试重定位；目标键冲突时整条保留原样 ----
        val trackDest = HashMap<String, Relocation?>()
        for (oldTrack in manualLinks.keys) {
            val (rel, msg) = resolveTrack(oldTrack)
            trackDest[oldTrack] = rel
            if (rel == null && msg != null) skipped.add(msg)
        }
        val stayingTrackKeys = manualLinks.keys.filter { trackDest[it] == null }.toSet()
        val newLinks = LinkedHashMap<String, String>()
        val acceptedTrackRelocs = LinkedHashMap<String, Relocation>()
        val acceptedScriptRelocs = LinkedHashMap<String, Relocation>()
        for ((oldTrack, oldScript) in manualLinks) {
            val rt = trackDest[oldTrack]
            val (rs, scriptMsg) = resolveScript(oldScript)
            if (rs == null && scriptMsg != null) skipped.add(scriptMsg)
            if (rt != null && (rt.newPath in stayingTrackKeys || newLinks.containsKey(rt.newPath))) {
                skipped.add("手动指定的音频 " + File(oldTrack).name + " 重新定位目标已被占用，已保留原记录")
                newLinks[oldTrack] = oldScript
                continue
            }
            val finalTrack = rt?.newPath ?: oldTrack
            val finalScript = rs?.newPath ?: oldScript
            newLinks[finalTrack] = finalScript
            if (rt != null && finalTrack != oldTrack) {
                relocated.add(RelocatedRelation(RelationKind.MANUAL_TRACK, oldTrack, finalTrack, rt.how))
                acceptedTrackRelocs[oldTrack] = rt
            }
            if (rs != null && finalScript != oldScript) {
                val already = acceptedScriptRelocs[oldScript]?.newPath == finalScript
                if (!already) {
                    acceptedScriptRelocs[oldScript] = rs
                    relocated.add(RelocatedRelation(RelationKind.MANUAL_SCRIPT, oldScript, finalScript, rs.how))
                }
            }
        }

        // ---- 2) 校准：键=台本路径或内嵌歌词的音频路径 ----
        val calIsTrack = HashMap<String, Boolean>()
        val calDest = HashMap<String, Relocation?>()
        for (key in calibrations.keys) {
            val isTrack = key in trackKeys || trackAnchors.containsKey(key)
            calIsTrack[key] = isTrack
            val (rel, msg) = if (isTrack) resolveTrack(key) else resolveScript(key)
            calDest[key] = rel
            if (rel == null && msg != null) skipped.add(msg)
        }
        val stayingCalKeys = calibrations.keys.filter { calDest[it] == null }.toSet()
        val newCals = LinkedHashMap<String, ScriptCalibration>()
        val acceptedCalRelocs = LinkedHashMap<String, Relocation>()
        for ((oldKey, cal) in calibrations) {
            val rel = calDest[oldKey]
            if (rel != null && (rel.newPath in stayingCalKeys || newCals.containsKey(rel.newPath))) {
                skipped.add("校准 " + File(oldKey).name + " 的重新定位目标已被占用，已保留原记录")
                newCals[oldKey] = cal
            } else if (rel != null) {
                newCals[rel.newPath] = cal
                acceptedCalRelocs[oldKey] = rel
                relocated.add(RelocatedRelation(RelationKind.CALIBRATION, oldKey, rel.newPath, rel.how))
            } else {
                newCals[oldKey] = cal
            }
        }

        // ---- 3) 移动锚点并清理不再被引用的旧锚点 ----
        fun moveAnchor(map: MutableMap<String, FileAnchor>, old: String, new: String) {
            val oldAnchor = map.remove(old)
            val fresh = FileAnchors.capture(new, rootPath)
            when {
                fresh != null -> map[new] = fresh
                oldAnchor != null -> map[new] = oldAnchor
            }
        }
        for ((old, rel) in acceptedTrackRelocs) {
            moveAnchor(trackAnchors, old, rel.newPath)
            // 手动指定的台本值若被别的条目先搬过，这里可能重复一次；moveAnchor 幂等（按新路径重抓）
        }
        for ((old, rel) in acceptedScriptRelocs) {
            moveAnchor(scriptAnchors, old, rel.newPath)
        }
        for ((old, rel) in acceptedCalRelocs) {
            if (calIsTrack[old] == true) {
                if (trackAnchors.containsKey(old)) moveAnchor(trackAnchors, old, rel.newPath)
            } else {
                if (scriptAnchors.containsKey(old)) moveAnchor(scriptAnchors, old, rel.newPath)
            }
        }

        val referencedTracks = HashSet<String>()
        referencedTracks.addAll(newLinks.keys)
        val referencedScripts = HashSet<String>()
        referencedScripts.addAll(newLinks.values)
        for (key in newCals.keys) {
            if (key in trackKeys || (key in trackAnchors && key !in scriptAnchors)) {
                referencedTracks.add(key)
            } else {
                referencedScripts.add(key)
            }
        }
        trackAnchors.keys.retainAll(referencedTracks)
        scriptAnchors.keys.retainAll(referencedScripts)

        return RelationReconcileResult(
            manualLinks = newLinks.toMap(),
            calibrations = newCals.toMap(),
            anchors = RelationAnchors(version = 1, tracks = trackAnchors.toMap(), scripts = scriptAnchors.toMap()),
            relocated = relocated,
            skipped = skipped.toList(),
        )
    }

    private fun locate(
        oldPath: String,
        anchor: FileAnchor,
        isTrack: Boolean,
        rootPath: String,
        candidates: List<Cand>,
        workExists: (String) -> Boolean,
    ): Pair<Relocation?, String?> {
        val kindLabel = if (isTrack) "音频" else "台本"
        val display = File(oldPath).name
        if (anchor.fingerprint.isEmpty()) {
            return null to (kindLabel + " " + display + " 缺少内容指纹，无法自动重新定位")
        }

        // 1) 换根目录 / 整库搬迁：同一个相对路径还在
        if (anchor.relPath.isNotBlank() && anchor.rootPath.isNotBlank()) {
            val target = rootPath.trimEnd(File.separatorChar) + File.separator + anchor.relPath
            val hit = candidates.firstOrNull { target in it.files }
            if (hit != null && FileAnchors.matches(target, anchor)) {
                return Relocation(hit.key, RelocationHow.REL_PATH) to null
            }
        }

        val anchorRoot = anchor.rootPath.ifBlank { rootPath }
        val oldFolder = File(oldPath).parent ?: ""
        val oldWork = ProjectGrouper.projectRootOf(anchorRoot, oldFolder)
        val mappedWork = if (anchorRoot != rootPath) remapRoot(anchorRoot, rootPath, oldWork) else oldWork

        // 2) 同作品内按内容指纹找唯一候选（重命名 / 同作品内移动）
        //    作品还在（哪怕只剩音频、没有任何台本）就只在本作品里找，绝不跨作品兜底
        if (workExists(mappedWork)) {
            val sameWork = candidates.filter { it.work == mappedWork }
            val matches = sameWork.filter { c -> c.files.any { FileAnchors.matches(it, anchor) } }
            return when (matches.size) {
                1 -> Relocation(matches[0].key, RelocationHow.SAME_WORK) to null
                0 -> null to (kindLabel + " " + display + " 在同作品内未找到内容一致的候选")
                else -> null to (kindLabel + " " + display + " 在同作品内找到 " + matches.size + " 个内容一致的候选，未自动选择")
            }
        }

        // 3) 旧作品目录已不在当前曲库：按「作品内相对路径 + 内容指纹」全库唯一匹配（整目录迁移）
        val relWithin = FileAnchors.relPath(oldWork, oldPath)
        if (relWithin.isEmpty()) {
            return null to (kindLabel + " " + display + " 未找到内容一致的候选")
        }
        val matches = candidates.filter { c ->
            c.files.any { f -> FileAnchors.relPath(c.work, f) == relWithin && FileAnchors.matches(f, anchor) }
        }
        return when (matches.size) {
            1 -> Relocation(matches[0].key, RelocationHow.WHOLE_WORK) to null
            0 -> null to (kindLabel + " " + display + " 未找到内容一致的候选")
            else -> null to (kindLabel + " " + display + " 在全库找到 " + matches.size + " 个内容一致的候选，未自动选择")
        }
    }

    /** 根目录从 fromRoot 换到 toRoot 时，把旧根下的路径平移到新根下；不在旧根下则原样返回。 */
    private fun remapRoot(fromRoot: String, toRoot: String, path: String): String {
        val fromClean = fromRoot.trimEnd(File.separatorChar)
        val toClean = toRoot.trimEnd(File.separatorChar)
        if (path.trimEnd(File.separatorChar) == fromClean) return toClean
        val rel = FileAnchors.relPath(fromRoot, path)
        return if (rel.isNotEmpty()) toClean + File.separator + rel else path
    }
}
