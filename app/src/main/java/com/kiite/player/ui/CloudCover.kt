package com.kiite.player.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiite.player.core.CloudWork

/**
 * 云端作品封面兜底：网络封面缺失时（如已下载入库的作品、仅剩本地记录的本机收藏），
 * 回退到本地曲库项目封面 / 自选头图 / DLsite 封面缓存，避免云端卡片显示成灰块占位。
 */
@Composable
internal fun rememberCloudWorkCover(vm: MainViewModel, work: CloudWork): String? {
    val scan by vm.scan.collectAsStateWithLifecycle()
    val dlsite by vm.dlsite.collectAsStateWithLifecycle()
    val overrides by vm.coverOverrides.collectAsStateWithLifecycle()
    return remember(work.key, work.coverUrl, work.sourceId, work.source, scan, dlsite, overrides) {
        vm.resolveCloudWorkCover(work)
    }
}
