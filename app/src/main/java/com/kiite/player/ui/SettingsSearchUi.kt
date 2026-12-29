package com.kiite.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import com.kiite.player.ui.theme.Radius
import kotlinx.coroutines.delay

/** 设置搜索跳转后的定位焦点：anchor 为目标行，token 每次跳转递增以重新触发滚动与高亮。 */
data class SettingsSearchFocus(val anchor: String?, val token: Int)

val LocalSettingsSearchFocus = compositionLocalOf<SettingsSearchFocus?> { null }

/**
 * 设置搜索目标包装：命中时把目标行滚动到可视区并短暂高亮。
 * 普通浏览（无搜索焦点）时完全透明，不改变原有布局。
 */
@Composable
fun SettingsSearchTarget(
    anchor: String,
    modifier: Modifier = Modifier,
    shape: Shape = asmrShape(Radius.lg),
    content: @Composable () -> Unit,
) {
    val focus = LocalSettingsSearchFocus.current
    val active = focus != null && focus.anchor == anchor
    var lit by remember(anchor) { mutableStateOf(false) }
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(focus?.token, active) {
        if (active) {
            delay(120)
            runCatching { requester.bringIntoView() }
            lit = true
            delay(1600)
            lit = false
        } else {
            lit = false
        }
    }
    Box(
        modifier
            .bringIntoViewRequester(requester)
            .then(
                if (lit) {
                    Modifier
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}
