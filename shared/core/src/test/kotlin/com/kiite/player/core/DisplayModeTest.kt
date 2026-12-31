package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayModeTest {

    @Test
    fun `id 往返映射一致`() {
        DisplayMode.entries.forEach { mode ->
            assertEquals(mode, DisplayMode.of(mode.id))
        }
    }

    @Test
    fun `未知或空值回退融合`() {
        assertEquals(DisplayMode.FUSION, DisplayMode.of(null))
        assertEquals(DisplayMode.FUSION, DisplayMode.of(""))
        assertEquals(DisplayMode.FUSION, DisplayMode.of("unknown"))
    }
}
