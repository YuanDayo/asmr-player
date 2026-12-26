package com.kiite.player.core

import kotlinx.serialization.Serializable

class DlsiteWishlistParseException(message: String) : Exception(message)

/** 收藏页单个条目（work 为统一模型，folder 为收藏夹文件夹名，未分类为空）。 */
@Serializable
data class WishlistEntry(
    val work: CloudWork,
    val folder: String? = null,
    val originalPriceText: String? = null,
    val discount: Boolean = false,
)

/**
 * DLsite 收藏页 HTML 解析（2026-12 实测 DOM，fixture: fixtures/stage0/dlsite/wishlist_worklist.html）。
 * 页面改版导致容器缺失且非空收藏态时抛出 [DlsiteWishlistParseException]，绝不误当空收藏覆盖缓存。
 */
object DlsiteWishlistParse {
    private val ITEM = Regex(
        """<li\b[^>]*class="[^"]*search_result_img_box_inner[^"]*"[^>]*>[\s\S]*?</li>""",
        RegexOption.IGNORE_CASE,
    )
    private val ITEM_START = Regex("""<li\b[^>]*data-component="wishlist-item"[^>]*>""", RegexOption.IGNORE_CASE)
    private val CODE = Regex("""/product_id/(RJ\d{6,8})\.html""", RegexOption.IGNORE_CASE)
    private val TITLE_BLOCK = Regex("""class="work_name"[^>]*>[\s\S]*?<a\b[^>]*>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
    private val MAKER_BLOCK = Regex("""class="maker_name"[^>]*>[\s\S]*?<a\b[^>]*>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
    private val FOLDER_BLOCK = Regex("""class="folder_name_wrap"[^>]*>([\s\S]*?)</dd>""", RegexOption.IGNORE_CASE)
    private val THUMB = Regex("""class="thumb-img"[^>]*src="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val PRICE_BASE = Regex("""class="work_price_base">([^<]+)""", RegexOption.IGNORE_CASE)
    private val STRIKE_BLOCK = Regex("""class="strike"[^>]*>([\s\S]*?)</span>\s*</span>|class="strike"[^>]*>[\s\S]*?class="work_price_base">([^<]+)""", RegexOption.IGNORE_CASE)
    private val STAR = Regex("""star_rating\s+star_(\d+)""", RegexOption.IGNORE_CASE)
    private val RATING_COUNT = Regex("""star_rating[^>]*>[\s\S]*?\((\d+)\)""", RegexOption.IGNORE_CASE)
    private val AGE = Regex("""data-age-category="(\d+)"""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("<[^>]+>")
    private val WS = Regex("\\s+")

    private fun clean(raw: String): String {
        val text = TAG.replace(raw, " ")
            .replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
        return WS.replace(text, " ").trim()
    }

    fun parse(html: String): List<WishlistEntry> {
        val hasContainer = html.contains("id=\"wishlist_work\"") ||
            html.contains("_wishlist_work_list") ||
            html.contains("search_result_img_box_inner")
        if (!hasContainer) {
            if (looksLikeEmptyWishlist(html)) return emptyList()
            throw DlsiteWishlistParseException("收藏页结构可能已更新")
        }
        val starts = ITEM_START.findAll(html).map { it.range.first }.toList()
        val blocks = if (starts.isEmpty()) {
            ITEM.findAll(html).map { it.value }.toList()
        } else {
            starts.mapIndexed { i, start -> html.substring(start, starts.getOrElse(i + 1) { html.length }) }
        }
        val items = blocks.mapNotNull { block ->
            val code = CODE.find(block)?.groupValues?.getOrNull(1)?.uppercase() ?: return@mapNotNull null
            val title = TITLE_BLOCK.find(block)?.groupValues?.getOrNull(1)?.let { clean(it) }.orEmpty().ifBlank { code }
            val circle = MAKER_BLOCK.find(block)?.groupValues?.getOrNull(1)?.let { clean(it) }
            val folder = FOLDER_BLOCK.find(block)?.groupValues?.getOrNull(1)?.let { clean(it) }?.takeIf { it.isNotBlank() }
            val thumb = THUMB.find(block)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
                ?.let { if (it.startsWith("//")) "https:$it" else it }
            val price = PRICE_BASE.find(block)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
            val strike = STRIKE_BLOCK.find(block)?.let { m ->
                (m.groupValues[2].takeIf { it.isNotBlank() } ?: m.groupValues[1])?.let { clean(it) }?.takeIf { it.isNotBlank() }
            }
            val discount = block.contains("work_price discount", ignoreCase = true) || strike != null
            val star10 = STAR.find(block)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val rateCount = RATING_COUNT.find(block)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val r18 = AGE.find(block)?.groupValues?.getOrNull(1)?.trim() == "3"
            val work = CloudWork(
                key = CloudKeys.dlsiteWork(code),
                source = CloudSource.DLSITE,
                numericId = null,
                sourceId = code,
                title = title,
                circleName = circle,
                coverUrl = thumb,
                priceText = price,
                discountRate = null,
                rateAverage = star10?.let { it / 10.0 },
                reviewCount = rateCount,
                ageCategory = if (r18) "adult" else null,
                isR18 = r18,
            )
            WishlistEntry(work = work, folder = folder, originalPriceText = strike, discount = discount)
        }.toList()
        // 有容器但一个合法条目都解析不出来：若页面看起来像「收藏夹为空」则返回空，否则报解析异常
        if (items.isEmpty() && !looksLikeEmptyWishlist(html) && html.contains("wishlist-item", ignoreCase = true)) {
            throw DlsiteWishlistParseException("收藏页条目结构可能已更新")
        }
        return items.distinctBy { it.work.key }
    }

    private fun looksLikeEmptyWishlist(html: String): Boolean =
        html.contains("收藏夹内没有作品") || html.contains("お気に入りはありません") ||
            html.contains("还没有收藏") || html.contains("no favorites", ignoreCase = true)

    fun looksLoggedOut(finalUrl: String, html: String): Boolean {
        if (finalUrl.contains("/regist/user", ignoreCase = true) || finalUrl.contains("/login", ignoreCase = true)) return true
        return DlsiteAuth.looksLoggedOut(finalUrl, html)
    }
}
