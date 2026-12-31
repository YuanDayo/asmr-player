package com.kiite.player.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** D5：系统兼容自检文案与条目的纯逻辑测试。 */
class SystemCompatTest {

    @Test
    fun `识别小米与红米 POCO 以及 HyperOS MIUI 标识`() {
        assertTrue(SystemCompat.isXiaomiRom("Xiaomi", "Xiaomi", "V816.0.1", "HyperOS"))
        assertTrue(SystemCompat.isXiaomiRom("Redmi", "Xiaomi", "TKQ1", "MIUI 14"))
        assertTrue(SystemCompat.isXiaomiRom("POCO", "Xiaomi", "", ""))
        assertTrue(SystemCompat.isXiaomiRom("unknown", "unknown", "OS3.0", "HyperOS 3"))
        assertTrue(SystemCompat.isXiaomiRom("unknown", "unknown", "V14", "MIUI"))
        assertFalse(SystemCompat.isXiaomiRom("samsung", "samsung", "UP1A", "One UI"))
        assertFalse(SystemCompat.isXiaomiRom(null, null, null, null))
    }

    @Test
    fun `权限缺失时给出原因与系统设置入口 已授权则不催办`() {
        val report = SystemCompat.build(
            notificationGranted = false,
            batteryWhitelisted = false,
            overlayGranted = false,
            isXiaomi = false,
        )
        val notif = report.items.first { it.id == "notification" }
        assertEquals(CompatStatus.MISSING, notif.status)
        assertEquals(CompatAction.NOTIFICATION_SETTINGS, notif.action)
        assertNotNull(notif.actionLabel)
        assertTrue(notif.explanation.contains("下载") && notif.explanation.contains("仍会进行"))

        val battery = report.items.first { it.id == "battery" }
        assertEquals(CompatStatus.MISSING, battery.status)
        assertEquals(CompatAction.BATTERY_SETTINGS, battery.action)

        val overlay = report.items.first { it.id == "overlay" }
        assertEquals(CompatStatus.MISSING, overlay.status)
        assertEquals(CompatAction.OVERLAY_PERMISSION, overlay.action)
        assertTrue("悬浮窗只影响桌面歌词", overlay.explanation.contains("桌面歌词"))

        // 非小米设备不显示自启动条目
        assertTrue(report.items.none { it.id == "autostart" })
        // 通用应用详情入口始终存在
        assertEquals(CompatAction.APP_DETAILS, report.items.first { it.id == "app_details" }.action)

        val allGranted = SystemCompat.build(
            notificationGranted = true,
            batteryWhitelisted = true,
            overlayGranted = true,
            isXiaomi = false,
        )
        val n2 = allGranted.items.first { it.id == "notification" }
        assertEquals(CompatStatus.OK, n2.status)
        assertEquals(null, n2.action)
        assertTrue(allGranted.items.first { it.id == "overlay" }.explanation.contains("可以正常使用"))
        assertEquals(CompatStatus.OK, allGranted.items.first { it.id == "battery" }.status)
    }

    @Test
    fun `电池白名单状态未知时如实标为需手动确认`() {
        val report = SystemCompat.build(true, batteryWhitelisted = null, overlayGranted = true, isXiaomi = false)
        val battery = report.items.first { it.id == "battery" }
        assertEquals(CompatStatus.UNKNOWN, battery.status)
        assertEquals(CompatAction.BATTERY_SETTINGS, battery.action)
        assertTrue(battery.explanation.contains("没有返回"))
    }

    @Test
    fun `小米设备补充自启动条目且给出可照做的手动路径`() {
        val report = SystemCompat.build(
            notificationGranted = false,
            batteryWhitelisted = false,
            overlayGranted = false,
            isXiaomi = true,
        )
        assertTrue(report.isXiaomi)
        val auto = report.items.first { it.id == "autostart" }
        assertEquals(CompatStatus.UNKNOWN, auto.status)
        assertEquals(CompatAction.AUTOSTART_SETTINGS, auto.action)
        assertNotNull(auto.hint)
        assertTrue(auto.hint!!.contains("自启动"))
        // 只有被中断时才需要调整，正常使用无需改动
        assertTrue(auto.explanation.contains("被系统中断"))
        assertTrue(auto.explanation.contains("正常使用无需改动"))
    }

    @Test
    fun `说明文案不误导用户关闭全部系统保护`() {
        listOf(false, true).forEach { xiaomi ->
            val report = SystemCompat.build(false, false, false, xiaomi)
            assertTrue(report.note.contains("不需要关闭全部系统保护"))
            // 所有说明里不出现「全部关闭 / 关闭所有保护」这类误导性建议
            report.items.forEach { item ->
                assertFalse(item.explanation.contains("关闭全部"))
                assertFalse(item.explanation.contains("关闭所有"))
            }
        }
    }
}
