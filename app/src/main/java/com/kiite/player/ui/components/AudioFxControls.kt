package com.kiite.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kiite.player.core.AudioFx
import com.kiite.player.core.AudioFxPad
import com.kiite.player.core.AudioFxSettings
import com.kiite.player.ui.asmrShape
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Stroke as StrokeToken
import com.kiite.player.ui.theme.ThemeMode
import kotlin.math.roundToInt

/** 音效面板独有的控件尺寸（有名字、可搜、可一处改）。 */
private object FxDim {
    val eqSliderHeight = 88.dp
    val eqThumb = 14.dp
    val padHeight = 132.dp
    val padDot = 18.dp
    val padGridStep = 4
}

/**
 * 音效控制（场景预设 + 低音 / 环绕 + 可展开的高级 EQ）。
 *
 * 首屏只放**听完马上要调**的四样：启用开关、ASMR 场景预设、低音增强、环绕声。
 * 五段均衡与响度增益收进「高级 EQ」——默认折叠，之前一屏只能看见两段滑块，
 * 想切个预设还得先滚过十条滑杆。高级区展开后五段竖向滑杆并排 + 2D 声场垫，
 * 一屏能同时看到全部五段。
 *
 * 只负责渲染和回调，不持有业务状态：状态在 `MainViewModel.audioFx`，写回走 `onApply`。
 * 音效只挂在播放输出上，永远不改音频文件。
 */
@Composable
fun AudioFxControls(
    fx: AudioFxSettings,
    onApply: (AudioFxSettings) -> Unit,
    /** 打开 / 关闭、重置这类「有结果的动作」用它给一句反馈，弹层里默认不给也行。 */
    say: (String) -> Unit = {},
    /** 弹层里用紧凑排版：少一句说明、间距小一档。 */
    compact: Boolean = false,
) {
    var advanced by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("启用音效", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1f))
            AsmrSwitch(
                checked = fx.enabled,
                onCheckedChange = { on ->
                    onApply(fx.copy(enabled = on))
                    say(if (on) "音效已启用（只影响播放输出，不改音频文件）" else "音效已关闭，输出恢复原样")
                },
            )
        }
        if (!compact) {
            Text(
                "效果器挂在播放输出上，关闭后与未开音效完全一致；音频文件不会被修改。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!fx.enabled) {
            Text(
                "打开上面的开关后可以选场景预设、调低音与环绕。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        Spacer(Modifier.height(if (compact) Spacing.sm else Spacing.md))

        Text("场景预设", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(Spacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            AudioFx.PRESETS.forEach { (name, gains) ->
                AsmrFilterChip(
                    selected = fx.gains == gains,
                    onClick = { onApply(fx.copy(gains = gains)) },
                    label = { Text(name, style = MaterialTheme.typography.labelMedium) },
                )
            }
        }

        Spacer(Modifier.height(Spacing.md))
        Text(
            "低音增强 " + (fx.bassBoost * 100 / 1000) + "%",
            style = MaterialTheme.typography.bodyMedium,
        )
        AsmrSlider(
            value = fx.bassBoost.toFloat(),
            onValueChange = { onApply(fx.copy(bassBoost = it.toInt())) },
            valueRange = 0f..1000f,
            steps = 9,
        )
        Text("环绕声 " + (fx.virtualizer * 100 / 1000) + "%", style = MaterialTheme.typography.bodyMedium)
        AsmrSlider(
            value = fx.virtualizer.toFloat(),
            onValueChange = { onApply(fx.copy(virtualizer = it.toInt())) },
            valueRange = 0f..1000f,
            steps = 9,
        )

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { advanced = !advanced },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.sm),
            ) {
                Text(
                    if (advanced) "收起高级 EQ" else "高级 EQ · 五段均衡 / 响度 / 声场垫",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = {
                    onApply(AudioFxSettings(enabled = true))
                    say("音效已全部重置")
                },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.sm),
            ) { Text("重置为原声", style = MaterialTheme.typography.labelMedium) }
        }

        if (advanced) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(asmrShape(Radius.md))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(Spacing.sm),
            ) {
                Text(
                    "五段均衡（" + AudioFx.presetNameOf(fx) + "）",
                    style = MaterialTheme.typography.labelMedium,
                )
                Spacer(Modifier.height(Spacing.xs))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    fx.gains.forEachIndexed { band, gain ->
                        Column(
                            Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                AudioFx.BAND_LABELS.getOrElse(band) { band.toString() } + " Hz",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            VerticalEqSlider(
                                value = gain.toFloat(),
                                valueRange = AudioFx.GAIN_MIN.toFloat()..AudioFx.GAIN_MAX.toFloat(),
                                onValueChange = { newGain ->
                                    onApply(
                                        fx.copy(
                                            gains = fx.gains.toMutableList().also { list ->
                                                list[band] = newGain.roundToInt()
                                            },
                                        ),
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().height(FxDim.eqSliderHeight),
                            )
                            Text(
                                (if (gain > 0) "+" else "") + gain + " dB",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (gain == 0) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.sm))
                Text(
                    "响度增益 +" + "%.1f".format(fx.loudnessGainMb / 100f) + " dB（录音偏小声的作品用）",
                    style = MaterialTheme.typography.bodySmall,
                )
                AsmrSlider(
                    value = fx.loudnessGainMb.toFloat(),
                    onValueChange = { onApply(fx.copy(loudnessGainMb = it.toInt())) },
                    valueRange = 0f..3000f,
                    steps = 29,
                    height = Spacing.xxl,
                )

                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "声场调音垫（横向环绕宽度 · 纵向低频量）",
                    style = MaterialTheme.typography.labelMedium,
                )
                Spacer(Modifier.height(Spacing.xs))
                FxPad(fx = fx, onApply = onApply)
            }
        }
    }
}

/**
 * 竖向 EQ 滑杆：自绘细轨 + 圆点，顶部为 +12dB、底部为 -12dB。
 *
 * 五段放在一行里，每根只有屏宽的 1/5 左右；用横向 Slider 会窄到拖不动，
 * 竖向排列后热区宽度是整个列宽，纵向 88dp 也足够拇指操作。
 */
@Composable
private fun VerticalEqSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val span = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val accent = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val currentRange by rememberUpdatedState(valueRange)
    val currentOnChange by rememberUpdatedState(onValueChange)

    fun valueAt(y: Float, height: Int): Float {
        if (height <= 0) return currentRange.start
        val f = 1f - (y / height).coerceIn(0f, 1f)
        return currentRange.start + f * (currentRange.endInclusive - currentRange.start)
    }

    Box(
        modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    currentOnChange(valueAt(offset.y, size.height))
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    currentOnChange(valueAt(change.position.y, size.height))
                }
            }
            .drawBehind {
                val cx = size.width / 2f
                val trackW = StrokeToken.thick.toPx()
                val thumbR = FxDim.eqThumb.toPx() / 2f
                val usable = (size.height - thumbR * 2f).coerceAtLeast(1f)
                val cy = thumbR + (1f - fraction) * usable
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(cx - trackW / 2f, thumbR),
                    size = Size(trackW, usable),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f),
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.70f),
                    topLeft = Offset(cx - trackW / 2f, cy),
                    size = Size(trackW, (size.height - thumbR - cy).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f),
                )
                drawCircle(color = accent, radius = thumbR, center = Offset(cx, cy))
            },
    )
}

/**
 * 2D 声场调音垫：横轴 = 环绕宽度，纵轴 = 低频量。
 *
 * 只负责把触点换算成 0–1 归一化坐标再交给 [AudioFxPad]；两个轴的边界与换算都在纯函数里被测过。
 */
@Composable
private fun FxPad(fx: AudioFxSettings, onApply: (AudioFxSettings) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val currentFx by rememberUpdatedState(fx)
    val currentApply by rememberUpdatedState(onApply)
    val (px, py) = AudioFxPad.pointOf(fx)
    val accent = scheme.primary
    val grid = scheme.onSurfaceVariant.copy(alpha = 0.22f)
    val bg = scheme.surface.copy(alpha = 0.65f)

    fun applyAt(x: Float, y: Float) {
        // 归一化在 Box 的 pointerInput 里用当前尺寸算，这里只收 0–1
        currentApply(AudioFxPad.apply(currentFx, x.coerceIn(0f, 1f), y.coerceIn(0f, 1f)))
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(FxDim.padHeight)
            .clip(asmrShape(Radius.md))
            .background(bg)
            .pointerInput(Unit) {
                detectTapGestures { o ->
                    applyAt(o.x / size.width.coerceAtLeast(1), o.y / size.height.coerceAtLeast(1))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    applyAt(
                        change.position.x / size.width.coerceAtLeast(1),
                        change.position.y / size.height.coerceAtLeast(1),
                    )
                }
            }
            .drawBehind {
                val step = FxDim.padGridStep
                for (i in 1 until step) {
                    val fxLine = size.width * i / step
                    val fyLine = size.height * i / step
                    drawLine(grid, Offset(fxLine, 0f), Offset(fxLine, size.height), strokeWidth = 1f)
                    drawLine(grid, Offset(0f, fyLine), Offset(size.width, fyLine), strokeWidth = 1f)
                }
                // 原点 (0,0) 在左上：环绕 0 在左、低频 0 在下（pointOf 已把纵轴翻转好）
                val dot = Offset(px * size.width, py * size.height)
                drawCircle(accent.copy(alpha = 0.18f), radius = FxDim.padDot.toPx(), center = dot)
                drawCircle(Color.White, radius = FxDim.padDot.toPx() / 2f, center = dot)
                drawCircle(accent, radius = FxDim.padDot.toPx() / 2f, center = dot, style = Stroke(2f))
            },
    )
}

@Preview(name = "音效控制 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360)
@Composable
private fun AudioFxControlsPreviewLight() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) {
        Box(Modifier.padding(Spacing.md)) {
            AudioFxControls(
                fx = AudioFxSettings(enabled = true, bassBoost = 300, virtualizer = 500, loudnessGainMb = 1000),
                onApply = {},
            )
        }
    }
}

@Preview(name = "音效控制 · 深色大字体", showBackground = true, backgroundColor = 0xFF121212, widthDp = 360, fontScale = 1.3f)
@Composable
private fun AudioFxControlsPreviewDark() {
    AsmrTheme(themeMode = ThemeMode.DARK) {
        Box(Modifier.padding(Spacing.md)) {
            AudioFxControls(
                fx = AudioFxSettings(enabled = true, bassBoost = 700, virtualizer = 200),
                onApply = {},
                compact = true,
            )
        }
    }
}
