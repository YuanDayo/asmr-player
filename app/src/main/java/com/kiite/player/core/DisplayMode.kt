package com.kiite.player.core

/**
 * 内容显示模式：本地 / 在线 / 融合。
 *
 * - 本地：曲库与搜索只显示本地作品与本地筛选；
 * - 在线：只显示在线内容（云端探索、收藏、已购），不依赖本地目录与存储权限；
 * - 融合：本地结果在前，在线收藏 / 已购 / 云端搜索结果在下方合并展示。
 */
enum class DisplayMode(val id: String, val label: String, val description: String) {
    LOCAL("local", "本地", "只显示本地作品与本地筛选"),
    ONLINE("online", "在线", "只显示在线内容：云端探索、收藏与已购"),
    FUSION("fusion", "融合", "本地结果在前，在线内容在下方合并展示");

    companion object {
        /** 未知或空值回退到「融合」，保持旧版本与旧备份的现有行为。 */
        fun of(id: String?): DisplayMode = entries.firstOrNull { it.id == id } ?: FUSION
    }
}
