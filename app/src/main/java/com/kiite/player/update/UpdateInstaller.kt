package com.kiite.player.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * 拉起系统安装器。只接受应用私有更新目录（`files/updates/`）里已通过校验的 APK，
 * 通过 FileProvider 临时授予读权限；不对外暴露文件目录，也不发送可被劫持的 file:// URI。
 */
object UpdateInstaller {

    /** Android 8+ 安装 APK 需要用户单独允许「安装未知应用」。 */
    fun canRequestInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** 跳到本应用的「安装未知应用」授权页；失败返回 false 由调用方提示。 */
    fun openInstallSettings(context: Context): Boolean = runCatching {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            .setData(Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.isSuccess

    /**
     * 校验路径必须就是 `files/updates/` 下的 `.apk` 文件，防止被传入任意路径。
     * 返回 true 表示已成功把系统安装器拉到前台。
     */
    fun install(context: Context, apkPath: String): Boolean = runCatching {
        val dir = File(context.filesDir, UpdateDownloader.UPDATES_DIR).canonicalFile
        val apk = File(apkPath).canonicalFile
        if (dir != apk.parentFile || !apk.isFile || !apk.name.endsWith(".apk")) return false
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
