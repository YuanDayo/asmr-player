package com.kiite.player.transfer

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * 一键换机的线路协议（纯 JVM，可在单元测试里直接跑）。
 *
 * 两台设备之间只有一条 TCP 连接，报文统一是「4 字节大端长度 + UTF-8 JSON」的帧；
 * 文件内容跟在 Manifest 之后，按 Manifest 里的顺序、每个文件恰好 `size` 字节，
 * 不再额外加帧头 —— 大文件（音频）走的是纯流拷贝，不会把内存吃爆。
 *
 * 握手顺序：
 *   接收端 → Hello(code, deviceName)
 *   发送端 → Reply(ok, message, manifest)      // 配对码不对时 ok=false，连接关闭，等待下一台
 *   接收端 → Go                                // 确认开始接收（此时才创建目标目录）
 *   发送端 → 依次发送 files 与 appData 的原始字节
 *   发送端 → Done(ok, message)
 *
 * 「有线 / 无线」在传输层没有区别：同一 Wi-Fi / 热点、USB 网络共享（RNDIS/NCM）
 * 都是普通 IP 链路，走同一份协议；界面只负责把网卡地址标成「无线」还是「有线」。
 */
object TransferProtocol {

    /** 发送端 TCP 服务端口（接收端连这里）。 */
    const val SERVICE_PORT = 47821

    /** UDP 发现端口：发送端周期广播自己，接收端监听。 */
    const val DISCOVERY_PORT = 47822

    const val HELLO_MAGIC = "KIITE-TRANSFER/1"
    const val DISCOVER_MAGIC = "KIITE-DISCOVER/1"

    /** 单帧上限：Manifest 里带整份备份 JSON（含头像 base64），给足 16MB，防止畸形包打爆内存。 */
    private const val MAX_FRAME_BYTES = 16 * 1024 * 1024

    const val CODE_LENGTH = 6

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    data class Hello(
        val magic: String = HELLO_MAGIC,
        val code: String = "",
        val deviceName: String = "",
    )

    @Serializable
    data class Manifest(
        val appVersion: String = "",
        val deviceName: String = "",
        val backupJson: String = "",
        /** 曲库文件（相对曲库根目录）。 */
        val files: List<Entry> = emptyList(),
        /** 应用内部数据（相对应用 filesDir，白名单收集）。 */
        val appData: List<Entry> = emptyList(),
        val totalBytes: Long = 0L,
    )

    @Serializable
    data class Entry(
        val path: String = "",
        val size: Long = 0L,
        /** 逐文件 SHA-256（小写十六进制）；旧版本清单没有该字段时为空，接收端跳过摘要校验。 */
        val sha256: String = "",
    )

    @Serializable
    data class Reply(
        val ok: Boolean = false,
        val message: String = "",
        val manifest: Manifest? = null,
    )

    @Serializable
    data class Done(
        val ok: Boolean = true,
        val message: String = "",
    )

    /** 发现报文：发送端广播的「我在这里」。 */
    @Serializable
    data class Beacon(
        val magic: String = DISCOVER_MAGIC,
        val deviceName: String = "",
        val port: Int = SERVICE_PORT,
        val appVersion: String = "",
    )

    /** 生成 6 位数字配对码（100000..999999），避免前导零在界面上被当成位数不一致。 */
    fun randomCode(): String = (100000..999999).random().toString()

    fun encodeManifest(m: Manifest): String = json.encodeToString(m)
    fun decodeManifest(text: String): Manifest = json.decodeFromString(text)
    fun encodeHello(h: Hello): String = json.encodeToString(h)
    fun decodeHello(text: String): Hello = json.decodeFromString(text)
    fun encodeReply(r: Reply): String = json.encodeToString(r)
    fun decodeReply(text: String): Reply = json.decodeFromString(text)
    fun encodeDone(d: Done): String = json.encodeToString(d)
    fun decodeDone(text: String): Done = json.decodeFromString(text)
    fun encodeBeacon(b: Beacon): String = json.encodeToString(b)
    fun decodeBeacon(text: String): Beacon? =
        runCatching { json.decodeFromString<Beacon>(text) }.getOrNull()
            ?.takeIf { it.magic == DISCOVER_MAGIC }

    /** 写一帧（长度前缀 + UTF-8 文本），并 flush。 */
    @Throws(IOException::class)
    fun writeFrame(out: OutputStream, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val data = DataOutputStream(out)
        data.writeInt(bytes.size)
        data.write(bytes)
        data.flush()
    }

    /** 读一帧；对端在帧边界正常关闭（EOF）时返回 null，半截帧/超大帧抛 [IOException]。 */
    @Throws(IOException::class)
    fun readFrame(input: InputStream): String? {
        val data = DataInputStream(input)
        val len = try {
            data.readInt()
        } catch (e: java.io.EOFException) {
            return null
        }
        if (len <= 0 || len > MAX_FRAME_BYTES) throw IOException("报文长度异常：$len")
        val buf = ByteArray(len)
        data.readFully(buf)
        return String(buf, Charsets.UTF_8)
    }

    /**
     * 把一条相对路径规整成安全形式；绝对路径、`..`、盘符、NUL 一律拒绝（返回 null）。
     *
     * 接收端拿它挡住「旧机发来 ../../Android/data/... 这种越界路径」——
     * 换机是两台设备之间互相信任的传输，但协议层不能假设对端一定规整。
     */
    fun safeRelative(raw: String): String? {
        val normalized = raw.replace('\\', '/').trim()
        if (normalized.isEmpty() || normalized.startsWith("/") || normalized.contains('\u0000')) return null
        val parts = normalized.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty()) return null
        if (parts.any { it == ".." || it.contains(':') }) return null
        return parts.joinToString("/")
    }

    /** 路径是否藏在目标目录里（canonical 校验，防符号链接/拼接穿越）。 */
    @Throws(IOException::class)
    fun isInside(root: java.io.File, target: java.io.File): Boolean {
        val rootPath = root.canonicalFile.path + java.io.File.separator
        val targetPath = target.canonicalFile.path
        return targetPath.startsWith(rootPath)
    }

    /** 计算文件 SHA-256（小写十六进制；流式读取，不把大文件读进内存）。 */
    @Throws(IOException::class)
    fun sha256File(file: java.io.File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(256 * 1024)
        java.io.FileInputStream(file).use { ins ->
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** 校验值与期望值比较（忽略大小写）；期望值为空表示旧清单未提供摘要，不做校验。 */
    fun digestMatches(expected: String, actual: String): Boolean {
        val want = expected.trim().lowercase()
        return want.isEmpty() || want == actual.trim().lowercase()
    }
}
