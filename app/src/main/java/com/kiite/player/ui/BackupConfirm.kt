package com.kiite.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.core.SizeFormat
import com.kiite.player.data.BackupPreview
import com.kiite.player.data.BackupRestore
import com.kiite.player.data.BackupRestoreResult
import com.kiite.player.data.BackupValidation
import com.kiite.player.data.RestoreAction
import com.kiite.player.data.RestoreFilePlan
import com.kiite.player.data.RestoreMode
import com.kiite.player.data.RestorePlan
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.Containers
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 导出备份前的确认闸门：先摆明文件里有什么、哪些是可选项，再让用户逐项确认后才放行。
 *
 * 普通备份默认包含设置、头像、已购清单、作品清单与本地数据文件（历史/书签/进度/校准/标签等），
 * DLsite 登录 Cookie 默认**不**写入，只有勾选「同时包含登录状态」才带上；文件没有加密，风险要写明。
 * 设置页与首页的「导出」共用同一个对话框，口径一致。
 */
@Composable
fun BackupExportConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: (includeCredentials: Boolean) -> Unit,
) {
    var understood by remember { mutableStateOf(false) }
    var includeCredentials by remember { mutableStateOf(false) }
    AppDialog(onDismissRequest = onDismiss, title = "导出备份文件？") {
        // 正文可滚动：大字体下说明与两项勾选会超过弹窗高度，不能让确认按钮滚出屏幕。
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                "文件包含当前设置、头像、已购清单、作品清单，以及播放历史、书签、续播进度、台本校准、标签、作品元数据、自定义封面图片、自定义背景与导入台本等本地数据（超大的文件会跳过并在导入预览中提示）。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(Spacing.md))
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = includeCredentials,
                        role = Role.Checkbox,
                        onValueChange = { includeCredentials = it },
                    ),
                verticalAlignment = Alignment.Top,
            ) {
                Checkbox(checked = includeCredentials, onCheckedChange = null)
                Spacer(Modifier.width(Spacing.xs))
                Column {
                    Text("同时包含 DLsite 登录状态（Cookie）", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "默认不导出。勾选后文件会带上登录凭证；文件没有加密，任何拿到它的人都能读到。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Text(
                if (includeCredentials) {
                    "将包含登录凭证：请当密码一样保管，只保存在可信的位置。"
                } else {
                    "不会包含登录凭证；备份文件仍建议妥善保管。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (includeCredentials) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.md))
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = understood,
                        role = Role.Checkbox,
                        onValueChange = { understood = it },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = understood, onCheckedChange = null)
                Spacer(Modifier.width(Spacing.xs))
                Text("我了解备份文件的内容与保管要求", style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextAction(
                text = "取消",
                onClick = onDismiss,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextAction(
                text = "继续导出",
                onClick = { onConfirm(includeCredentials) },
                enabled = understood,
            )
        }
    }
}

/** 全局挂一次：恢复预览与恢复结果都从这里弹出（首页/设置页的导入入口共用）。 */
@Composable
internal fun BackupImportHost(vm: MainViewModel) {
    val preview by vm.backupPreview.collectAsStateWithLifecycle()
    val result by vm.backupRestoreResult.collectAsStateWithLifecycle()
    preview?.let { p ->
        BackupImportDialog(
            preview = p,
            onDismiss = { vm.dismissBackupImport() },
            onConfirm = { mode, credentials, restoreSettings ->
                vm.applyBackupImport(mode, credentials, restoreSettings)
            },
        )
    }
    result?.let { r ->
        BackupRestoreResultDialog(
            result = r,
            onDismiss = { vm.dismissBackupRestoreResult() },
            onRestart = { vm.restartApp() },
        )
    }
}

/** 恢复前预览：内容 / 目标位置 / 覆盖范围 / 版本兼容性 / Cookie 单独确认。 */
@Composable
internal fun BackupImportDialog(
    preview: BackupPreview,
    onDismiss: () -> Unit,
    onConfirm: (RestoreMode, Boolean, Boolean) -> Unit,
) {
    var mode by remember(preview) { mutableStateOf(RestoreMode.MERGE) }
    var restoreCredentials by remember(preview) { mutableStateOf(false) }
    var restoreSettings by remember(preview) {
        mutableStateOf(BackupRestore.defaultRestoreSettings(RestoreMode.MERGE))
    }
    AppDialog(onDismissRequest = onDismiss, title = "恢复备份") {
        // 真机 1080×2400 上 7 个数据文件的预览正文超过弹窗高度（窗口高 710dp），
        // 之前正文不可滚动、底部按钮被挤到屏幕外只剩 9px —— 这里正文吃剩余高度可滚动，
        // 按钮固定在底部始终可点。
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            BackupImportContent(
                preview = preview,
                mode = mode,
                restoreCredentials = restoreCredentials,
                restoreSettings = restoreSettings,
                onModeChange = {
                    mode = it
                    restoreSettings = BackupRestore.defaultRestoreSettings(it)
                },
                onCredentialsChange = { restoreCredentials = it },
                onRestoreSettingsChange = { restoreSettings = it },
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        BackupImportActions(
            compatible = preview.validation.compatible,
            onDismiss = onDismiss,
            onConfirm = { onConfirm(mode, restoreCredentials, restoreSettings) },
        )
    }
}

@Composable
private fun BackupImportActions(
    compatible: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextAction(text = "取消", onClick = onDismiss, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextAction(text = "开始恢复", onClick = onConfirm, enabled = compatible)
    }
}

@Composable
private fun BackupImportContent(
    preview: BackupPreview,
    mode: RestoreMode,
    restoreCredentials: Boolean,
    restoreSettings: Boolean,
    onModeChange: (RestoreMode) -> Unit,
    onCredentialsChange: (Boolean) -> Unit,
    onRestoreSettingsChange: (Boolean) -> Unit,
) {
    val validation = preview.validation
    val plan = if (mode == RestoreMode.MERGE) preview.mergePlan else preview.replacePlan
    val scheme = MaterialTheme.colorScheme

    Text(
        preview.sourceName.ifBlank { "备份文件" } + " · " + formatBackupTime(preview.exportedAt) +
            " · 来自 " + preview.appVersion.ifBlank { "旧版本" },
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.xs))
    Text(
        "格式 v" + validation.format + " · 数据版本 " + validation.dataVersion + " · " +
            if (validation.compatible) "兼容，可恢复" else "不兼容，无法恢复",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = if (validation.compatible) scheme.primary else scheme.error,
    )
    validation.errors.forEach { message ->
        Spacer(Modifier.height(Spacing.xs))
        Text(message, style = MaterialTheme.typography.bodySmall, color = scheme.error)
    }
    validation.warnings.forEach { message ->
        Spacer(Modifier.height(Spacing.xs))
        Text(message, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }

    Spacer(Modifier.height(Spacing.md))
    Text("备份内容", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(Spacing.xs))
    Text(
        "设置" + (if (preview.hasAvatar) "、头像" else "") +
            "、已购 " + preview.purchasesCount + " 部、作品清单 " + preview.worksCount + " 部" +
            "、本地数据文件 " + preview.dataFileCount + " 个" +
            (if (validation.includesCredentials) "、DLsite 登录状态（可选）" else "、不含登录状态"),
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant,
    )
    preview.backupRootPath?.let { root ->
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "曲库目录将恢复为：" + root,
            style = MaterialTheme.typography.bodySmall,
            color = if (preview.backupRootMissing) scheme.error else scheme.onSurfaceVariant,
        )
        if (preview.backupRootMissing) {
            Text(
                "该目录在本机不存在，恢复后需要到「曲库与扫描」重新选择。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
            )
        }
    }
    Spacer(Modifier.height(Spacing.xs))
    Text(
        "恢复目标：应用内部数据目录（" + preview.targetDir + "）",
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant,
    )

    if (plan.files.isNotEmpty()) {
        Spacer(Modifier.height(Spacing.md))
        Text(
            "本地数据文件（" + plan.files.size + " 个）",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(Spacing.xs))
        Column(Modifier.fillMaxWidth()) {
            plan.files.forEach { item ->
                RestoreFileRow(item)
            }
        }
    }

    Spacer(Modifier.height(Spacing.md))
    Text("恢复方式", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(Spacing.xs))
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        AsmrFilterChip(
            selected = mode == RestoreMode.MERGE,
            onClick = { onModeChange(RestoreMode.MERGE) },
            label = { Text("合并恢复（推荐）", style = MaterialTheme.typography.labelMedium) },
        )
        AsmrFilterChip(
            selected = mode == RestoreMode.REPLACE,
            onClick = { onModeChange(RestoreMode.REPLACE) },
            label = { Text("覆盖恢复", style = MaterialTheme.typography.labelMedium) },
        )
    }
    Spacer(Modifier.height(Spacing.xs))
    Text(
        if (mode == RestoreMode.MERGE) {
            "默认只补充本机缺失的数据文件，已有文件保持原样，不覆盖源数据。本次将写入 " +
                plan.writes + " 个、跳过 " + plan.skipped + " 个。"
        } else {
            "备份与本地内容不同的文件会被覆盖；写入前自动保留恢复前快照，任何一步失败自动回滚。" +
                "本次将写入 " + plan.writes + " 个、跳过 " + plan.skipped + " 个。"
        },
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(Spacing.md))
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(
                value = restoreSettings,
                role = Role.Checkbox,
                onValueChange = onRestoreSettingsChange,
            ),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = restoreSettings, onCheckedChange = null)
        Spacer(Modifier.width(Spacing.xs))
        Column {
            Text("恢复设置与头像", style = MaterialTheme.typography.bodyMedium)
            Text(
                if (mode == RestoreMode.MERGE) {
                    "默认关闭：合并模式只补缺失的数据文件，不改本机设置、头像、已购与作品清单。"
                } else {
                    "默认开启：覆盖恢复会写入备份里的设置与头像；如只想覆盖数据文件可取消勾选。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
    if (restoreSettings) {
        Spacer(Modifier.height(Spacing.xs))
        preview.settingsSummary.forEach { line ->
            Text(
                "· " + line,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        if (!preview.hasAvatar && preview.localHasAvatar) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "备份不含头像：勾选恢复会清除本机当前头像。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
            )
        }
    }

    if (validation.includesCredentials) {
        Spacer(Modifier.height(Spacing.md))
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = restoreCredentials,
                    role = Role.Checkbox,
                    onValueChange = onCredentialsChange,
                ),
            verticalAlignment = Alignment.Top,
        ) {
            Checkbox(checked = restoreCredentials, onCheckedChange = null)
            Spacer(Modifier.width(Spacing.xs))
            Column {
                Text("同时写回 DLsite 登录状态", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "默认不写回；只有勾选后才把备份里的 Cookie 写入本机登录状态。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }

    Spacer(Modifier.height(Spacing.md))
    Text(
        "恢复后建议重启应用以加载新的本地数据；被替换的数据文件、设置与头像在恢复前存入快照，失败会自动回滚。",
        style = MaterialTheme.typography.bodySmall,
        color = scheme.onSurfaceVariant,
    )
}

@Composable
private fun RestoreFileRow(item: RestoreFilePlan) {
    val scheme = MaterialTheme.colorScheme
    val (label, color) = when (item.action) {
        RestoreAction.WRITE_NEW -> "新增" to scheme.primary
        RestoreAction.REPLACE -> "覆盖" to scheme.error
        RestoreAction.SKIP_SAME -> "内容相同，跳过" to scheme.onSurfaceVariant
        RestoreAction.SKIP_EXISTS -> "已存在，保留" to scheme.onSurfaceVariant
        RestoreAction.SKIP_INVALID -> "忽略" to scheme.onSurfaceVariant
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                com.kiite.player.data.AppDataAssets.labelOf(item.path),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                item.path + " · " + SizeFormat.text(item.backupBytes) +
                    if (item.currentBytes > 0L && item.currentBytes != item.backupBytes) {
                        "（本机 " + SizeFormat.text(item.currentBytes) + "）"
                    } else {
                        ""
                    },
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

/** 恢复执行结果：成功（可能需要重启）或失败（已回滚）。 */
@Composable
internal fun BackupRestoreResultDialog(
    result: BackupRestoreResult,
    onDismiss: () -> Unit,
    onRestart: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AppDialog(
        onDismissRequest = onDismiss,
        title = if (result.ok) "恢复完成" else "恢复失败",
    ) {
        if (result.ok) {
            Text(
                "已写入 " + result.written + " 个本地数据文件，跳过 " + result.skipped + " 个；设置" +
                    (if (result.settingsRestored) "已恢复" else "未改动") +
                    (if (result.credentialsRestored) "，登录状态已写回" else "，登录状态未改动") + "。",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (result.purchasesCount > 0) {
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "已购清单 " + result.purchasesCount + " 部；作品清单 " + result.worksCount + " 部。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (result.warnings.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                result.warnings.forEach { message ->
                    Text(
                        "· " + message,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            if (result.needsRestart) {
                Spacer(Modifier.height(Spacing.md))
                Text(
                    "本地数据文件已更新，但当前界面仍在使用内存里的旧数据，重启应用后才会生效。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(Spacing.md))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextAction(text = "稍后", onClick = onDismiss, color = scheme.onSurfaceVariant)
                if (result.needsRestart) {
                    PrimaryAction(text = "立即重启", onClick = onRestart)
                }
            }
        } else {
            Text(
                "恢复过程中出现错误，已自动回滚到恢复前的状态，原数据保持可用。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                result.error ?: "未知错误",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
            )
            result.snapshotDir?.let { snap ->
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "恢复前快照保留在：" + snap,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(Spacing.md))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextAction(text = "知道了", onClick = onDismiss)
            }
        }
    }
}

private fun formatBackupTime(ms: Long): String =
    if (ms <= 0L) {
        "未知时间"
    } else {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ms))
    }

// ---------------- 预览 ----------------

private fun previewPlan(mode: RestoreMode): RestorePlan = RestorePlan(
    mode = mode,
    files = listOf(
        RestoreFilePlan("history.json", RestoreAction.WRITE_NEW, 0L, 18_240L),
        RestoreFilePlan("bookmarks.json", RestoreAction.SKIP_SAME, 2_048L, 2_048L),
        RestoreFilePlan(
            "script_calibration.json",
            if (mode == RestoreMode.MERGE) RestoreAction.SKIP_EXISTS else RestoreAction.REPLACE,
            1_536L,
            2_112L,
        ),
    ),
)

private val previewBackup = BackupPreview(
    validation = BackupValidation(
        compatible = true,
        format = 2,
        dataVersion = 2,
        warnings = emptyList(),
        verifiedEntries = 3,
        includesCredentials = true,
    ),
    mergePlan = previewPlan(RestoreMode.MERGE),
    replacePlan = previewPlan(RestoreMode.REPLACE),
    targetDir = "/data/user/0/com.kiite.player/files",
    backupRootPath = "/storage/emulated/0/ASMR",
    exportedAt = 1_766_000_000_000L,
    appVersion = com.kiite.player.BuildConfig.VERSION_NAME,
    purchasesCount = 12,
    worksCount = 18,
    hasAvatar = true,
    dataFileCount = 3,
    sourceName = "kiite-backup.json",
)

@Composable
private fun BackupPreviewCard(content: @Composable () -> Unit) {
    Surface(
        shape = asmrShape(Radius.xl),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(min = Containers.dialogMinWidth, max = Containers.dialogMaxWidth)
            .padding(Spacing.md),
    ) {
        Column(Modifier.padding(Spacing.xl)) {
            Text("恢复备份", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(Spacing.md))
            content()
        }
    }
}

@Preview(name = "恢复预览 · 浅色", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360)
@Composable
private fun BackupImportPreviewLight() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.LIGHT) {
        BackupPreviewCard {
            BackupImportContent(
                preview = previewBackup,
                mode = RestoreMode.MERGE,
                restoreCredentials = false,
                restoreSettings = false,
                onModeChange = {},
                onCredentialsChange = {},
                onRestoreSettingsChange = {},
            )
            BackupImportActions(compatible = true, onDismiss = {}, onConfirm = {})
        }
    }
}

@Preview(name = "恢复预览 · 深色", showBackground = true, backgroundColor = 0xFF101418, widthDp = 360)
@Composable
private fun BackupImportPreviewDark() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.DARK) {
        BackupPreviewCard {
            BackupImportContent(
                preview = previewBackup,
                mode = RestoreMode.REPLACE,
                restoreCredentials = true,
                restoreSettings = true,
                onModeChange = {},
                onCredentialsChange = {},
                onRestoreSettingsChange = {},
            )
            BackupImportActions(compatible = true, onDismiss = {}, onConfirm = {})
        }
    }
}

@Preview(name = "恢复预览 · 大字体", showBackground = true, backgroundColor = 0xFFFDFBF7, widthDp = 360, fontScale = 1.3f)
@Composable
private fun BackupImportPreviewLarge() {
    AsmrTheme(themeMode = com.kiite.player.ui.theme.ThemeMode.LIGHT) {
        BackupPreviewCard {
            BackupImportContent(
                preview = previewBackup,
                mode = RestoreMode.MERGE,
                restoreCredentials = false,
                restoreSettings = false,
                onModeChange = {},
                onCredentialsChange = {},
                onRestoreSettingsChange = {},
            )
            BackupImportActions(compatible = true, onDismiss = {}, onConfirm = {})
        }
    }
}
