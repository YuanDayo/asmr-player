package com.kiite.player.domain.ai

import com.kiite.player.data.ai.AiSourcePrefs

/** 统一字幕来源解析结果（计划书 §4.2 / §7.3）。 */
data class SubtitleResolution(
    /** `manual` / `ai` / `remote` / `embedded`；null 表示无任何字幕。 */
    val sourceKey: String?,
    /** 是否处于用户锁定来源状态（锁定后不再自动切换）。 */
    val locked: Boolean = false,
    /** 当前不是 AI 稿但 AI 稿可用（可提供「查看 AI 稿」入口）。 */
    val aiAvailable: Boolean = false,
)

/**
 * 统一字幕来源门面（纯逻辑，便于单测）：
 * 把本地人工/内嵌台本、远端字幕与 AI 时间轴稿收敛成唯一来源，并实现已拍板的
 * 「无人工时间轴台本时 AI 稿自动切换 + 提示 + 允许切回并记忆锁定」规则。
 */
object SubtitlePresentationResolver {

    const val KEY_MANUAL = "manual"
    const val KEY_AI = "ai"
    const val KEY_REMOTE = "remote"
    const val KEY_EMBEDDED = "embedded"

    fun label(key: String?): String = when (key) {
        KEY_MANUAL -> "原台本"
        KEY_AI -> "AI 字幕"
        KEY_REMOTE -> "远端字幕"
        KEY_EMBEDDED -> "内嵌歌词"
        else -> "无字幕"
    }

    /**
     * 自动优先级（未锁定时）：人工时间轴台本 > 已启用的 AI 时间轴稿 > 远端字幕 > 内嵌歌词/纯文本。
     * 用户锁定的来源仍可用时优先锁定；锁定来源已不可用则回退自动规则。
     * 注意：`aiAvailable=true` 时若 `autoSwitchEnabled=false`，仍排在 remote/embedded 之后作为兜底可用来源。
     */
    fun resolve(
        trackKey: String,
        manualTimed: Boolean,
        embeddedAvailable: Boolean,
        remoteAvailable: Boolean,
        aiAvailable: Boolean,
        autoSwitchEnabled: Boolean,
        prefs: AiSourcePrefs,
    ): SubtitleResolution {
        val available = buildSet {
            if (manualTimed) add(KEY_MANUAL)
            if (embeddedAvailable) add(KEY_EMBEDDED)
            if (remoteAvailable) add(KEY_REMOTE)
            if (aiAvailable) add(KEY_AI)
        }
        val lockedKey = prefs.lockedSourceKey[trackKey]
        if (lockedKey != null && lockedKey in available) {
            return SubtitleResolution(
                sourceKey = lockedKey,
                locked = true,
                aiAvailable = aiAvailable,
            )
        }
        val auto = when {
            manualTimed -> KEY_MANUAL
            aiAvailable && autoSwitchEnabled -> KEY_AI
            remoteAvailable -> KEY_REMOTE
            embeddedAvailable -> KEY_EMBEDDED
            aiAvailable -> KEY_AI
            else -> null
        }
        return SubtitleResolution(
            sourceKey = auto,
            locked = false,
            aiAvailable = aiAvailable,
        )
    }

    /** 本次解析相对上次是否发生了「自动切到 AI」——需要弹 Snackbar 提示并提供切回动作。 */
    fun shouldNotifyAutoSwitch(previousKey: String?, resolution: SubtitleResolution): Boolean =
        resolution.sourceKey == KEY_AI && !resolution.locked &&
            previousKey != null && previousKey != KEY_AI

    /** 记录自动切换前的来源（不锁定），用于「切回内嵌歌词 / 切回原字幕」。 */
    fun recordPrevious(prefs: AiSourcePrefs, trackKey: String, previousKey: String?): AiSourcePrefs {
        if (previousKey.isNullOrBlank() || previousKey == KEY_AI) return prefs
        return prefs.copy(previousSourceKey = prefs.previousSourceKey + (trackKey to previousKey))
    }

    /**
     * 用户手动选择来源：
     * - 选非 AI 来源 → 锁定该来源并记录「之前是 AI」，后续重新翻译 / 重进播放页都不再自动强切；
     * - 选 AI → 锁定 AI。
     */
    fun userSelect(prefs: AiSourcePrefs, trackKey: String, selectedKey: String): AiSourcePrefs =
        if (selectedKey == KEY_AI) {
            prefs.copy(lockedSourceKey = prefs.lockedSourceKey + (trackKey to KEY_AI))
        } else {
            prefs.copy(
                previousSourceKey = prefs.previousSourceKey + (trackKey to KEY_AI),
                lockedSourceKey = prefs.lockedSourceKey + (trackKey to selectedKey),
            )
        }

    /** 「切回之前的来源」动作：切回并锁定；没有可切回的来源时返回原偏好与 null。 */
    fun switchBack(prefs: AiSourcePrefs, trackKey: String): Pair<AiSourcePrefs, String?> {
        val prev = prefs.previousSourceKey[trackKey]?.takeIf { it != KEY_AI } ?: return prefs to null
        val next = prefs.copy(
            previousSourceKey = prefs.previousSourceKey + (trackKey to KEY_AI),
            lockedSourceKey = prefs.lockedSourceKey + (trackKey to prev),
        )
        return next to prev
    }

    /** 清除该曲目的来源偏好（恢复自动规则）。 */
    fun clearPrefs(prefs: AiSourcePrefs, trackKey: String): AiSourcePrefs =
        prefs.copy(
            previousSourceKey = prefs.previousSourceKey - trackKey,
            lockedSourceKey = prefs.lockedSourceKey - trackKey,
        )
}
