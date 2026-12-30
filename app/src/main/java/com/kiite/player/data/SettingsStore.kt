package com.kiite.player.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Serializable
data class AppSettings(
    val rootPath: String? = null,
    val scanOnStart: Boolean = true,
    val embedOnImport: Boolean = false,
    val autoScroll: Boolean = true,
    val scrollSpeed: Float = 1.0f,
    val scriptFontScale: Float = 1.0f,
    val themeMode: String = "light",
    val skinStyle: String = "kiite",
    val backgroundImage: String? = null,
    val backgroundPreset: String = "none",
    val cardAlpha: Float = 1.0f,
    val backgroundBlur: Float = 0.0f,
    val seenVersion: String? = null,
    val downloadDir: String? = null,
    val immersive: Boolean = false,
    val purchaseAsmrOnly: Boolean = true,
    val sortMode: String = "name",
    val sortAsc: Boolean = true,
    val accentColor: String = "default",
    val backgroundDim: Float = 0.70f,
    val playbackSpeed: Float = 1.0f,
    val playerLayout: String = "new",
    /** 开启后进入二级页面自动收成迷你球；关闭后迷你条常驻。 */
    val miniBallEnabled: Boolean = true,
    val showPlaylist: Boolean = true,
    val playlistAutoScroll: Boolean = true,
    /** 允许多应用同时播放：不申请音频焦点，与其他应用的声音同时输出、互不打断。 */
    val multiAppPlayback: Boolean = false,
    val lastTrackPath: String? = null,
    val lastPositionMs: Long = 0L,
    /** 启动时自动检查到新版本也不弹窗（仍可在「关于」里手动检查）。 */
    val noUpdatePrompt: Boolean = false,
    /** 播放模式：sequence 顺序 / loop 列表循环 / shuffle 随机。 */
    val playMode: String = "sequence",
    /** 曲库作品显示方式：list 列表 / medium 中图标 / large 大图标。 */
    val projectLayout: String = "list",
    /** 旧版详情布局开关：已统一为新版，字段只为兼容旧备份保留，不暴露 UI、不影响渲染。 */
    val detailLayout: String = "new",
    /** 上次的播放队列（换行分隔的绝对路径），空串表示没有。 */
    val playQueue: String = "",
    /** 上次播放到的那一首（绝对路径）。 */
    val playQueueCurrent: String = "",
    /** 视频手势引导是否已经展示过（只弹一次）。 */
    val videoGestureGuideSeen: Boolean = false,
    /** 实时毛玻璃（高斯模糊磨砂）。低端设备上可关闭以恢复满帧，关闭后磨砂栏退回半透明纯色。 */
    val liveBlur: Boolean = true,
    /** 液态玻璃档位（off / light / full）。默认轻量档，见 `GlassTier`。 */
    val glassTier: String = "light",
    /** 减少透明：关掉玻璃层与模糊，退回不透明底（对齐 iOS 的 Reduce Transparency）。 */
    val reduceTransparency: Boolean = false,
    /**
     * 简化动效：把全局动效时长压到一半（`Motion.scale`）。
     * 系统层面把「动画时长缩放」设成 0 的人本来就看不到动画，这个开关是给
     * 「系统没关、但自己觉得切页花哨」的人准备的。
     */
    val simplifiedMotion: Boolean = false,
    /** 主题色跟随当前播放作品的封面（播放页、控件、强调色一起变）。 */
    val themeFromCover: Boolean = true,
    /** 桌面歌词的「只显示歌词」模式：隐去曲名、时间、控制条和底板。 */
    val lyricLyricsOnly: Boolean = true,
    /** 隐藏 R18（成人向）作品：从曲库列表过滤；明确筛选「成人」时仍显示。默认关闭。 */
    val hideR18: Boolean = false,
    /** 台本悬浮窗（桌面歌词）：播放时在桌面悬浮显示当前台本行。 */
    val lyricOverlay: Boolean = false,
    /** 台本悬浮窗字号倍率（0.7–1.8），供桌面控制条 A− / A+ 调节并持久化。 */
    val lyricScale: Float = 1.0f,
    /** 台本悬浮窗宽度（dp）：桌面右下角手柄拖拽缩放后持久化。 */
    val lyricWidth: Float = 240f,
    /** 台本悬浮窗正文区高度（dp），不含展开后的控制条。 */
    val lyricHeight: Float = 136f,
    /** 台本悬浮窗是否收成了桌面上的悬浮球。 */
    val lyricCollapsed: Boolean = false,
    /**
     * 台本悬浮窗上次停放的位置（dp，相对屏幕左上角）。-1 = 没存过，用默认位置。
     *
     * 存 dp 不存 px：换机器、改显示大小、改分辨率后 px 值没有可比性，
     * 而 dp 至少还和「屏幕看上去多大」成比例。
     */
    val lyricPosX: Int = -1,
    val lyricPosY: Int = -1,
    /** 睡眠定时到点前的渐停时长（毫秒），0 表示到点硬停。 */
    val sleepFadeMs: Long = 10_000L,
    /** 音效总开关：关闭时效果器整体释放，输出与未开音效完全一致（不改源文件）。 */
    val eqEnabled: Boolean = false,
    /** 五段均衡增益（dB，逗号分隔）；空串 = 没存过（全零）。 */
    val eqGains: String = "",
    /** 低音增强强度 0–1000。 */
    val eqBass: Int = 0,
    /** 环绕声强度 0–1000。 */
    val eqVirtualizer: Int = 0,
    /** 响度增益（mB，0–3000）。 */
    val eqLoudness: Int = 0,
    /** 台本行高倍率（0.8–2.0，乘在基础行高上）。 */
    val scriptLineHeight: Float = 1.0f,
    /** 台本字体：default 系统默认 / serif 衬线 / mono 等宽。 */
    val scriptFontFamily: String = "default",
    /** 台本阅读主题：follow 跟随应用 / paper 纸张 / night 夜读。 */
    val scriptTheme: String = "follow",
    /** 阅读模式里是否同时显示作品图片（图文并行，B5）。 */
    val scriptImageParallel: Boolean = false,
    /** 图文并行时图片所占高度比例（0.20–0.70），拖动分隔条调整。 */
    val scriptImageSplitRatio: Float = 0.42f,
    /**
     * 播放页上次退出时停在哪一档：1 半屏（折叠卡片）/ 2 全屏（展开）。
     * 点迷你播放条时回到这一档；落盘是为了杀进程重进也还在。
     */
    val playerStop: Int = 1,
    /** 首页「今日收听目标」的目标分钟数。 */
    val dailyGoalMinutes: Int = 30,
    /** 首页自定义昵称（空 = 显示「本地听众」）。 */
    val nickname: String = "",
    /** 自定义头像的本地文件路径（filesDir/avatar.jpg），空 = 用默认 logo。 */
    val avatarPath: String? = null,
    /**
     * 首次启动功能介绍是否已经看过。
     *
     * 可空是必须的，不是风格问题：`_settings` 的初值是 `AppSettings()`，盘还没读完时
     * 这一项若是 `false`，老用户每次冷启动都会先被引导盖一帧再消失 —— 那不是「新版
     * 第一次见」，是闪屏。`null` 表示「还没从盘里读到」，读到 `false` 才真正要弹。
     * （`seenVersion` 用同一个套路处理「首次记录」。）
     *
     * 注意：**读盘兜底必须给 `false`**（见 `settings` 映射处）。盘读完之后还是 `null`，
     * 上面这条「还没读到」的语义就永远成立，新安装反而一辈子不弹。
     */
    val onboardingSeen: Boolean? = null,
    /**
     * 用户走完到哪一版首启引导（0 = 只有功能页的初版 / 从没同意过条款，1 = 加了使用须知 / 免责声明确认）。
     *
     * 「看过没有」不够用：引导内容整体换掉一版（比如新增条款页）时，只靠布尔值要么
     * 老用户再也看不到、要么所有人都被强制重看 5 页功能说明。两个值合起来才能做到
     * 「新安装走全流程、老用户只补没看过的那一段」。
     *
     * 另外它是**全项目唯一的「已同意条款」判据**：`onboardingVersion >= ONBOARDING_GUIDE_VERSION`
     * ≡ 用户已经勾选同意过当前版本的使用须知与免责声明（设置页的条款页也读它显示状态）。
     * 别在别处再造一个「已同意」布尔，两套判据一定会打架。
     */
    val onboardingVersion: Int = 0,
    /**
     * 更新后「新功能演示教程」看到哪一版（0 = 从未看过，也就包括所有老版本用户）。
     *
     * 与 `onboardingVersion` 分开记：首启引导只在安装/首次同意时走，教程则可以在每次
     * 有重要新功能时再弹一次（见 core/featureTourTrigger）。新装用户走完首启引导时
     * 一次写成当前版本 —— 刚看完引导不该马上再看一份教程。
     */
    val featureTourSeen: Int = 0,
    /** 内容显示模式：local 本地 / online 在线 / fusion 融合（默认，沿用旧行为）。 */
    val displayMode: String = "fusion",
    /** 字幕与 AI（P1）：默认识别模型、源/目标语言、翻译后端、显示方式与网络策略（详见计划书 §16.3）。 */
    val aiAsrModelId: String = "sensevoice-small-int8-20240717",
    val aiAsrSourceLang: String = "auto",
    val aiAsrShowEventTags: Boolean = true,
    val aiAsrAutoTranslate: Boolean = false,
    /** Qwen3-ASR 热词（逗号 / 换行分隔）；留空时自动使用术语表原文。 */
    val aiAsrHotwords: String = "",
    /** 翻译文风预设（`natural` / `affectionate` / `faithful`）。 */
    val aiMtStyle: String = "natural",
    /** 简单术语表（每行一条 `原文=译法`）。 */
    val aiGlossary: String = "",
    val aiTranslateBackend: String = "local",
    val aiTranslateTargetLang: String = "zh-CN",
    val aiDisplayLanguage: String = "original",
    val aiBilingualTranslatedFirst: Boolean = true,
    val aiAutoSwitchAiScript: Boolean = true,
    val aiCloudActiveProfile: String? = null,
    val aiNetworkMode: String = "secure",
    /** 自定义允许明文 HTTP 的 origin（规范化 `http://host:port`，换行分隔）。 */
    val aiCleartextOrigins: String = "",
)

private val Context.dataStore by preferencesDataStore(name = "asmr_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val ROOT = stringPreferencesKey("root_path")
        val SCAN_ON_START = booleanPreferencesKey("scan_on_start")
        val EMBED_ON_IMPORT = booleanPreferencesKey("embed_on_import")
        val AUTO_SCROLL = booleanPreferencesKey("auto_scroll")
        val SCROLL_SPEED = floatPreferencesKey("scroll_speed")
        val FONT_SCALE = floatPreferencesKey("script_font_scale")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SKIN_STYLE = stringPreferencesKey("skin_style")
        val BG_IMAGE = stringPreferencesKey("background_image")
        val BG_PRESET = stringPreferencesKey("background_preset")
        val CARD_ALPHA = floatPreferencesKey("card_alpha")
        val BG_BLUR = floatPreferencesKey("background_blur")
        val SEEN_VERSION = stringPreferencesKey("seen_version")
        val DOWNLOAD_DIR = stringPreferencesKey("download_dir")
        val IMMERSIVE = booleanPreferencesKey("immersive")
        val PURCHASE_ASMR_ONLY = booleanPreferencesKey("purchase_asmr_only")
        val SORT_MODE = stringPreferencesKey("sort_mode")
        val SORT_ASC = booleanPreferencesKey("sort_asc")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val BACKGROUND_DIM = floatPreferencesKey("background_dim")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val PLAYER_LAYOUT = stringPreferencesKey("player_layout")
        val MINI_BALL_ENABLED = booleanPreferencesKey("mini_ball_enabled")
        val SHOW_PLAYLIST = booleanPreferencesKey("show_playlist")
        val PLAYLIST_AUTO_SCROLL = booleanPreferencesKey("playlist_auto_scroll")
        val MULTI_APP_PLAYBACK = booleanPreferencesKey("multi_app_playback")
        val LAST_TRACK = stringPreferencesKey("last_track")
        val LAST_POS = longPreferencesKey("last_position")
        val NO_UPDATE_PROMPT = booleanPreferencesKey("no_update_prompt")
        val PLAY_MODE = stringPreferencesKey("play_mode")
        val PROJECT_LAYOUT = stringPreferencesKey("project_layout")
        val DETAIL_LAYOUT = stringPreferencesKey("detail_layout")
        val PLAY_QUEUE = stringPreferencesKey("play_queue")
        val PLAY_QUEUE_CURRENT = stringPreferencesKey("play_queue_current")
        val VIDEO_GESTURE_GUIDE = booleanPreferencesKey("video_gesture_guide_seen")
        val LIVE_BLUR = booleanPreferencesKey("live_blur")
        val SIMPLIFIED_MOTION = booleanPreferencesKey("simplified_motion")
    val THEME_FROM_COVER = booleanPreferencesKey("theme_from_cover")
    val LYRIC_LYRICS_ONLY = booleanPreferencesKey("lyric_lyrics_only")
        /** 液态玻璃档位：off / light / full（见 GlassTier）。 */
        val GLASS_TIER = stringPreferencesKey("glass_tier")
        /** 减少透明（无障碍）：关掉玻璃层，退回不透明底。 */
        val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
        val HIDE_R18 = booleanPreferencesKey("hide_r18")
        val LYRIC_OVERLAY = booleanPreferencesKey("lyric_overlay")
        val LYRIC_SCALE = floatPreferencesKey("lyric_scale")
        val LYRIC_WIDTH = floatPreferencesKey("lyric_width")
        val LYRIC_HEIGHT = floatPreferencesKey("lyric_height")
        val LYRIC_COLLAPSED = booleanPreferencesKey("lyric_collapsed")
        val LYRIC_POS_X = intPreferencesKey("lyric_pos_x")
        val LYRIC_POS_Y = intPreferencesKey("lyric_pos_y")
        val SLEEP_FADE_MS = longPreferencesKey("sleep_fade_ms")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_GAINS = stringPreferencesKey("eq_gains")
        val EQ_BASS = intPreferencesKey("eq_bass")
        val EQ_VIRTUALIZER = intPreferencesKey("eq_virtualizer")
        val EQ_LOUDNESS = intPreferencesKey("eq_loudness")
        val SCRIPT_LINE_HEIGHT = floatPreferencesKey("script_line_height")
        val SCRIPT_FONT_FAMILY = stringPreferencesKey("script_font_family")
        val SCRIPT_THEME = stringPreferencesKey("script_theme")
        val SCRIPT_IMAGE_PARALLEL = booleanPreferencesKey("script_image_parallel")
        val SCRIPT_IMAGE_SPLIT = floatPreferencesKey("script_image_split")
        val PLAYER_STOP = intPreferencesKey("player_stop")
        val DAILY_GOAL = intPreferencesKey("daily_goal_minutes")
        val NICKNAME = stringPreferencesKey("nickname")
        val AVATAR_PATH = stringPreferencesKey("avatar_path")
        val ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
        val ONBOARDING_VERSION = intPreferencesKey("onboarding_version")
        val FEATURE_TOUR_SEEN = intPreferencesKey("feature_tour_seen")
        val DISPLAY_MODE = stringPreferencesKey("display_mode")
        val AI_ASR_MODEL_ID = stringPreferencesKey("ai_asr_model_id")
        val AI_ASR_SOURCE_LANG = stringPreferencesKey("ai_asr_source_lang")
        val AI_ASR_SHOW_EVENT_TAGS = booleanPreferencesKey("ai_asr_show_event_tags")
        val AI_ASR_AUTO_TRANSLATE = booleanPreferencesKey("ai_asr_auto_translate")
        val AI_ASR_HOTWORDS = stringPreferencesKey("ai_asr_hotwords")
        val AI_MT_STYLE = stringPreferencesKey("ai_mt_style")
        val AI_GLOSSARY = stringPreferencesKey("ai_glossary")
        val AI_TRANSLATE_BACKEND = stringPreferencesKey("ai_translate_backend")
        val AI_TRANSLATE_TARGET_LANG = stringPreferencesKey("ai_translate_target_lang")
        val AI_DISPLAY_LANGUAGE = stringPreferencesKey("ai_display_language")
        val AI_BILINGUAL_TRANSLATED_FIRST = booleanPreferencesKey("ai_bilingual_translated_first")
        val AI_AUTO_SWITCH_AI_SCRIPT = booleanPreferencesKey("ai_auto_switch_ai_script")
        val AI_CLOUD_ACTIVE_PROFILE = stringPreferencesKey("ai_cloud_active_profile")
        val AI_NETWORK_MODE = stringPreferencesKey("ai_network_mode")
        val AI_CLEARTEXT_ORIGINS = stringPreferencesKey("ai_cleartext_origins")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            rootPath = p[Keys.ROOT],
            scanOnStart = p[Keys.SCAN_ON_START] ?: true,
            embedOnImport = p[Keys.EMBED_ON_IMPORT] ?: false,
            autoScroll = p[Keys.AUTO_SCROLL] ?: true,
            scrollSpeed = p[Keys.SCROLL_SPEED] ?: 1.0f,
            scriptFontScale = p[Keys.FONT_SCALE] ?: 1.0f,
            themeMode = p[Keys.THEME_MODE] ?: "light",
            skinStyle = p[Keys.SKIN_STYLE] ?: "kiite",
            backgroundImage = p[Keys.BG_IMAGE],
            backgroundPreset = p[Keys.BG_PRESET] ?: "none",
            cardAlpha = p[Keys.CARD_ALPHA] ?: 1.0f,
            backgroundBlur = p[Keys.BG_BLUR] ?: 0.0f,
            seenVersion = p[Keys.SEEN_VERSION],
            downloadDir = p[Keys.DOWNLOAD_DIR],
            immersive = p[Keys.IMMERSIVE] ?: false,
            purchaseAsmrOnly = p[Keys.PURCHASE_ASMR_ONLY] ?: true,
            sortMode = p[Keys.SORT_MODE] ?: "name",
            sortAsc = p[Keys.SORT_ASC] ?: true,
            accentColor = p[Keys.ACCENT_COLOR] ?: "default",
            backgroundDim = p[Keys.BACKGROUND_DIM] ?: 0.70f,
            playbackSpeed = p[Keys.PLAYBACK_SPEED] ?: 1.0f,
            playerLayout = p[Keys.PLAYER_LAYOUT] ?: "new",
            miniBallEnabled = p[Keys.MINI_BALL_ENABLED] ?: true,
            showPlaylist = p[Keys.SHOW_PLAYLIST] ?: true,
            playlistAutoScroll = p[Keys.PLAYLIST_AUTO_SCROLL] ?: true,
            multiAppPlayback = p[Keys.MULTI_APP_PLAYBACK] ?: false,
            lastTrackPath = p[Keys.LAST_TRACK],
            lastPositionMs = p[Keys.LAST_POS] ?: 0L,
            noUpdatePrompt = p[Keys.NO_UPDATE_PROMPT] ?: false,
            playMode = p[Keys.PLAY_MODE] ?: "sequence",
            projectLayout = p[Keys.PROJECT_LAYOUT] ?: "list",
            detailLayout = p[Keys.DETAIL_LAYOUT] ?: "new",
            playQueue = p[Keys.PLAY_QUEUE] ?: "",
            playQueueCurrent = p[Keys.PLAY_QUEUE_CURRENT] ?: "",
            videoGestureGuideSeen = p[Keys.VIDEO_GESTURE_GUIDE] ?: false,
            liveBlur = p[Keys.LIVE_BLUR] ?: true,
            glassTier = p[Keys.GLASS_TIER] ?: "light",
            reduceTransparency = p[Keys.REDUCE_TRANSPARENCY] ?: false,
            simplifiedMotion = p[Keys.SIMPLIFIED_MOTION] ?: false,
        themeFromCover = p[Keys.THEME_FROM_COVER] ?: true,
        lyricLyricsOnly = p[Keys.LYRIC_LYRICS_ONLY] ?: true,
            hideR18 = p[Keys.HIDE_R18] ?: false,
            lyricOverlay = p[Keys.LYRIC_OVERLAY] ?: false,
            lyricScale = p[Keys.LYRIC_SCALE] ?: 1.0f,
            lyricWidth = p[Keys.LYRIC_WIDTH] ?: 240f,
            lyricHeight = p[Keys.LYRIC_HEIGHT] ?: 136f,
            lyricCollapsed = p[Keys.LYRIC_COLLAPSED] ?: false,
            lyricPosX = p[Keys.LYRIC_POS_X] ?: -1,
            lyricPosY = p[Keys.LYRIC_POS_Y] ?: -1,
            sleepFadeMs = p[Keys.SLEEP_FADE_MS] ?: 10_000L,
            eqEnabled = p[Keys.EQ_ENABLED] ?: false,
            eqGains = p[Keys.EQ_GAINS] ?: "",
            eqBass = p[Keys.EQ_BASS] ?: 0,
            eqVirtualizer = p[Keys.EQ_VIRTUALIZER] ?: 0,
            eqLoudness = p[Keys.EQ_LOUDNESS] ?: 0,
            scriptLineHeight = p[Keys.SCRIPT_LINE_HEIGHT] ?: 1.0f,
            scriptFontFamily = p[Keys.SCRIPT_FONT_FAMILY] ?: "default",
            scriptTheme = p[Keys.SCRIPT_THEME] ?: "follow",
            scriptImageParallel = p[Keys.SCRIPT_IMAGE_PARALLEL] ?: false,
            scriptImageSplitRatio = com.kiite.player.core.ParallelLayout.clampRatio(
                p[Keys.SCRIPT_IMAGE_SPLIT] ?: com.kiite.player.core.ParallelLayout.DEFAULT_RATIO,
            ),
            playerStop = ((p[Keys.PLAYER_STOP] ?: 1)).let { if (it == 2) 2 else 1 },
            dailyGoalMinutes = p[Keys.DAILY_GOAL] ?: 30,
            nickname = p[Keys.NICKNAME] ?: "",
            avatarPath = p[Keys.AVATAR_PATH],
            // 走到这一行说明盘已经读完了（`settings` 是 DataStore 的 map 结果），
            // 所以「没有这个 key」= 新安装 / 从没走完引导 = false，不能保留 null。
            // 保留 null 会让 AppRoot 的 `== false` 永远不成立，新安装一辈子不弹。
            onboardingSeen = p[Keys.ONBOARDING_SEEN] ?: false,
            // 老安装没有这个 key：0 = 只见过功能页那版，条款页要补一次
            onboardingVersion = p[Keys.ONBOARDING_VERSION] ?: 0,
            // 没有这个 key 的旧安装 = 0（没看过教程）→ 升级后弹一次新功能教程
            featureTourSeen = p[Keys.FEATURE_TOUR_SEEN] ?: 0,
            displayMode = p[Keys.DISPLAY_MODE] ?: "fusion",
            aiAsrModelId = p[Keys.AI_ASR_MODEL_ID] ?: "sensevoice-small-int8-20240717",
            aiAsrSourceLang = p[Keys.AI_ASR_SOURCE_LANG] ?: "auto",
            aiAsrShowEventTags = p[Keys.AI_ASR_SHOW_EVENT_TAGS] ?: true,
            aiAsrAutoTranslate = p[Keys.AI_ASR_AUTO_TRANSLATE] ?: false,
            aiAsrHotwords = p[Keys.AI_ASR_HOTWORDS] ?: "",
            aiMtStyle = p[Keys.AI_MT_STYLE] ?: "natural",
            aiGlossary = p[Keys.AI_GLOSSARY] ?: "",
            aiTranslateBackend = p[Keys.AI_TRANSLATE_BACKEND] ?: "local",
            aiTranslateTargetLang = p[Keys.AI_TRANSLATE_TARGET_LANG] ?: "zh-CN",
            aiDisplayLanguage = p[Keys.AI_DISPLAY_LANGUAGE] ?: "original",
            aiBilingualTranslatedFirst = p[Keys.AI_BILINGUAL_TRANSLATED_FIRST] ?: true,
            aiAutoSwitchAiScript = p[Keys.AI_AUTO_SWITCH_AI_SCRIPT] ?: true,
            aiCloudActiveProfile = p[Keys.AI_CLOUD_ACTIVE_PROFILE],
            aiNetworkMode = p[Keys.AI_NETWORK_MODE] ?: "secure",
            aiCleartextOrigins = p[Keys.AI_CLEARTEXT_ORIGINS] ?: "",
        )
    }

    suspend fun setRootPath(path: String?) = context.dataStore.edit { p ->
        if (path == null) p.remove(Keys.ROOT) else p[Keys.ROOT] = path
    }

    suspend fun setScanOnStart(value: Boolean) = context.dataStore.edit { it[Keys.SCAN_ON_START] = value }
    suspend fun setEmbedOnImport(value: Boolean) = context.dataStore.edit { it[Keys.EMBED_ON_IMPORT] = value }
    suspend fun setAutoScroll(value: Boolean) = context.dataStore.edit { it[Keys.AUTO_SCROLL] = value }
    suspend fun setScrollSpeed(value: Float) = context.dataStore.edit { it[Keys.SCROLL_SPEED] = value }
    suspend fun setFontScale(value: Float) = context.dataStore.edit { it[Keys.FONT_SCALE] = value }
    suspend fun setThemeMode(value: String) = context.dataStore.edit { it[Keys.THEME_MODE] = value }
    suspend fun setSkinStyle(value: String) = context.dataStore.edit { it[Keys.SKIN_STYLE] = value }
    suspend fun setPlaybackSpeed(value: Float) = context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = value }
    suspend fun setAccentColor(value: String) = context.dataStore.edit { it[Keys.ACCENT_COLOR] = value }
    suspend fun setSeenVersion(value: String) = context.dataStore.edit { it[Keys.SEEN_VERSION] = value }

    suspend fun setNoUpdatePrompt(value: Boolean) = context.dataStore.edit { it[Keys.NO_UPDATE_PROMPT] = value }

    suspend fun setPlayMode(value: String) = context.dataStore.edit { it[Keys.PLAY_MODE] = value }

    suspend fun setProjectLayout(value: String) = context.dataStore.edit { it[Keys.PROJECT_LAYOUT] = value }


    /** 保存播放队列（换行分隔路径 + 当前曲目），下次启动恢复。 */
    suspend fun setPlayQueue(paths: List<String>, current: String?) {
        context.dataStore.edit {
            it[Keys.PLAY_QUEUE] = paths.joinToString("\n")
            it[Keys.PLAY_QUEUE_CURRENT] = current.orEmpty()
        }
    }

    suspend fun setImmersive(value: Boolean) = context.dataStore.edit { it[Keys.IMMERSIVE] = value }
    suspend fun setPurchaseAsmrOnly(value: Boolean) = context.dataStore.edit { it[Keys.PURCHASE_ASMR_ONLY] = value }
    suspend fun setSortMode(value: String) = context.dataStore.edit { it[Keys.SORT_MODE] = value }
    suspend fun setSortAsc(value: Boolean) = context.dataStore.edit { it[Keys.SORT_ASC] = value }

    suspend fun setDownloadDir(value: String?) = context.dataStore.edit { p ->
        if (value == null) p.remove(Keys.DOWNLOAD_DIR) else p[Keys.DOWNLOAD_DIR] = value
    }
    suspend fun setBackgroundDim(value: Float) = context.dataStore.edit { it[Keys.BACKGROUND_DIM] = value }
    suspend fun setShowPlaylist(value: Boolean) = context.dataStore.edit { it[Keys.SHOW_PLAYLIST] = value }
    suspend fun setPlaylistAutoScroll(value: Boolean) = context.dataStore.edit { it[Keys.PLAYLIST_AUTO_SCROLL] = value }
    suspend fun setMultiAppPlayback(value: Boolean) = context.dataStore.edit { it[Keys.MULTI_APP_PLAYBACK] = value }

    suspend fun setBackgroundImage(path: String?) = context.dataStore.edit { p ->
        if (path == null) p.remove(Keys.BG_IMAGE) else p[Keys.BG_IMAGE] = path
    }

    suspend fun setBackgroundPreset(value: String) = context.dataStore.edit { it[Keys.BG_PRESET] = value }
    suspend fun setCardAlpha(value: Float) = context.dataStore.edit { it[Keys.CARD_ALPHA] = value }
    suspend fun setBackgroundBlur(value: Float) = context.dataStore.edit { it[Keys.BG_BLUR] = value }
    suspend fun setPlayerLayout(value: String) = context.dataStore.edit { it[Keys.PLAYER_LAYOUT] = value }
    suspend fun setMiniBallEnabled(value: Boolean) = context.dataStore.edit { it[Keys.MINI_BALL_ENABLED] = value }

    suspend fun saveLastPlayed(path: String?, positionMs: Long) = context.dataStore.edit { p ->
        if (path == null) p.remove(Keys.LAST_TRACK) else p[Keys.LAST_TRACK] = path
        p[Keys.LAST_POS] = positionMs
    }

    suspend fun setVideoGestureGuideSeen(value: Boolean) =
        context.dataStore.edit { it[Keys.VIDEO_GESTURE_GUIDE] = value }

    suspend fun setLiveBlur(value: Boolean) = context.dataStore.edit { it[Keys.LIVE_BLUR] = value }

    suspend fun setGlassTier(value: String) = context.dataStore.edit { it[Keys.GLASS_TIER] = value }

    suspend fun setReduceTransparency(value: Boolean) =
        context.dataStore.edit { it[Keys.REDUCE_TRANSPARENCY] = value }

    suspend fun setSimplifiedMotion(value: Boolean) =
        context.dataStore.edit { it[Keys.SIMPLIFIED_MOTION] = value }

    suspend fun setLyricLyricsOnly(value: Boolean) =
        context.dataStore.edit { it[Keys.LYRIC_LYRICS_ONLY] = value }

    suspend fun setDisplayMode(value: String) =
        context.dataStore.edit { it[Keys.DISPLAY_MODE] = value }

    // ── 字幕与 AI（P1）────────────────────────────────────────────────────
    suspend fun setAiAsrModelId(value: String) = context.dataStore.edit { it[Keys.AI_ASR_MODEL_ID] = value }
    suspend fun setAiAsrSourceLang(value: String) = context.dataStore.edit { it[Keys.AI_ASR_SOURCE_LANG] = value }
    suspend fun setAiAsrShowEventTags(value: Boolean) = context.dataStore.edit { it[Keys.AI_ASR_SHOW_EVENT_TAGS] = value }
    suspend fun setAiAsrAutoTranslate(value: Boolean) = context.dataStore.edit { it[Keys.AI_ASR_AUTO_TRANSLATE] = value }
    suspend fun setAiAsrHotwords(value: String) = context.dataStore.edit { it[Keys.AI_ASR_HOTWORDS] = value }
    suspend fun setAiMtStyle(value: String) = context.dataStore.edit { it[Keys.AI_MT_STYLE] = value }
    suspend fun setAiGlossary(value: String) = context.dataStore.edit { it[Keys.AI_GLOSSARY] = value }
    suspend fun setAiTranslateBackend(value: String) = context.dataStore.edit { it[Keys.AI_TRANSLATE_BACKEND] = value }
    suspend fun setAiTranslateTargetLang(value: String) = context.dataStore.edit { it[Keys.AI_TRANSLATE_TARGET_LANG] = value }
    suspend fun setAiDisplayLanguage(value: String) = context.dataStore.edit { it[Keys.AI_DISPLAY_LANGUAGE] = value }
    suspend fun setAiBilingualTranslatedFirst(value: Boolean) = context.dataStore.edit { it[Keys.AI_BILINGUAL_TRANSLATED_FIRST] = value }
    suspend fun setAiAutoSwitchAiScript(value: Boolean) = context.dataStore.edit { it[Keys.AI_AUTO_SWITCH_AI_SCRIPT] = value }
    suspend fun setAiCloudActiveProfile(value: String?) = context.dataStore.edit { p ->
        if (value == null) p.remove(Keys.AI_CLOUD_ACTIVE_PROFILE) else p[Keys.AI_CLOUD_ACTIVE_PROFILE] = value
    }
    suspend fun setAiNetworkMode(value: String) = context.dataStore.edit { it[Keys.AI_NETWORK_MODE] = value }
    suspend fun setAiCleartextOrigins(value: String) = context.dataStore.edit { it[Keys.AI_CLEARTEXT_ORIGINS] = value }

    suspend fun setThemeFromCover(value: Boolean) =
        context.dataStore.edit { it[Keys.THEME_FROM_COVER] = value }

    suspend fun setHideR18(value: Boolean) = context.dataStore.edit { it[Keys.HIDE_R18] = value }

    suspend fun setLyricOverlay(value: Boolean) = context.dataStore.edit { it[Keys.LYRIC_OVERLAY] = value }

    suspend fun setLyricScale(value: Float) = context.dataStore.edit { it[Keys.LYRIC_SCALE] = value }

    suspend fun setLyricSize(widthDp: Float, heightDp: Float) = context.dataStore.edit {
        it[Keys.LYRIC_WIDTH] = widthDp
        it[Keys.LYRIC_HEIGHT] = heightDp
    }

    suspend fun setLyricCollapsed(value: Boolean) =
        context.dataStore.edit { it[Keys.LYRIC_COLLAPSED] = value }

    /** 台本悬浮窗位置（dp）：拖动松手后写一次，启动时读回来。 */
    suspend fun setLyricPosition(xDp: Int, yDp: Int) = context.dataStore.edit {
        it[Keys.LYRIC_POS_X] = xDp
        it[Keys.LYRIC_POS_Y] = yDp
    }

    suspend fun setSleepFadeMs(value: Long) = context.dataStore.edit { it[Keys.SLEEP_FADE_MS] = value }

    suspend fun setEqEnabled(value: Boolean) = context.dataStore.edit { it[Keys.EQ_ENABLED] = value }
    suspend fun setEqGains(value: String) = context.dataStore.edit { it[Keys.EQ_GAINS] = value }
    suspend fun setEqBass(value: Int) = context.dataStore.edit { it[Keys.EQ_BASS] = value }
    suspend fun setEqVirtualizer(value: Int) = context.dataStore.edit { it[Keys.EQ_VIRTUALIZER] = value }
    suspend fun setEqLoudness(value: Int) = context.dataStore.edit { it[Keys.EQ_LOUDNESS] = value }

    suspend fun setScriptLineHeight(value: Float) = context.dataStore.edit { it[Keys.SCRIPT_LINE_HEIGHT] = value }
    suspend fun setScriptFontFamily(value: String) = context.dataStore.edit { it[Keys.SCRIPT_FONT_FAMILY] = value }
    suspend fun setScriptTheme(value: String) = context.dataStore.edit { it[Keys.SCRIPT_THEME] = value }

    suspend fun setScriptImageParallel(value: Boolean) =
        context.dataStore.edit { it[Keys.SCRIPT_IMAGE_PARALLEL] = value }

    suspend fun setScriptImageSplitRatio(value: Float) = context.dataStore.edit {
        it[Keys.SCRIPT_IMAGE_SPLIT] = com.kiite.player.core.ParallelLayout.clampRatio(value)
    }

    /** 记录播放页退出时的落点（1 半屏 / 2 全屏），点迷你条时按它还原。 */
    suspend fun setPlayerStop(value: Int) =
        context.dataStore.edit { it[Keys.PLAYER_STOP] = if (value == 2) 2 else 1 }

    suspend fun setDailyGoalMinutes(value: Int) =
        context.dataStore.edit { it[Keys.DAILY_GOAL] = value.coerceIn(5, 720) }

    suspend fun setNickname(value: String) =
        context.dataStore.edit { it[Keys.NICKNAME] = value.trim().take(24) }

    suspend fun setAvatarPath(value: String?) = context.dataStore.edit { p ->
        if (value == null) p.remove(Keys.AVATAR_PATH) else p[Keys.AVATAR_PATH] = value
    }

    /**
     * 走完首启引导：记「看过」+「看到哪一版」。
     *
     * 一次写盘而不是两次：中间态（看过但版本还是 0）会让下一帧的判断又认为
     * 「条款页没补」，引导关掉之后立刻又弹回来。
     */
    suspend fun setOnboardingDone(version: Int, tourVersion: Int = 0) = context.dataStore.edit {
        it[Keys.ONBOARDING_SEEN] = true
        it[Keys.ONBOARDING_VERSION] = version
        // 首启引导里的功能页已经讲过能力：新装用户顺手把教程记成已看，不重复打扰
        if (tourVersion > 0) {
            it[Keys.FEATURE_TOUR_SEEN] = maxOf(it[Keys.FEATURE_TOUR_SEEN] ?: 0, tourVersion)
        }
    }

    /** 更新后的新功能教程走完：记下已看到哪一版（与首启引导分开记）。 */
    suspend fun setFeatureTourDone(version: Int) = context.dataStore.edit {
        it[Keys.FEATURE_TOUR_SEEN] = maxOf(it[Keys.FEATURE_TOUR_SEEN] ?: 0, version)
    }

    /**
     * 备份恢复用：把一整份 [AppSettings] 写回 DataStore。
     * 逐键覆盖，没写入的键会保留原值 —— 老备份缺新字段时不会把新功能清掉。
     */
    suspend fun overwriteAll(value: AppSettings) = context.dataStore.edit { p ->
        value.rootPath?.let { p[Keys.ROOT] = it } ?: p.remove(Keys.ROOT)
        p[Keys.SCAN_ON_START] = value.scanOnStart
        p[Keys.EMBED_ON_IMPORT] = value.embedOnImport
        p[Keys.AUTO_SCROLL] = value.autoScroll
        p[Keys.SCROLL_SPEED] = value.scrollSpeed
        p[Keys.FONT_SCALE] = value.scriptFontScale
        p[Keys.THEME_MODE] = value.themeMode
        p[Keys.SKIN_STYLE] = value.skinStyle
        value.backgroundImage?.let { p[Keys.BG_IMAGE] = it } ?: p.remove(Keys.BG_IMAGE)
        p[Keys.BG_PRESET] = value.backgroundPreset
        p[Keys.CARD_ALPHA] = value.cardAlpha
        p[Keys.BG_BLUR] = value.backgroundBlur
        value.seenVersion?.let { p[Keys.SEEN_VERSION] = it } ?: p.remove(Keys.SEEN_VERSION)
        value.downloadDir?.let { p[Keys.DOWNLOAD_DIR] = it } ?: p.remove(Keys.DOWNLOAD_DIR)
        p[Keys.IMMERSIVE] = value.immersive
        p[Keys.PURCHASE_ASMR_ONLY] = value.purchaseAsmrOnly
        p[Keys.SORT_MODE] = value.sortMode
        p[Keys.SORT_ASC] = value.sortAsc
        p[Keys.ACCENT_COLOR] = value.accentColor
        p[Keys.BACKGROUND_DIM] = value.backgroundDim
        p[Keys.PLAYBACK_SPEED] = value.playbackSpeed
        p[Keys.PLAYER_LAYOUT] = value.playerLayout
        p[Keys.MINI_BALL_ENABLED] = value.miniBallEnabled
        p[Keys.SHOW_PLAYLIST] = value.showPlaylist
        p[Keys.PLAYLIST_AUTO_SCROLL] = value.playlistAutoScroll
        p[Keys.MULTI_APP_PLAYBACK] = value.multiAppPlayback
        value.lastTrackPath?.let { p[Keys.LAST_TRACK] = it } ?: p.remove(Keys.LAST_TRACK)
        p[Keys.LAST_POS] = value.lastPositionMs
        p[Keys.NO_UPDATE_PROMPT] = value.noUpdatePrompt
        p[Keys.PLAY_MODE] = value.playMode
        p[Keys.PROJECT_LAYOUT] = value.projectLayout
        p[Keys.DETAIL_LAYOUT] = value.detailLayout
        p[Keys.PLAY_QUEUE] = value.playQueue
        p[Keys.PLAY_QUEUE_CURRENT] = value.playQueueCurrent
        p[Keys.VIDEO_GESTURE_GUIDE] = value.videoGestureGuideSeen
        p[Keys.LIVE_BLUR] = value.liveBlur
        p[Keys.GLASS_TIER] = value.glassTier
        p[Keys.REDUCE_TRANSPARENCY] = value.reduceTransparency
        p[Keys.SIMPLIFIED_MOTION] = value.simplifiedMotion
        p[Keys.THEME_FROM_COVER] = value.themeFromCover
        p[Keys.LYRIC_LYRICS_ONLY] = value.lyricLyricsOnly
        p[Keys.HIDE_R18] = value.hideR18
        p[Keys.LYRIC_OVERLAY] = value.lyricOverlay
        p[Keys.LYRIC_SCALE] = value.lyricScale
        p[Keys.LYRIC_WIDTH] = value.lyricWidth
        p[Keys.LYRIC_HEIGHT] = value.lyricHeight
        p[Keys.LYRIC_COLLAPSED] = value.lyricCollapsed
        p[Keys.LYRIC_POS_X] = value.lyricPosX
        p[Keys.LYRIC_POS_Y] = value.lyricPosY
        p[Keys.SLEEP_FADE_MS] = value.sleepFadeMs
        p[Keys.EQ_ENABLED] = value.eqEnabled
        p[Keys.EQ_GAINS] = value.eqGains
        p[Keys.EQ_BASS] = value.eqBass
        p[Keys.EQ_VIRTUALIZER] = value.eqVirtualizer
        p[Keys.EQ_LOUDNESS] = value.eqLoudness
        p[Keys.SCRIPT_LINE_HEIGHT] = value.scriptLineHeight
        p[Keys.SCRIPT_FONT_FAMILY] = value.scriptFontFamily
        p[Keys.SCRIPT_THEME] = value.scriptTheme
        p[Keys.SCRIPT_IMAGE_PARALLEL] = value.scriptImageParallel
        p[Keys.SCRIPT_IMAGE_SPLIT] = com.kiite.player.core.ParallelLayout.clampRatio(value.scriptImageSplitRatio)
        p[Keys.PLAYER_STOP] = if (value.playerStop == 2) 2 else 1
        p[Keys.DAILY_GOAL] = value.dailyGoalMinutes.coerceIn(5, 720)
        p[Keys.NICKNAME] = value.nickname.trim().take(24)
        value.avatarPath?.let { p[Keys.AVATAR_PATH] = it } ?: p.remove(Keys.AVATAR_PATH)
        // 老备份里没有这一项：缺省当成「已经看过」，别让恢复备份的人又被引导一次
        p[Keys.ONBOARDING_SEEN] = value.onboardingSeen ?: true
        // 版本跟着一起恢复：老备份没有版本 → 0，含义是「这份数据从没走过带条款的引导」，
        // 下次启动会走完整流程（见 core/onboardingTrigger）。别把 0 当成「已同意」。
        p[Keys.ONBOARDING_VERSION] = value.onboardingVersion
        // 新功能教程：老备份里没有这个字段（解码为 0），不能因此让恢复备份的人重看教程；
        // 取当前值与备份值的较大者。
        p[Keys.FEATURE_TOUR_SEEN] = maxOf(p[Keys.FEATURE_TOUR_SEEN] ?: 0, value.featureTourSeen)
        p[Keys.AI_ASR_MODEL_ID] = value.aiAsrModelId
        p[Keys.AI_ASR_SOURCE_LANG] = value.aiAsrSourceLang
        p[Keys.AI_ASR_SHOW_EVENT_TAGS] = value.aiAsrShowEventTags
        p[Keys.AI_ASR_AUTO_TRANSLATE] = value.aiAsrAutoTranslate
        p[Keys.AI_ASR_HOTWORDS] = value.aiAsrHotwords
        p[Keys.AI_MT_STYLE] = value.aiMtStyle
        p[Keys.AI_GLOSSARY] = value.aiGlossary
        p[Keys.AI_TRANSLATE_BACKEND] = value.aiTranslateBackend
        p[Keys.AI_TRANSLATE_TARGET_LANG] = value.aiTranslateTargetLang
        p[Keys.AI_DISPLAY_LANGUAGE] = value.aiDisplayLanguage
        p[Keys.AI_BILINGUAL_TRANSLATED_FIRST] = value.aiBilingualTranslatedFirst
        p[Keys.AI_AUTO_SWITCH_AI_SCRIPT] = value.aiAutoSwitchAiScript
        value.aiCloudActiveProfile?.let { p[Keys.AI_CLOUD_ACTIVE_PROFILE] = it } ?: p.remove(Keys.AI_CLOUD_ACTIVE_PROFILE)
        p[Keys.AI_NETWORK_MODE] = value.aiNetworkMode
        p[Keys.AI_CLEARTEXT_ORIGINS] = value.aiCleartextOrigins
    }
}
