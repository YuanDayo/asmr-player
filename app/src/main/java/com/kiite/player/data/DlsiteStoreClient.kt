package com.kiite.player.data

import com.kiite.player.core.CloudKeys
import com.kiite.player.core.CloudSource
import com.kiite.player.core.CloudWork
import com.kiite.player.core.DlsiteAuth
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

class DlsiteStoreException(message: String) : Exception(message)

enum class DlsiteListKind(val label: String, val url: String) {
    NEW("新作", "https://www.dlsite.com/maniax/new/"),
    RANKING("排行", "https://www.dlsite.com/maniax/ranking/day?category=voice"),
    DISCOUNT("折扣", "https://www.dlsite.com/maniax/works/discount/"),
    FREE("免费", "https://www.dlsite.com/maniax/fsr/=/work_category/doujin/work_type/SOU/is_free/1/order/release_d"),
}

/** DLsite 公开商店列表页解析 + product/info/ajax 批量补全（避免逐卡 N+1 请求）。 */
class DlsiteStoreClient(
    private val transport: HttpTransport = UrlConnectionTransport(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchList(kind: DlsiteListKind, limit: Int = 20): List<CloudWork> = withContext(Dispatchers.IO) {
        val resp = transport.execute(
            HttpRequest(
                url = kind.url,
                headers = mapOf("Cookie" to DlsiteAuth.ADULT_COOKIE, "Accept" to "text/html"),
            ),
        )
        if (resp.status !in 200..299) throw DlsiteStoreException("${kind.label}页请求失败：HTTP ${resp.status}")
        val codes = extractCodes(resp.text(), limit)
        if (codes.isEmpty()) throw DlsiteStoreException("${kind.label}页结构可能已更新")
        fetchByCodes(codes)
    }

    suspend fun fetchByCodes(codes: List<String>): List<CloudWork> = withContext(Dispatchers.IO) {
        val normalized = codes.mapNotNull { CloudKeys.normalizeDlsiteCode(it) }.distinct()
        val byCode = LinkedHashMap<String, CloudWork>()
        for (chunk in normalized.chunked(50)) {
            val resp = transport.execute(
                HttpRequest(
                    url = "https://www.dlsite.com/maniax/product/info/ajax?product_id=" + chunk.joinToString(","),
                    headers = mapOf("Cookie" to DlsiteAuth.ADULT_COOKIE, "Accept" to "application/json"),
                ),
            )
            if (resp.status !in 200..299) throw DlsiteStoreException("批量元数据请求失败：HTTP ${resp.status}")
            val root = runCatching { json.parseToJsonElement(resp.text()) as? JsonObject }.getOrNull()
                ?: throw DlsiteStoreException("批量元数据响应格式异常")
            for ((rawCode, element) in root) {
                val code = CloudKeys.normalizeDlsiteCode(rawCode) ?: continue
                val obj = element as? JsonObject ?: continue
                byCode[code] = parseInfo(code, obj)
            }
        }
        normalized.mapNotNull { byCode[it] }
    }

    companion object {
        private val CODE = Regex("""RJ\d{6,8}""")

        fun extractCodes(html: String, limit: Int = 20): List<String> =
            CODE.findAll(html).map { it.value }.distinct().take(limit).toList()

        fun parseInfo(code: String, obj: JsonObject): CloudWork {
            fun str(key: String): String? = obj[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            fun int(key: String): Int? = obj[key]?.jsonPrimitive?.intOrNull
            fun long(key: String): Long? = obj[key]?.jsonPrimitive?.longOrNull
            fun dbl(key: String): Double? = obj[key]?.jsonPrimitive?.doubleOrNull
            fun bool(key: String): Boolean? = obj[key]?.jsonPrimitive?.booleanOrNull
            val age = str("age_category_string")
            val ageNum = int("age_category")
            val adult = age?.contains("adult", true) == true || ageNum == 3
            val image = str("work_image")?.let { if (it.startsWith("//")) "https:$it" else it }
            val price = str("price_str") ?: int("price")?.toString()
            val discount = int("discount_rate")?.takeIf { it > 0 }
            return CloudWork(
                key = CloudKeys.dlsiteWork(code),
                source = CloudSource.DLSITE,
                numericId = null,
                sourceId = code,
                title = str("work_name") ?: code,
                circleName = str("circle_name") ?: str("maker_name"),
                coverUrl = image,
                ageCategory = age ?: if (ageNum != null) if (adult) "adult" else "all" else null,
                isR18 = adult,
                priceText = price,
                discountRate = discount,
                rateAverage = dbl("rate_average_2dp") ?: dbl("rate_average"),
                reviewCount = int("review_count") ?: int("rate_count"),
                dlCount = long("dl_count"),
                releaseDate = str("regist_date")?.take(10),
                dlsitePlaySupported = bool("dlsiteplay_work"),
            )
        }
    }
}
