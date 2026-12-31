package com.kiite.desktop.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import com.kiite.desktop.app.AppState
import com.kiite.desktop.app.WorkFilterState
import com.kiite.desktop.app.FileDialogs
import com.kiite.desktop.app.formatMs
import com.kiite.desktop.data.LibraryQuery
import com.kiite.desktop.data.SmartFilter
import com.kiite.desktop.data.TrackSummary
import com.kiite.desktop.data.WorkSummary
import com.kiite.desktop.organize.BatchOperation
import com.kiite.desktop.organize.RecycleDeletePreview
import com.kiite.desktop.ui.ScriptPanel
import com.kiite.desktop.ui.theme.KCard
import com.kiite.desktop.ui.theme.KEmptyState
import com.kiite.desktop.ui.theme.KDialog
import com.kiite.desktop.ui.theme.KSectionTitle
import com.kiite.desktop.ui.theme.KTag
import com.kiite.desktop.ui.theme.KSecondaryButton
import com.kiite.desktop.ui.theme.KiiteDim
import com.kiite.desktop.ui.theme.KiiteType
import com.kiite.desktop.ui.theme.Radius
import com.kiite.desktop.ui.theme.Spacing
import com.kiite.desktop.ui.theme.kiiteColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image

private val AUDIO_EXTS = setOf("mp3", "flac", "m4a", "wav", "ogg", "opus", "ape", "aac", "wma", "aiff", "alac", "mka")
private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "avi", "mov", "wmv", "flv", "ts", "m4v")

fun TrackSummary.isVideoTrack(): Boolean = ext.lowercase() in VIDEO_EXTS

@Composable
fun HomePage(app: AppState, onSelectTrack: (TrackSummary, List<TrackSummary>) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        val stats = app.services.player.listeningStats()
        Text("首页", style = KiiteType.titleLarge)
        KCard(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.padding(Spacing.lg).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatCell("今日收听", formatMs(stats.todayMs))
                StatCell("本周收听", formatMs(stats.weekMs))
                StatCell("累计收听", formatMs(stats.totalMs))
                StatCell("活跃天数", "${stats.activeDays} 天")
            }
        }

        if (app.rootStatus.rootId == null) {
            KCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Text("欢迎使用 Kiite", style = KiiteType.titleMedium)
                    Text("选择已解压好的作品所在文件夹作为曲库根目录。源文件保持只读，压缩包请先在应用外解压。", color = kiiteColors.textSecondary)
                    Button(onClick = { app.requestChooseRoot(isRebind = false) }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) {
                        Text("选择曲库根目录")
                    }
                }
            }
        }

        KSectionTitle("继续收听", trailing = { TextButton(onClick = { app.nav = com.kiite.desktop.app.NavDestination.LIBRARY }) { Text("查看曲库") } })
        if (app.history.isEmpty()) {
            KCard(modifier = Modifier.fillMaxWidth()) { KEmptyState("还没有播放历史，从曲库选择作品开始收听") }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                app.history.take(6).forEach { h ->
                    KCard(modifier = Modifier.fillMaxWidth(), onClick = { app.playHistoryTrack(h.trackId) }) {
                        Row(modifier = Modifier.padding(Spacing.md).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(h.title, style = KiiteType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("上次进度 ${formatMs(h.positionMs)} / ${formatMs(h.durationMs)}", style = KiiteType.caption, color = kiiteColors.textSecondary)
                            }
                            TextButton(onClick = { app.playHistoryTrack(h.trackId) }) { Text("继续播放") }
                        }
                    }
                }
            }
        }

        KSectionTitle("最近添加")
        if (app.recentWorks.isEmpty()) {
            Text("曲库为空", color = kiiteColors.textSecondary)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                app.recentWorks.take(6).forEach { w ->
                    WorkListRow(app, w)
                }
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    Column {
        Text(value, style = KiiteType.titleMedium, color = kiiteColors.textPrimary)
        Text(label, style = KiiteType.caption, color = kiiteColors.textSecondary)
    }
}

@Composable
private fun WorkListRow(app: AppState, w: WorkSummary, onToggleSelect: (() -> Unit)? = null) {
    KCard(modifier = Modifier.fillMaxWidth(), onClick = { app.loadDetail(w.instanceId) }) {
        Row(modifier = Modifier.padding(Spacing.md).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            if (app.selectionMode) {
                Checkbox(checked = w.instanceId in app.selectedIds, onCheckedChange = { onToggleSelect?.invoke() })
            }
            com.kiite.desktop.ui.theme.WorkCover(app.services, w, modifier = Modifier.size(KiiteDim.coverSm).clip(RoundedCornerShape(Radius.chip)))
            Column(modifier = Modifier.weight(1f)) {
                Text(w.title, style = KiiteType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(w.code, "${w.trackCount} 个曲目", if (w.hasScript) "有台本" else null).joinToString(" · "),
                    style = KiiteType.caption, color = kiiteColors.textSecondary,
                )
                if (w.tags.isNotEmpty()) Text(w.tags.take(4).joinToString("  "), style = KiiteType.caption, color = kiiteColors.accent, maxLines = 1)
            }
            if (w.rating > 0) Text("评分 ${w.rating}/5", style = KiiteType.caption, color = kiiteColors.textSecondary)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryPage(app: AppState, onOpenPlayerForTrack: (String) -> Unit) {
    val detail = app.detailWork
    if (detail != null) {
        WorkDetailView(app, detail, onOpenPlayerForTrack)
        DetailDialogs(app)
        return
    }

    Column(modifier = Modifier.fillMaxSize().padding(Spacing.xxl), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text("曲库", style = KiiteType.titleLarge)
            Spacer(Modifier.weight(1f))
            KSecondaryButton(onClick = { app.selectionMode = !app.selectionMode; if (!app.selectionMode) app.selectedIds = emptySet() }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) {
                Text(if (app.selectionMode) "退出多选" else "批量整理")
            }
            KSecondaryButton(onClick = { app.gridView = !app.gridView; app.services.settings.update { s -> s.copy(gridView = app.gridView) } }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) {
                Text(if (app.gridView) "切换列表视图" else "切换网格视图")
            }
            Button(onClick = { app.startScan(fullRescan = false) }, enabled = !app.isScanning, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) {
                Text(if (app.isScanning) "扫描中…" else "刷新曲库")
            }
        }

        app.scanStatusText?.let { Text(it, style = KiiteType.caption, color = kiiteColors.textSecondary) }

        // 智能集合与筛选栏
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            KTag("全部作品", selected = app.filter.activeCollectionId == null, onClick = { app.applyFilter(app.filter.copy(activeCollectionId = null)) })
            app.smartCollections.forEach { col ->
                KTag(col.name, selected = app.filter.activeCollectionId == col.collectionId, onClick = {
                    app.applyFilter(app.filter.copy(activeCollectionId = col.collectionId))
                })
            }
            KSecondaryButton(onClick = { app.smartDialogOpen = true }) { Text("保存当前筛选为集合") }
        }

        OutlinedTextField(
            value = app.filter.search,
            onValueChange = { app.applyFilter(app.filter.copy(search = it, activeCollectionId = null)) },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "搜索曲库标题编号简介" },
            label = { Text("搜索标题、编号、简介") },
            singleLine = true,
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            SortChip("默认顺序", LibraryQuery.SortOrder.NATURAL, app)
            SortChip("按标题", LibraryQuery.SortOrder.TITLE, app)
            SortChip("评分优先", LibraryQuery.SortOrder.RATING_DESC, app)
            SortChip("最近入库", LibraryQuery.SortOrder.RECENT_ADDED, app)
            SortChip("按编号", LibraryQuery.SortOrder.CODE, app)
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs), maxItemsInEachRow = 8) {
            FilterToggle("有编号", app.filter.hasCode) { app.applyFilter(app.filter.copy(hasCode = it)) }
            FilterToggle("有台本", app.filter.hasScript) { app.applyFilter(app.filter.copy(hasScript = it)) }
            FilterToggle("显示隐藏", app.filter.showHidden) { app.applyFilter(app.filter.copy(showHidden = it == true)) }
            FilterToggle("显示已移出", app.filter.showRemoved) { app.applyFilter(app.filter.copy(showRemoved = it == true)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("最低评分", style = KiiteType.caption)
                (0..5).forEach { r ->
                    TextButton(onClick = { app.applyFilter(app.filter.copy(minRating = if (r == 0) null else r)) }) {
                        Text(if (r == 0) "不限" else "$r")
                    }
                }
            }
        }

        if (app.allTags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                app.allTags.take(24).forEach { tag ->
                    KTag(tag, selected = app.filter.tag == tag, onClick = { app.applyFilter(app.filter.copy(tag = if (app.filter.tag == tag) null else tag, activeCollectionId = null)) })
                }
            }
        }

        if (app.selectionMode) {
            SelectionToolbar(app)
        }

        Text("共 ${app.works.size} 个作品", style = KiiteType.caption, color = kiiteColors.textSecondary)

        if (app.works.isEmpty()) {
            KEmptyState("没有匹配的作品。可调整筛选条件，或选择曲库根目录后开始扫描。") { app.requestChooseRoot(false) }
        } else if (app.gridView) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = KiiteDim.cardMinWidth),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                modifier = Modifier.weight(1f),
            ) {
                items(app.works, key = { it.instanceId }) { w ->
                    KCard(onClick = { if (app.selectionMode) toggleSelection(app, w.instanceId) else app.loadDetail(w.instanceId) }) {
                        Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Box(modifier = Modifier.fillMaxWidth().height(KiiteDim.cardImageHeight)) {
                                com.kiite.desktop.ui.theme.WorkCover(app.services, w, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                if (app.selectionMode && w.instanceId in app.selectedIds) {
                                    Text("已选中", modifier = Modifier.align(Alignment.TopEnd).background(kiiteColors.accent).padding(Spacing.xs))
                                }
                            }
                            Text(w.title, style = KiiteType.bodyStrong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(w.code, "${w.trackCount} 曲目").joinToString(" · "), style = KiiteType.caption, color = kiiteColors.textSecondary)
                        }
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items(app.works, key = { it.instanceId }) { w ->
                    WorkListRow(app, w) { toggleSelection(app, w.instanceId) }
                }
            }
        }
    }

    if (app.smartDialogOpen) {
        SmartCollectionDialog(app)
    }
    app.batchPreview?.let { p ->
        BatchPreviewDialog(app, p)
    }
    app.batchResult?.let { res ->
        KDialog(title = "批量操作结果", onDismiss = { app.clearBatch() }) {
            Text("共 ${res.total} 项：成功 ${res.successCount} 项，失败 ${res.failureCount} 项")
            LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                items(res.items) { item ->
                    Text("${if (item.success) "成功" else "失败"}｜${item.title}｜${item.message}", style = KiiteType.caption, color = if (item.success) kiiteColors.textPrimary else kiiteColors.danger)
                }
            }
        }
    }
}

private fun toggleSelection(app: AppState, id: String) {
    app.selectedIds = if (id in app.selectedIds) app.selectedIds - id else app.selectedIds + id
}

@Composable
private fun SortChip(label: String, order: LibraryQuery.SortOrder, app: AppState) {
    KTag(label, selected = app.filter.sortBy == order, onClick = { app.applyFilter(app.filter.copy(sortBy = order)) })
}

@Composable
private fun FilterToggle(label: String, value: Boolean?, onChange: (Boolean?) -> Unit) {
    KTag(if (value == true) "✓ $label" else label, selected = value == true, onClick = { onChange(if (value == true) null else true) })
}

@Composable
private fun SelectionToolbar(app: AppState) {
    var opDialog by remember { mutableStateOf<String?>(null) }
    var textInput by remember { mutableStateOf("") }
    var ratingInput by remember { mutableStateOf(5) }

    Column(modifier = Modifier.fillMaxWidth().background(kiiteColors.card, RoundedCornerShape(Radius.card)).padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("已选 ${app.selectedIds.size} 项（仅限白名单整理，不支持批量文件删除）", style = KiiteType.caption)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { app.selectedIds = app.works.map { it.instanceId }.toSet() }) { Text("全选当前列表") }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            KSecondaryButton(onClick = { opDialog = "addTags" }) { Text("加标签") }
            KSecondaryButton(onClick = { opDialog = "removeTags" }) { Text("减标签") }
            KSecondaryButton(onClick = { opDialog = "rating" }) { Text("设评分") }
            KSecondaryButton(onClick = { app.previewBatch(BatchOperation.SetHidden(true)) }) { Text("隐藏") }
            KSecondaryButton(onClick = { app.previewBatch(BatchOperation.SetHidden(false)) }) { Text("取消隐藏") }
            KSecondaryButton(onClick = { app.previewBatch(BatchOperation.MoveOutOfLibrary) }) { Text("移出曲库") }
            KSecondaryButton(onClick = { app.previewBatch(BatchOperation.RestoreToLibrary) }) { Text("恢复入库") }
        }
    }

    opDialog?.let { kind ->
        KDialog(
            title = when (kind) { "addTags" -> "批量加标签"; "removeTags" -> "批量减标签"; else -> "批量设评分" },
            onDismiss = { opDialog = null },
            confirmLabel = "预览",
            onConfirm = {
                val op: BatchOperation = when (kind) {
                    "addTags" -> BatchOperation.AddTags(textInput.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() })
                    "removeTags" -> BatchOperation.RemoveTags(textInput.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() })
                    else -> BatchOperation.SetRating(ratingInput)
                }
                opDialog = null
                app.previewBatch(op)
            },
        ) {
            if (kind == "rating") {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    (0..5).forEach { r -> KTag("$r 星", selected = ratingInput == r, onClick = { ratingInput = r }) }
                }
            } else {
                OutlinedTextField(value = textInput, onValueChange = { textInput = it }, label = { Text("多个标签用逗号分隔") }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun BatchPreviewDialog(app: AppState, p: com.kiite.desktop.organize.BatchPreview) {
    KDialog(title = "确认批量操作：${p.operationLabel}", onDismiss = { app.clearBatch() }, confirmLabel = "逐项执行", onConfirm = { app.executePreviewedBatch() }) {
        Text("将处理 ${p.targets.size} 个作品，跳过 ${p.skippedCount} 项。执行前已逐项核对，非原子回滚。")
        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
            items(p.targets) { w -> Text(w.title, style = KiiteType.caption) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartCollectionDialog(app: AppState) {
    var name by remember { mutableStateOf("") }
    var tagText by remember { mutableStateOf(app.filter.tag.orEmpty()) }
    var minRating by remember { mutableStateOf(app.filter.minRating) }
    var hasCode by remember { mutableStateOf(app.filter.hasCode) }
    var hasScript by remember { mutableStateOf(app.filter.hasScript) }
    var format by remember { mutableStateOf(app.filter.format) }
    var showHiddenOnly by remember { mutableStateOf(false) }
    val f = app.filter

    KDialog(
        title = "保存智能集合（AND 动态筛选）",
        onDismiss = { app.smartDialogOpen = false },
        confirmLabel = "保存",
        onConfirm = {
            val filter = SmartFilter(
                tags = tagText.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() },
                minRating = minRating,
                hasCode = hasCode,
                hasScript = hasScript,
                format = format,
                hidden = if (showHiddenOnly) true else null,
            )
            app.services.organizer.saveSmartCollection(name, filter)
                .onSuccess {
                    app.smartDialogOpen = false
                    app.smartCollections = app.services.organizer.listSmartCollections()
                    app.showNotice("智能集合已保存")
                }
                .onFailure { app.showNotice(it.message ?: "保存失败") }
        },
    ) {
        Text("条件之间为且（AND）关系；只保存筛选条件，随作品库自动更新。")
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("集合名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = tagText, onValueChange = { tagText = it }, label = { Text("包含标签（逗号分隔）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("最低评分：${minRating ?: "不限"}", style = KiiteType.caption)
            (0..5).forEach { r -> TextButton(onClick = { minRating = if (r == 0) null else r }) { Text(if (r == 0) "无" else "$r") } }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            FilterToggle("有编号", hasCode) { hasCode = it }
            FilterToggle("有台本", hasScript) { hasScript = it }
            FilterToggle("仅看隐藏作品", showHiddenOnly) { showHiddenOnly = it ?: false }
        }
        OutlinedTextField(value = format.orEmpty(), onValueChange = { format = it.ifBlank { null } }, label = { Text("音频格式（如 flac/mp3，可空）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (f.activeCollectionId != null) {
            TextButton(onClick = {
                app.services.organizer.deleteSmartCollection(f.activeCollectionId!!)
                app.smartCollections = app.services.organizer.listSmartCollections()
                app.applyFilter(app.filter.copy(activeCollectionId = null))
                app.smartDialogOpen = false
            }) { Text("删除当前选中的集合") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkDetailView(app: AppState, w: WorkSummary, onOpenPlayerForTrack: (String) -> Unit) {
    var tab by remember(w.instanceId) { mutableStateOf(0) }
    var showDeleteSecondConfirm by remember(w.instanceId) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(Spacing.xxl), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            KSecondaryButton(onClick = { app.clearDetail() }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text("返回曲库") }
            Text(w.title, style = KiiteType.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Button(onClick = { app.playTracks(app.detailTracks.filter { !it.missing }.map { it.trackId }, 0, true) }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text("播放全部") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            KTag("概览与整理", selected = tab == 0, onClick = { tab = 0 })
            KTag("曲目 (${app.detailTracks.size})", selected = tab == 1, onClick = { tab = 1 })
            KTag("作品图片", selected = tab == 2, onClick = { tab = 2 })
        }

        when (tab) {
            0 -> Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                    com.kiite.desktop.ui.theme.WorkCover(app.services, w, modifier = Modifier.size(KiiteDim.coverHero).clip(RoundedCornerShape(Radius.card)))
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.weight(1f)) {
                        if (w.code != null) Text("编号：${w.code}", style = KiiteType.body)
                        Text("物理相对目录：${w.relDir.ifBlank { "." }}", style = KiiteType.caption, color = kiiteColors.textSecondary)
                        Text("格式：${w.formats.joinToString(", ").ifBlank { "未知" }}｜曲目 ${w.trackCount}｜台本 ${w.scriptCount}", style = KiiteType.caption, color = kiiteColors.textSecondary)
                        if (w.hidden) KTag("已隐藏（不显示在默认列表）", selected = true)
                        if (w.removed) KTag("已移出曲库（源文件未改动）", selected = true)
                        Text("标签：" + if (w.tags.isEmpty()) "暂无" else w.tags.joinToString("、"), style = KiiteType.body)
                        Text("简介：" + w.intro.ifBlank { "暂无简介" }, style = KiiteType.body)
                    }
                }

                KCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text("评分与整理（只写应用数据库，不改源文件）", style = KiiteType.bodyStrong)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text("评分：${w.rating}/5")
                            (0..5).forEach { r ->
                                TextButton(onClick = { app.services.organizer.setRating(w.instanceId, r); app.loadDetail(w.instanceId, false); app.refreshAll() }) { Text("$r") }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            KSecondaryButton(onClick = { app.metadataEditWork = w }) { Text("编辑标题/简介/标签") }
                            KSecondaryButton(onClick = { app.services.organizer.setHidden(w.instanceId, !w.hidden); app.loadDetail(w.instanceId, false); app.refreshAll() }) { Text(if (w.hidden) "取消隐藏" else "隐藏作品") }
                            if (w.removed) {
                                KSecondaryButton(onClick = { app.services.organizer.restoreToLibrary(w.instanceId); app.loadDetail(w.instanceId, false); app.refreshAll() }) { Text("恢复入库") }
                            } else {
                                KSecondaryButton(onClick = { app.services.organizer.moveOutOfLibrary(w.instanceId); app.loadDetail(w.instanceId, false); app.refreshAll() }) { Text("移出曲库") }
                            }
                        }
                    }
                }

                KCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text("本地文件", style = KiiteType.bodyStrong)
                        Text("仅将本作品目录移入 Windows 回收站，需要二次确认；网络共享等无回收站位置会拒绝执行。", style = KiiteType.caption, color = kiiteColors.textSecondary)
                        KSecondaryButton(onClick = { app.requestRecycleDelete(w.instanceId) }) {
                            Text("删除作品到回收站…", color = kiiteColors.danger)
                        }
                    }
                }
            }

            1 -> {
                if (app.detailTracks.isEmpty()) {
                    KEmptyState("该作品暂无已索引曲目")
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        itemsIndexed(app.detailTracks, key = { _, t -> t.trackId }) { index, t ->
                            TrackRow(app, w, t, index, onOpenPlayerForTrack)
                        }
                    }
                }
            }

            2 -> WorkImagesTab(app, w)
        }
    }

    if (app.metadataEditWork?.instanceId == w.instanceId) {
        MetadataDialog(app, w)
    }
    app.recyclePreview?.let { p ->
        RecycleDeleteDialog(app, p) {
            showDeleteSecondConfirm = false
        }
    }
}

@Composable
private fun TrackRow(app: AppState, w: WorkSummary, t: TrackSummary, index: Int, onOpenPlayerForTrack: (String) -> Unit) {
    KCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(Spacing.md).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${index + 1}. ${t.name}", style = KiiteType.bodyStrong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        t.ext.uppercase(),
                        t.durationMs?.let { formatMs(it) },
                        if (t.hasEmbeddedLyrics) "内嵌歌词" else null,
                        if (t.scripts.isNotEmpty()) "台本 ${t.scripts.size}" else null,
                        if (t.missing) "文件已失效" else null,
                        if (t.altRelPaths.isNotEmpty()) "有备用格式" else null,
                    ).joinToString(" · "),
                    style = KiiteType.caption,
                    color = if (t.missing) kiiteColors.danger else kiiteColors.textSecondary,
                )
            }
            if (t.missing) {
                KSecondaryButton(onClick = {
                    val f = FileDialogs.pickFile("重新定位曲目文件", listOf(t.ext), app.services.rootAbsForDialog())
                    if (f != null) {
                        app.services.library.relocateTrackManually(t.trackId, f.absolutePath)
                            .onSuccess { app.loadDetail(w.instanceId, false); app.refreshAll() }
                            .onFailure { app.showNotice(it.message ?: "重定位失败") }
                    }
                }) { Text("重定位") }
            } else {
                if (t.altRelPaths.isNotEmpty() && app.services.player.currentTrackId == t.trackId) {
                    KSecondaryButton(onClick = {
                        app.services.player.switchAlternativeFormat(t.altRelPaths.first())
                        app.showNotice("已切换备用格式")
                    }) { Text("切备用") }
                }
                Button(onClick = {
                    val ids = app.detailTracks.filter { !it.missing }.map { it.trackId }
                    val start = ids.indexOf(t.trackId).coerceAtLeast(0)
                    app.playTracks(ids, start, openPlayerPage = true)
                    onOpenPlayerForTrack(t.trackId)
                }, modifier = Modifier.heightIn(min = KiiteDim.touchTarget)) { Text("播放") }
            }
        }
    }
}

@Composable
private fun MetadataDialog(app: AppState, w: WorkSummary) {
    var title by remember(w.instanceId) { mutableStateOf(w.customTitle ?: w.title) }
    var intro by remember(w.instanceId) { mutableStateOf(w.intro) }
    var tags by remember(w.instanceId) { mutableStateOf(w.tags.joinToString(", ")) }
    KDialog(
        title = "编辑作品资料",
        onDismiss = { app.metadataEditWork = null },
        confirmLabel = "保存",
        onConfirm = {
            val tagList = tags.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() }
            app.services.organizer.updateWorkMetadata(
                w.instanceId, w.revision,
                customTitle = title.ifBlank { null },
                clearCustomTitle = title.isBlank(),
                intro = intro,
                tags = tagList,
            ).onSuccess {
                app.metadataEditWork = null
                app.loadDetail(w.instanceId, false)
                app.refreshAll()
            }.onFailure { app.showNotice(it.message ?: "保存失败") }
        },
    ) {
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("标题") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = intro, onValueChange = { intro = it }, label = { Text("简介") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = tags, onValueChange = { tags = it }, label = { Text("标签（逗号分隔）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("编辑冲突保护：若作品资料已被其他操作更新，会提示刷新后重试。", style = KiiteType.caption, color = kiiteColors.textSecondary)
    }
}

@Composable
private fun RecycleDeleteDialog(app: AppState, p: RecycleDeletePreview, onClosed: () -> Unit) {
    var stepTwo by remember(p.instanceId, p.revision) { mutableStateOf(false) }
    if (!stepTwo) {
        KDialog(
            title = "删除作品到回收站（第一次确认）",
            onDismiss = { app.recyclePreview = null; onClosed() },
            confirmLabel = "继续确认",
            confirmEnabled = p.canProceed,
            onConfirm = { stepTwo = true },
            dismissLabel = "取消",
        ) {
            Text("作品：${p.workTitle}")
            Text("相对目录：${p.relDir}")
            Text("文件总数：${p.fileCount}，总大小：${p.totalBytes / 1024} KiB")
            Text("非媒体/文档白名单外文件数量：${p.nonWhitelistFiles.size}")
            if (p.nonWhitelistFiles.isNotEmpty()) {
                LazyColumn(modifier = Modifier.heightIn(max = KiiteDim.coverSm)) {
                    items(p.nonWhitelistFiles.take(20)) { f -> Text(f.relPath, style = KiiteType.caption) }
                }
            }
            p.blockedReason?.let { Text(it, color = kiiteColors.danger) }
        }
    } else {
        KDialog(
            title = "最终确认：移入 Windows 回收站",
            onDismiss = { app.recyclePreview = null; onClosed() },
            confirmLabel = "确认移入回收站",
            confirmEnabled = !p.requiresExtraConfirmation || app.recycleExtraChecked,
            onConfirm = { app.confirmRecycleDelete(onClosed) },
            dismissLabel = "取消",
        ) {
            Text("此操作会将整个作品目录移入回收站（不提供永久删除）。回收站还原后可手动刷新曲库恢复索引。", color = kiiteColors.danger)
            if (p.requiresExtraConfirmation) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = app.recycleExtraChecked, onCheckedChange = { app.recycleExtraChecked = it })
                    Text("我已核对非白名单文件（共 ${p.nonWhitelistFiles.size} 个），知情确认")
                }
            }
        }
    }
}

@Composable
private fun WorkImagesTab(app: AppState, w: WorkSummary) {
    val images by produceState<List<Pair<String, java.io.File>>>(emptyList(), w.instanceId, w.updatedAtMs) {
        value = withContext(Dispatchers.IO) { app.services.listWorkImageFiles(w.rootId, w.instanceId) }
    }
    var viewerIndex by remember(w.instanceId) { mutableStateOf<Int?>(null) }

    if (images.isEmpty()) {
        KEmptyState("该作品目录中未找到图片")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text("共 ${images.size} 张图片（按文件名自然排序），点击可大图翻看", style = KiiteType.caption, color = kiiteColors.textSecondary)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = KiiteDim.coverMd),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            modifier = Modifier.weight(1f),
        ) {
            items(images.size) { idx ->
                val (rel, file) = images[idx]
                KCard(onClick = { viewerIndex = idx }) {
                    Column(modifier = Modifier.padding(Spacing.sm)) {
                        LocalImagePreview(file = { file }, keyStr = rel + file.lastModified(), modifier = Modifier.fillMaxWidth().height(KiiteDim.cardImageHeight))
                        Text(rel.substringAfterLast('/'), style = KiiteType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    viewerIndex?.let { idx ->
        val safeIdx = idx.coerceIn(0, (images.size - 1).coerceAtLeast(0))
        Dialog(onDismissRequest = { viewerIndex = null }) {
            Surface(color = kiiteColors.card, shape = RoundedCornerShape(Radius.card), modifier = Modifier.fillMaxWidth(0.9f)) {
                Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    val pair = images[safeIdx]
                    Text("${pair.first.substringAfterLast('/')}  (${safeIdx + 1}/${images.size})", color = kiiteColors.textPrimary, style = KiiteType.bodyStrong)
                    LocalImagePreview(file = { pair.second }, keyStr = pair.first + pair.second.lastModified(), modifier = Modifier.fillMaxWidth().heightIn(max = KiiteDim.dialogMaxHeight))
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        KSecondaryButton(onClick = { viewerIndex = (safeIdx - 1).floorMod(images.size) }) { Text("上一张") }
                        KSecondaryButton(onClick = { viewerIndex = (safeIdx + 1).mod(images.size) }) { Text("下一张") }
                        Button(onClick = { viewerIndex = null }) { Text("关闭大图") }
                    }
                }
            }
        }
    }
}

private fun Int.floorMod(m: Int): Int = ((this % m) + m) % m

@Composable
private fun LocalImagePreview(file: () -> java.io.File, keyStr: String, modifier: Modifier = Modifier) {
    val bmp by produceState<ImageBitmap?>(null, keyStr) {
        value = withContext(Dispatchers.IO) {
            runCatching { Image.makeFromEncoded(file().readBytes()).toComposeImageBitmap() }.getOrNull()
        }
    }
    bmp?.let {
        androidx.compose.foundation.Image(bitmap = it, contentDescription = "作品图片", modifier = modifier, contentScale = ContentScale.Fit)
    } ?: Box(modifier = modifier, contentAlignment = Alignment.Center) { Text("图片加载失败", color = kiiteColors.textSecondary) }
}

@Composable
private fun DetailDialogs(app: AppState) {
    // 由 WorkDetailView 内部处理弹窗；保留挂点便于后续扩展
}
