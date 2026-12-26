package com.kiite.player.data

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.kiite.player.AppInfo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 应用内调试日志：内存里保留最近若干行（界面实时看），同时追加写盘（重启后还在）。
 *
 * 除了业务日志，还记录：
 * - 未捕获异常（崩溃）的完整堆栈；
 * - 前台期间主线程卡顿（超过阈值记录堆栈，恢复后记录耗时）；
 * - 可导出为带设备/版本信息的文本文件，通过系统分享面板发给作者。
 */
object AppLog {
    private const val MAX_LINES = 2000
    private const val MAX_FILE_BYTES = 1024L * 1024L
    private const val MAX_STACK_LINES = 80
    private const val STALL_THRESHOLD_MS = 2500L
    private const val STALL_REPORT_INTERVAL_MS = 5000L

    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val fileTimeFormat = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    private val reportTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    @Volatile
    private var file: File? = null
    @Volatile
    private var lastMainBeat = 0L
    @Volatile
    private var foregroundCount = 0
    private var crashHandlerInstalled = false
    private var watchdogInstalled = false

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    /** 在 Application 启动时调一次（幂等）。 */
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.filesDir, "app-log.txt")
        file = f
        runCatching {
            if (f.isFile) _lines.value = f.readLines().takeLast(MAX_LINES)
        }
    }

    @Synchronized
    fun log(message: String) {
        val line = timeFormat.format(Date()) + "  " + message
        _lines.value = (_lines.value + line).takeLast(MAX_LINES)
        appendToFile(listOf(line))
    }

    @Synchronized
    private fun appendBlock(header: String, body: String) {
        val stamp = timeFormat.format(Date())
        val block = buildList {
            add(stamp + "  " + header)
            body.lineSequence()
                .map { it.trimEnd() }
                .filter { it.isNotBlank() }
                .take(MAX_STACK_LINES)
                .forEach { add("    " + it) }
            add("")
        }
        _lines.value = (_lines.value + block).takeLast(MAX_LINES)
        appendToFile(block)
    }

    private fun appendToFile(newLines: List<String>) {
        val f = file ?: return
        runCatching {
            f.appendText(newLines.joinToString("\n", postfix = "\n"))
            if (f.length() > MAX_FILE_BYTES) {
                f.writeText(_lines.value.joinToString("\n") + "\n")
            }
        }
    }

    fun clear() {
        _lines.value = emptyList()
        runCatching { file?.writeText("") }
    }

    fun snapshot(): String = _lines.value.joinToString("\n")

    /** 未捕获异常（崩溃）写入日志后再交给系统默认处理器，不吞掉原有崩溃流程。 */
    fun installCrashHandler() {
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                appendBlock(
                    "未捕获异常（线程 " + thread.name + "）",
                    error.stackTraceToString(),
                )
            }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    /**
     * 主线程卡顿监控：主线程每秒心跳；仅在前台时，若超过 2.5 秒没心跳就记录主线程堆栈
     * （每 5 秒最多一次），恢复后记录卡顿总时长。后台/息屏不报警，避免省电模式误报。
     */
    fun installMainThreadWatchdog(app: Application) {
        if (watchdogInstalled) return
        watchdogInstalled = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                foregroundCount++
            }

            override fun onActivityStopped(activity: Activity) {
                foregroundCount = (foregroundCount - 1).coerceAtLeast(0)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        val mainHandler = Handler(Looper.getMainLooper())
        val heartbeat = object : Runnable {
            override fun run() {
                lastMainBeat = SystemClock.elapsedRealtime()
                mainHandler.postDelayed(this, 1000L)
            }
        }
        lastMainBeat = SystemClock.elapsedRealtime()
        mainHandler.post(heartbeat)
        Thread({
            var stallStart = 0L
            var lastReported = 0L
            while (true) {
                try {
                    Thread.sleep(1000L)
                } catch (_: InterruptedException) {
                    return@Thread
                }
                if (foregroundCount <= 0) {
                    stallStart = 0L
                    lastReported = 0L
                    continue
                }
                val now = SystemClock.elapsedRealtime()
                val elapsed = now - lastMainBeat
                if (elapsed >= STALL_THRESHOLD_MS) {
                    if (stallStart == 0L) stallStart = lastMainBeat
                    if (lastReported == 0L || now - lastReported >= STALL_REPORT_INTERVAL_MS) {
                        lastReported = now
                        val stack = runCatching {
                            Looper.getMainLooper().thread.stackTrace
                                .take(20)
                                .joinToString("\n") { it.toString() }
                        }.getOrElse { "" }
                        appendBlock(
                            "主线程卡顿 ${elapsed} ms（可能 ANR）",
                            if (stack.isNotBlank()) "主线程堆栈：\n$stack" else "",
                        )
                    }
                } else if (stallStart != 0L) {
                    appendBlock("主线程已恢复（卡顿约 ${now - stallStart} ms）", "")
                    stallStart = 0L
                    lastReported = 0L
                }
            }
        }, "kiite-log-watchdog").apply {
            isDaemon = true
            start()
        }
    }

    /** 生成可分享的日志文件（应用/设备信息 + 日志），失败返回 null。 */
    fun exportToFile(context: Context): File? = runCatching {
        val dir = File(context.cacheDir, "log-export").apply { mkdirs() }
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(3)?.forEach { it.delete() }
        val stamp = fileTimeFormat.format(Date())
        val out = File(dir, "kiite-log-$stamp.txt")
        out.writeText(buildExportText())
        out
    }.getOrNull()

    private fun buildExportText(): String {
        val now = reportTimeFormat.format(Date())
        val rt = Runtime.getRuntime()
        val header = buildString {
            appendLine("Kiite Player 调试日志")
            appendLine("导出时间: $now")
            appendLine("应用版本: ${AppInfo.VERSION_NAME} (${AppInfo.VERSION_CODE})")
            appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("系统: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
            appendLine("语言/地区: ${Locale.getDefault()}")
            appendLine(
                "内存: 已用 ${(rt.totalMemory() - rt.freeMemory()) / 1048576} MB" +
                    " / 总量 ${rt.totalMemory() / 1048576} MB / 上限 ${rt.maxMemory() / 1048576} MB",
            )
            appendLine("--- 日志开始 ---")
        }
        val body = runCatching { file?.takeIf { it.isFile }?.readText() }.getOrNull().orEmpty()
        val tail = body.ifBlank { snapshot() }
        return header + tail + "\n--- 日志结束 ---\n"
    }
}
