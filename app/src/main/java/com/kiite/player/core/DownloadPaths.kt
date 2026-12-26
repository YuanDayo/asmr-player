package com.kiite.player.core

/**
 * 下载与解压落盘位置的统一计算（A3）：下载器、下载管理页、作品页提示共用同一套规则。
 */
object DownloadPaths {

    const val DLSITE_FOLDER = "DLsite"

    /** DLsite 下载基础目录：自选下载目录优先，其次曲库根目录。 */
    fun dlsiteBase(downloadDir: String?, rootPath: String?): String? =
        downloadDir?.trim()?.takeIf { it.isNotEmpty() }
            ?: rootPath?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * DLsite 实际落盘目录：`<base>/DLsite`。
     * 基础目录已经指向 `…/DLsite` 时不再套一层，避免出现 `DLsite/DLsite`。
     */
    fun dlsiteDir(base: String): String {
        val clean = base.trim().trimEnd('/')
        val last = clean.substringAfterLast('/')
        return if (last.equals(DLSITE_FOLDER, ignoreCase = true)) clean else "$clean/$DLSITE_FOLDER"
    }

    fun dlsiteTarget(downloadDir: String?, rootPath: String?): String? =
        dlsiteBase(downloadDir, rootPath)?.let { dlsiteDir(it) }

    /** asmr.one 下载目标：固定随曲库根目录的作品文件夹（不受 DLsite 自定义下载目录影响）。 */
    fun asmrOneTarget(rootPath: String?, folder: String): String? {
        val root = rootPath?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return null
        val name = folder.trim().trim('/')
        if (name.isEmpty()) return null
        return "$root/$name"
    }

    /** DLsite 压缩包解压目标：固定为曲库根目录下的作品文件夹，与压缩包下载目录无关。 */
    fun extractTarget(rootPath: String?, folder: String): String? = asmrOneTarget(rootPath, folder)

    /** 自定义 DLsite 下载目录是否位于曲库根目录之外（压缩包仍解压到曲库根目录）。 */
    fun isOutsideLibrary(downloadDir: String?, rootPath: String?): Boolean {
        val dir = downloadDir?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return false
        val root = rootPath?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return true
        return !(dir == root || dir.startsWith("$root/"))
    }
}
