package com.kiite.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Stroke
import com.kiite.player.ui.theme.ThemeMode
import com.kiite.player.ui.theme.TouchTarget
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch

/**
 * 项目统一的开关。
 *
 * 外观沿用 Miuix 的 HyperOS 开关（50 × 28.5dp），但**外框固定成 52 × 32dp** ——
 * 这正是 M3 Switch 的历史尺寸。换库时行高、右边缘对齐、点按位置都不变，
 * 不会出现「同一张设置页里开关忽大忽小」。
 *
 * 尺寸写死在这里而不是 Miuix 的默认值：Miuix 的开关没有尺寸参数，
 * 只能靠外层盒子统一占位。
 */
private object SwitchTokens {
    val width = 52.dp
    val height = 32.dp
}

/**
 * 项目统一的筛选 chip：**无描边**，靠底色分档。
 *
 * M3 的 FilterChip 未选中时是一圈 1dp 描边（浅色下是灰线、深色下是白线），
 * 一屏排七八个就是「一排小方框」—— 和「卡片无描边、靠底色分层」的整体语言冲突。
 * 现在：未选中 = `surfaceVariant` 实底 + 正文色字；选中仍走 M3 的主色容器。
 * 形状走 `asmrShape(Radius.pill)`，和其它胶囊同一套连续曲率。
 */
@Composable
fun AsmrFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    /** true 为胶囊形（默认），false 为列表行同档圆角 Radius.md。 */
    rounded: Boolean = true,
) {
    androidx.compose.material3.FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        shape = com.kiite.player.ui.asmrShape(if (rounded) Radius.pill else Radius.md),
        border = null,
        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            labelColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

@Composable
fun AsmrSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier.size(SwitchTokens.width, SwitchTokens.height),
        contentAlignment = Alignment.Center,
    ) {
        MiuixSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

/**
 * 项目统一的滑杆：**细轨道 + 单点**。
 *
 * 这套外观不是新发明的 —— 播放页走带（`PlayerScreen` 的 `Transport`）早就是
 * 4dp 轨道 + 15dp 圆点，注释里写明「M3 默认那套粗轨道加停止点又重又吵」。
 * 把它提成公共控件，设置页、音效页、播放页从此是同一根滑杆。
 *
 * 为什么不用 Miuix 的 Slider：它的轨道高度**就是**可拖拽区域
 * （`SliderDefaults.MinHeight = 30dp`），调细就没人按得住；保持 30dp 又粗一圈。
 *
 * 触控高度仍是 [TouchTarget.min]（48dp）：轨道只有 4dp，但手指按在轨道上下
 * 24dp 内都能拖动。
 */
private object SliderTokens {
    val height = TouchTarget.min
    /** 设置类滑杆的圆点：16dp 太小、手指盖住就看不见当前值，抬到 20dp。 */
    val thumb = IconSize.md
    /** 播放页液态玻璃档保留 16dp 白点（走带高度只有 30dp，且配了主色光晕）。 */
    val liquidThumb = IconSize.xs
    /** 非玻璃档轨道加粗到 6dp，细轨在深色底上几乎看不见进度。 */
    val track = 6.dp
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AsmrSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    /**
     * 控件高度（也就是拖拽热区高度）。默认 [TouchTarget.min]；
     * 播放页走带为了把垂直空间让给台词，显式传 30dp。
     */
    height: Dp = TouchTarget.min,
    onValueChangeFinished: (() -> Unit)? = null,
    /**
     * 液态玻璃档：轨道内凹 + 主色渐变填充 + 白色光点滑块。
     *
     * 默认 false，设置页 / 音效页那两处滑杆保持原样 —— 它们是「调参数」，
     * 不需要在玻璃上再叠一层玻璃；只有播放页走带是「内容本身」，才吃这套材质。
     */
    liquid: Boolean = false,
    /** 封面主色：填充与滑块的色相来源，`null` 时用皮肤主色。 */
    tint: Color? = null,
    /** 轨道上的刻度（0–1）：播放页用它标出这一集的全部书签位置。 */
    marks: List<Float> = emptyList(),
) {
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val accent = tint ?: MaterialTheme.colorScheme.primary

    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.height(height),
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        thumb = {
            if (liquid) {
                // 白色光点：外圈一圈主色光晕，拖到哪儿都看得见（深色封面上尤其）
                Box(Modifier.size(SliderTokens.liquidThumb)) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawBehind {
                                drawCircle(
                                    accent.copy(alpha = 0.30f),
                                    radius = size.minDimension * 0.95f,
                                )
                            },
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                }
            } else {
                Box(
                    Modifier
                        .size(SliderTokens.thumb)
                        .clip(CircleShape)
                        .background(if (enabled) accent else accent.copy(alpha = 0.38f)),
                )
            }
        },
        track = {
            val trackHeight = if (liquid) Stroke.thick else SliderTokens.track
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (liquid) 0.20f else 0.16f))
                    .then(
                        if (liquid) {
                            // 内凹：上沿压暗一档，凹槽才不是一根平涂的条
                            Modifier.drawBehind {
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.22f),
                                        1f to Color.Transparent,
                                        startY = 0f,
                                        endY = size.height,
                                    ),
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(trackHeight)
                        .clip(CircleShape)
                        .background(
                            if (liquid) {
                                Brush.horizontalGradient(
                                    listOf(accent.copy(alpha = 0.72f), accent),
                                )
                            } else {
                                SolidColor(if (enabled) accent else accent.copy(alpha = 0.38f))
                            },
                        ),
                )
                if (marks.isNotEmpty()) {
                    Canvas(Modifier.matchParentSize()) {
                        val cy = size.height / 2f
                        marks.forEach { f ->
                            val x = f.coerceIn(0f, 1f) * size.width
                            // 白圈 + 主色芯：压在填充条上、未播放轨道上都看得清
                            drawCircle(Color.White.copy(alpha = 0.92f), 1.8.dp.toPx(), Offset(x, cy))
                            drawCircle(accent, 0.9.dp.toPx(), Offset(x, cy))
                        }
                    }
                }
            }
        },
    )
}

@Preview(name = "筛选 chip · 浅色大字体", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 320, fontScale = 1.3f)
@Composable
private fun AsmrFilterChipPreviewLight() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) {
        Row(Modifier.padding(Spacing.md)) {
            AsmrFilterChip(selected = true, onClick = {}, label = { Text("已选中", style = MaterialTheme.typography.labelMedium) })
            AsmrFilterChip(selected = false, onClick = {}, label = { Text("未选中", style = MaterialTheme.typography.labelMedium) })
        }
    }
}

@Preview(name = "筛选 chip · 深色", showBackground = true, backgroundColor = 0xFF121212, widthDp = 320)
@Composable
private fun AsmrFilterChipPreviewDark() {
    AsmrTheme(themeMode = ThemeMode.DARK) {
        Row(Modifier.padding(Spacing.md)) {
            AsmrFilterChip(selected = true, onClick = {}, label = { Text("已选中", style = MaterialTheme.typography.labelMedium) })
            AsmrFilterChip(selected = false, onClick = {}, label = { Text("未选中", style = MaterialTheme.typography.labelMedium) })
        }
    }
}

@Preview(name = "开关与滑杆 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 320)
@Composable
private fun AsmrSwitchSliderPreviewLight() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) {
        Column(Modifier.padding(Spacing.md)) {
            AsmrSwitch(checked = true, onCheckedChange = {})
            AsmrSlider(value = 0.4f, onValueChange = {})
        }
    }
}

@Preview(name = "开关与滑杆 · 深色", showBackground = true, backgroundColor = 0xFF121212, widthDp = 320)
@Composable
private fun AsmrSwitchSliderPreviewDark() {
    AsmrTheme(themeMode = ThemeMode.DARK) {
        Column(Modifier.padding(Spacing.md)) {
            AsmrSwitch(checked = false, onCheckedChange = {})
            AsmrSlider(value = 0.7f, onValueChange = {}, enabled = false)
        }
    }
}
