package com.kiite.player.data

import com.kiite.player.core.AsmrPlaylist
import com.kiite.player.core.CloudWork
import com.kiite.player.core.WishlistEntry
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AsmrFavoritesCache(
    /** 2 = 分页全量同步后的缓存；旧缓存（1）读取后标记为不完整并触发补全。 */
    val schemaVersion: Int = 1,
    val accountKey: String = "asmr:guest",
    val playlists: List<AsmrPlaylist> = emptyList(),
    val selectedPlaylistId: String? = null,
    val works: List<CloudWork> = emptyList(),
    val selectedTotal: Int = 0,
    val selectedComplete: Boolean = false,
    val likedComplete: Boolean = false,
    /** 每个歌单最近一次同步到的条数。 */
    val playlistCounts: Map<String, Int> = emptyMap(),
    /** 每个歌单最近一次完整同步的时间（毫秒）。 */
    val playlistSyncedAtMs: Map<String, Long> = emptyMap(),
)

@Serializable
data class CloudFavoritesCache(
    val schemaVersion: Int = 1,
    val asmrByAccount: Map<String, AsmrFavoritesCache> = emptyMap(),
    val dlsiteWorks: List<WishlistEntry> = emptyList(),
    val dlsiteSavedAtMs: Long = 0L,
    /** asmr.one 最近一次同步完成时间（毫秒），账号页显示「上次同步」。 */
    val asmrSavedAtMs: Long = 0L,
    /** asmr.one「喜欢」歌单缓存：曲库页的在线收藏在离线/冷启动时也能直接显示。 */
    val asmrLikedWorks: List<CloudWork> = emptyList(),
    /** 「喜欢」歌单在服务端的总条数（用于「已同步 N / 共 M 首」）。 */
    val asmrLikedTotal: Int = 0,
)

/** 云端平台收藏缓存（`cloud-favorites-cache.json`）：个人数据，不进备份白名单；不含 token / Cookie。 */
class CloudFavoritesCacheStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): CloudFavoritesCache? =
        AtomicFiles.readOrQuarantine(file) {
            json.decodeFromString(CloudFavoritesCache.serializer(), it)
        }

    fun save(cache: CloudFavoritesCache): Boolean =
        AtomicFiles.writeText(file, json.encodeToString(CloudFavoritesCache.serializer(), cache))

    fun clear() {
        runCatching { file.delete() }
    }
}
