package com.kiite.player.data

/**
 * 统一用户数据资产清单（A2）：
 * JSON 备份（[BackupStore.AppDataAssets]）与一键换机（[com.kiite.player.transfer.TransferEngine]）
 * 的白名单都从这里的 [ASSETS] 派生，新增数据文件只需登记一处。
 *
 * 路径均相对 `filesDir`；以 `/` 结尾表示目录型资产（其下文件按前缀匹配）。
 */
object UserDataAssets {

    enum class Kind { SETTINGS, PURCHASES, WORKS, APP_DATA, BINARY }

    data class Asset(
        val path: String,
        val label: String,
        val kind: Kind,
        /** JSON 备份是否包含。 */
        val backup: Boolean,
        /** 一键换机是否包含。 */
        val transfer: Boolean,
        /** 是否属于登录凭证。 */
        val credential: Boolean = false,
        /** 恢复 / 接收后是否需要重写文件内的绝对路径。 */
        val needsPathRewrite: Boolean = false,
    ) {
        val isDirectory: Boolean get() = path.endsWith("/")
    }

    private fun text(path: String, label: String, rewrite: Boolean = false) = Asset(
        path = path,
        label = label,
        kind = Kind.APP_DATA,
        backup = true,
        transfer = true,
        needsPathRewrite = rewrite,
    )

    private fun bin(path: String, label: String) = Asset(
        path = path,
        label = label,
        kind = Kind.BINARY,
        backup = true,
        transfer = true,
    )

    val ASSETS: List<Asset> = listOf(
        text("history.json", "播放历史"),
        text("bookmarks.json", "书签"),
        text("progress.json", "续播进度"),
        text("reading_positions.json", "台本阅读位置"),
        text("ratings.txt", "作品分级"),
        text("tags.json", "自定义标签"),
        text("work-meta.json", "作品标题与简介"),
        text("script_calibration.json", "台本校准"),
        text("script_relation_anchors.json", "台本文件锚点", rewrite = true),
        text("manual-links.json", "手动指定台本", rewrite = true),
        text("hidden-projects.json", "隐藏作品"),
        text("ignored-script-tracks.json", "忽略的台本提醒"),
        text("custom-covers.json", "自定义封面映射", rewrite = true),
        text("search_history.json", "搜索历史"),
        text("smart-collections.json", "智能集合"),
        text("dlsite-works.json", "DLsite 元数据缓存"),
        text("dlsite-title-links.json", "DLsite 标题识别映射"),
        text("downloaded-codes.txt", "已下载编号"),
        text("download_tasks.json", "下载任务", rewrite = true),
        text("cloud-local-favorites.json", "本机云端收藏"),
        text("cloud-play-queue.json", "云端播放队列"),
        // 已购 / 头像 / 登录状态在 JSON 备份里各有独立字段，不重复进 appData。
        Asset("dlsite-purchases.json", "DLsite 已购清单", Kind.PURCHASES, backup = false, transfer = true),
        Asset("dlsite-cookies.json", "DLsite 登录状态", Kind.APP_DATA, backup = false, transfer = true, credential = true),
        Asset("avatar.jpg", "自定义头像", Kind.BINARY, backup = false, transfer = true),
        bin("custom-background.img", "自定义背景"),
        bin("custom-covers/", "自定义封面图片"),
        bin("imported-scripts/", "导入的台本"),
        // AI 生成字幕（canonical JSON 与派生 SRT）随备份/换机；模型权重、checkpoint、
        // 来源偏好与云端 API 凭据都不登记（换机后重新下载/填写）。
        Asset("ai-subtitles/docs/", "AI 生成字幕", Kind.APP_DATA, backup = true, transfer = true),
        Asset("ai-subtitles/srt/", "AI 字幕 SRT", Kind.APP_DATA, backup = true, transfer = true),
    )

    private val dirAssets = ASSETS.filter { it.isDirectory }

    /** 是否是可安全拼接在 `filesDir` 下的相对路径（不含 `..`、反斜杠、绝对路径）。 */
    fun isSafeRelative(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.contains('\\')) return false
        val parts = path.split('/')
        return parts.none { it.isEmpty() || it == "." || it == ".." }
    }

    /** 按路径找对应资产：精确文件，或位于目录型资产下。 */
    fun assetOf(path: String): Asset? {
        if (!isSafeRelative(path)) return null
        ASSETS.firstOrNull { !it.isDirectory && it.path == path }?.let { return it }
        return dirAssets.firstOrNull { path.startsWith(it.path) && path.length > it.path.length }
    }

    fun isBackupPath(path: String): Boolean = assetOf(path)?.backup == true

    fun isTransferPath(path: String): Boolean = assetOf(path)?.transfer == true

    fun isBinaryPath(path: String): Boolean = assetOf(path)?.kind == Kind.BINARY

    fun labelOf(path: String): String = assetOf(path)?.label ?: path
}
