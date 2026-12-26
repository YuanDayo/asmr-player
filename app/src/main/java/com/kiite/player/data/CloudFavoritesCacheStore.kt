package com.kiite.player.data

import com.kiite.player.core.AsmrPlaylist
import com.kiite.player.core.CloudWork
import com.kiite.player.core.WishlistEntry
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AsmrFavoritesCache(
    val accountKey: String = "asmr:guest",
    val playlists: List<AsmrPlaylist> = emptyList(),
    val selectedPlaylistId: String? = null,
    val works: List<CloudWork> = emptyList(),
)

@Serializable
data class CloudFavoritesCache(
    val schemaVersion: Int = 1,
    val asmrByAccount: Map<String, AsmrFavoritesCache> = emptyMap(),
    val dlsiteWorks: List<WishlistEntry> = emptyList(),
    val dlsiteSavedAtMs: Long = 0L,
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
