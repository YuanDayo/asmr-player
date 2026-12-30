package com.kiite.player.core

/**
 * 曲库列表 / 作品行的展示文案（F：从 LibraryScreen 抽出的纯函数，可单测）。
 *
 * 只决定「显示成什么字」，不持有状态、不读磁盘；标题优先级等规则仍由 Controller 负责。
 */
object ProjectTexts {

    /**
     * 台本概要：曲目行的副标题文案（未匹配 / 格式 · 文件名 · 是否可逐句同步）。
     * 没有磁盘台本但已有 AI 字幕稿时按 AI 稿展示（区分原文 / 已有译文），不再误报「未匹配到台本」。
     */
    fun scriptSummary(
        track: TrackEntry,
        aiScriptLines: Int = 0,
        aiScriptTranslated: Boolean = false,
    ): String {
        val primary = track.primaryScript
        if (primary == null) {
            if (aiScriptLines <= 0) return "未匹配到台本"
            val translated = if (aiScriptTranslated) "已翻译" else "原文"
            return "AI 字幕 · " + translated + " · 可逐句同步"
        }
        val manual = if (primary.manual) "手动 · " else ""
        val extra = if (track.scripts.size > 1) " 等 ${track.scripts.size} 份" else ""
        val timed = if (primary.format.isTimed) " · 可逐句同步" else ""
        return manual + primary.format.label + " · " + primary.scriptName + extra + timed
    }

    /** 作品行的摘要文案：章节 / 曲目 / 台本 / 压缩包 / 分级。 */
    fun projectMeta(project: ProjectEntry, rating: WorkRating = WorkRating.UNKNOWN): String = buildString {
        append(project.chapters.size).append(" 章 · ").append(project.trackCount)
        append(" 首 · ").append(project.scriptCount).append(" 份台本")
        if (project.archiveCount > 0) append(" · 含压缩包 ").append(project.archiveCount).append(" 个")
        if (rating != WorkRating.UNKNOWN) append(" · ").append(rating.label)
    }

    /**
     * 保存头图到相册时的文件名：`RJ编号_作品名`，没有编号就用文件夹名。
     * 具体的非法字符过滤与扩展名由 [com.kiite.player.util.GallerySave] 处理。
     */
    fun coverFileName(project: ProjectEntry?, work: DlsiteWork?): String {
        val code = work?.code ?: project?.code
        val title = work?.title?.takeIf { it.isNotBlank() }
            ?: project?.let { java.io.File(it.path).name }
            ?: "kiite-cover"
        return listOfNotNull(code, title).joinToString("_")
    }
}
