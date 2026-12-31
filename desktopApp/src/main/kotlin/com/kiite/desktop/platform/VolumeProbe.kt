package com.kiite.desktop.platform

import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.ptr.IntByReference
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

/** 根在线/卷信息探测窄接口（测试可注入内存替身模拟移动盘拔出、盘符漂移与 UNC 断连）。 */
data class VolumeInfo(
    val online: Boolean,
    val serialNumber: String?,
    val driveType: String, // FIXED / REMOVABLE / REMOTE / CDROM / RAMDISK / NO_ROOT
    val label: String,
)

interface VolumeProbe {
    fun probe(rootWin: String): VolumeInfo
}

class JnaVolumeProbe : VolumeProbe {
    override fun probe(rootWin: String): VolumeInfo {
        val normalized = WinPath.normalizeWin32(rootWin)
        val rootDir = rootDirOf(normalized)
        val driveType = if (rootDir != null) driveTypeName(rootDir) else "UNKNOWN"
        return try {
            val path = Paths.get(normalized)
            if (!Files.isDirectory(path)) {
                return VolumeInfo(false, null, driveType, File(normalized).name)
            }
            // 权限暂不可用/根不可读同样判离线（计划书 3.4）
            val readable = runCatching {
                Files.newDirectoryStream(path).use { true }
            }.getOrDefault(false)
            if (!readable) return VolumeInfo(false, null, driveType, File(normalized).name)

            val serialBuf = IntByReference(0)
            val volName = CharArray(261)
            val fsName = CharArray(261)
            val maxComp = IntByReference(0)
            val flags = IntByReference(0)
            val ok = runCatching {
                Kernel32.INSTANCE.GetVolumeInformation(rootDir, volName, volName.size, serialBuf, maxComp, flags, fsName, fsName.size)
            }.getOrDefault(false)
            val serial = if (ok) (serialBuf.value.toLong() and 0xFFFFFFFFL).toString(16).uppercase() else null
            val label = if (ok) String(volName).substringBefore('\u0000') else File(normalized).name
            VolumeInfo(true, serial, driveType, label.ifBlank { File(normalized).name })
        } catch (_: Exception) {
            VolumeInfo(false, null, driveType, File(normalized).name)
        }
    }

    private fun rootDirOf(win32: String): String? {
        return when {
            win32.startsWith("\\\\") -> {
                val parts = win32.trimStart('\\').split('\\')
                if (parts.size >= 2) "\\\\" + parts[0] + "\\" + parts[1] + "\\" else null
            }
            win32.length >= 3 && win32[1] == ':' -> win32.substring(0, 3)
            else -> null
        }
    }

    private fun driveTypeName(rootDir: String): String {
        return try {
            when (Kernel32.INSTANCE.GetDriveType(rootDir)) {
                3 -> "FIXED"        // DRIVE_FIXED
                2 -> "REMOVABLE"    // DRIVE_REMOVABLE
                4 -> "REMOTE"       // DRIVE_REMOTE
                5 -> "CDROM"        // DRIVE_CDROM
                6 -> "RAMDISK"      // DRIVE_RAMDISK
                else -> "UNKNOWN"
            }
        } catch (_: Exception) {
            "UNKNOWN"
        }
    }
}
