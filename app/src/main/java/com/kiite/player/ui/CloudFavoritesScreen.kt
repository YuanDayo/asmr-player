package com.kiite.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SearchOff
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.core.AsmrPlaylist
import com.kiite.player.core.AsmrProgress
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudWork
import com.kiite.player.ui.components.AppDialog
import com.kiite.player.ui.components.AsmrFilterChip
import com.kiite.player.ui.components.ConfirmDialog
import com.kiite.player.ui.components.EmptyState
import com.kiite.player.ui.components.InlineLoading
import com.kiite.player.ui.components.PrimaryAction
import com.kiite.player.ui.components.SecondaryAction
import com.kiite.player.ui.components.SectionHeader
import com.kiite.player.ui.components.SubPageTopBar
import com.kiite.player.ui.components.TextAction
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.ControlSize
import com.kiite.player.ui.theme.IconSize
import com.kiite.player.ui.theme.LocalBottomBarInset
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.SemanticColors
import com.kiite.player.ui.theme.SkinStyle
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.ThemeMode
import com.kiite.player.ui.theme.TouchTarget

private object FavDim {
    val confirmMinButton = 96.dp
}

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
    var showAsmrLogoutConfirm by remember { mutableStateOf(false) }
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
    if (showAsmrLogoutConfirm) {
        ConfirmDialog(
            title = "退出 asmr.one 登录？",
            text = "退出后需重新登录才能同步云端收藏，本机收藏不受影响。",
            confirmLabel = "退出登录",
            dismissLabel = "取消",
            destructive = true,
            centered = true,
            onConfirm = {
                showAsmrLogoutConfirm = false
                vm.logoutAsmrAccount()
            },
            onDismiss = { showAsmrLogoutConfirm = false },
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
            .statusBarsPadding(),
    ) {
        SubPageTopBar(
            title = "收藏",
            onBack = { if (asmrFolderOpen) asmrFolderOpen = false else onBack() },
            modifier = Modifier.padding(vertical = Spacing.xs),
            titleStyle = MaterialTheme.typography.titleLarge,
            actions = {
                IconButton(
                    onClick = {
                        if (tab == 3) vm.refreshDlsiteWishlist() else vm.refreshAsmrFavorites()
                    },
                    modifier = Modifier.size(ControlSize.action),
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        "刷新收藏",
                        modifier = Modifier.size(IconSize.lg),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            },
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            tabs.forEachIndexed { index, (label, count) ->
                AsmrFilterChip(
                    selected = tab == index,
                    onClick = {
                        tab = index
                        if (index != 2) asmrFolderOpen = false
                    },
                    label = {
                        Text(
                            label + if (count > 0) " $count" else "",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    rounded = false,
                )
            }
        }
        val localFavKeys = remember(localFavorites) { localFavorites.map { it.work.key }.toSet() }
        LazyColumn(
            Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(
                top = Spacing.sm,
                bottom = LocalBottomBarInset.current + Spacing.lg,
            ),
        ) {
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
                        item(key = "all-empty") {
                            FavoritesHint("还没有收藏：可在作品详情点「本机收藏」，或登录平台同步收藏。")
                        }
                    }
                    itemsIndexed(merged, key = { _, p -> "all:" + p.first.key }) { _, (work, badge) ->
                        CloudWorkCard(
                            work = work,
                            badge = badge,
                            onClick = { openWork(work, onOpenAsmrDetail, onOpenDlsiteDetail) },
                            modifier = Modifier.padding(horizontal = Spacing.xs),
                            localFavorite = work.key in localFavKeys,
                            onToggleLocalFavorite = { vm.toggleLocalFavorite(work) },
                            coverOverride = rememberCloudWorkCover(vm, work),
                        )
                    }
                }
                1 -> {
                    if (localFavorites.isEmpty()) {
                        item(key = "local-empty") {
                            FavoritesHint("还没有本机收藏（免登录，可在任意云端作品详情页添加）。")
                        }
                    }
                    itemsIndexed(localFavorites, key = { _, f -> "local:" + f.work.key }) { _, fav ->
                        CloudWorkCard(
                            work = fav.work,
                            badge = "本机收藏",
                            onClick = { openWork(fav.work, onOpenAsmrDetail, onOpenDlsiteDetail) },
                            modifier = Modifier.padding(horizontal = Spacing.xs),
                            localFavorite = true,
                            onToggleLocalFavorite = { vm.toggleLocalFavorite(fav.work) },
                            coverOverride = rememberCloudWorkCover(vm, fav.work),
                        )
                    }
                }
                2 -> {
                    if (!state.asmrLoggedIn) {
                        val guestError = state.asmrError?.takeIf {
                            it.isNotBlank() && it != "登录已过期，请重新登录"
                        }
                        if (guestError != null) {
                            item(key = "asmr-guest-error") {
                                FavoritesErrorBanner(
                                    message = guestError,
                                    onRetry = { showAsmrLogin = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                                )
                            }
                        }
                        item(key = "asmr-guest") {
                            Column(Modifier.padding(top = Spacing.sm, bottom = Spacing.md)) {
                                FavoritesGuideCard(
                                    text = if (state.asmrAccountName != null) {
                                        "asmr.one 上次账号「" + state.asmrAccountName + "」登录已失效，请重新登录；本机收藏与 DLsite 收藏不受影响。"
                                    } else {
                                        "登录 asmr.one 正式账号后可同步：喜欢、歌单、收听标记与评分。未登录时本机收藏照常可用。"
                                    },
                                    actionLabel = "登录 asmr.one",
                                    onAction = { showAsmrLogin = true },
                                )
                            }
                        }
                    } else {
                        item(key = "asmr-account") {
                            FavoritesAccountCard(
                                accountName = state.asmrAccountName,
                                syncedCount = state.asmrWorks.size,
                                totalCount = maxOf(
                                    state.asmrSelectedTotal,
                                    state.asmrWorks.size,
                                    state.asmrPlaylistCounts[state.asmrSelectedPlaylistId] ?: 0,
                                ),
                                selectedComplete = state.asmrSelectedComplete,
                                loading = state.asmrLoading,
                                error = state.asmrError,
                                onRetry = { vm.refreshAsmrFavorites() },
                                onLogoutClick = { showAsmrLogoutConfirm = true },
                            )
                        }
                        if (!asmrFolderOpen) {
                            item(key = "asmr-folders-label") {
                                SectionHeader(
                                    title = "收藏夹",
                                    count = state.asmrPlaylists.size.takeIf { it > 0 },
                                    unit = "个",
                                    plain = true,
                                )
                            }
                            if (state.asmrPlaylists.isEmpty()) {
                                item(key = "asmr-folders-empty") {
                                    if (state.asmrLoading) {
                                        InlineLoading(
                                            text = "正在同步 asmr.one 收藏夹…",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SemanticColors.mutedText,
                                        )
                                    } else {
                                        FavoritesHint("还没有同步到收藏夹，点右上角刷新试试。")
                                    }
                                }
                            }
                            itemsIndexed(state.asmrPlaylists, key = { _, p -> "asmr-folder:" + p.id }) { _, p ->
                                val count = state.asmrPlaylistCounts[p.id] ?: p.worksCount
                                AsmrPlaylistFolderRow(
                                    playlist = p,
                                    count = count,
                                    onClick = {
                                        vm.selectAsmrPlaylist(p.id)
                                        asmrFolderOpen = true
                                    },
                                )
                            }
                        } else {
                            val currentPlaylist = state.asmrPlaylists.firstOrNull { it.id == state.asmrSelectedPlaylistId }
                            item(key = "asmr-folder-header") {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = { asmrFolderOpen = false },
                                        modifier = Modifier.size(ControlSize.action),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            "返回全部收藏夹",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Spacer(Modifier.width(Spacing.sm))
                                    Text(
                                        currentPlaylist?.displayName ?: "收藏夹",
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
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
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SemanticColors.mutedText,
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
                        if (!state.dlsiteError.isNullOrBlank()) {
                            item(key = "dl-guest-error") {
                                FavoritesErrorBanner(
                                    message = state.dlsiteError!!,
                                    onRetry = { vm.refreshDlsiteWishlist() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                                )
                            }
                        }
                        item(key = "dl-login") {
                            Column(Modifier.padding(top = Spacing.sm, bottom = Spacing.md)) {
                                FavoritesGuideCard(
                                    text = "登录 DLsite 后可只读同步官方收藏夹（不修改你的收藏夹）。",
                                    actionLabel = "登录 DLsite",
                                    onAction = { showDlsiteLogin = true },
                                )
                            }
                        }
                    } else {
                        if (!state.dlsiteError.isNullOrBlank()) {
                            item(key = "dl-error") {
                                FavoritesErrorBanner(
                                    message = state.dlsiteError!!,
                                    onRetry = { vm.refreshDlsiteWishlist() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                                )
                            }
                        }
                        if (folders.isNotEmpty()) {
                            item(key = "dl-folders") {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                ) {
                                    AsmrFilterChip(
                                        selected = folderFilter == null,
                                        onClick = { folderFilter = null },
                                        label = { Text("全部文件夹", style = MaterialTheme.typography.labelLarge) },
                                        rounded = false,
                                    )
                                    folders.forEach { f ->
                                        AsmrFilterChip(
                                            selected = folderFilter == f,
                                            onClick = { folderFilter = f },
                                            label = { Text(f, style = MaterialTheme.typography.labelLarge) },
                                            rounded = false,
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "dl-filters") {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsmrFilterChip(
                                    selected = onlyDiscount,
                                    onClick = { onlyDiscount = !onlyDiscount },
                                    label = { Text("只看折扣", style = MaterialTheme.typography.labelLarge) },
                                    rounded = false,
                                )
                                Spacer(Modifier.width(Spacing.sm))
                                Text(
                                    "只读同步 · 共 " + state.dlsiteWorks.size + " 部",
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.End,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SemanticColors.mutedText,
                                )
                            }
                        }
                        val filtered = state.dlsiteWorks.filter { entry ->
                            (folderFilter == null || entry.folder == folderFilter) && (!onlyDiscount || entry.discount)
                        }
                        if (filtered.isEmpty()) {
                            item(key = "dl-empty") {
                                FavoritesHint("当前筛选下没有收藏作品。", icon = Icons.Outlined.SearchOff)
                            }
                        }
                        itemsIndexed(filtered, key = { _, e -> "dl:" + e.work.key }) { _, entry ->
                            Column {
                                CloudWorkCard(
                                    work = entry.work,
                                    badge = (entry.folder?.let { "DLsite · " + it } ?: "DLsite") +
                                        if (entry.discount) " · 折扣" else "",
                                    onClick = { onOpenDlsiteDetail(entry.work.sourceId) },
                                    modifier = Modifier.padding(horizontal = Spacing.xs),
                                    coverOverride = rememberCloudWorkCover(vm, entry.work),
                                )
                                if (entry.originalPriceText != null) {
                                    Text(
                                        "原价 " + entry.originalPriceText,
                                        Modifier.padding(
                                            start = Spacing.xl,
                                            end = Spacing.lg,
                                            bottom = Spacing.xs,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SemanticColors.mutedText,
                                    )
                                }
                            }
                        }
                        if (!state.dlsiteLoggedIn) {
                            item(key = "dl-relogin") {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                                ) {
                                    Text(
                                        "当前显示上次同步的只读缓存；重新登录后可刷新。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SemanticColors.mutedText,
                                    )
                                    Spacer(Modifier.height(Spacing.sm))
                                    SecondaryAction(
                                        text = "登录 DLsite",
                                        onClick = { showDlsiteLogin = true },
                                        modifier = Modifier.fillMaxWidth(),
                                        cleanStyle = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }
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
private fun FavoritesGuideCard(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg)
            .clip(asmrShape(Radius.lg))
            .background(MaterialTheme.colorScheme.surface)
            .padding(Spacing.lg),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = SemanticColors.mutedText,
        )
        Spacer(Modifier.height(Spacing.lg))
        PrimaryAction(
            text = actionLabel,
            onClick = onAction,
            modifier = Modifier.fillMaxWidth(),
            cleanStyle = true,
        )
    }
}

@Composable
private fun FavoritesAccountCard(
    accountName: String?,
    syncedCount: Int,
    totalCount: Int,
    selectedComplete: Boolean,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onLogoutClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs)
            .clip(asmrShape(Radius.lg))
            .background(MaterialTheme.colorScheme.surface)
            .padding(Spacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "asmr.one · " + (accountName ?: "已登录"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (totalCount > 0 || loading) {
                    Spacer(Modifier.height(Spacing.xxs))
                    Text(
                        "共 " + totalCount + " 首 · 已同步 " + syncedCount + " 首" +
                            if (!selectedComplete && !loading) "（未完整）" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = SemanticColors.mutedText,
                    )
                }
            }
            Spacer(Modifier.width(Spacing.sm))
            TextAction(
                text = "退出登录",
                onClick = onLogoutClick,
                color = SemanticColors.danger,
            )
        }
        if (!error.isNullOrBlank()) {
            Spacer(Modifier.height(Spacing.md))
            FavoritesErrorBanner(
                message = error,
                onRetry = onRetry,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FavoritesErrorBanner(
    message: String,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(asmrShape(Radius.sm))
            .background(SemanticColors.dangerContainer)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(IconSize.md),
            tint = SemanticColors.onDangerContainer,
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            message,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = SemanticColors.onDangerContainer,
        )
        if (onRetry != null) {
            Spacer(Modifier.width(Spacing.xs))
            TextAction(
                text = "重试",
                onClick = onRetry,
                color = SemanticColors.onDangerContainer,
            )
        }
    }
}

@Composable
private fun AsmrPlaylistFolderRow(
    playlist: AsmrPlaylist,
    count: Int,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs)
            .clip(asmrShape(Radius.md))
            .background(MaterialTheme.colorScheme.surface)
            .heightIn(min = TouchTarget.row)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.Folder,
            contentDescription = null,
            modifier = Modifier.size(IconSize.lg),
            tint = SemanticColors.mutedText,
        )
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                playlist.displayName,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (count > 0) {
                Text(
                    "共 " + count + " 部",
                    style = MaterialTheme.typography.bodySmall,
                    color = SemanticColors.mutedText,
                )
            }
        }
        Spacer(Modifier.width(Spacing.sm))
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(IconSize.lg),
            tint = SemanticColors.mutedText,
        )
    }
}

@Composable
private fun FavoritesHint(
    text: String,
    icon: ImageVector = Icons.Outlined.Info,
) {
    EmptyState(
        title = text,
        icon = icon,
        compact = true,
        iconTint = SemanticColors.mutedText,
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
            modifier = Modifier.padding(horizontal = Spacing.xs),
            coverOverride = rememberCloudWorkCover(vm, work),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = Spacing.lg, end = Spacing.md, bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
        ) {
            IconButton(
                onClick = { vm.toggleAsmrLiked(work) },
                enabled = !busy,
                modifier = Modifier.size(ControlSize.action),
            ) {
                Icon(
                    if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (liked) "取消喜欢" else "喜欢",
                    modifier = Modifier.size(IconSize.md),
                    tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(Spacing.xs))
            BoxWithMenus(
                label = "评分",
                expanded = ratingMenu,
                onExpanded = { ratingMenu = it },
                items = listOf("5 星" to { vm.setAsmrRating(work, 5) }, "4 星" to { vm.setAsmrRating(work, 4) },
                    "3 星" to { vm.setAsmrRating(work, 3) }, "2 星" to { vm.setAsmrRating(work, 2) },
                    "1 星" to { vm.setAsmrRating(work, 1) }, "清除评分" to { vm.setAsmrRating(work, null) }),
            )
            Spacer(Modifier.width(Spacing.xs))
            BoxWithMenus(
                label = "收听标记",
                expanded = progressMenu,
                onExpanded = { progressMenu = it },
                items = AsmrProgress.values().map { p ->
                    progressLabelOf(p) to { vm.setAsmrProgress(work, p) }
                } + ("清除标记" to { vm.setAsmrProgress(work, null) }),
            )
            Spacer(Modifier.width(Spacing.xs))
            IconButton(
                onClick = onManagePlaylists,
                modifier = Modifier.size(ControlSize.action),
            ) {
                Icon(
                    Icons.Default.PlaylistPlay,
                    "管理歌单",
                    modifier = Modifier.size(IconSize.md),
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
    Box {
        TextAction(
            text = label,
            onClick = { onExpanded(true) },
            color = SemanticColors.mutedText,
        )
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
    var localError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val submit: () -> Unit = submit@{
        if (busy) return@submit
        if (name.isBlank() || password.isBlank()) {
            localError = "请输入 asmr.one 账号和密码"
            return@submit
        }
        localError = null
        val n = name
        val p = password
        password = ""
        keyboardController?.hide()
        onLogin(n, p)
    }

    AppDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = "登录 asmr.one",
        solidSurface = true,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                "密码仅用于本次登录请求，不保存到本机；登录凭据加密存储。",
                style = MaterialTheme.typography.bodySmall,
                color = SemanticColors.mutedText,
            )
            Spacer(Modifier.height(Spacing.lg))
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (localError != null) localError = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("账号") },
                singleLine = true,
                enabled = !busy,
                shape = asmrShape(Radius.md),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
            )
            Spacer(Modifier.height(Spacing.md))
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    if (localError != null) localError = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("密码") },
                singleLine = true,
                enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                shape = asmrShape(Radius.md),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            val shownError = localError ?: error?.takeIf { it.isNotBlank() }
            if (shownError != null) {
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    shownError,
                    style = MaterialTheme.typography.bodySmall,
                    color = SemanticColors.danger,
                )
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction(
                text = "取消",
                onClick = onDismiss,
                enabled = !busy,
                color = SemanticColors.mutedText,
            )
            PrimaryAction(
                text = if (busy) "登录中…" else "登录",
                enabled = !busy,
                onClick = submit,
                cleanStyle = true,
                modifier = Modifier.widthIn(min = FavDim.confirmMinButton),
            )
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
    AppDialog(
        onDismissRequest = onDismiss,
        title = "管理歌单",
        solidSurface = true,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                work.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.sm))
            if (loading) {
                InlineLoading(
                    text = "正在读取歌单状态…",
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall,
                    color = SemanticColors.mutedText,
                )
            } else {
                state.asmrPlaylists.forEach { p ->
                    val isChecked = checked[p.id] ?: (p.id in containing)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTarget.row)
                            .clip(asmrShape(Radius.sm))
                            .toggleable(
                                value = isChecked,
                                role = Role.Checkbox,
                                onValueChange = { next -> checked = checked + (p.id to next) },
                            )
                            .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = isChecked, onCheckedChange = null)
                        Spacer(Modifier.width(Spacing.sm))
                        Text(
                            p.displayName,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextAction(
                text = "取消",
                onClick = onDismiss,
                color = SemanticColors.mutedText,
            )
            PrimaryAction(
                text = "保存",
                enabled = !loading,
                cleanStyle = true,
                modifier = Modifier.widthIn(min = FavDim.confirmMinButton),
                onClick = {
                    state.asmrPlaylists.forEach { p ->
                        val was = p.id in containing
                        val now = checked[p.id] ?: was
                        if (now && !was) vm.addAsmrToPlaylist(p.id, work)
                        if (!now && was) vm.removeAsmrFromPlaylist(p.id, work)
                    }
                    onDismiss()
                },
            )
        }
    }
}

// ---------------- 预览 ----------------

@Composable
private fun FavoritesPreviewContent() {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        FavoritesGuideCard(
            text = "登录 asmr.one 正式账号后可同步：喜欢、歌单、收听标记与评分。未登录时本机收藏照常可用。",
            actionLabel = "登录 asmr.one",
            onAction = {},
        )
        FavoritesAccountCard(
            accountName = "示例账号",
            syncedCount = 24,
            totalCount = 24,
            selectedComplete = true,
            loading = false,
            error = "asmr.one 同步失败：网络连接不可用",
            onRetry = {},
            onLogoutClick = {},
        )
        FavoritesHint("还没有本机收藏（免登录，可在任意云端作品详情页添加）。")
    }
}

@Preview(name = "收藏状态 · 浅色", showBackground = true, widthDp = 360)
@Composable
private fun FavoritesPreviewLight() {
    AsmrTheme(themeMode = ThemeMode.LIGHT, style = SkinStyle.EDITORIAL) { FavoritesPreviewContent() }
}

@Preview(name = "收藏状态 · 深色", showBackground = true, widthDp = 360)
@Composable
private fun FavoritesPreviewDark() {
    AsmrTheme(themeMode = ThemeMode.DARK, style = SkinStyle.EDITORIAL) { FavoritesPreviewContent() }
}

@Preview(name = "收藏状态 · 大字体", showBackground = true, widthDp = 360, fontScale = 1.3f)
@Composable
private fun FavoritesPreviewLargeFont() {
    AsmrTheme(themeMode = ThemeMode.LIGHT, style = SkinStyle.EDITORIAL) { FavoritesPreviewContent() }
}
