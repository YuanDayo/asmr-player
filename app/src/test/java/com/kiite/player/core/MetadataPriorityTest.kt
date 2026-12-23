package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** C3：手动编辑 > DLsite > 文件夹；DLsite 刷新不能盖掉手动值。 */
class MetadataPriorityTest {

    @Test
    fun `标题优先级 手动高于DLsite高于文件夹`() {
        val manual = MetadataPriority.title("我的名字", "DLsite 标题", "RJ001 文件夹")
        assertEquals("我的名字", manual.value)
        assertEquals(MetaSource.MANUAL, manual.source)

        val dlsite = MetadataPriority.title("  ", "DLsite 标题", "RJ001 文件夹")
        assertEquals("DLsite 标题", dlsite.value)
        assertEquals(MetaSource.DLSITE, dlsite.source)

        val scan = MetadataPriority.title("", "  ", "RJ001 文件夹")
        assertEquals("RJ001 文件夹", scan.value)
        assertEquals(MetaSource.SCAN, scan.source)
    }

    @Test
    fun `DLsite 重新抓取后手动标题仍然生效`() {
        val manual = "我改过的名字"
        assertEquals("我改过的名字", MetadataPriority.title(manual, "旧标题", "RJ001").value)
        assertEquals("我改过的名字", MetadataPriority.title(manual, "抓回来的新标题", "RJ001").value)
        assertEquals(MetaSource.MANUAL, MetadataPriority.title(manual, null, "RJ001").source)
    }

    @Test
    fun `简介优先级与空值`() {
        val manual = MetadataPriority.synopsis("手写简介", "DLsite 简介")
        assertEquals("手写简介", manual!!.value)
        assertEquals(MetaSource.MANUAL, manual.source)

        val dl = MetadataPriority.synopsis("", "DLsite 简介")
        assertEquals("DLsite 简介", dl!!.value)
        assertEquals(MetaSource.DLSITE, dl.source)

        assertNull(MetadataPriority.synopsis("", null))
        assertNull(MetadataPriority.synopsis("   ", "  "))
    }

    @Test
    fun `只有手动来源可恢复自动`() {
        assertTrue(MetadataPriority.canRestore(MetaSource.MANUAL))
        assertFalse(MetadataPriority.canRestore(MetaSource.DLSITE))
        assertFalse(MetadataPriority.canRestore(MetaSource.SCAN))
    }
}
