@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kiite.player.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.AppInfo
import com.kiite.player.data.dlsiteCookieCount
import com.kiite.player.data.AppSettings
import com.kiite.player.ui.components.AsmrSlider
import com.kiite.player.ui.components.AudioFxControls
import com.kiite.player.ui.components.AsmrSwitch
import com.kiite.player.ui.components.EmptyState
import com.kiite.player.ui.components.KiitePageScaffold
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SecondaryAction
import com.kiite.player.ui.components.SubPageScaffold
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.components.TintedIconTile
import com.kiite.player.ui.components.ThemeGlyph
import com.kiite.player.ui.theme.AccentColor
import com.kiite.player.ui.theme.AsmrMiuixTheme
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.BackgroundPreset
import com.kiite.player.ui.theme.GlassTier
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.LocalBottomBarInset
import com.kiite.player.ui.theme.LocalTopBarMetrics
import com.kiite.player.ui.theme.LocalTabReselect
import com.kiite.player.ui.theme.Motion
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.SkinStyle
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Stroke
import com.kiite.player.ui.theme.ThemeMode
import com.kiite.player.ui.theme.TouchTarget
import com.kiite.player.util.Permissions
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixDivider
import top.yukonga.miuix.kmp.basic.Slider as MiuixSlider
import top.yukonga.miuix.kmp.basic.SmallTitle as MiuixSmallTitle
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDarkColors
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLightColors
import java.io.File

/**
 * 备份与恢复：导出 = 设置 + DLsite 登录 Cookie + 已购清单 + 作品清单；
 * 导入 = 原样恢复这三样，作品清单留给「批量恢复下载」按钮处理。
 */
@Composable
internal fun BackupRestorePage(vm: MainViewModel, settings: AppSettings) {
    val restored by vm.restoredWorks.collectAsStateWithLifecycle()
    var exportWithCredentials by remember { mutableStateOf(false) }
    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) vm.exportBackup(uri, exportWithCredentials)
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.prepareBackupImport(uri)
    }
    var confirmExport by remember { mutableStateOf(false) }

    SectionCard("导出") {
        FieldHint(
            "把当前设置、头像、已购清单、作品清单，以及播放历史 / 书签 / 续播进度 / 台本校准 / 标签 / 作品元数据等本地数据写进一个本地文件。登录状态默认不导出，可在弹窗里单独勾选。",
        )
        Text(
            "导出前会先在本地临时文件生成并回读校验；默认文件不含登录凭证。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.sm))
        PrimaryAction(
            text = "导出备份文件",
            onClick = { confirmExport = true },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Default.Save,
        )
    }
    if (confirmExport) {
        BackupExportConfirmDialog(
            onDismiss = { confirmExport = false },
            onConfirm = { includeCredentials ->
                confirmExport = false
                exportWithCredentials = includeCredentials
                createLauncher.launch("kiite-backup.json")
            },
        )
    }

    SectionCard("导入") {
        FieldHint("选一个之前导出的备份文件，先查看内容、兼容性与覆盖范围，再选择合并或覆盖恢复；登录状态默认不写回。")
        Spacer(Modifier.height(Spacing.sm))
        SecondaryAction(
            text = "选择备份文件导入",
            onClick = {
                openLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Default.Folder,
        )
        if (restored.isNotEmpty()) {
            Text(
                "已恢复 " + restored.size + " 部作品清单（DLsite " +
                    restored.count { it.source == "dlsite" } + " 部 / asmr.one " +
                    restored.count { it.source != "dlsite" } + " 部）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (restored.isNotEmpty()) {
        SectionCard("批量恢复下载") {
            FieldHint("把作品清单里、当前曲库还没有的作品，从 DLsite 已购 / asmr.one 依次补下；已在库里的会跳过。")
            Spacer(Modifier.height(Spacing.sm))
            PrimaryAction(
                text = "开始批量恢复下载",
                onClick = { vm.startRecoveryDownload() },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Default.Download,
            )
        }
    }
}

@Composable
internal fun AppearancePage(
    vm: MainViewModel,
    settings: AppSettings,
    backgroundPicker: androidx.activity.result.ActivityResultLauncher<Array<String>>,
) {
    SectionCard("深色模式", com.kiite.player.core.SettingsAnchors.DARK) {
        // 三芯片控制全部三态；顶栏图标按钮走同一个三态循环，这里不再放重复的翻转按钮
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ThemeMode.values().forEach { mode ->
                AsmrFilterChip(
                    selected = ThemeMode.of(settings.themeMode) == mode,
                    onClick = { vm.setThemeMode(mode.id) },
                    label = { Text(mode.label) },
                )
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        FieldHint("跟随系统时随系统的深浅色切换；顶栏右上角按钮按「跟随系统 → 浅色 → 深色」循环。")
    }
    SectionCard("配色皮肤", com.kiite.player.core.SettingsAnchors.SKIN) {
        FieldHint("皮肤决定整体配色，背景预设决定底纹，两者可自由叠加生效。")
        Spacer(Modifier.height(Spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SkinStyle.values().forEach { style ->
                AsmrFilterChip(
                    selected = SkinStyle.of(settings.skinStyle) == style,
                    onClick = { vm.setSkinStyle(style.id) },
                    label = { Text(style.label) },
                )
            }
        }
    }
    SectionCard("主题色（强调色）", com.kiite.player.core.SettingsAnchors.ACCENT) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            AccentColor.values().forEach { accent ->
                AsmrFilterChip(
                    selected = AccentColor.of(settings.accentColor) == accent,
                    onClick = { vm.setAccentColor(accent.id) },
                    label = { Text(accent.label) },
                )
            }
        }
    }
    SectionCard("背景", com.kiite.player.core.SettingsAnchors.BG) {
        FieldLabel("背景预设")
        Spacer(Modifier.height(Spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            BackgroundPreset.values().forEach { preset ->
                AsmrFilterChip(
                    selected = BackgroundPreset.of(settings.backgroundPreset) == preset,
                    onClick = { vm.setBackgroundPreset(preset.id) },
                    label = { Text(preset.label) },
                )
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        FieldLabel("自定义背景图（优先于预设）")
        Spacer(Modifier.height(Spacing.xs))
        Text(
            settings.backgroundImage ?: "未设置",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            Modifier.heightIn(min = TouchTarget.min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { backgroundPicker.launch(arrayOf("image/*", "application/octet-stream")) },
                contentPadding = PaddingValues(horizontal = Spacing.sm),
            ) { Text("选择背景图", style = MaterialTheme.typography.labelLarge) }
            if (settings.backgroundImage != null) {
                TextButton(
                    onClick = { vm.setBackgroundImage(null) },
                    contentPadding = PaddingValues(horizontal = Spacing.sm),
                ) { Text("清除", style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
    SectionCard("不透明度与模糊", com.kiite.player.core.SettingsAnchors.GLASS) {
        LabeledSlider(
            "UI 卡不透明度", "%.2f".format(settings.cardAlpha),
            settings.cardAlpha, 0.35f..1f,
        ) { vm.setCardAlpha(it) }
        LabeledSlider(
            "背景遮罩", "%.2f".format(settings.backgroundDim),
            settings.backgroundDim, 0f..0.95f,
        ) { vm.setBackgroundDim(it) }
        LabeledSlider(
            "背景模糊", "%.0f dp".format(settings.backgroundBlur),
            settings.backgroundBlur, 0f..25f,
        ) { vm.setBackgroundBlur(it) }
        SwitchRow("实时毛玻璃（iOS 玻璃皮肤）", settings.liveBlur) { vm.setLiveBlur(it) }
        FieldHint(
            "关闭后顶栏与悬浮底栏改为半透明纯色，滚动更流畅；背景模糊不受影响。" +
                "实时毛玻璃较耗 GPU，掉帧时可关闭。",
        )
        Spacer(Modifier.height(Spacing.lg))
        FieldLabel("液态玻璃")
        Spacer(Modifier.height(Spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            GlassTier.values().forEach { tier ->
                AsmrFilterChip(
                    selected = GlassTier.of(settings.glassTier) == tier,
                    onClick = { vm.setGlassTier(tier.id) },
                    label = { Text(tier.label) },
                )
            }
        }
        Spacer(Modifier.height(Spacing.itemGap))
        FieldHint(
            "轻量：模糊 + 镜面高光 + 边缘光，日常用这一档。重效果再加边缘色散与噪点，" +
                "观感更接近玻璃，但每帧多一层绘制，低端机可能掉帧。只在「iOS 玻璃」皮肤且" +
                "实时毛玻璃开启时生效。",
        )
        Spacer(Modifier.height(Spacing.lg))
        SwitchRow("减少透明（提高可读性）", settings.reduceTransparency) { vm.setReduceTransparency(it) }
        FieldHint(
            "打开后关掉玻璃层与实时模糊，卡片退回不透明底色 —— 强光下、或戴着偏光镜看不清字时用。" +
                "和系统的「移除动画」一样，这是无障碍档，不影响功能。",
        )
        Spacer(Modifier.height(Spacing.lg))
        SwitchRow("主题色跟随封面", settings.themeFromCover) { vm.setThemeFromCover(it) }
        FieldHint(
            "打开后，有作品在听（含暂停）时强调色取自这张封面，切歌整页跟着换；" +
                "没在听时回到上面选的默认主题色。",
        )
        Spacer(Modifier.height(Spacing.lg))
        SwitchRow("简化动效", settings.simplifiedMotion) { vm.setSimplifiedMotion(it) }
        FieldHint(
            "打开后切页、展开、共享元素等动画时长减半。" +
                "如果在系统设置里把「动画时长缩放」关掉，动画本来就是直接切换。",
        )
        FieldHint("背景遮罩越小背景图越清楚（也越容易看不清字）；曲库列表用半透明卡片压一层，保证逐条可辨别。")
    }
}

@Composable
internal fun LibraryPage(vm: MainViewModel, settings: AppSettings, onPickFolder: () -> Unit) {
    var r18Help by remember { mutableStateOf(false) }
    val restricted by vm.restrictedMode.collectAsStateWithLifecycle()
    val restrictedCtx = androidx.compose.ui.platform.LocalContext.current
    SectionCard("根目录", com.kiite.player.core.SettingsAnchors.LIBRARY_ROOT) {
        Text(
            settings.rootPath ?: "未设置",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        FlowRow(
            Modifier.fillMaxWidth().padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            PrimaryAction(
                text = "选择目录",
                onClick = onPickFolder,
                enabled = !restricted,
                icon = Icons.Default.Folder,
            )
            SecondaryAction(text = "重新扫描", onClick = { vm.rescan() }, enabled = !restricted)
            TextAction(
                text = "清除",
                onClick = { vm.setRoot(null) },
                enabled = !restricted,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (restricted) {
            FieldHint("受限模式：未授予「所有文件访问」，本地曲库扫描与目录选择暂不可用。")
            TextAction(
                text = "去授权",
                onClick = { com.kiite.player.util.Permissions.requestAllFilesAccess(restrictedCtx) },
            )
        }
        SwitchRow("启动时自动扫描", settings.scanOnStart, vm::setScanOnStart)
    }
    SectionCard("支持的台本格式") {
        // 格式徽章：一行扫过去就知道吃什么，不再是一段带括号的说明文
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            listOf("TXT", "MD", "LRC", "SRT", "VTT", "ASS", "DOCX", "PDF").forEach { fmt ->
                Box(
                    Modifier
                        .clip(asmrShape(Radius.pill))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
                ) {
                    Text(
                        fmt,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        FieldHint(
            "带时间轴的格式（LRC / SRT / VTT / ASS）支持逐句高亮跟随；" +
                "TXT / MD / DOCX / PDF 会抽取纯文本，可手动校准。",
        )
    }
    SectionCard("内容显示", com.kiite.player.core.SettingsAnchors.LIBRARY_CONTENT) {
        val displayMode = com.kiite.player.core.DisplayMode.of(settings.displayMode)
        FieldLabel("内容显示模式")
        FlowRow(
            Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            com.kiite.player.core.DisplayMode.entries.forEach { mode ->
                AsmrFilterChip(
                    selected = displayMode == mode,
                    onClick = { vm.setDisplayMode(mode.id) },
                    label = { Text(mode.label) },
                )
            }
        }
        FieldHint(displayMode.description)
        Spacer(Modifier.height(Spacing.xs))
        SwitchRow("隐藏 R18（成人向）作品", settings.hideR18, vm::setHideR18)
        Row(
            Modifier.fillMaxWidth().padding(top = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "隐藏规则",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { r18Help = !r18Help },
                contentPadding = PaddingValues(horizontal = Spacing.sm),
            ) { Text(if (r18Help) "收起说明" else "？", style = MaterialTheme.typography.labelMedium) }
        }
        if (r18Help) {
            FieldHint(
                "按 DLsite 识别结果与手动分级判断；隐藏后从曲库、首页建议、随机播放、热门社团与声优各处过滤，" +
                    "主动筛选「成人」时仍会显示。未分类的作品不受影响。",
            )
        }
    }
    SectionCard("压缩包") {
        FieldHint(
            "扫描时会识别 zip / rar / 7z / tar / gz 等；项目页可直接解压 zip，" +
                "rar / 7z 请用其他工具解压后再扫描。",
        )
    }
    val hidden by vm.hiddenProjects.collectAsStateWithLifecycle()
    SectionCard("已移除的作品") {
        if (hidden.isEmpty()) {
            FieldHint("没有从曲库移除的作品。作品详情页的「删除」默认只移出列表，本地文件保留，可以从这里恢复。")
        } else {
            FieldHint("下面这些作品只从曲库里移除了，文件还在硬盘上；重扫也不会自己回来。")
            hidden.take(20).forEach { path ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = Spacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        File(path).name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextAction(text = "恢复", onClick = { vm.restoreProject(path) })
                }
            }
            if (hidden.size > 20) {
                Text(
                    "（只显示前 20 部）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun ScriptPage(vm: MainViewModel, settings: AppSettings) {
    val scan by vm.scan.collectAsStateWithLifecycle()
    SectionCard("匹配规则") {
        FieldHint(
            "① 同名文件：01 深海.mp3 ↔ 01 深海.txt\n" +
                "② 同开头编号：01 ×××.mp3 ↔ 01 台本.txt\n" +
                "③ 父子目录：音频/ 与 台本/ 相隔一层\n" +
                "④ 同一总项目：音频/ 与 脚本/ 并列时按名字或编号对应\n" +
                "⑤ 整项目共用：项目里只有一份台本时，归给没有强匹配的音频\n" +
                "⑥ 名称相似：以上都不中时按相似度兜底（编号不同不会误配）",
        )
    }
    SectionCard("阅读体验", com.kiite.player.core.SettingsAnchors.SCRIPT_READING) {
        SwitchRow("台本自动跟随播放", settings.autoScroll, vm::setAutoScroll)
        SwitchRow("阅读时图文并行（台本与图片同屏）", settings.scriptImageParallel, vm::setScriptImageParallel)
        FieldHint("阅读模式里开启后，台本在上、图片在下，中间分隔条可上下拖动调整比例；点图片可全屏缩放。")
        LabeledSlider(
            "滚动速度", "%.1f×".format(settings.scrollSpeed),
            settings.scrollSpeed, 0.3f..3f,
        ) { vm.setScrollSpeed(it) }
        LabeledSlider(
            "台本字号", "%.1f×".format(settings.scriptFontScale),
            settings.scriptFontScale, 0.8f..2f,
        ) { vm.setFontScale(it) }
        LabeledSlider(
            "台本行高", "%.2f×".format(settings.scriptLineHeight),
            settings.scriptLineHeight, 0.8f..2f,
        ) { vm.setScriptLineHeight(it) }
        FieldHint("行高乘在字号上；长台本建议 1.2–1.4，密集跟读可以调回 1.0。")
        Spacer(Modifier.height(Spacing.sm))
        FieldLabel("台本字体")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            listOf(
                "default" to "系统默认",
                "serif" to "衬线（宋体感）",
                "mono" to "等宽",
            ).forEach { (id, label) ->
                AsmrFilterChip(
                    selected = settings.scriptFontFamily == id,
                    onClick = { vm.setScriptFontFamily(id) },
                    label = { Text(label) },
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        FieldLabel("阅读主题")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            listOf(
                "follow" to "跟随应用",
                "paper" to "纸张",
                "night" to "夜读",
            ).forEach { (id, label) ->
                AsmrFilterChip(
                    selected = settings.scriptTheme == id,
                    onClick = { vm.setScriptTheme(id) },
                    label = { Text(label) },
                )
            }
        }
        FieldHint(
            "「纸张」是米色底深字，「夜读」是深底浅字——关灯听的时候不刺眼；" +
                "「跟随应用」保持原来的卡片配色。只影响台本区域，不改全局主题。",
        )
    }
    SectionCard("台本悬浮窗（桌面歌词）", com.kiite.player.core.SettingsAnchors.SCRIPT_OVERLAY) {
        val context = androidx.compose.ui.platform.LocalContext.current
        SwitchRow("播放时在桌面显示台本悬浮窗", settings.lyricOverlay) { on ->
            if (on && !android.provider.Settings.canDrawOverlays(context)) {
                runCatching {
                    context.startActivity(
                        android.content.Intent(
                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:" + context.packageName),
                        ),
                    )
                }
                vm.say("请允许「显示在其他应用上层」，回来后重新打开开关")
            } else {
                vm.setLyricOverlay(on)
            }
        }
        FieldHint(
            "播放带时间轴的台本（LRC / SRT 等）时，当前句子会显示在桌面悬浮窗里；" +
                "无时间轴的台本只显示曲目名。\n" +
                "· 拖右下角 ◢ 直接改大小，字号会跟着一起缩放、正文自动折行；拖正文移动位置；" +
                "轻点正文展开控制条（A− / A+ 在尺寸比例上继续微调字号、收成球、关闭）。\n" +
                "· 「缩为球」后桌面上只留一个圆点，点一下立刻展开回歌词。播放页的「桌面歌词」按钮同样可以开关。",
        )
        Spacer(Modifier.height(Spacing.sm))
        LabeledSlider(
            "悬浮窗字号", "%.1f×".format(settings.lyricScale),
            settings.lyricScale, 0.7f..1.8f,
        ) { vm.setLyricScale(it) }
        Spacer(Modifier.height(Spacing.xs))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "窗口 %.0f×%.0f dp".format(settings.lyricWidth, settings.lyricHeight) +
                    if (settings.lyricCollapsed) " · 已收成球" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                vm.setLyricSize(240f, 96f)
                vm.setLyricCollapsed(false)
                vm.say("悬浮窗已恢复默认大小并展开")
            }) { Text("恢复默认大小") }
        }
    }
    SectionCard("写入音频标签", com.kiite.player.core.SettingsAnchors.SCRIPT_EMBED) {
        FieldHint(
            "默认只在应用内建立对应关系，不改动原始音频。支持的写入格式：" +
                "MP3（ID3 USLT）、FLAC（LYRICS）、M4A（©lyr）",
        )
        val backupCount by vm.tagBackupCount.collectAsStateWithLifecycle()
        if (backupCount > 0) {
            FieldHint("已自动备份 " + backupCount + " 个原始音频文件（首次写入前保存在应用内部）")
            // 恢复是覆盖性操作，先确认
            var confirmRestore by remember { mutableStateOf(false) }
            TextButton(onClick = { confirmRestore = true }) { Text("恢复全部备份") }
            if (confirmRestore) {
                AppDialog(onDismissRequest = { confirmRestore = false }, title = "恢复原始音频？") {
                    Text(
                        "会把 " + backupCount + " 个音频文件还原为写入台本标签之前的原始版本" +
                            "（当前写入的标签会被覆盖）。文件被移动或删除的会跳过。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { confirmRestore = false }) { Text("取消") }
                TextButton(onClick = { vm.restoreTagBackups(); confirmRestore = false }) { Text("恢复") }
                    }
                }
            }
        }
        // 开启「自动写入」前先确认：它会批量修改用户的原始音频文件
        var confirmEmbed by remember { mutableStateOf(false) }
        SwitchRow(
            "扫描后自动写入台本标签",
            settings.embedOnImport,
        ) {
            if (it) confirmEmbed = true else vm.setEmbedOnImport(false)
        }
        if (confirmEmbed) {
            AppDialog(onDismissRequest = { confirmEmbed = false }, title = "开启自动写入？") {
                Text(
                    "开启后，每次扫描完成都会把台本直接写入原始音频文件（MP3 / FLAC / M4A）。" +
                        "首次写入前会自动把原始文件备份到应用内部，之后可随时在设置里一键恢复。确定开启吗？",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Spacing.sm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { confirmEmbed = false }) { Text("取消") }
            TextButton(onClick = { vm.setEmbedOnImport(true); confirmEmbed = false }) { Text("开启") }
                }
            }
        }
        TextButton(onClick = { vm.embedAll() }) { Text("为全库写入台本标签") }
        val s = scan
        if (s != null) {
            Text(
                "已匹配 " + s.withScriptCount + " / " + s.trackCount + " 首",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun PlaybackPage(vm: MainViewModel, settings: AppSettings) {
    val audioFx by vm.audioFx.collectAsStateWithLifecycle()
    SectionCard("界面风格", com.kiite.player.core.SettingsAnchors.PLAYBACK_UI) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            AsmrFilterChip(
                selected = settings.playerLayout == "new",
                onClick = { vm.setPlayerLayout("new") },
                label = { Text("大封面") },
            )
            AsmrFilterChip(
                selected = settings.playerLayout == "big",
                onClick = { vm.setPlayerLayout("big") },
                label = { Text("全页大图") },
            )
            AsmrFilterChip(
                selected = settings.playerLayout == "classic",
                onClick = { vm.setPlayerLayout("classic") },
                label = { Text("紧凑") },
            )
        }
        FieldHint(
            "播放页点封面在「紧凑 → 大封面 → 全页大图」之间循环切换；全页大图可侧滑返回退回大封面。" +
                "播放倍数在播放页的「1.0×」胶囊里调。",
        )
    }
    SectionCard("迷你播放器", com.kiite.player.core.SettingsAnchors.PLAYBACK_MINI) {
        SwitchRow("自动收成迷你球", settings.miniBallEnabled, vm::setMiniBallEnabled)
        Spacer(Modifier.height(Spacing.xs))
        FieldHint(
            "开启后进入二级 / 三级页面自动收成迷你球，可拖到左右两侧停靠，向下拖到底部松手展开；" +
                "关闭后迷你条常驻，不再自动收成球。",
        )
    }
    SectionCard("播放列表", com.kiite.player.core.SettingsAnchors.PLAYBACK_LIST) {
        FieldHint("「播放列表」列出当前总项目里的全部音频（跨章节、跨格式统合）。")
        SwitchRow("播放页默认显示播放列表", settings.showPlaylist, vm::setShowPlaylist)
        SwitchRow("播放列表自动跟随当前曲目", settings.playlistAutoScroll, vm::setPlaylistAutoScroll)
    }
    SectionCard("多应用音频", com.kiite.player.core.SettingsAnchors.PLAYBACK_MULTI) {
        SwitchRow("允许多应用同时播放", settings.multiAppPlayback, vm::setMultiAppPlayback)
        FieldHint(
            "开启后不抢占音频焦点，可以和其他应用的声音同时播放、互不打断；" +
                "关闭时与其他应用互斥（系统默认行为）。",
        )
    }
    SectionCard("音效（EQ 与增强）", com.kiite.player.core.SettingsAnchors.PLAYBACK_EQ) {
        AudioFxControls(
            fx = audioFx,
            onApply = vm::applyAudioFx,
            say = vm::say,
        )
    }
}

@Composable
internal fun dlsiteStateLabel(state: com.kiite.player.core.DlsiteLoginState): String = when (state) {
    com.kiite.player.core.DlsiteLoginState.LOGGED_IN -> "已登录"
    com.kiite.player.core.DlsiteLoginState.LOGGED_OUT -> "未登录"
    com.kiite.player.core.DlsiteLoginState.UNKNOWN -> "无法确认（网络不可用）"
}

/** kikoeru（asmr.one）在设置主页副标题里的状态文案。 */
internal fun kikoeruAccountLabel(state: com.kiite.player.domain.CloudFavoritesUiState): String {
    val expired = !state.asmrLoggedIn &&
        (state.asmrError?.contains("过期") == true || state.asmrError?.contains("失效") == true)
    return when {
        state.asmrLoggedIn -> "已登录"
        expired -> "登录已失效"
        else -> "未登录"
    }
}

private fun maskEmail(email: String?): String? {
    val value = email?.trim().orEmpty()
    if (value.isEmpty()) return null
    val at = value.indexOf('@')
    if (at <= 0) return value.take(1) + "***"
    return value.substring(0, 1) + "***" + value.substring(at)
}

private fun formatSyncTime(ms: Long): String =
    if (ms <= 0L) {
        "尚未同步"
    } else {
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
            .format(java.util.Date(ms))
    }

/** WP-2：个人资料页的 kikoeru（asmr.one）账号登录 / 状态 / 同步 / 退出，复用同一 StateFlow 与登录弹窗。 */
@Composable
internal fun KikoeruAccountSection(vm: MainViewModel) {
    val state by vm.cloudFavoritesState.collectAsStateWithLifecycle()
    var showLogin by remember { mutableStateOf(false) }
    var completionRequested by remember { mutableStateOf(false) }
    // 旧缓存 / 上次中断的同步：进入账号页时补全一次
    LaunchedEffect(state.asmrLoggedIn, state.asmrSelectedComplete, state.asmrLoading) {
        if (state.asmrLoggedIn && !state.asmrSelectedComplete && !state.asmrLoading && !completionRequested) {
            completionRequested = true
            vm.refreshAsmrFavorites()
        }
    }
    val expired = !state.asmrLoggedIn &&
        (state.asmrError?.contains("过期") == true || state.asmrError?.contains("失效") == true)

    SectionCard("平台账号 · kikoeru（asmr.one） · " + kikoeruAccountLabel(state), com.kiite.player.core.SettingsAnchors.PROFILE_KIKOERU) {
        when {
            state.asmrLoggedIn -> {
                FieldLabel("账号")
                Text(
                    state.asmrAccountName ?: "已登录",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                maskEmail(state.asmrAccountEmail)?.let { email ->
                    Text(
                        "邮箱：" + email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "同步状态：" + if (state.asmrLoading || state.asmrBusy) {
                        "同步中…"
                    } else {
                        "已同步 " + state.asmrPlaylists.size + " 个歌单 · " +
                            state.asmrFavoriteWorks.size + " 部喜欢"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "上次同步：" + formatSyncTime(state.asmrLastSyncMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!state.asmrError.isNullOrBlank()) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        state.asmrError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(Spacing.sm))
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    PrimaryAction(
                        text = if (state.asmrLoading || state.asmrBusy) "同步中…" else "同步收藏",
                        onClick = { vm.refreshAsmrFavorites() },
                        enabled = !state.asmrLoading && !state.asmrBusy,
                        icon = Icons.Default.Refresh,
                    )
                    TextAction(
                        text = "退出登录",
                        onClick = { vm.logoutAsmrAccount() },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            expired -> {
                Text(
                    if (state.asmrAccountName != null) {
                        "上次账号「" + state.asmrAccountName + "」登录已失效，请重新登录"
                    } else {
                        "登录已失效，请重新登录"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                maskEmail(state.asmrAccountEmail)?.let { email ->
                    Text(
                        "邮箱：" + email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!state.asmrError.isNullOrBlank()) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        state.asmrError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(Spacing.sm))
                PrimaryAction(
                    text = "重新登录",
                    onClick = { showLogin = true },
                    icon = Icons.Default.Person,
                )
            }
            else -> {
                Text(
                    "未登录",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.asmrAccountName != null) {
                    Text(
                        "上次账号：" + state.asmrAccountName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!state.asmrError.isNullOrBlank()) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        state.asmrError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(Spacing.sm))
                PrimaryAction(
                    text = "登录 kikoeru（asmr.one）",
                    onClick = { showLogin = true },
                    icon = Icons.Default.Person,
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        FieldHint("密码仅用于本次登录请求，不保存到本机；登录凭据加密存储。登录后可同步喜欢与歌单，状态与收藏中心、曲库探索实时一致。")
    }

    // 登录成功后再收起弹窗；失败时错误直接留在弹窗里，输入不必重开
    LaunchedEffect(state.asmrLoggedIn) {
        if (state.asmrLoggedIn) showLogin = false
    }
    if (showLogin) {
        AsmrLoginDialog(
            busy = state.asmrBusy,
            error = state.asmrError,
            onDismiss = { if (!state.asmrBusy) showLogin = false },
            onLogin = { name, password -> vm.loginAsmrAccount(name, password) },
        )
    }
}

@Composable
internal fun DlsitePage(vm: MainViewModel, onLogin: () -> Unit) {
    val state by vm.dlsiteLoginState.collectAsStateWithLifecycle()
    val purchases by vm.purchases.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tasks by vm.downloadTasks.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current

    SectionCard("账号 · " + dlsiteStateLabel(state), com.kiite.player.core.SettingsAnchors.PROFILE_DLSITE) {
        FieldHint(
            when (state) {
                com.kiite.player.core.DlsiteLoginState.LOGGED_IN ->
                    "已登录：可读取成人向作品页、识别「已购买」，并同步已购列表。"
                com.kiite.player.core.DlsiteLoginState.LOGGED_OUT ->
                    "未登录：只能读公开页面，成人向作品需要登录。"
                com.kiite.player.core.DlsiteLoginState.UNKNOWN ->
                    "无法确认登录态：需要联网验证，请检查网络后重试。"
            },
        )
        Text(
            "检测到 " + dlsiteCookieCount() + " 个 Cookie" +
                if (dlsiteCookieCount() == 0) "（没取到 Cookie，登录可能没成功）" else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.sm))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (state != com.kiite.player.core.DlsiteLoginState.LOGGED_IN) {
                PrimaryAction(text = "登录 DLsite", onClick = onLogin, icon = Icons.Default.Person)
            }
            SecondaryAction(text = "重新验证", onClick = { vm.refreshDlsiteLogin() })
            if (state == com.kiite.player.core.DlsiteLoginState.LOGGED_IN) {
                TextAction(
                    text = "退出登录",
                    onClick = { vm.dlsiteLogout() },
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    SectionCard("已购作品") {
        FieldHint(
            "登录后点「同步已购作品」，会读取你的购买记录并自动与本机曲库比对，" +
                "列出本机还没有的作品。点「下载」直接存到下载目录（默认 曲库根目录/DLsite），" +
                "不用在网页里操作。",
        )
        Spacer(Modifier.height(Spacing.sm))
        if (state == com.kiite.player.core.DlsiteLoginState.LOGGED_IN) {
            PrimaryAction(
                text = "同步已购作品",
                onClick = { vm.syncPurchases() },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Default.Refresh,
            )
        } else {
            SecondaryAction(
                text = "同步已购作品",
                onClick = { vm.syncPurchases() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        SwitchRow("只看音声 / ASMR 作品", settings.purchaseAsmrOnly, vm::setPurchaseAsmrOnly)
        // 下载进度就放在这一页（统一读任务看板）：用户在这里点下载，不需要跳到曲库去确认
        val runningTask = tasks.firstOrNull {
            it.kind == com.kiite.player.core.DownloadTaskKind.DLSITE &&
                it.status == com.kiite.player.core.DownloadTaskStatus.RUNNING
        }
        val queuedCount = tasks.count {
            it.kind == com.kiite.player.core.DownloadTaskKind.DLSITE &&
                it.status == com.kiite.player.core.DownloadTaskStatus.QUEUED
        }
        runningTask?.let { t ->
            Spacer(Modifier.height(Spacing.itemGap))
            DownloadProgressBar(
                progress = com.kiite.player.core.DownloadTaskUi.progress(t) ?: 0f,
                modifier = Modifier.fillMaxWidth(),
                height = com.kiite.player.ui.theme.Stroke.thin,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        com.kiite.player.core.DownloadTaskUi.headline(t) + " · " + t.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    com.kiite.player.core.DownloadTaskUi.detail(t)?.let { detail ->
                        Text(
                            detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = { vm.cancelDownloadTask(t.id) }) {
                    Text("取消", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (queuedCount > 0) {
            Text(
                "另有 " + queuedCount + " 个下载任务排队中",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (purchases.isNotEmpty()) {
            val missing = vm.missingPurchases()
            Text(
                "共 " + purchases.size + " 部，过滤后 " + missing.size + " 部本机还没有" +
                    if (vm.skippedNonAsmr() > 0) "（已跳过 " + vm.skippedNonAsmr() + " 部非音声作品）" else "",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(Spacing.xs))
            missing.take(20).forEach { item ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = Spacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.title ?: item.code,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            item.code,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val itemTask = com.kiite.player.core.DownloadTaskUi.findDlsiteTask(tasks, item.code)
                    val button = com.kiite.player.core.DownloadTaskUi.purchaseButton(itemTask)
                    TextButton(enabled = button.enabled, onClick = { vm.downloadDlsiteOwned(item.code) }) { Text(button.label) }
                    TextButton(onClick = { uriHandler.openUri(com.kiite.player.core.DlsiteParse.productUrl(item.code)) }) { Text("网页") }
                }
            }
            if (missing.size > 20) {
                Text(
                    "（只显示前 20 部）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    SectionCard("作品头图") {
        FieldHint(
            "识别 DLsite 作品后会顺手把封面下载到本地。若有些作品显示的是 DLsite 站内那张宣传图、" +
                "或者你想换成自己的图：点下面重新抓取，或在作品详情页点头图下方的「换头图」。",
        )
        Spacer(Modifier.height(Spacing.itemGap))
        TextButton(onClick = { vm.refreshDlsiteCovers() }) { Text("重新抓取全部头图") }
    }

}

internal fun copyText(context: android.content.Context, label: String, text: String) {
    runCatching {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
    }
}

internal fun copyEmail(context: android.content.Context) {
    runCatching {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("email", com.kiite.player.AppInfo.EMAIL))
    }
}

internal fun shareLogFile(context: android.content.Context, vm: MainViewModel) {
    val file = com.kiite.player.data.AppLog.exportToFile(context)
    if (file == null) {
        vm.say("导出日志文件失败")
        return
    }
    runCatching {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file,
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            putExtra(android.content.Intent.EXTRA_SUBJECT, "Kiite Player 调试日志")
            putExtra(android.content.Intent.EXTRA_TEXT, "Kiite Player 调试日志（v" + AppInfo.VERSION_NAME + "）")
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(android.content.Intent.createChooser(intent, "分享日志文件"))
    }.onFailure {
        vm.say("没有可用的分享应用：" + (it.message ?: "未知错误"))
    }
}

internal fun openGithubBugReport(context: android.content.Context, vm: MainViewModel) {
    val body = buildString {
        appendLine("### 问题描述")
        appendLine("（请描述发生了什么，以及你期望的结果）")
        appendLine()
        appendLine("### 复现步骤")
        appendLine("1. ")
        appendLine("2. ")
        appendLine()
        appendLine("### 环境")
        appendLine("- 应用版本: v" + AppInfo.VERSION_NAME + " (" + AppInfo.VERSION_CODE + ") " + AppInfo.BUILD_TYPE)
        appendLine("- 设备: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
        appendLine("- Android: " + android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ")")
        appendLine("- 语言/地区: " + java.util.Locale.getDefault())
        appendLine()
        appendLine("### 日志")
        appendLine("可在「设置 → 其他 → 调试日志 → 分享日志文件」导出日志后，把文件直接拖到本 Issue 中。")
    }
    val url = AppInfo.REPO_URL + "/issues/new?title=" +
        java.net.URLEncoder.encode("[Bug] ", "UTF-8") + "&body=" + java.net.URLEncoder.encode(body, "UTF-8")
    runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    }.onFailure {
        vm.say("无法打开浏览器：" + url)
    }
}

/** 调试日志：不用连电脑抓 logcat，直接把现场导出成文件发给作者。 */
@Composable
internal fun DebugPage(vm: MainViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lines by com.kiite.player.data.AppLog.lines.collectAsStateWithLifecycle()
    SectionCard("调试日志（" + lines.size + " 行）") {
        FieldHint("扫描、DLsite 识别、云端播放、手动分级/标签以及崩溃、主线程卡顿都会记到这里，重启后仍保留。出问题时点「分享日志文件」把文件发给作者即可定位。")
        Spacer(Modifier.height(Spacing.itemGap))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            PrimaryAction(
                text = "分享日志文件",
                icon = Icons.Default.Share,
                onClick = { shareLogFile(context, vm) },
            )
            SecondaryAction(
                text = "复制全部",
                onClick = {
                    copyText(context, "kiite-log", com.kiite.player.data.AppLog.snapshot())
                    vm.say("日志已复制到剪贴板")
                },
            )
            TextAction(
                text = "清空",
                color = MaterialTheme.colorScheme.error,
                onClick = {
                    com.kiite.player.data.AppLog.clear()
                    vm.say("日志已清空")
                },
            )
        }
    }
    Spacer(Modifier.height(Spacing.itemGap))
    SectionCard("最近记录（内存里最多 2000 行）") {
        if (lines.isEmpty()) {
            Text("暂无记录", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                lines.takeLast(200).joinToString("\n"),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
internal fun AboutPage(vm: MainViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val uriHandler = LocalUriHandler.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    var showChangelog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }
    if (showGuideDialog) {
        AppDialog(onDismissRequest = { showGuideDialog = false }, title = "功能介绍与教程") {
            Column {
                Text(
                    "首次使用引导介绍基本操作；新功能教程汇总近期版本值得了解的变化。两者都可以随时重看。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.md))
                FieldLabel("首次使用引导")
                Text(
                    "权限说明、曲库目录与基本操作",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.xs))
                PrimaryAction(
                    text = "重看首次使用引导",
                    onClick = {
                        showGuideDialog = false
                        vm.replayOnboarding()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Spacing.md))
                FieldLabel("新功能教程")
                Text(
                    "近期版本新增的能力与变化（" + com.kiite.player.core.FEATURE_TOUR_STEPS.size + " 页）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.xs))
                SecondaryAction(
                    text = "重看新功能教程",
                    onClick = {
                        showGuideDialog = false
                        vm.replayFeatureTour()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Spacing.sm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextAction(
                        text = "关闭",
                        onClick = { showGuideDialog = false },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (showChangelog) {
        ChangelogDialog(
            onDismiss = { showChangelog = false },
            onShowTour = {
                showChangelog = false
                vm.replayFeatureTour()
            },
        )
    }
    SectionCard("kiite player") {
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
            contentAlignment = Alignment.Center,
        ) {
            // 白底方图不再通铺整行：裁成 88dp 圆角块，深色页面上是一枚克制的图标而不是白板
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(
                    id = com.kiite.player.R.drawable.kiite_mascot,
                ),
                contentDescription = "看板娘",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .size(SettingsDim.brandIcon)
                    .clip(asmrShape(Radius.xl)),
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Text("作者：" + AppInfo.AUTHOR, style = MaterialTheme.typography.bodyMedium)
        Text(
            "联系作者：" + AppInfo.EMAIL,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "版本：v" + AppInfo.VERSION_NAME + "（" + AppInfo.BUILD_TYPE + "）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { showChangelog = true }) { Text("更新日志") }
        // 首次使用引导与新功能教程合并为一个入口，弹窗内分两段进入
        TextButton(onClick = { showGuideDialog = true }) { Text("功能介绍与教程") }
        TextButton(onClick = { vm.checkUpdate() }) { Text("检查更新") }
        SwitchRow("启动时不提示更新（仍可手动检查）", settings.noUpdatePrompt, vm::setNoUpdatePrompt)
        TextButton(onClick = { vm.say("邮件地址已复制") ; copyEmail(context) }) { Text("复制联系邮箱") }

        TextAction(text = "使用说明（GitHub）", onClick = { uriHandler.openUri(AppInfo.USER_GUIDE_URL) })
        TextButton(onClick = { uriHandler.openUri(AppInfo.REPO_URL) }) { Text("开源页（GitHub）") }
        TextButton(onClick = { openGithubBugReport(context, vm) }) { Text("反馈 Bug（GitHub Issues）") }
        TextButton(onClick = { uriHandler.openUri(AppInfo.BILIBILI_URL) }) {
            Text("B 站主页（UID " + AppInfo.BILIBILI_UID + "）")
        }
    }
    ThanksCard()
}

/** 感谢名单：与 README「感谢名单」一节保持一致，新增鸣谢对象只需往这个列表加一行。 */
private val THANKS_DONORS: List<String> = listOf("外卖被绑架")

@Composable
private fun ThanksCard() {
    SectionCard("感谢名单") {
        THANKS_DONORS.forEach { name ->
            Text(
                "特别鸣谢“" + name + "”的捐赠",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        FieldHint("感谢每一位愿意支持 Kiite Player 的朋友。捐赠完全自愿，不解锁任何功能。")
    }
}

// ---------------- 捐赠 --------------

/** 捐赠渠道：一级页只列入口，收款码放在点进来的二级页，按需查看、不会一打开就铺满屏幕。 */
internal enum class DonateChannel(
    val title: String,
    val payee: String,
    @androidx.annotation.DrawableRes val imageRes: Int,
    val imageDesc: String,
) {
    ALIPAY("支付宝", "lipal", com.kiite.player.R.drawable.donate_alipay, "支付宝捐赠二维码，收款人 lipal"),
    WECHAT("微信支付", "Gothic Ice(**契)", com.kiite.player.R.drawable.donate_wechat, "微信支付捐赠二维码，收款人 Gothic Ice"),
}

/**
 * 捐赠支持页（一级）：一段实话 + 自愿声明 + 支付宝 / 微信两个入口。
 *
 * 收款码在二级页（[DonateQrDetail]）：不在进入页面时就把两张带个人收款信息的大图糊脸上，
 * 也避免两个长图把页面撑得很长；点对应渠道才展示二维码与扫码说明。
 * 只展示不拉起支付、不做任何跳转：扫描动作在用户的支付 App 里完成，应用不接触支付信息。
 */
@Composable
internal fun DonatePage() {
    var channel by remember { mutableStateOf<DonateChannel?>(null) }
    val current = channel
    if (current != null) {
        androidx.activity.compose.BackHandler(enabled = true) { channel = null }
        DonateQrDetail(current) { channel = null }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SectionCard("关于捐赠") {
            Text(
                "作者没生活费了，随便来点呗qwq",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(Spacing.xs))
            FieldHint(
                "Kiite Player 是个人业余维护的免费应用：没有广告，也没有付费功能。如果你用得开心、愿意请作者吃顿饭，可以点下面的渠道随意支持一下。",
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "捐赠完全自愿，不解锁任何功能，也不影响正常使用与后续更新。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionCard("捐赠方式") {
            DonateChannel.values().forEachIndexed { index, ch ->
                if (index > 0) {
                    Spacer(Modifier.height(Spacing.xs))
                    MiuixDivider()
                    Spacer(Modifier.height(Spacing.xs))
                }
                DonateChannelRow(ch) { channel = ch }
            }
        }
        ThanksCard()
    }
}

/** 一级页里的渠道行：图标底块 + 渠道名 + 收款人 + chevron，整行可点。 */
@Composable
internal fun DonateChannelRow(channel: DonateChannel, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(asmrShape(Radius.md))
            .clickable(onClick = onClick)
            .heightIn(min = TouchTarget.row)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIconTile(
            icon = Icons.Default.QrCode2,
            size = SettingsDim.box42,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(Spacing.gap14))
        Column(Modifier.weight(1f)) {
            Text(channel.title, style = MaterialTheme.typography.titleSmall)
            Text(
                "收款人 " + channel.payee + " · 查看收款码",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 捐赠二级页：单张收款码（保持比例、带可读描述）+ 收款人 + 扫码说明 + 返回入口。 */
@Composable
internal fun DonateQrDetail(channel: DonateChannel, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(asmrShape(Radius.md))
                .clickable(onClick = onBack)
                .heightIn(min = TouchTarget.min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(Spacing.xs))
            Text(
                "返回捐赠方式",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionCard(channel.title) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = channel.imageRes),
                contentDescription = channel.imageDesc,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = DonateDim.qrMaxHeight)
                    .clip(asmrShape(Radius.lg)),
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(
                channel.title + " 扫码 · " + channel.payee,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionCard("怎么扫") {
            Text(
                "在另一台设备上用" + channel.title + "「扫一扫」对准上面的收款码；只有一台设备时，可以先截图保存到相册，再从相册里识别二维码。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------- 通用组件 ----------------

