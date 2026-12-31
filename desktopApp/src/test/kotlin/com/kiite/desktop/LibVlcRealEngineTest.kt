package com.kiite.desktop

import com.kiite.desktop.playback.EngineState
import com.kiite.desktop.playback.LibVlcPlaybackEngine
import com.kiite.desktop.playback.LibVlcRuntimeLoader
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.W32APIOptions
import java.io.File
import java.nio.file.Files
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * M0 实测门禁：使用精简后的 bundled-libvlc 经薄 JNA 真实加载与解码播放。
 *
 * 说明：libvlc 3.0 模块库不支持在同一进程内反复 `libvlc_release` 后再 `libvlc_new`（模块静态状态
 * 二次加载易触发原生访问冲突），因此本测试与生产一致只创建一个引擎实例，并在运行期保持不释放。
 */
class LibVlcRealEngineTest {

    private interface Win32HwndApi : Library {
        fun CreateWindowExW(exStyle: Int, className: String, title: String, style: Int,
                            x: Int, y: Int, w: Int, h: Int, parent: Pointer?, menu: Pointer?,
                            inst: Pointer?, param: Pointer?): Pointer?
        fun DestroyWindow(hwnd: Pointer): Boolean
        fun GetModuleHandleW(name: String?): Pointer?
    }

    private fun ownSockets(): Set<String> {
        val pid = ProcessHandle.current().pid().toString()
        val result = mutableSetOf<String>()
        for (proto in listOf("-p tcp", "-p udp")) {
            val p = ProcessBuilder("netstat.exe", "-ano", proto).redirectErrorStream(true).start()
            val lines = p.inputStream.bufferedReader(Charsets.UTF_8).readLines()
            p.waitFor()
            for (line in lines) {
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.isNotEmpty() && parts.last() == pid) {
                    result.add(proto + "|" + parts.drop(1).joinToString("|"))
                }
            }
        }
        return result
    }

    private fun waitForState(engine: LibVlcPlaybackEngine, target: EngineState, timeoutMs: Long = 8000L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (engine.state == target) return true
            Thread.sleep(50L)
        }
        return engine.state == target
    }

    private fun awaitProgress(engine: LibVlcPlaybackEngine, timeoutMs: Long = 14000L): Long {
        val deadline = System.currentTimeMillis() + timeoutMs
        var prev = engine.positionMs
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(500L)
            val cur = engine.positionMs
            if (cur > prev + 50L) {
                val next1 = cur
                Thread.sleep(400L)
                val next2 = engine.positionMs
                if (next2 > next1) return next2 - prev
            }
            prev = cur
        }
        return -1L
    }

    private fun awaitSeekNear(engine: LibVlcPlaybackEngine, targetMs: Long, toleranceMs: Long): Long {
        val deadline = System.currentTimeMillis() + 4000L
        var pos = engine.positionMs
        while (System.currentTimeMillis() < deadline) {
            if (abs(pos - targetMs) <= toleranceMs) return pos
            Thread.sleep(120L)
            pos = engine.positionMs
        }
        return pos
    }

    @Test
    fun realLibVlc_formatMatrix_nonAsciiPaths_seekRatePause_andZeroSockets() {
        val mediaDirProp = System.getProperty("kiite.test.media.dir")
        assumeTrue("未设置 kiite.test.media.dir，跳过真实 libvlc 解码矩阵实测", !mediaDirProp.isNullOrBlank())
        val mediaDir = File(mediaDirProp)
        assumeTrue("样本目录不存在：$mediaDir", mediaDir.isDirectory)

        val bundledDir = System.getProperty("kiite.libvlc.dir")?.let(::File)
            ?: File("desktopApp/build/bundled-libvlc")
        assertTrue("bundled-libvlc 不存在：$bundledDir", File(bundledDir, "libvlc.dll").isFile)

        val baselineSockets = ownSockets()
        val tmpRoot = Files.createTempDirectory("kiite-libvlc-实测-日本語-").toFile()
        try {
            val workDir = File(tmpRoot, "曲库根/耳かき作品 RJ999999（测试）")
            assertTrue(workDir.mkdirs())

            val audioSamples = listOf(
                "wav" to "tone12.wav",
                "mp3" to "sample.mp3",
                "flac" to "sample.flac",
                "m4a" to "sample.m4a",
                "ogg" to "sample.ogg",
                "opus" to "sample.opus",
                "ape" to "sh3.ape",
            )
            val videoSamples = listOf(
                "mp4" to "video.mp4",
                "mkv" to "video.mkv",
                "webm" to "video.webm",
            )

            // 单实例贯穿全程：视频用 vdummy 输出画面流时钟（不依赖桌面窗口），音频走默认 mmdevice 输出
            val engine = LibVlcPlaybackEngine(
                LibVlcRuntimeLoader.load(bundledDir).first,
                LibVlcRuntimeLoader.buildOfflineArgs(listOf("--vout=vdummy")),
            )
            engine.setVolume(25)
            exerciseFormats(engine, mediaDir, workDir, audioSamples, isVideo = false)

            // mp3 非零初始进度续播测试
            val resumePath = File(workDir, "第01话 track 测试.mp3").absolutePath
            assertTrue(engine.open(resumePath, startPositionMs = 4000L, rate = 1.0f).isSuccess)
            assertTrue(engine.play().isSuccess)
            assertTrue(waitForState(engine, EngineState.PLAYING))
            val progress = awaitProgress(engine)
            val resumedPos = engine.positionMs
            assertTrue("mp3 初始进度 seek 未生效：resumedPos=$resumedPos（期望约 4000+）", resumedPos >= 3800L)
            assertTrue("mp3 续播后未继续推进 progress=$progress", progress > 0L)
            engine.stop()
            println("[M0-libvlc] mp3 resume@4000 OK -> ${resumedPos}ms")

            val outputs = engine.listAudioOutputs()
            println("[M0-libvlc] audio outputs (${outputs.size}): ${outputs.take(5).map { it.name }}")
            assertTrue("mmdevice 音频输出设备列表不应为空", outputs.isNotEmpty())
            engine.selectAudioOutput(outputs.first())
            engine.selectAudioOutput(null)

            exerciseFormats(engine, mediaDir, workDir, videoSamples, isVideo = true)
            engine.stop()

            // setHwnd 原生句柄接口烟测放在视频矩阵之后（避免非空 HWND 触发窗口化 vout 重启）
            val winApi = Native.load("user32", Win32HwndApi::class.java, W32APIOptions.UNICODE_OPTIONS)
            val kernel32 = Native.load("kernel32", Win32HwndApi::class.java, W32APIOptions.UNICODE_OPTIONS)
            val hwnd = winApi.CreateWindowExW(
                0, "Static", "KiiteTestHwnd", 0x80000000L.toInt(),
                0, 0, 64, 64, null, null, kernel32.GetModuleHandleW(null), null,
            )
            try {
                assertTrue(hwnd != null)
                engine.setHwnd(hwnd?.let { Pointer.nativeValue(it) })
            } finally {
                if (hwnd != null) winApi.DestroyWindow(hwnd)
            }

            val afterSockets = ownSockets()
            val newSockets = afterSockets - baselineSockets
            val listening = afterSockets.filter { it.contains("LISTENING") }
            assertTrue("播放期间本进程出现监听端口：$listening", listening.isEmpty())
            assertTrue("播放期间本进程新增网络 socket（违反离线零出站）：$newSockets", newSockets.isEmpty())
            engine.release()
            assertEquals(EngineState.IDLE, engine.state)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    private fun exerciseFormats(
        engine: LibVlcPlaybackEngine,
        mediaDir: File,
        workDir: File,
        samples: List<Pair<String, String>>,
        isVideo: Boolean,
    ) {
        for ((ext, fileName) in samples) {
            val src = File(mediaDir, fileName)
            assertTrue("缺少测试样本 $fileName", src.isFile)
            val dst = File(workDir, "第01话 track 测试.$ext")
            src.copyTo(dst, overwrite = true)

            val openRes = engine.open(dst.absolutePath, startPositionMs = 0L, rate = 1.0f)
            assertTrue("[$ext] open 失败：${openRes.exceptionOrNull()?.message}", openRes.isSuccess)
            val playRes = engine.play()
            assertTrue("[$ext] play 失败：${playRes.exceptionOrNull()?.message}", playRes.isSuccess)
            assertTrue("[$ext] 未进入 PLAYING，当前=${engine.state}", waitForState(engine, EngineState.PLAYING))

            val moved = awaitProgress(engine)
            assertTrue("[$ext] 播放进度未推进 moved=$moved state=${engine.state} pos=${engine.positionMs}", moved > 0L)

            val dur = engine.durationMs
            assertTrue("[$ext] 时长异常 dur=$dur", dur >= 3000L)

            val targetSeek = (dur * 0.6).toLong()
            val seekTol = if (ext == "ape") 7000L else 2400L
            engine.seekTo(targetSeek)
            val posAfterSeek = awaitSeekNear(engine, targetSeek, seekTol)
            assertTrue("[$ext] seek 到 $targetSeek 未生效，实际 $posAfterSeek state=${engine.state}",
                posAfterSeek >= 0L && abs(posAfterSeek - targetSeek) <= seekTol)

            if (engine.state != EngineState.ENDED) {
                engine.setRate(1.5f)
                assertEquals(1.5f, engine.getRate(), 0.01f)
                Thread.sleep(350L)
                engine.setRate(1.0f)
            }

            engine.setVolume(40)
            assertEquals(40, engine.getVolume())
            engine.setVolume(25)

            if (engine.state != EngineState.ENDED) {
                engine.pause()
                assertTrue("[$ext] 暂停未生效 state=${engine.state} pos=${engine.positionMs}", waitForState(engine, EngineState.PAUSED, 3000L))
                val pp1 = engine.positionMs
                Thread.sleep(350L)
                val pp2 = engine.positionMs
                assertTrue("[$ext] 暂停期间位置仍大幅移动 pp1=$pp1 pp2=$pp2", abs(pp2 - pp1) < 250L)
            }

            engine.stop()
            println("[M0-libvlc] $ext OK dur=${dur}ms seek->$posAfterSeek ms moved=${moved}ms")
        }
    }
}
