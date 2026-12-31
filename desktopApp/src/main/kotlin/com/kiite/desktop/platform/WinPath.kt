package com.kiite.desktop.platform

import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Windows 路径规范化与根内安全边界（计划书 3.5 / 7.3）。
 *
 * 铁律：
 * - `core` 与 SQLite / 路径映射统一使用规范化 Win32 形式（`C:\...` 或 `\\server\share\...`，`\` 分隔、NFC、保留显示大小写）；
 * - 数据库相对路径统一用 `/` 分隔、无前导 `/`；
 * - `\\?\` 前缀只在超长 Win32 API 边界临时添加并立即剥离，绝不进入 `core` 参数、数据库或字符串比较；
 * - 大小写折叠键只用于比较/冲突检测，不用它改写原始显示路径。
 */
object WinPath {

    private val reservedNames = buildSet {
        addAll(listOf("CON", "PRN", "AUX", "NUL"))
        for (i in 1..9) {
            add("COM$i")
            add("LPT$i")
        }
    }

    /** 规范化为 NFC + 反斜杠分隔的 Win32 显示路径（保留原始大小写，不加 `\\?\`）。 */
    fun normalizeWin32(raw: String): String {
        require(!raw.contains('\u0000')) { "路径包含 NUL 字符" }
        var s = raw.trim().replace('/', '\\')
        // 若上游意外传入 \\?\ 扩展前缀，先剥离还原成普通 Win32 形式
        if (s.startsWith("\\\\?\\UNC\\", ignoreCase = true)) {
            s = "\\\\" + s.substring(8)
        } else if (s.startsWith("\\\\?\\")) {
            s = s.substring(4)
        }
        // UNC 至少 \\server\share
        if (s.startsWith("\\\\")) {
            val parts = s.split('\\').filter { it.isNotEmpty() }
            require(parts.size >= 2) { "非法 UNC 根路径：$raw" }
            return "\\\\" + parts.joinToString("\\").nfc()
        }
        // 盘符路径统一盘符大写
        if (s.length >= 2 && s[1] == ':') {
            val drive = s[0].uppercaseChar()
            val segments = s.drop(2).split('\\').filter { it.isNotEmpty() && it != "." }
            return (if (segments.isEmpty()) "$drive:\\" else "$drive:\\" + segments.joinToString("\\")).nfc()
        }
        // 非绝对路径（仅允许边界工具内部调用，存储层仍须通过 validateRelPath）
        val collapsed = s.split('\\').filter { it.isNotEmpty() }.joinToString("\\")
        return collapsed.nfc()
    }

    /** NTFS 大小写不敏感折叠键（仅比较用，禁止写回显示字段或 `core` 寻址键）。 */
    fun caseFoldKey(normalizedWin32: String): String = normalizeWin32(normalizedWin32).lowercase(java.util.Locale.ROOT)

    /** 将绝对路径转成相对 `rootWin` 的 `/` 相对路径；不在根内返回 null。 */
    fun relativeTo(rootWin: String, absWin: String): String? {
        val root = normalizeWin32(rootWin).trimEnd('\\')
        val abs = normalizeWin32(absWin)
        if (caseFoldKey(abs) == caseFoldKey(root)) return ""
        val prefix = root + "\\"
        val absLower = abs.lowercase(java.util.Locale.ROOT)
        val preLower = prefix.lowercase(java.util.Locale.ROOT)
        if (!absLower.startsWith(preLower)) return null
        return abs.substring(prefix.length).replace('\\', '/').nfc()
    }

    /** 把合法相对路径拼到规范化 Win32 根路径上（先严格校验相对路径）。 */
    fun resolveWin(rootWin: String, relPath: String): String {
        val root = normalizeWin32(rootWin).trimEnd('\\')
        if (relPath.isBlank()) return if (normalizeWin32(rootWin).endsWith("\\") && normalizeWin32(rootWin).length == 3) normalizeWin32(rootWin) else root
        val cleanRel = validateRelPath(relPath)
        return normalizeWin32("$root\\" + cleanRel.replace('/', '\\'))
    }

    /**
     * 校验并规范化相对路径为 `/` 分隔形式。
     * 拒绝：NUL、`..` 越界、盘符/UNC 绝对路径、ADS 冒号、Windows 保留设备名、尾随点/空格、重解析异常字符。
     */
    fun validateRelPath(rel: String): String {
        require(rel.isNotBlank()) { "相对路径不能为空或纯空白" }
        require(!rel.contains('\u0000')) { "相对路径包含 NUL" }
        require(!rel.startsWith('/') && !rel.startsWith('\\')) { "相对路径不得为绝对路径：$rel" }
        require(!rel.startsWith("\\\\")) { "相对路径不得为 UNC：$rel" }
        require(!Regex("""^[A-Za-z]:""").containsMatchIn(rel)) { "相对路径不得含盘符：$rel" }
        val segments = rel.replace('\\', '/').split('/').filter { it.isNotEmpty() }
        for (seg in segments) {
            require(seg != "." && seg != "..") { "相对路径含越界段：$rel" }
            require(':' !in seg) { "相对路径含 ADS 冒号：$rel" }
            require(!seg.endsWith('.') && !seg.endsWith(' ')) { "相对路径段尾随点或空格：$rel" }
            val stem = seg.substringBefore('.').uppercase(java.util.Locale.ROOT)
            require(stem !in reservedNames) { "相对路径含 Windows 保留设备名：$seg" }
            require(seg.none { it.code < 32 }) { "相对路径含控制字符" }
        }
        return segments.joinToString("/").nfc()
    }

    /** 路径段含尾随点/空白的原始文件名是否安全（用于报告样本，不用于存储键）。 */
    fun looksSuspiciousSegment(seg: String): Boolean {
        val stem = seg.substringBefore('.').uppercase(java.util.Locale.ROOT)
        return stem in reservedNames || seg.endsWith('.') || seg.endsWith(' ') || ':' in seg
    }

    /** 只在调用 Win32 原生 API 且路径 >240 字符时使用；返回值绝不写库或传给 `core`。 */
    fun forNativeApiBoundary(normalizedWin32: String): String {
        val clean = normalizeWin32(normalizedWin32)
        if (clean.length <= 240) return clean
        return if (clean.startsWith("\\\\")) "\\\\?\\UNC\\" + clean.removePrefix("\\\\") else "\\\\?\\" + clean
    }

    /** 原生 API 返回后立即剥离 `\\?\` 前缀。 */
    fun fromNativeApiBoundary(apiPath: String): String = normalizeWin32(apiPath)

    fun isSymbolicLink(path: Path): Boolean = Files.isSymbolicLink(path)

    /** 是否为 Windows 重解析点（符号链接、Junction、挂载点等），只读属性不跟随链接。 */
    fun isReparsePoint(path: Path): Boolean {
        if (Files.isSymbolicLink(path)) return true
        return try {
            val attr = com.sun.jna.platform.win32.Kernel32.INSTANCE.GetFileAttributes(path.toString())
            attr != -1 && (attr and 0x400) != 0 // FILE_ATTRIBUTE_REPARSE_POINT
        } catch (_: Exception) {
            false
        }
    }

    /** 目录路径链中（root 自身除外）是否含任何重解析点，避免经 junction 逃逸或删除链接目标。 */
    fun hasReparseInChain(rootWin: String, relPath: String): Boolean {
        if (relPath.isBlank()) return false
        val cleanRel = validateRelPath(relPath)
        var cur = Paths.get(normalizeWin32(rootWin))
        for (seg in cleanRel.split('/')) {
            cur = cur.resolve(seg)
            if (Files.exists(cur, LinkOption.NOFOLLOW_LINKS) && isReparsePoint(cur)) return true
        }
        return false
    }

    /** 综合根内包含校验（词法 + 真实路径 + 重解析点链）。 */
    fun isSafelyInsideRoot(rootWin: String, targetWin: String, allowRootItself: Boolean = false): Boolean {
        return try {
            val rel = relativeTo(rootWin, targetWin) ?: return false
            if (rel.isEmpty()) return allowRootItself
            validateRelPath(rel)
            if (hasReparseInChain(rootWin, rel)) return false
            val rootPath = Paths.get(normalizeWin32(rootWin))
            val targetPath = Paths.get(normalizeWin32(targetWin))
            if (Files.exists(rootPath) && Files.exists(targetPath)) {
                val realRoot = rootPath.toRealPath().toString()
                val realTarget = targetPath.toRealPath().toString()
                relativeTo(realRoot, realTarget) != null
            } else {
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun String.nfc(): String = java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFC)
}
