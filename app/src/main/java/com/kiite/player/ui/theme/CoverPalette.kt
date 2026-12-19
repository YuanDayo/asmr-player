package com.kiite.player.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 封面取色：从当前封面里采一个「能当强调色用」的主色。
 *
 * 用途是让玻璃「属于这块内容」（G3/G7）：播放页的环境光、进度条、播放键内辉光、
 * 歌词高亮都跟着封面走，换曲时整页的颜色一起变。
 *
 * 采样策略（刻意简单，不引 Palette 库）：
 *
 * 1. 解码时直接 `inSampleSize` 降到 ~32px，只读几百个像素；
 * 2. 跳过透明像素、近黑近白、低饱和（灰封面给不出有意义的色相）；
 * 3. 按「饱和度² × 与中亮度的接近程度」加权平均 —— 纯按数量平均会被大面积背景色
 *    带跑（一个灰底插图会采出一片灰）；
 * 4. 采不到（灰阶封面）就返回 null，调用点退回皮肤主色，不要硬造一个颜色；
 * 5. 饱和度 / 亮度都要限幅（见 [dominant]）：取色是「跟着封面换色」，不是把封面的
 *    荧光色原样贴到按钮上。
 *
 * 结果进 LruCache（键 = 路径 + 修改时间），换封面 / 换曲都会自然失效。
 */
object CoverPalette {

    private val cache = LruCache<String, Int>(24)

    /** 同步取缓存值：首帧就能拿到上一次算好的颜色，不会「先蓝后粉」地闪一下。 */
    fun cached(path: String?): Color? {
        val key = keyOf(path) ?: return null
        return cache.get(key)?.let { Color(it) }
    }

    /** 采样主色；阻塞，必须在线程池里调（见 [rememberCoverTint]）。 */
    fun sample(path: String?): Color? {
        val key = keyOf(path) ?: return null
        cache.get(key)?.let { return Color(it) }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var scale = 1
        while (bounds.outWidth / (scale * 2) >= 32 && bounds.outHeight / (scale * 2) >= 32) {
            scale *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = scale }
        val bitmap = BitmapFactory.decodeFile(path, options) ?: return null
        val color = try {
            dominant(bitmap)
        } finally {
            bitmap.recycle()
        } ?: return null
        cache.put(key, color.toArgb())
        return color
    }

    private fun keyOf(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        return path + "#" + file.lastModified()
    }

    private fun dominant(bitmap: Bitmap): Color? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val hsv = FloatArray(3)
        var rSum = 0f
        var gSum = 0f
        var bSum = 0f
        var weight = 0f
        for (p in pixels) {
            if ((p ushr 24) and 0xFF < 0x40) continue
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            android.graphics.Color.RGBToHSV(r, g, b, hsv)
            val v = hsv[2]
            val s = hsv[1]
            if (v < 0.10f || v > 0.96f) continue
            if (s < 0.12f) continue
            // 越鲜艳、越接近「中间亮度」的颜色越像主色，纯高光/深阴影不参与
            val near = 1f - kotlin.math.abs(v - 0.62f)
            val wt = s * s * near.coerceAtLeast(0f)
            if (wt <= 0f) continue
            rSum += r * wt
            gSum += g * wt
            bSum += b * wt
            weight += wt
        }
        if (weight < 2f) {
            // 整张图没有可用的彩色像素：不再造色，交给调用点用皮肤主色
            return null
        }
        val r = rSum / weight
        val g = gSum / weight
        val b = bSum / weight
        android.graphics.Color.RGBToHSV(r.toInt(), g.toInt(), b.toInt(), hsv)
        if (hsv[1] < 0.06f) return null
        // 抬到「能当强调色」的区间：太淡看不清，太亮在白底上糊掉。
        //
        // 饱和度上限刻意收在 0.58（以前 0.92）：封面里的大面积亮粉/荧光绿直接拿来当
        // 播放键底色，会在低饱和的梅子紫皮肤上像另一套配色；限幅后变成同色相的灰调，
        // 进度条、播放键、玻璃光晕才和全局皮肤同调。亮度上限也压到 0.72，保证白字可读。
        val hue = hsv[0]
        val sat = hsv[1].coerceAtLeast(0.40f).coerceAtMost(0.58f)
        val value = hsv[2].coerceIn(0.46f, 0.72f)
        return Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
    }
}

/**
 * 当前封面的主色，采不到时返回 `null`。
 *
 * 解码 + 统计放在 IO 线程，首帧先用 [CoverPalette.cached] 的旧值（同一张封面第二次进来
 * 就没有等待感）；换曲时旧色会先留着，新色算完再替换 —— 不要在换曲时闪一下默认蓝。
 */
@Composable
fun rememberCoverTint(path: String?): Color? {
    var tint by remember(path) { mutableStateOf(CoverPalette.cached(path)) }
    LaunchedEffect(path) {
        if (path == null) {
            tint = null
            return@LaunchedEffect
        }
        tint = withContext(Dispatchers.IO) { CoverPalette.sample(path) }
    }
    return tint
}
