package com.kiite.player.core

/**
 * 一条曲目路径的重定位结果。
 *
 * [oldProjectPath]/[newProjectPath]/[newProjectName] 用于同时修正历史与书签里冗余保存的作品信息；
 * 没给出旧作品路径的调用方（例如续播进度）只需要 [newPath]。
 */
data class TrackMove(
    val oldPath: String,
    val newPath: String,
    val oldProjectPath: String = "",
    val newProjectPath: String = "",
    val newProjectName: String = "",
)

data class ProjectMove(val oldPath: String, val newPath: String, val newName: String)

data class TrackRelocateResult(
    val moves: Map<String, TrackMove> = emptyMap(),
    /** 旧作品目录 → 新作品目录（即使没有曲目被移动，也可能有作品整体改名）。 */
    val projects: Map<String, ProjectMove> = emptyMap(),
) {
    val isEmpty: Boolean get() = moves.isEmpty()
}

/**
 * 曲目 / 作品路径变化后的重新定位（批次 7 E4）。
 *
 * 目标：换曲库根目录、作品文件夹改名或移动后，播放历史、书签、续播进度仍能指向
 * 新的曲目路径；不删除任何旧记录，实在对不上时保持原样交给用户。
 *
 * 匹配顺序（保守，宁可不动也不跨作品乱配）：
 * 1. 旧曲目路径还在当前扫描结果中 → 不需要移动；
 * 2. 有旧作品目录时：先按同路径，再按作品编号（如 RJ 编号），再按文件夹名找唯一的新作品；
 *    在新作品内按「作品内相对路径」精确命中；对不上时只在新作品内按文件名唯一匹配；
 * 3. 没有旧作品目录（例如进度表只有曲目路径）时：按「父文件夹名 + 文件名」全库唯一匹配；
 * 4. 多个候选、跨作品或对不上 → 不生成移动，保留原记录。
 */
object TrackPathRelocator {

    fun plan(requests: Map<String, String>, scan: ScanResult): TrackRelocateResult {
        if (requests.isEmpty()) return TrackRelocateResult()
        val root = scan.rootPath
        val byPath = HashMap<String, TrackEntry>()
        scan.tracks.forEach { t ->
            byPath[t.path] = t
            t.altPaths.forEach { alt -> if (!byPath.containsKey(alt)) byPath[alt] = t }
        }
        val projectCache = HashMap<String, ProjectEntry?>()
        fun matchProject(oldProjectPath: String): ProjectEntry? = projectCache.getOrPut(oldProjectPath) {
            if (oldProjectPath.isBlank()) return@getOrPut null
            val oldNorm = normalize(oldProjectPath)
            scan.projects.firstOrNull { normalize(it.path) == oldNorm }?.let { return@getOrPut it }
            val oldName = oldProjectPath.replace('\\', '/').trimEnd('/').substringAfterLast('/')
            val oldCode = TextUtils.workCode(oldName)?.uppercase()
            if (oldCode != null) {
                val byCode = scan.projects.filter { it.code?.uppercase() == oldCode }
                if (byCode.size == 1) return@getOrPut byCode[0]
            }
            if (oldName.isNotEmpty()) {
                val byName = scan.projects.filter {
                    it.path.replace('\\', '/').trimEnd('/').substringAfterLast('/').equals(oldName, ignoreCase = true)
                }
                if (byName.size == 1) return@getOrPut byName[0]
            }
            null
        }
        val moves = LinkedHashMap<String, TrackMove>()
        val projects = LinkedHashMap<String, ProjectMove>()
        for ((oldPath, oldProjectPath) in requests) {
            // 1) 原位还在：不用动
            val exact = byPath[oldPath]
            if (exact != null) continue
            val fileName = oldPath.replace('\\', '/').substringAfterLast('/')
            if (fileName.isBlank()) continue
            var target: TrackEntry? = null
            var targetProject: ProjectEntry? = null
            if (oldProjectPath.isNotBlank()) {
                val newProject = matchProject(oldProjectPath) ?: continue
                targetProject = newProject
                val rel = relativeInside(oldProjectPath, oldPath)
                if (rel != null) {
                    val candidate = normalize(newProject.path) + "/" + rel
                    byPath[candidate]?.let { target = it }
                    if (target == null) {
                        // 相对路径没命中：可能文件在作品内被改名了，只在该作品内按文件名找唯一候选
                        val inProject = scan.tracks.filter { projectPathOf(root, it) == newProject.path }
                        val sameName = inProject.filter { matchesName(it, fileName) }
                        if (sameName.size == 1) target = sameName[0]
                    }
                }
            } else {
                // 没有作品线索：按「父文件夹名 + 文件名」全库唯一匹配
                val oldFolder = oldPath.replace('\\', '/').trimEnd('/').substringBeforeLast('/', "").substringAfterLast('/')
                if (oldFolder.isNotBlank()) {
                    val candidates = scan.tracks.filter { t ->
                        t.folderName == oldFolder && matchesName(t, fileName)
                    }
                    if (candidates.size == 1) target = candidates[0]
                }
            }
            val hit = target ?: continue
            val newProjectPath = targetProject?.path ?: projectPathOf(root, hit)
            val newProjectName = targetProject?.name
                ?: scan.projects.firstOrNull { it.path == newProjectPath }?.name
                ?: hit.folderName
            if (oldProjectPath.isNotBlank() && newProjectPath != oldProjectPath) {
                projects[oldProjectPath] = ProjectMove(oldProjectPath, newProjectPath, newProjectName)
            }
            if (hit.path != oldPath) {
                moves[oldPath] = TrackMove(
                    oldPath = oldPath,
                    newPath = hit.path,
                    oldProjectPath = oldProjectPath,
                    newProjectPath = newProjectPath,
                    newProjectName = newProjectName,
                )
            }
        }
        return TrackRelocateResult(moves = moves, projects = projects)
    }

    private fun projectPathOf(root: String, track: TrackEntry): String =
        ProjectGrouper.projectRootOf(root, track.folderPath)

    private fun matchesName(track: TrackEntry, fileName: String): Boolean =
        track.name == fileName || track.altPaths.any { it.replace('\\', '/').substringAfterLast('/') == fileName }

    private fun relativeInside(projectPath: String, filePath: String): String? {
        val project = normalize(projectPath)
        val file = normalize(filePath)
        if (project.isEmpty() || file == project) return null
        val prefix = project + "/"
        return if (file.startsWith(prefix)) file.substring(prefix.length).takeIf { it.isNotEmpty() } else null
    }

    private fun normalize(path: String): String = path.replace('\\', '/').trimEnd('/')
}
