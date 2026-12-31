package com.kiite.desktop

import com.kiite.desktop.platform.MediaKeyAction
import com.kiite.desktop.platform.NamedPipeSingleInstance
import java.lang.management.ManagementFactory
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class SingleInstanceAndSecurityTest {

    @Test
    fun namedPipe_singleInstance_focus_and_zero_tcp_listeners() {
        val key = "test-pipe-" + System.nanoTime()
        val pipeName = NamedPipeSingleInstance.pipeNameForKey(key)
        val focusLatch = CountDownLatch(1)
        val primary = NamedPipeSingleInstance(pipeName) { focusLatch.countDown() }
        val secondary = NamedPipeSingleInstance(pipeName) { }
        assertTrue("第一个实例应成功取得命名管道", primary.acquireOrNotify())
        try {
            Thread.sleep(150) // 等待监听线程进入 ConnectNamedPipe
            assertFalse("第二个实例应识别到已有主实例并返回 false", secondary.acquireOrNotify())
            assertTrue("主实例应收到聚焦回调", focusLatch.await(3, TimeUnit.SECONDS))
            assertTrue("命名管道模式绝不能监听任何 TCP 端口", !hasTcpListenerForCurrentPid())
        } finally {
            secondary.close()
            primary.close()
        }
    }

    @Test
    fun hotKey_action_mapping_and_debounce_gate() {
        assertEquals(4, MediaKeyAction.entries.size)
        val gate = com.kiite.player.playback.MediaKeyGate()
        assertTrue(gate.shouldAccept(85, 1000L)) // KEYCODE_MEDIA_PLAY_PAUSE
        assertFalse(gate.shouldAccept(85, 1100L)) // 去抖窗口内忽略重复上报
        assertTrue(gate.shouldAccept(85, 1500L)) // 超过窗口接受
        assertTrue(gate.shouldAccept(87, 1550L)) // 下一首不参与去抖
        assertTrue(gate.shouldAccept(87, 1560L))
    }

    private fun hasTcpListenerForCurrentPid(): Boolean {
        val pid = ManagementFactory.getRuntimeMXBean().name.substringBefore('@').toLong()
        val out = ProcessBuilder("netstat.exe", "-ano", "-p", "tcp").redirectErrorStream(true).start().inputStream.bufferedReader().readText()
        return out.lineSequence().any { line ->
            val trimmed = line.trim()
            trimmed.startsWith("TCP") && trimmed.contains("LISTENING") && (trimmed.split(Regex("\\s+")).lastOrNull()?.toLongOrNull() == pid)
        }
    }
}
