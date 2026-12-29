package com.kiite.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kiite.player.core.FeatureTourStep
import com.kiite.player.core.FEATURE_TOUR_STEPS
import com.kiite.player.ui.components.IconTileSize
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.components.TintedIconTile
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.ThemeMode
import com.kiite.player.ui.theme.TouchTarget
import kotlinx.coroutines.launch

/** 教程页的小尺寸：点指示器与要点圆点，命名常量而非散在布局里的字面量。 */
private val TourDot = 8.dp
private val TourDotActive = 20.dp
private val TourTipDot = 6.dp

/** 教程步骤的图标：core 不依赖图标库，这里按稳定 id 映射。 */
private fun tourIcon(id: String): ImageVector = when (id) {
    "discover" -> Icons.Default.Cloud
    "search" -> Icons.Default.Search
    "player" -> Icons.Default.PlayCircle
    "backup" -> Icons.Default.Save
    "relocate" -> Icons.Default.SwapHoriz
    "script" -> Icons.Default.Description
    "download" -> Icons.Default.Download
    else -> Icons.Default.Favorite
}

/**
 * 更新后的「新功能演示教程」：全屏覆盖层，一次讲完 2.6 的重要变化。
 *
 * 与首启引导同一套交互语言（横向翻页 + 圆点 + 跳过/下一步），但文案来自
 * core/[FEATURE_TOUR_STEPS]（纯数据，有单测）。触发时机见 core/featureTourTrigger：
 * 老用户升级后弹一次，新装用户走完首启引导不会再叠这一份。
 *
 * 「跳过」直接结束并记已看；设置 → 关于 → 功能介绍与教程可随时重看。
 */
@Composable
fun FeatureTourScreen(onDone: () -> Unit) {
    val pager = rememberPagerState(pageCount = { FEATURE_TOUR_STEPS.size })
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val last = pager.currentPage == FEATURE_TOUR_STEPS.lastIndex
    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { /* 只为止住穿透，不做事 */ },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(Spacing.lg),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "新功能教程 · " + (pager.currentPage + 1) + " / " + FEATURE_TOUR_STEPS.size,
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
                TextAction(
                    text = "跳过",
                    onClick = onDone,
                    color = scheme.onSurfaceVariant,
                )
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { index ->
                FeatureTourPageContent(FEATURE_TOUR_STEPS[index])
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FEATURE_TOUR_STEPS.indices.forEach { i ->
                    val active = i == pager.currentPage
                    Box(
                        Modifier
                            .padding(horizontal = Spacing.xxs)
                            .size(width = if (active) TourDotActive else TourDot, height = TourDot)
                            .clip(CircleShape)
                            .background(if (active) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.3f)),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pager.currentPage > 0) {
                    TextAction(
                        text = "上一页",
                        onClick = {
                            scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                        },
                        color = scheme.onSurfaceVariant,
                    )
                }
                PrimaryAction(
                    text = if (last) "开始使用" else "下一步",
                    onClick = {
                        if (last) {
                            onDone()
                        } else {
                            scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = TouchTarget.row),
                )
            }
        }
    }
}

/** 教程中的一页：图标底块 + 主题标签 + 标题 + 正文 + 要点列表（可滚动，防大字体溢出）。 */
@Composable
private fun FeatureTourPageContent(step: FeatureTourStep) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TintedIconTile(
            icon = tourIcon(step.id),
            size = IconTileSize.lg,
            iconSize = IconSize.hero,
            corner = Radius.xxl,
            tint = scheme.primary,
        )
        Spacer(Modifier.height(Spacing.lg))
        Surface(
            shape = asmrShape(Radius.pill),
            color = scheme.secondaryContainer,
        ) {
            Text(
                step.tag,
                Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSecondaryContainer,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Text(
            step.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            step.body,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (step.tips.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.lg))
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                step.tips.forEach { tip ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier
                                .padding(top = Spacing.xs)
                                .size(TourTipDot)
                                .clip(CircleShape)
                                .background(scheme.primary),
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Text(
                            tip,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

// ---------------- 预览 ----------------

@Composable
private fun FeatureTourPreviewFrame(content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Box(Modifier.padding(Spacing.lg)) { content() }
    }
}

@Preview(name = "新功能教程 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, heightDp = 640)
@Composable
private fun FeatureTourPreviewLight() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) {
        FeatureTourPreviewFrame { FeatureTourPageContent(FEATURE_TOUR_STEPS.first()) }
    }
}

@Preview(name = "新功能教程 · 深色", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360, heightDp = 640)
@Composable
private fun FeatureTourPreviewDark() {
    AsmrTheme(themeMode = ThemeMode.DARK) {
        FeatureTourPreviewFrame { FeatureTourPageContent(FEATURE_TOUR_STEPS[1]) }
    }
}

@Preview(name = "新功能教程 · 大字体", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, heightDp = 720, fontScale = 1.3f)
@Composable
private fun FeatureTourPreviewLarge() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) {
        FeatureTourPreviewFrame { FeatureTourPageContent(FEATURE_TOUR_STEPS.last()) }
    }
}
