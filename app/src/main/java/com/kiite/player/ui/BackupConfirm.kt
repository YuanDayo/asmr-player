package com.kiite.player.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

/**
 * 导出备份前的确认闸门：先摆明文件里有什么、红色警告不加密，再让用户勾选后才放行。
 *
 * 备份里带着 DLsite 登录凭证和作品清单，一点就直接弹出系统保存框容易让人当成
 * 「普通数据导出」随手发出去；这里不假装做了加密，只把风险说清楚并留一道确认。
 * 设置页与首页的「导出」共用同一个对话框，口径一致。
 */
@Composable
fun BackupExportConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    var understood by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = asmrShape(Radius.xl),
        title = { Text("导出备份文件？") },
        text = {
            Column {
                Text(
                    "文件包含当前设置、DLsite 登录状态、已购清单与作品清单，用于换机或清数据后恢复。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    "文件没有加密：任何拿到它的人都能读到你的登录凭证，请当密码一样保管，只保存在可信的位置。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(Spacing.md))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { understood = !understood },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = understood, onCheckedChange = { understood = it })
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        "我了解风险，只保存在可信的位置",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = understood) { Text("继续导出") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
