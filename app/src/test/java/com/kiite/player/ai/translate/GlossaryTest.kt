package com.kiite.player.ai.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlossaryTest {

    @Test
    fun parseLineFormatSkipsCommentsAndBlank() {
        val map = Glossary.parse(
            """
            # 注释
            お兄さん=哥哥

            メイド=女仆
            先輩 = 前辈
            坏的
            =只有译法
            只有原文=
            """.trimIndent(),
        )
        assertEquals(mapOf("お兄さん" to "哥哥", "メイド" to "女仆", "先輩" to "前辈"), map)
    }

    @Test
    fun formatLinesRoundTrip() {
        val source = linkedMapOf("A" to "甲", "B" to "乙")
        val text = Glossary.formatLines(source)
        assertEquals("A=甲\nB=乙", text)
        assertEquals(source, Glossary.parse(text))
    }

    @Test
    fun csvRoundTripWithQuotesAndComma() {
        val source = linkedMapOf(
            "お兄さん" to "哥哥",
            "A,B" to "含,逗号",
            "say \"hi\"" to "说\"你好\"",
        )
        val csv = Glossary.toCsv(source)
        assertEquals(source, Glossary.fromCsv(csv))
        // 没有表头也能解析
        assertEquals(mapOf("x" to "y"), Glossary.fromCsv("x,y\n"))
    }

    @Test
    fun jsonRoundTripBothShapes() {
        val source = linkedMapOf("先輩" to "前辈", "ご主人様" to "主人")
        assertEquals(source, Glossary.fromJson(Glossary.toJson(source)))
        assertEquals(source, Glossary.fromJson("""{"先輩":"前辈","ご主人様":"主人"}"""))
        assertEquals(mapOf("a" to "甲"), Glossary.fromJson("""[["a","甲"]]"""))
        assertTrue(Glossary.fromJson("not json").isEmpty())
    }

    @Test
    fun parseImportedDetectsFormat() {
        assertEquals(mapOf("A" to "甲"), Glossary.parseImported("""[{"source":"A","target":"甲"}]"""))
        assertEquals(mapOf("A" to "甲"), Glossary.parseImported("A=甲"))
        assertEquals(mapOf("A" to "甲"), Glossary.parseImported("原文,译法\nA,甲\n"))
    }

    @Test
    fun hashIsOrderIndependentAndEmptyForBlank() {
        val a = linkedMapOf("A" to "甲", "B" to "乙")
        val b = linkedMapOf("B" to "乙", "A" to "甲")
        assertEquals(Glossary.hash(a), Glossary.hash(b))
        assertNotEquals(Glossary.hash(a), Glossary.hash(mapOf("A" to "甲", "B" to "丙")))
        assertEquals("", Glossary.hash(emptyMap()))
        assertEquals(64, Glossary.hash(a).length)
    }

    @Test
    fun styleLabelsAndInstructions() {
        assertEquals("自然口语", MtStyles.label(MtStyles.NATURAL))
        assertEquals("亲昵称呼", MtStyles.label(MtStyles.AFFECTIONATE))
        assertEquals("忠实直译", MtStyles.label(MtStyles.FAITHFUL))
        assertTrue(MtStyles.instruction(MtStyles.AFFECTIONATE).contains("亲昵"))
        assertTrue(MtStyles.instruction(MtStyles.FAITHFUL).contains("直译"))
        assertEquals("", MtStyles.instruction("unknown"))
    }
}
