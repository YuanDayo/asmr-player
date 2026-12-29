package com.kiite.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import com.kiite.player.ui.asmrRowColor
import com.kiite.player.ui.asmrShape
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.TouchTarget

/** 紧凑搜索框：统一设置页 / 云端发现 / 侧边栏的高度与外观，占位符单行不换行。 */
@Composable
fun CompactSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索",
    onSearch: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val submit = onSearch
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        keyboardOptions = KeyboardOptions(imeAction = if (submit != null) ImeAction.Search else ImeAction.Done),
        keyboardActions = KeyboardActions(
            onSearch = {
                submit?.invoke()
                keyboard?.hide()
            },
            onDone = { keyboard?.hide() },
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = TouchTarget.min)
            .clip(asmrShape(Radius.pill))
            .background(asmrRowColor())
            .padding(horizontal = Spacing.md),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.Search,
                    null,
                    Modifier.size(IconSize.sm),
                    tint = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(Spacing.sm))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    IconButton(
                        onClick = { onValueChange("") },
                        modifier = Modifier.size(TouchTarget.min),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            "清空搜索",
                            Modifier.size(IconSize.sm),
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                }
                if (submit != null) {
                    IconButton(
                        onClick = {
                            submit()
                            keyboard?.hide()
                        },
                        modifier = Modifier.size(TouchTarget.min),
                    ) {
                        Icon(
                            Icons.Default.Search,
                            "搜索",
                            Modifier.size(IconSize.sm),
                            tint = scheme.primary,
                        )
                    }
                }
            }
        },
    )
}
