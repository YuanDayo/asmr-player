package com.kiite.player.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptAiPromptLogicTest {

    @Test
    fun chineseTextIsDetectedAsChinese() {
        assertTrue(looksLikeChinese("哥哥，晚安"))
        assertTrue(looksLikeChinese("今天也要好好休息 BGM 播放器"))
        assertTrue(looksLikeChinese("开饭时间早上9点至下午5点。"))
    }

    @Test
    fun japaneseTextWithKanaIsNotChinese() {
        assertFalse(looksLikeChinese("お兄さん、おやすみなさい"))
        assertFalse(looksLikeChinese("うちの中学は弁当制で持っていけない場合は五十円の学校販売のパンを買う。"))
        assertFalse(looksLikeChinese("カタカナだけ"))
    }

    @Test
    fun englishAndEmptyAreNotChinese() {
        assertFalse(looksLikeChinese("Hello, world"))
        assertFalse(looksLikeChinese(""))
        assertFalse(looksLikeChinese("   "))
        assertFalse(looksLikeChinese("123456"))
    }

    @Test
    fun mostlyLatinMixedTextIsNotChinese() {
        assertFalse(looksLikeChinese("OK 好"))
    }
}
