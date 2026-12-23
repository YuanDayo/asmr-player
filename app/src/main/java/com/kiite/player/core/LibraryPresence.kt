package com.kiite.player.core

/** 用于跨扫描对比的作品引用（不含文件内容，只用来识别路径变化/缺失）。 */
data class ProjectRef(
    val path: String,
    val name: String,
    val code: String? = null,
    val trackPaths: List<String> = emptyList(),
)

/** 疑似移动的作品：旧路径 → 新路径，以及匹配依据（作品编号 / 文件夹名）。 */
data class MovedProject(
    val previous: ProjectRef,
    val current: ProjectRef,
    val matchedBy: String,
)

/** 曲库变化报告：上次扫描有、这次没按原路径见到的作品。仅提示，不删除任何数据。 */
data class PresenceReport(
    val missing: List<ProjectRef> = emptyList(),
    val moved: List<MovedProject> = emptyList(),
) {
    val empty: Boolean get() = missing.isEmpty() && moved.isEmpty()
}

/**
 * 文件路径变化与作品 ID 关联（C6）。
 *
 * 规则（纯函数，不改任何存储）：
 *  1. 路径完全一致 → 正常，忽略；
 *  2. 旧作品没在旧路径出现，但新列表里有**同作品编号**的作品 → 疑似移动（按作品编号）；
 *  3. 否则新列表里有规范化后同名文件夹的作品 → 疑似移动（按文件夹名）；
 *  4. 否则 → 记为「未见到」，明确告诉用户哪些作品不见了，**不会静默删除**
 *     该作品的手动编辑 / 收藏 / 历史 / 台本校准等任何按编号或路径保存的数据。
 *
 * 相似标题只会被当作移动候选提示，绝不会自动合并两个作品。
 */
object LibraryPresence {

    fun compare(previous: List<ProjectRef>, current: List<ProjectRef>): PresenceReport {
        if (previous.isEmpty()) return PresenceReport()
        val currentByPath = current.associateBy { it.path }
        val claimed = HashSet<String>()
        previous.forEach { if (currentByPath.containsKey(it.path)) claimed.add(it.path) }

        val missing = ArrayList<ProjectRef>()
        val moved = ArrayList<MovedProject>()
        for (old in previous) {
            if (old.path in claimed) continue
            val code = old.code?.trim()?.takeIf { it.isNotEmpty() }
            val byCode = code?.let { c ->
                current.firstOrNull {
                    it.path !in claimed && it.code?.trim()?.equals(c, ignoreCase = true) == true
                }
            }
            val byName = if (byCode == null) {
                current.firstOrNull { it.path !in claimed && normName(it.name) == normName(old.name) }
            } else {
                null
            }
            val hit = byCode ?: byName
            if (hit != null) {
                claimed.add(hit.path)
                moved.add(MovedProject(old, hit, if (byCode != null) "作品编号" else "文件夹名"))
            } else {
                missing.add(old)
            }
        }
        return PresenceReport(missing = missing, moved = moved)
    }

    private fun normName(name: String): String = name.trim().lowercase()
}
