package com.kiite.player.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import com.kiite.player.ui.asmrBorder
import com.kiite.player.ui.asmrShape
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.ControlSize
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.SemanticColors
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.TouchTarget
import com.kiite.player.ui.theme.liquidPress

/**
 * 操作按钮：全项目只有这三种。
 *
 * 收这一层之前，「确认 / 取消」在对话框里是 Material `TextButton`、在播放页定时菜单里是
 * `DropdownMenuItem`、在作品详情里是自写的 `DetailAction`、在台本空态里是 `Button` ——
 * 同一个语义四种长相，这正是「不同页面控件风格不一」最直接的来源。
 * 现在按**语义**分三个，不按页面分：
 *
 * - [PrimaryAction]：一段区域里只该有一个的主操作（播放全部、开始计时）。实心主色胶囊。
 * - [SecondaryAction]：并列的其他操作（加入队列、收藏、编辑）。`surfaceVariant` 底 + 发丝边。
 * - [TextAction]：对话框 / 菜单里的轻量文字钮（取消、关闭），没有底色。
 *
 * 尺寸统一到 [ControlSize.action]（48dp）：页面级操作按钮的点击区不许再小。
 * 样式只有一份，皮肤差异（圆角下限、材质）仍然由 `asmrShape` / `asmrBorder` 决定。
 */
@Composable
fun PrimaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    /** true：12dp 圆角、内容居中、禁用态用不透明底+可读文字（样板页新规范）；默认 false 保持旧外观。 */
    cleanStyle: Boolean = false,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    ActionSurface(
        text = text,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        enabled = enabled,
        primary = true,
        cleanStyle = cleanStyle,
        containerColor = containerColor,
        contentColor = contentColor,
    )
}

/** 与 [PrimaryAction] 并列的次要操作：有底、有发丝边，浅色下也能看出边界。 */
@Composable
fun SecondaryAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    cleanStyle: Boolean = false,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    ActionSurface(
        text = text,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        enabled = enabled,
        primary = false,
        cleanStyle = cleanStyle,
        containerColor = containerColor,
        contentColor = contentColor,
    )
}

/** 无底色文字钮：只用在对话框、菜单这类「已经在一个容器里」的场合。 */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = TouchTarget.min),
        enabled = enabled,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) color else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ActionSurface(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: ImageVector?,
    enabled: Boolean,
    primary: Boolean,
    cleanStyle: Boolean,
    containerColor: Color?,
    contentColor: Color?,
) {
    val shape = asmrShape(if (cleanStyle) Radius.md else Radius.pill)
    val bg = containerColor ?: if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = contentColor ?: if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val tint = if (cleanStyle && !enabled) MaterialTheme.colorScheme.onSurfaceVariant else fg
    // 副操作补一道发丝描边：淡色底在浅色页面上没有边界，看起来像一段文字
    val edge = if (primary || (cleanStyle && containerColor == null)) Modifier else asmrBorder(shape)
    // 液态玻璃下按下会「陷一下」：同一个 InteractionSource 交给 Surface 的 clickable，
    // 才收得到 PressInteraction。非玻璃皮肤里 liquidPress 原样返回，涟漪不受影响。
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = ControlSize.action)
            .then(edge)
            .liquidPress(interaction),
        interactionSource = interaction,
        shape = shape,
        color = when {
            enabled -> bg
            cleanStyle -> MaterialTheme.colorScheme.surfaceVariant
            else -> bg.copy(alpha = 0.5f)
        },
        contentColor = tint,
    ) {
        Row(
            Modifier
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            horizontalArrangement = if (cleanStyle) Arrangement.Center else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(IconSize.xs), tint = tint)
                Spacer(Modifier.width(Spacing.xs))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
        }
    }
}

// ---------------- 预览 ----------------

@Composable
private fun ActionButtonsPreviewContent() {
    Column(
        Modifier.fillMaxWidth().padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        PrimaryAction(text = "播放全部", onClick = {}, modifier = Modifier.fillMaxWidth())
        SecondaryAction(text = "加入队列", onClick = {}, modifier = Modifier.fillMaxWidth())
        SecondaryAction(text = "收藏", onClick = {}, enabled = false)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TextAction(text = "取消", onClick = {}, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextAction(text = "删除", onClick = {}, color = MaterialTheme.colorScheme.error)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TextAction(text = "取消", onClick = {}, color = SemanticColors.mutedText)
            PrimaryAction(
                text = "退出登录",
                onClick = {},
                cleanStyle = true,
                containerColor = SemanticColors.dangerSolid,
                contentColor = SemanticColors.onDangerSolid,
            )
        }
        PrimaryAction(
            text = "禁用态示例",
            onClick = {},
            enabled = false,
            cleanStyle = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "触控下限 " + TouchTarget.min.value.toInt() + "dp",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(name = "操作按钮 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360)
@Composable
private fun ActionButtonsPreviewLight() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.LIGHT) { ActionButtonsPreviewContent() }
}

@Preview(name = "操作按钮 · 深色", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360)
@Composable
private fun ActionButtonsPreviewDark() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.DARK) { ActionButtonsPreviewContent() }
}
