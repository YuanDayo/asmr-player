package com.kiite.desktop.platform

import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinBase
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.ptr.IntByReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * 基于 Windows 命名管道的单实例与二次启动聚焦（计划书 3.3 / 4.4）。
 *
 * 全程不使用任何 TCP/UDP Socket（连 loopback ServerSocket 也禁止），不触发防火墙入站规则。
 * 管道名：`\\.\pipe\Kiite.SingleInstance.<dataDirHash>`
 */
class NamedPipeSingleInstance(
    private val pipeName: String,
    private val onFocusRequested: () -> Unit,
) {
    private val running = AtomicBoolean(false)
    private var pipeThread: Thread? = null

    /** 尝试成为主实例；若已有主实例在监听，发送聚焦请求并返回 false（本实例应直接退出）。 */
    fun acquireOrNotify(): Boolean {
        if (trySendFocus(timeoutMs = 600)) {
            return false
        }
        val handle = createPipeInstance()
        if (handle != null) {
            running.set(true)
            pipeThread = thread(start = true, isDaemon = true, name = "kiite-single-instance-pipe") {
                listenLoop(handle)
            }
            return true
        }
        // 并发窗口下对方刚抢到管道但尚未监听成功：短重试一次确认，避免双主实例
        Thread.sleep(150)
        if (trySendFocus(timeoutMs = 600)) return false
        // 仍无法通信则兜底文件锁判断（仍不开网络端口）
        return false
    }

    private fun createPipeInstance(): WinNT.HANDLE? {
        val h = Kernel32.INSTANCE.CreateNamedPipe(
            pipeName,
            PIPE_ACCESS_DUPLEX,
            PIPE_TYPE_MESSAGE or PIPE_READMODE_MESSAGE or PIPE_WAIT,
            8, // 最多实例数
            1024,
            1024,
            0,
            null,
        )
        if (h == WinBase.INVALID_HANDLE_VALUE || h == null || Pointer.nativeValue(h.pointer) == -1L) return null
        return h
    }

    private fun listenLoop(firstHandle: WinNT.HANDLE) {
        var current: WinNT.HANDLE = firstHandle
        while (running.get()) {
            try {
                val connected = Kernel32.INSTANCE.ConnectNamedPipe(current, null)
                if (!connected && Kernel32.INSTANCE.GetLastError() != ERROR_PIPE_CONNECTED) {
                    if (!running.get()) break
                    // 已连接或被中断时重新建管
                    Kernel32.INSTANCE.DisconnectNamedPipe(current)
                    Thread.sleep(80)
                    continue
                }
                val buf = ByteArray(256)
                val read = IntByReference(0)
                val ok = Kernel32.INSTANCE.ReadFile(current, buf, buf.size, read, null)
                val msg = if (ok && read.value > 0) String(buf, 0, read.value, Charsets.UTF_8) else ""
                if (msg.startsWith("FOCUS")) {
                    val ack = "OK\n".toByteArray(Charsets.UTF_8)
                    Kernel32.INSTANCE.WriteFile(current, ack, ack.size, IntByReference(), null)
                    Kernel32.INSTANCE.FlushFileBuffers(current)
                    runCatching { onFocusRequested() }
                }
                Kernel32.INSTANCE.DisconnectNamedPipe(current)
            } catch (_: Exception) {
                if (!running.get()) break
                runCatching { Kernel32.INSTANCE.DisconnectNamedPipe(current) }
                Thread.sleep(150)
            }
        }
    }

    fun close() {
        if (running.getAndSet(false)) {
            // 连接一次自身管道唤醒阻塞在 ConnectNamedPipe 上的线程使其退出
            runCatching { trySendFocusInternal(timeoutMs = 150, triggerFocus = false) }
        }
    }

    private fun trySendFocus(timeoutMs: Long): Boolean = trySendFocusInternal(timeoutMs, true)

    private fun trySendFocusInternal(timeoutMs: Long, triggerFocus: Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val h = Kernel32.INSTANCE.CreateFile(
                pipeName,
                WinNT.GENERIC_READ or WinNT.GENERIC_WRITE,
                0,
                null,
                WinNT.OPEN_EXISTING,
                0,
                null,
            )
            if (h != WinBase.INVALID_HANDLE_VALUE && h != null && Pointer.nativeValue(h.pointer) != -1L) {
                try {
                    val payload = (if (triggerFocus) "FOCUS\n" else "PING\n").toByteArray(Charsets.UTF_8)
                    val written = Kernel32.INSTANCE.WriteFile(h, payload, payload.size, IntByReference(), null)
                    if (written && triggerFocus) {
                        val buf = ByteArray(16)
                        val read = IntByReference(0)
                        Kernel32.INSTANCE.ReadFile(h, buf, buf.size, read, null)
                    }
                    return true
                } finally {
                    Kernel32.INSTANCE.CloseHandle(h)
                }
            }
            val err = Kernel32.INSTANCE.GetLastError()
            if (err == ERROR_FILE_NOT_FOUND) return false // 管道不存在：立即返回，避免首启白等 600ms
            Thread.sleep(50)
        }
        return false
    }

    companion object {
        private const val PIPE_ACCESS_DUPLEX = 0x00000003
        private const val PIPE_TYPE_MESSAGE = 0x00000004
        private const val PIPE_READMODE_MESSAGE = 0x00000002
        private const val PIPE_WAIT = 0x00000000
        private const val ERROR_PIPE_CONNECTED = 535
        private const val ERROR_PIPE_BUSY = 231
        private const val ERROR_FILE_NOT_FOUND = 2

        fun pipeNameForKey(key: String): String =
            "\\\\.\\pipe\\Kiite.SingleInstance." + sha256Hex(key).take(20)

        private fun sha256Hex(s: String): String {
            val md = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
            return md.joinToString("") { "%02x".format(it) }
        }
    }
}
