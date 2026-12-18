@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kiite.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.core.SizeFormat
import com.kiite.player.data.AppSettings
import com.kiite.player.transfer.TransferDevice
import com.kiite.player.transfer.TransferEngine
import com.kiite.player.transfer.TransferProtocol
import com.kiite.player.transfer.TransferUiState
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.components.AsmrSwitch
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SecondaryAction
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Stroke
import com.kiite.player.ui.theme.TouchTarget
import com.kiite.player.util.Permissions
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card as MiuixCard

/** 换机页私有尺寸：留在本文件顶部，避免在布局里散落裸 dp。 */
private val SectionBarHeight = 13.dp
private val ProgressBarHeight = 6.dp
private val ScanSpinner = 22.dp
private val CodeOneCh = 30.sp
private val CodeTracking = 8.sp
private val SectionTracking = 0.6.sp

private enum class TransferRole { SEND, RECEIVE }

/**
 * 设置 → 备份与恢复 → 一键换机。
 *
 * 旧手机（发送）把应用设置 + 内部数据 + 本地曲库文件整包发给新手机（接收）；
 * 连接方式只影响「从哪条网卡找到对方」：同一 Wi-Fi / 热点（无线）或 USB 网络共享（有线），
 * 传的都是同一份协议。传输由 ViewModel 持有，离开本页也会继续。
 */
@Composable
fun TransferPage(vm: MainViewModel, settings: AppSettings) {
    val state by vm.transfer.collectAsStateWithLifecycle()
    val pickedTarget by vm.transferTarget.collectAsStateWithLifecycle()
    val targetRoot = pickedTarget ?: settings.rootPath

    var role by remember { mutableStateOf(TransferRole.SEND) }
    var includeFiles by remember { mutableStateOf(true) }
    var pickTarget by remember { mutableStateOf(false) }
    // 接收：手动地址 + 配对码
    var manualHost by remember { mutableStateOf("") }
    var manualCode by remember { mutableStateOf("") }
    // 从「发现的设备」里选中一台后输入的配对码
    var pickedDevice by remember { mutableStateOf<TransferDevice?>(null) }
    var deviceCode by remember { mutableStateOf("") }

    // 发送前先给用户一个体量预估（遍历曲库目录放 IO）
    var libStats by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    LaunchedEffect(role, includeFiles, settings.rootPath) {
        libStats = null
        if (role == TransferRole.SEND && includeFiles) {
            libStats = withContext(Dispatchers.IO) {
                val files = TransferEngine.collectLibraryFiles(settings.rootPath?.let { File(it) })
                files.size to files.sumOf { it.length() }
            }
        }
    }

    if (pickTarget) {
        FolderPickerDialog(
            start = targetRoot?.let { File(it) }?.takeIf { it.isDirectory } ?: Permissions.storageRoot(),
            onPick = {
                pickTarget = false
                vm.setTransferTarget(it.absolutePath)
            },
            onDismiss = { pickTarget = false },
        )
    }

    when (val s = state) {
        is TransferUiState.Idle -> {
            TransferSection("换机方式") {
                Text(
                    "像手机换机一样，把应用设置、书签与听音进度、本地曲库文件整包传到另一台手机。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(Spacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    AsmrFilterChip(
                        selected = role == TransferRole.SEND,
                        onClick = { role = TransferRole.SEND },
                        label = { Text("旧手机 · 发送") },
                    )
                    AsmrFilterChip(
                        selected = role == TransferRole.RECEIVE,
                        onClick = { role = TransferRole.RECEIVE },
                        label = { Text("新手机 · 接收") },
                    )
                }
            }
            if (role == TransferRole.SEND) {
                SendSetupPanel(
                    settings = settings,
                    includeFiles = includeFiles,
                    onIncludeFiles = { includeFiles = it },
                    libStats = libStats,
                    onStart = { vm.startTransferSend(includeFiles) },
                )
            } else {
                ReceiveSetupPanel(
                    targetRoot = targetRoot,
                    onPickTarget = { pickTarget = true },
                    manualHost = manualHost,
                    onManualHost = { manualHost = it },
                    manualCode = manualCode,
                    onManualCode = { manualCode = it.filter { ch -> ch.isDigit() }.take(TransferProtocol.CODE_LENGTH) },
                    onSearch = { vm.startTransferDiscovery() },
                    onManualConnect = {
                        val parsed = parseHostPort(manualHost)
                        if (parsed != null) {
                            vm.startTransferReceive(parsed.first, parsed.second, manualCode, parsed.first)
                        } else {
                            vm.say("地址格式不对，例如 192.168.1.23:47821")
                        }
                    },
                )
            }
            HowToConnectCard()
        }

        is TransferUiState.SendingReady -> {
            if (s.code.isEmpty()) {
                TransferSection("正在准备换机") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(ScanSpinner), strokeWidth = Stroke.thin)
                        Spacer(Modifier.width(Spacing.md))
                        Text("正在整理应用设置与本地文件…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                SecondaryAction("停止", onClick = { vm.cancelTransfer() }, modifier = Modifier.fillMaxWidth())
            } else {
                SendWaitingPanel(s, onCancel = { vm.cancelTransfer() })
            }
        }

        is TransferUiState.Discovering -> {
            DiscoverPanel(
                state = s,
                picked = pickedDevice,
                code = deviceCode,
                onCode = { deviceCode = it.filter { ch -> ch.isDigit() }.take(TransferProtocol.CODE_LENGTH) },
                onPick = {
                    pickedDevice = it
                    deviceCode = ""
                },
                onBack = {
                    pickedDevice = null
                    deviceCode = ""
                },
                onSearchAgain = { vm.startTransferDiscovery() },
                onCancel = { vm.cancelTransfer() },
                onConnect = {
                    val d = pickedDevice
                    if (d != null) vm.startTransferReceive(d.host, d.port, deviceCode, d.name)
                },
            )
        }

        is TransferUiState.Running -> RunningPanel(s, onCancel = { vm.cancelTransfer() })

        is TransferUiState.Sent -> TransferDonePanel(
            title = "发送完成",
            lines = listOf(
                "已把 ${s.files} 个文件（${SizeFormat.text(s.bytes)}）发送给「${s.peerName}」。",
                "请在新手机上确认接收完成，并按提示重启应用。",
            ),
            onPrimary = { vm.cancelTransfer() },
            primaryText = "完成",
        )

        is TransferUiState.Received -> TransferDonePanel(
            title = "接收完成",
            lines = listOf(
                "已从「${s.peerName}」收到 ${s.filesWritten} 个新文件${if (s.skipped > 0) "（跳过 ${s.skipped} 个已存在文件）" else ""}，共 ${SizeFormat.text(s.bytes)}。",
                "已恢复应用设置、登录状态与 ${s.works} 部作品清单；曲库保存到 ${s.targetRoot}。",
                "书签、听音进度、标签等数据已替换，需要重启应用后才会加载生效。",
            ),
            onPrimary = { vm.restartApp() },
            primaryText = "重启应用",
            onSecondary = { vm.cancelTransfer() },
            secondaryText = "稍后再说",
        )

        is TransferUiState.Failed -> TransferDonePanel(
            title = if (s.sending) "发送没完成" else "接收没完成",
            lines = listOf(s.message, "确认两台手机仍在同一网络（或 USB 网络共享已开启）后可以重试。"),
            onPrimary = { vm.cancelTransfer() },
            primaryText = "返回",
        )
    }
}

// ---------------------------------------------------------------------------

@Composable
private fun SendSetupPanel(
    settings: AppSettings,
    includeFiles: Boolean,
    onIncludeFiles: (Boolean) -> Unit,
    libStats: Pair<Int, Long>?,
    onStart: () -> Unit,
) {
    val rootPath = settings.rootPath
    TransferSection("旧手机 · 发送") {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = TouchTarget.min)
                .clickable { onIncludeFiles(!includeFiles) }
                .padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("连同本地曲库文件一起发送", style = MaterialTheme.typography.bodyMedium)
                Text(
                    when {
                        !includeFiles -> "只发送应用设置、书签、听音进度等应用数据"
                        rootPath.isNullOrBlank() -> "还没有设置曲库根目录：只能发送应用数据"
                        libStats == null -> "正在估算本地文件体量…"
                        libStats.first == 0 -> "曲库目录里没有可发送的文件"
                        else -> "曲库文件 ${libStats.first} 个 · ${SizeFormat.text(libStats.second)}；应用数据另行统计"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            AsmrSwitch(checked = includeFiles, onCheckedChange = onIncludeFiles)
        }
        Spacer(Modifier.height(Spacing.md))
        Text(
            "点下方按钮后，本机会显示一个 6 位配对码和可连接地址；请保持本页在前台，等新手机来连。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.lg))
        PrimaryAction(
            text = "生成配对码，等待新手机连接",
            onClick = onStart,
            modifier = Modifier.fillMaxWidth(),
            enabled = !includeFiles || !rootPath.isNullOrBlank(),
        )
    }
}

@Composable
private fun SendWaitingPanel(s: TransferUiState.SendingReady, onCancel: () -> Unit) {
    TransferSection("旧手机 · 等待新手机连接") {
        Text(
            "在新手机上进入「设置 → 备份与恢复 → 一键换机」，选「新手机 · 接收」。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.lg))
        Text("配对码", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            s.code,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = CodeTracking,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(Spacing.md))
        Text(
            "本机地址 · ${s.deviceName}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.xs))
        if (s.addresses.isEmpty()) {
            Text(
                "没有找到可用的局域网地址。请先连上同一 Wi-Fi / 热点，或用 USB 线连接后开启「USB 网络共享」。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            s.addresses.forEach { a ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        a.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${a.host}:${a.port}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Text(
            "将发送：应用设置与数据 + " +
                (if (s.includeFiles) "本地曲库文件 ${s.fileCount} 个" else "不含本地文件") +
                (if (s.bytesTotal > 0) " · 共 ${SizeFormat.text(s.bytesTotal)}" else ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.lg))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            CircularProgressIndicator(Modifier.size(ScanSpinner), strokeWidth = Stroke.thin)
            Text("等待新手机连接…", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(Spacing.md))
        SecondaryAction("停止等待", onClick = onCancel, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ReceiveSetupPanel(
    targetRoot: String?,
    onPickTarget: () -> Unit,
    manualHost: String,
    onManualHost: (String) -> Unit,
    manualCode: String,
    onManualCode: (String) -> Unit,
    onSearch: () -> Unit,
    onManualConnect: () -> Unit,
) {
    TransferSection("新手机 · 接收") {
        Text("曲库保存目录", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            targetRoot ?: "未选择（请先选定一个目录）",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(Spacing.sm))
        SecondaryAction("更改保存目录", onClick = onPickTarget, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(Spacing.md))
        Text(
            "旧手机上的曲库文件会按原来的相对目录存到这里；应用设置、书签、听音进度与标签等恢复到本机。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.lg))
        PrimaryAction(
            text = "查找附近正在发送的旧手机",
            onClick = onSearch,
            modifier = Modifier.fillMaxWidth(),
            enabled = !targetRoot.isNullOrBlank(),
        )
        Spacer(Modifier.height(Spacing.xl))
        Text("没找到？手动输入旧手机屏幕上显示的地址与配对码：", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.sm))
        OutlinedTextField(
            value = manualHost,
            onValueChange = onManualHost,
            modifier = Modifier.fillMaxWidth(),
            shape = asmrShape(Radius.md),
            singleLine = true,
            placeholder = { Text("地址，例如 192.168.1.23:47821") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        Spacer(Modifier.height(Spacing.sm))
        OutlinedTextField(
            value = manualCode,
            onValueChange = onManualCode,
            modifier = Modifier.fillMaxWidth(),
            shape = asmrShape(Radius.md),
            singleLine = true,
            placeholder = { Text("6 位配对码") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        )
        Spacer(Modifier.height(Spacing.md))
        SecondaryAction(
            text = "手动连接",
            onClick = onManualConnect,
            modifier = Modifier.fillMaxWidth(),
            enabled = manualHost.isNotBlank() && manualCode.length == TransferProtocol.CODE_LENGTH,
        )
    }
}

@Composable
private fun DiscoverPanel(
    state: TransferUiState.Discovering,
    picked: TransferDevice?,
    code: String,
    onCode: (String) -> Unit,
    onPick: (TransferDevice) -> Unit,
    onBack: () -> Unit,
    onSearchAgain: () -> Unit,
    onCancel: () -> Unit,
    onConnect: () -> Unit,
) {
    TransferSection(if (picked == null) "新手机 · 查找旧手机" else "新手机 · 连接旧手机") {
        if (picked != null) {
            Text("已选择：${picked.name}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                "${picked.host}:${picked.port}" + (if (picked.appVersion.isNotBlank()) " · 版本 ${picked.appVersion}" else ""),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.md))
            OutlinedTextField(
                value = code,
                onValueChange = onCode,
                modifier = Modifier.fillMaxWidth(),
                shape = asmrShape(Radius.md),
                singleLine = true,
                placeholder = { Text("输入旧手机上显示的 6 位配对码") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            )
            Spacer(Modifier.height(Spacing.md))
            PrimaryAction(
                text = "开始接收",
                onClick = onConnect,
                modifier = Modifier.fillMaxWidth(),
                enabled = code.length == TransferProtocol.CODE_LENGTH,
            )
            Spacer(Modifier.height(Spacing.sm))
            SecondaryAction("换一台", onClick = onBack, modifier = Modifier.fillMaxWidth())
        } else {
            if (state.scanning) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(ScanSpinner), strokeWidth = Stroke.thin)
                    Spacer(Modifier.width(Spacing.md))
                    Text("正在查找附近正在等待的旧手机…", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (state.devices.isEmpty()) {
                Text(
                    "没有发现旧手机。请确认旧手机已经点了「生成配对码，等待新手机连接」，并且两台手机连在同一 Wi-Fi / 热点，或 USB 网络共享已开启。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("发现 ${state.devices.size} 台设备，点一台连接：", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Spacing.xs))
                state.devices.forEach { dev ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget.min)
                            .clickable { onPick(dev) }
                            .padding(vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(
                            Icons.Outlined.PhoneAndroid,
                            null,
                            Modifier.size(IconSize.md),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Column(Modifier.weight(1f)) {
                            Text(dev.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${dev.host}:${dev.port}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        androidx.compose.material3.Icon(
                            Icons.Outlined.ChevronRight,
                            null,
                            Modifier.size(IconSize.sm),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(Spacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SecondaryAction(
                    text = if (state.scanning) "重新查找" else "再找一次",
                    onClick = onSearchAgain,
                    modifier = Modifier.weight(1f),
                )
                SecondaryAction(
                    text = "取消",
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun RunningPanel(s: TransferUiState.Running, onCancel: () -> Unit) {
    val p = s.progress
    val total = p.bytesTotal
    val fraction = if (total > 0L) p.bytesDone.toFloat() / total else 0f
    TransferSection(if (s.sending) "正在发送到「${s.peerName}」" else "正在从「${s.peerName}」接收") {
        ThinProgress(fraction)
        Spacer(Modifier.height(Spacing.sm))
        Text(
            if (total > 0L) {
                "${p.filesDone} / ${p.filesTotal} 个文件 · ${SizeFormat.text(p.bytesDone)} / ${SizeFormat.text(total)}"
            } else {
                "正在连接…"
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (p.currentName.isNotBlank()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                p.currentName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Text(
            "传输时请保持两台手机靠近、不要锁屏，也不要切换 Wi-Fi / 热点。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.lg))
        SecondaryAction(
            text = if (s.sending) "停止发送" else "取消接收",
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TransferDonePanel(
    title: String,
    lines: List<String>,
    onPrimary: () -> Unit,
    primaryText: String,
    onSecondary: (() -> Unit)? = null,
    secondaryText: String = "",
) {
    TransferSection(title) {
        lines.forEach { line ->
            Text(line, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(Spacing.sm))
        }
        Spacer(Modifier.height(Spacing.sm))
        PrimaryAction(text = primaryText, onClick = onPrimary, modifier = Modifier.fillMaxWidth())
        if (onSecondary != null) {
            Spacer(Modifier.height(Spacing.sm))
            SecondaryAction(text = secondaryText, onClick = onSecondary, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun HowToConnectCard() {
    TransferSection("两种连法") {
        Text("无线", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(
            "两台手机连同一个 Wi-Fi；或者旧手机开「个人热点」，新手机连上这个热点。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text("有线", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(
            "用数据线连接两台手机，在旧手机上打开「USB 网络共享」；新手机在地址列表里选标着「有线」的地址（或用 USB-C 网卡组成局域网）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            "整包只在本机与对方之间直传，不经过互联网；6 位配对码防止陌生设备误连。传输期间请勿锁屏。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TransferSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    MiuixCard(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
        cornerRadius = Radius.lg,
        insideMargin = PaddingValues(Spacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(Stroke.medium)
                    .height(SectionBarHeight)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = SectionTracking,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        content()
    }
}

@Composable
private fun ThinProgress(fraction: Float, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .fillMaxWidth()
            .height(ProgressBarHeight)
            .clip(RoundedCornerShape(Radius.xs))
            .background(scheme.surfaceVariant),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(ProgressBarHeight)
                .clip(RoundedCornerShape(Radius.xs))
                .background(scheme.primary),
        )
    }
}

/** 手动输入的地址：允许 `host:port` 或只有 `host`（端口取默认 47821）。 */
private fun parseHostPort(text: String): Pair<String, Int>? {
    val t = text.trim()
    if (t.isEmpty()) return null
    val idx = t.lastIndexOf(':')
    if (idx > 0 && idx < t.length - 1) {
        val port = t.substring(idx + 1).toIntOrNull()
        if (port != null && port in 1..65535) return t.substring(0, idx).trim().takeIf { it.isNotEmpty() }?.let { it to port }
    }
    return t to TransferProtocol.SERVICE_PORT
}
