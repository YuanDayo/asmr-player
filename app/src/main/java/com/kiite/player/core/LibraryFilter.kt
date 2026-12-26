package com.kiite.player.core

/**
 * 曲库筛选条件快照（纯数据，可保存/恢复，便于单测）。
 *
 * 界面把这组条件映射到 chips：每条生效条件都能单独清除；`clearedFilters` 一次清空全部筛选
 * （不动搜索框里的关键词，搜索框有自己的清除按钮）。
 */
/** 本地作品的云端来源标记：曲库卡片标签与筛选共用同一组取值。 */
object LibraryOrigin {
    const val DLSITE_OWNED = "dlsite_owned"
    const val ASMR_FAVORITE = "asmr_favorite"

    val ALL = listOf(DLSITE_OWNED, ASMR_FAVORITE)

    fun label(origin: String): String = when (origin) {
        DLSITE_OWNED -> "DLsite 已购"
        ASMR_FAVORITE -> "asmr.one 收藏"
        else -> origin
    }
}

data class LibraryFilterSpec(
    val query: String = "",
    /** 台本：0 全部 / 1 有 / 2 无。 */
    val script: Int = 0,
    /** 年龄限制：0 全部 / 1 成人 / 2 全年龄。 */
    val rating: Int = 0,
    val circle: String? = null,
    val tag: String? = null,
    val voiceActor: String? = null,
    val customTag: String? = null,
    val series: String? = null,
    val favoriteOnly: Boolean = false,
    /** 云端来源筛选：null 全部 / LibraryOrigin.DLSITE_OWNED / LibraryOrigin.ASMR_FAVORITE。 */
    val origin: String? = null,
) {
    /** 是否有任何筛选条件（不含搜索词）。 */
    val hasActiveFilters: Boolean
        get() = script != 0 || rating != 0 || circle != null || tag != null ||
            voiceActor != null || customTag != null || series != null || favoriteOnly || origin != null

    /** 当前生效的筛选条件，按界面 chips 的展示顺序排列。 */
    fun activeFilters(): List<ActiveFilter> = buildList {
        if (script != 0) add(ActiveFilter("script", if (script == 1) "台本 · 有" else "台本 · 无"))
        if (rating != 0) add(ActiveFilter("rating", if (rating == 1) "年龄限制 · 成人" else "年龄限制 · 全年龄"))
        if (favoriteOnly) add(ActiveFilter("favorite", "收藏"))
        circle?.let { add(ActiveFilter("circle", "社团 · $it")) }
        tag?.let { add(ActiveFilter("tag", "类别 · $it")) }
        voiceActor?.let { add(ActiveFilter("voiceActor", "声优 · $it")) }
        customTag?.let { add(ActiveFilter("customTag", "标签 · $it")) }
        series?.let { add(ActiveFilter("series", "系列 · $it")) }
        origin?.let { add(ActiveFilter("origin", "来源 · " + LibraryOrigin.label(it))) }
    }

    /** 去掉某一项条件（未知 kind 时原样返回）。 */
    fun cleared(kind: String): LibraryFilterSpec = when (kind) {
        "script" -> copy(script = 0)
        "rating" -> copy(rating = 0)
        "favorite" -> copy(favoriteOnly = false)
        "circle" -> copy(circle = null)
        "tag" -> copy(tag = null)
        "voiceActor" -> copy(voiceActor = null)
        "customTag" -> copy(customTag = null)
        "series" -> copy(series = null)
        "origin" -> copy(origin = null)
        else -> this
    }

    /** 清空全部筛选条件，保留搜索词。 */
    fun clearedFilters(): LibraryFilterSpec = copy(
        script = 0,
        rating = 0,
        circle = null,
        tag = null,
        voiceActor = null,
        customTag = null,
        series = null,
        favoriteOnly = false,
        origin = null,
    )

    /**
     * 组合条件匹配：搜索词 + 台本 + 分级 + 社团/类别/声优 + 自定义标签 + 系列 + 收藏 + 隐藏 R18。
     * 条件之间是「与」关系；同一类别内的多个候选值（如 dlsiteTags）是「或」关系。
     */
    fun matches(item: LibraryFilterItem): Boolean {
        if (query.isNotBlank()) {
            val q = query.trim()
            val hit = item.title.contains(q, ignoreCase = true) ||
                item.dlsiteTitle?.contains(q, ignoreCase = true) == true ||
                item.dlsiteCircle?.contains(q, ignoreCase = true) == true ||
                item.dlsiteTags.any { it.contains(q, ignoreCase = true) } ||
                item.voiceActors.any { it.contains(q, ignoreCase = true) } ||
                item.customTags.any { it.contains(q, ignoreCase = true) }
            if (!hit) return false
        }
        if (circle != null && item.dlsiteCircle != circle) return false
        if (tag != null && tag !in item.dlsiteTags) return false
        if (voiceActor != null && voiceActor !in item.voiceActors) return false
        if (customTag != null && customTag !in item.customTags) return false
        if (series != null && item.series != series) return false
        if (favoriteOnly && !item.favorite) return false
        if (origin != null && origin !in item.origins) return false
        when (script) {
            1 -> if (item.scriptCount <= 0) return false
            2 -> if (item.scriptCount != 0) return false
        }
        when (rating) {
            1 -> if (item.rating != WorkRating.R18) return false
            2 -> if (item.rating != WorkRating.ALL) return false
        }
        // 隐藏 R18：用户主动筛「成人」时视为明确查看，仍显示
        if (item.r18Hidden && rating != 1) return false
        return true
    }
}

/** 一条已生效的筛选条件（kind 用于 [LibraryFilterSpec.cleared]）。 */
data class ActiveFilter(val kind: String, val label: String)

/** 参与筛选的作品视图：由界面从项目 + DLsite + 手动数据拼出，不反向依赖界面状态。 */
data class LibraryFilterItem(
    val title: String,
    val dlsiteTitle: String? = null,
    val dlsiteCircle: String? = null,
    val dlsiteTags: List<String> = emptyList(),
    val voiceActors: List<String> = emptyList(),
    val customTags: List<String> = emptyList(),
    val series: String = "",
    val favorite: Boolean = false,
    val scriptCount: Int = 0,
    val rating: WorkRating = WorkRating.UNKNOWN,
    val r18Hidden: Boolean = false,
    /** 本地作品的云端来源：LibraryOrigin.DLSITE_OWNED / ASMR_FAVORITE。 */
    val origins: Set<String> = emptySet(),
)
