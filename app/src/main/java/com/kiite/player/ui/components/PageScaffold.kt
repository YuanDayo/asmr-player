package com.kiite.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kiite.player.ui.AsmrCard
import com.kiite.player.ui.TrackScroll
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.ControlSize
import com.kiite.player.ui.theme.LocalBottomBarInset
import com.kiite.player.ui.theme.LocalTopBarMetrics
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.ThemeMode

/**
 * 二级页统一骨架：**返回 + 标题 + 安全区 + 顶/底悬浮层占位**。
 *
 * 为什么收这一层：顶栏与底部导航胶囊都是「浮在内容之上」的层，页面必须自己让出
 * `LocalTopBarMetrics` / `LocalBottomBarInset`，否则内容就会钻到磨砂条与胶囊底下。
 * 以前每个二级页各自写 `verticalScroll` + `padding(top / bottom)`，漏一个或手写固定 dp，
 * 就复现「底部胶囊压住最后一行字」的事故（参考截图里的典型缺陷）。
 *
 * 本骨架把三件事定死，页面只负责往 [content] 里塞控件：
 * 1. 顶部用 `LocalTopBarMetrics.current.total`（安全区 + 栏高），首屏标题不被磨砂条挡；
 * 2. 底部用 `LocalBottomBarInset.current + Spacing.md`（手势条 + 导航胶囊 + 迷你条 + 呼吸），
 *    页面**不再手写固定 bottom dp**；有吸底主按钮的页面用 [extraBottom] 追加按钮高度；
 * 3. 滚动追踪 `TrackScroll` 与 `BackHandler` 内置，页面不用各写一遍。
 *
 * 阅读型二级页（关于、开源许可、法律）**不额外挂底部功能胶囊**，只避让全局导航胶囊；
 * 骨架不提供「底部工具条」槽位，从结构上避免再出现「悬浮胶囊压正文」。
 */
@Composable
fun SubPageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    /** 吸底主按钮等额外交付的高度（如下载管理的「解压并入库」吸底条）。 */
    extraBottom: Dp = 0.dp,
    /** 返回键的读屏名称：设置子页统一「返回设置」。 */
    backDescription: String = "返回",
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(enabled = true) { onBack() }
    TrackScroll(scrollState)
    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = Spacing.md)
                .padding(
                    top = LocalTopBarMetrics.current.total,
                    bottom = LocalBottomBarInset.current + Spacing.md + extraBottom,
                ),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(ControlSize.action)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, backDescription, Modifier.size(ControlSize.bar))
                }
                Text(
                    title,
                    // 只留中文页名：与设置首页的大标题同一套字阶，不再叠一行英文装饰
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(Spacing.itemGap))
            content()
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}

/**
 * 全屏二级页统一顶栏（D6）：← 返回 + 标题（可带副标题）+ 右侧操作槽。
 * 云端详情 / 收藏 / DLsite 下载页 / 文件选择 / 首页二级页 / 书签与历史共用同一结构，
 * 返回键读屏名称与状态栏避让保持一致。
 */
@Composable
fun SubPageTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    backDescription: String = "返回",
    titleStyle: TextStyle = MaterialTheme.typography.titleMedium,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, backDescription)
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = titleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

/**
 * 一级 Tab 页骨架（最小版）：整页一条 `verticalScroll` 列，让出顶栏安全区与底部悬浮栏。
 *
 * 一级页的大标题是跟着内容一起滚走的（HyperOS 那套「大标题滚走 → 顶栏变磨砂」），
 * 所以顶部只让 `safeTop`，不再让整条栏高；底部消费 `LocalBottomBarInset`。
 * 列表型一级页（`LazyColumn` / 网格）仍走各自的 `contentPadding`，由 [SubPageScaffold] 的同一组
 * 令牌保证数值一致。
 */
@Composable
fun KiitePageScaffold(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    TrackScroll(scrollState)
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(
                top = LocalTopBarMetrics.current.safeTop,
                bottom = LocalBottomBarInset.current,
            ),
        content = content,
    )
}

// ---------------- 预览（浅 / 深 / 1.3x 大字体） ----------------

@Composable
private fun SubPageScaffoldPreviewContent() {
    SubPageScaffold(title = "关于", onBack = {}, scrollState = rememberScrollState(), backDescription = "返回设置") {
        AsmrCard {
            Column(Modifier.padding(Spacing.lg)) {
                Text("示例卡片", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "二级页标题与正文都落在骨架的 safeDrawing 与悬浮栏占位之内。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        AsmrCard {
            Text(
                "最后一行不会被底部导航胶囊压住",
                Modifier.padding(Spacing.lg),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Preview(name = "二级页骨架 · 浅色", showBackground = true, backgroundColor = 0xFFF2F2F6, widthDp = 360, heightDp = 420)
@Composable
private fun SubPageScaffoldPreviewLight() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) { SubPageScaffoldPreviewContent() }
}

@Preview(name = "二级页骨架 · 深色", showBackground = true, backgroundColor = 0xFF000000, widthDp = 360, heightDp = 420)
@Composable
private fun SubPageScaffoldPreviewDark() {
    AsmrTheme(themeMode = ThemeMode.DARK) { SubPageScaffoldPreviewContent() }
}

@Preview(name = "二级页骨架 · 1.3x 大字体", showBackground = true, backgroundColor = 0xFFF2F2F6, widthDp = 360, heightDp = 420, fontScale = 1.3f)
@Composable
private fun SubPageScaffoldPreviewLarge() {
    AsmrTheme(themeMode = ThemeMode.LIGHT) { SubPageScaffoldPreviewContent() }
}
