package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 更新后「新功能演示教程」的触发规则与内容约束。
 *
 * 重点钉住几类会打扰用户的错误组合：盘没读完就弹、首启引导没走完就叠教程、
 * 已经看过当前版本还反复弹、降级安装被按着看教程。
 */
class FeatureTourTest {

    private val onboardingCur = 1
    private val tourCur = FEATURE_TOUR_VERSION

    @Test
    fun `盘还没读完时不弹教程`() {
        assertEquals(
            FeatureTourTrigger.NONE,
            featureTourTrigger(null, 0, onboardingCur, 0, tourCur),
        )
    }

    @Test
    fun `新装用户首启引导还没走完不弹教程`() {
        assertEquals(
            FeatureTourTrigger.NONE,
            featureTourTrigger(false, 0, onboardingCur, 0, tourCur),
        )
    }

    @Test
    fun `还在补条款页时不叠教程`() {
        assertEquals(
            FeatureTourTrigger.NONE,
            featureTourTrigger(true, 0, onboardingCur, 0, tourCur),
        )
    }

    @Test
    fun `老用户升级到带教程的版本时弹一次`() {
        assertEquals(
            FeatureTourTrigger.SHOW,
            featureTourTrigger(true, onboardingCur, onboardingCur, 0, tourCur),
        )
    }

    @Test
    fun `已经看过当前教程版本不再弹`() {
        assertEquals(
            FeatureTourTrigger.NONE,
            featureTourTrigger(true, onboardingCur, onboardingCur, tourCur, tourCur),
        )
    }

    @Test
    fun `降级安装或备份来自更新版本时不弹教程`() {
        assertEquals(
            FeatureTourTrigger.NONE,
            featureTourTrigger(true, onboardingCur, onboardingCur, tourCur + 1, tourCur),
        )
    }

    @Test
    fun `教程内容版本升级后老用户会再看到一次`() {
        assertEquals(
            FeatureTourTrigger.SHOW,
            featureTourTrigger(true, onboardingCur, onboardingCur, tourCur, tourCur + 1),
        )
    }

    @Test
    fun `教程步骤有稳定唯一 id 且每步都有内容`() {
        assertTrue(FEATURE_TOUR_STEPS.isNotEmpty())
        assertEquals(FEATURE_TOUR_STEPS.size, FEATURE_TOUR_STEPS.map { it.id }.distinct().size)
        FEATURE_TOUR_STEPS.forEach { step ->
            assertTrue("id 不能为空", step.id.isNotBlank())
            assertTrue("${step.id} 缺标签", step.tag.isNotBlank())
            assertTrue("${step.id} 缺标题", step.title.isNotBlank())
            assertTrue("${step.id} 正文太短", step.body.length >= 20)
            assertTrue("${step.id} 超过 3 条要点", step.tips.size in 1..3)
            step.tips.forEach { assertTrue("${step.id} 要点为空", it.isNotBlank()) }
        }
    }
}
