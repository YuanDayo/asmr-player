package com.kiite.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kiite.player.data.ai.AiSubtitleDoc
import com.kiite.player.data.ai.AiSubtitleLine
import com.kiite.player.data.ai.AiSubtitleRenderer
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.Spacing

private val AiEditorListMaxHeight = 420.dp

/** 逐句编辑 AI 译文对话框：保存即标记 `userEdited`，之后重翻默认受保护。 */
@Composable
internal fun AiTranslationEditorDialog(
    doc: AiSubtitleDoc,
    onDismiss: () -> Unit,
    onEdit: (index: Int, text: String) -> Unit,
) {
    val drafts = remember(doc.docId) { mutableStateMapOf<Int, String>() }
    AppDialog(onDismissRequest = onDismiss, title = "编辑 AI 译文") {
        Text(
            "逐句修改译文：保存后记为手动修改，之后重翻默认不覆盖；清空译文并保存则恢复为未翻译。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.xs))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = AiEditorListMaxHeight),
        ) {
            itemsIndexed(doc.lines) { index, line ->
                val original = line.translated.orEmpty()
                val value = drafts[index] ?: original
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.xs),
                ) {
                    val tag = when {
                        line.userEdited -> " · 已手动修改"
                        line.status == AiSubtitleLine.STATUS_FAILED -> " · 翻译失败"
                        line.status == AiSubtitleLine.STATUS_UNTRANSLATED -> " · 未翻译"
                        else -> ""
                    }
                    Text(
                        "#${index + 1} · ${AiSubtitleRenderer.formatTimestamp(line.startMs)}$tag",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(line.source, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = value,
                        onValueChange = { drafts[index] = it },
                        label = { Text("译文") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextAction(
                            text = if (value == original) "未修改" else "保存此句",
                            enabled = value != original,
                            onClick = {
                                onEdit(index, value)
                                drafts.remove(index)
                            },
                        )
                    }
                }
                HorizontalDivider()
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextAction(text = "完成", onClick = onDismiss)
        }
    }
}
