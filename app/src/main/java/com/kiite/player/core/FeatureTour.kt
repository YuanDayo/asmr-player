package com.kiite.player.core

/**
 * 更新后的「新功能演示教程」一步。
 *
 * 纯数据（不依赖 Compose）：步骤内容、版本号与触发判断都能被单测钉住；
 * 图标与配色由 UI 层按 [id] 映射，避免 core 依赖 androidx。
 */
data class FeatureTourStep(
    /** 稳定标识：UI 层据此挑图标，测试据此查重。 */
    val id: String,
    /** 顶部小标签（两到六个字的主题词）。 */
    val tag: String,
    val title: String,
    val body: String,
    /** 两到三条要点，展示在正文下方；可以为空。 */
    val tips: List<String>,
)

/**
 * 新功能教程的内容版本。
 *
 * 只有出现**用户能感知的重要新功能或界面变动**时才 +1：
 * 老用户（或刚从旧版本升上来的用户）的 `featureTourSeen` 小于本值 → 自动弹一次教程；
 * 新安装用户刚看完首启引导，首启完成时直接把本值记成已看，不再重复打扰。
 */
const val FEATURE_TOUR_VERSION = 2

/**
 * 这一阶段值得单独讲给用户的变化（云端发现、全局搜索、播放页与下载等更新）。
 *
 * 改这里时同步调 [FEATURE_TOUR_VERSION]；新步骤放最前，用户先看最近的变化。
 */
val FEATURE_TOUR_STEPS: List<FeatureTourStep> = listOf(
    FeatureTourStep(
        id = "discover",
        tag = "云端发现",
        title = "云端作品，一页浏览",
        body = "新增独立的云端发现页：双列封面墙浏览 DLsite 与 kikoeru 作品，来源、排序与筛选都收在弹层里，顶部搜索框随时可用。",
        tips = listOf(
            "点封面卡直接看详情，下载与收藏入口都在详情页",
            "搜索支持作品名、社团、声优与 RJ 编号",
        ),
    ),
    FeatureTourStep(
        id = "search",
        tag = "全局搜索",
        title = "侧边栏搜作品，也搜设置",
        body = "从左侧栏打开搜索框，就能同时搜到本地与云端作品、以及设置里的各项功能；结果太多时只显示摘要，点开再看全部。",
        tips = listOf(
            "设置页内也能直接搜索，点结果跳到对应分组并高亮",
            "首页、作品页与搜索页可按本地 / 在线 / 融合切换显示",
        ),
    ),
    FeatureTourStep(
        id = "player",
        tag = "播放页",
        title = "半屏到大封面，跟手连续放大",
        body = "在播放页卡片上滑即可连续放大为大封面，下滑缩回半屏；封面下方是台本预览卡，当前播放的那一句会放大高亮。",
        tips = listOf(
            "点台本预览卡放大为台本全文，可看插图、切换字号与书签",
            "播放列表改为底部弹层，拖右侧把手即可调整顺序",
        ),
    ),
    FeatureTourStep(
        id = "backup",
        tag = "备份与恢复",
        title = "备份带清单，恢复先预览",
        body = "导出的备份会记录每个数据文件的大小与校验值，内容损坏会被拦下；导入时先展示来源、目标目录、覆盖范围与兼容性，确认后才写入。",
        tips = listOf(
            "默认「合并恢复」只补缺失的数据文件，不动本机设置与头像；要带设置需单独勾选「恢复设置与头像」",
            "DLsite 登录状态默认不进备份，导出与恢复都要单独勾选才带",
        ),
    ),
    FeatureTourStep(
        id = "relocate",
        tag = "路径重定位",
        title = "作品改名、曲库搬家，记录自动跟上",
        body = "重新扫描后，应用会按作品编号、文件夹名与同名唯一匹配，把历史、书签和续播进度里的旧路径换到新位置。",
        tips = listOf(
            "有歧义或匹配不到时不乱改，旧记录保留，不会删除任何数据",
            "换机直传会逐个文件核对校验值，不一致的文件不会覆盖新机原文件",
        ),
    ),
    FeatureTourStep(
        id = "script",
        tag = "台本阅读",
        title = "台本记得你读到哪，图文可并排看",
        body = "重新打开台本会自动回到上次读到的位置；台本与插图支持同屏分栏，拖动分隔条即可调整比例。",
        tips = listOf(
            "时间轴校准支持单句微调、整体偏移，也能复制到其他集",
            "扫描到的台本自动匹配到对应音轨，可逐句高亮跟读",
        ),
    ),
    FeatureTourStep(
        id = "download",
        tag = "下载与更新",
        title = "下载任务一眼看清，压缩包直接入库",
        body = "下载任务卡片显示进度、状态与剩余操作：暂停、继续、取消、重试与移除都在卡片上；压缩包下载完可直接解压入库，重名自动另存。",
        tips = listOf(
            "云端页的下载任务可直接管理，下载管理里能改保存位置",
            "应用内更新会校验 SHA-256，通过后才允许安装",
        ),
    ),
    FeatureTourStep(
        id = "donate",
        tag = "关于与支持",
        title = "新外观、读屏更完整与捐赠入口",
        body = "设置里新增「捐赠支持」页；图标按钮与图片补全了读屏描述，浅色、深色与大字体下的界面预览也更完整。",
        tips = listOf(
            "捐赠完全自愿，不解锁任何功能，也不影响正常使用",
            "这份教程可在「设置 → 关于 → 功能介绍与教程」随时重看",
        ),
    ),
)

/** 新功能教程的触发结果。 */
enum class FeatureTourTrigger {
    /** 不弹：首启引导还没走完 / 已看过当前版本 / 盘还没读到。 */
    NONE,

    /** 弹一次新功能教程。 */
    SHOW,
}

/**
 * 「更新后要不要弹新功能教程」的唯一判断（与 `onboardingTrigger` 同一套思路）。
 *
 * 几个容易写错的组合：
 *  - `onboardingSeen == null`：DataStore 还没读完，此时绝不能弹；
 *  - `onboardingSeen != true` 或首启引导内容版本没跟上：新装 / 旧版只补条款阶段，
 *    先让用户走完引导与条款，别叠教程；
 *  - `tourSeenVersion >= currentTourVersion`：看过了（含降级安装 / 备份来自更新版本）→ 不弹；
 *  - 新装用户走完引导时会把 `tourSeenVersion` 记成当前版本，所以不会出现「刚看完引导又看教程」。
 */
fun featureTourTrigger(
    onboardingSeen: Boolean?,
    onboardingVersion: Int,
    requiredOnboardingVersion: Int,
    tourSeenVersion: Int,
    currentTourVersion: Int,
): FeatureTourTrigger = when {
    onboardingSeen != true -> FeatureTourTrigger.NONE
    onboardingVersion < requiredOnboardingVersion -> FeatureTourTrigger.NONE
    tourSeenVersion >= currentTourVersion -> FeatureTourTrigger.NONE
    tourSeenVersion < 0 -> FeatureTourTrigger.NONE
    else -> FeatureTourTrigger.SHOW
}
