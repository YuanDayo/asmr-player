package com.kiite.player.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 液态玻璃（Liquid Glass）材质令牌。
 *
 * 现有「iOS 玻璃」本质是 frosted glass：高斯模糊 + 半透明叠色 + 一道静态上亮边。
 * 液态玻璃多出来的三样东西是**镜面高光、边缘色散、封面环境光**，再叠一层极淡噪点。
 * 这里把这几样拆成可组合的数值，页面只决定「用哪一档」，不再各自手写渐变。
 *
 * 分层顺序（从下往上，`Modifier.asmrLiquidGlass` 负责实现）：
 *
 * 1. 模糊层（Haze，把身后内容糊掉，不带 tint）；
 * 2. 底色层（调用点给的半透明 surface，见 `LiquidGlassPanel`）；
 * 3. 折射层（本版只做边缘色散描边，见 [RefractionSpec]）；
 * 4. 镜面高光（顶部径向高光 + 斜向纱光，可随按压轻移）；
 * 5. 边缘光 / 包边（上亮下淡的 1dp 内描边）；
 * 6. 噪点（叠加混合的灰噪声，默认极淡）。
 *
 * **Android 上没有 `glassEffect` 那条私有管线**，所以这里复刻的是观感，不是效果本身：
 * 真正的位移折射需要 RenderNode / 自定义 RenderEffect，风险与收益不成比例，
 * 只留一个默认关闭的实验档（[GlassTier.FULL]）。
 */
enum class GlassTier(val id: String, val label: String) {
    /** 关闭：退回半透明纯色（等价于现有的「实时毛玻璃」关闭）。 */
    OFF("off", "关闭"),

    /** 轻量档（默认）：模糊 + 高光 + 边缘光 + 极淡色散描边，不做位移折射。 */
    LIGHT("light", "轻量"),

    /** 实验档：加深色散与噪点，只在真机 GPU 上验；掉帧就退回轻量档。 */
    FULL("full", "重效果");

    companion object {
        fun of(id: String?): GlassTier = values().firstOrNull { it.id == id } ?: LIGHT
    }
}

/** 镜面高光：位置用 0–1 的相对坐标，跟随尺寸缩放。 */
data class SpecularSpec(
    /** 顶部径向高光强度（白）。 */
    val alpha: Float = 0f,
    /** 斜向纱光强度（白）。 */
    val sheenAlpha: Float = 0f,
    /** 高光中心：横向相对位置。 */
    val centerX: Float = 0.24f,
    /** 高光中心：纵向相对位置。0 = 贴着上沿，这是「光从上面打下来」的来源。 */
    val centerY: Float = 0f,
    /** 径向半径相对「长边」的倍数。 */
    val radiusScale: Float = 1.25f,
    /** 按下时高光点向内移动的比例（0 = 不动）。 */
    val pressShift: Float = 0.07f,
)

/**
 * 折射：本版只做**边缘色散描边**。
 *
 * 真实折射要把身后内容按法线位移再采样，Android 上没有便宜通路；色散描边是它的
 * 视觉签名（边缘出现一圈很淡的彩色），成本只有一次描边。
 */
data class RefractionSpec(
    val enabled: Boolean = false,
    /** 色散描边强度；0 = 不画。 */
    val dispersionAlpha: Float = 0f,
    /** 色散描边宽度。 */
    val rimWidth: Dp = 1.dp,
)

/** 边缘光：上亮下淡的 1dp 内描边，替代原来的 `litEdge` 外描边。 */
data class EdgeLightSpec(
    val topAlpha: Float = 0f,
    val bottomAlpha: Float = 0f,
    val width: Dp = 1.dp,
)

/** 玻璃底色：`alpha` 是「把封面主色混进底色」的比例，0 = 完全用皮肤底色。 */
data class GlassTintSpec(val alpha: Float = 0f)

/** 噪点：叠加混合的灰噪声，强度即绘制 alpha。 */
data class GrainSpec(val alpha: Float = 0f)

/** 包边：iOS 27 的 bezel 观感，用一圈内侧白描边近似。 */
data class BezelSpec(
    val alpha: Float = 0f,
    val width: Dp = 1.dp,
)

/**
 * 当前生效的液态玻璃材质。
 *
 * 只有「iOS 玻璃皮肤 + 实时毛玻璃开启 + 未开启减少透明」时 [enabled] 才为真；
 * 其余情况所有层都不画，调用点退回原有的半透明纯色 —— 关闭路径与改动前完全一致。
 */
data class LiquidGlassSpec(
    val enabled: Boolean = false,
    val tier: GlassTier = GlassTier.OFF,
    val specular: SpecularSpec = SpecularSpec(),
    val refraction: RefractionSpec = RefractionSpec(),
    val edge: EdgeLightSpec = EdgeLightSpec(),
    val tint: GlassTintSpec = GlassTintSpec(),
    val grain: GrainSpec = GrainSpec(),
    val bezel: BezelSpec = BezelSpec(),
) {
    companion object {
        /** 关：所有层为 0，`asmrLiquidGlass` 原样返回 Modifier。 */
        val Off = LiquidGlassSpec()

        /**
         * 按皮肤 / 明暗 / 档位算出一份材质。
         *
         * 数值来自仓库根的 HTML 原型（`liquid-glass-player/index.html`）在深色下的那套
         * 玻璃基类：径向白 `.34 → 0`、斜向纱光 `.20/.07/.13`、内阴影上 `.55` 下 `.12`、
         * 噪点 `5%`。浅色下整体再压一档 —— 白玻璃叠在白底上很容易糊成一片，只保留轮廓。
         */
        fun of(
            tier: GlassTier,
            light: Boolean,
            reduceTransparency: Boolean = false,
        ): LiquidGlassSpec {
            if (reduceTransparency || tier == GlassTier.OFF) return Off
            val heavy = tier == GlassTier.FULL
            return LiquidGlassSpec(
                enabled = true,
                tier = tier,
                specular = SpecularSpec(
                    alpha = if (light) 0.52f else 0.30f,
                    sheenAlpha = if (light) 0.14f else 0.10f,
                    pressShift = if (heavy) 0.10f else 0.07f,
                ),
                refraction = RefractionSpec(
                    enabled = true,
                    dispersionAlpha = when {
                        heavy -> 0.20f
                        light -> 0.05f
                        else -> 0.09f
                    },
                ),
                edge = EdgeLightSpec(
                    // 边缘光是「上沿一道扫光」，不是描边：取消卡片描边之后，
                    // 这里再给 0.8 的白线就变成用户说的「明显的描边」了。
                    topAlpha = if (light) 0.52f else 0.34f,
                    bottomAlpha = if (light) 0.04f else 0.08f,
                ),
                tint = GlassTintSpec(alpha = if (light) 0.10f else 0.16f),
                grain = GrainSpec(alpha = if (heavy) 0.60f else 0.40f),
                bezel = BezelSpec(alpha = if (light) 0.10f else 0.10f),
            )
        }
    }
}

/**
 * 当前页面的液态玻璃材质，由 [AsmrTheme][com.kiite.player.ui.theme.AsmrTheme] 下发。
 *
 * 默认 [LiquidGlassSpec.Off]：预览、单测、未接主题的宿主里所有玻璃层自动不画，
 * 不需要每个调用点判空。
 */
val LocalLiquidGlass = staticCompositionLocalOf { LiquidGlassSpec.Off }
