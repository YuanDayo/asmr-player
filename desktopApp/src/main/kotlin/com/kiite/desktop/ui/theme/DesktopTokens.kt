package com.kiite.desktop.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle

/** KGL 桌面令牌映射：与安卓令牌同源语义，页面层禁止出现裸 dp / Color(0x…)。 */
object Spacing {
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
    val xxxl: Dp = 32.dp
    val huge: Dp = 48.dp
}

object Radius {
    val chip: Dp = 10.dp
    val card: Dp = 12.dp
    val dialog: Dp = 20.dp
    val full: Dp = 999.dp
}

object KiiteDim {
    val navRailWidth: Dp = 176.dp
    val playerBarHeight: Dp = 88.dp
    val minWindowWidth: Dp = 960.dp
    val minWindowHeight: Dp = 640.dp
    val touchTarget: Dp = 48.dp
    val iconSm: Dp = 18.dp
    val iconMd: Dp = 24.dp
    val coverSm: Dp = 52.dp
    val coverMd: Dp = 160.dp
    val coverHero: Dp = 220.dp
    val cardMinWidth: Dp = 210.dp
    val cardImageHeight: Dp = 150.dp
    val videoMinHeight: Dp = 300.dp
    val videoHeightFraction: Float = 0.48f
    val sidebarWidth: Dp = 420.dp
    val dialogWidth: Dp = 620.dp
    val dialogMaxHeight: Dp = 680.dp
    val strokeThin: Dp = 1.dp
    val progressHeight: Dp = 6.dp
    val scrollBarWidth: Dp = 8.dp
    val bannerHeight: Dp = 44.dp
}

object KiiteType {
    val titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    val titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal)
    val bodyStrong = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium)
    val caption = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal)
}

data class KiiteColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val cardAlt: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentOn: Color,
    val accentSoft: Color,
    val divider: Color,
    val warningBg: Color,
    val warningText: Color,
    val danger: Color,
    val overlayScrim: Color,
    val playerSurface: Color,
)

val LightKiiteColors = KiiteColors(
    isDark = false,
    background = Color(0xFFF2F2F6),
    card = Color(0xFFFFFFFF),
    cardAlt = Color(0xFFF7F7FA),
    textPrimary = Color(0xFF1D1D1F),
    textSecondary = Color(0xFF6E6E73),
    accent = Color(0xFF5FC2CE),
    accentOn = Color(0xFF082F33),
    accentSoft = Color(0x215FC2CE),
    divider = Color(0xFFE6E6EC),
    warningBg = Color(0xFFFFF3D6),
    warningText = Color(0xFF6B4B00),
    danger = Color(0xFFD64545),
    overlayScrim = Color(0x66000000),
    playerSurface = Color(0xFF161618),
)

val DarkKiiteColors = KiiteColors(
    isDark = true,
    background = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    cardAlt = Color(0xFF262629),
    textPrimary = Color(0xFFF2F2F7),
    textSecondary = Color(0xFF98989F),
    accent = Color(0xFF5FC2CE),
    accentOn = Color(0xFF062B2F),
    accentSoft = Color(0x335FC2CE),
    divider = Color(0xFF343438),
    warningBg = Color(0xFF3D2E00),
    warningText = Color(0xFFFFD666),
    danger = Color(0xFFFF6B6B),
    overlayScrim = Color(0x88000000),
    playerSurface = Color(0xFF121214),
)

object KiitePaletteHolder {
    var current: KiiteColors = LightKiiteColors
}

val KiiteThemeColors: KiiteColors
    get() = KiitePaletteHolder.current
