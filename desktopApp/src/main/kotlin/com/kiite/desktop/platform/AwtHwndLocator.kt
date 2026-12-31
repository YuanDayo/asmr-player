package com.kiite.desktop.platform

import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import java.awt.Component

/**
 * 通过 Win32 窗口枚举定位 AWT 重量级组件（Canvas）对应的原生 HWND。
 *
 * 背景：JDK 17 起 `java.awt.Component.getPeer()` 已不再作为可反射成员存在，
 * 旧实现反射取 `getHWnd()` 恒失败返回 null，libvlc 因拿不到句柄而自建独立 "VLC" 顶层窗口，
 * 视频无法嵌入播放页画布。这里改为只依赖公开的 JNA Win32 API：
 * 枚举当前进程的顶层窗口及其全部子窗口，按窗口类名 `SunAwtCanvas` + 屏幕矩形与组件完全一致来唯一匹配。
 */
object AwtHwndLocator {
    private const val CANVAS_WINDOW_CLASS = "SunAwtCanvas"
    private const val TOLERANCE_PX = 4

    fun locate(component: Component): Long? {
        if (!component.isDisplayable) return null
        val loc = runCatching { component.locationOnScreen }.getOrNull() ?: return null
        val w = component.width
        val h = component.height
        if (w <= 0 || h <= 0) return null
        // AWT 用户坐标 → Win32 物理像素（应对 100%/150%/200% 显示缩放）
        val tx = component.graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0
        val ty = component.graphicsConfiguration?.defaultTransform?.scaleY ?: 1.0
        val expLeft = (loc.x * tx).toInt()
        val expTop = (loc.y * ty).toInt()
        val expW = (w * tx).toInt()
        val expH = (h * ty).toInt()
        val pid = ProcessHandle.current().pid()

        val found = ArrayList<Long>(2)

        fun isTarget(hwnd: WinDef.HWND): Boolean {
            val cls = CharArray(64)
            val n = User32.INSTANCE.GetClassName(hwnd, cls, cls.size)
            if (n <= 0 || String(cls, 0, n) != CANVAS_WINDOW_CLASS) return false
            val rect = WinDef.RECT()
            if (!User32.INSTANCE.GetWindowRect(hwnd, rect)) return false
            return kotlin.math.abs(rect.left - expLeft) <= TOLERANCE_PX &&
                kotlin.math.abs(rect.top - expTop) <= TOLERANCE_PX &&
                kotlin.math.abs((rect.right - rect.left) - expW) <= TOLERANCE_PX &&
                kotlin.math.abs((rect.bottom - rect.top) - expH) <= TOLERANCE_PX
        }

        val childProc = WinUser.WNDENUMPROC { hwnd, _ ->
            if (isTarget(hwnd)) found.add(Pointer.nativeValue(hwnd.pointer))
            true
        }
        val topProc = WinUser.WNDENUMPROC { hwnd, _ ->
            val pidRef = com.sun.jna.ptr.IntByReference()
            User32.INSTANCE.GetWindowThreadProcessId(hwnd, pidRef)
            if (pidRef.value.toLong() == pid) {
                if (isTarget(hwnd)) found.add(Pointer.nativeValue(hwnd.pointer))
                User32.INSTANCE.EnumChildWindows(hwnd, childProc, Pointer.NULL)
            }
            true
        }
        runCatching { User32.INSTANCE.EnumWindows(topProc, Pointer.NULL) }
        return found.firstOrNull()
    }
}
