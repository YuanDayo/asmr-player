package com.kiite.desktop.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.kiite.desktop.bootstrap.AppServices
import com.kiite.desktop.data.WorkSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image

val LocalKiiteColors = staticCompositionLocalOf { LightKiiteColors }

@Composable
fun KiiteDesktopTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkKiiteColors else LightKiiteColors
    KiitePaletteHolder.current = colors
    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.accent, onPrimary = colors.accentOn,
            background = colors.background, onBackground = colors.textPrimary,
            surface = colors.card, onSurface = colors.textPrimary,
            surfaceVariant = colors.cardAlt, onSurfaceVariant = colors.textSecondary,
            error = colors.danger,
        )
    } else {
        lightColorScheme(
            primary = colors.accent, onPrimary = colors.accentOn,
            background = colors.background, onBackground = colors.textPrimary,
            surface = colors.card, onSurface = colors.textPrimary,
            surfaceVariant = colors.cardAlt, onSurfaceVariant = colors.textSecondary,
            error = colors.danger,
        )
    }
    CompositionLocalProvider(LocalKiiteColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

val kiiteColors: KiiteColors @Composable get() = LocalKiiteColors.current

@Composable
fun KCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = kiiteColors
    Card(
        modifier = modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(Radius.card),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = c.card, contentColor = c.textPrimary),
        content = content,
    )
}

/** KGL 无边框次级按钮：cardAlt 底色区分层次，替代带描边的 OutlinedButton。 */
@Composable
fun KSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        border = null,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = kiiteColors.cardAlt, contentColor = kiiteColors.textPrimary),
        content = content,
    )
}

@Composable
fun KSectionTitle(title: String, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = KiiteType.titleMedium, color = kiiteColors.textPrimary)
        trailing?.invoke()
    }
}

@Composable
fun KEmptyState(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(message, style = KiiteType.body, color = kiiteColors.textSecondary)
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text(actionLabel) }
        }
    }
}

@Composable
fun KTag(text: String, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    val c = kiiteColors
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.chip))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .semantics { contentDescription = "标签 $text" },
        color = if (selected) c.accent else c.accentSoft,
        shape = RoundedCornerShape(Radius.chip),
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
            style = KiiteType.caption,
            color = if (selected) c.accentOn else c.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun KDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String? = null,
    onConfirm: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    dismissLabel: String = "关闭",
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(max = KiiteDim.dialogWidth).heightIn(max = KiiteDim.dialogMaxHeight),
            shape = RoundedCornerShape(Radius.dialog),
            color = kiiteColors.card,
            contentColor = kiiteColors.textPrimary,
        ) {
            Column(
                modifier = Modifier.padding(Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text(title, style = KiiteType.titleLarge)
                Column(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    content()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) {
                        Text(dismissLabel)
                    }
                    if (confirmLabel != null && onConfirm != null) {
                        Spacer(Modifier.width(Spacing.sm))
                        Button(
                            onClick = onConfirm,
                            enabled = confirmEnabled,
                            modifier = Modifier.heightIn(min = KiiteDim.touchTarget),
                            colors = ButtonDefaults.buttonColors(containerColor = kiiteColors.accent, contentColor = kiiteColors.accentOn),
                        ) { Text(confirmLabel) }
                    }
                }
            }
        }
    }
}

@Composable
fun KLoading(text: String = "正在加载…") {
    Row(
        modifier = Modifier.padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(KiiteDim.iconMd))
        Text(text, color = kiiteColors.textSecondary)
    }
}

private object CoverCache {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 96
    }

    @Synchronized
    fun get(key: String): ImageBitmap? = cache[key]

    @Synchronized
    fun put(key: String, bmp: ImageBitmap) {
        cache[key] = bmp
    }
}

@Composable
fun WorkCover(services: AppServices, work: WorkSummary, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val rootId = work.rootId
    val rel = work.coverRel
    val rev = work.updatedAtMs
    val bmp by produceState<ImageBitmap?>(null, rootId, rel, rev) {
        if (rel == null) return@produceState
        val key = "$rootId|$rel"
        CoverCache.get(key)?.let { value = it; return@produceState }
        value = withContext(Dispatchers.IO) {
            runCatching {
                val f = services.coverFile(rootId, rel) ?: return@runCatching null
                if (!f.isFile || f.length() > 40L * 1024 * 1024) return@runCatching null
                val decoded = Image.makeFromEncoded(f.readBytes()).toComposeImageBitmap()
                CoverCache.put(key, decoded)
                decoded
            }.getOrNull()
        }
    }
    val current = bmp
    if (current != null) {
        Image(
            bitmap = current,
            contentDescription = "${work.title} 封面",
            modifier = modifier,
            contentScale = contentScale,
        )
    } else {
        Box(
            modifier = modifier.background(kiiteColors.cardAlt, RoundedCornerShape(Radius.card)),
            contentAlignment = Alignment.Center,
        ) {
            Text(work.code ?: "Kiite", style = KiiteType.caption, color = kiiteColors.textSecondary)
        }
    }
}
