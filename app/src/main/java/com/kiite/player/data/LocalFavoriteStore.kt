package com.kiite.player.data

import com.kiite.player.core.CloudWork
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class LocalFavorite(
    val work: CloudWork,
    val addedAtMs: Long = 0L,
)

/**
 * Kiite 本机收藏（免登录、随本机数据保存）：按 `work.key` 去重，最新收藏排最前。
 * 与平台侧收藏（asmr.one 喜欢 / DLsite wishlist）是两套东西，互不覆盖。
 */
class LocalFavoriteStore(
    private val file: File,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun load(): List<LocalFavorite> =
        AtomicFiles.readOrQuarantine(file) {
            json.decodeFromString(ListSerializer(LocalFavorite.serializer()), it)
        } ?: emptyList()

    fun save(list: List<LocalFavorite>): Boolean {
        val clean = list.distinctBy { it.work.key }
        return AtomicFiles.writeText(
            file,
            json.encodeToString(ListSerializer(LocalFavorite.serializer()), clean),
        )
    }

    /** 切换收藏状态，返回（最新列表，操作后是否已收藏）。 */
    fun toggle(work: CloudWork): Pair<List<LocalFavorite>, Boolean> {
        val current = load()
        val exists = current.any { it.work.key == work.key }
        val next = if (exists) {
            current.filterNot { it.work.key == work.key }
        } else {
            listOf(LocalFavorite(work = work, addedAtMs = clock())) + current
        }
        save(next)
        return next to !exists
    }

    fun remove(key: String): List<LocalFavorite> {
        val next = load().filterNot { it.work.key == key }
        save(next)
        return next
    }

    fun contains(key: String): Boolean = load().any { it.work.key == key }

    fun clear() {
        runCatching { file.delete() }
    }
}
