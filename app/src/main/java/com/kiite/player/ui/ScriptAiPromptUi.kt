@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.kiite.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.ai.translate.AiLanguages
import com.kiite.player.data.ai.AiSubtitleDoc
import com.kiite.player.domain.ScriptUi
import com.kiite.player.domain.ai.AiTaskStatus
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SecondaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

/**
 * 播放页台本框里的 AI 提示（无台本 / 无中文台本）：
 * - 没有台本时给出「AI 生成字幕」「选择已有台本」以及跳转「字幕与 AI」设置；
 * - 有台本但没有中文时给出「翻译为<目标语言>」「查看中文译文」以及跳转「字幕与 AI」设置。
 */

/** 文本是否看起来已经是中文（含汉字且不含假名，拉丁字母少于汉字）。 */
internal fun looksLikeChinese(text: String): Boolean {
    val t = text.trim()
    if (t.isEmpty()) return false
    var han = 0
    var kana = 0
    var latin = 0
    for (ch in t) {
        when {
            ch in '\u3040'..'\u30FF' -> kana++
            ch in '\u4E00'..'\u9FFF' -> han++
            ch in 'A'..'Z' || ch in 'a'..'z' -> latin++
        }
    }
    return han > 0 && kana == 0 && latin < han
}

/** 台本框空态（本地曲目、没有任何台本 / 仅有纯文本也算有台本不走这里）。 */
@Composable
internal fun ScriptNoScriptAiActions(
    vm: MainViewModel,
    aiTask: AiTaskStatus,
    onPickScript: () -> Unit,
) {
    val canGen = vm.aiCanGenerate()
    if (aiTask.running) {
        Text(
            "AI · " + aiTask.stageLabel + " · " + aiTask.title + (aiTask.percent?.let { " · $it%" } ?: ""),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.xs))
        TextAction(text = "取消任务", onClick = { vm.aiCancelTask() })
        Spacer(Modifier.height(Spacing.sm))
    }
    PrimaryAction(
        text = "AI 生成字幕",
        onClick = { vm.aiGenerateForCurrent() },
        enabled = !aiTask.running,
    )
    Spacer(Modifier.height(Spacing.sm))
    SecondaryAction(text = "选择已有台本", onClick = onPickScript)
    Spacer(Modifier.height(Spacing.sm))
    Text(
        if (canGen) {
            "AI 会在本机识别语音并生成带时间轴的字幕（音频不上传云端），也可先到「字幕与 AI」调整语言和翻译后端。"
        } else {
            "首次使用需要语音识别模型与 VAD 组件（约 240 MB）：可到「字幕与 AI」里下载或导入模型文件。"
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(Spacing.xs))
    TextAction(text = "前往「字幕与 AI」设置", onClick = { vm.requestOpenAiSettings() })
}

/**
 * 全屏播放页（大封面）台本预览卡的空态 AI 入口：
 * 预览卡高度有限，只放一行「AI 生成字幕」+「字幕与 AI 设置」，缺模型时给一行提示。
 */
@Composable
internal fun ScriptCompactAiActions(vm: MainViewModel, aiTask: AiTaskStatus) {
    val canGen = vm.aiCanGenerate()
    val scheme = MaterialTheme.colorScheme
    if (aiTask.running) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "AI · " + aiTask.stageLabel + " · " + aiTask.title + (aiTask.percent?.let { " · $it%" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(Spacing.xs))
            TextAction(text = "取消任务", onClick = { vm.aiCancelTask() })
        }
    } else {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction(text = "AI 生成字幕", onClick = { vm.aiGenerateForCurrent() })
            Spacer(Modifier.width(Spacing.xs))
            TextAction(text = "字幕与 AI 设置", onClick = { vm.requestOpenAiSettings() })
        }
    }
    if (!canGen && !aiTask.running) {
        Text(
            "首次使用需先下载语音识别模型与 VAD 组件（约 240 MB）",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * 台本框内有台本但没有中文时的横幅提示：
 * 已有中文 AI 译文 → 「查看中文译文」；否则按情况给出「翻译为<目标语言>」或「AI 生成字幕」，
 * 并始终提供跳转「字幕与 AI 设置」的入口。
 */
@Composable
internal fun ScriptNoChinesePrompt(
    vm: MainViewModel,
    script: ScriptUi,
    aiDoc: AiSubtitleDoc?,
    aiTask: AiTaskStatus,
) {
    val parsed = script.parsed ?: return
    if (parsed.isEmpty) return
    val isAiScript = script.attachment?.scriptPath?.startsWith("ai://") == true
    val hasChinese = if (isAiScript) aiDoc?.hasTranslation == true else looksLikeChinese(parsed.plainText)
    if (hasChinese) return

    val settings by vm.settings.collectAsStateWithLifecycle()
    val target = AiLanguages.displayName(settings.aiTranslateTargetLang)
    val hasAiTranslation = aiDoc?.hasTranslation == true
    val timedCount = parsed.timedLines.size

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
            .clip(asmrShape(Radius.sm))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(Spacing.sm),
    ) {
        Text(
            when {
                hasAiTranslation -> "已有中文译文"
                isAiScript -> "AI 字幕还没有中文译文"
                else -> "当前台本没有中文译文"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            when {
                hasAiTranslation -> "点下方按钮切到中文 AI 译文（双语显示）。"
                isAiScript -> "用 AI 把这份字幕翻译为" + target + "（本地模型不上传文本到云端）。"
                timedCount > 0 -> "用 AI 把当前台本翻译为" + target + "（保留原文时间轴与逐句校准）。"
                else -> "当前是纯文本台本，可用「AI 生成字幕」生成带时间轴的中文字幕。"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (aiTask.running) {
            Text(
                "AI · " + aiTask.stageLabel + " · " + aiTask.title + (aiTask.percent?.let { " · $it%" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = Spacing.xxs),
            )
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(top = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.Center,
        ) {
            when {
                hasAiTranslation -> PrimaryAction(
                    text = "查看中文译文",
                    onClick = { vm.aiShowChineseTranslation() },
                )
                isAiScript -> PrimaryAction(
                    text = "翻译为" + target,
                    onClick = { vm.aiTranslateCurrentDoc(onlyFailed = false) },
                    enabled = !aiTask.running,
                )
                timedCount > 0 -> PrimaryAction(
                    text = "翻译为" + target,
                    onClick = { vm.aiTranslateExistingScript() },
                    enabled = !aiTask.running,
                )
                else -> PrimaryAction(
                    text = "AI 生成字幕",
                    onClick = { vm.aiGenerateForCurrent() },
                    enabled = !aiTask.running,
                )
            }
            if (aiTask.running) {
                TextAction(text = "取消任务", onClick = { vm.aiCancelTask() })
            }
            TextAction(text = "字幕与 AI 设置", onClick = { vm.requestOpenAiSettings() })
        }
        if (!vm.aiCanGenerate() && !aiTask.running && !hasAiTranslation) {
            Text(
                "还没下载语音识别模型 / VAD 组件？可在「字幕与 AI」里下载或导入。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xxs),
            )
        }
    }
}
