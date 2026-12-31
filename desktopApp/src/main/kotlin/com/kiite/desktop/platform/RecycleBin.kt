package com.kiite.desktop.platform

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/** 回收站执行结果：绝不回退永久删除。 */
data class RecycleOutcome(
    val success: Boolean,
    val message: String,
    val returnCode: Int = 0,
    val aborted: Boolean = false,
)

interface RecycleBinExecutor {
    /** 返回 null 表示该卷支持回收站；非 null 为不可用的中文原因。 */
    fun recycleUnavailableReason(path: Path): String?
    fun moveToRecycleBin(path: Path): RecycleOutcome
}

/** SHFILEOPSTRUCTW（x64 精确 56 字节布局） */
@Structure.FieldOrder("hwnd", "wFunc", "pFrom", "pTo", "fFlags", "fAnyOperationsAborted", "hNameMappings", "lpszProgressTitle")
open class SHFileOpStructW : Structure() {
    @JvmField var hwnd: Pointer? = null
    @JvmField var wFunc: Int = 0
    @JvmField var pFrom: Pointer? = null
    @JvmField var pTo: Pointer? = null
    @JvmField var fFlags: Short = 0
    @JvmField var fAnyOperationsAborted: Int = 0
    @JvmField var hNameMappings: Pointer? = null
    @JvmField var lpszProgressTitle: Pointer? = null
}

interface Shell32Api : Library {
    // C 原型是 SHFILEOPSTRUCTW*，必须传结构体指针（JNA 直接传 Structure 默认按值拷贝会出错）
    fun SHFileOperationW(lpFileOp: Pointer): Int
}

interface Kernel32FileApi : Library {
    fun GetDriveTypeW(path: WString): Int
}

/**
 * 通过 Windows Shell `SHFileOperationW(FO_DELETE + FOF_ALLOWUNDO)` 将作品目录移入回收站。
 * 选择理由（计划书 3.5 允许“经测试验证支持回收站的系统 API”）：与 `IFileOperation + FOF_ALLOWUNDO` 同一 Shell 回收站通道，
 * 参数面窄、结果码与 `fAnyOperationsAborted` 可精确核验，不静默吞错；失败绝不回退永久删除。
 */
class WinRecycleBinExecutor : RecycleBinExecutor {

    private val shell32: Shell32Api by lazy { Native.load("shell32", Shell32Api::class.java) }
    private val kernel: Kernel32FileApi by lazy { Native.load("kernel32", Kernel32FileApi::class.java) }

    override fun recycleUnavailableReason(path: Path): String? {
        val win = WinPath.normalizeWin32(path.toString())
        if (win.startsWith("\\\\")) {
            return "网络共享（UNC）卷不支持 Windows 回收站；V1 不支持在网络盘上删除文件，请改用「移出曲库」（仅隐藏索引、保留文件）。"
        }
        val drive = when {
            win.length >= 3 && win[1] == ':' -> win.substring(0, 3)
            else -> null
        } ?: return "无法识别目标所在磁盘卷。"
        val type = kernel.GetDriveTypeW(WString(drive))
        return when (type) {
            2 -> null // DRIVE_REMOVABLE 交由底层回收站探测结果确认；失败原样拒绝
            3 -> null // DRIVE_FIXED
            4 -> "网络映射盘（REMOTE）不提供本机回收站；请改用「移出曲库」，不会删除任何文件。"
            5 -> "光驱卷不支持删除到回收站。"
            else -> "该磁盘卷类型（$type）不支持 Windows 回收站；请改用「移出曲库」。"
        }
    }

    override fun moveToRecycleBin(path: Path): RecycleOutcome {
        recycleUnavailableReason(path)?.let { return RecycleOutcome(false, it) }
        val clean = WinPath.normalizeWin32(path.toString()).trimEnd('\\')
        if (!Files.exists(Paths.get(clean), java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            return RecycleOutcome(false, "目标目录已不存在，未执行删除。")
        }
        return try {
            val byteCount = (clean.length + 2L) * 2L
            val mem = Memory(byteCount)
            try {
                mem.clear() // JNA Memory 不保证原生堆初始全零，必须显式清零以保证末尾「双 NUL」终止
                mem.setWideString(0, clean)
                val st = SHFileOpStructW()
                st.wFunc = FO_DELETE
                st.pFrom = mem
                st.pTo = null
                st.fFlags = (FOF_ALLOWUNDO or FOF_NOCONFIRMATION or FOF_SILENT or FOF_NOERRORUI).toShort()
                st.write()
                val rc = shell32.SHFileOperationW(st.pointer)
                st.read()
                return buildOutcome(rc, st, Paths.get(clean))
            } finally {
                mem.close()
            }
        } catch (t: Throwable) {
            RecycleOutcome(false, "调用系统回收站异常：${t.javaClass.simpleName}（文件未被永久删除）", -1, false)
        }
    }

    private fun buildOutcome(rc: Int, st: SHFileOpStructW, target: Path): RecycleOutcome {
        val sourceStillExists = Files.exists(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)
        return when {
            rc == 0 && st.fAnyOperationsAborted == 0 && !sourceStillExists ->
                RecycleOutcome(true, "已移入 Windows 回收站，可从回收站还原。", rc, false)
            st.fAnyOperationsAborted != 0 ->
                RecycleOutcome(false, "系统回收站操作被中止（可能被安全软件或卷策略拒绝），文件未被永久删除，索引保持不变。", rc, true)
            sourceStillExists ->
                RecycleOutcome(false, "回收站操作未完全生效（返回码 $rc），目录仍存在；索引保持原状且未回退永久删除。", rc, true)
            else ->
                RecycleOutcome(false, "回收站返回错误码 $rc，未确认删除成功。", rc, false)
        }
    }

    companion object {
        const val FO_DELETE = 0x0003
        const val FOF_ALLOWUNDO = 0x0040
        const val FOF_NOCONFIRMATION = 0x0010
        const val FOF_SILENT = 0x0004
        const val FOF_NOERRORUI = 0x0400
    }
}
