package com.kiite.player.core

import java.util.Locale

/** 设置搜索里跳转用的分组（与 SettingsScreen.SettingsGroup 一一对应）。 */
enum class SettingsSearchGroup(val label: String) {
    HOME("设置"),
    GENERAL("通用"),
    TOOLS("工具"),
    DATA("数据"),
    PLAYBACK("播放"),
    LEGAL("关于与法律"),
    OTHER("其他"),
}

/** 设置搜索里跳转用的子页（与 SettingsScreen.SettingsPage 一一对应）。 */
enum class SettingsSearchPage(val label: String) {
    PROFILE("个人资料"),
    APPEARANCE("外观与皮肤"),
    LIBRARY("曲库与扫描"),
    SCRIPT("台本与音频"),
    AI("字幕与 AI"),
    PLAYBACK("播放与列表"),
    DOWNLOADS("下载管理"),
    COMPAT("系统兼容与权限"),
    BACKUP("备份与恢复"),
    TRANSFER("一键换机"),
    DEBUG("调试日志"),
    ABOUT("关于"),
    DONATE("捐赠支持"),
    TERMS("使用须知"),
    DISCLAIMER("免责声明"),
}

/** 设置页内可滚动高亮的锚点 id，UI 注册与索引测试共用同一份常量避免漂移。 */
object SettingsAnchors {
    const val PROFILE_KIKOERU = "profile-kikoeru"
    const val PROFILE_DLSITE = "profile-dlsite"
    const val DARK = "appearance-dark"
    const val SKIN = "appearance-skin"
    const val ACCENT = "appearance-accent"
    const val BG = "appearance-bg"
    const val GLASS = "appearance-glass"
    const val LIBRARY_ROOT = "library-root"
    const val LIBRARY_CONTENT = "library-content"
    const val SCRIPT_READING = "script-reading"
    const val SCRIPT_EMBED = "script-embed"
    const val SCRIPT_OVERLAY = "script-overlay"
    const val PLAYBACK_UI = "playback-ui"
    const val PLAYBACK_MINI = "playback-mini"
    const val PLAYBACK_LIST = "playback-list"
    const val PLAYBACK_MULTI = "playback-multi"
    const val PLAYBACK_EQ = "playback-eq"
    const val TOOLS_REPORT = "tools-script-report"
    const val TOOLS_AUDIT = "tools-audit"
    const val DATA_BOOKMARKS = "data-bookmarks"
    const val OTHER_CACHE = "other-clear-cache"
}

data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val group: SettingsSearchGroup,
    val page: SettingsSearchPage? = null,
    val anchor: String? = null,
    val keywords: List<String> = emptyList(),
) {
    val breadcrumb: String
        get() = when {
            page == null -> group.label
            group == SettingsSearchGroup.HOME -> page.label
            else -> group.label + " › " + page.label
        }
}

/** 设置功能索引：子页、分组行项目与页内常用设置项，与页面声明保持一处维护。 */
object SettingsSearchIndex {

    val entries: List<SettingsSearchEntry> = listOf(
        SettingsSearchEntry(
            "page-profile", "个人资料", SettingsSearchGroup.HOME, SettingsSearchPage.PROFILE,
            keywords = listOf("昵称", "头像", "账号", "个人资料"),
        ),
        SettingsSearchEntry(
            "page-appearance", "外观与皮肤", SettingsSearchGroup.GENERAL, SettingsSearchPage.APPEARANCE,
            keywords = listOf("外观", "皮肤", "主题", "配色", "背景", "深色", "黑夜", "夜间", "暗", "暗色", "dark", "玻璃", "毛玻璃", "动效"),
        ),
        SettingsSearchEntry(
            "page-library", "曲库与扫描", SettingsSearchGroup.GENERAL, SettingsSearchPage.LIBRARY,
            keywords = listOf("曲库", "扫描", "根目录", "文件夹", "目录", "压缩包", "隐藏", "r18", "成人", "内容显示"),
        ),
        SettingsSearchEntry(
            "page-script", "台本与音频", SettingsSearchGroup.GENERAL, SettingsSearchPage.SCRIPT,
            keywords = listOf("台本", "音频", "匹配", "阅读", "自动跟随", "图文并行", "悬浮窗", "歌词"),
        ),
        SettingsSearchEntry(
            "page-ai-subtitle", "字幕与 AI", SettingsSearchGroup.GENERAL, SettingsSearchPage.AI,
            keywords = listOf("字幕", "识别", "翻译", "asr", "ai 字幕", "ai字幕", "模型", "云端", "api", "语音识别", "hy-mt3", "sensevoice", "下载模型", "本地翻译", "局域网", "ollama"),
        ),
        SettingsSearchEntry(
            "action-script-report", "台本匹配报告", SettingsSearchGroup.TOOLS,
            anchor = SettingsAnchors.TOOLS_REPORT,
            keywords = listOf("台本", "匹配", "缺台本", "报告"),
        ),
        SettingsSearchEntry(
            "action-audit", "作品体检", SettingsSearchGroup.TOOLS,
            anchor = SettingsAnchors.TOOLS_AUDIT,
            keywords = listOf("体检", "空作品", "可疑小文件", "重复检测"),
        ),
        SettingsSearchEntry(
            "page-downloads", "下载管理", SettingsSearchGroup.DATA, SettingsSearchPage.DOWNLOADS,
            keywords = listOf("下载", "任务", "解压", "入库", "下载目录", "保存位置"),
        ),
        SettingsSearchEntry(
            "page-backup", "备份与恢复", SettingsSearchGroup.DATA, SettingsSearchPage.BACKUP,
            keywords = listOf("备份", "恢复", "导出", "导入", "设置"),
        ),
        SettingsSearchEntry(
            "page-transfer", "一键换机", SettingsSearchGroup.DATA, SettingsSearchPage.TRANSFER,
            keywords = listOf("换机", "数据迁移", "旧手机", "新手机"),
        ),
        SettingsSearchEntry(
            "action-bookmarks", "书签与历史", SettingsSearchGroup.DATA,
            anchor = SettingsAnchors.DATA_BOOKMARKS,
            keywords = listOf("书签", "历史", "播放进度"),
        ),
        SettingsSearchEntry(
            "page-playback", "播放与列表", SettingsSearchGroup.PLAYBACK, SettingsSearchPage.PLAYBACK,
            keywords = listOf("播放", "列表", "队列", "布局", "音效", "eq", "均衡器", "增强", "倍速", "音量"),
        ),
        SettingsSearchEntry(
            "page-compat", "系统兼容与权限", SettingsSearchGroup.PLAYBACK, SettingsSearchPage.COMPAT,
            keywords = listOf("权限", "通知", "省电", "悬浮窗", "兼容", "电池", "系统设置"),
        ),
        SettingsSearchEntry(
            "page-terms", "使用须知", SettingsSearchGroup.LEGAL, SettingsSearchPage.TERMS,
            keywords = listOf("条款", "协议", "使用须知", "法律"),
        ),
        SettingsSearchEntry(
            "page-disclaimer", "免责声明", SettingsSearchGroup.LEGAL, SettingsSearchPage.DISCLAIMER,
            keywords = listOf("免责", "版权", "责任", "法律"),
        ),
        SettingsSearchEntry(
            "action-clear-cache", "清理缓存", SettingsSearchGroup.OTHER,
            anchor = SettingsAnchors.OTHER_CACHE,
            keywords = listOf("缓存", "清理", "空间", "cache"),
        ),
        SettingsSearchEntry(
            "page-debug", "调试日志", SettingsSearchGroup.OTHER, SettingsSearchPage.DEBUG,
            keywords = listOf("调试", "日志", "bug", "log"),
        ),
        SettingsSearchEntry(
            "page-donate", "捐赠支持", SettingsSearchGroup.OTHER, SettingsSearchPage.DONATE,
            keywords = listOf("捐赠", "支持", "作者", "感谢", "鸣谢", "感谢名单", "外卖被绑架"),
        ),
        SettingsSearchEntry(
            "page-about", "关于", SettingsSearchGroup.OTHER, SettingsSearchPage.ABOUT,
            keywords = listOf("关于", "版本", "更新", "功能介绍", "感谢", "鸣谢", "感谢名单", "外卖被绑架"),
        ),
        SettingsSearchEntry(
            "appearance-dark", "深色 / 黑夜模式", SettingsSearchGroup.GENERAL, SettingsSearchPage.APPEARANCE,
            anchor = SettingsAnchors.DARK,
            keywords = listOf("深色", "黑夜", "夜间", "暗", "暗色", "dark", "浅色", "跟随系统", "主题", "mode"),
        ),
        SettingsSearchEntry(
            "appearance-skin", "配色皮肤", SettingsSearchGroup.GENERAL, SettingsSearchPage.APPEARANCE,
            anchor = SettingsAnchors.SKIN,
            keywords = listOf("皮肤", "配色", "风格", "skin"),
        ),
        SettingsSearchEntry(
            "appearance-accent", "主题色（强调色）", SettingsSearchGroup.GENERAL, SettingsSearchPage.APPEARANCE,
            anchor = SettingsAnchors.ACCENT,
            keywords = listOf("主题色", "强调色", "主色", "颜色", "accent"),
        ),
        SettingsSearchEntry(
            "appearance-bg", "背景", SettingsSearchGroup.GENERAL, SettingsSearchPage.APPEARANCE,
            anchor = SettingsAnchors.BG,
            keywords = listOf("背景", "壁纸", "背景图", "背景预设", "遮罩"),
        ),
        SettingsSearchEntry(
            "appearance-glass", "实时毛玻璃与液态玻璃", SettingsSearchGroup.GENERAL, SettingsSearchPage.APPEARANCE,
            anchor = SettingsAnchors.GLASS,
            keywords = listOf("毛玻璃", "玻璃", "液态玻璃", "模糊", "透明", "减少透明", "动效", "简化动效"),
        ),
        SettingsSearchEntry(
            "library-root", "根目录与启动扫描", SettingsSearchGroup.GENERAL, SettingsSearchPage.LIBRARY,
            anchor = SettingsAnchors.LIBRARY_ROOT,
            keywords = listOf("根目录", "目录", "选择目录", "启动时自动扫描", "自动扫描", "重新扫描"),
        ),
        SettingsSearchEntry(
            "library-content", "隐藏 R18 与内容显示", SettingsSearchGroup.GENERAL, SettingsSearchPage.LIBRARY,
            anchor = SettingsAnchors.LIBRARY_CONTENT,
            keywords = listOf("隐藏 r18", "r18", "成人向", "成人", "内容显示", "过滤"),
        ),
        SettingsSearchEntry(
            "script-reading", "台本阅读体验", SettingsSearchGroup.GENERAL, SettingsSearchPage.SCRIPT,
            anchor = SettingsAnchors.SCRIPT_READING,
            keywords = listOf("台本自动跟随", "自动跟随", "图文并行", "阅读", "字号", "行距", "字体", "主题"),
        ),
        SettingsSearchEntry(
            "script-embed", "写入标签与自动写入", SettingsSearchGroup.GENERAL, SettingsSearchPage.SCRIPT,
            anchor = SettingsAnchors.SCRIPT_EMBED,
            keywords = listOf("写入标签", "内嵌标签", "自动写入", "恢复原始音频", "备份原文件", "uslt", "id3"),
        ),
        SettingsSearchEntry(
            "script-overlay", "台本悬浮窗（桌面歌词）", SettingsSearchGroup.GENERAL, SettingsSearchPage.SCRIPT,
            anchor = SettingsAnchors.SCRIPT_OVERLAY,
            keywords = listOf("桌面歌词", "悬浮窗", "歌词", "台本悬浮窗"),
        ),
        SettingsSearchEntry(
            "playback-ui", "界面风格", SettingsSearchGroup.PLAYBACK, SettingsSearchPage.PLAYBACK,
            anchor = SettingsAnchors.PLAYBACK_UI,
            keywords = listOf("界面风格", "播放页布局", "紧凑", "大封面", "全页大图"),
        ),
        SettingsSearchEntry(
            "playback-mini", "迷你播放器与迷你球", SettingsSearchGroup.PLAYBACK, SettingsSearchPage.PLAYBACK,
            anchor = SettingsAnchors.PLAYBACK_MINI,
            keywords = listOf("迷你播放器", "迷你球", "迷你条", "悬浮球", "收起", "自动收成迷你球"),
        ),
        SettingsSearchEntry(
            "playback-list", "播放列表", SettingsSearchGroup.PLAYBACK, SettingsSearchPage.PLAYBACK,
            anchor = SettingsAnchors.PLAYBACK_LIST,
            keywords = listOf("播放列表", "默认显示", "自动跟随", "队列"),
        ),
        SettingsSearchEntry(
            "playback-multi", "多应用音频", SettingsSearchGroup.PLAYBACK, SettingsSearchPage.PLAYBACK,
            anchor = SettingsAnchors.PLAYBACK_MULTI,
            keywords = listOf("多应用", "同时播放", "音频焦点", "互不打断"),
        ),
        SettingsSearchEntry(
            "playback-eq", "音效（EQ 与增强）", SettingsSearchGroup.PLAYBACK, SettingsSearchPage.PLAYBACK,
            anchor = SettingsAnchors.PLAYBACK_EQ,
            keywords = listOf("音效", "eq", "均衡器", "低音", "环绕", "响度", "增强"),
        ),
        SettingsSearchEntry(
            "profile-kikoeru", "kikoeru（asmr.one）账号", SettingsSearchGroup.HOME, SettingsSearchPage.PROFILE,
            anchor = SettingsAnchors.PROFILE_KIKOERU,
            keywords = listOf("kikoeru", "kkr", "kikor", "asmr.one", "asmrone", "asmr", "账号", "登录", "收藏", "歌单", "同步", "退出登录", "喜欢"),
        ),
        SettingsSearchEntry(
            "profile-dlsite", "DLsite 账号与下载", SettingsSearchGroup.HOME, SettingsSearchPage.PROFILE,
            anchor = SettingsAnchors.PROFILE_DLSITE,
            keywords = listOf("dlsite", "dl", "账号", "登录", "已购", "下载", "收藏"),
        ),
    )

    private val indexById: Map<String, SettingsSearchEntry> = entries.associateBy { it.id }

    fun entry(id: String): SettingsSearchEntry? = indexById[id]

    /** 归一化：小写、全角转半角、去掉空白与常见标点。 */
    fun normalize(input: String): String {
        val sb = StringBuilder()
        for (ch in input.lowercase(Locale.ROOT)) {
            val c = when {
                ch == '\u3000' -> ' '
                ch.code in 0xFF01..0xFF5E -> (ch.code - 0xFEE0).toChar()
                else -> ch
            }
            if (!c.isWhitespace() && c !in "，。、；：！？,.;:!?-_/\\()（）[]【】\"'“”‘’`~·|") sb.append(c)
        }
        return sb.toString()
    }

    fun search(query: String, limit: Int = 20): List<SettingsSearchEntry> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        return entries.mapIndexedNotNull { index, entry ->
            score(q, entry)?.let { Triple(it, index, entry) }
        }
            .sortedWith(compareByDescending<Triple<Int, Int, SettingsSearchEntry>> { it.first }.thenBy { it.second })
            .take(limit)
            .map { it.third }
    }

    private fun score(q: String, entry: SettingsSearchEntry): Int? {
        val title = normalize(entry.title)
        val keywords = entry.keywords.map(::normalize).filter { it.isNotEmpty() }
        val haystacks = listOf(title) + keywords
        var best: Int? = null
        fun consider(value: Int) {
            if (best == null || value > best!!) best = value
        }

        when {
            title == q -> consider(1000)
            title.startsWith(q) -> consider(850 - (title.length - q.length).coerceAtMost(50))
            title.contains(q) -> consider(700 - (title.indexOf(q)).coerceAtMost(50))
        }
        keywords.forEach { k ->
            when {
                k == q -> consider(900)
                k.startsWith(q) -> consider(750 - (k.length - q.length).coerceAtMost(50))
                k.contains(q) -> consider(600 - k.indexOf(q).coerceAtMost(50))
            }
        }
        // 多关键词全部命中
        if (haystacks.any { it.contains(q) }) consider(500)
        // 子序列模糊（如 kkr -> kikoeru）
        if (haystacks.any { isSubsequence(q, it) }) consider(320)
        // 编辑距离容错：短词允许 1，长词允许 2
        haystacks.forEach { hay ->
            val maxDist = if (hay.length <= 4) 1 else 2
            val dist = editDistance(q, hay)
            if (dist <= maxDist) consider(240 - dist * 20)
        }
        return best
    }

    private fun isSubsequence(query: String, text: String): Boolean {
        var i = 0
        for (c in text) {
            if (i < query.length && query[i] == c) i++
        }
        return i == query.length
    }

    private fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            prev.indices.forEach { prev[it] = cur[it] }
        }
        return prev[b.length]
    }
}
