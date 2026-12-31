package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** C2：筛选条件可见、可单独清除、可整体清空、组合条件匹配与无结果判定。 */
class LibraryFilterTest {

    private val base = LibraryFilterItem(
        title = "雨音と珈琲",
        dlsiteTitle = "雨音と珈琲 ～眠れない夜～",
        dlsiteCircle = "喫茶しずく",
        dlsiteTags = listOf("癒し", "耳かき"),
        voiceActors = listOf("声優A"),
        customTags = listOf("睡前"),
        series = "深夜系列",
        favorite = true,
        scriptCount = 2,
        rating = WorkRating.ALL,
    )

    @Test
    fun `空条件全部命中`() {
        assertTrue(LibraryFilterSpec().matches(base))
        assertFalse(LibraryFilterSpec().hasActiveFilters)
        assertTrue(LibraryFilterSpec().activeFilters().isEmpty())
    }

    @Test
    fun `搜索词覆盖标题 dl标题 社团 类别 声优 自定义标签`() {
        assertTrue(LibraryFilterSpec(query = "珈琲").matches(base))
        assertTrue(LibraryFilterSpec(query = "眠れない").matches(base))
        assertTrue(LibraryFilterSpec(query = "喫茶").matches(base))
        assertTrue(LibraryFilterSpec(query = "耳かき").matches(base))
        assertTrue(LibraryFilterSpec(query = "声優a").matches(base))
        assertTrue(LibraryFilterSpec(query = "睡前").matches(base))
        assertFalse(LibraryFilterSpec(query = "不存在的词").matches(base))
    }

    @Test
    fun `同一类别多个条件为与关系`() {
        val spec = LibraryFilterSpec(circle = "喫茶しずく", tag = "癒し", voiceActor = "声優A", customTag = "睡前", series = "深夜系列", favoriteOnly = true)
        assertTrue(spec.matches(base))
        assertFalse(spec.copy(tag = "未分类").matches(base))
        assertFalse(spec.copy(circle = "别的社团").matches(base))
        assertFalse(spec.copy(series = "别的系列").matches(base))
        assertFalse(spec.copy(favoriteOnly = true).matches(base.copy(favorite = false)))
    }

    @Test
    fun `台本与年龄限制筛选`() {
        assertTrue(LibraryFilterSpec(script = 1).matches(base))
        assertFalse(LibraryFilterSpec(script = 2).matches(base))
        assertFalse(LibraryFilterSpec(script = 1).matches(base.copy(scriptCount = 0)))
        assertTrue(LibraryFilterSpec(script = 2).matches(base.copy(scriptCount = 0)))

        val r18 = base.copy(rating = WorkRating.R18)
        assertTrue(LibraryFilterSpec(rating = 1).matches(r18))
        assertFalse(LibraryFilterSpec(rating = 2).matches(r18))
        assertTrue(LibraryFilterSpec(rating = 2).matches(base))
        assertFalse(LibraryFilterSpec(rating = 1).matches(base))
    }

    @Test
    fun `云端来源筛选按本地作品的来源标记匹配`() {
        val dlsite = base.copy(origins = setOf(LibraryOrigin.DLSITE_OWNED))
        val asmr = base.copy(origins = setOf(LibraryOrigin.ASMR_FAVORITE))
        assertTrue(LibraryFilterSpec(origin = LibraryOrigin.DLSITE_OWNED).matches(dlsite))
        assertFalse(LibraryFilterSpec(origin = LibraryOrigin.DLSITE_OWNED).matches(asmr))
        assertTrue(LibraryFilterSpec(origin = LibraryOrigin.ASMR_FAVORITE).matches(asmr))
        assertFalse(LibraryFilterSpec(origin = LibraryOrigin.ASMR_FAVORITE).matches(dlsite))
        assertTrue(LibraryFilterSpec().matches(base))
        val spec = LibraryFilterSpec(origin = LibraryOrigin.DLSITE_OWNED)
        assertEquals("来源 · DLsite 已购", spec.activeFilters().single().label)
        assertEquals(null, spec.cleared("origin").origin)
        assertEquals(null, spec.clearedFilters().origin)
    }

    @Test
    fun `隐藏R18时默认过滤但主动筛成人仍显示`() {
        val hidden = base.copy(rating = WorkRating.R18, r18Hidden = true)
        assertFalse(LibraryFilterSpec().matches(hidden))
        assertTrue(LibraryFilterSpec(rating = 1).matches(hidden))
        assertFalse(LibraryFilterSpec(rating = 2).matches(hidden))
    }

    @Test
    fun `生效条件逐项列出且可单独清除`() {
        val spec = LibraryFilterSpec(
            script = 1, rating = 2, circle = "喫茶しずく", tag = "癒し",
            voiceActor = "声優A", customTag = "睡前", series = "深夜系列", favoriteOnly = true,
        )
        val kinds = spec.activeFilters().map { it.kind }
        assertEquals(listOf("script", "rating", "favorite", "circle", "tag", "voiceActor", "customTag", "series"), kinds)
        val labels = spec.activeFilters().map { it.label }
        assertTrue(labels.any { it == "类别 · 癒し" })
        assertTrue(labels.any { it == "系列 · 深夜系列" })

        val clearedTag = spec.cleared("tag")
        assertEquals(null, clearedTag.tag)
        assertEquals("癒し", spec.tag) // 原对象不可变
        assertTrue(clearedTag.activeFilters().none { it.kind == "tag" })

        val clearedAll = spec.clearedFilters()
        assertFalse(clearedAll.hasActiveFilters)
        assertTrue(clearedAll.activeFilters().isEmpty())
        assertEquals("保持未知 kind 不变", spec, spec.cleared("unknown"))
    }

    @Test
    fun `清空筛选保留搜索词`() {
        val spec = LibraryFilterSpec(query = "雨音", script = 1, favoriteOnly = true)
        val cleared = spec.clearedFilters()
        assertEquals("雨音", cleared.query)
        assertFalse(cleared.hasActiveFilters)
    }
}
