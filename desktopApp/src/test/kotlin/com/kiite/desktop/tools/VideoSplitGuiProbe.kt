package com.kiite.desktop.tools

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.kiite.desktop.app.AppState
import com.kiite.desktop.bootstrap.AppServices
import com.kiite.desktop.script.ScriptService
import com.kiite.desktop.ui.pages.PlayerPage
import com.kiite.desktop.ui.theme.KiiteDesktopTheme
import java.awt.Container
import java.awt.Rectangle
import java.awt.Robot
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.system.exitProcess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 独立 GUI 探针：直接挂载生产 PlayerPage（含真实 VideoSurface + ScriptPanel），
 * 用两段主色调鲜明的合成视频验证：
 *  1. 视频真实渲染进 AWT Canvas HWND（非全黑、运动画面帧间像素变化）；
 *  2. 台本侧栏同屏显示且随播放位置推进切换当前句；
 *  3. 播放中切换到另一段色调相反的视频后，画布主色翻转，无旧画面残留。
 */
object VideoSplitGuiProbe {

    private class FrameStats(val path: String, val nonBlackRatio: Double, val meanR: Double, val meanG: Double, val meanB: Double, val pixels: IntArray)

    private fun findCanvas(c: java.awt.Component): java.awt.Canvas? {
        if (c is java.awt.Canvas && c.isShowing) return c
        if (c is Container) {
            for (child in c.components) {
                val r = findCanvas(child)
                if (r != null) return r
            }
        }
        return null
    }

    private fun captureCanvas(robot: Robot): Pair<BufferedImage, Rectangle>? {
        var rect: Rectangle? = null
        val action = Runnable {
            for (w in java.awt.Window.getWindows()) {
                if (!w.isShowing) continue
                val cv = findCanvas(w)
                if (cv != null && cv.width > 40 && cv.height > 40) {
                    val p = cv.locationOnScreen
                    rect = Rectangle(p.x, p.y, cv.width, cv.height)
                    break
                }
            }
        }
        SwingUtilities.invokeAndWait(action)
        val r = rect ?: return null
        return robot.createScreenCapture(r) to r
    }

    private fun captureFullWindow(robot: Robot, outFile: File): Rectangle? {
        var rect: Rectangle? = null
        val action = Runnable {
            for (w in java.awt.Window.getWindows()) {
                if (w.isShowing && (w as? java.awt.Frame)?.title == "KiiteVideoProbe" && w.width > 400) {
                    val p = w.locationOnScreen
                    rect = Rectangle(p.x, p.y, w.width, w.height)
                    break
                }
            }
        }
        SwingUtilities.invokeAndWait(action)
        val r = rect ?: return null
        ImageIO.write(robot.createScreenCapture(r), "png", outFile)
        return r
    }

    private fun stats(img: BufferedImage, label: String): FrameStats {
        val w = img.width
        val h = img.height
        val arr = IntArray(w * h)
        img.getRGB(0, 0, w, h, arr, 0, w)
        var nonBlack = 0
        var sr = 0L; var sg = 0L; var sb = 0L
        for (p in arr) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            sr += r; sg += g; sb += b
            if (maxOf(r, maxOf(g, b)) > 40) nonBlack++
        }
        val n = arr.size.coerceAtLeast(1)
        return FrameStats(label, nonBlack.toDouble() / n, sr.toDouble() / n, sg.toDouble() / n, sb.toDouble() / n, arr)
    }

    private fun diffRatio(a: FrameStats, b: FrameStats): Double {
        if (a.pixels.size != b.pixels.size) return 1.0
        var diff = 0L
        for (i in a.pixels.indices) {
            val pa = a.pixels[i]; val pb = b.pixels[i]
            val dr = kotlin.math.abs(((pa shr 16) and 0xFF) - ((pb shr 16) and 0xFF))
            val dg = kotlin.math.abs(((pa shr 8) and 0xFF) - ((pb shr 8) and 0xFF))
            val db = kotlin.math.abs((pa and 0xFF) - (pb and 0xFF))
            if (dr + dg + db > 30) diff++
        }
        return diff.toDouble() / a.pixels.size.coerceAtLeast(1)
    }

    private fun esc(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    @JvmStatic
    fun main(args: Array<String>) {
        val dataDir = File(args[0])
        val mediaRoot = File(args[1])
        val outDir = File(args[2]).apply { mkdirs() }
        val outJson = File(args[3])

        val services = AppServices.create(dataDir)
        val ss = ScriptService(services.db, absPathForRel = { rootId, rel -> services.mappings.internalAbsPath(rootId, rel) })

        // 预置两段带独立 SRT 台本的视频并扫描入库（仅在本探针进程内做服务准备）
        val warmDir = File(mediaRoot, "RJ600001_暖色视频").apply { mkdirs() }
        val coolDir = File(mediaRoot, "RJ600002_冷色视频").apply { mkdirs() }
        val warmVideo = File(warmDir, "01_暖色视频.mp4")
        val coolVideo = File(coolDir, "01_冷色视频.mp4")
        File(warmDir, "01_暖色视频.srt").writeText(
            "1\n00:00:00,000 --> 00:00:03,000\n暖色第一句：日出与火焰。\n\n2\n00:00:03,000 --> 00:00:06,000\n暖色第二句：橙红圆点向右移动。\n\n3\n00:00:06,000 --> 00:00:09,000\n暖色第三句：背景暖调纹理。\n\n4\n00:00:09,000 --> 00:00:12,500\n暖色第四句：收尾。\n",
            Charsets.UTF_8,
        )
        File(coolDir, "01_冷色视频.srt").writeText(
            "1\n00:00:00,000 --> 00:00:03,000\n冷色第一句：深海与晴空。\n\n2\n00:00:03,000 --> 00:00:06,000\n冷色第二句：蓝青方块向左移动。\n\n3\n00:00:06,000 --> 00:00:09,000\n冷色第三句：背景冷调纹理。\n\n4\n00:00:09,000 --> 00:00:12,500\n冷色第四句：收尾。\n",
            Charsets.UTF_8,
        )

        services.library.registerRoot(mediaRoot.absolutePath)
        val scan = services.library.scan()
        check(scan.completed) { "视频库扫描失败：${scan.message}" }

        val workWarm = services.library.listWorks().first { it.code == "RJ600001" }
        val workCool = services.library.listWorks().first { it.code == "RJ600002" }
        val trackWarm = services.library.listTracks(workWarm.instanceId).first { it.name.endsWith(".mp4") }
        val trackCool = services.library.listTracks(workCool.instanceId).first { it.name.endsWith(".mp4") }
        val queueIds = listOf(trackWarm.trackId, trackCool.trackId)

        val results = mutableMapOf<String, Any?>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        Thread {
            try {
                val robot = Robot()
                val start = System.currentTimeMillis()
                while (System.currentTimeMillis() - start < 25_000 && !services.player.snapshot().isPlaying) Thread.sleep(300)
                Thread.sleep(3500)

                val c1 = captureCanvas(robot)
                captureFullWindow(robot, File(outDir, "player-video1-full.png"))
                val pos1 = services.player.snapshot().positionMs
                val view1 = ss.loadScriptForTrack(trackWarm.trackId).getOrThrow()
                val line1a = ss.activeLineIndex(view1.lines, pos1)
                Thread.sleep(2600L)
                val c2 = captureCanvas(robot)
                val pos2 = services.player.snapshot().positionMs
                val line1b = ss.activeLineIndex(view1.lines, pos2)

                // 切到第二段冷色视频
                appPlaySecond(services, trackCool.trackId)
                Thread.sleep(4500L)
                val c3 = captureCanvas(robot)
                captureFullWindow(robot, File(outDir, "player-video2-full.png"))
                val pos3 = services.player.snapshot().positionMs
                val snap3 = services.player.snapshot()
                val view2 = ss.loadScriptForTrack(trackCool.trackId).getOrThrow()
                val line2 = ss.activeLineIndex(view2.lines, pos3)

                if (c1 == null || c2 == null || c3 == null) {
                    results["error"] = "未找到 AWT Canvas 视频区域"
                    outJson.writeText(toJson(results))
                    services.close()
                    exitProcess(1)
                }
                val s1 = stats(c1.first, "warm1")
                val s2 = stats(c2.first, "warm2")
                val s3 = stats(c3.first, "cool1")

                results["warm1NonBlackRatio"] = s1.nonBlackRatio
                results["warm1MeanRGB"] = listOf(s1.meanR, s1.meanG, s1.meanB)
                results["warm2MeanRGB"] = listOf(s2.meanR, s2.meanG, s2.meanB)
                results["coolMeanRGB"] = listOf(s3.meanR, s3.meanG, s3.meanB)
                results["warmFrameDiffRatio"] = diffRatio(s1, s2)
                results["warmToCoolDiffRatio"] = diffRatio(s1, s3)
                results["warmPos1Ms"] = pos1
                results["warmPos2Ms"] = pos2
                results["coolPosMs"] = pos3
                results["currentTrackAfterSwitchIsCool"] = snap3.currentTrackId == trackCool.trackId
                results["warmLine1a"] = line1a
                results["warmLine1b"] = line1b
                results["coolActiveLine"] = line2
                results["coolScriptHasSrtLines"] = view2.lines.isNotEmpty()
                results["screenshots"] = listOf(
                    File(outDir, "player-video1-full.png").absolutePath,
                    File(outDir, "player-video2-full.png").absolutePath,
                    File(outDir, "canvas-warm1.png").absolutePath,
                    File(outDir, "canvas-cool1.png").absolutePath,
                )
                ImageIO.write(c1.first, "png", File(outDir, "canvas-warm1.png"))
                ImageIO.write(c3.first, "png", File(outDir, "canvas-cool1.png"))

                val checks = linkedMapOf(
                    "warmVideoRenderedNonBlack" to (s1.nonBlackRatio > 0.5),
                    "warmVideoFramesAdvanceOverTime" to (diffRatio(s1, s2) > 0.01),
                    "positionAdvancedWhilePlayingVideo" to (pos2 > pos1),
                    "switchedToCoolTrack" to (snap3.currentTrackId == trackCool.trackId && pos3 > 0),
                    "coolCanvasDominantBlueNoWarmResidue" to (s3.meanB > s3.meanR * 1.15),
                    "warmCanvasDominantRedBeforeSwitch" to (s1.meanR > s1.meanB * 1.15),
                    "srtScriptLoadedForBothVideos" to (view1.lines.isNotEmpty() && view2.lines.isNotEmpty()),
                )
                results["checks"] = checks
                val allPass = checks.values.all { it }
                results["allPass"] = allPass
                outJson.writeText(toJson(results))
                println("VIDEO_PROBE_DONE allPass=$allPass")
            } catch (t: Throwable) {
                t.printStackTrace()
                results["exception"] = t.toString()
                runCatching { outJson.writeText(toJson(results)) }
            } finally {
                try {
                    services.close()
                } catch (_: Throwable) {
                }
                exitProcess(if (results["allPass"] == true) 0 else 1)
            }
        }.apply { isDaemon = true; name = "video-probe-driver" }.start()

        application {
            val state = rememberWindowState(width = 1280.dp, height = 820.dp)
            Window(title = "KiiteVideoProbe", onCloseRequest = {}, state = state) {
                val app = remember { AppState(services, scope) }
                LaunchedEffect(Unit) {
                    delay(1200)
                    app.nav = com.kiite.desktop.app.NavDestination.PLAYER
                    delay(250)
                    app.playTracks(queueIds, startIndex = 0, openPlayerPage = false)
                    while (true) {
                        app.refreshPlayerSnapshot()
                        delay(400)
                    }
                }
                KiiteDesktopTheme(dark = false) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxSize()) {
                            PlayerPage(app = app, isFullScreen = false, onToggleFullScreen = {})
                            com.kiite.desktop.ui.VideoHostOverlay(app)
                        }
                    }
                }
            }
        }
    }

    private fun appPlaySecond(services: AppServices, trackId: String) {
        // 直接通过 PlayerController 切曲目，保持主 UI 的 playerState 由轮询同步
        val ids = services.player.snapshot().queueTrackIds.toMutableList()
        if (trackId !in ids) ids.add(trackId)
        val idx = ids.indexOf(trackId).coerceAtLeast(0)
        services.player.playQueue(ids, startIndex = idx)
    }

    private fun toJson(m: Map<String, Any?>): String = buildString {
        append("{\n")
        val list = m.entries.toList()
        for ((i, e) in list.withIndex()) {
            append("  ").append(esc(e.key)).append(": ").append(v(e.value))
            if (i != list.lastIndex) append(',')
            append('\n')
        }
        append('}')
    }

    @Suppress("UNCHECKED_CAST")
    private fun v(value: Any?): String = when (value) {
        null -> "null"
        is Boolean -> value.toString()
        is Number -> value.toString()
        is String -> esc(value)
        is Map<*, *> -> {
            val mm = value as Map<String, Any?>
            mm.entries.joinToString(prefix = "{", postfix = "}") { (k, vv) -> "${esc(k)}: ${v(vv)}" }
        }
        is Iterable<*> -> value.joinToString(prefix = "[", postfix = "]") { v(it) }
        else -> esc(value.toString())
    }
}
