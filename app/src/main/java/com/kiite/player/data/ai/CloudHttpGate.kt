package com.kiite.player.data.ai

import java.net.URI
import java.util.Locale

/** 明文 HTTP 网络模式（对应设置页「网络连接模式」）。 */
enum class CleartextMode {
    /** 安全模式（默认）：仅 HTTPS，明文 HTTP 只放行本机回环。 */
    SECURE,

    /** 局域网兼容模式：额外放行私网字面 IP 的明文 HTTP。 */
    LAN,
}

sealed interface HttpGateDecision {
    data object Allowed : HttpGateDecision
    data class Denied(val reason: String) : HttpGateDecision
}

/**
 * 云端请求的明文 HTTP 闸门（纯 JVM，单测覆盖判定矩阵）。
 *
 * 判定规则见计划书 §9.5：
 * - HTTPS：放行（仍需是合法 URL）；
 * - 明文 HTTP：
 *   - [CleartextMode.SECURE]：仅 `localhost` / `127.0.0.1` / `::1`；
 *   - [CleartextMode.LAN]：在 SECURE 基础上放行私网字面 IP（`127.0.0.0/8`、`10.0.0.0/8`、
 *     `172.16.0.0/12`、`192.168.0.0/16`、`::1`、`fc00::/7`）；公网 IP 与普通域名仍拒绝；
 *   - 两种模式下都叠加用户自定义允许的 origin 列表（精确到 `http://<host>:<port>`，不支持通配符）。
 *
 * 调用方必须在**每次请求前**以及**每一跳重定向前**各调用一次 [check]，
 * 否则 HTTPS 接口 302 跳到未授权 HTTP 地址即可绕过闸门。
 *
 * 规范化策略：只接受严格点分十进制 IPv4 与标准 IPv6；`127.1`、`2130706433`、`0x7f000001`、
 * `0177.0.0.1` 这类 inet_aton 风格写法一律拒绝，不做猜测性解析（防止绕过私网判定）。
 */
class CloudHttpGate(
    private val mode: CleartextMode = CleartextMode.SECURE,
    customCleartextOrigins: Collection<String> = emptyList(),
) {
    /** 仅保留合法且已规范化的自定义 origin，非法条目直接丢弃。 */
    private val customOrigins: Set<String> =
        customCleartextOrigins.mapNotNull { normalizeOrigin(it) }.toSet()

    fun check(rawUrl: String): HttpGateDecision {
        if (rawUrl.any { it.isISOControl() }) return HttpGateDecision.Denied("地址包含控制字符")
        val url = rawUrl.trim()
        if (url.isEmpty()) return HttpGateDecision.Denied("地址为空")
        if (url.any { it.isWhitespace() }) {
            return HttpGateDecision.Denied("地址包含空白字符")
        }
        val uri = runCatching { URI(url) }.getOrNull()
            ?: return HttpGateDecision.Denied("地址格式无效")
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
            ?: return HttpGateDecision.Denied("缺少协议")
        if (scheme != "https" && scheme != "http") {
            return HttpGateDecision.Denied("仅支持 http / https 协议")
        }
        if (!uri.userInfo.isNullOrEmpty()) {
            return HttpGateDecision.Denied("地址不允许包含用户信息（user@host）")
        }
        val rawHost = uri.host ?: return HttpGateDecision.Denied("地址缺少主机名")
        val host = canonicalHost(rawHost) ?: return HttpGateDecision.Denied("主机名格式无效或不受支持")
        val port = when {
            uri.port == -1 -> if (scheme == "https") 443 else 80
            uri.port in 1..65535 -> uri.port
            else -> return HttpGateDecision.Denied("端口无效")
        }

        if (scheme == "https") return HttpGateDecision.Allowed

        // 以下均为明文 HTTP。
        val origin = "http://${host.display}:$port"
        if (origin in customOrigins) return HttpGateDecision.Allowed

        return when (host.kind) {
            HostKind.LOOPBACK_NAME -> HttpGateDecision.Allowed
            HostKind.IPV4 -> decideIpv4(host.bytes) ?: HttpGateDecision.Denied(
                "明文 HTTP 仅允许本机回环地址；如需连接该地址请在「自定义允许的 HTTP 地址」中添加 $origin",
            )
            HostKind.IPV6 -> decideIpv6(host.bytes) ?: HttpGateDecision.Denied(
                "明文 HTTP 仅允许本机回环地址；如需连接该地址请在「自定义允许的 HTTP 地址」中添加 $origin",
            )
            HostKind.DOMAIN -> HttpGateDecision.Denied(
                "明文 HTTP 不允许普通域名，请改用 HTTPS 或在「自定义允许的 HTTP 地址」中添加 $origin",
            )
        }
    }

    fun isAllowed(rawUrl: String): Boolean = check(rawUrl) is HttpGateDecision.Allowed

    private fun decideIpv4(bytes: IntArray): HttpGateDecision? {
        val a = bytes[0]
        val b = bytes[1]
        if (mode == CleartextMode.SECURE) {
            return if (a == 127 && b == 0 && bytes[2] == 0 && bytes[3] == 1) HttpGateDecision.Allowed else null
        }
        val private = a == 127 ||
            a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168)
        return if (private) HttpGateDecision.Allowed else null
    }

    private fun decideIpv6(bytes: IntArray): HttpGateDecision? {
        // IPv4-mapped（::ffff:a.b.c.d）按内嵌 IPv4 规则判定。
        if (isV4Mapped(bytes)) {
            return decideIpv4(intArrayOf(bytes[12], bytes[13], bytes[14], bytes[15]))
        }
        if (isLoopbackV6(bytes)) return HttpGateDecision.Allowed
        if (mode == CleartextMode.LAN && (bytes[0] and 0xFE) == 0xFC) return HttpGateDecision.Allowed
        return null
    }

    /** 规范化后的主机。 */
    private data class CanonicalHost(val display: String, val kind: HostKind, val bytes: IntArray)

    private enum class HostKind { LOOPBACK_NAME, IPV4, IPV6, DOMAIN }

    companion object {
        private val IPV4_SHAPE = Regex("^[0-9.]+$")
        private val HEX_OR_INT_SHAPE = Regex("^(0x[0-9a-f]+|[0-9]+)$")
        private val DOMAIN_LABEL = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$")
        private val OCTET = Regex("^(0|[1-9][0-9]{0,2})$")

        /**
         * 把用户输入规范化为 `http://<host>:<port>`；非法、带路径/参数/通配符的条目返回 null。
         * 省略端口按 HTTP 归一为 80；域名小写；IPv6 保留方括号。
         */
        fun normalizeOrigin(raw: String): String? {
            val s = raw.trim()
            if (s.isEmpty() || s.any { it.isWhitespace() || it.isISOControl() }) return null
            if (s.contains('*')) return null
            val uri = runCatching { URI(s) }.getOrNull() ?: return null
            if (!uri.scheme.equals("http", ignoreCase = true)) return null
            if (!uri.userInfo.isNullOrEmpty()) return null
            if (!uri.rawPath.isNullOrEmpty() && uri.rawPath != "/") return null
            if (uri.rawQuery != null || uri.rawFragment != null) return null
            val rawHost = uri.host ?: return null
            val host = canonicalHost(rawHost) ?: return null
            val port = when {
                uri.port == -1 -> 80
                uri.port in 1..65535 -> uri.port
                else -> return null
            }
            return "http://${host.display}:$port"
        }

        private fun canonicalHost(rawHost: String): CanonicalHost? {
            val lower = rawHost.lowercase(Locale.ROOT).removeSuffix(".")
            if (lower.isEmpty()) return null

            if (lower.startsWith("[") && lower.endsWith("]")) {
                val inner = lower.substring(1, lower.length - 1)
                val bytes = parseIpv6(inner) ?: return null
                return CanonicalHost("[$inner]", HostKind.IPV6, bytes)
            }
            if (lower.contains(':')) {
                // 未加方括号的 IPv6 不合法（URI.host 通常为 null，此处兜底）。
                return null
            }
            if (lower == "localhost") {
                return CanonicalHost("localhost", HostKind.LOOPBACK_NAME, IntArray(0))
            }
            if (IPV4_SHAPE.matches(lower)) {
                val bytes = parseIpv4Strict(lower) ?: return null
                return CanonicalHost(lower, HostKind.IPV4, bytes)
            }
            // 整数 / 十六进制形式的 IP 编码（inet_aton 兼容写法）一律拒绝。
            if (HEX_OR_INT_SHAPE.matches(lower)) return null
            val labels = lower.split('.')
            if (labels.size > 253 || labels.any { !DOMAIN_LABEL.matches(it) }) return null
            return CanonicalHost(lower, HostKind.DOMAIN, IntArray(0))
        }

        private fun parseIpv4Strict(host: String): IntArray? {
            val parts = host.split('.')
            if (parts.size != 4) return null
            val bytes = IntArray(4)
            for (i in 0 until 4) {
                if (!OCTET.matches(parts[i])) return null
                val v = parts[i].toInt()
                if (v > 255) return null
                bytes[i] = v
            }
            return bytes
        }

        private fun parseIpv6(host: String): IntArray? {
            if (host.isEmpty()) return null
            val doubleColon = host.indexOf("::")
            if (doubleColon >= 0 && host.indexOf("::", doubleColon + 2) >= 0) return null

            val head: List<String>
            val tail: List<String>
            if (doubleColon >= 0) {
                val left = host.substring(0, doubleColon)
                val right = host.substring(doubleColon + 2)
                head = if (left.isEmpty()) emptyList() else left.split(':')
                tail = if (right.isEmpty()) emptyList() else right.split(':')
            } else {
                head = host.split(':')
                tail = emptyList()
            }

            val groups = ArrayList<Int>(8)
            fun pushParts(parts: List<String>, allowTrailingV4: Boolean): Boolean {
                for ((idx, part) in parts.withIndex()) {
                    if (part.isEmpty()) return false
                    if (allowTrailingV4 && idx == parts.lastIndex && part.contains('.')) {
                        val v4 = parseIpv4Strict(part) ?: return false
                        groups.add((v4[0] shl 8) or v4[1])
                        groups.add((v4[2] shl 8) or v4[3])
                    } else {
                        if (part.length > 4 || !part.all { it in '0'..'9' || it in 'a'..'f' }) return false
                        groups.add(part.toInt(16))
                    }
                }
                return true
            }

            if (doubleColon >= 0) {
                if (!pushParts(head, allowTrailingV4 = false)) return null
                val leftGroups = groups.size
                if (!pushParts(tail, allowTrailingV4 = true)) return null
                val rightGroups = groups.size - leftGroups
                if (leftGroups + rightGroups > 8) return null
                if (leftGroups + rightGroups == 8) return null // `::` 至少压缩一组
                val out = ArrayList<Int>(8)
                out.addAll(groups.subList(0, leftGroups))
                repeat(8 - leftGroups - rightGroups) { out.add(0) }
                out.addAll(groups.subList(leftGroups, groups.size))
                return toBytes(out)
            }
            if (!pushParts(head, allowTrailingV4 = true)) return null
            return if (groups.size == 8) toBytes(groups) else null
        }

        /** 8 个 16-bit 组展开为 16 字节（大端），供网段判定使用。 */
        private fun toBytes(groups: List<Int>): IntArray {
            val bytes = IntArray(16)
            for (i in 0 until 8) {
                bytes[i * 2] = (groups[i] ushr 8) and 0xFF
                bytes[i * 2 + 1] = groups[i] and 0xFF
            }
            return bytes
        }

        private fun isLoopbackV6(bytes: IntArray): Boolean {
            for (i in 0 until 15) if (bytes[i] != 0) return false
            return bytes[15] == 1
        }

        private fun isV4Mapped(bytes: IntArray): Boolean {
            for (i in 0 until 10) if (bytes[i] != 0) return false
            return bytes[10] == 0xFF && bytes[11] == 0xFF
        }
    }
}
