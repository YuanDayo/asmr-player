package com.kiite.player.core

/**
 * 系统兼容自检（D5）：小米 / HyperOS 及 Android 通用权限说明与设置入口。
 *
 * 设计约束（来自计划书）：
 *  - 权限缺失时说明「为什么需要」与「去哪里开」，不笼统报错；
 *  - **不误导用户关闭全部系统保护**：只在后台播放/下载确实被中断时，针对单项调整即可；
 *  - 自启动等厂商私有设置无法可靠检测，如实标成「需手动确认」并给出路径。
 *
 * 纯数据与纯函数，方便 JVM 单测；真正的权限读取与跳转在设置页 UI 里做。
 */
enum class CompatAction {
    NOTIFICATION_SETTINGS,
    BATTERY_SETTINGS,
    OVERLAY_PERMISSION,
    APP_DETAILS,
    AUTOSTART_SETTINGS,
}

enum class CompatStatus(val label: String) {
    OK("已授权"),
    MISSING("未授权"),
    UNKNOWN("需手动确认"),
}

data class CompatItem(
    val id: String,
    val title: String,
    val status: CompatStatus,
    /** 为什么需要它 / 不授权会怎样（如实说明，不夸大）。 */
    val explanation: String,
    val actionLabel: String? = null,
    val action: CompatAction? = null,
    /** 手动设置路径等补充说明。 */
    val hint: String? = null,
)

data class CompatReport(
    val isXiaomi: Boolean,
    val items: List<CompatItem>,
    val note: String,
)

object SystemCompat {

    /** 固定提示：不鼓励一刀切关闭系统保护。 */
    const val NOTE =
        "不需要关闭全部系统保护。只有在后台播放或下载确实被系统中断时，再针对下面相关项单独调整即可。"

    const val AUTOSTART_HINT =
        "手动路径：设置 → 应用设置 → 应用管理 → 本应用 → 自启动 / 省电策略（或最近任务卡片长按锁定）。"

    /**
     * 是否小米系 ROM（MIUI / HyperOS）。只看厂商与 ROM 标识，做兼容引导的显示判断，
     * 不据此限制任何功能；其它品牌也能用通用权限检查。
     */
    fun isXiaomiRom(
        brand: String?,
        manufacturer: String?,
        incremental: String?,
        display: String?,
    ): Boolean {
        val b = brand.orEmpty().lowercase()
        val m = manufacturer.orEmpty().lowercase()
        val rom = (incremental.orEmpty() + " " + display.orEmpty()).lowercase()
        return b.contains("xiaomi") || b.contains("redmi") || b.contains("poco") ||
            m.contains("xiaomi") || rom.contains("hyperos") || rom.contains("miui")
    }

    /**
     * 生成权限/兼容自检清单。
     * @param batteryWhitelisted null 表示系统没给出可读状态（如实标成需手动确认）。
     */
    fun build(
        notificationGranted: Boolean,
        batteryWhitelisted: Boolean?,
        overlayGranted: Boolean,
        isXiaomi: Boolean,
    ): CompatReport {
        val items = ArrayList<CompatItem>(4)
        items += CompatItem(
            id = "notification",
            title = "通知权限",
            status = if (notificationGranted) CompatStatus.OK else CompatStatus.MISSING,
            explanation = if (notificationGranted) {
                "下载进度与后台播放的控制通知可以正常显示。"
            } else {
                "Android 13 起未授权时系统不会显示下载进度/播放控制通知；下载和播放本身仍会进行，但看不到进度、也不便从通知栏暂停。"
            },
            actionLabel = if (notificationGranted) null else "去开启通知权限",
            action = if (notificationGranted) null else CompatAction.NOTIFICATION_SETTINGS,
        )
        items += CompatItem(
            id = "battery",
            title = "后台省电限制",
            status = when (batteryWhitelisted) {
                true -> CompatStatus.OK
                false -> CompatStatus.MISSING
                null -> CompatStatus.UNKNOWN
            },
            explanation = when (batteryWhitelisted) {
                true -> "本应用已在系统省电白名单中，锁屏后后台播放与下载更不容易被中断。"
                false -> "系统省电优化可能限制锁屏后的后台播放或下载。如果遇到过中途停止，可把本应用设为「无限制」；不需要时可以保持现状。"
                null -> "当前系统没有返回可读的省电白名单状态。若锁屏后播放/下载会被中断，可在电池设置里查看本应用是否被限制。"
            },
            actionLabel = if (batteryWhitelisted == true) "查看电池设置" else "打开电池设置",
            action = CompatAction.BATTERY_SETTINGS,
        )
        items += CompatItem(
            id = "overlay",
            title = "悬浮窗（桌面歌词）",
            status = if (overlayGranted) CompatStatus.OK else CompatStatus.MISSING,
            explanation = if (overlayGranted) {
                "已允许显示在其他应用上层，桌面歌词悬浮窗可以正常使用。"
            } else {
                "只有使用「桌面歌词」悬浮窗时才需要这个权限；不用悬浮窗可以不授权，不影响曲库、播放与下载。"
            },
            actionLabel = if (overlayGranted) "查看悬浮窗权限" else "去开启悬浮窗权限",
            action = CompatAction.OVERLAY_PERMISSION,
        )
        if (isXiaomi) {
            items += CompatItem(
                id = "autostart",
                title = "自启动 / 后台运行（HyperOS / MIUI）",
                status = CompatStatus.UNKNOWN,
                explanation = "小米系统可能对后台任务做额外限制。只有当你发现锁屏后播放或下载被系统中断时，才需要允许本应用自启动或把省电策略设为「无限制」；正常使用无需改动。",
                actionLabel = "打开自启动设置",
                action = CompatAction.AUTOSTART_SETTINGS,
                hint = AUTOSTART_HINT,
            )
        }
        items += CompatItem(
            id = "app_details",
            title = "应用系统设置",
            status = CompatStatus.UNKNOWN,
            explanation = "需要手动调整其它权限（存储、电池、通知等）时，可以从这里进入系统的应用详情页。",
            actionLabel = "打开应用详情",
            action = CompatAction.APP_DETAILS,
        )
        return CompatReport(isXiaomi = isXiaomi, items = items, note = NOTE)
    }
}
