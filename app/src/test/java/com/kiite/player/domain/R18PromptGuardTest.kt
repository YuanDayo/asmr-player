package com.kiite.player.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「隐藏 R18」提示的幂等守卫：下载完成与 DLsite 识别两条链路共用同一个键，
 * 同一作品短时间只能提示一次，不同作品互不影响。
 */
class R18PromptGuardTest {

    @Test
    fun `同一作品在时间窗内只提示一次`() {
        val t = 1_000L
        assertTrue(R18PromptGuard.tryClaim("RJ900001", t))
        assertFalse(R18PromptGuard.tryClaim("rj900001", t + 10_000L))
    }

    @Test
    fun `超过时间窗后允许再次提示`() {
        val t = 2_000L
        assertTrue(R18PromptGuard.tryClaim("RJ900002", t))
        assertTrue(R18PromptGuard.tryClaim("RJ900002", t + 61_000L))
    }

    @Test
    fun `不同作品互不影响`() {
        val t = 3_000L
        assertTrue(R18PromptGuard.tryClaim("RJ900003", t))
        assertTrue(R18PromptGuard.tryClaim("RJ900004", t))
    }

    @Test
    fun `空键不提示`() {
        assertFalse(R18PromptGuard.tryClaim("   ", 4_000L))
    }
}
