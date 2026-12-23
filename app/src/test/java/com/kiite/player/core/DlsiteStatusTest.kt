package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** C4：DLsite 分项抓取状态、合并保护、HTTP 状态/重定向分类。 */
class DlsiteStatusTest {

    private val coverUrlOk = "https://img.dlsite.jp/modpub/images2/work/doujin/RJ01234567/RJ01234567_img_main.jpg"
    private val bannerUrl = "https://www.dlsite.com/images/banner/common/ogp.png"

    @Test
    fun `解析 JSON 时各分项状态独立记录`() {
        val full = """[{"work_name":"作品A","workno":"RJ01234567","maker_name":"社团A",
            "genres":[{"name":"癒し"}],"creaters":{"voice_by":[{"name":"声優A"}]},
            "intro_s":"这是一个足够长的作品简介文字内容。"}]"""
        val work = DlsiteProductJson.parse(full, "RJ01234567")
        assertNotNull(work)
        assertEquals(DlsitePartState.OK, work!!.status.info)
        assertEquals(DlsitePartState.OK, work.status.tags)
        assertEquals(DlsitePartState.OK, work.status.voiceActors)
        assertEquals(DlsitePartState.OK, work.status.synopsis)
        assertEquals(DlsitePartState.NOT_FETCHED, work.status.cover)

        // 只有标题：标签/声优/简介记为「未抓到」，但信息本身是成功的
        val bare = """[{"work_name":"作品B","workno":"RJ01234568"}]"""
        val partial = DlsiteProductJson.parse(bare, "RJ01234568")
        assertNotNull(partial)
        assertEquals(DlsitePartState.OK, partial!!.status.info)
        assertEquals(DlsitePartState.MISSING, partial.status.tags)
        assertEquals(DlsitePartState.MISSING, partial.status.voiceActors)
        assertEquals(DlsitePartState.MISSING, partial.status.synopsis)
    }

    private fun existingWork() = DlsiteWork(
        code = "RJ01234567",
        title = "旧标题",
        circle = "旧社团",
        coverUrl = coverUrlOk,
        releaseDate = "2026-01-01",
        tags = listOf("癒し"),
        voiceActors = listOf("声優A"),
        synopsis = "旧的简介内容足够长",
        fetchedAtMs = 100,
        owned = true,
        r18 = true,
        coverLocalPath = "/old/cover.jpg",
        productUrl = "https://www.dlsite.com/maniax/work/=/product_id/RJ01234567.html",
        status = DlsiteFetchStatus(
            info = DlsitePartState.OK,
            cover = DlsitePartState.OK,
            tags = DlsitePartState.OK,
            voiceActors = DlsitePartState.OK,
            synopsis = DlsitePartState.OK,
            updatedAtMs = 100,
        ),
    )

    @Test
    fun `封面单抓结果合并时保留旧信息与旧封面`() {
        val existing = existingWork()
        val incoming = DlsiteWork(
            code = "RJ01234567",
            coverLocalPath = "/new/cover.jpg",
            status = DlsiteFetchStatus(cover = DlsitePartState.OK, updatedAtMs = 200),
        )
        val merged = DlsiteMerge.merge(existing, incoming) { it == "/old/cover.jpg" || it == "/new/cover.jpg" }
        assertEquals("旧标题", merged.title)
        assertEquals("旧社团", merged.circle)
        assertEquals(listOf("癒し"), merged.tags)
        assertEquals(listOf("声優A"), merged.voiceActors)
        assertEquals("旧的简介内容足够长", merged.synopsis)
        assertEquals("/new/cover.jpg", merged.coverLocalPath)
        assertEquals(DlsitePartState.OK, merged.status.info)
        assertEquals(DlsitePartState.OK, merged.status.cover)
        assertEquals(DlsitePartState.OK, merged.status.tags)
        assertTrue(merged.owned)
        assertTrue(merged.r18)
    }

    @Test
    fun `新结果空字段不会覆盖旧值`() {
        val existing = existingWork()
        val incoming = DlsiteWork(
            code = "RJ01234567",
            title = null,
            tags = emptyList(),
            voiceActors = emptyList(),
            synopsis = null,
            status = DlsiteFetchStatus(info = DlsitePartState.FAILED, updatedAtMs = 300),
        )
        val merged = DlsiteMerge.merge(existing, incoming) { true }
        assertEquals("旧标题", merged.title)
        assertEquals(listOf("癒し"), merged.tags)
        assertEquals(listOf("声優A"), merged.voiceActors)
        assertEquals("旧的简介内容足够长", merged.synopsis)
        assertEquals(DlsitePartState.OK, merged.status.info)
        assertEquals(DlsitePartState.OK, merged.status.tags)
        assertEquals(DlsitePartState.OK, merged.status.voiceActors)
        assertEquals(100L, merged.fetchedAtMs)
    }

    @Test
    fun `封面抓取失败不删旧图并保留失败状态与原因`() {
        val existing = existingWork()
        val incoming = existing.copy(
            coverLocalPath = null,
            status = existing.status.copy(
                cover = DlsitePartState.FAILED,
                coverError = "HTTP 404",
                updatedAtMs = 400,
            ),
        )
        val merged = DlsiteMerge.merge(existing, incoming) { it == "/old/cover.jpg" }
        assertEquals("/old/cover.jpg", merged.coverLocalPath)
        assertEquals(DlsitePartState.FAILED, merged.status.cover)
        assertEquals("HTTP 404", merged.status.coverError)
        // 其他分项状态不受影响
        assertEquals(DlsitePartState.OK, merged.status.info)
        assertEquals(DlsitePartState.OK, merged.status.tags)
    }

    @Test
    fun `可疑封面地址不会覆盖旧地址`() {
        val existing = existingWork()
        val incoming = DlsiteWork(
            code = "RJ01234567",
            coverUrl = bannerUrl,
            status = DlsiteFetchStatus(info = DlsitePartState.OK, updatedAtMs = 500),
        )
        val merged = DlsiteMerge.merge(existing, incoming) { true }
        assertEquals(coverUrlOk, merged.coverUrl)
    }

    @Test
    fun `分项状态摘要包含信息封面标签声优`() {
        val text = existingWork().status.summary()
        assertTrue(text.contains("信息 已抓取"))
        assertTrue(text.contains("封面 已抓取"))
        assertTrue(text.contains("标签 已抓取"))
        assertTrue(text.contains("声优 已抓取"))
    }

    @Test
    fun `HTTP 状态分类覆盖 401 403 404 429 5xx`() {
        assertEquals(DlsitePageState.LOGIN_REQUIRED, DlsiteParse.classify("", "RJ01234567", 401))
        assertEquals(DlsitePageState.FORBIDDEN, DlsiteParse.classify("", "RJ01234567", 403))
        assertEquals(DlsitePageState.NOT_FOUND, DlsiteParse.classify("", "RJ01234567", 404))
        assertEquals(DlsitePageState.CAPTCHA, DlsiteParse.classify("", "RJ01234567", 429))
        assertEquals(DlsitePageState.NETWORK_ERROR, DlsiteParse.classify("", "RJ01234567", 503))
        // 正常状态仍需走页面内容判断
        assertEquals(DlsitePageState.NETWORK_ERROR, DlsiteParse.classify("", "RJ01234567", 0))
    }

    @Test
    fun `登录页重定向识别`() {
        assertTrue(DlsiteParse.isLoginUrl("https://login.dlsite.com/login?service=maniax"))
        assertTrue(DlsiteParse.isLoginUrl("https://www.dlsite.com/maniax/login/=/default"))
        assertFalse(DlsiteParse.isLoginUrl("https://www.dlsite.com/maniax/work/=/product_id/RJ01234567.html"))
        assertFalse(DlsiteParse.isLoginUrl("https://example.com/login"))
        assertFalse(DlsiteParse.isLoginUrl(null))
        assertFalse(DlsiteParse.isLoginUrl(""))
    }
}
