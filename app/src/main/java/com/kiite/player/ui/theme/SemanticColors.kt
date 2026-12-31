package com.kiite.player.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 语义色调色板：错误/危险、成功、警告与高可读次级文字。
 *
 * 为什么不直接用 `colorScheme.error` / `onSurfaceVariant`：
 * - 默认皮肤浅色 `error = #FF3B30` 在白底上对比度仅 3.55:1，`onSurfaceVariant = #7C7688`
 *   在浅紫灰底上只有 3.87:1，小字号正文/说明文字达不到 WCAG AA（4.5:1）。
 * - 这里提供经对比度核验的语义角色色，通过 [AsmrTheme] 的 CompositionLocal 下发，
 *   不改动全局 `colorScheme`，未接入的页面保持原样。
 */
data class SemanticColorPalette(
    /** 错误图标/文字（用于浅底或白底）。 */
    val danger: Color,
    /** 实色危险按钮底色。 */
    val dangerSolid: Color,
    /** 实色危险按钮上的文字色。 */
    val onDangerSolid: Color,
    /** 错误提示条底色。 */
    val dangerContainer: Color,
    /** 错误提示条上的文字与图标色（与 dangerContainer 成对，≥4.5:1）。 */
    val onDangerContainer: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    /** 高可读次级正文/说明色（在 background、surface、surfaceVariant 上均 ≥4.5:1）。 */
    val mutedText: Color,
)

private fun lightSemanticPalette() = SemanticColorPalette(
    danger = Color(0xFFC62828),
    dangerSolid = Color(0xFFC62828),
    onDangerSolid = Color(0xFFFFFFFF),
    dangerContainer = Color(0xFFFBECEA),
    onDangerContainer = Color(0xFFA61B1B),
    success = Color(0xFF1E6B45),
    successContainer = Color(0xFFE6F4EC),
    onSuccessContainer = Color(0xFF1E6B45),
    warning = Color(0xFF7A3E00),
    warningContainer = Color(0xFFFFF1DC),
    onWarningContainer = Color(0xFF7A3E00),
    mutedText = Color(0xFF575162),
)

private fun darkSemanticPalette() = SemanticColorPalette(
    danger = Color(0xFFFFB4AB),
    dangerSolid = Color(0xFFC62828),
    onDangerSolid = Color(0xFFFFFFFF),
    dangerContainer = Color(0xFF3B1515),
    onDangerContainer = Color(0xFFFFDAD6),
    success = Color(0xFF9ED8B8),
    successContainer = Color(0xFF143626),
    onSuccessContainer = Color(0xFFBDF0D5),
    warning = Color(0xFFF2C17E),
    warningContainer = Color(0xFF3B2A12),
    onWarningContainer = Color(0xFFFADFB8),
    mutedText = Color(0xFFC6C1D0),
)

fun semanticColors(dark: Boolean): SemanticColorPalette =
    if (dark) darkSemanticPalette() else lightSemanticPalette()

val LocalSemanticColors = compositionLocalOf { lightSemanticPalette() }

/** 当前语义色调色板：用法与 `MaterialTheme.colorScheme` 一致。 */
val SemanticColors: SemanticColorPalette
    @Composable @ReadOnlyComposable get() = LocalSemanticColors.current
