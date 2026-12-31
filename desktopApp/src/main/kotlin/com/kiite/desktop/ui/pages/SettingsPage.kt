package com.kiite.desktop.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.kiite.desktop.BuildInfo
import com.kiite.desktop.app.AppState
import com.kiite.desktop.app.FileDialogs
import com.kiite.desktop.library.RootHealth
import com.kiite.desktop.ui.theme.KCard
import com.kiite.desktop.ui.theme.KDialog
import com.kiite.desktop.ui.theme.KSectionTitle
import com.kiite.desktop.ui.theme.KTag
import com.kiite.desktop.ui.theme.KSecondaryButton
import com.kiite.desktop.ui.theme.KiiteDim
import com.kiite.desktop.ui.theme.KiiteType
import com.kiite.desktop.ui.theme.Spacing
import com.kiite.desktop.ui.theme.kiiteColors
import java.io.File
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun SettingsPage(app: AppState, onSettingsUpdated: () -> Unit) {
    val s = app.services.settings.current
    val scope = rememberCoroutineScope()
    var clearCacheConfirm by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }
    var exportLogDone by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text("设置", style = KiiteType.titleLarge)

        // 曲库与扫描
        KCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                KSectionTitle("曲库根目录与扫描")
                val healthLabel = when (app.rootStatus.health) {
                    RootHealth.ONLINE -> "在线"
                    RootHealth.OFFLINE -> "离线（只读保护中）"
                    RootHealth.VOLUME_MISMATCH -> "磁盘卷标识不一致"
                    RootHealth.UNREGISTERED -> "未登记"
                }
                Text("当前根名称：${app.rootStatus.displayName ?: "未选择"}｜状态：$healthLabel", style = KiiteType.body)
                app.rootStatus.message?.let { Text(it, style = KiiteType.caption, color = kiiteColors.warningText) }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    KSecondaryButton(onClick = { app.requestChooseRoot(isRebind = false) }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text("更换曲库根目录") }
                    KSecondaryButton(onClick = { app.requestChooseRoot(isRebind = true) }, enabled = app.rootStatus.rootId != null, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text("重指当前根位置") }
                    if (app.rootStatus.health == RootHealth.VOLUME_MISMATCH) {
                        KSecondaryButton(onClick = { app.confirmVolumeDrift() }) { Text("确认卷变更") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Button(onClick = { app.startScan(false) }, enabled = !app.isScanning, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text("增量扫描") }
                    KSecondaryButton(onClick = { app.startScan(true) }, enabled = !app.isScanning, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text("完整重扫") }
                    if (app.isScanning) KSecondaryButton(onClick = { app.cancelScan() }) { Text("取消扫描") }
                    KSecondaryButton(onClick = { clearCacheConfirm = true }) { Text("清理封面与派生缓存") }
                }
            }
        }

        // 播放
        KCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                KSectionTitle("播放")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("默认音量：${s.volume}", modifier = Modifier.padding(end = Spacing.md))
                    Slider(
                        value = s.volume.toFloat(),
                        onValueChange = { v -> app.services.settings.update { it.copy(volume = v.toInt()) }; onSettingsUpdated() },
                        valueRange = 0f..100f,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text("默认倍速：", style = KiiteType.caption)
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { r ->
                        KTag("${r}x", selected = s.playbackSpeed == r, onClick = {
                            app.services.settings.update { it.copy(playbackSpeed = r) }
                            app.services.player.setRate(r)
                            onSettingsUpdated()
                        })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = s.closeToTrayWhenPlaying, onCheckedChange = { v -> app.services.settings.update { it.copy(closeToTrayWhenPlaying = v) }; onSettingsUpdated() })
                    Text("播放中关闭窗口时最小化到系统托盘继续播放（空闲时关闭窗口直接退出）", style = KiiteType.body)
                }
            }
        }

        // 外观
        KCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                KSectionTitle("外观与可读性")
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    Text("主题", style = KiiteType.caption)
                    KTag("跟随系统", selected = s.themeMode == "SYSTEM", onClick = { app.services.settings.update { it.copy(themeMode = "SYSTEM") }; onSettingsUpdated() })
                    KTag("浅色", selected = s.themeMode == "LIGHT", onClick = { app.services.settings.update { it.copy(themeMode = "LIGHT") }; onSettingsUpdated() })
                    KTag("深色", selected = s.themeMode == "DARK", onClick = { app.services.settings.update { it.copy(themeMode = "DARK") }; onSettingsUpdated() })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    Text("界面字号缩放", style = KiiteType.caption)
                    listOf(1.0f to "标准", 1.15f to "较大", 1.3f to "特大").forEach { (scale, label) ->
                        KTag(label, selected = kotlin.math.abs(s.fontScale - scale) < 0.01f, onClick = { app.services.settings.update { it.copy(fontScale = scale) }; onSettingsUpdated() })
                    }
                }
            }
        }

        // 备份与恢复
        KCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                KSectionTitle("备份与恢复")
                Text("备份为单个未加密 zip 文件：含 SQLite 一致性快照与设置白名单，包含本机路径映射（便于同机恢复），不含窗口位置与缓存。请妥善保管。", style = KiiteType.caption, color = kiiteColors.textSecondary)
                app.restoreNotice?.let { Text(it, style = KiiteType.caption, color = kiiteColors.accent) }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    KSecondaryButton(
                        enabled = !app.backupBusy,
                        onClick = {
                            val docs = System.getProperty("user.home") ?: "."
                            val defaultDir = File(docs, "Documents/Kiite Backups")
                            val f = FileDialogs.saveFile("导出备份", "Kiite-backup-${System.currentTimeMillis()}.zip", "zip")
                            app.exportBackupTo(f ?: return@KSecondaryButton)
                        },
                        modifier = Modifier.heightIn(min = KiiteDim.touchTarget),
                    ) { Text("导出备份…") }
                    KSecondaryButton(
                        enabled = !app.backupBusy,
                        onClick = {
                            val f = FileDialogs.pickFile("选择备份 zip 文件", listOf("zip"))
                            if (f != null) app.previewBackupFrom(f)
                        },
                        modifier = Modifier.heightIn(min = KiiteDim.touchTarget),
                    ) { Text("校验并恢复备份…") }
                    if (app.backupBusy) Text("正在处理，请稍候…", style = KiiteType.caption)
                }
            }
        }

        // 快捷键
        KCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                KSectionTitle("键盘快捷键")
                Text("空格：播放 / 暂停　　方向键 ← / →：快退 / 快进 15 秒　　Ctrl + ← / →：上一首 / 下一首", style = KiiteType.body)
                Text("Ctrl + F：聚焦曲库搜索　　Ctrl + ,：打开设置　　Esc：退出全屏或关闭浮层", style = KiiteType.body)
                Text("系统媒体键（键盘上的播放/暂停、上一首、下一首键）：全局生效，无需聚焦窗口。", style = KiiteType.caption, color = kiiteColors.textSecondary)
            }
        }

        // 诊断日志
        KCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                KSectionTitle("诊断日志")
                Text("日志已自动脱敏（隐藏盘符与目录细节、令牌样式字段）。仅保存在本机，不会自动发送。", style = KiiteType.caption, color = kiiteColors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    KSecondaryButton(onClick = { app.logsPreviewText = app.services.logger.readSanitizedLogs(40_000); showLogs = true }) { Text("预览脱敏日志") }
                    KSecondaryButton(onClick = {
                        val target = FileDialogs.saveFile("导出脱敏日志", "kiite-diagnostics.log", "log")
                        if (target != null) {
                            runCatching { target.writeText(app.services.logger.readSanitizedLogs(200_000), Charsets.UTF_8) }
                                .onSuccess { exportLogDone = "已导出脱敏日志" }
                                .onFailure { exportLogDone = "导出失败：${it.message}" }
                        }
                    }) { Text("导出脱敏日志") }
                    exportLogDone?.let { Text(it, style = KiiteType.caption, color = kiiteColors.textSecondary) }
                }
            }
        }

        // 关于与卸载说明
        KCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                KSectionTitle("关于 Kiite 与安装说明")
                Text("版本：${BuildInfo.VERSION_NAME}（安装包版本 ${BuildInfo.MSI_VERSION}）", style = KiiteType.bodyStrong)
                Text("升级方式：本版本不含自动升级检查器。请前往 GitHub Releases 手动核对发布页公布的 SHA-256 后运行新版 per-user MSI 覆盖安装，升级保留全部个人数据。", style = KiiteType.body)
                Text("代码签名核对：正式发行包由发布方使用正式代码签名证书签发并公布证书指纹；未签名的内部测试包会在文件名与发布说明中明确标注，请勿当作正式签名包分发。", style = KiiteType.caption, color = kiiteColors.textSecondary)
                Text("许可说明：Kiite 主体 MIT 许可；随包播放组件 libvlc 以 LGPL-2.1+ 动态链接方式分发，包内附 COPYING.LIB / COPYING.txt 与插件许可清单。", style = KiiteType.caption, color = kiiteColors.textSecondary)
                Text("卸载与数据保留：卸载 Kiite 不会删除你的曲库源文件，也不会删除本地数据目录（%LOCALAPPDATA%\\Kiite）。如需彻底清理个人配置、书签、进度与数据库，请在卸载后手动删除 %LOCALAPPDATA%\\Kiite。", style = KiiteType.body)
                KSecondaryButton(
                    onClick = {
                        runCatching { java.awt.Desktop.getDesktop().browse(URI(BuildInfo.RELEASES_URL)) }
                            .onFailure { app.showNotice("无法调起系统浏览器，请手动访问 ${BuildInfo.RELEASES_URL}") }
                    },
                    modifier = Modifier.heightIn(min = KiiteDim.touchTarget),
                ) { Text("在浏览器中打开 GitHub Releases 发布页") }
            }
        }
    }

    if (clearCacheConfirm) {
        KDialog(
            title = "清理缓存",
            onDismiss = { clearCacheConfirm = false },
            confirmLabel = "清理",
            onConfirm = {
                clearCacheConfirm = false
                scope.launch(Dispatchers.IO) {
                    val cacheDir = File(app.services.dataDir, "cache")
                    runCatching { cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
                        .onSuccess { app.showNotice("缓存已清理（不影响曲库索引、进度与书签）") }
                }
            },
        ) { Text("将清理可重建的封面与扫描派生缓存，不会清除数据库、阅读位置、书签或设置。") }
    }

    if (showLogs) {
        KDialog(title = "脱敏诊断日志预览", onDismiss = { showLogs = false }) {
            androidx.compose.foundation.lazy.LazyColumn(modifier = Modifier.weight(1f)) {
                item { Text(app.logsPreviewText.orEmpty().ifBlank { "暂无日志" }, style = KiiteType.caption) }
            }
        }
    }

    app.restorePreview?.let { p ->
        KDialog(
            title = "备份恢复预览（整机覆盖，非字段合并）",
            onDismiss = { app.restorePreview = null },
            confirmLabel = "确认覆盖恢复",
            onConfirm = { app.confirmRestore() },
        ) {
            Text("备份版本：${p.appVersion}｜数据库 schema：${p.schemaVersion}（当前 ${p.currentSchemaVersion}）")
            Text("记录条数：" + p.counts.entries.joinToString("，") { "${it.key}=${it.value}" })
            Text("包含本机路径映射：${if (p.containsLocalPaths) "是（换机或盘符变化后需重新指定根目录）" else "否"}")
            Text("恢复前会自动生成恢复快照；若恢复失败或校验异常会自动回滚。", color = kiiteColors.warningText)
            p.warnings.forEach { Text("注意：$it", style = KiiteType.caption, color = kiiteColors.warningText) }
        }
    }
}
