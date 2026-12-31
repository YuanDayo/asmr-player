package com.kiite.desktop

import com.kiite.desktop.platform.GlobalMediaKeys
import com.kiite.desktop.platform.HotKeyNative
import com.kiite.desktop.platform.MediaKeyAction
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalMediaKeysTest {

    private class FakeHotKeyNative : HotKeyNative {
        val registeredVks = mutableListOf<Int>()
        val queue = LinkedBlockingQueue<Long>()
        @Volatile var unregisteredCount = 0

        override fun register(hWnd: Long, id: Int, fsModifiers: Int, vk: Int): Boolean {
            registeredVks.add(vk)
            return true
        }

        override fun unregister(hWnd: Long, id: Int): Boolean {
            unregisteredCount++
            return true
        }

        override fun pollMessage(timeoutMs: Int): Int {
            val v = queue.poll(timeoutMs.toLong(), TimeUnit.MILLISECONDS) ?: return 0
            return v.toInt()
        }

        override fun quitThread() {
            queue.offer(-1L)
        }
    }

    @Test
    fun wmHotkey_wparamIsHotkeyId_notVirtualKey_dispatchesCorrectActions() {
        val native = FakeHotKeyNative()
        val received = CopyOnWriteArrayList<MediaKeyAction>()
        val gmk = GlobalMediaKeys(onKey = { received.add(it) }, native = native)
        assertTrue(gmk.start())
        // 等待注册线程跑完 register
        Thread.sleep(200)
        assertEquals(listOf(0xB3, 0xB0, 0xB1, 0xB2), native.registeredVks)

        // WM_HOTKEY 投递的是 wParam=id（1..4），而不是 VK（0xB0..0xB3）
        native.queue.offer(1L) // PLAY_PAUSE
        native.queue.offer(2L) // NEXT
        native.queue.offer(3L) // PREVIOUS
        native.queue.offer(4L) // STOP

        val deadline = System.currentTimeMillis() + 2000L
        while (received.size < 4 && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertEquals(listOf(MediaKeyAction.PLAY_PAUSE, MediaKeyAction.NEXT, MediaKeyAction.PREVIOUS, MediaKeyAction.STOP), received.toList())

        gmk.stop()
        Thread.sleep(200)
        assertEquals(4, native.unregisteredCount)
    }
}
