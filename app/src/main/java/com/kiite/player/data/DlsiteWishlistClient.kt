package com.kiite.player.data

import com.kiite.player.core.DlsiteAuth
import com.kiite.player.core.DlsiteWishlistParse
import com.kiite.player.core.DlsiteWishlistParseException
import com.kiite.player.core.WishlistEntry
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DlsiteWishlistNotLoggedInException : Exception("DLsite 未登录")
class DlsiteWishlistHttpException(val status: Int, message: String) : Exception(message)

/** DLsite 官方收藏夹只读抓取：需要登录 Cookie；不调用任何写入接口。 */
class DlsiteWishlistClient(
    private val transport: HttpTransport = UrlConnectionTransport(),
    private val cookieProvider: () -> String?,
    private val maxPages: Int = 50,
) {
    suspend fun fetch(): List<WishlistEntry> = withContext(Dispatchers.IO) {
        val cookie = cookieProvider()?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw DlsiteWishlistNotLoggedInException()
        val authCookie = DlsiteAuth.withAdultChecked(cookie)
        val all = ArrayList<WishlistEntry>()
        for (page in 1..maxPages) {
            val url = if (page == 1) {
                "https://www.dlsite.com/maniax/mypage/wishlist/=/order/cstart_d/per_page/100"
            } else {
                "https://www.dlsite.com/maniax/mypage/wishlist/=/order/cstart_d/per_page/100/page/$page"
            }
            val resp = HttpRedirects.executeFollowing(
                HttpRequest(
                    url = url,
                    headers = mapOf("Cookie" to authCookie, "Accept" to "text/html", "User-Agent" to UA),
                ),
                transport,
                maxRedirects = 2,
            )
            val finalUrl = resp.header("Location") ?: url
            if (resp.status in 300..399) {
                if (DlsiteWishlistParse.looksLoggedOut(resp.header("Location").orEmpty(), "")) {
                    throw DlsiteWishlistNotLoggedInException()
                }
                throw DlsiteWishlistHttpException(resp.status, "收藏页重定向异常")
            }
            if (resp.status == 401 || resp.status == 403) throw DlsiteWishlistNotLoggedInException()
            if (resp.status !in 200..299) throw DlsiteWishlistHttpException(resp.status, "收藏页请求失败：HTTP ${resp.status}")
            val html = resp.text()
            if (DlsiteWishlistParse.looksLoggedOut(finalUrl, html)) throw DlsiteWishlistNotLoggedInException()
            val pageItems = try {
                DlsiteWishlistParse.parse(html)
            } catch (e: DlsiteWishlistParseException) {
                if (page == 1) throw e else break
            }
            if (pageItems.isEmpty()) break
            all.addAll(pageItems)
            if (pageItems.size < 100) break
        }
        all.distinctBy { it.work.key }
    }

    companion object {
        private const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
    }
}
