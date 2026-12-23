package com.kiite.player.transfer

import android.content.Context
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** 发送端在界面上展示的一条可连接地址。 */
data class TransferAddress(
    val label: String,
    val host: String,
    val port: Int,
    val wired: Boolean,
)

/** 接收端发现到的一台「正在发送」的设备。 */
data class TransferDevice(
    val name: String,
    val host: String,
    val port: Int,
    val appVersion: String,
)

/** 一次传输的进度快照（UI 用）。 */
data class TransferProgress(
    val bytesDone: Long,
    val bytesTotal: Long,
    val filesDone: Int,
    val filesTotal: Int,
    val currentName: String,
)

/** 待发送的整包内容：Manifest 负责「清单」，两个 File 列表与清单顺序一一对应。 */
data class TransferPayload(
    val manifest: TransferProtocol.Manifest,
    val files: List<File>,
    val appData: List<File>,
)

/** 接收完成的回执。 */
data class TransferResult(
    val manifest: TransferProtocol.Manifest,
    val libraryRoot: File?,
    val filesWritten: Int,
    val skippedFiles: Int,
    val bytesWritten: Long,
)

/**
 * 一键换机的传输引擎：文件收集、本机地址、UDP 发现、TCP 发送 / 接收。
 *
 * 不持有任何界面状态；进度与阶段通过回调交给 ViewModel 落成 StateFlow。
 * 所有阻塞 IO 都在 [Dispatchers.IO] 上跑，发送端靠短超时轮询响应协程取消。
 */
object TransferEngine {

    private const val COPY_BUFFER = 256 * 1024
    private const val MAX_APP_DATA_FILE = 32L * 1024 * 1024
    private const val MAX_APP_DATA_TOTAL = 256L * 1024 * 1024
    private const val PROGRESS_INTERVAL_MS = 120L

    /** 应用内部数据白名单（相对 filesDir）。不带 DataStore 本体、缓存、日志、原始音频备份。 */
    private val APP_DATA_FILES = listOf(
        "bookmarks.json",
        "history.json",
        "progress.json",
        "reading_positions.json",
        "ratings.txt",
        "tags.json",
        "work-meta.json",
        "script_calibration.json",
        "script_relation_anchors.json",
        "search_history.json",
        "smart-collections.json",
        "manual-links.json",
        "hidden-projects.json",
        "ignored-script-tracks.json",
        "custom-covers.json",
        "dlsite-works.json",
        "dlsite-purchases.json",
        "dlsite-title-links.json",
        "dlsite-cookies.json",
        "downloaded-codes.txt",
        "download_tasks.json",
        "avatar.jpg",
        "custom-background.img",
    )

    private val APP_DATA_DIRS = listOf(
        "custom-covers",
        "imported-scripts",
    )

    fun deviceName(): String {
        val maker = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        return when {
            maker.isEmpty() && model.isEmpty() -> "Android 设备"
            model.startsWith(maker, ignoreCase = true) || maker.isEmpty() -> model
            else -> "$maker $model"
        }
    }

    /**
     * 本机可被对端连接的地址。
     *
     * 无线（wlan / 热点 ap / 热点共享）和有线（USB 网络共享 usb/rndis/ncm、以太网 eth）走同一条
     * TCP 协议，只是网卡不同 —— 这里按网卡名标出来，界面直接给用户选。
     */
    fun addresses(port: Int = TransferProtocol.SERVICE_PORT): List<TransferAddress> {
        val out = ArrayList<TransferAddress>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return out
        while (interfaces.hasMoreElements()) {
            val ni = interfaces.nextElement()
            val up = runCatching { ni.isUp }.getOrDefault(false)
            if (!up || runCatching { ni.isLoopback }.getOrDefault(true)) continue
            val name = ni.name.orEmpty()
            val lower = name.lowercase()
            val wired = lower.startsWith("usb") || lower.startsWith("rndis") ||
                lower.startsWith("ncm") || lower.startsWith("eth")
            val label = when {
                wired -> "有线 · USB 网络共享"
                lower.startsWith("ap") || lower.startsWith("swlan") || lower.startsWith("softap") -> "无线 · 本机热点"
                else -> "无线 · 同一 Wi-Fi"
            }
            val addrs = runCatching { ni.interfaceAddresses }.getOrNull().orEmpty()
            for (ia in addrs) {
                val addr = ia.address
                if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                    out += TransferAddress(label, addr.hostAddress ?: continue, port, wired)
                }
            }
        }
        // 有线排前：USB 数据线直连往往是最稳的一条链路
        return out.distinctBy { it.host }.sortedBy { if (it.wired) 0 else 1 }
    }

    /** 收集曲库根目录下的本地文件（跳过隐藏项与临时文件）；根目录无效时返回空。 */
    fun collectLibraryFiles(root: File?): List<File> {
        if (root == null || !root.isDirectory) return emptyList()
        val out = ArrayList<File>()
        val stack = ArrayDeque<File>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (f in children) {
                val n = f.name
                if (n.startsWith(".") || n.endsWith(".kiite-tmp")) continue
                if (f.isDirectory) {
                    // 曲库根直接选了整机存储（/sdcard 这类）时，顶层 Android/ 是别的应用的数据与 obb：
                    // 不属于曲库，体积可能很大，新机上也写不进去 —— 换机时跳过。
                    if (dir == root && n.equals("Android", ignoreCase = true)) continue
                    if (f.canRead()) stack.add(f)
                } else if (f.isFile) {
                    out.add(f)
                }
            }
        }
        return out.sortedBy { it.absolutePath }
    }

    /** 收集应用内部数据白名单文件（书签/进度/历史/标签/已购/自定义封面与导入台本等）。 */
    fun collectAppData(context: Context): List<File> {
        val base = context.filesDir ?: return emptyList()
        val out = ArrayList<File>()
        var total = 0L
        fun add(f: File) {
            if (!f.isFile || f.length() <= 0L || f.length() > MAX_APP_DATA_FILE) return
            if (total + f.length() > MAX_APP_DATA_TOTAL) return
            total += f.length()
            out.add(f)
        }
        for (name in APP_DATA_FILES) add(File(base, name))
        for (dirName in APP_DATA_DIRS) {
            val dir = File(base, dirName)
            if (!dir.isDirectory) continue
            val files = dir.listFiles() ?: continue
            for (f in files) {
                if (f.isFile && !f.name.startsWith(".")) add(f)
            }
        }
        return out
    }

    /** 相对路径（统一用 `/` 作分隔符）。 */
    fun relativePath(base: File, file: File): String =
        file.absolutePath.removePrefix(base.absolutePath).trimStart(File.separatorChar, '/')
            .replace(File.separatorChar, '/')

    /** 组装 Manifest；调用方负责保证 [files] 与曲库根目录一致、[appData] 与 filesDir 一致。 */
    fun buildManifest(
        backupJson: String,
        deviceName: String,
        appVersion: String,
        libraryRoot: File?,
        includeFiles: Boolean,
        libraryFiles: List<File>,
        appData: List<File>,
        context: Context,
    ): TransferProtocol.Manifest {
        val fileEntries = if (includeFiles && libraryRoot != null) {
            libraryFiles.map {
                TransferProtocol.Entry(
                    path = relativePath(libraryRoot, it),
                    size = it.length(),
                    sha256 = TransferProtocol.sha256File(it),
                )
            }
        } else {
            emptyList()
        }
        val appEntries = appData.map {
            TransferProtocol.Entry(
                path = relativePath(context.filesDir, it),
                size = it.length(),
                sha256 = TransferProtocol.sha256File(it),
            )
        }
        val total = fileEntries.sumOf { it.size } + appEntries.sumOf { it.size }
        return TransferProtocol.Manifest(
            appVersion = appVersion,
            deviceName = deviceName,
            backupJson = backupJson,
            files = fileEntries,
            appData = appEntries,
            totalBytes = total,
        )
    }

    // ------------------------------------------------------------------
    // 发送端
    // ------------------------------------------------------------------

    /**
     * 作为旧手机等待一台新手机接入并完成整包发送（只服务一台）。
     *
     * @param onWaiting 服务已就绪（界面显示配对码与地址）
     * @param onConnected 配对成功、开始发送前
     * @param onProgress 发送进度
     * @return 接收端设备名
     */
    suspend fun serve(
        payload: TransferPayload,
        code: String,
        port: Int = TransferProtocol.SERVICE_PORT,
        onWaiting: (List<TransferAddress>) -> Unit = {},
        onConnected: (String) -> Unit = {},
        onProgress: (TransferProgress) -> Unit = {},
    ): String = withContext(Dispatchers.IO) {
        val server = ServerSocket()
        server.reuseAddress = true
        server.bind(InetSocketAddress(port))
        server.soTimeout = 500
        val beaconJob = launchBeacon(port, payload.manifest.deviceName)
        try {
            onWaiting(addresses(port))
            while (true) {
                ensureActive()
                val client: Socket = try {
                    server.accept()
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val accepted = handleClient(client, payload, code, onConnected, onProgress)
                if (accepted != null) return@withContext accepted
            }
        } finally {
            beaconJob.cancel()
            runCatching { server.close() }
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable")
    }

    /** 处理一条接入连接；配对码不对返回 null（继续等下一台）。 */
    private suspend fun handleClient(
        client: Socket,
        payload: TransferPayload,
        code: String,
        onConnected: (String) -> Unit,
        onProgress: (TransferProgress) -> Unit,
    ): String? {
        try {
            client.soTimeout = 30_000
            val input = client.getInputStream()
            val out = client.getOutputStream()
            val helloText = TransferProtocol.readFrame(input) ?: return null
            val hello = runCatching { TransferProtocol.decodeHello(helloText) }.getOrNull() ?: return null
            if (hello.magic != TransferProtocol.HELLO_MAGIC || hello.code != code) {
                runCatching {
                    TransferProtocol.writeFrame(
                        out,
                        TransferProtocol.encodeReply(
                            TransferProtocol.Reply(ok = false, message = "配对码不正确，请在新手机上重新输入"),
                        ),
                    )
                }
                return null
            }
            TransferProtocol.writeFrame(
                out,
                TransferProtocol.encodeReply(TransferProtocol.Reply(ok = true, manifest = payload.manifest)),
            )
            val go = TransferProtocol.readFrame(input)
            if (go != "GO") return null
            val peerName = hello.deviceName.ifBlank { "新手机" }
            onConnected(peerName)
            sendAll(out, payload, onProgress)
            TransferProtocol.writeFrame(out, TransferProtocol.encodeDone(TransferProtocol.Done(ok = true)))
            return peerName
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw IOException(e.message ?: "连接中断", e)
        } finally {
            runCatching { client.close() }
        }
    }

    private fun sendAll(
        out: OutputStream,
        payload: TransferPayload,
        onProgress: (TransferProgress) -> Unit,
    ) {
        val entries = payload.manifest.files + payload.manifest.appData
        val all = payload.files + payload.appData
        val totalBytes = entries.sumOf { it.size }
        val totalFiles = entries.size
        var doneBytes = 0L
        var doneFiles = 0
        var lastReport = 0L
        val buf = ByteArray(COPY_BUFFER)
        onProgress(TransferProgress(0L, totalBytes, 0, totalFiles, ""))
        for (i in entries.indices) {
            val entry = entries[i]
            val file = all.getOrNull(i)
            if (file == null || !file.isFile) throw IOException("清单里的文件已不存在：${entry.path}")
            var remaining = entry.size
            FileInputStream(file).use { ins ->
                while (remaining > 0L) {
                    val want = minOf(buf.size.toLong(), remaining).toInt()
                    val n = ins.read(buf, 0, want)
                    if (n < 0) throw IOException("文件读取提前结束：${entry.path}")
                    out.write(buf, 0, n)
                    remaining -= n
                    doneBytes += n
                    val now = System.currentTimeMillis()
                    if (now - lastReport >= PROGRESS_INTERVAL_MS) {
                        lastReport = now
                        onProgress(TransferProgress(doneBytes, totalBytes, doneFiles, totalFiles, entry.path))
                    }
                }
            }
            doneFiles++
            onProgress(TransferProgress(doneBytes, totalBytes, doneFiles, totalFiles, entry.path))
        }
        out.flush()
    }

    /** 周期广播自己的存在，接收端开着「查找」就能看到。 */
    private fun kotlinx.coroutines.CoroutineScope.launchBeacon(port: Int, deviceName: String): Job = launch {
        val sock = runCatching { DatagramSocket() }.getOrNull() ?: return@launch
        runCatching { sock.broadcast = true }
        val payload = TransferProtocol.encodeBeacon(
            TransferProtocol.Beacon(deviceName = deviceName, port = port, appVersion = com.kiite.player.AppInfo.VERSION_NAME),
        ).toByteArray(Charsets.UTF_8)
        val targets = ArrayList<InetAddress>()
        runCatching { targets += InetAddress.getByName("255.255.255.255") }
        runCatching { broadcastAddresses() }.getOrNull()?.let { targets += it }
        try {
            while (isActive) {
                for (addr in targets.distinct()) {
                    runCatching {
                        sock.send(DatagramPacket(payload, payload.size, addr, TransferProtocol.DISCOVERY_PORT))
                    }
                }
                delay(1200)
            }
        } finally {
            runCatching { sock.close() }
        }
    }

    private fun broadcastAddresses(): List<InetAddress> {
        val out = ArrayList<InetAddress>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return out
        while (interfaces.hasMoreElements()) {
            val ni = interfaces.nextElement()
            val addrs = runCatching { ni.interfaceAddresses }.getOrNull() ?: continue
            for (ia in addrs) {
                val b = ia.broadcast ?: continue
                if (b is Inet4Address) out += b
            }
        }
        return out
    }

    // ------------------------------------------------------------------
    // 接收端
    // ------------------------------------------------------------------

    /**
     * 监听发现广播，持续 [timeoutMs]；每发现一台新设备就回调一次当前列表。
     */
    suspend fun discover(
        timeoutMs: Long = 4500,
        onFound: (List<TransferDevice>) -> Unit,
    ): List<TransferDevice> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, TransferDevice>()
        val sock = DatagramSocket(null)
        sock.reuseAddress = true
        sock.broadcast = true
        sock.soTimeout = 400
        sock.bind(InetSocketAddress(TransferProtocol.DISCOVERY_PORT))
        val deadline = System.currentTimeMillis() + timeoutMs
        val buf = ByteArray(2048)
        try {
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buf, buf.size)
                try {
                    sock.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (e: IOException) {
                    break
                }
                val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                val beacon = TransferProtocol.decodeBeacon(text) ?: continue
                val host = packet.address?.hostAddress ?: continue
                val key = beacon.deviceName + "@" + host
                val device = TransferDevice(
                    name = beacon.deviceName.ifBlank { "旧手机" },
                    host = host,
                    port = beacon.port.takeIf { it > 0 } ?: TransferProtocol.SERVICE_PORT,
                    appVersion = beacon.appVersion,
                )
                if (found.put(key, device) == null) {
                    val snapshot = found.values.toList()
                    withContext(Dispatchers.Main) { onFound(snapshot) }
                }
            }
        } finally {
            runCatching { sock.close() }
        }
        found.values.toList()
    }

    /**
     * 作为新手机连接旧手机并接收整包。
     *
     * @param libraryRoot 曲库文件落盘根目录（由用户在界面上选择；为 null 且清单带曲库文件时报错）
     */
    suspend fun receive(
        host: String,
        port: Int,
        code: String,
        deviceName: String,
        libraryRoot: File?,
        filesDir: File,
        onProgress: (TransferProgress) -> Unit,
    ): TransferResult = withContext(Dispatchers.IO) {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(host.trim(), port), 8000)
            socket.soTimeout = 30_000
            val input = socket.getInputStream()
            val out = socket.getOutputStream()
            TransferProtocol.writeFrame(
                out,
                TransferProtocol.encodeHello(
                    TransferProtocol.Hello(code = code.trim(), deviceName = deviceName),
                ),
            )
            val replyText = TransferProtocol.readFrame(input) ?: throw IOException("对方没有回应，请确认旧手机还在等待")
            val reply = TransferProtocol.decodeReply(replyText)
            if (!reply.ok) throw IOException(reply.message.ifBlank { "对方拒绝了连接" })
            val manifest = reply.manifest ?: throw IOException("对方没有发来传输清单")

            val hasLibraryFiles = manifest.files.isNotEmpty()
            if (hasLibraryFiles && libraryRoot == null) throw IOException("请先选择新手机的曲库保存目录")

            val entries = manifest.files + manifest.appData
            val targets = ArrayList<File>(entries.size)
            for (e in manifest.files) {
                val rel = TransferProtocol.safeRelative(e.path) ?: throw IOException("传输清单包含不安全路径：${e.path}")
                if (e.size < 0) throw IOException("传输清单里的文件大小异常：${e.path}")
                val dest = File(libraryRoot, rel)
                if (!TransferProtocol.isInside(libraryRoot!!, dest)) {
                    throw IOException("传输清单里的路径越出了保存目录：${e.path}")
                }
                targets.add(dest)
            }
            for (e in manifest.appData) {
                val rel = TransferProtocol.safeRelative(e.path) ?: throw IOException("传输清单包含不安全路径：${e.path}")
                if (e.size < 0) throw IOException("传输清单里的文件大小异常：${e.path}")
                val dest = File(filesDir, rel)
                if (!TransferProtocol.isInside(filesDir, dest)) {
                    throw IOException("传输清单里的路径越出了应用目录：${e.path}")
                }
                targets.add(dest)
            }

            TransferProtocol.writeFrame(out, "GO")

            val totalBytes = entries.sumOf { it.size }
            var doneBytes = 0L
            var doneFiles = 0
            var written = 0
            var skipped = 0
            var lastReport = 0L
            val buf = ByteArray(COPY_BUFFER)
            onProgress(TransferProgress(0L, totalBytes, 0, entries.size, ""))

            for (i in entries.indices) {
                val entry = entries[i]
                val dest = targets[i]
                val expected = entry.sha256.trim().lowercase()
                // 跳过规则：同名同大小，且（清单带摘要时）内容摘要也一致；
                // 同名同大小但内容不同不再跳过，必须重新写入替换（D-09）。
                var skip = dest.isFile && dest.length() == entry.size
                if (skip && expected.isNotEmpty()) {
                    skip = runCatching {
                        TransferProtocol.digestMatches(expected, TransferProtocol.sha256File(dest))
                    }.getOrDefault(false)
                }
                var remaining = entry.size
                if (skip) {
                    // 已有同名同大小且校验一致的文件：只把流读掉，不重复写盘
                    skipped++
                    while (remaining > 0L) {
                        val want = minOf(buf.size.toLong(), remaining).toInt()
                        val n = input.read(buf, 0, want)
                        if (n < 0) throw IOException("连接中断：${entry.path}")
                        remaining -= n
                        doneBytes += n
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= PROGRESS_INTERVAL_MS) {
                            lastReport = now
                            onProgress(TransferProgress(doneBytes, totalBytes, doneFiles, entries.size, entry.path))
                        }
                    }
                } else {
                    val parent = dest.parentFile
                    if (parent != null && !parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
                        throw IOException("无法创建目录：${parent.absolutePath}")
                    }
                    val tmp = File(parent, dest.name + ".kiite-tmp")
                    try {
                        val digest = if (expected.isNotEmpty()) MessageDigest.getInstance("SHA-256") else null
                        FileOutputStream(tmp).use { fos ->
                            while (remaining > 0L) {
                                val want = minOf(buf.size.toLong(), remaining).toInt()
                                val n = input.read(buf, 0, want)
                                if (n < 0) throw IOException("连接中断：${entry.path}")
                                fos.write(buf, 0, n)
                                digest?.update(buf, 0, n)
                                remaining -= n
                                doneBytes += n
                                val now = System.currentTimeMillis()
                                if (now - lastReport >= PROGRESS_INTERVAL_MS) {
                                    lastReport = now
                                    onProgress(TransferProgress(doneBytes, totalBytes, doneFiles, entries.size, entry.path))
                                }
                            }
                            fos.flush()
                            runCatching { fos.fd.sync() }
                        }
                        if (digest != null) {
                            val actual = digest.digest().joinToString("") { "%02x".format(it) }
                            if (!TransferProtocol.digestMatches(expected, actual)) {
                                throw IOException("文件校验不一致：${entry.path}（传输可能损坏，请重试）")
                            }
                        }
                        replaceAtomically(tmp, dest)
                        written++
                    } finally {
                        if (tmp.exists()) runCatching { tmp.delete() }
                    }
                }
                doneFiles++
                onProgress(TransferProgress(doneBytes, totalBytes, doneFiles, entries.size, entry.path))
            }

            val doneText = TransferProtocol.readFrame(input) ?: throw IOException("连接中断，传输没有收完")
            val done = runCatching { TransferProtocol.decodeDone(doneText) }.getOrNull()
            if (done == null || !done.ok) throw IOException(done?.message?.ifBlank { "旧手机报告发送失败" } ?: "收尾确认无效")

            TransferResult(
                manifest = manifest,
                libraryRoot = libraryRoot,
                filesWritten = written,
                skippedFiles = skipped,
                bytesWritten = doneBytes,
            )
        } finally {
            runCatching { socket.close() }
        }
    }

    /** 用临时文件原子替换目标文件；不先删目标，避免中断时目标暂时缺失。 */
    private fun replaceAtomically(tmp: File, dest: File) {
        try {
            Files.move(
                tmp.toPath(),
                dest.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            // 极少数文件系统不支持原子替换时退回覆盖拷贝（仍先写临时文件、校验后再覆盖）
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
    }
}
