package com.kiite.desktop.platform

import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicLong

/** 日志脱敏：路径只保留文件名/相对尾段，去除盘符、用户名、Cookie、Token、API Key。 */
object LogSanitizer {

    private val drivePathRegex = Regex("""(?<![A-Za-z0-9])[A-Za-z]:\\(?:[^\s"'<>|，。；：]+\\?)+""")
    private val uncRegex = Regex("""\\\\[A-Za-z0-9._-]+\\[^\s"'<>|，。；：]*""")
    private val posixAbsRegex = Regex("""(?<!\w)/(?:Users|home|storage|mnt)/[^\s"'<>|]*""")
    private val tokenRegex = Regex("""(?i)\b(cookie|token|deviceToken|api[_-]?key|authorization|password)\b\s*[:=]\s*[^\s,;，；]+""")
    private val jwtLikeRegex = Regex("""\beyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{5,}\b""")

    fun redact(input: String): String {
        var s = input.replace('\u0000', ' ')
        s = tokenRegex.replace(s) { m -> "${m.groupValues[1]}=<REDACTED>" }
        s = jwtLikeRegex.replace(s, "<REDACTED>")
        s = drivePathRegex.replace(s) { m ->
            val fileName = m.value.trimEnd('\\').substringAfterLast('\\').ifBlank { "<路径>" }
            "<PATH:$fileName>"
        }
        s = uncRegex.replace(s) { m ->
            val fileName = m.value.trimEnd('\\').substringAfterLast('\\').ifBlank { "<UNC>" }
            "<UNC:$fileName>"
        }
        s = posixAbsRegex.replace(s, "<PATH>")
        // 单行限长，避免台本正文或超长异常字符串灌入日志
        return s.take(500)
    }
}

/** 本地滚动文件日志（限体积、默认脱敏、不上传）。 */
class AppLogger(
    private val logDir: File,
    private val maxBytes: Long = 2L * 1024 * 1024,
    private val maxFiles: Int = 3,
) {
    private val lock = Any()
    private val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
    private val seq = AtomicLong()

    @Volatile
    var minimumLevel: String = "INFO"

    fun debug(tag: String, msg: String) {
        if (minimumLevel == "DEBUG") write("DEBUG", tag, msg)
    }

    fun info(tag: String, msg: String) = write("INFO", tag, msg)
    fun warn(tag: String, msg: String) = write("WARN", tag, msg)
    fun error(tag: String, msg: String, t: Throwable? = null) {
        val detail = if (t != null) "$msg (${t.javaClass.simpleName}: ${t.message?.take(120) ?: ""})" else msg
        write("ERROR", tag, detail)
    }

    private fun write(level: String, tag: String, msg: String) {
        synchronized(lock) {
            try {
                logDir.mkdirs()
                val f = File(logDir, "desktop.log")
                if (f.exists() && f.length() >= maxBytes) rotate(f)
                val line = "${LocalDateTime.now().format(fmt)} $level [$tag] ${LogSanitizer.redact(msg)} (#${seq.incrementAndGet()})\n"
                f.appendText(line, Charsets.UTF_8)
            } catch (_: Exception) {
                // 日志永不因写盘失败影响主业务
            }
        }
    }

    private fun rotate(current: File) {
        for (i in maxFiles - 1 downTo 1) {
            val older = File(logDir, "desktop.$i.log")
            val newer = File(logDir, "desktop.${i + 1}.log")
            if (i + 1 >= maxFiles && older.exists()) older.delete() else if (older.exists()) older.renameTo(newer)
        }
        current.renameTo(File(logDir, "desktop.1.log"))
    }

    /** 导出诊断日志文本（先全文二次脱敏，供「导出前可查看范围」使用）。 */
    fun readSanitizedLogs(maxChars: Int = 120_000): String {
        synchronized(lock) {
            val files = (listOf(File(logDir, "desktop.log")) +
                (1 until maxFiles).map { File(logDir, "desktop.$it.log") }.filter { it.exists() })
            val text = files.joinToString("\n") { it.readText(Charsets.UTF_8) }
            return LogSanitizer.redact(text).let { _ ->
                // 二次全量按行脱敏，确保聚合行内路径同样被替换
                text.lineSequence().joinToString("\n") { LogSanitizer.redact(it) }.takeLast(maxChars)
            }
        }
    }
}
