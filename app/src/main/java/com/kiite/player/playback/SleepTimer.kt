package com.kiite.player.playback

/**
 * 睡眠定时器：状态定义与纯计算。
 *
 * 为什么放在 playback 包而不是 ViewModel 里：
 * 定时必须和**播放器**同生命周期。放在 ViewModel 的 viewModelScope 里，一旦页面销毁、
 * 配置变更或系统回收 UI，定时就会无声消失——而 AudioPlayer 还在后台放，用户以为设了定时，
 * 结果一晚上都在响。这里只留纯逻辑，实际调度由 [PlaybackService] 持有。
 */

enum class SleepStopMode {
    /** 没有设置定时。 */
    OFF,

    /** 按分钟倒计时停止，可带渐停。 */
    DURATION,

    /** 播完当前章节（当前这一首）后停止。 */
    END_OF_TRACK,

    /** 播完当前作品（当前项目的最后一首）后停止。 */
    END_OF_WORK,
}

/**
 * @param remainingMs 仅 [SleepStopMode.DURATION] 有意义，剩余毫秒。
 * @param totalMs 本次定时设定的总时长，用于界面画剩余比例。
 * @param fadeMs 本次定时设定的渐停时长；0 表示硬停。
 */
data class SleepState(
    val mode: SleepStopMode = SleepStopMode.OFF,
    val remainingMs: Long = 0L,
    val totalMs: Long = 0L,
    val fadeMs: Long = 0L,
) {
    val active: Boolean get() = mode != SleepStopMode.OFF

    /** 是否已进入渐停区间（音量正在下降）。 */
    val fading: Boolean
        get() = mode == SleepStopMode.DURATION && fadeMs > 0L && remainingMs <= fadeMs

    companion object {
        val IDLE = SleepState()
    }
}

/** 倒计时一次 tick 的结果。 */
data class SleepStep(
    val remainingMs: Long,
    val volume: Float,
    /** 剩余时间已耗尽，调用方应暂停播放并清理定时。 */
    val done: Boolean,
)

object SleepMath {

    /** 渐停时长档位（毫秒）。 */
    val FADE_OPTIONS_MS: List<Long> = listOf(0L, 5_000L, 10_000L, 20_000L, 30_000L)

    /** 分钟档位（快捷 chips）。 */
    val MINUTE_OPTIONS: List<Int> = listOf(5, 10, 15, 30, 45, 60, 90)

    /** 自定义定时的下限（分钟）。更短的需求由「播完本章停」覆盖，秒级只会增加误触。 */
    const val CUSTOM_MIN_MINUTES: Int = 1

    /** 自定义定时的上限（分钟），24 小时。 */
    const val CUSTOM_MAX_MINUTES: Int = 24 * 60

    /**
     * 「时 + 分」换算成总分钟。
     *
     * 非法（空、负数、分钟 > 59、总时长越界）一律返回 null —— UI 据此禁用确认键，
     * 而不是弹一句错误提示：输入框里刚删到空就挨骂，是最烦人的那种表单。
     */
    fun customMinutes(hours: Int?, minutes: Int?): Int? {
        if (hours == null || minutes == null) return null
        if (hours < 0 || minutes !in 0..59) return null
        return (hours * 60 + minutes).takeIf { it in CUSTOM_MIN_MINUTES..CUSTOM_MAX_MINUTES }
    }

    /** 普通倒计时刷新间隔（非渐停区）。 */
    const val TICK_MS: Long = 200L

    /** 渐停区的刷新间隔：更细的步进让音量曲线平滑，避免可听见的台阶/爆音（D6）。 */
    const val FADE_TICK_MS: Long = 50L

    /** 最小渐停档位（毫秒），用于校验单步音量变化足够小。 */
    const val MIN_FADE_FOR_SMOOTHNESS_MS: Long = 5_000L

    /**
     * 下一次 tick 的间隔：进入渐停区后用更细的 [FADE_TICK_MS]，
     * 其余时候用 [TICK_MS] 省电。
     */
    fun tickIntervalMs(remainingMs: Long, fadeMs: Long): Long =
        if (fadeMs > 0L && remainingMs <= fadeMs) FADE_TICK_MS else TICK_MS

    /** 单次 tick 的音量变化幅度（0..1），用来验证渐停足够平滑。 */
    fun maxVolumeStep(fadeMs: Long, tickMs: Long = FADE_TICK_MS): Float {
        if (fadeMs <= 0L) return 0f
        return (tickMs.toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * 线性衰减的音量曲线。
     *
     * 用线性振幅而不是线性「感知音量」：睡眠场景下用户已经在半睡状态，
     * 线性振幅在最后几秒会掉得比较快，反而更容易让人察觉「声音突然没了」；
     * 实测下来线性足够平顺，也避免了曲线参数带来的额外调参成本。
     *
     * @return 0f..1f。fadeMs <= 0 时恒为 1f（硬停，不做音量处理）。
     */
    fun volumeAt(remainingMs: Long, fadeMs: Long): Float {
        if (fadeMs <= 0L) return 1f
        if (remainingMs >= fadeMs) return 1f
        if (remainingMs <= 0L) return 0f
        return (remainingMs.toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * 推进一次倒计时。
     *
     * 关键边界：[fadeMs] 大于 [totalMs] 时，第 0 秒就应当已经处于渐停区间，
     * 不允许出现 `remaining > fade` 但音量已经是 1 的假阴性；
     * 这里的实现天然满足——剩余时间不会超过总时长，[volumeAt] 只看剩余与渐停的相对大小。
     */
    fun step(remainingMs: Long, stepMs: Long, fadeMs: Long): SleepStep {
        val left = (remainingMs - stepMs).coerceAtLeast(0L)
        return SleepStep(
            remainingMs = left,
            volume = volumeAt(left, fadeMs),
            done = left <= 0L,
        )
    }

    /**
     * 剩余时间：向上取整到秒，避免 0.4 秒显示成 0:00 却还在响。
     *
     * 满 1 小时改用 `h:mm:ss`：定时放开到 24 小时以后，`m:ss` 会给出 `720:00` 这种读数，
     * 既不像时间也不像分钟数。分秒两段沿用旧格式，只有跨过 1 小时才多一节。
     */
    fun formatRemaining(ms: Long): String {
        val seconds = (ms.coerceAtLeast(0L) + 999L) / 1_000L
        val hours = seconds / 3_600L
        val minutes = (seconds % 3_600L) / 60L
        val rest = seconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, rest)
        } else {
            "%d:%02d".format(minutes, rest)
        }
    }

    fun fadeLabel(ms: Long): String = if (ms <= 0L) "不渐停" else "${ms / 1_000} 秒渐停"

    /** 播放页「定时停止」按钮上的文字。 */
    fun buttonLabel(state: SleepState): String = when (state.mode) {
        SleepStopMode.OFF -> "定时停止"
        SleepStopMode.DURATION ->
            (if (state.fadeMs > 0L && state.fading) "渐停 " else "定时 ") +
                formatRemaining(state.remainingMs)
        SleepStopMode.END_OF_TRACK -> "本章后停"
        SleepStopMode.END_OF_WORK -> "本作品后停"
    }
}

/**
 * 睡眠定时的规则仲裁（D6）：用代际号保证「不同停止规则不互相覆盖」。
 *
 * 场景：旧的倒计时协程刚好走到最后一步时，用户新设了「播完本章停」——
 * 旧协程若不加判断地 pause + 把状态清成 OFF，就会把刚设好的新规则吞掉。
 * 这里每次设定/清除规则都递增代际；只有与当前规则代际一致的完成回调才算数。
 */
class SleepArbiter {

    data class Rule(val mode: SleepStopMode = SleepStopMode.OFF, val generation: Int = 0)

    private var nextGeneration: Int = 0
    var current: Rule = Rule()
        private set

    fun armDuration(totalMs: Long, fadeMs: Long): Int {
        val gen = ++nextGeneration
        current = Rule(if (totalMs <= 0L) SleepStopMode.OFF else SleepStopMode.DURATION, gen)
        return gen
    }

    fun armStopAtItem(mode: SleepStopMode): Int {
        require(mode == SleepStopMode.END_OF_TRACK || mode == SleepStopMode.END_OF_WORK) {
            "播完停只支持 END_OF_TRACK / END_OF_WORK"
        }
        val gen = ++nextGeneration
        current = Rule(mode, gen)
        return gen
    }

    fun clear(): Int {
        val gen = ++nextGeneration
        current = Rule(SleepStopMode.OFF, gen)
        return gen
    }

    /** 某一代规则正常结束：只有它仍是当前规则时才清空并返回 true（可以去做暂停/恢复音量）。 */
    fun finish(generation: Int): Boolean {
        if (current.generation != generation || current.mode == SleepStopMode.OFF) return false
        val gen = ++nextGeneration
        current = Rule(SleepStopMode.OFF, gen)
        return true
    }
}
