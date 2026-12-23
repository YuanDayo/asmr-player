package com.kiite.player.core

import java.io.File

/**
 * 把一次新的 DLsite 抓取结果合并进已有缓存。
 *
 * 目的（C4）：单项失败或返回空字段时，**不覆盖已有正确数据**。
 *  - 标题 / 社团 / 发售日 / 简介：新值为空则保留旧值；
 *  - 标签 / 声优：新列表为空则保留旧列表，并沿用旧的抓取状态；
 *  - 封面地址：新地址必须「像这个作品的封面」（不光是不含站内 banner 关键词，
 *    还要带作品编号），否则保留旧地址；
 *  - 本地封面：只认磁盘上真实存在的文件；新下载失败不会删掉旧图；
 *  - 分项状态（信息/封面/标签/声优/简介）独立更新，封面失败只影响封面一项。
 */
object DlsiteMerge {

    fun merge(
        existing: DlsiteWork?,
        incoming: DlsiteWork,
        coverExists: (String?) -> Boolean = { p -> !p.isNullOrBlank() && File(p).isFile },
    ): DlsiteWork {
        if (existing == null) {
            val keptCover = incoming.coverLocalPath?.takeIf(coverExists)
            val coverState = when {
                incoming.status.cover == DlsitePartState.FAILED -> DlsitePartState.FAILED
                keptCover != null -> DlsitePartState.OK
                incoming.status.cover == DlsitePartState.OK -> DlsitePartState.MISSING
                else -> incoming.status.cover
            }
            return incoming.copy(
                coverLocalPath = keptCover,
                status = incoming.status.copy(
                    cover = coverState,
                    coverError = if (coverState == DlsitePartState.FAILED) incoming.status.coverError else null,
                ),
            )
        }

        fun pick(newValue: String?, oldValue: String?): String? =
            newValue?.takeIf { it.isNotBlank() } ?: oldValue?.takeIf { it.isNotBlank() }

        val title = pick(incoming.title, existing.title)
        val circle = pick(incoming.circle, existing.circle)
        val releaseDate = pick(incoming.releaseDate, existing.releaseDate)
        val synopsis = pick(incoming.synopsis, existing.synopsis)
        val productUrl = pick(incoming.productUrl, existing.productUrl)
        val originalCode = pick(incoming.originalCode, existing.originalCode)
        val translationCode = pick(incoming.translationCode, existing.translationCode)
        val tags = incoming.tags.ifEmpty { existing.tags }
        val voices = incoming.voiceActors.ifEmpty { existing.voiceActors }

        val incomingUrl = incoming.coverUrl?.takeIf { it.isNotBlank() }
        val existingUrl = existing.coverUrl?.takeIf { it.isNotBlank() }
        val coverUrl = when {
            incomingUrl != null && DlsiteParse.isPlausibleCover(incomingUrl, incoming.code) -> incomingUrl
            existingUrl != null && DlsiteParse.isPlausibleCover(existingUrl, existing.code) -> existingUrl
            incomingUrl != null -> incomingUrl
            else -> existingUrl
        }

        val newLocal = incoming.coverLocalPath?.takeIf(coverExists)
        val oldLocal = existing.coverLocalPath?.takeIf(coverExists)
        val coverLocal = newLocal ?: oldLocal

        val incomingInfoOk = incoming.status.info == DlsitePartState.OK && !title.isNullOrBlank()
        val coverState = when {
            // 这一次明确失败：保留旧图，但状态如实记为失败（界面据此显示「重试封面」）
            incoming.status.cover == DlsitePartState.FAILED -> DlsitePartState.FAILED
            incoming.status.cover == DlsitePartState.OK -> if (coverLocal != null) DlsitePartState.OK else DlsitePartState.MISSING
            coverLocal != null -> DlsitePartState.OK
            else -> incoming.status.cover
        }
        val coverError = when {
            coverState == DlsitePartState.FAILED ->
                incoming.status.coverError ?: existing.status.coverError ?: "封面下载失败"
            else -> null
        }
        val status = DlsiteFetchStatus(
            info = when {
                incomingInfoOk -> DlsitePartState.OK
                !existing.title.isNullOrBlank() -> {
                    // 旧缓存可能来自没有分项状态字段的版本：有内容就视作已抓到
                    if (existing.status.info == DlsitePartState.NOT_FETCHED) DlsitePartState.OK else existing.status.info
                }
                else -> existing.status.info
            },
            cover = coverState,
            tags = keptPartState(incoming.tags.isNotEmpty(), existing.tags.isNotEmpty(), existing.status.tags, incoming.status.tags),
            voiceActors = keptPartState(incoming.voiceActors.isNotEmpty(), existing.voiceActors.isNotEmpty(), existing.status.voiceActors, incoming.status.voiceActors),
            synopsis = keptPartState(!incoming.synopsis.isNullOrBlank(), !existing.synopsis.isNullOrBlank(), existing.status.synopsis, incoming.status.synopsis),
            coverError = coverError,
            updatedAtMs = maxOf(incoming.status.updatedAtMs, existing.status.updatedAtMs),
        )
        return DlsiteWork(
            code = existing.code,
            title = title,
            circle = circle,
            coverUrl = coverUrl,
            releaseDate = releaseDate,
            tags = tags,
            voiceActors = voices,
            fetchedAtMs = if (incomingInfoOk) maxOf(incoming.fetchedAtMs, existing.fetchedAtMs) else existing.fetchedAtMs,
            productUrl = productUrl,
            owned = if (incomingInfoOk) incoming.owned else existing.owned,
            coverLocalPath = coverLocal,
            r18 = if (incomingInfoOk) incoming.r18 else existing.r18,
            synopsis = synopsis,
            originalCode = originalCode,
            translationCode = translationCode,
            pageState = incoming.pageState ?: existing.pageState,
            status = status,
        )
    }

    private fun keptPartState(
        newHasValue: Boolean,
        oldHasValue: Boolean,
        oldState: DlsitePartState,
        newState: DlsitePartState,
    ): DlsitePartState = when {
        newHasValue -> DlsitePartState.OK
        oldHasValue -> if (oldState == DlsitePartState.NOT_FETCHED) DlsitePartState.OK else oldState
        else -> newState
    }
}
