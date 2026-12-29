package com.kiite.player.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.kiite.player.ui.components.AppBottomSheet
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SecondaryAction
import com.kiite.player.ui.components.SheetAction
import com.kiite.player.ui.theme.Containers
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.TouchTarget
import com.kiite.player.util.SafPath
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 内置文件夹选择器（底部弹层）；也可交给系统文件管理器（用其他应用打开）。 */
@Composable
fun FolderPickerDialog(
    start: File,
    onPick: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    var current by remember { mutableStateOf(start) }
    var dirs by remember { mutableStateOf<List<File>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var hint by remember { mutableStateOf<String?>(null) }

    val systemPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val path = SafPath.fromTreeUri(uri)
        val dir = path?.let(::File)
        if (dir != null && dir.isDirectory) {
            onPick(dir)
        } else {
            hint = "这个位置无法还原成文件夹路径（可能是云盘），请换一个"
        }
    }

    LaunchedEffect(current) {
        loading = true
        dirs = withContext(Dispatchers.IO) {
            current.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith('.') }
                ?.sortedBy { it.name.lowercase() }
                ?: emptyList()
        }
        loading = false
    }

    AppBottomSheet(onDismissRequest = onDismiss, title = "选择文件夹", scrollable = false) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                current.absolutePath,
                Modifier.padding(horizontal = Spacing.xl),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.sm))
            if (loading) {
                LinearProgressIndicator(
                    Modifier.fillMaxWidth().padding(horizontal = Spacing.xl),
                )
            }
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = Containers.scrollMaxHeight),
            ) {
                items(dirs, key = { it.absolutePath }) { dir ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget.row)
                            .clickable { current = dir }
                            .padding(horizontal = Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Folder,
                            null,
                            Modifier.size(IconSize.md),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(Spacing.md))
                        Text(
                            dir.name,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            null,
                            Modifier.size(IconSize.md),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (dirs.isEmpty() && !loading) {
                    item {
                        Text(
                            "（没有子文件夹）",
                            Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val pickHint = hint
            if (pickHint != null) {
                Text(
                    pickHint,
                    Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            SheetAction(
                label = "用其他应用打开（系统文件管理器）",
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                onClick = { systemPicker.launch(null) },
            )
            Spacer(Modifier.height(Spacing.xs))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.xl),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                SecondaryAction(
                    text = "上一级",
                    onClick = { current.parentFile?.let { current = it } },
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Upload,
                    enabled = current.parentFile != null,
                )
                PrimaryAction(
                    text = "选此文件夹",
                    onClick = { onPick(current) },
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Folder,
                )
            }
        }
    }
}
