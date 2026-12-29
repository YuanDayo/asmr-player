package com.kiite.player.core

import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {

    @Test
    fun `深色 黑夜 暗 都能命中外观设置`() {
        listOf("黑夜", "深色", "暗").forEach { q ->
            val results = SettingsSearchIndex.search(q)
            assertTrue("查询「$q」应有结果", results.isNotEmpty())
            assertTrue(
                "查询「$q」应命中外观页或深色模式",
                results.any { it.page == SettingsSearchPage.APPEARANCE || it.anchor == SettingsAnchors.DARK },
            )
        }
    }

    @Test
    fun `感谢名单与外卖被绑架能命中关于和捐赠页`() {
        listOf("感谢名单", "鸣谢", "外卖被绑架").forEach { q ->
            val results = SettingsSearchIndex.search(q)
            assertTrue(
                "查询「$q」应命中关于页或捐赠支持页：$results",
                results.any { it.page == SettingsSearchPage.ABOUT || it.page == SettingsSearchPage.DONATE },
            )
        }
    }

    @Test
    fun `kkr kikor 歌单 能命中 kikoeru 相关项`() {
        listOf("kkr", "kikor", "歌单").forEach { q ->
            val results = SettingsSearchIndex.search(q)
            assertTrue(
                "查询「$q」应命中 kikoeru 账号项：$results",
                results.any { it.id == "profile-kikoeru" },
            )
        }
    }

    @Test
    fun `输错一字仍可命中台本与音频`() {
        val results = SettingsSearchIndex.search("台本与音凭")
        assertTrue(results.isNotEmpty())
        assertTrue(results.any { it.page == SettingsSearchPage.SCRIPT })
    }

    @Test
    fun `空查询无结果且条目 id 唯一`() {
        assertTrue(SettingsSearchIndex.search("").isEmpty())
        assertTrue(SettingsSearchIndex.search("   ").isEmpty())
        val ids = SettingsSearchIndex.entries.map { it.id }
        assertTrue(ids.size == ids.distinct().size)
    }

    @Test
    fun `每个注册项都带有效锚点或页面`() {
        val anchors = setOf(
            SettingsAnchors.PROFILE_KIKOERU,
            SettingsAnchors.PROFILE_DLSITE,
            SettingsAnchors.DARK,
            SettingsAnchors.SKIN,
            SettingsAnchors.ACCENT,
            SettingsAnchors.BG,
            SettingsAnchors.GLASS,
            SettingsAnchors.LIBRARY_ROOT,
            SettingsAnchors.LIBRARY_CONTENT,
            SettingsAnchors.SCRIPT_READING,
            SettingsAnchors.SCRIPT_EMBED,
            SettingsAnchors.SCRIPT_OVERLAY,
            SettingsAnchors.PLAYBACK_UI,
            SettingsAnchors.PLAYBACK_MINI,
            SettingsAnchors.PLAYBACK_LIST,
            SettingsAnchors.PLAYBACK_MULTI,
            SettingsAnchors.PLAYBACK_EQ,
            SettingsAnchors.TOOLS_REPORT,
            SettingsAnchors.TOOLS_AUDIT,
            SettingsAnchors.DATA_BOOKMARKS,
            SettingsAnchors.OTHER_CACHE,
        )
        SettingsSearchIndex.entries.forEach { e ->
            assertTrue("缺少标题：${e.id}", e.title.isNotBlank())
            assertTrue(
                "条目 ${e.id} 既没有页面也没有有效锚点",
                e.page != null || (e.anchor != null && e.anchor in anchors),
            )
            if (e.anchor != null) assertTrue("无效锚点 ${e.anchor}", e.anchor in anchors)
        }
    }
}
