package com.kiite.player.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.components.EmptyState
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.core.Bookmark
import com.kiite.player.core.HistoryMath
import com.kiite.player.core.HistoryRecord
import com.kiite.player.core.ScanResult
import com.kiite.player.data.AppSettings
import com.kiite.player.ui.theme.AccentFill
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.LocalBottomBarInset
import com.kiite.player.ui.theme.LocalTabReselect
import com.kiite.player.ui.theme.LocalTopBarMetrics
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Stroke
import com.kiite.player.ui.theme.pagePushIn
import com.kiite.player.ui.theme.pagePushOut
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

// ---------------- 二级页：播放历史 / 收听统计 / 已购作品 ----------------

/**
 * 首页二级页的统一外壳：返回 + 标题 + 副标题，内容区自己滚。
 *
 * 打开期间全局顶栏与悬浮底栏让位（见 HomeScreen 的 onOverlayChange），
 * 这里只让出状态栏与系统导航条，整屏高度都留给内容。
 */
@Composable
internal fun HomeSubPageScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .background(MaterialTheme.colorScheme.background),
    ) {
        com.kiite.player.ui.components.SubPageTopBar(
            title = title,
            subtitle = subtitle,
            onBack = onBack,
            modifier = Modifier.padding(top = LocalTopBarMetrics.current.safeTop + Spacing.md, bottom = Spacing.sm),
            titleStyle = MaterialTheme.typography.titleLarge,
        )
        Column(Modifier.weight(1f), content = content)
    }
}

/** 播放历史：复用「书签与历史」弹窗里那张列表，点一行从上次的位置接着听。 */
@Composable
internal fun HomeHistoryPage(vm: MainViewModel, onBack: () -> Unit) {
    val history by vm.history.collectAsStateWithLifecycle()
    HomeSubPageScaffold(
        title = "播放历史",
        subtitle = if (history.records.isEmpty()) {
            "还没有播放记录"
        } else {
            "共 " + history.records.size + " 条 · 点一行从上次的位置接着听"
        },
        onBack = onBack,
    ) {
        HistoryList(
            vm = vm,
            records = history.records,
            todayMs = HistoryMath.todayMs(history.dailyListenedMs, System.currentTimeMillis()),
            totalMs = history.totalListenedMs,
            bottomPadding = LocalBottomBarInset.current + Spacing.xxl,
        )
    }
}

/**
 * 统计页的维度：决定顶部那个数、以及柱状图的颗粒度。
 *
 * 为什么没有「年」：按天数据只保留最近 90 天（`HistoryMath` 的 DAYS_KEPT），
 * 一年的柱子会有一大半是 0，看起来像「没听过」而不是「没数据」。
 * 累计单独放在「总」这一档里，它读的是 `totalListenedMs`，从装应用那天算起。
 */
internal enum class StatsRange(val label: String) {
    DAY("日"),
    WEEK("周"),
    MONTH("月"),
    ALL("总"),
}

/**
 * 收听统计：日 / 周 / 月 / 总四种口径 + 柱状图 + 收听时段分布 + 数据卡片 + 最常听。
 *
 * 数据全部来自 history.json 的 `dailyListenedMs` / `hourlyListenedMs` / `records` + 总计，
 * 不联网、不上传。时段分布是**全部时间累计**的（只按小时分桶），
 * 所以它不随上面的维度切换变化 —— 看的是「习惯几点听」，不是某天的明细。
 */
@Composable
internal fun HomeStatsPage(vm: MainViewModel, onBack: () -> Unit) {
    val history by vm.history.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var range by remember { mutableStateOf(StatsRange.DAY) }
    val daily = history.dailyListenedMs
    val today = LocalDate.now(ZoneId.systemDefault())
    val todayMs = daily[today.toString()] ?: 0L
    val weekMs = HistoryMath.sumRange(daily, HistoryMath.weekStart(today), today)
    val monthMs = HistoryMath.sumRange(daily, today.withDayOfMonth(1), today)
    val rangeMs = when (range) {
        StatsRange.DAY -> todayMs
        StatsRange.WEEK -> weekMs
        StatsRange.MONTH -> monthMs
        StatsRange.ALL -> history.totalListenedMs
    }
    val listenedDays = remember(daily) { HistoryMath.listenedDays(daily) }
    val dayCount = listenedDays.size
    // 「日均」按有这个口径的天数算：日=1 天，周/月=区间天数，总=有记录的天数
    val avgMs = when (range) {
        StatsRange.DAY -> todayMs
        StatsRange.WEEK -> weekMs / 7
        StatsRange.MONTH -> monthMs / today.dayOfMonth.coerceAtLeast(1)
        StatsRange.ALL -> if (dayCount > 0) history.totalListenedMs / dayCount else 0L
    }
    // 连续天数：从今天往前数，遇到「没听」就停。今天还没听就是 0，不拿昨天冒充。
    val streak = run {
        var count = 0
        var date = today
        while ((daily[date.toString()] ?: 0L) > 0L) {
            count++
            date = date.minusDays(1)
        }
        count
    }
    val bars = remember(daily, range, today) {
        when (range) {
            StatsRange.DAY -> (13 downTo 0).map { back ->
                val date = today.minusDays(back.toLong())
                (if (back == 0) "今" else date.dayOfMonth.toString()) to (daily[date.toString()] ?: 0L)
            }
            // 周 / 总：一根柱子 = 一周，标签用那周周一
            StatsRange.WEEK, StatsRange.ALL -> {
                // 周看近 8 周；总看近 12 周（84 天，仍在 90 天保留期之内）
                val weeks = if (range == StatsRange.WEEK) 7 else 11
                (weeks downTo 0).map { back ->
                    val start = HistoryMath.weekStart(today).minusWeeks(back.toLong())
                    val end = minOf(start.plusDays(6), today)
                    (start.monthValue.toString() + "/" + start.dayOfMonth) to
                        HistoryMath.sumRange(daily, start, end)
                }
            }
            StatsRange.MONTH -> (2 downTo 0).map { back ->
                val first = today.withDayOfMonth(1).minusMonths(back.toLong())
                val end = minOf(first.plusMonths(1).minusDays(1), today)
                (first.monthValue.toString() + "月") to HistoryMath.sumRange(daily, first, end)
            }
        }
    }
    val hourly = history.hourlyListenedMs
    val peakHour = (0..23).maxByOrNull { HistoryMath.hourMs(hourly, it) }
    val peakMs = peakHour?.let { HistoryMath.hourMs(hourly, it) } ?: 0L
    val listenedProjects = history.records.map { it.projectPath }.filter { it.isNotBlank() }.distinct().size
    val finishedTracks = history.records.count { it.finished }
    val goal = settings.dailyGoalMinutes.coerceAtLeast(5)
    val topWorks = remember(history.records) {
        history.records
            .groupBy { it.projectPath }
            .map { (path, rs) ->
                (rs.firstOrNull()?.projectName?.takeIf { it.isNotBlank() } ?: path) to rs.sumOf { it.playedCount }
            }
            .sortedByDescending { it.second }
            .take(3)
    }

    HomeSubPageScaffold(
        title = "收听统计",
        subtitle = "数据只存在本机，不联网",
        onBack = onBack,
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.md,
                end = Spacing.md,
                bottom = LocalBottomBarInset.current + Spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.itemGap),
        ) {
            item(key = "ranges") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    StatsRange.entries.forEach { r ->
                        AsmrFilterChip(
                            selected = range == r,
                            onClick = { range = r },
                            label = { Text(r.label) },
                        )
                    }
                }
            }

            item(key = "hero") {
                AsmrCard {
                    Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                        Text(
                            when (range) {
                                StatsRange.DAY -> "今天听了"
                                StatsRange.WEEK -> "本周听了"
                                StatsRange.MONTH -> "本月听了"
                                StatsRange.ALL -> "累计听了"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Spacing.xxs))
                        Text(
                            HistoryMath.formatDuration(rangeMs),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            (if (range == StatsRange.DAY) {
                                ""
                            } else {
                                "日均 " + HistoryMath.formatDuration(avgMs) + " · "
                            }) + "有记录的 " + dayCount + " 天",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item(key = "chart") {
                AsmrCard {
                    Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                        Text(
                            when (range) {
                                StatsRange.DAY -> "近 14 天"
                                StatsRange.WEEK -> "近 8 周"
                                StatsRange.MONTH -> "近 3 个月"
                                StatsRange.ALL -> "近 12 周"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "每根柱子的收听时长",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Spacing.md))
                        StatsBarChart(bars = bars)
                    }
                }
            }

            item(key = "hours") {
                AsmrCard {
                    Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                        Text("收听时段（全部时间）", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (peakMs > 0L && peakHour != null) {
                                "最常听的是 " + peakHour + " 点前后，累计 " + HistoryMath.formatDuration(peakMs)
                            } else {
                                "还没有收听记录"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Spacing.md))
                        StatsBarChart(
                            bars = (0..23).map { h -> (h.toString() + "点") to HistoryMath.hourMs(hourly, h) },
                            labelEvery = 6,
                            highlightIndex = peakHour.takeIf { peakMs > 0L },
                            // 提示语只留第一张图一处；这张仍有选中看数值的能力
                            hint = false,
                        )
                    }
                }
            }

            item(key = "summary") {
                AsmrCard {
                    Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                        Row(Modifier.fillMaxWidth()) {
                            StatCell("收听天数", dayCount.toString() + " 天", Modifier.weight(1f))
                            StatCell(
                                "连续收听",
                                if (streak > 0) streak.toString() + " 天" else "今天没听",
                                Modifier.weight(1f),
                            )
                            StatCell("今日目标", (todayMs / 60_000L).toString() + "/" + goal + " 分", Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(Spacing.lg))
                        Row(Modifier.fillMaxWidth()) {
                            StatCell("听过作品", listenedProjects.toString() + " 部", Modifier.weight(1f))
                            StatCell("听完章节", finishedTracks.toString() + " 集", Modifier.weight(1f))
                            StatCell("累计时长", HistoryMath.formatDuration(history.totalListenedMs), Modifier.weight(1f))
                        }
                        if (topWorks.isNotEmpty()) {
                            Spacer(Modifier.height(Spacing.lg))
                            Text(
                                "最常听",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            topWorks.forEach { (name, count) ->
                                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xxs)) {
                                    Text(
                                        name,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "听过 " + count + " 次",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 统计页里的一格数字：小标题 + 粗体数值。 */
@Composable
internal fun StatCell(title: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 柱状图：等宽柱子 + 高度按最大值归一。
 *
 * `labelEvery` 用来控制横轴文字密度 —— 24 小时那张每根都写字就糊成一片了。
 * `highlightIndex` 把「最常听的那一小时」涂成强调色，一眼看出峰值在哪。
 */
@Composable
internal fun StatsBarChart(
    bars: List<Pair<String, Long>>,
    labelEvery: Int = 1,
    highlightIndex: Int? = null,
    /** 未选中时是否显示「点柱状图查看具体时长」；同屏多张图只在第一张提示一次。 */
    hint: Boolean = true,
) {
    val maxMs = (bars.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
    // 点柱子看具体时长：横轴标签只够写「6/12」这种短日期，具体听了多久得点一下才知道。
    // 再点一次同一根取消选中（回到「点柱状图查看具体时长」的提示）。
    var selected by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableIntStateOf(-1)
    }
    val picked = bars.getOrNull(selected)
    Column(Modifier.fillMaxWidth()) {
        Text(
            if (picked != null) {
                picked.first + " · " + HistoryMath.formatDuration(picked.second)
            } else if (hint) {
                "点柱状图查看具体时长"
            } else {
                " "
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (picked != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
        )
        Spacer(Modifier.height(Spacing.xs))
        Row(
            Modifier.fillMaxWidth().height(HomeDim.chart),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        ) {
            bars.forEachIndexed { i, (label, ms) ->
                val frac = if (ms <= 0L) 0.02f else (ms.toFloat() / maxMs).coerceAtLeast(0.06f)
                val accent = i == highlightIndex
                val isPicked = i == selected
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        // 整列都可点：柱子本身只有几 dp 宽，点列比点柱容易
                        .clip(asmrShape(Radius.xs))
                        .clickable { selected = if (isPicked) -1 else i },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(
                                    when {
                                        isPicked -> 0.9f
                                        bars.size > 12 -> 0.72f
                                        else -> 0.62f
                                    },
                                )
                                .fillMaxHeight(frac)
                                .clip(asmrShape(Radius.xxs))
                                .background(
                                    when {
                                        isPicked || accent -> MaterialTheme.colorScheme.primary
                                        ms > 0L -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ),
                        )
                    }
                    if (i % labelEvery == 0) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPicked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** 首页「已购作品」入口打开的全屏列表：封面 / 标题 / 编号 / 下载 / 同步。 */
@Composable
internal fun PurchasesPage(vm: MainViewModel, onBack: () -> Unit, onOpenDlsiteLogin: () -> Unit = {}) {
    val purchases by vm.purchases.collectAsStateWithLifecycle()
    val loginState by vm.dlsiteLoginState.collectAsStateWithLifecycle()
    val missing = remember(purchases) { vm.missingPurchases().map { it.code.uppercase() }.toSet() }
    val loggedIn = loginState == com.kiite.player.core.DlsiteLoginState.LOGGED_IN

    Column(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = LocalTopBarMetrics.current.safeTop + Spacing.md, bottom = Spacing.sm)
                .padding(horizontal = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, "返回", tint = MaterialTheme.colorScheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("已购作品", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        purchases.isEmpty() && loginState != com.kiite.player.core.DlsiteLoginState.LOGGED_IN ->
                            "先登录 DLsite，再点右上角同步"
                        purchases.isEmpty() -> "没有已购作品"
                        else -> "共 " + purchases.size + " 部"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { vm.syncPurchases() }) {
                Icon(Icons.Default.Refresh, "同步已购", tint = MaterialTheme.colorScheme.primary)
            }
        }

        if (purchases.isEmpty()) {
            // 空态走全局 EmptyState：图标 + 为什么空 + 下一步主按钮，不再只是两行灰字
            EmptyState(
                title = if (loggedIn) "没有已购作品" else "还没有同步已购作品",
                description = if (loggedIn) {
                    "已登录 DLsite，但还没读到已购清单。点下面的按钮重新同步试试。"
                } else {
                    "登录 DLsite 并同步后，购买记录会自动和本机曲库比对，没下载的作品会列在这里。"
                },
                icon = Icons.Default.ShoppingBag,
                action = {
                    if (loggedIn) {
                        PrimaryAction(
                            text = "同步已购作品",
                            onClick = { vm.syncPurchases() },
                            icon = Icons.Default.Refresh,
                        )
                    } else {
                        PrimaryAction(
                            text = "去登录 DLsite",
                            onClick = onOpenDlsiteLogin,
                            icon = Icons.Default.Settings,
                        )
                    }
                },
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.md,
                    end = Spacing.md,
                    bottom = LocalBottomBarInset.current + Spacing.xxl,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.itemGap),
            ) {
                items(purchases, key = { it.code }) { p ->
                    val downloaded = p.code.uppercase() !in missing
                    AsmrCard {
                        Row(
                            Modifier.fillMaxWidth().padding(Spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HomeCover(vm.dlsiteCoverOfCode(p.code), HomeDim.recentCover)
                            Spacer(Modifier.width(Spacing.md))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    p.title?.takeIf { it.isNotBlank() } ?: p.code,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    p.code,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    if (downloaded) "已下载" else "未下载",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (downloaded) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!downloaded) {
                                IconButton(onClick = { vm.downloadDlsiteOwned(p.code) }) {
                                    Icon(Icons.Default.Download, "下载", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

