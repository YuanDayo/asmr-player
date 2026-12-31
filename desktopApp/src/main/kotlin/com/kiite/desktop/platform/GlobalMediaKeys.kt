package com.kiite.desktop.platform

import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** 全局媒体键事件（计划书 M2 必交：VK_MEDIA_* 四键，不依赖前台窗口焦点）。 */
enum class MediaKeyAction { PLAY_PAUSE, NEXT, PREVIOUS, STOP }

interface HotKeyNative {
    fun register(hWnd: Long, id: Int, fsModifiers: Int, vk: Int): Boolean
    fun unregister(hWnd: Long, id: Int): Boolean
    fun pollMessage(timeoutMs: Int): Int // 返回虚拟键码 vk，0 表示无消息，-1 表示 WM_QUIT
    fun quitThread()
}

/** JNA User32 消息循环实现（RegisterHotKey(NULL, ...) 投递 WM_HOTKEY 到注册线程消息队列）。 */
class JnaHotKeyNative : HotKeyNative {
    private val user32 = User32.INSTANCE
    private var loopThreadId: Int? = null

    override fun register(hWnd: Long, id: Int, fsModifiers: Int, vk: Int): Boolean {
        return user32.RegisterHotKey(WinDef.HWND(null), id, fsModifiers, vk)
    }

    override fun unregister(hWnd: Long, id: Int): Boolean {
        return user32.UnregisterHotKey(null, id)
    }

    override fun pollMessage(timeoutMs: Int): Int {
        val msg = WinUser.MSG()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (user32.PeekMessage(msg, null, 0, 0, PM_REMOVE)) {
                if (msg.message == WM_QUIT) return -1
                if (msg.message == WM_HOTKEY) return msg.wParam.toInt()
            } else {
                Thread.sleep(25)
            }
        }
        return 0
    }

    override fun quitThread() {
        user32.PostQuitMessage(0)
    }

    companion object {
        private const val PM_REMOVE = 0x0001
        private const val WM_QUIT = 0x0012
        private const val WM_HOTKEY = 0x0312
    }
}

class GlobalMediaKeys(
    private val onKey: (MediaKeyAction) -> Unit,
    private val native: HotKeyNative = JnaHotKeyNative(),
) {
    private val started = AtomicBoolean(false)
    @Volatile private var threadRef: Thread? = null
    private val hotkeyIds = mapOf(
        1 to (VK_MEDIA_PLAY_PAUSE to MediaKeyAction.PLAY_PAUSE),
        2 to (VK_MEDIA_NEXT_TRACK to MediaKeyAction.NEXT),
        3 to (VK_MEDIA_PREVIOUS_TRACK to MediaKeyAction.PREVIOUS),
        4 to (VK_MEDIA_STOP to MediaKeyAction.STOP),
    )

    fun start(): Boolean {
        if (!started.compareAndSet(false, true)) return false
        threadRef = thread(start = true, isDaemon = true, name = "kiite-global-media-keys") {
            // RegisterHotKey(NULL, ...) 绑定当前线程消息队列，必须在消息循环所在线程注册
            val registered = mutableListOf<Int>()
            for ((id, pair) in hotkeyIds) {
                if (native.register(0L, id, 0, pair.first)) registered.add(id)
            }
            if (registered.isEmpty()) {
                started.set(false)
                return@thread
            }
            while (started.get()) {
                // WM_HOTKEY 的 wParam 是 RegisterHotKey 的 id（1..4），不是虚拟键码 VK（此前误按 vk 匹配导致永不触发）
                val wParamId = native.pollMessage(100)
                if (wParamId == -1) break
                if (wParamId != 0) {
                    hotkeyIds[wParamId]?.second?.let { action ->
                        runCatching { onKey(action) }
                    }
                }
            }
            for (id in registered) runCatching { native.unregister(0L, id) }
            native.quitThread()
        }
        return started.get()
    }

    fun stop() {
        started.set(false)
        // 注销由热键线程退出循环后自行执行，避免跨线程调用 UnregisterHotKey 失败
    }

    companion object {
        const val VK_MEDIA_NEXT_TRACK = 0xB0
        const val VK_MEDIA_PREVIOUS_TRACK = 0xB1
        const val VK_MEDIA_PLAY_PAUSE = 0xB3
        const val VK_MEDIA_STOP = 0xB2
    }
}
