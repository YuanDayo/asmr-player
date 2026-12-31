package com.kiite.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.kiite.desktop.bootstrap.AppServices
import com.kiite.desktop.data.BookmarkItem
import com.kiite.player.core.ReadingPosition
import com.kiite.player.core.ReadingState
import com.kiite.desktop.script.ScriptContentView
import com.kiite.desktop.app.FileDialogs
import com.kiite.desktop.app.formatMs
import com.kiite.desktop.ui.theme.KEmptyState
import com.kiite.desktop.ui.theme.KLoading
import com.kiite.desktop.ui.theme.KTag
import com.kiite.desktop.ui.theme.KSecondaryButton
import com.kiite.desktop.ui.theme.KiiteDim
import com.kiite.desktop.ui.theme.KiiteType
import com.kiite.desktop.ui.theme.Radius
import com.kiite.desktop.ui.theme.Spacing
import com.kiite.desktop.ui.theme.kiiteColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 台本侧栏 / 独立阅读面板：
 * - 支持 8 种格式 + 内嵌歌词切换、手动指定与清除；
 * - 逐句高亮、点句跳转、阅读位置恢复、整体/单句/区间校准；
 * - 书签创建/跳转/删除，历史版本书签只展示摘录不跳行。
 */
@Composable
fun ScriptPanel(
    services: AppServices,
    trackId: String,
    positionMs: Long,
    isCurrentTrack: Boolean,
    onSeekLine: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val trackSummary = remember(trackId) { services.mappers.mapTrackById(trackId) }
    var reloadKey by remember(trackId) { mutableIntStateOf(0) }
    var selectedScriptId by remember(trackId) { mutableStateOf<String?>(null) }
    var fromEmbedded by remember(trackId) { mutableStateOf(false) }
    var view by remember(trackId) { mutableStateOf<ScriptContentView?>(null) }
    var error by remember(trackId) { mutableStateOf<String?>(null) }
    var loading by remember(trackId) { mutableStateOf(true) }
    var followPlayback by remember(trackId) { mutableStateOf(true) }
    var calibrateMode by remember(trackId) { mutableStateOf(false) }
    var selectedLine by remember(trackId) { mutableIntStateOf(0) }
    var showBookmarks by remember(trackId) { mutableStateOf(false) }
    var bookmarks by remember(trackId) { mutableStateOf<List<BookmarkItem>>(emptyList()) }
    var bookmarkNote by remember(trackId) { mutableStateOf("") }
    var notice by remember(trackId) { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val plainScroll = rememberScrollState()

    fun refreshBookmarks(v: ScriptContentView?) {
        if (v == null) return
        scope.launch(Dispatchers.IO) {
            bookmarks = services.scriptService.listBookmarks(trackId, v.scriptId)
        }
    }

    LaunchedEffect(trackId, selectedScriptId, fromEmbedded, reloadKey) {
        loading = true
        val res = withContext(Dispatchers.IO) {
            services.scriptService.loadScriptForTrack(trackId, selectedScriptId, fromEmbedded)
        }
        res.onSuccess {
            view = it
            error = null
            refreshBookmarks(it)
            val restored = withContext(Dispatchers.IO) {
                if (it.parsed.isTimed) services.scriptService.loadTimedReadingPosition(trackId, it.scriptId, it.lines)
                else services.scriptService.loadPlainReadingPosition(trackId, it.scriptId, it.parsed.plainText)
            }
            if (restored != null) {
                if (it.parsed.isTimed) {
                    listState.scrollToItem(restored.lineIndex.coerceIn(0, (it.lines.size - 1).coerceAtLeast(0)))
                    followPlayback = false
                } else {
                    plainScroll.scrollTo((restored.ratio * plainScroll.maxValue).toInt().coerceAtLeast(0))
                }
            }
        }.onFailure {
            view = null
            error = it.message ?: "台本加载失败"
        }
        loading = false
    }

    // 纯文本阅读位置持久化（按内容指纹校验）
    LaunchedEffect(view?.scriptId, view?.fromEmbedded) {
        val v = view ?: return@LaunchedEffect
        if (v.parsed.isTimed) return@LaunchedEffect
        snapshotFlow { plainScroll.value to plainScroll.maxValue }.collectLatest { (value, max) ->
            kotlinx.coroutines.delay(800)
            val ratio = if (max > 0) (value.toFloat() / max).coerceIn(0f, 1f) else 0f
            withContext(Dispatchers.IO) {
                services.scriptService.saveReadingPosition(
                    trackId, v.scriptId,
                    ReadingPosition(
                        key = trackId + "\u0000" + v.scriptId,
                        fingerprint = ReadingState.fingerprintPlain(v.parsed.plainText),
                        lineCount = v.parsed.plainText.length,
                        ratio = ratio,
                        manual = true,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    val activeIndex = if (isCurrentTrack && view?.parsed?.isTimed == true) {
        services.scriptService.activeLineIndex(view!!.lines, positionMs)
    } else -1

    LaunchedEffect(activeIndex, followPlayback, isCurrentTrack) {
        if (activeIndex >= 0 && followPlayback && !showBookmarks) {
            listState.animateScrollToItem(activeIndex.coerceAtLeast(0))
        }
    }

    val c = kiiteColors
    Column(modifier = modifier.semantics { contentDescription = "台本阅读与跟读面板" }, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Text("台本", style = KiiteType.titleMedium)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showBookmarks = !showBookmarks }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) {
                Text(if (showBookmarks) "返回台本" else "书签 (${bookmarks.size})")
            }
        }

        // 台本候选与内嵌歌词切换
        Row(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            val scripts = trackSummary?.scripts.orEmpty()
            scripts.take(12).forEach { s ->
                KTag(
                    text = (if (s.isEmbedded) "内嵌" else s.format) + if (s.manual) "·手动" else if (s.ambiguous) "·歧义" else "",
                    selected = !fromEmbedded && (selectedScriptId == s.scriptId || (selectedScriptId == null && view?.scriptId == s.scriptId)),
                    onClick = { fromEmbedded = false; selectedScriptId = s.scriptId; reloadKey++ },
                )
            }
            if (trackSummary?.hasEmbeddedLyrics == true) {
                KTag("内嵌歌词", selected = fromEmbedded, onClick = { fromEmbedded = true; selectedScriptId = null; reloadKey++ })
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            KSecondaryButton(
                onClick = {
                    val f = FileDialogs.pickFile("选择台本文件（txt/md/lrc/srt/vtt/ass/docx/pdf）", listOf("txt", "md", "lrc", "srt", "vtt", "ass", "docx", "pdf"), services.rootAbsForDialog())
                    if (f != null) {
                        val rel = services.relPathInsideRoot(f)
                        if (rel == null) {
                            notice = "台本文件需位于当前曲库根目录内，请先复制到曲库内再指定"
                        } else {
                            val res = services.scriptService.setManualScript(trackId, rel)
                            res.onSuccess {
                                fromEmbedded = false
                                selectedScriptId = it
                                reloadKey++
                                notice = "已手动指定台本"
                            }.onFailure { notice = it.message ?: "指定失败" }
                        }
                    }
                },
                modifier = Modifier.heightIn(min = KiiteDim.touchTarget),
            ) { Text("手动指定") }

            if (trackSummary?.scripts?.any { it.manual } == true || services.scriptService.manualScriptRel(trackId) != null) {
                TextButton(onClick = {
                    services.scriptService.clearManualScript(trackId)
                    fromEmbedded = false; selectedScriptId = null; reloadKey++
                    notice = "已清除手动指定"
                }) { Text("清除手动指定") }
            }
            notice?.let { Text(it, style = KiiteType.caption, color = c.textSecondary, modifier = Modifier.weight(1f)) }
        }

        if (loading) {
            KLoading("正在解析台本…")
            return@Column
        }
        if (showBookmarks) {
            BookmarkList(
                bookmarks = bookmarks,
                view = view,
                activeLine = activeIndex,
                positionMs = positionMs,
                noteText = bookmarkNote,
                onNoteChange = { bookmarkNote = it },
                onAdd = {
                    val v = view ?: return@BookmarkList
                    if (activeIndex < 0 || !v.parsed.isTimed) {
                        notice = "纯文本台本请在目标段落添加书签（点击段落）"
                    } else {
                        val line = v.lines[activeIndex]
                        runCatching {
                            services.scriptService.addBookmark(
                                trackId, v.scriptId, activeIndex, line.startMs, line.text,
                                prevText = v.lines.getOrNull(activeIndex - 1)?.text.orEmpty(),
                                nextText = v.lines.getOrNull(activeIndex + 1)?.text.orEmpty(),
                                note = bookmarkNote,
                            )
                            bookmarkNote = ""
                            refreshBookmarks(v)
                        }.onFailure { notice = it.message }
                    }
                },
                onJump = { bm ->
                    val jumpLine = services.scriptService.bookmarkJumpLine(bm, view?.lines?.size ?: 0)
                    if (jumpLine != null) {
                        view?.lines?.getOrNull(jumpLine)?.let { onSeekLine(it.startMs) }
                    }
                },
                onDelete = { bm ->
                    services.scriptService.deleteBookmark(bm.bookmarkId)
                    refreshBookmarks(view)
                },
            )
            return@Column
        }

        val v = view
        if (v == null) {
            KEmptyState(error ?: "暂无台本，可手动指定当前曲库内的台本文件")
            return@Column
        }

        v.parsed.warning?.let {
            Text(it, style = KiiteType.caption, color = c.warningText, modifier = Modifier.background(c.warningBg).padding(Spacing.sm))
        }

        if (v.parsed.isTimed) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Checkbox(checked = followPlayback, onCheckedChange = { followPlayback = it })
                Text("跟随播放", style = KiiteType.caption)
                Spacer(Modifier.width(Spacing.sm))
                Checkbox(checked = calibrateMode, onCheckedChange = { calibrateMode = it })
                Text("校准选句", style = KiiteType.caption)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    services.scriptService.resetCalibration(trackId, v.scriptId, v.parsed.timedLines.size)
                    reloadKey++
                }) { Text("重置校准") }
            }

            CalibrationBar(
                onOffset = { delta ->
                    val updated = services.scriptService.shiftOffset(trackId, v.scriptId, delta, v.parsed.timedLines)
                    reloadKey++
                    notice = "整体偏移已调整为 ${updated.offsetMs} ms"
                },
                onLineNudge = { isStart, delta ->
                    val idx = selectedLine.coerceIn(0, (v.parsed.timedLines.size - 1).coerceAtLeast(0))
                    if (isStart) services.scriptService.nudgeLineStart(trackId, v.scriptId, idx, delta, v.parsed.timedLines)
                    else services.scriptService.nudgeLineEnd(trackId, v.scriptId, idx, delta, v.parsed.timedLines)
                    reloadKey++
                },
                onRangeNudge = { from, to, delta ->
                    services.scriptService.shiftRange(trackId, v.scriptId, from, to, delta, v.parsed.timedLines)
                    reloadKey++
                },
                selectedLine = selectedLine.coerceIn(0, (v.parsed.timedLines.size - 1).coerceAtLeast(0)),
                activeIndex = activeIndex,
                onPickActiveAsStart = { if (activeIndex >= 0) selectedLine = activeIndex },
            )

            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f)) {
                itemsIndexed(v.lines, key = { idx, _ -> idx }) { idx, line ->
                    val highlighted = idx == activeIndex
                    val picked = calibrateMode && idx == selectedLine
                    val bg = when {
                        highlighted -> c.accentSoft
                        picked -> c.cardAlt
                        else -> c.card
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .padding(vertical = Spacing.xxs)
                            .background(bg, RoundedCornerShape(Radius.chip))
                            .clickable {
                                if (calibrateMode) selectedLine = idx else onSeekLine(line.startMs)
                            }
                            .padding(Spacing.md)
                            .semantics { contentDescription = "第 ${idx + 1} 句：${line.text}" },
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Text(formatMs(line.startMs), style = KiiteType.caption, color = if (highlighted) c.accent else c.textSecondary)
                        Text(line.text, style = KiiteType.body, color = if (highlighted) c.textPrimary else c.textSecondary, modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(plainScroll).padding(Spacing.md)) {
                if (v.parsed.plainText.isBlank()) Text("该文件没有可抽取的正文（扫描版 PDF 或无字内容）", color = c.textSecondary)
                else Text(v.parsed.plainText, style = KiiteType.body, color = c.textPrimary)
            }
        }
    }
}

@Composable
private fun CalibrationBar(
    onOffset: (Long) -> Unit,
    onLineNudge: (Boolean, Long) -> Unit,
    onRangeNudge: (Int, Int, Long) -> Unit,
    selectedLine: Int,
    activeIndex: Int,
    onPickActiveAsStart: () -> Unit,
) {
    var showAdvanced by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Text("整体", style = KiiteType.caption)
            TextButton(onClick = { onOffset(-500) }) { Text("-0.5s") }
            TextButton(onClick = { onOffset(500) }) { Text("+0.5s") }
            TextButton(onClick = { showAdvanced = !showAdvanced }) { Text(if (showAdvanced) "收起" else "更多") }
        }
        if (showAdvanced) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                Text("第 ${selectedLine + 1} 句", style = KiiteType.caption)
                TextButton(onClick = { onLineNudge(true, -100) }) { Text("始-") }
                TextButton(onClick = { onLineNudge(true, 100) }) { Text("始+") }
                TextButton(onClick = { onLineNudge(false, -100) }) { Text("末-") }
                TextButton(onClick = { onLineNudge(false, 100) }) { Text("末+") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onPickActiveAsStart) { Text("区间起点=当前句") }
                TextButton(onClick = { onRangeNudge(selectedLine, if (activeIndex >= selectedLine) activeIndex else selectedLine, 500) }) { Text("区间+0.5s") }
                TextButton(onClick = { onRangeNudge(selectedLine, if (activeIndex >= selectedLine) activeIndex else selectedLine, -500) }) { Text("区间-0.5s") }
            }
        }
    }
}

@Composable
private fun BookmarkList(
    bookmarks: List<BookmarkItem>,
    view: ScriptContentView?,
    activeLine: Int,
    positionMs: Long,
    noteText: String,
    onNoteChange: (String) -> Unit,
    onAdd: () -> Unit,
    onJump: (BookmarkItem) -> Unit,
    onDelete: (BookmarkItem) -> Unit,
) {
    OutlinedTextField(
        value = noteText, onValueChange = onNoteChange,
        modifier = Modifier.fillMaxWidth(), label = { Text("书签备注（可选）") }, singleLine = true,
    )
    Button(onClick = onAdd, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text("在当前播放句添加书签") }
    if (bookmarks.isEmpty()) KEmptyState("暂无书签")
    LazyColumn(modifier = Modifier.heightIn(max = KiiteDim.dialogMaxHeight), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        items(bookmarks.size) { idx ->
            val bm = bookmarks[idx]
            Column(modifier = Modifier.fillMaxWidth().background(kiiteColors.cardAlt, RoundedCornerShape(Radius.chip)).padding(Spacing.md)) {
                Text(bm.excerpt, style = KiiteType.bodyStrong, maxLines = 3)
                if (bm.note.isNotBlank()) Text(bm.note, style = KiiteType.caption, color = kiiteColors.textSecondary)
                if (bm.historicalScript) {
                    Text("历史版本台本书签（不直接跳行）", style = KiiteType.caption, color = kiiteColors.warningText)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    if (!bm.historicalScript) TextButton(onClick = { onJump(bm) }) { Text("跳转") }
                    TextButton(onClick = { onDelete(bm) }) { Text("删除") }
                }
            }
        }
    }
}
