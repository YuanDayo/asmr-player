package com.kiite.player.ai.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hy-MT3-1.8B 聊天模板 golden 测试。
 *
 * 期望值逐字对照上游 `tencent/Hy-MT3-1.8B@3e6f986e/chat_template.jinja` 手工推导：
 * 模板不输出任何换行或空格，特殊 token 使用全角竖线 `｜`。
 */
class HyMt3ChatTemplateTest {

    @Test
    fun `user only golden prompt`() {
        val actual = HyMt3ChatTemplate.renderSingleTurn(system = null, user = "你好")
        val expected = "<｜hy_begin▁of▁sentence｜><｜hy_User｜>你好<｜hy_Assistant｜>"
        assertEquals(expected, actual)
    }

    @Test
    fun `system and user golden prompt`() {
        val actual = HyMt3ChatTemplate.renderSingleTurn(system = "你是翻译助手", user = "おはよう")
        val expected = "<｜hy_begin▁of▁sentence｜>你是翻译助手<｜hy_place▁holder▁no▁3｜>" +
            "<｜hy_User｜>おはよう<｜hy_Assistant｜>"
        assertEquals(expected, actual)
    }

    @Test
    fun `multi turn without generation prompt ends with end of text`() {
        val messages = listOf(
            HyMt3ChatTemplate.Message.user("第一句"),
            HyMt3ChatTemplate.Message.assistant("第一句译文"),
            HyMt3ChatTemplate.Message.user("第二句"),
        )
        val actual = HyMt3ChatTemplate.render(messages, addGenerationPrompt = false)
        val expected = "<｜hy_begin▁of▁sentence｜>" +
            "<｜hy_User｜>第一句" +
            "<｜hy_Assistant｜>第一句译文<｜hy_place▁holder▁no▁2｜>" +
            "<｜hy_User｜>第二句" +
            "<｜hy_place▁holder▁no▁8｜>"
        assertEquals(expected, actual)
    }

    @Test
    fun `system followed by assistant history golden prompt`() {
        val messages = listOf(
            HyMt3ChatTemplate.Message.system("系统"),
            HyMt3ChatTemplate.Message.user("q"),
            HyMt3ChatTemplate.Message.assistant("a"),
        )
        val actual = HyMt3ChatTemplate.render(messages, addGenerationPrompt = true)
        val expected = "<｜hy_begin▁of▁sentence｜>系统<｜hy_place▁holder▁no▁3｜>" +
            "<｜hy_User｜>q<｜hy_Assistant｜>a<｜hy_place▁holder▁no▁2｜>" +
            "<｜hy_Assistant｜>"
        assertEquals(expected, actual)
    }

    @Test
    fun `content is preserved verbatim including newlines and separators`() {
        val user = "␟1␟お兄さん、おやすみなさい\n␟2␟（小声）…ねえ"
        val actual = HyMt3ChatTemplate.renderSingleTurn(system = null, user = user)
        val expected = "<｜hy_begin▁of▁sentence｜><｜hy_User｜>$user<｜hy_Assistant｜>"
        assertEquals(expected, actual)
        assertTrue(actual.contains("␟1␟お兄さん、おやすみなさい\n␟2␟（小声）…ねえ"))
        assertTrue(actual.endsWith("<｜hy_Assistant｜>"))
    }

    @Test
    fun `non user assistant roles after first are ignored like the upstream template`() {
        val messages = listOf(
            HyMt3ChatTemplate.Message("tool", "ignored-1"),
            HyMt3ChatTemplate.Message.user("u"),
            HyMt3ChatTemplate.Message("system", "ignored-2"),
        )
        val actual = HyMt3ChatTemplate.render(messages, addGenerationPrompt = true)
        assertEquals(
            "<｜hy_begin▁of▁sentence｜><｜hy_User｜>u<｜hy_Assistant｜>",
            actual,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `empty messages rejected`() {
        HyMt3ChatTemplate.render(emptyList())
    }
}
