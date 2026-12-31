package com.kiite.player.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.io.File

/**
 * M3 的 Shapes 与 `Radius.*` 必须说同一套数字：两套各写各的（这里 14/18，令牌 16/20）时，
 * 同一张卡在 `AsmrCard`（吃 shapes）和页面（吃 Radius）里能差出 2dp，肉眼就是「R 角不统一」。
 * 皮肤只决定「从哪一档起算」：玻璃皮肤整体大一档，经典皮肤按原样。
 */
private val EditorialShapes = RadiusScale().run {
    Shapes(
        extraSmall = RoundedCornerShape(sm),
        small = RoundedCornerShape(md),
        medium = RoundedCornerShape(lg),
        large = RoundedCornerShape(xl),
        extraLarge = RoundedCornerShape(xxl),
    )
}

/** 其它皮肤（含「经典」旧版）：小一档，仍是同一套令牌。 */
private val ClassicShapes = RadiusScale().run {
    Shapes(
        extraSmall = RoundedCornerShape(xs),
        small = RoundedCornerShape(sm),
        medium = RoundedCornerShape(md),
        large = RoundedCornerShape(lg),
        extraLarge = RoundedCornerShape(xl),
    )
}

/** 卡片 / 卡片类容器的背景不透明度，可在设置里调。 */
val LocalCardAlpha = compositionLocalOf { 1f }

/** 顶栏与底栏的不透明度（给个下限，保证可读）。 */
val LocalBarAlpha = compositionLocalOf { 1f }

/** 悬浮底栏占据的总高度（含系统导航栏与外边距）：页面滚动内容用它做底部留白。 */
val LocalBottomBarInset = compositionLocalOf { 0.dp }

/**
 * 顶栏的几何：**浮层，不占布局位**。
 *
 * 以前它是 `Scaffold.topBar`，Scaffold 会把整块内容区压到栏下面，
 * 于是滚动内容永远滚不进顶栏后面，半透明磨砂条底下只有背景 —— 这就是
 * 「上滑了却没有毛玻璃」的结构原因。现在顶栏自己浮在内容之上，页面各自
 * 用 `contentPadding(top = ...)` 让出首屏，滚动后内容自然穿过磨砂条。
 *
 * 拆成两段是因为页面结构不一样：
 * - [safeTop]：系统安全区（状态栏 + 刘海/挖孔）。**只让一次**，放在页面根容器，
 *   因为曲库页的固定头部（大标题、筛选行、详情返回行）也在这里；异性屏顶部被挡
 *   就是漏了这一段。
 * - [bar]：顶栏内容行 + 一点呼吸。放进滚动容器的 `contentPadding(top = ...)`，
 *   它会被滚出去，内容才能上到顶栏后面被虚化。
 *
 * 整页可滚、没有固定头部的页面（设置）直接用 [total] 做内容内边距。
 * 这个值只在安全区 / 栏高变化时变一次，**不跟着滚动或显隐动画逐帧变**：
 * 逐帧改 contentPadding 会让两个页面每帧重排（2.5.5 那轮掉帧的教训）。
 */
data class TopBarMetrics(
    val safeTop: Dp,
    val bar: Dp,
) {
    val total: Dp get() = safeTop + bar
}

/** 顶栏几何，见 [TopBarMetrics]。预览 / 单测里给 0，页面不需要额外判空。 */
val LocalTopBarMetrics = compositionLocalOf { TopBarMetrics(0.dp, 0.dp) }

/** 高斯模糊磨砂共享状态：背景层是模糊源（hazeSource），磨砂栏用 hazeEffect 取用。 */
val LocalHazeState = compositionLocalOf { HazeState() }

/** 实时毛玻璃开关：关闭后磨砂栏退回半透明纯色（低帧率设备用）。 */
val LocalLiveBlur = compositionLocalOf { true }

/** 是否处于「明快」皮肤：2px 墨黑描边 + 硬投影 + 黄色填充。 */
val LocalIsBright = compositionLocalOf { false }

/** 实验性「版式」皮肤：纸张底 + 墨黑细线 + 直角 + 衬线大标题 + 电光蓝/品红点缀。 */
val LocalEditorial = compositionLocalOf { false }

/**
 * 是否「经典（旧版）」皮肤。
 *
 * 只给「皮肤专属装饰」用：比如顶栏标题旁那三色小条 —— 用户 2026-11-22 定下
 * 「只在经典保留，iOS 玻璃下不出现」（玻璃皮肤的首页是纯 iOS 蓝 + 克制配色）。
 * 别拿它当「是否旧版布局」的开关，那是 [LocalEditorial] 反过来的事。
 */
val LocalClassicSkin = compositionLocalOf { false }

/** 深色模式三态。 */
enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun of(id: String?): ThemeMode = values().firstOrNull { it.id == id } ?: LIGHT
    }
}

/** 内置背景预设（不想挑图片时直接用）。 */
enum class BackgroundPreset(val id: String, val label: String) {
    NONE("none", "默认"),
    DEEP_SEA("deep_sea", "深海渐变"),
    SAKURA("sakura", "夜樱渐变"),
    MINT("mint", "薄荷渐变"),
    PAPER("paper", "纸纹底");

    companion object {
        fun of(id: String?): BackgroundPreset = values().firstOrNull { it.id == id } ?: NONE
    }
}

/** 皮肤配色。 */
enum class SkinStyle(val id: String, val label: String) {
    // 默认皮肤：iOS 风格 —— 玻璃质感栏与卡片、大圆角、系统蓝。id 保持 kiite，老设置不用迁移
    EDITORIAL("kiite", "iOS 玻璃（新）"),
    // 旧版 iOS 风格：12dp 圆角 + 耳机青强调色（想切回以前的界面就选它）
    CLASSIC("classic", "经典（旧版）"),
    BRIGHT("bright", "明快"),
    DEEP_SEA("deep_sea", "深海配色"),
    MINT("mint", "薄荷配色"),
    SAKURA("sakura", "樱花配色"),
    PAPER("paper", "纸质配色");

    companion object {
        fun of(id: String?): SkinStyle = values().firstOrNull { it.id == id } ?: EDITORIAL
    }
}

/** 强调色（主题色）可换。DEFAULT 表示跟随皮肤配色。 */
enum class AccentColor(
    val id: String,
    val label: String,
    val light: Color,
    val dark: Color,
    val onLight: Color,
    val onDark: Color,
) {
    DEFAULT("default", "跟随皮肤", Color.Unspecified, Color.Unspecified, Color.Unspecified, Color.Unspecified),
    // 新看板娘采样色：雾蓝灰发色（#8C98B8）+ 耳机冰青（#7FE3EF）；浅色压深到 #3A7A92 保证白字对比度 ≥ 4.5
    KIITE("kiite", "看板娘", Color(0xFF3A7A92), Color(0xFF8AD6E8), Color.White, Color(0xFF042C38)),
    AMBER("amber", "琥珀黄", Color(0xFFF5D90A), Color(0xFFF5D90A), Color(0xFF111111), Color(0xFF111111)),
    OCEAN("ocean", "海蓝", Color(0xFF2F6F8F), Color(0xFF7FC8E8), Color.White, Color(0xFF00323F)),
    MINT("mint", "薄荷绿", Color(0xFF1F7A6B), Color(0xFF7FD8C4), Color.White, Color(0xFF00312A)),
    SAKURA("sakura", "樱粉", Color(0xFFB4576F), Color(0xFFF0A9BC), Color.White, Color(0xFF3E1220)),
    GRAPE("grape", "葡萄紫", Color(0xFF6A4FA3), Color(0xFFC4B0F0), Color.White, Color(0xFF2A1B4A)),
    CORAL("coral", "珊瑚橙", Color(0xFFC25E2A), Color(0xFFFFB07C), Color.White, Color(0xFF3A1A06)),
    LIME("lime", "青柠", Color(0xFF5E8C1F), Color(0xFFCBEB86), Color.White, Color(0xFF1E2C06));

    companion object {
        fun of(id: String?): AccentColor = values().firstOrNull { it.id == id } ?: DEFAULT
    }
}

private fun lightScheme(style: SkinStyle): ColorScheme = when (style) {
    // 默认皮肤：iOS 玻璃浅色 —— 极浅雾青底 + 纯白卡片 + 看板娘耳机冰青（由旧梅子紫按新图标换色）
    SkinStyle.EDITORIAL -> lightColorScheme(
        primary = Color(0xFF3A7A92), onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFF3F7890), onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD6ECF2), onSecondaryContainer = Color(0xFF0E3440),
        tertiary = Color(0xFF566E99), onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFF0F5F8), onBackground = Color(0xFF14202A),
        surface = Color(0xFFFFFFFF), onSurface = Color(0xFF14202A),
        surfaceVariant = Color(0xFFE0EAF0), onSurfaceVariant = Color(0xFF5A6B79),
        outline = Color(0x4A2C4753), outlineVariant = Color(0x242C4753),
        error = Color(0xFFFF3B30), onError = Color(0xFFFFFFFF),
    )
    // 经典（旧版 iOS 风格）：看板娘冷灰 + 耳机青
    SkinStyle.CLASSIC -> lightColorScheme(
        primary = Color(0xFF1C1C1E), onPrimary = Color(0xFF5FC2CE),
        secondary = Color(0xFF5FC2CE), onSecondary = Color(0xFF0E1418),
        secondaryContainer = Color(0xFF5FC2CE), onSecondaryContainer = Color(0xFF0E1418),
        background = Color(0xFFF2F2F6), onBackground = Color(0xFF1C1C1E),
        surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1C1C1E),
        surfaceVariant = Color(0xFFE8E8ED), onSurfaceVariant = Color(0xFF8E8E93),
        outline = Color(0xFFD8D8DE), outlineVariant = Color(0xFFE5E5EA),
    )
    // 范例风格：纸白 / 墨黑 / 功能黄，2px 描边
    SkinStyle.BRIGHT -> lightColorScheme(
        primary = Color(0xFF111111), onPrimary = Color(0xFFF5D90A),
        secondary = Color(0xFFF5D90A), onSecondary = Color(0xFF111111),
        secondaryContainer = Color(0xFFF5D90A), onSecondaryContainer = Color(0xFF111111),
        background = Color(0xFFF4F3EE), onBackground = Color(0xFF111111),
        surface = Color(0xFFFFFFFF), onSurface = Color(0xFF111111),
        surfaceVariant = Color(0xFFE7E5DD), onSurfaceVariant = Color(0xFF6B6963),
        outline = Color(0xFF111111), outlineVariant = Color(0xFFD9D7CE),
    )
    SkinStyle.DEEP_SEA -> lightColorScheme(
        primary = Color(0xFF2F6F8F), onPrimary = Color.White, secondary = Color(0xFFE8B96A),
        background = Color(0xFFF7F9FB), surface = Color.White, surfaceVariant = Color(0xFFE3EAF0),
    )
    SkinStyle.MINT -> lightColorScheme(
        primary = Color(0xFF1F7A6B), onPrimary = Color.White, secondary = Color(0xFF8FD3B6),
        background = Color(0xFFF3FAF7), surface = Color.White, surfaceVariant = Color(0xFFDCEFE7),
    )
    SkinStyle.SAKURA -> lightColorScheme(
        primary = Color(0xFFB4576F), onPrimary = Color.White, secondary = Color(0xFFF0A9BC),
        background = Color(0xFFFDF6F7), surface = Color.White, surfaceVariant = Color(0xFFF6E1E7),
    )
    SkinStyle.PAPER -> lightColorScheme(
        primary = Color(0xFF6B5B45), onPrimary = Color.White, secondary = Color(0xFFC9A227),
        background = Color(0xFFFAF6EE), surface = Color(0xFFFFFDF8), surfaceVariant = Color(0xFFEDE4D3),
    )
}

private fun darkScheme(style: SkinStyle): ColorScheme = when (style) {
    // 默认皮肤：iOS 玻璃深色 —— 深海墨蓝黑底 + 蓝灰卡片 + 冰青高亮（与看板娘耳机一致）
    SkinStyle.EDITORIAL -> darkColorScheme(
        primary = Color(0xFF8AD6E8), onPrimary = Color(0xFF042C38),
        secondary = Color(0xFF9CC6D4), onSecondary = Color(0xFF10303B),
        secondaryContainer = Color(0xFF1D3A46), onSecondaryContainer = Color(0xFFCDECF3),
        tertiary = Color(0xFFAEBFDD), onTertiary = Color(0xFF1B2A44),
        background = Color(0xFF070E14), onBackground = Color(0xFFEDF4F8),
        surface = Color(0xFF0E161E), onSurface = Color(0xFFEEF5F9),
        surfaceVariant = Color(0xFF18232D), onSurfaceVariant = Color(0xFFA6B7C6),
        outline = Color(0x99D2E8F2), outlineVariant = Color(0x2ED2E8F2),
        error = Color(0xFFFF6B6B), onError = Color(0xFF3A0A0A),
    )
    // 经典（旧版）深色
    SkinStyle.CLASSIC -> darkColorScheme(
        primary = Color(0xFF6FC8D4), onPrimary = Color(0xFF0E1418),
        secondary = Color(0xFF6FC8D4), onSecondary = Color(0xFF0E1418),
        secondaryContainer = Color(0xFF6FC8D4), onSecondaryContainer = Color(0xFF0E1418),
        background = Color(0xFF000000), onBackground = Color(0xFFFFFFFF),
        surface = Color(0xFF111113), onSurface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFF1A1A1C), onSurfaceVariant = Color(0xFF9C9CA1),
        outline = Color(0xFF2A2A2C), outlineVariant = Color(0xFF1F1F21),
    )
    SkinStyle.BRIGHT -> darkColorScheme(
        primary = Color(0xFFF5D90A), onPrimary = Color(0xFF111111),
        secondary = Color(0xFFF5D90A), onSecondary = Color(0xFF111111),
        secondaryContainer = Color(0xFFF5D90A), onSecondaryContainer = Color(0xFF111111),
        background = Color(0xFF0C0C0B), onBackground = Color(0xFFF4F3EE),
        surface = Color(0xFF151512), onSurface = Color(0xFFF4F3EE),
        surfaceVariant = Color(0xFF20201B), onSurfaceVariant = Color(0xFFB9B6AC),
        outline = Color(0xFFF4F3EE), outlineVariant = Color(0xFF3A3A31),
    )
    SkinStyle.DEEP_SEA -> darkColorScheme(
        primary = Color(0xFF7FC8E8), onPrimary = Color(0xFF00323F), secondary = Color(0xFFE8B96A),
        background = Color(0xFF0A1013), surface = Color(0xFF10171B), surfaceVariant = Color(0xFF1A252C),
    )
    SkinStyle.MINT -> darkColorScheme(
        primary = Color(0xFF7FD8C4), onPrimary = Color(0xFF00312A), secondary = Color(0xFF8FD3B6),
        background = Color(0xFF08100E), surface = Color(0xFF0F1917), surfaceVariant = Color(0xFF172622),
    )
    SkinStyle.SAKURA -> darkColorScheme(
        primary = Color(0xFFF0A9BC), onPrimary = Color(0xFF3E1220), secondary = Color(0xFFE7C6D2),
        background = Color(0xFF130C0F), surface = Color(0xFF1B1317), surfaceVariant = Color(0xFF281C21),
    )
    SkinStyle.PAPER -> darkColorScheme(
        primary = Color(0xFFD8C39A), onPrimary = Color(0xFF2A2216), secondary = Color(0xFFC9A227),
        background = Color(0xFF100D0A), surface = Color(0xFF19150F), surfaceVariant = Color(0xFF241E16),
    )
}

private fun presetBrush(preset: BackgroundPreset, dark: Boolean): Brush? = when (preset) {
    BackgroundPreset.NONE -> null
    BackgroundPreset.DEEP_SEA -> Brush.verticalGradient(
        listOf(Color(0xFF071117), Color(0xFF0C2029)).takeIf { dark }
            ?: listOf(Color(0xFFDCEEF7), Color(0xFFF8FBFD)),
    )
    BackgroundPreset.SAKURA -> Brush.verticalGradient(
        listOf(Color(0xFF180D11), Color(0xFF25161C)).takeIf { dark }
            ?: listOf(Color(0xFFFBE7EC), Color(0xFFFFF8FA)),
    )
    BackgroundPreset.MINT -> Brush.verticalGradient(
        listOf(Color(0xFF081410), Color(0xFF0E211C)).takeIf { dark }
            ?: listOf(Color(0xFFDFF3EC), Color(0xFFF6FCF9)),
    )
    BackgroundPreset.PAPER -> Brush.verticalGradient(
        listOf(Color(0xFF14110C), Color(0xFF1E1911)).takeIf { dark }
            ?: listOf(Color(0xFFF7EFDD), Color(0xFFFEFCF6)),
    )
}

/** 默认皮肤排版：iOS 风格 —— 全无衬线、加粗标题、轻微负字距。 */
private val EditorialTypography = Typography().let { b ->
    b.copy(
        displaySmall = b.displaySmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        headlineMedium = b.headlineMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        headlineSmall = b.headlineSmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold),
        titleLarge = b.titleLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = b.titleMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold),
        titleSmall = b.titleSmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold),
        bodyLarge = b.bodyLarge.copy(fontFamily = FontFamily.SansSerif, letterSpacing = 0.1.sp),
        bodyMedium = b.bodyMedium.copy(fontFamily = FontFamily.SansSerif, letterSpacing = 0.1.sp),
        bodySmall = b.bodySmall.copy(fontFamily = FontFamily.SansSerif, letterSpacing = 0.1.sp),
        labelLarge = b.labelLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium),
        labelMedium = b.labelMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium),
        labelSmall = b.labelSmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium),
    )
}

/** 旧版排版：无衬线标题 + 等宽标签（切回「经典」时用）。 */
private val ClassicTypography = Typography().let { b ->
    b.copy(
        displaySmall = b.displaySmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
        headlineMedium = b.headlineMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black),
        titleLarge = b.titleLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, letterSpacing = 0.2.sp),
        titleMedium = b.titleMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp),
        titleSmall = b.titleSmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold),
        bodyLarge = b.bodyLarge.copy(fontFamily = FontFamily.SansSerif, letterSpacing = 0.2.sp),
        bodyMedium = b.bodyMedium.copy(fontFamily = FontFamily.SansSerif, letterSpacing = 0.2.sp),
        bodySmall = b.bodySmall.copy(fontFamily = FontFamily.SansSerif, letterSpacing = 0.15.sp),
        labelLarge = b.labelLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
        labelMedium = b.labelMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
        labelSmall = b.labelSmall.copy(fontFamily = FontFamily.Monospace, letterSpacing = 1.sp),
    )
}

/**
 * 把封面主色压进「可当强调色」的区间：深色提亮（0.72–0.90）、浅色压深（0.34–0.52），
 * 饱和度夹在 0.28–0.72。封面常有极亮/极暗色块，直接当 primary 会糊进背景。
 */
private fun toneForCover(raw: Color, dark: Boolean): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(raw.toArgb(), hsv)
    hsv[1] = hsv[1].coerceIn(0.28f, 0.72f)
    hsv[2] = if (dark) hsv[2].coerceIn(0.72f, 0.90f) else hsv[2].coerceIn(0.34f, 0.52f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

@Composable
fun AsmrTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    style: SkinStyle = SkinStyle.DEEP_SEA,
    backgroundImage: String? = null,
    backgroundPreset: BackgroundPreset = BackgroundPreset.NONE,
    cardAlpha: Float = 1f,
    backgroundBlur: Float = 0f,
    accent: AccentColor = AccentColor.DEFAULT,
    backgroundDim: Float = 0.70f,
    liveBlur: Boolean = true,
    /** 简化动效：把全局动效时长压到一半，见 `Motion.scale`。 */
    simplifiedMotion: Boolean = false,
    /** 液态玻璃档位：关闭 / 轻量（默认）/ 重效果（实验）。只在 iOS 玻璃皮肤下生效。 */
    glassTier: GlassTier = GlassTier.LIGHT,
    /** 减少透明（无障碍）：关掉玻璃层，退回不透明底，见 `LiquidGlassSpec.Off`。 */
    reduceTransparency: Boolean = false,
    /** 封面主色：有在播作品（含暂停）时替代主题强调色；null = 用设置里的主题色。 */
    coverAccent: Color? = null,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val base = if (dark) darkScheme(style) else lightScheme(style)
    val editorial = style == SkinStyle.EDITORIAL
    // iOS 玻璃皮肤不走「明快」的硬描边 / 硬投影分支，用默认 Material 形态 + 半透明材质
    val bright = style == SkinStyle.BRIGHT || style == SkinStyle.CLASSIC
    // 主题色：不影响皮肤本身，只换强调色。
    // 明快皮肤下主色是墨黑（保证纸面可读），强调色只落到「填充」上（选中态那块黄）。
    val scheme = when {
        accent == AccentColor.DEFAULT -> base
        bright -> base.copy(
            secondaryContainer = if (dark) accent.dark else accent.light,
            onSecondaryContainer = if (dark) accent.onDark else accent.onLight,
        )
        else -> base.copy(
            primary = if (dark) accent.dark else accent.light,
            onPrimary = if (dark) accent.onDark else accent.onLight,
        )
    }

    // 有作品在听（暂停也算）时，主题强调色让位给封面主色；没在听时 coverAccent 为 null。
    // 明快皮肤主色是墨黑，封面色只落到 secondaryContainer，与换强调色的规则一致。
    val themed = coverAccent?.let { raw ->
        val c = toneForCover(raw, dark)
        val onC = if (c.luminance() > 0.55f) Color(0xFF111111) else Color.White
        if (bright) {
            scheme.copy(secondaryContainer = c, onSecondaryContainer = onC)
        } else {
            // primary 与 secondary 一起换：只换 primary 会出现「进度条是封面色、状态胶囊还是默认蓝」。
            scheme.copy(
                primary = c,
                onPrimary = onC,
                secondary = c,
                onSecondary = onC,
                secondaryContainer = c.copy(alpha = 0.16f),
                onSecondaryContainer = c,
                tertiary = c,
                onTertiary = onC,
            )
        }
    } ?: scheme

    // 换皮肤 / 换主题色的瞬间，10 多个角色颜色会同时跳变，看起来像闪一下。
    // 这里只给「大面积可见」的角色做插值：底色、卡片、文字、主色。
    // 其余角色（反色、错误色等）只在极小面积出现，插值收益不抵开销。
    val animSpec = Motion.standard<androidx.compose.ui.graphics.Color>(Motion.MEDIUM)
    val schemeAnim = themed.copy(
        primary = androidx.compose.animation.animateColorAsState(themed.primary, animSpec, label = "primary").value,
        onPrimary = androidx.compose.animation.animateColorAsState(themed.onPrimary, animSpec, label = "onPrimary").value,
        secondaryContainer = androidx.compose.animation.animateColorAsState(themed.secondaryContainer, animSpec, label = "secondaryContainer").value,
        onSecondaryContainer = androidx.compose.animation.animateColorAsState(themed.onSecondaryContainer, animSpec, label = "onSecondaryContainer").value,
        background = androidx.compose.animation.animateColorAsState(themed.background, animSpec, label = "background").value,
        surface = androidx.compose.animation.animateColorAsState(themed.surface, animSpec, label = "surface").value,
        surfaceVariant = androidx.compose.animation.animateColorAsState(themed.surfaceVariant, animSpec, label = "surfaceVariant").value,
        onBackground = androidx.compose.animation.animateColorAsState(themed.onBackground, animSpec, label = "onBackground").value,
        onSurface = androidx.compose.animation.animateColorAsState(themed.onSurface, animSpec, label = "onSurface").value,
        onSurfaceVariant = androidx.compose.animation.animateColorAsState(themed.onSurfaceVariant, animSpec, label = "onSurfaceVariant").value,
        outlineVariant = androidx.compose.animation.animateColorAsState(themed.outlineVariant, animSpec, label = "outlineVariant").value,
    )
    // 动效倍率随设置走：所有 tween 都从 Motion 取时长，这里改一处就全局生效。
    // 用 SideEffect 而不是在组合里直接赋值：组合可能被丢弃重试，副作用要等落到树上再做。
    androidx.compose.runtime.SideEffect {
        Motion.applyScale(if (simplifiedMotion) 0.5f else 1f)
    }

    // 放大一点再模糊，避免模糊后四周出现透明边
    val blurModifier = if (backgroundBlur > 0f) {
        Modifier.graphicsLayer { scaleX = 1.12f; scaleY = 1.12f }.blur(backgroundBlur.dp)
    } else {
        Modifier
    }

    // 高斯模糊磨砂（Haze）：背景层注册为模糊源，悬浮栏 / 顶栏通过 LocalHazeState 取用
    val hazeState = remember { HazeState() }
    // 滚动状态：滚动中暂停实时模糊，避免每帧全屏捕获导致掉帧
    val scrollActivity = remember { ScrollActivity() }
    // 液态玻璃材质：只有「玻璃皮肤 + 实时毛玻璃 + 未减少透明」时才有层可画，
    // 其余情况是 LiquidGlassSpec.Off —— 调用点不需要写任何分支。
    // 「减少透明」同时关掉 Haze：`asmrFrost` / `asmrBackdropBlur` 都读 LocalLiveBlur，
    // 一处收口就不会出现「玻璃层没了、模糊还在」的半档状态。
    val effectiveBlur = liveBlur && !reduceTransparency
    val liquidGlass = remember(glassTier, editorial, effectiveBlur, reduceTransparency, dark) {
        LiquidGlassSpec.of(
            tier = if (editorial && effectiveBlur) glassTier else GlassTier.OFF,
            light = !dark,
            reduceTransparency = reduceTransparency,
        )
    }

    CompositionLocalProvider(
        LocalCardAlpha provides cardAlpha.coerceIn(0.15f, 1f),
        LocalBarAlpha provides maxOf(0.78f, cardAlpha).coerceAtMost(1f),
        LocalIsBright provides bright,
        LocalEditorial provides editorial,
        LocalClassicSkin provides (style == SkinStyle.CLASSIC),
        LocalHazeState provides hazeState,
        LocalLiveBlur provides effectiveBlur,
        LocalLiquidGlass provides liquidGlass,
        LocalScrollActivityHolder provides scrollActivity,
        LocalSemanticColors provides semanticColors(dark = dark),
        // 关键：没有 Surface 时 LocalContentColor 默认是黑色，深色模式下纯文本台本会看不见
        LocalContentColor provides schemeAnim.onBackground,
    ) {
        MaterialTheme(
            colorScheme = schemeAnim,
            shapes = if (editorial) EditorialShapes else ClassicShapes,
            typography = if (editorial) EditorialTypography else ClassicTypography,
        ) {
            Box(Modifier.fillMaxSize()) {
                // 背景层：只有背景（底色 / 背景图 / 预设渐变），注册为磨砂模糊源；
                // 内容不放在里面，避免磨砂元素把自身也模糊进去
                Box(
                    Modifier
                        .matchParentSize()
                        .hazeSource(hazeState),
                ) {
                    Box(Modifier.fillMaxSize().background(schemeAnim.background))
                    val imageFile = backgroundImage?.let(::File)?.takeIf { it.isFile }
                    val brush = presetBrush(backgroundPreset, dark)
                    // iOS 玻璃浅色：极浅紫灰渐变把白卡片从底色里托起来（略降亮度，不刺眼）。
                    // 有自定义背景图或预设背景时让位，不叠脏。
                    if (brush == null && imageFile == null && editorial && !dark) {
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFFE5EFF4), Color(0xFFF4F9FB)),
                                ),
                            ),
                        )
                    }
                    when {
                        imageFile != null -> {
                            AsyncImage(
                                model = imageFile,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().then(blurModifier),
                            )
                            // 压一层底色保证文字可读（背景越透，这层越淡）
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(schemeAnim.background.copy(alpha = backgroundDim.coerceIn(0f, 0.97f))),
                            )
                        }
                        brush != null -> Box(Modifier.fillMaxSize().background(brush).then(blurModifier))
                    }
                }
                content()
            }
        }
    }
}
