package com.kiite.player.core

/** 一个元数据字段当前的来源。 */
enum class MetaSource(val label: String) {
    /** 用户在「编辑作品」里手写/手改的，优先级最高。 */
    MANUAL("手动编辑"),

    /** 从 DLsite 在线抓取的作品信息。 */
    DLSITE("DLsite"),

    /** 本地扫描得到的文件夹名。 */
    SCAN("文件夹"),
}

/** 解析后的字段：值 + 来源（界面可据此展示来源，并只在 MANUAL 时提供恢复自动）。 */
data class MetaField<T>(val value: T, val source: MetaSource)

/**
 * 作品编辑的元数据优先级（纯函数，方便单测）：
 *
 *   手动编辑  >  DLsite 在线抓取  >  本地扫描（文件夹名）
 *
 * DLsite 抓取只写自己的 `DlsiteWork` 缓存，从不触碰用户的手动编辑（`WorkMeta`），
 * 所以刷新/重新识别不会静默覆盖手写标题和简介；要回到自动值只需清空手动字段。
 */
object MetadataPriority {

    fun title(manualTitle: String, dlsiteTitle: String?, folderName: String): MetaField<String> {
        val manual = manualTitle.trim()
        if (manual.isNotEmpty()) return MetaField(manual, MetaSource.MANUAL)
        val dl = dlsiteTitle?.trim().orEmpty()
        if (dl.isNotEmpty()) return MetaField(dl, MetaSource.DLSITE)
        return MetaField(folderName, MetaSource.SCAN)
    }

    /** 简介没有「文件夹」兜底：手写与 DLsite 都为空时返回 null（界面不展示简介区）。 */
    fun synopsis(manualSynopsis: String, dlsiteSynopsis: String?): MetaField<String>? {
        val manual = manualSynopsis.trim()
        if (manual.isNotEmpty()) return MetaField(manual, MetaSource.MANUAL)
        val dl = dlsiteSynopsis?.trim().orEmpty()
        if (dl.isNotEmpty()) return MetaField(dl, MetaSource.DLSITE)
        return null
    }

    /** 只有手动来源才需要「恢复自动」；DLsite / 文件夹本来就会随抓取/重命名变化。 */
    fun canRestore(source: MetaSource): Boolean = source == MetaSource.MANUAL
}
