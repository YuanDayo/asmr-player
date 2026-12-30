package com.kiite.player.update

import com.kiite.player.data.UpdateInfo
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 更新包下载状态。
 *
 * [Downloading]/[Paused] 带已写字节与总长，用于进度条与续传提示；
 * [Verifying] 表示下载完成、正在算整包 SHA-256；
 * [Verified] 是「安装前结果展示」的数据源：只有走到这里才允许拉起系统安装器。
 */
sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val tag: String, val bytes: Long, val total: Long, val bytesPerSec: Long) : UpdateDownloadState
    data class Paused(val tag: String, val bytes: Long, val total: Long) : UpdateDownloadState
    data class Verifying(val tag: String) : UpdateDownloadState
    data class Verified(val tag: String, val path: String, val sha256: String, val sizeBytes: Long) : UpdateDownloadState
    data class Failed(val tag: String, val reason: String) : UpdateDownloadState

    /** 属于哪一次更新；Idle 没有 tag。 */
    val tagOrNull: String?
        get() = when (this) {
            Idle -> null
            is Downloading -> tag
            is Paused -> tag
            is Verifying -> tag
            is Verified -> tag
            is Failed -> tag
        }

    /** 是否正在占用下载通道（前台服务只在这两种状态下保活）。 */
    val running: Boolean
        get() = this is Downloading || this is Verifying
}

/**
 * 应用内更新下载器的**应用级单例**。
 *
 * - 下载跑在独立作用域里：弹窗被「稍后」关掉、Activity 重建都不打断；
 * - 进度通过 [state] 暴露，界面与 [com.kiite.player.download.DownloadService] 共用；
 * - 断点续传：先写 `<name>.apk.part`，重试时带 `Range: bytes=<已有>-`；
 *   服务端回 200（不支持续传）就从头覆盖，回 206 才追加；
 * - 校验：整包 SHA-256 与发布信息不一致 → 删除文件并停在 [UpdateDownloadState.Failed]，
 *   **绝不**把未通过校验的文件交给安装器；
 * - 校验通过后由 [UpdateInstaller] 拉起系统安装器（本类不直接碰安装权限）。
 */
class UpdateDownloader internal constructor(
    /** 安装包落盘目录（应用里是 `files/updates`；单测直接传临时目录）。 */
    private val updatesDir: File,
    private val scope: CoroutineScope,
    /** 生产环境只接受 HTTPS；仅本地单测夹具可放开为 HTTP。 */
    private val requireHttps: Boolean = true,
) {
    private val lock = Any()
    private val _state = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val state: StateFlow<UpdateDownloadState> = _state.asStateFlow()

    private var job: Job? = null

    /** 每次开始/取消都自增；旧协程迟到的状态写入会被丢弃（例如取消瞬间的最后一次 200ms 上报）。 */
    private var generation = 0

    /**
     * 开始（或继续）下载某个版本的安装包。
     *
     * 已有下载任务在跑时忽略重复点击；已存在校验通过的同名 APK 时只重算摘要、不重复下载。
     */
    fun start(info: UpdateInfo) {
        val tag = info.tag
        val url = info.apkUrl?.trim()
        val expected = UpdateCore.normalizeSha256(info.sha256)
        synchronized(lock) {
            val prev = job
            // 真在跑（或正在校验）就忽略重复点击；已取消但还没收尾的旧任务允许重开，新任务会先 join 它
            if (prev != null && prev.isActive && !prev.isCancelled) return
            generation++
            val gen = generation
            if ((requireHttps && !UpdateCore.isHttpsUrl(url)) || url.isNullOrBlank() || expected == null) {
                _state.value = UpdateDownloadState.Failed(tag, NO_VERIFY_MESSAGE)
                return
            }
            _state.value = UpdateDownloadState.Downloading(tag, 0, -1, 0)
            job = scope.launch {
                // 关键：等上一次被取消的下载彻底收尾（关闭输出流）再读 .part。
                // 否则暂停后立刻继续，新旧两个 FileOutputStream 会同时写同一个文件，续传结果摘要对不上。
                prev?.join()
                runDownload(gen, tag, url!!, expected)
            }
        }
    }

    /**
     * 暂停进行中的下载：保留 `.part` 供下次续传。
     * 校验中暂停时丢弃本次校验结果，继续时重新验证。
     */
    fun cancel() {
        synchronized(lock) {
            val cur = _state.value
            val tag = cur.tagOrNull?.takeIf { cur.running } ?: return
            val progress = cur as? UpdateDownloadState.Downloading
            generation++
            _state.value = UpdateDownloadState.Paused(tag, progress?.bytes ?: 0, progress?.total ?: -1)
            // 保留 job 引用到协程真正结束：start() 会 join 它，避免两个写入者交错写同一个 .part
            job?.cancel()
        }
    }

    /** 丢弃当前结果（例如用户切到别的版本重新检查时）。 */
    fun reset() {
        synchronized(lock) {
            generation++
            job?.cancel()
            _state.value = UpdateDownloadState.Idle
        }
    }

    private suspend fun runDownload(gen: Int, tag: String, url: String, expected: String) {
        try {
            download(gen, tag, url, expected)
        } catch (e: CancellationException) {
            throw e
        } catch (e: UpdateDownloadException) {
            publish(gen, UpdateDownloadState.Failed(tag, e.message ?: "下载失败"))
        } catch (e: IOException) {
            // 半截文件保留：下次点「重试/继续」按 Range 续传
            publish(gen, UpdateDownloadState.Failed(tag, e.message?.takeIf { it.isNotBlank() } ?: "网络连接中断，可重试续传"))
        } catch (t: Throwable) {
            publish(gen, UpdateDownloadState.Failed(tag, t.message?.takeIf { it.isNotBlank() } ?: "下载失败"))
        }
    }

    private suspend fun download(gen: Int, tag: String, url: String, expected: String) {
        val dir = updatesDir
        if (!dir.exists() && !dir.mkdirs()) throw UpdateDownloadException("无法创建更新目录")

        val apk = File(dir, UpdateCore.apkFileName(tag))
        if (apk.isFile) {
            // 上次已经下完并校验通过（或校验中退出了）：重新算一遍摘要，通过就直接可安装
            publish(gen, UpdateDownloadState.Verifying(tag))
            val digest = UpdateCore.sha256Hex(apk)
            currentCoroutineContext().ensureActive()
            if (UpdateCore.verify(digest, expected)) {
                publish(gen, UpdateDownloadState.Verified(tag, apk.absolutePath, expected, apk.length()))
                return
            }
            apk.delete()
        }

        // 清掉其它版本残留的安装包 / 半截文件，目录里只保留当前这一次
        val part = File(dir, UpdateCore.partFileName(tag))
        dir.listFiles()?.forEach { f ->
            if (f != apk && f != part && (f.name.endsWith(".apk") || f.name.endsWith(".apk.part"))) {
                runCatching { f.delete() }
            }
        }

        val existing = if (part.isFile) part.length() else 0L
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "kiite-player")
            setRequestProperty("Accept", "application/octet-stream")
            if (existing > 0L) setRequestProperty("Range", "bytes=$existing-")
        }
        try {
            val code = conn.responseCode
            if (code == 416 && existing > 0L) {
                // 续传位置超出文件长度（例如发布资产被替换）：丢掉半截文件从头来
                part.delete()
                throw UpdateDownloadException("续传位置已失效，已清除半截文件，请重试")
            }
            if (code !in 200..299) throw IOException("下载失败（HTTP $code）")

            val append = UpdateCore.shouldAppend(existing, code)
            val startOffset = if (append) existing else 0L
            val contentLength = conn.contentLengthLong
            if (contentLength <= 0L) throw UpdateDownloadException("服务器未返回文件大小，无法保证完整下载")
            val total = startOffset + contentLength
            if (!UpdateCore.hasEnoughSpace(dir.usableSpace, contentLength)) {
                throw UpdateDownloadException("存储空间不足，下载还需要约 " + com.kiite.player.core.SizeFormat.text(contentLength) + "（另需预留余量）")
            }

            var written = startOffset
            var lastTickNs = System.nanoTime()
            var lastTickBytes = written
            var speed = 0L
            publish(gen, UpdateDownloadState.Downloading(tag, written, total, 0L))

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
                        }
                        val now = System.nanoTime()
                        val dt = now - lastTickNs
                        if (dt >= 200_000_000L) {
                            val inst = ((written - lastTickBytes) * 1_000_000_000L) / dt
                            speed = if (speed <= 0L) inst else (speed * 3 + inst) / 4
                            lastTickNs = now
                            lastTickBytes = written
                            publish(gen, UpdateDownloadState.Downloading(tag, written, total, speed))
                        }
                    }
                }
                out.fd.sync()
            }
            publish(gen, UpdateDownloadState.Downloading(tag, written, total, speed))

            if (written != total) {
                throw IOException("下载不完整（" + written + " / " + total + " 字节），可重试续传")
            }

            publish(gen, UpdateDownloadState.Verifying(tag))
            val actual = UpdateCore.sha256Hex(part)
            currentCoroutineContext().ensureActive()
            if (!UpdateCore.verify(actual, expected)) {
                // 不一致就是「坏包/被改过的包」：立即删除，重试也只能从头下载
                part.delete()
                throw UpdateDownloadException("SHA-256 校验不一致，安装包可能已损坏或被篡改，已删除下载文件")
            }
            if (apk.exists()) apk.delete()
            if (!part.renameTo(apk)) {
                part.copyTo(apk, overwrite = true)
                part.delete()
            }
            val size = apk.length()
            publish(gen, UpdateDownloadState.Verified(tag, apk.absolutePath, expected, size))
        } finally {
            conn.disconnect()
        }
    }

    private fun publish(gen: Int, next: UpdateDownloadState) {
        synchronized(lock) {
            if (gen == generation) _state.value = next
        }
    }

    private class UpdateDownloadException(message: String) : IOException(message)

    companion object {
        const val UPDATES_DIR = "updates"
        const val NO_VERIFY_MESSAGE = "该版本未提供有效的校验信息，无法应用内下载"
    }
}
