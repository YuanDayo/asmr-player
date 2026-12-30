package com.kiite.player.data.ai

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 单个模型的下载状态（界面按 modelId 订阅 [AiModelDownloader.states]）。 */
sealed interface AiDownloadState {
    val modelId: String

    data class Downloading(
        override val modelId: String,
        val fileName: String,
        val bytes: Long,
        val total: Long,
        val bytesPerSec: Long,
    ) : AiDownloadState

    data class Verifying(override val modelId: String, val fileName: String) : AiDownloadState
    data class Done(override val modelId: String) : AiDownloadState
    data class Paused(override val modelId: String, val bytes: Long, val total: Long) : AiDownloadState
    data class Failed(override val modelId: String, val reason: String) : AiDownloadState
}

/**
 * 模型按需下载器（仿 [com.kiite.player.update.UpdateDownloader]，但状态按模型隔离，不与 App 更新抢占）。
 *
 * - 只有用户点「下载」才会调用 [start]；不会自动下载；
 * - 写 `files/ai-models/.download/<modelId>/<file>.part`，`Range` 续传：206 追加、200 从头覆盖、416 清掉重来；
 * - 每次续传都从目录里的规范 URL 重新发起，让 ModelScope 重新签发带 `auth_key` 的 CDN 地址；
 * - 整文件 SHA-256 与目录一致才原子移动到正式目录，正式目录永远不出现半截或未校验文件；
 * - 多源顺序回退：一个源 404/超时/校验失败时换下一个 URL。
 */
class AiModelDownloader(
    private val catalog: AiModelCatalog,
    private val manager: AiModelManager,
    private val scope: CoroutineScope,
    /** 生产环境只允许 HTTPS；本地单测夹具用回环 HTTP 时可放开。 */
    private val requireHttps: Boolean = true,
    /** 磁盘空间检查（目录、需要的字节数）；单测可注入恒真。 */
    private val spaceCheck: (File, Long) -> Boolean = { dir, need ->
        dir.usableSpace >= need + SPACE_MARGIN_BYTES
    },
) {
    private val lock = Any()
    private val _states = MutableStateFlow<Map<String, AiDownloadState>>(emptyMap())
    val states: StateFlow<Map<String, AiDownloadState>> = _states.asStateFlow()

    private val jobs = HashMap<String, Job>()
    private val generations = HashMap<String, Int>()

    fun stateOf(modelId: String): AiDownloadState? = _states.value[modelId]

    /** 开始（或继续）下载一个模型；已在下载中则忽略重复点击。 */
    fun start(modelId: String) {
        val model = catalog.require(modelId)
        synchronized(lock) {
            val prev = jobs[modelId]
            if (prev != null && prev.isActive && !prev.isCancelled) return
            val gen = (generations[modelId] ?: 0) + 1
            generations[modelId] = gen
            _states.update { it + (modelId to AiDownloadState.Downloading(modelId, "准备下载", 0, -1, 0)) }
            jobs[modelId] = scope.launch {
                // 先等上一次被取消的任务彻底收尾，避免两个写入者交错写同一个 .part。
                prev?.join()
                runModel(gen, model)
            }
        }
    }

    /** 暂停下载：保留 `.part`，下次 [start] 续传。 */
    fun cancel(modelId: String) {
        synchronized(lock) {
            val cur = _states.value[modelId]
            if (cur !is AiDownloadState.Downloading && cur !is AiDownloadState.Verifying) return
            val progress = cur as? AiDownloadState.Downloading
            generations[modelId] = (generations[modelId] ?: 0) + 1
            _states.update { it + (modelId to AiDownloadState.Paused(modelId, progress?.bytes ?: 0, progress?.total ?: -1)) }
            jobs[modelId]?.cancel()
        }
    }

    /** 清掉某个模型的状态显示（例如下载成功/失败后用户关闭页面）。 */
    fun clearState(modelId: String) {
        synchronized(lock) {
            _states.update { it - modelId }
        }
    }

    private suspend fun runModel(gen: Int, model: AiModelEntry) {
        try {
            manager.ensureDirs(model)
            if (manager.isReady(model)) {
                publish(gen, model.modelId, AiDownloadState.Done(model.modelId))
                return
            }
            val need = manager.missingBytes(model)
            if (!spaceCheck(manager.rootDir, need)) {
                throw IOException("存储空间不足：还需要约 ${formatBytes(need)}（另需预留余量）")
            }
            for (file in model.files) {
                currentCoroutineContext().ensureActive()
                if (manager.isFileReady(model, file)) continue
                downloadFile(gen, model, file)
            }
            if (!manager.isReady(model)) throw IOException("模型文件不完整")
            manager.writeManifest(model)
            publish(gen, model.modelId, AiDownloadState.Done(model.modelId))
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            publish(
                gen,
                model.modelId,
                AiDownloadState.Failed(model.modelId, t.message?.takeIf { it.isNotBlank() } ?: "下载失败"),
            )
        }
    }

    private suspend fun downloadFile(gen: Int, model: AiModelEntry, file: AiModelFile) {
        var lastError = "没有可用的下载源"
        for (url in file.urls) {
            currentCoroutineContext().ensureActive()
            try {
                attemptDownload(gen, model, file, url)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: HashMismatchException) {
                manager.partFile(model, file).delete()
                lastError = e.message ?: "SHA-256 校验失败"
            } catch (e: SizeOverrunException) {
                manager.partFile(model, file).delete()
                lastError = e.message ?: "响应超出声明大小"
            } catch (e: IOException) {
                // 网络中断保留 .part 供续传；换下一个源也继续按已有 .part 续传
                lastError = e.message?.takeIf { it.isNotBlank() } ?: "网络连接中断"
            }
        }
        throw IOException(lastError)
    }

    private suspend fun attemptDownload(gen: Int, model: AiModelEntry, file: AiModelFile, url: String) {
        manager.ensureDirs(model)
        val part = manager.partFile(model, file)
        val parent = part.parentFile
        if (parent != null && !parent.isDirectory) parent.mkdirs()

        var restartedOnce = false
        while (true) {
            currentCoroutineContext().ensureActive()
            var existing = if (part.isFile) part.length() else 0L
            if (existing > file.sizeBytes) {
                part.delete()
                existing = 0L
            }
            val conn = openFollowingRedirects(url, existing)
            try {
                val code = conn.responseCode
                val append: Boolean
                when {
                    code == 416 && existing > 0L -> {
                        // 续传位置超过文件长度（例如远端文件被替换）：清掉半截文件从头来一次
                        part.delete()
                        if (restartedOnce) throw IOException("续传位置无效（HTTP 416）")
                        restartedOnce = true
                        continue
                    }
                    code == 206 && existing > 0L -> append = true
                    code == 200 -> append = false
                    else -> throw IOException("下载失败（HTTP $code）")
                }
                val offset = if (append) existing else 0L
                val contentLength = conn.contentLengthLong
                if (contentLength < 0L) throw IOException("服务器未返回文件大小，无法保证完整下载")
                val expected = offset + contentLength
                if (expected != file.sizeBytes) {
                    throw IOException("文件大小不符：期望 ${file.sizeBytes} B，服务器返回 $expected B")
                }
                if (!spaceCheck(manager.rootDir, contentLength)) {
                    throw IOException("存储空间不足：还需要约 ${formatBytes(contentLength)}（另需预留余量）")
                }

                var written = offset
                var lastTickNs = System.nanoTime()
                var lastTickBytes = written
                var speed = 0L
                publish(gen, model.modelId, AiDownloadState.Downloading(model.modelId, file.path, written, file.sizeBytes, 0L))

                FileOutputStream(part, append).use { out ->
                    conn.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            if (n > 0) {
                                out.write(buf, 0, n)
                                written += n
                                if (written > file.sizeBytes) {
                                    throw SizeOverrunException("响应超出声明大小 ${file.sizeBytes} B，已中止")
                                }
                            }
                            val now = System.nanoTime()
                            val dt = now - lastTickNs
                            if (dt >= 200_000_000L) {
                                val inst = ((written - lastTickBytes) * 1_000_000_000L) / dt
                                speed = if (speed <= 0L) inst else (speed * 3 + inst) / 4
                                lastTickNs = now
                                lastTickBytes = written
                                publish(
                                    gen,
                                    model.modelId,
                                    AiDownloadState.Downloading(model.modelId, file.path, written, file.sizeBytes, speed),
                                )
                            }
                        }
                    }
                    runCatching { out.fd.sync() }
                }
                if (written != file.sizeBytes) {
                    throw IOException("下载不完整（$written / ${file.sizeBytes} 字节），可重试续传")
                }
            } finally {
                conn.disconnect()
            }

            // 整文件校验：不一致说明下载内容损坏或被篡改，删掉 .part 绝不激活
            publish(gen, model.modelId, AiDownloadState.Verifying(model.modelId, file.path))
            val actual = manager.sha256Hex(part)
            currentCoroutineContext().ensureActive()
            if (actual != file.sha256) {
                part.delete()
                throw HashMismatchException("SHA-256 校验不一致: ${file.path}，可能已损坏或被篡改")
            }
            if (!manager.activate(model, file, part)) {
                throw IOException("无法写入模型正式目录")
            }
            return
        }
    }

    /** 手动跟随重定向：最多 [MAX_REDIRECTS] 跳，逐跳校验协议，禁止 HTTPS→HTTP 降级。 */
    private fun openFollowingRedirects(rawUrl: String, rangeStart: Long): HttpURLConnection {
        var current = URL(rawUrl)
        var hops = 0
        while (true) {
            checkScheme(current)
            val conn = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("User-Agent", "kiite-player/ai-models")
                setRequestProperty("Accept", "*/*")
                // 关闭透明 gzip，保证 Content-Length 与文件字节一致
                setRequestProperty("Accept-Encoding", "identity")
                if (rangeStart > 0L) setRequestProperty("Range", "bytes=$rangeStart-")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) throw IOException("重定向缺少 Location（HTTP $code）")
                if (hops >= MAX_REDIRECTS) throw IOException("重定向次数过多")
                hops++
                current = URL(current, location)
                continue
            }
            return conn
        }
    }

    private fun checkScheme(url: URL) {
        val scheme = url.protocol.lowercase()
        if (scheme != "https" && !(scheme == "http" && !requireHttps)) {
            throw IOException("模型下载仅允许 HTTPS: $url")
        }
        if (url.host.isNullOrBlank()) throw IOException("非法下载地址")
    }

    private fun publish(gen: Int, modelId: String, state: AiDownloadState) {
        synchronized(lock) {
            if ((generations[modelId] ?: 0) != gen) return
            _states.update { it + (modelId to state) }
        }
    }

    private class HashMismatchException(message: String) : IOException(message)
    private class SizeOverrunException(message: String) : IOException(message)

    companion object {
        const val MAX_REDIRECTS = 5
        const val SPACE_MARGIN_BYTES = 64L * 1024 * 1024

        fun formatBytes(bytes: Long): String = when {
            bytes >= 1L shl 30 -> String.format(java.util.Locale.US, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
            bytes >= 1L shl 20 -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
            bytes >= 1L shl 10 -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
