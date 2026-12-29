package com.kiite.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.core.AsmrPlaylist
import com.kiite.player.core.AsmrProgress
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudWork
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SecondaryAction
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing

/**
 * 统一收藏中心（阶段 4）：本机收藏 + DLsite 只读收藏夹 + asmr.one 正式账号平台收藏。
 * 三来源只聚合展示与分项操作，不把平台喜欢 / wishlist 与本机收藏混成一个状态。
 */
@Composable
fun CloudFavoritesScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenAsmrDetail: (Long) -> Unit,
    onOpenDlsiteDetail: (String) -> Unit,
) {
    val state by vm.cloudFavoritesState.collectAsStateWithLifecycle()
    val localFavorites by vm.localFavorites.collectAsStateWithLifecycle()
    // tab / 筛选状态用 rememberSaveable：进入详情再返回时由 CloudNavHost 的
    // SaveableStateHolder 恢复，不会被重置回第一个 tab。
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // kikoeru：按收藏夹（歌单）列表进入，点开某个收藏夹再看里面的作品
    var asmrFolderOpen by rememberSaveable { mutableStateOf(false) }
    var showDlsiteLogin by remember { mutableStateOf(false) }
    var showAsmrLogin by remember { mutableStateOf(false) }
    var folderFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var onlyDiscount by rememberSaveable { mutableStateOf(false) }
    var playlistWork by remember { mutableStateOf<CloudWork?>(null) }

    BackHandler { onBack() }
    // 收藏夹内返回先回「全部收藏夹」，再按一次才退出收藏中心
    BackHandler(enabled = asmrFolderOpen) { asmrFolderOpen = false }
    DisposableEffect(Unit) {
        vm.setChromeHidden(true)
        onDispose { vm.setChromeHidden(false) }
    }
    if (showDlsiteLogin) {
        DlsiteLoginScreen(startUrl = "https://www.dlsite.com/maniax/") {
            showDlsiteLogin = false
            vm.refreshDlsiteLogin()
            vm.refreshDlsiteWishlist()
        }
        return
    }
    if (showAsmrLogin) {
        AsmrLoginDialog(
            busy = state.asmrBusy,
            error = state.asmrError,
            onDismiss = { showAsmrLogin = false },
            onLogin = { name, password ->
                showAsmrLogin = false
                vm.loginAsmrAccount(name, password)
            },
        )
    }
    playlistWork?.let { work ->
        AsmrPlaylistDialog(vm, work, onDismiss = { playlistWork = null })
    }

    val tabs = listOf(
        "全部" to (localFavorites.size + state.asmrWorks.size + state.dlsiteWorks.size),
        "本机收藏" to localFavorites.size,
        "asmr.one" to state.asmrWorks.size,
        "DLsite 收藏" to state.dlsiteWorks.size,
    )

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        com.kiite.player.ui.components.SubPageTopBar(
            title = "收藏",
            onBack = { if (asmrFolderOpen) asmrFolderOpen = false else onBack() },
            modifier = Modifier.padding(vertical = Spacing.xs),
            titleStyle = MaterialTheme.typography.titleLarge,
            actions = {
                IconButton(onClick = {
                    if (tab == 3) vm.refreshDlsiteWishlist() else vm.refreshAsmrFavorites()
                }) { Icon(Icons.Default.Refresh, "刷新收藏") }
            },
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            tabs.forEachIndexed { index, (label, count) ->
                AsmrFilterChip(
                    selected = tab == index,
                    onClick = {
                        tab = index
                        if (index != 2) asmrFolderOpen = false
                    },
                    label = { Text(label + if (count > 0) " $count" else "") },
                )
            }
        }
        val localFavKeys = remember(localFavorites) { localFavorites.map { it.work.key }.toSet() }
        LazyColumn(Modifier.fillMaxSize()) {
            when (tab) {
                0 -> {
                    val merged = buildList {
                        localFavorites.forEach { add(it.work to "本机收藏") }
                        state.asmrWorks.forEach { w ->
                            add(w to if (w.key in state.asmrLikedKeys) "asmr.one · 喜欢" else "asmr.one · 歌单")
                        }
                        state.dlsiteWorks.forEach { entry ->
                            add(entry.work to ("DLsite" + (entry.folder?.let { " · " + it } ?: "")))
                        }
                    }.groupBy { it.first.key }.map { (_, list) ->
                        val first = list.first().first
                        val badges = list.map { it.second }.distinct().joinToString(" / ")
                        first to badges
                    }
                    if (merged.isEmpty()) {
                        item(key = "all-empty") { FavoritesHint("还没有收藏：可在作品详情点「本机收藏」，或登录平台同步收藏。") }
                    }
                    itemsIndexed(merged, key = { _, p -> "all:" + p.first.key }) { _, (work, badge) ->
                        CloudWorkCard(
                            work = work,
                            badge = badge,
                            onClick = { openWork(work, onOpenAsmrDetail, onOpenDlsiteDetail) },
                            localFavorite = work.key in localFavKeys,
                            onToggleLocalFavorite = { vm.toggleLocalFavorite(work) },
                            coverOverride = rememberCloudWorkCover(vm, work),
                        )
                    }
                }
                1 -> {
                    if (localFavorites.isEmpty()) {
                        item(key = "local-empty") { FavoritesHint("还没有本机收藏（免登录，可在任意云端作品详情页添加）。") }
                    }
                    itemsIndexed(localFavorites, key = { _, f -> "local:" + f.work.key }) { _, fav ->
                        CloudWorkCard(
                            work = fav.work,
                            badge = "本机收藏",
                            onClick = { openWork(fav.work, onOpenAsmrDetail, onOpenDlsiteDetail) },
                            localFavorite = true,
                            onToggleLocalFavorite = { vm.toggleLocalFavorite(fav.work) },
                            coverOverride = rememberCloudWorkCover(vm, fav.work),
                        )
                    }
                }
                2 -> {
                    if (!state.asmrLoggedIn) {
                        item(key = "asmr-guest") {
                            Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                                Text(
                                    if (state.asmrAccountName != null) {
                                        "asmr.one 上次账号「" + state.asmrAccountName + "」登录已失效，请重新登录；本机收藏与 DLsite 收藏不受影响。"
                                    } else {
                                        "登录 asmr.one 正式账号后可同步：喜欢、歌单、收听标记与评分。未登录时本机收藏照常可用。"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(Spacing.sm))
                                PrimaryAction(text = "登录 asmr.one", onClick = { showAsmrLogin = true })
                            }
                        }
                    } else {
                        item(key = "asmr-account") {
                            Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "asmr.one · " + (state.asmrAccountName ?: "已登录"),
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    TextAction(text = "退出登录", onClick = { vm.logoutAsmrAccount() })
                                }
                                val syncedCount = state.asmrWorks.size
                                val totalCount = maxOf(
                                    state.asmrSelectedTotal,
                                    syncedCount,
                                    state.asmrPlaylistCounts[state.asmrSelectedPlaylistId] ?: 0,
                                )
                                if (totalCount > 0 || state.asmrLoading) {
                                    Text(
                                        "共 " + totalCount + " 首 · 已同步 " + syncedCount + " 首" +
                                            if (!state.asmrSelectedComplete && !state.asmrLoading) "（未完整）" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (!state.asmrError.isNullOrBlank()) {
                                    Text(
                                        state.asmrError!!,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                        if (!asmrFolderOpen) {
                            item(key = "asmr-folders-label") {
                                Text(
                                    "收藏夹",
                                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (state.asmrPlaylists.isEmpty()) {
                                item(key = "asmr-folders-empty") {
                                    if (state.asmrLoading) {
                                        InlineLoading(
                                            text = "正在同步 asmr.one 收藏夹…",
                                            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    } else {
                                        FavoritesHint("还没有同步到收藏夹，点右上角刷新试试。")
                                    }
                                }
                            }
                            itemsIndexed(state.asmrPlaylists, key = { _, p -> "asmr-folder:" + p.id }) { _, p ->
                                val count = state.asmrPlaylistCounts[p.id] ?: p.worksCount
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                                        .clip(asmrShape(Radius.md))
                                        .background(asmrRowColor())
                                        .then(asmrBorder(asmrShape(Radius.md)))
                                        .clickable {
                                            vm.selectAsmrPlaylist(p.id)
                                            asmrFolderOpen = true
                                        }
                                        .padding(horizontal = Spacing.gap14, vertical = Spacing.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Default.Folder,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(Spacing.gap14))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            p.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (count > 0) {
                                            Text(
                                                "共 " + count + " 部",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Text(
                                        "进入",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        } else {
                            val currentPlaylist = state.asmrPlaylists.firstOrNull { it.id == state.asmrSelectedPlaylistId }
                            item(key = "asmr-folder-header") {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(onClick = { asmrFolderOpen = false }) {
                                        Icon(
                                            Icons.Default.ArrowBack,
                                            "返回全部收藏夹",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Spacer(Modifier.width(Spacing.sm))
                                    Text(
                                        currentPlaylist?.displayName ?: "收藏夹",
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (state.asmrLoading) {
                                item(key = "asmr-loading") {
                                    InlineLoading(
                                        text = "正在同步 asmr.one 收藏… 已同步 " + state.asmrWorks.size +
                                            " / 共 " + maxOf(state.asmrSelectedTotal, state.asmrWorks.size) + " 首",
                                        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                            if (state.asmrWorks.isEmpty() && !state.asmrLoading) {
                                item(key = "asmr-empty") {
                                    FavoritesHint("当前收藏夹里没有作品（可能被「隐藏 R18」过滤）。")
                                }
                            }
                            itemsIndexed(state.asmrWorks, key = { _, w -> "asmrwork:" + w.key }) { _, work ->
                            AsmrFavoriteRow(
                                vm = vm,
                                work = work,
                                liked = work.key in state.asmrLikedKeys,
                                busy = state.asmrBusy,
                                onClick = { work.numericId?.let(onOpenAsmrDetail) },
                                onManagePlaylists = { playlistWork = work },
                            )
                            }
                        }
                    }
                }
                else -> {
                    val folders = state.dlsiteWorks.mapNotNull { it.folder }.distinct()
                    if (!state.dlsiteLoggedIn && state.dlsiteWorks.isEmpty()) {
                        item(key = "dl-login") {
                            Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                                Text(
                                    "登录 DLsite 后可只读同步官方收藏夹（不修改你的收藏夹）。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(Spacing.sm))
                                PrimaryAction(text = "登录 DLsite", onClick = { showDlsiteLogin = true })
                            }
                        }
                    } else {
                        if (!state.dlsiteError.isNullOrBlank()) {
                            item(key = "dl-error") {
                                Text(
                                    state.dlsiteError!!,
                                    Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        if (folders.isNotEmpty()) {
                            item(key = "dl-folders") {
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                ) {
                                    AsmrFilterChip(selected = folderFilter == null, onClick = { folderFilter = null }, label = { Text("全部文件夹") })
                                    folders.forEach { f ->
                                        AsmrFilterChip(selected = folderFilter == f, onClick = { folderFilter = f }, label = { Text(f) })
                                    }
                                }
                            }
                        }
                        item(key = "dl-filters") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                                AsmrFilterChip(
                                    selected = onlyDiscount,
                                    onClick = { onlyDiscount = !onlyDiscount },
                                    label = { Text("只看折扣") },
                                )
                                Spacer(Modifier.width(Spacing.sm))
                                Text(
                                    "只读同步 · 共 " + state.dlsiteWorks.size + " 部",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val filtered = state.dlsiteWorks.filter { entry ->
                            (folderFilter == null || entry.folder == folderFilter) && (!onlyDiscount || entry.discount)
                        }
                        if (filtered.isEmpty()) {
                            item(key = "dl-empty") { FavoritesHint("当前筛选下没有收藏作品。") }
                        }
                        itemsIndexed(filtered, key = { _, e -> "dl:" + e.work.key }) { _, entry ->
                            Column {
                                CloudWorkCard(
                                    work = entry.work,
                                    badge = (entry.folder?.let { "DLsite · " + it } ?: "DLsite") +
                                        if (entry.discount) " · 折扣" else "",
                                    onClick = { onOpenDlsiteDetail(entry.work.sourceId) },
                                    coverOverride = rememberCloudWorkCover(vm, entry.work),
                                )
                                if (entry.originalPriceText != null) {
                                    Text(
                                        "原价 " + entry.originalPriceText,
                                        Modifier.padding(horizontal = Spacing.gap18),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        if (!state.dlsiteLoggedIn) {
                            item(key = "dl-relogin") {
                                Column(Modifier.fillMaxWidth().padding(Spacing.lg)) {
                                    Text(
                                        "当前显示上次同步的只读缓存；重新登录后可刷新。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(Spacing.sm))
                                    SecondaryAction(text = "登录 DLsite", onClick = { showDlsiteLogin = true })
                                }
                            }
                        }
                    }
                }
            }
            item(key = "fav-bottom") { Spacer(Modifier.height(Spacing.xl)) }
        }
    }
}

private fun openWork(work: CloudWork, onOpenAsmr: (Long) -> Unit, onOpenDlsite: (String) -> Unit) {
    when (work.source) {
        CloudSource.ASMR_ONE -> work.numericId?.let(onOpenAsmr)
        CloudSource.DLSITE -> onOpenDlsite(work.sourceId)
        CloudSource.LOCAL -> Unit
    }
}

@Composable
private fun FavoritesHint(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.lg),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun AsmrFavoriteRow(
    vm: MainViewModel,
    work: CloudWork,
    liked: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
    onManagePlaylists: () -> Unit,
) {
    var ratingMenu by remember { mutableStateOf(false) }
    var progressMenu by remember { mutableStateOf(false) }
    Column {
        CloudWorkCard(
            work = work,
            badge = if (liked) "asmr.one · 喜欢" else "asmr.one",
            onClick = onClick,
            coverOverride = rememberCloudWorkCover(vm, work),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.gap18),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            IconButton(onClick = { vm.toggleAsmrLiked(work) }, enabled = !busy) {
                Icon(
                    if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (liked) "取消喜欢" else "喜欢",
                    tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BoxWithMenus(
                label = "评分",
                expanded = ratingMenu,
                onExpanded = { ratingMenu = it },
                items = listOf("5 星" to { vm.setAsmrRating(work, 5) }, "4 星" to { vm.setAsmrRating(work, 4) },
                    "3 星" to { vm.setAsmrRating(work, 3) }, "2 星" to { vm.setAsmrRating(work, 2) },
                    "1 星" to { vm.setAsmrRating(work, 1) }, "清除评分" to { vm.setAsmrRating(work, null) }),
            )
            BoxWithMenus(
                label = "收听标记",
                expanded = progressMenu,
                onExpanded = { progressMenu = it },
                items = AsmrProgress.values().map { p ->
                    progressLabelOf(p) to { vm.setAsmrProgress(work, p) }
                } + ("清除标记" to { vm.setAsmrProgress(work, null) }),
            )
            IconButton(onClick = onManagePlaylists) {
                Icon(
                    Icons.Default.PlaylistPlay,
                    "管理歌单",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun progressLabelOf(p: AsmrProgress): String = when (p) {
    AsmrProgress.MARKED -> "想听"
    AsmrProgress.LISTENING -> "在听"
    AsmrProgress.LISTENED -> "听过"
    AsmrProgress.REPLAY -> "重听"
    AsmrProgress.POSTPONED -> "搁置"
}

@Composable
private fun BoxWithMenus(
    label: String,
    expanded: Boolean,
    onExpanded: (Boolean) -> Unit,
    items: List<Pair<String, () -> Unit>>,
) {
    androidx.compose.foundation.layout.Box {
        TextAction(text = label, onClick = { onExpanded(true) })
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpanded(false) }) {
            items.forEach { (text, action) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onExpanded(false)
                        action()
                    },
                )
            }
        }
    }
}

@Composable
internal fun AsmrLoginDialog(
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onLogin: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AppDialog(onDismissRequest = { if (!busy) onDismiss() }, title = "登录 asmr.one") {
        Column {
            Text(
                "密码仅用于本次登录请求，不保存到本机；登录凭据加密存储。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.sm))
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("账号") }, singleLine = true)
            Spacer(Modifier.height(Spacing.xs))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
            )
            if (!error.isNullOrBlank()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(error!!, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
TextAction(text = "取消", onClick = onDismiss) 
    TextAction(text = if (busy) "登录中…" else "登录", enabled = !busy, onClick = {
        val n = name
        val p = password
        password = ""
        onLogin(n, p)
    })
        }
    }
}

@Composable
private fun AsmrPlaylistDialog(vm: MainViewModel, work: CloudWork, onDismiss: () -> Unit) {
    val state by vm.cloudFavoritesState.collectAsStateWithLifecycle()
    var loading by remember { mutableStateOf(true) }
    var containing by remember { mutableStateOf<Set<String>>(emptySet()) }
    var checked by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    LaunchedEffect(work.key) {
        val ids = vm.asmrPlaylistsContaining(work)
        containing = ids
        checked = state.asmrPlaylists.associate { it.id to (it.id in ids) }
        loading = false
    }
    AppDialog(onDismissRequest = onDismiss, title = "管理歌单") {
        Column {
            Text(
                work.title,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.xs))
            if (loading) {
                InlineLoading(text = "正在读取歌单状态…", style = MaterialTheme.typography.labelMedium)
            } else {
                state.asmrPlaylists.forEach { p ->
                    val isChecked = checked[p.id] ?: (p.id in containing)
                    Row(
                        Modifier.fillMaxWidth().clickable { checked = checked + (p.id to !isChecked) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = isChecked, onCheckedChange = { checked = checked + (p.id to it) })
                        Text(p.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
TextAction(text = "取消", onClick = onDismiss) 
    TextAction(text = "保存", enabled = !loading, onClick = {
        state.asmrPlaylists.forEach { p ->
            val was = p.id in containing
            val now = checked[p.id] ?: was
            if (now && !was) vm.addAsmrToPlaylist(p.id, work)
            if (!now && was) vm.removeAsmrFromPlaylist(p.id, work)
        }
        onDismiss()
    })
        }
    }
}
