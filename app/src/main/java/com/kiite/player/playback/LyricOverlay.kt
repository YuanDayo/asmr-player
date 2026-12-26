package com.kiite.player.playback

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import androidx.compose.ui.graphics.toArgb
import android.os.Build
import android.provider.Settings
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.kiite.player.R
import com.kiite.player.core.OverlayGeometry
import com.kiite.player.core.ParsedScript
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 台本悬浮窗（桌面歌词）：播放时把当前台本行投到桌面上。
 *
 * 用应用上下文直接挂 WindowManager（TYPE_APPLICATION_OVERLAY），不需要单独 Service ——
 * 播放本身由前台 Service 保活进程，悬浮窗随进程存活。需要「显示在其他应用上层」权限，
 * 未授权时 show() 静默无效（设置页 / 播放页在开启前会先引导授权）。
 *
 * 交互：
 * - 按住文本区拖动 = 移动窗口，松手时贴边吸附；拖动与恢复都经 [OverlayGeometry.clamp]，
 *   永远落在可视区（刘海/状态栏以下），不会「拖到屏幕外就找不回来」；
 * - 轻点文本区 = 展开/收起控制条（A− / 百分比 / A+ / 回 App / 收成球 / 关闭），6 秒无操作自动收起；
 * - **双击文本区 = 回到 App**（浮窗在桌面时不用再去切后台）；
 * - 右下角 ◢ 手柄拖动 = 直接调整窗口大小（宽高同时可调，字号不变，能显示更多字）；
 * - 控制条上的「球」= 收成悬浮球：桌面上只留一个小圆点，点一下立刻展开回歌词；
 * - 关闭 = 摘掉窗口并回调 [onRequestClose]（由 ViewModel 把设置关掉，免得再自己挂回来）；
 * - 字号 / 尺寸 / 收起状态 / 位置分别通过 [onScaleChange] / [onSizeChange] /
 *   [onCollapsedChange] / [onPositionChange] 持久化，启动时由宿主灌回来。
 *
 * 内容：
 * - 顶部一行小字显示曲名（台本解析结果里没有章节结构，这一行就是「这是哪一部」）；
 * - 右侧显示当前句还剩几秒，底部一道 2dp 细进度条跟着走；
 * - 没有时间轴台本时不再是「一行空白」：显示曲名 + 一句说明。
 */
class LyricOverlayController(context: Context) {

    companion object {
        private const val MIN_SCALE = 0.7f
        private const val MAX_SCALE = 1.8f
        private const val STEP = 0.1f
        private const val BASE_CURRENT_SP = 15f
        private const val BASE_NEXT_SP = 12f
        private const val BASE_META_SP = 10f
        private const val CONTROLS_TIMEOUT_MS = 6000L
        private const val MIN_WIDTH_DP = 150f
        private const val MIN_HEIGHT_DP = 84f
        private const val DEFAULT_WIDTH_DP = 240f
        private const val DEFAULT_HEIGHT_DP = 136f
        private const val CONTROLS_HEIGHT_DP = 66
        private const val HANDLE_DP = 26
        private const val BALL_DP = 46
        /** 顶部小标那一行占的高度（dp），算正文可用行数时要扣掉。 */
        private const val META_ROW_DP = 28
        private const val PROGRESS_DP = 2
        /** 松手时离左右边缘多近就吸过去（dp）。 */
        private const val SNAP_DP = 10
        /** 长句字号自适应：每次收缩 5%，下限为基础字号的 72%。 */
        private const val FIT_STEP = 0.05f
        private const val FIT_MIN = 0.72f
        /** 与 TextView.setLineSpacing(0f, 1.2f) 保持一致。 */
        private const val LINE_SPACING_MULT = 1.2f
    }

    private val appContext = context.applicationContext
    private val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = appContext.resources.displayMetrics.density

    private var params: WindowManager.LayoutParams? = null
    /** 当前挂在窗口上的 View（展开的歌词框，或收起后的悬浮球）。 */
    private var attached: View? = null

    private var expanded: FrameLayout? = null
    private var ball: View? = null
    private var textCurrent: TextView? = null
    private var textNext: TextView? = null
    /** 上一句：参考图里是「上灰 / 中亮 / 下灰」的三段式，用户能看出歌词在往哪走。 */
    private var textPrev: TextView? = null
    /** 当前句左侧那条主色竖条（和 App 里 SectionCard 的强调条同一种语言）。 */
    private var accentBar: View? = null
    /** 主题强调色（AccentColor 解析后的 ARGB）。 */
    private var accentColor: Int = 0xFFA9AEE0.toInt()
    private var metaRow: LinearLayout? = null
    private var textMeta: TextView? = null
    private var textRemain: TextView? = null
    private var progressTrack: View? = null
    private var progressFill: View? = null
    private var controlsBox: View? = null
    private var labelScale: TextView? = null
    /** 卡片外壳与右下缩放角：纯歌词模式下要一起藏掉。 */
    private var frameView: FrameLayout? = null
    private var resizeHandle: View? = null
    /** 「只显示歌词」：隐去曲名、时间、控制条、进度条和底板，只留文字。 */
    private var lyricsOnly: Boolean = false

    /** 底色/描边需要跟着主题改，得留着引用（视图是复用的，不重建）。 */
    private var frameBg: GradientDrawable? = null
    private var ballBg: GradientDrawable? = null
    /** 跟随主题着色的文字：控制条 / 手柄（三行歌词由 applyLyricStyle 单独着色）。 */
    private val tintControl = ArrayList<TextView>()
    /** 控制条上的图标按钮：ImageView 不能改文字色，只能刷 colorFilter。 */
    private val tintIcons = ArrayList<ImageView>()
    /** 用主色（不是控制色）的图标：悬浮球上的音符。 */
    private val tintPrimaryIcons = ArrayList<ImageView>()

    private var darkTheme: Boolean = true

    private var lastShownLine: Int = -2
    private var lastFallback: String? = null
    // 最近一次 update 的入参：show() 挂上窗口后立即重放，避免窗口先空着等下一个 tick
    private var lastScript: ParsedScript? = null
    private var lastPos: Long = 0L
    private var lastTitle: String? = null
    /** 最近一次的总时长：窗口重挂时用来恢复「00:23 / 04:12」。 */
    private var lastDuration: Long = 0L
    /** 上一次算出来的进度（0..1，-1 = 未知），只有变化超过 1% 才重新布宽度。 */
    private var progressFrac: Float = -1f
    /** 上一次看到的屏幕尺寸：横竖屏切换 / 改分辨率后用它发现「该重新钳制了」。 */
    private var lastScreenW: Int = 0
    private var lastScreenH: Int = 0
    /** 可用区域（px）缓存：拖动时每帧都要钳制，不能每帧去查 currentWindowMetrics。 */
    private var areaW: Int = 0
    private var areaH: Int = 0

    private var scale: Float = 1.0f
    /** 正文区宽高（不含展开后的控制条）。 */
    private var widthPx: Int = 0
    private var heightPx: Int = 0
    /** applyTextMetrics 算出的当前句可用宽高与行数上限，字号自适应按它判定。 */
    private var curAvailW: Float = 0f
    private var curAvailH: Float = 0f
    private var curMaxLines: Int = 1
    private var collapsed: Boolean = false
    /** 窗口位置：收起/展开切换时窗口要重新 addView，位置得自己记住。 */
    private var posX: Int = Int.MIN_VALUE
    private var posY: Int = Int.MIN_VALUE

    /** 用户在浮窗上点了「关闭」：由宿主把 lyricOverlay 设置关掉。 */
    var onRequestClose: (() -> Unit)? = null

    /** 用户调了字号：由宿主持久化（0.7–1.8）。 */
    var onScaleChange: ((Float) -> Unit)? = null

    /** 用户切了「只显示歌词」：由宿主写进设置，再经 setAppearance 回来生效。 */
    var onLyricsOnlyToggle: ((Boolean) -> Unit)? = null

    /** 用户拖拽缩放了窗口：由宿主持久化（dp）。 */
    var onSizeChange: ((Float, Float) -> Unit)? = null

    /** 用户把窗口收成了悬浮球（或从球展开）：由宿主持久化。 */
    var onCollapsedChange: ((Boolean) -> Unit)? = null

    /** 用户拖动完窗口：由宿主持久化（dp，相对屏幕左上角）。 */
    var onPositionChange: ((Int, Int) -> Unit)? = null

    /** 用户双击浮窗想回 App：由宿主把 Activity 拉到前台。 */
    var onRequestOpenApp: (() -> Unit)? = null

    val shown: Boolean get() = attached != null

    init {
        widthPx = dp(DEFAULT_WIDTH_DP.roundToInt())
        heightPx = dp(DEFAULT_HEIGHT_DP.roundToInt())
        posX = dp(24)
        posY = dp(160)
    }

    fun show() {
        if (attached != null) return
        if (!Settings.canDrawOverlays(appContext)) {
            android.util.Log.w("KiiteLyric", "show(): 没有「显示在其他应用上层」权限")
            return
        }
        if (params == null) {
            params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                // 给窗口起个名字：dumpsys window 里就能看到它，调试位置/尺寸时不用猜
                title = "KiiteLyricOverlay"
                x = posX
                y = posY
            }
        }
        // 先按设置里的尺寸/字号准备好，再挂窗口，避免先闪一下默认大小
        if (collapsed) attachBall() else attachExpanded()
        applyTextScale()
        update(lastScript, lastPos, lastTitle, lastDuration)
        // 浮窗位置没有任何界面能显示（连 uiautomator 都看不到它），出问题时只能靠日志
        if (areaW <= 0 || areaH <= 0) refreshArea()
        android.util.Log.i(
            "KiiteLyric",
            "show px=$posX,$posY size=${windowWidthPx()}x${windowHeightPx()} " +
                "area=${areaW}x${areaH} collapsed=$collapsed",
        )
    }

    fun hide() {
        val v = attached
        attached = null
        if (v != null) runCatching { wm.removeView(v) }
        params = null
        lastShownLine = -2
        lastFallback = null
        // 进度条下次重新挂窗时要从头量宽度
        progressFrac = -1f
        // 视图实例留着复用（下次 show 直接 addView），只把控制条收起来
        controlsBox?.visibility = View.GONE
    }

    /** 设置里读出 / A± 手动调的字号倍率（不含随窗口大小的缩放）。 */
    fun setScale(value: Float) {
        val clamped = value.coerceIn(MIN_SCALE, MAX_SCALE)
        if (abs(clamped - scale) < 0.001f) return
        scale = clamped
        applyTextScale()
    }

    /** 应用窗口尺寸（dp）：拖拽手柄松手后 / 启动时从设置读出。 */
    fun setSize(widthDp: Float, heightDp: Float) {
        val w = dp(max(MIN_WIDTH_DP, widthDp).roundToInt())
        val h = dp(max(MIN_HEIGHT_DP, heightDp).roundToInt())
        if (w == widthPx && h == heightPx) return
        widthPx = w
        heightPx = h
        // 字号跟着窗口宽度走，宽度变了字号也要重算
        applyTextScale()
        // 窗口变大后右边缘可能被顶出屏幕：位置得跟着重新钳制
        applyClampAndLayout()
    }

    /**
     * 恢复上次停放的位置（dp）。负值 = 没存过，保持现在的默认位置。
     *
     * 会先钳制再写：存的是旧屏幕的坐标（换过分辨率、转过屏），直接套上去可能已经越界。
     */
    fun setPosition(xDp: Int, yDp: Int) {
        if (xDp < 0 || yDp < 0) return
        val target = clampPosition(dp(xDp), dp(yDp))
        if (target.x == posX && target.y == posY) return
        posX = target.x
        posY = target.y
        pushPosition()
    }

    /**
     * 外观跟随 App 的深浅色。
     *
     * 深色下与原来的「深灰底白字」完全一致（editorial 皮肤不会因此变样）；
     * 浅色下换成浅底深字 —— 桌面歌词是盖在别人界面上的，浅色主题里还挂一块黑玻璃最扎眼。
     */
    fun setAppearance(
        dark: Boolean,
        skinStyle: String,
        accentId: String = "default",
        lyricsOnly: Boolean = false,
    ) {
        val accent = com.kiite.player.ui.theme.AccentColor.of(accentId)
        val resolved = if (accent == com.kiite.player.ui.theme.AccentColor.DEFAULT) {
            // 跟随皮肤：用看板娘那支灰紫，和默认皮肤的观感最接近
            if (dark) 0xFFA9AEE0.toInt() else 0xFF565C9E.toInt()
        } else {
            (if (dark) accent.dark else accent.light).toArgb()
        }
        val lyricsChanged = this.lyricsOnly != lyricsOnly
        this.lyricsOnly = lyricsOnly
        if (darkTheme == dark && accentColor == resolved && !lyricsChanged) return
        darkTheme = dark
        accentColor = resolved
        applyAppearance()
        if (lyricsChanged) applyChrome()
    }

    /**
     * 纯歌词模式：只留文字，底板、曲名行、控制条、进度条、缩放手柄全部藏掉。
     *
     * 描边与文字方向相反：浅色主题 = 深色字 + 浅色描边，深色主题 = 浅色字 + 深色描边，
     * 这样即使在纯色桌面/壁纸上也能靠描边勾出轮廓。
     */
    private fun applyChrome() {
        val on = lyricsOnly
        frameView?.background = if (on) null else frameBg
        controlsBox?.visibility = if (on) View.GONE else View.VISIBLE
        resizeHandle?.visibility = if (on) View.GONE else View.VISIBLE
        progressTrack?.visibility = if (on) View.GONE else View.VISIBLE
        if (on) metaRow?.visibility = View.GONE else refreshMetaVisibility()
        applyLyricStyle()
        applyTextMetrics()
        fitCurrentLine()
        // 纯歌词模式为腾高度把上一句/下一句藏过，切回来要按当前句子重算一遍
        lastShownLine = -2
        update(lastScript, lastPos, lastTitle, lastDuration)
    }

    /**
     * 三行歌词的配色：跟随主题（深色主题浅字、浅色主题深字）。
     * 纯歌词模式与卡片模式共用文字色，区别在描边与阴影方向。
     */
    private fun lyricCurrentColor(): Int = textPrimaryColor()
    private fun lyricNextColor(): Int = textSecondaryColor()
    private fun lyricPrevColor(): Int = textFaintColor()

    /** 按当前模式给三行歌词刷颜色、描边与阴影。 */
    private fun applyLyricStyle() {
        val on = lyricsOnly
        // 描边与文字反相：浅色主题深字配浅描边，深色主题浅字配深描边
        val outline = if (darkTheme) 0xE6000000.toInt() else 0xE6FFFFFF.toInt()
        val shadowRadius = if (on) 3.5f * density else 0f
        val shadowColor = when {
            !on -> 0
            darkTheme -> 0x99000000.toInt()
            else -> 0x99FFFFFF.toInt()
        }
        listOfNotNull(textCurrent, textNext, textPrev).forEach { v ->
            v.setTextColor(
                when (v) {
                    textCurrent -> lyricCurrentColor()
                    textNext -> lyricNextColor()
                    else -> lyricPrevColor()
                },
            )
            if (v is OutlinedTextView) {
                v.outlineColor = outline
                v.outlineWidth = if (on) max(1.5f * density, v.textSize * 0.08f) else 0f
            }
            v.setShadowLayer(shadowRadius, 0f, if (on) density else 0f, shadowColor)
            v.invalidate()
        }
    }

    /**
     * 跟窗口宽度成比例的字号缩放：默认宽 240dp 时是 1.0×，
     * 拖到 360dp ≈ 1.5×、拖到 180dp ≈ 0.75×。这样「拖大 = 字更大」符合直觉。
     * 夹在 0.55–2.6 之间，避免极端尺寸下字小到看不清或大到溢出。
     */
    private fun sizeScale(): Float =
        (widthPx / (DEFAULT_WIDTH_DP * density)).coerceIn(0.55f, 2.6f)

    /** 实际生效倍率 = 手动倍率 × 窗口尺寸倍率。 */
    private fun effectiveScale(): Float = (scale * sizeScale()).coerceIn(0.5f, 3.2f)

    /** 收起为悬浮球 / 从球展开。 */
    fun setCollapsed(value: Boolean) {
        if (collapsed == value) return
        collapsed = value
        if (params != null) switchMode()
    }

    private fun applyTextScale() {
        val eff = effectiveScale()
        textCurrent?.textSize = BASE_CURRENT_SP * eff
        textNext?.textSize = BASE_NEXT_SP * eff
        textPrev?.textSize = BASE_NEXT_SP * eff
        // 竖条高度跟一行字走：字号变了不重算，它会和当前句错位
        accentBar?.let { v ->
            (v.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                lp.height = (BASE_CURRENT_SP * eff * density * 1.55f).roundToInt()
                v.layoutParams = lp
            }
        }
        textMeta?.textSize = BASE_META_SP * eff.coerceAtMost(1.4f)
        textRemain?.textSize = BASE_META_SP * eff.coerceAtMost(1.4f)
        // 控制条上的百分比显示的是「手动倍率」（A± 的值），尺寸带来的缩放不混进来，免得看不懂
        labelScale?.text = (scale * 100).roundToInt().toString() + "%"
        applyTextMetrics()
        applyLyricStyle()
        fitCurrentLine()
    }

    /**
     * 长句自动收缩：以当前倍率算出的字号为上限，放不下时按 5% 步长向下收缩，
     * 下限 0.72 × 基础字号；仍放不下才交给 maxLines + 省略号截断。
     * 只缩当前句，短句恢复原字号，不自动放大。
     */
    private fun fitCurrentLine() {
        val cur = textCurrent ?: return
        val eff = effectiveScale()
        val basePx = BASE_CURRENT_SP * eff * appContext.resources.displayMetrics.scaledDensity
        val text = cur.text?.toString().orEmpty()
        var factor = 1f
        if (text.isNotEmpty() && curAvailW > 1f && curAvailH > 1f && curMaxLines > 0) {
            while (factor > FIT_MIN + 1e-4f && !fitsCurrentLine(text, basePx * factor)) {
                factor = (factor - FIT_STEP).coerceAtLeast(FIT_MIN)
            }
        }
        cur.setTextSize(TypedValue.COMPLEX_UNIT_PX, (basePx * factor).coerceAtLeast(1f))
        if (cur is OutlinedTextView) {
            cur.outlineWidth = if (lyricsOnly) max(1.5f * density, cur.textSize * 0.08f) else 0f
        }
        // 竖条跟当前句的实际字号对齐
        accentBar?.let { v ->
            (v.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                val h = if (lyricsOnly) (cur.textSize * 1.55f).roundToInt()
                else (BASE_CURRENT_SP * eff * density * 1.55f).roundToInt()
                if (lp.height != h) {
                    lp.height = h
                    v.layoutParams = lp
                }
            }
        }
    }

    private fun fitsCurrentLine(text: String, sizePx: Float): Boolean {
        val cur = textCurrent ?: return true
        val tp = TextPaint(cur.paint).apply { textSize = sizePx }
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, tp, (curAvailW * 0.985f).roundToInt().coerceAtLeast(1))
            .setIncludePad(false)
            .setLineSpacing(0f, LINE_SPACING_MULT)
            .build()
        if (layout.lineCount > curMaxLines) return false
        if (layout.height > curAvailH + 1f) return false
        return true
    }

    /**
     * 窗口是固定尺寸的：按「可用高度 ÷ 行高」算正文最多能放几行，
     * 超过就省略号截断，不会出现文字被窗口边缘硬切一半的情况。
     * 字号随窗口缩放后行高变了，所以每次改尺寸/字号都要重算。
     */
    private fun applyTextMetrics() {
        val cur = textCurrent ?: return
        val next = textNext ?: return
        val eff = effectiveScale()
        // 顶部小标与控制条都不是正文，得从可用高度里扣掉
        val metaH = if (metaRow?.visibility == View.VISIBLE) dp(META_ROW_DP) else 0
        val ctrlH = if (controlsVisible()) dp(CONTROLS_HEIGHT_DP) else 0
        val avail = heightPx - dp(9 + 8) - metaH - ctrlH
        val lineH = (BASE_CURRENT_SP * eff * density * 1.4f).coerceAtLeast(1f)
        // 下一句要占几行：中文按「一个字符 ≈ 一个字号宽」粗估，最多 2 行
        val nextText = if (next.visibility == View.VISIBLE) next.text?.toString().orEmpty() else ""
        val nextLines = if (nextText.isEmpty()) {
            0
        } else {
            val charW = (BASE_NEXT_SP * eff * density).coerceAtLeast(1f)
            val perLine = ((widthPx - dp(26)) / charW).toInt().coerceAtLeast(1)
            ((nextText.length + perLine - 1) / perLine).coerceIn(1, 2)
        }
        var nextH = nextLines * BASE_NEXT_SP * eff * density * 1.4f
        val prevText = textPrev
        var prevOn = prevText?.visibility == View.VISIBLE
        var prevH = if (prevOn) BASE_NEXT_SP * eff * density * 1.4f else 0f
        // 高度不够时按「先丢上一句、再丢下一句」让位：
        // 之前只算 maxLines 不管溢出，字号调大或窗口拖小，下一句就会被卡片下沿切掉半行。
        var lines = ((avail - nextH - prevH) / lineH).toInt()
        if (lines < 1 && prevOn) {
            prevText?.visibility = View.GONE
            prevOn = false
            prevH = 0f
            lines = ((avail - nextH) / lineH).toInt()
        }
        if (lines < 1 && nextLines > 0) {
            next.visibility = View.GONE
            nextH = 0f
            lines = (avail / lineH).toInt()
        }
        val finalLines = lines.coerceIn(1, 12)
        cur.maxLines = finalLines
        // 供 fitCurrentLine 判定：当前句可用宽度（扣掉左右内边距与主色竖条）、可用高度、行数上限
        curAvailW = (widthPx - dp(16 + 13 + 3 + 10)).toFloat().coerceAtLeast(1f)
        curAvailH = (avail - nextH - prevH).coerceAtLeast(1f)
        curMaxLines = finalLines
    }

    private fun controlsVisible(): Boolean = controlsBox?.visibility == View.VISIBLE

    private fun windowHeight(): Int =
        heightPx + if (controlsVisible()) dp(CONTROLS_HEIGHT_DP) else 0

    /** 当前挂在屏幕上的那个窗口的宽（收起时是球，展开时是正文宽度）。 */
    private fun windowWidthPx(): Int = if (collapsed) dp(BALL_DP) else widthPx

    private fun windowHeightPx(): Int = if (collapsed) dp(BALL_DP) else windowHeight()

    /** 把当前尺寸/位置写回窗口（尺寸或控制条变化后调用）。 */
    private fun relayout() {
        val p = params ?: return
        val v = attached ?: return
        if (collapsed) return
        p.width = widthPx
        p.height = windowHeight()
        runCatching { wm.updateViewLayout(v, p) }
    }

    // ---------- 位置：钳制 / 吸附 / 落盘 ----------

    /**
     * 顶部安全区：状态栏高度与刘海取较大者。
     *
     * 悬浮窗压不进状态栏（系统栏永远在它上面），所以那一条高度的位置是「看得见但摸不到」的
     * —— 允许拖进去就等于让窗口上半截凭空消失。
     */
    private val safeTopPx: Int by lazy {
        val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                wm.currentWindowMetrics.windowInsets.displayCutout?.safeInsetTop
            }.getOrNull() ?: 0
        } else {
            0
        }
        val statusBar = runCatching {
            val id = appContext.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) appContext.resources.getDimensionPixelSize(id) else 0
        }.getOrDefault(0)
        max(cutout, statusBar).coerceAtLeast(0)
    }

    private fun clampPosition(x: Int, y: Int): OverlayGeometry.Pos {
        if (areaW <= 0 || areaH <= 0) refreshArea()
        return OverlayGeometry.clamp(
            x = x,
            y = y,
            screenW = areaW,
            screenH = areaH,
            w = windowWidthPx(),
            h = windowHeightPx(),
        )
    }

    /**
     * 窗口真正能放的区域（px），缓存起来。
     *
     * 不能直接用 displayMetrics：`TYPE_APPLICATION_OVERLAY` 默认按 systemBars 内缩，
     * 实际窗口在屏幕坐标里比 LayoutParams.y 多出一个状态栏高度（实测 +128px）。
     * 拿整屏高度去钳制，会把窗口一路压到导航栏外面 —— 而用户看到的只是「拖到底就没了」。
     *
     * 缓存是因为拖动时每帧都要钳制，而 currentWindowMetrics 是跨进程查询。
     */
    private fun refreshArea() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = wm.currentWindowMetrics
            val bars = metrics.windowInsets.getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.systemBars(),
            )
            areaW = (metrics.bounds.width() - bars.left - bars.right).coerceAtLeast(1)
            areaH = (metrics.bounds.height() - bars.top - bars.bottom).coerceAtLeast(1)
            return
        }
        // API 26–29：拿不到 insets，只能按「整屏减去状态栏」估
        val dm = appContext.resources.displayMetrics
        areaW = dm.widthPixels
        areaH = (dm.heightPixels - safeTopPx).coerceAtLeast(1)
    }

    /** 只写窗口参数，不落盘（拖动过程中每帧都走这里）。 */
    private fun pushPosition() {
        val p = params ?: return
        p.x = posX
        p.y = posY
        attached?.let { runCatching { wm.updateViewLayout(it, p) } }
    }

    /** 尺寸变化 / 屏幕尺寸变化后：重新钳制并按需更新窗口。 */
    private fun applyClampAndLayout() {
        val c = clampPosition(posX, posY)
        if (c.x == posX && c.y == posY) {
            if (!collapsed) relayout()
            return
        }
        posX = c.x
        posY = c.y
        if (params != null && attached != null) pushPosition() else if (!collapsed) relayout()
    }

    /**
     * 松手：先贴边再钳制，然后把 dp 坐标交给宿主持久化。
     *
     * 顺序不能反：先钳制后吸附的话，吸附后的位置可能又越界（贴到 maxX 之后窗口宽度
     * 刚好变过），得再钳一次。
     */
    private fun settlePosition() {
        if (areaW <= 0 || areaH <= 0) refreshArea()
        val snapped = OverlayGeometry.snapToEdge(posX, areaW, windowWidthPx(), dp(SNAP_DP))
        val c = clampPosition(snapped, posY)
        posX = c.x
        posY = c.y
        pushPosition()
        val dpX = (posX / density).roundToInt()
        val dpY = (posY / density).roundToInt()
        android.util.Log.i("KiiteLyric", "settle px=$posX,$posY dp=$dpX,$dpY")
        onPositionChange?.invoke(dpX, dpY)
    }

    /**
     * 横竖屏切换 / 改分辨率：屏幕尺寸变了就把窗口拉回可视区。
     * 每 400ms 的 update() 都会调一次，只是个 int 比较。
     */
    private fun checkScreenChanged() {
        val dm = appContext.resources.displayMetrics
        if (dm.widthPixels == lastScreenW && dm.heightPixels == lastScreenH) return
        lastScreenW = dm.widthPixels
        lastScreenH = dm.heightPixels
        // 横竖屏 / 分辨率变了：可用区域也跟着变（导航栏换边）
        refreshArea()
        applyClampAndLayout()
        // 尺寸变了进度条的长度也要重算
        progressFrac = -1f
    }

    // ---------- 外观（深浅色） ----------

    private fun textPrimaryColor(): Int = if (darkTheme) 0xFFFFFFFF.toInt() else 0xFF1B1C1E.toInt()
    private fun textSecondaryColor(): Int = if (darkTheme) 0x99FFFFFF.toInt() else 0x991B1C1E.toInt()
    private fun textControlColor(): Int = if (darkTheme) 0xCCFFFFFF.toInt() else 0xCC1B1C1E.toInt()
    private fun textFaintColor(): Int = if (darkTheme) 0x66FFFFFF else 0x661B1C1E
    private fun trackColor(): Int = if (darkTheme) 0x1AFFFFFF else 0x0D000000

    /**
     * 底板：上下两档色做极浅的渐变、不画描边。
     *
     * 参考了开源悬浮歌词（tcrrry/desktop-lyrics、mx-music）的同一结论：
     * 桌面上没有可模糊的背景源，**边框 + 纯色**只会显得像系统弹窗；
     * 用「上亮下暗」的渐变 + 圆角，才像一块压在桌面上的玻璃。
     */
    private fun frameColors(): IntArray = if (darkTheme) {
        intArrayOf(
            mixArgb(0xF01F1F24.toInt(), accentColor, 0.10f),
            mixArgb(0xE616161A.toInt(), accentColor, 0.06f),
        )
    } else {
        intArrayOf(
            mixArgb(0xFAFFFFFF.toInt(), accentColor, 0.05f),
            mixArgb(0xF1EFF1F5.toInt(), accentColor, 0.03f),
        )
    }

    /**
     * 底色里掺一点主题色：参考图那种「紫玻璃」不是纯灰底，
     * 但比例必须很低（深色 6–10% / 浅色 3–5%），否则整块会变成彩色塑料。
     */
    private fun mixArgb(base: Int, accent: Int, ratio: Float): Int {
        val r = (android.graphics.Color.red(base) * (1 - ratio) +
            android.graphics.Color.red(accent) * ratio).toInt()
        val g = (android.graphics.Color.green(base) * (1 - ratio) +
            android.graphics.Color.green(accent) * ratio).toInt()
        val b = (android.graphics.Color.blue(base) * (1 - ratio) +
            android.graphics.Color.blue(accent) * ratio).toInt()
        return android.graphics.Color.argb(android.graphics.Color.alpha(base), r, g, b)
    }

    private fun ballColors(): IntArray = if (darkTheme) {
        intArrayOf(0xF02A2A30.toInt(), 0xE61C1C21.toInt())
    } else {
        intArrayOf(0xFAFFFFFF.toInt(), 0xF1EDEFF3.toInt())
    }

    private fun barDrawable(): GradientDrawable = GradientDrawable().apply {
        cornerRadius = dp(1).toFloat()
        setColor(if (darkTheme) 0xE6FFFFFF.toInt() else 0xCC1B1C1E.toInt())
    }

    private fun applyAppearance() {
        frameBg?.let { it.colors = frameColors() }
        ballBg?.let { it.colors = ballColors() }
        applyLyricStyle()
        tintControl.forEach { it.setTextColor(textControlColor()) }
        tintIcons.forEach { it.setColorFilter(textControlColor(), PorterDuff.Mode.SRC_IN) }
        tintPrimaryIcons.forEach { it.setColorFilter(textPrimaryColor(), PorterDuff.Mode.SRC_IN) }
        // 强调条跟着主题色走；换强调色时不需要重建视图
        accentBar?.background = GradientDrawable().apply {
            cornerRadius = dp(2).toFloat()
            setColor(accentColor)
        }
        textMeta?.setTextColor(textSecondaryColor())
        textRemain?.setTextColor(textSecondaryColor())
        progressTrack?.background = GradientDrawable().apply {
            cornerRadius = dp(1).toFloat()
            setColor(trackColor())
        }
        progressFill?.background = barDrawable()
    }

    /**
     * 每次播放进度 tick（~400ms）调用；句子没变就不动文字，只更新「还剩几秒」与进度条。
     */
    fun update(
        script: ParsedScript?,
        positionMs: Long,
        fallbackTitle: String?,
        durationMs: Long = 0L,
    ) {
        lastScript = script
        lastPos = positionMs
        lastTitle = fallbackTitle
        lastDuration = durationMs
        checkScreenChanged()
        val cur = textCurrent ?: return
        val next = textNext ?: return
        val prev = textPrev
        val lines = script?.timedLines.orEmpty()
        if (lines.isEmpty()) {
            // 无时间轴：曲名 + 一句说明（以前只显示曲名，看着像「台本丢了」）
            val title = fallbackTitle.orEmpty()
            if (lastFallback != title) {
                lastFallback = title
                lastShownLine = -2
                if (title.isBlank()) {
                    cur.text = appContext.getString(R.string.lyric_idle)
                    if (next.visibility != View.GONE) {
                        next.visibility = View.GONE
                        applyTextMetrics()
                        fitCurrentLine()
                    } else {
                        fitCurrentLine()
                    }
                } else {
                    cur.text = title
                    next.text = appContext.getString(R.string.lyric_no_script)
                    if (next.visibility != View.VISIBLE) {
                        next.visibility = View.VISIBLE
                        applyTextMetrics()
                        fitCurrentLine()
                    } else {
                        fitCurrentLine()
                    }
                }
                prev?.visibility = View.GONE
                showMeta(null)
            }
            setTime(positionMs, durationMs, null)
            setProgress(null)
            return
        }
        lastFallback = null
        val i = indexOf(lines, positionMs).coerceIn(0, lines.size - 1)
        val line = lines[i]
        // 本句终点：台本自带 endMs 优先，否则拿下一句的起点当终点（最后一句没有终点）
        val endMs = line.endMs ?: lines.getOrNull(i + 1)?.startMs
        if (i != lastShownLine) {
            lastShownLine = i
            cur.text = line.text
            animateLineChange(cur)
            val following = lines.getOrNull(i + 1)?.text
            val showNext = !following.isNullOrBlank()
            if (!showNext) {
                next.visibility = View.GONE
            } else {
                next.visibility = View.VISIBLE
                next.text = following
            }
            // 上一句：只有存在时才亮出来，第一句之前不占位
            val above = lines.getOrNull(i - 1)?.text
            if (prev != null) {
                if (above.isNullOrBlank()) {
                    prev.visibility = View.GONE
                } else {
                    prev.visibility = View.VISIBLE
                    prev.text = above
                }
            }
            showMeta(script?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle)
            applyTextMetrics()
            fitCurrentLine()
        }
        setTime(positionMs, durationMs, endMs)
        setProgress(OverlayGeometry.lineProgress(positionMs, line.startMs, endMs))
    }

    /** 00:23 / 04:12；总时长未知时退回「还剩 N 秒」。 */
    private fun setTime(positionMs: Long, durationMs: Long, endMs: Long?) {
        if (durationMs > 0L) {
            setRemainText(clock(positionMs) + " / " + clock(durationMs))
        } else {
            setRemainText(
                endMs?.let {
                    appContext.getString(
                        R.string.lyric_remaining,
                        OverlayGeometry.remainingSec(positionMs, it),
                    )
                },
            )
        }
    }

    private fun clock(ms: Long): String {
        val total = (ms.coerceAtLeast(0L) / 1000L)
        val m = total / 60
        val sec = total % 60
        return "%d:%02d".format(m, sec)
    }

    /**
     * 换句时轻微上移淡入。
     *
     * 桌面上这块浮窗是唯一会自己变字的界面，硬切换时用户常常刚好没看，
     * 一点位移（4dp / 180ms）能让余光捕捉到「换了一句」，又不至于晃眼。
     */
    private fun animateLineChange(v: View) {
        v.animate().cancel()
        v.alpha = 0.35f
        v.translationY = dp(4).toFloat()
        v.animate().alpha(1f).translationY(0f).setDuration(180L).start()
    }

    /** 最后一个 startMs <= positionMs 的行号（与播放页 TimedIndex 同逻辑）。 */    private fun indexOf(lines: List<com.kiite.player.core.TimedLine>, positionMs: Long): Int {
        var lo = 0
        var hi = lines.size - 1
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startMs <= positionMs) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    /** 顶部小标：曲名（台本没有章节结构，这一行就是「这是哪一部」）。 */
    private fun showMeta(title: String?) {
        val meta = textMeta ?: return
        val t = title?.trim().orEmpty()
        if (meta.text?.toString() != t) meta.text = t
        refreshMetaVisibility()
    }

    /** 右上角的时间文本：只在显示值变化时才改（每 tick 都改会白掉一帧布局）。 */
    private fun setRemainText(text: String?) {
        val v = textRemain ?: return
        val want = text.orEmpty()
        if (v.text?.toString() != want) v.text = want
        refreshMetaVisibility()
    }

    /** 小标与剩余时间共用一行：有任何一个有内容就把这行亮出来。 */
    private fun refreshMetaVisibility() {
        val row = metaRow ?: return
        val hasMeta = textMeta?.text?.isNotBlank() == true
        val hasRemain = textRemain?.text?.isNotBlank() == true
        val want = if (lyricsOnly) View.GONE else if (hasMeta || hasRemain) View.VISIBLE else View.GONE
        if (row.visibility != want) {
            row.visibility = want
            applyTextMetrics()
            fitCurrentLine()
        }
    }

    /** 底部细进度条：null = 这一句没有终点，藏起来。 */
    private fun setProgress(frac: Float?) {
        val track = progressTrack ?: return
        val fill = progressFill ?: return
        if (lyricsOnly) {
            if (track.visibility != View.GONE) {
                track.visibility = View.GONE
                progressFrac = -1f
            }
            return
        }
        if (frac == null) {
            if (track.visibility != View.GONE) {
                track.visibility = View.GONE
                progressFrac = -1f
            }
            return
        }
        if (track.visibility != View.VISIBLE) {
            track.visibility = View.VISIBLE
            progressFrac = -1f
        }
        // 宽度还没量出来（刚挂上窗口那一两帧）：不记 frac，等下一 tick 再补
        val trackW = track.width
        if (trackW <= 0) return
        // 1% 以内不动：每 tick 都重建 LayoutParams 会让整行重新测量
        if (abs(frac - progressFrac) < 0.01f) return
        progressFrac = frac
        fill.layoutParams = FrameLayout.LayoutParams(
            (trackW * frac).roundToInt(),
            FrameLayout.LayoutParams.MATCH_PARENT,
        )
    }

    // ---------- 挂载 / 切换形态 ----------

    private fun attachExpanded() {
        val p = params ?: return
        val frame = expanded ?: buildExpanded().also { expanded = it }
        p.width = widthPx
        p.height = windowHeight()
        p.x = posX
        p.y = posY
        runCatching { wm.addView(frame, p) }
            .onSuccess { attached = frame }
            // 静默失败过一次就查了很久（窗口不出现却毫无线索）：这里至少留一行日志
            .onFailure { android.util.Log.w("KiiteLyric", "addView(expanded) 失败", it) }
    }

    private fun attachBall() {
        val p = params ?: return
        val b = ball ?: buildBall().also { ball = it }
        p.width = dp(BALL_DP)
        p.height = dp(BALL_DP)
        p.x = posX
        p.y = posY
        runCatching { wm.addView(b, p) }
            .onSuccess { attached = b }
            .onFailure { android.util.Log.w("KiiteLyric", "addView(ball) 失败", it) }
    }

    /** 收起 ⇄ 展开：WindowManager 不支持换 View，只能摘掉再挂另一个。 */
    private fun switchMode() {
        val p = params ?: return
        attached?.let { old ->
            p.x = posX
            p.y = posY
            runCatching { wm.removeView(old) }
        }
        attached = null
        if (collapsed) {
            attachBall()
            return
        }
        attachExpanded()
        applyTextScale()
        // 展开后立刻重放一次文本：收起期间 update 写进的是同一个 TextView，但确保行号状态一致
        lastShownLine = -2
        update(lastScript, lastPos, lastTitle, lastDuration)
    }

    // ---------- 展开态视图 ----------

    @SuppressLint("ClickableViewAccessibility")
    private fun buildExpanded(): FrameLayout {
        val ctx = appContext
        val bg = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, frameColors()).apply {
            // 16dp 圆角：和 App 内卡片同一档；没有描边（全站规则），靠渐变分层
            cornerRadius = dp(20).toFloat()
        }
        frameBg = bg
        val eff = effectiveScale()
        val current = OutlinedTextView(ctx).apply {
            textSize = BASE_CURRENT_SP * eff
            setTextColor(lyricCurrentColor())
            // 主句用中等字重：桌面上字少，靠字重而不是加大字号来分层
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            letterSpacing = 0.01f
            // 不锁单行：宽度窄了就自动折行，行数上限由 applyTextMetrics 按高度算
            isSingleLine = false
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(0f, LINE_SPACING_MULT)
        }
        val next = OutlinedTextView(ctx).apply {
            textSize = BASE_NEXT_SP * eff
            setTextColor(lyricNextColor())
            letterSpacing = 0.01f
            isSingleLine = false
            // 下一句也允许折到两行：长句子不会被一刀切在一行里
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        // 关键赋值：show() 之后 update() 靠这两个引用写文字
        textCurrent = current
        textNext = next

        // 上一句：比下一句还淡一档，只做「上文」提示，不抢当前句
        val prev = OutlinedTextView(ctx).apply {
            textSize = BASE_NEXT_SP * eff
            setTextColor(lyricPrevColor())
            letterSpacing = 0.01f
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        textPrev = prev

        // 当前句左侧的主色竖条：高度跟着一行字走，字号变了由 applyTextScale 重算
        val bar = View(ctx).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(2).toFloat()
                setColor(accentColor)
            }
        }
        accentBar = bar
        val barH = (BASE_CURRENT_SP * eff * density * 1.55f).roundToInt()
        val currentRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            addView(
                bar,
                LinearLayout.LayoutParams(dp(3), barH).apply { rightMargin = dp(10) },
            )
            addView(current, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }

        // ---- 顶部小标：曲名（左）+ 时间（右）+ 关闭（最右） ----
        val meta = TextView(ctx).apply {
            textSize = BASE_META_SP * eff.coerceAtMost(1.4f)
            setTextColor(textSecondaryColor())
            letterSpacing = 0.06f
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val remain = TextView(ctx).apply {
            textSize = BASE_META_SP * eff.coerceAtMost(1.4f)
            setTextColor(textSecondaryColor())
            letterSpacing = 0.06f
            isSingleLine = true
            setPadding(dp(8), 0, 0, 0)
        }
        textMeta = meta
        textRemain = remain
        // 关闭挪到卡片右上角（参考图里 × 就在这一行的末端），控制条只留「回 App / 缩为球」
        val closeTop = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_lyric_close)
            contentDescription = "关闭桌面歌词"
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(7), dp(7), dp(0), dp(7))
            setColorFilter(textControlColor(), PorterDuff.Mode.SRC_IN)
            isClickable = true
            setOnClickListener { closeFromOverlay() }
        }
        tintIcons.add(closeTop)
        val metaLine = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(meta, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(remain, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
            addView(closeTop, LinearLayout.LayoutParams(dp(30), dp(28)))
            visibility = View.GONE
        }
        metaRow = metaLine

        // 三段式：上一句（淡） / 当前句（亮 + 主色竖条） / 下一句（次）
        // 三行作为一个整体垂直居中；让当前句撑满会把下一句顶到卡片底边，中间空一大块。
        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(prev, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
            addView(currentRow, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
            addView(next, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
        }

        // ---- 控制条：两行，窄窗口也塞得下 ----
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            gravity = Gravity.END
        }
        val scaleLabel = TextView(ctx).apply {
            textSize = 12f
            setTextColor(textControlColor())
            text = (scale * 100).roundToInt().toString() + "%"
            setPadding(dp(10), dp(4), dp(10), dp(4))
            isClickable = true
            setOnClickListener { changeScale(1.0f) }
        }
        labelScale = scaleLabel
        val row1 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(controlButton(ctx, "A−") { changeScale(scale - STEP) })
            addView(scaleLabel)
            addView(controlButton(ctx, "A+") { changeScale(scale + STEP) })
        }
        val row2 = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(iconButton(ctx, R.drawable.ic_lyric_text, "只显示歌词") {
                onLyricsOnlyToggle?.invoke(true)
            })
            addView(iconButton(ctx, R.drawable.ic_lyric_open_app, "回到 App") {
                onRequestOpenApp?.invoke()
            })
            addView(iconButton(ctx, R.drawable.ic_lyric_collapse, "缩为悬浮球") { collapseFromOverlay() })
            addView(iconButton(ctx, R.drawable.ic_lyric_close, "关闭桌面歌词") { closeFromOverlay() })
        }
        box.addView(row1)
        // 右下角被缩放手柄占了 26dp，第二行（回 App / 收成球 / 关闭）留出避让，免得点不到
        box.addView(row2, LinearLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { rightMargin = dp(HANDLE_DP) })
        controlsBox = box

        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                metaLine,
                LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
            addView(
                texts,
                LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
            )
            addView(
                box,
                LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(CONTROLS_HEIGHT_DP),
                ),
            )
        }

        // ---- 底部细进度条：已按用户要求去掉 ----
        //
        // 这条线压在纯歌词/卡片下沿，和文字抢注意力；缺的进度信息已经在顶行的
        // 「位置 / 总时长」里。保留对象的空实现没意义，这里干脆不建、不上屏，
        // setProgress() 因 progressTrack 为 null 会直接返回。
        val track: View? = null
        val fill: View? = null
        progressTrack = track
        progressFill = fill

        // ---- 右下角缩放手柄：图标，不用「◢」字符（字形在不同厂商字体里粗细不一）----
        val handle = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_lyric_resize)
            contentDescription = "拖动缩放"
            scaleType = ImageView.ScaleType.FIT_CENTER
            this.setPadding(dp(4), dp(4), dp(3), dp(3))
            setColorFilter(textFaintColor(), PorterDuff.Mode.SRC_IN)
        }
        installResizeTouch(handle)
        tintIcons.add(handle)

        val frame = FrameLayout(ctx).apply {
            background = bg
            setPadding(dp(16), dp(11), dp(13), dp(9))
            addView(column, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            addView(handle, FrameLayout.LayoutParams(dp(HANDLE_DP), dp(HANDLE_DP), Gravity.BOTTOM or Gravity.END))
        }
        frameView = frame
        resizeHandle = handle

        installDragTouch(texts, frame)
        // 已经处于纯歌词模式时直接套上（设置是持久化的，重开 App 要恢复）
        applyChrome()
        return frame
    }

    // ---- 收起态：悬浮球 ----

    @SuppressLint("ClickableViewAccessibility")
    private fun buildBall(): View {
        val ctx = appContext
        val bg = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, ballColors()).apply {
            shape = GradientDrawable.OVAL
        }
        ballBg = bg
        val dot = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_lyric_note)
            contentDescription = "桌面歌词"
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setColorFilter(textPrimaryColor(), PorterDuff.Mode.SRC_IN)
            background = bg
        }
        tintPrimaryIcons.add(dot)
        var downX = 0f
        var downY = 0f
        var baseX = 0
        var baseY = 0
        var dragging = false
        dot.setOnTouchListener { v, ev ->
            val p = params
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    baseX = posX
                    baseY = posY
                    dragging = false
                    v.isPressed = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (p == null) return@setOnTouchListener true
                    val dx = (ev.rawX - downX).toInt()
                    val dy = (ev.rawY - downY).toInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) {
                        dragging = true
                        val c = clampPosition(baseX + dx, baseY + dy)
                        posX = c.x
                        posY = c.y
                        pushPosition()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    if (dragging) settlePosition() else expandFromBall()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    true
                }
                else -> false
            }
        }
        return dot
    }

    // ---------- 手势 ----------

    @SuppressLint("ClickableViewAccessibility")
    private fun installDragTouch(target: View, frame: View) {
        var downX = 0f
        var downY = 0f
        var baseX = 0
        var baseY = 0
        var dragging = false
        // 单击/双击都交给 GestureDetector：自己按时间差判「是不是双击」会和拖动打架，
        // 而它内部已经用 touch slop 把「拖着走」的序列判成 scroll 了。
        // 代价：单击（展开控制条）要等 300ms 的双击窗口过去才生效。
        val gestures = GestureDetector(appContext, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                // 三态循环：纯歌词 →（点）完整卡片 + 控制条 →（点）收起控制条 →（点）回纯歌词。
                // 纯歌词是默认态，所以「点一下」首先是「把其它东西叫出来」。
                if (lyricsOnly) {
                    // applyChrome 退出纯歌词时会把控制条一起亮出来
                    onLyricsOnlyToggle?.invoke(false)
                    return true
                }
                // 完整态再点一下：直接回纯歌词（不再分「先收控制条」那一档，两态循环更好理解）
                if (controlsBox?.visibility == View.VISIBLE) {
                    onLyricsOnlyToggle?.invoke(true)
                    return true
                }
                toggleControls()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                onRequestOpenApp?.invoke()
                return true
            }

            // 长按切换「只显示歌词」：控制条上的图标按钮在真机上不好点中，
            // 长按整块歌词是最稳的入口（两种方式都保留）。
            override fun onLongPress(e: MotionEvent) {
                onLyricsOnlyToggle?.invoke(!lyricsOnly)
            }
        })
        target.setOnTouchListener { _, ev ->
            val p = params
            gestures.onTouchEvent(ev)
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    baseX = posX
                    baseY = posY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (p == null) return@setOnTouchListener true
                    val dx = (ev.rawX - downX).toInt()
                    val dy = (ev.rawY - downY).toInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) {
                        dragging = true
                        // 拖动过程中就钳制：否则手指划出屏幕外，窗口会跟到「看不见的地方」
                        val c = clampPosition(baseX + dx, baseY + dy)
                        posX = c.x
                        posY = c.y
                        pushPosition()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) settlePosition()
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    /** 右下角手柄：按住斜着拖 = 改窗口宽高。 */
    @SuppressLint("ClickableViewAccessibility")
    private fun installResizeTouch(handle: View) {
        var downX = 0f
        var downY = 0f
        var baseW = 0
        var baseH = 0
        var resizing = false
        if (areaW <= 0 || areaH <= 0) refreshArea()
        val maxW = (areaW - dp(16)).coerceAtLeast(dp(MIN_WIDTH_DP.roundToInt()))
        val maxH = (areaH / 2).coerceAtLeast(dp(MIN_HEIGHT_DP.roundToInt()))
        handle.setOnTouchListener { _, ev ->
            val p = params ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    baseW = widthPx
                    baseH = heightPx
                    resizing = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val w = (baseW + (ev.rawX - downX)).toInt()
                        .coerceIn(dp(MIN_WIDTH_DP.roundToInt()), maxW)
                    val h = (baseH + (ev.rawY - downY)).toInt()
                        .coerceIn(dp(MIN_HEIGHT_DP.roundToInt()), maxH)
                    if (w != widthPx || h != heightPx) {
                        widthPx = w
                        heightPx = h
                        p.width = w
                        p.height = windowHeight()
                        attached?.let { runCatching { wm.updateViewLayout(it, p) } }
                        // 字号跟着宽度走：拖大一点字就大一点，同时正文按新宽度重新折行
                        applyTextScale()
                        // 变宽后右边缘可能顶出屏幕
                        val c = clampPosition(posX, posY)
                        if (c.x != posX || c.y != posY) {
                            posX = c.x
                            posY = c.y
                            pushPosition()
                        }
                        progressFrac = -1f
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (resizing) {
                        resizing = false
                        onSizeChange?.invoke(widthPx / density, heightPx / density)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    resizing = false
                    true
                }
                else -> false
            }
        }
    }

    // ---------- 控制条 ----------

    private fun controlButton(ctx: Context, label: String, onClick: () -> Unit): TextView =
        TextView(ctx).apply {
            text = label
            textSize = 12f
            setTextColor(textControlColor())
            setPadding(dp(9), dp(4), dp(9), dp(4))
            isClickable = true
            setOnClickListener { onClick() }
            tintControl.add(this)
        }

    /**
     * 图标按钮：和 App 内的图标按钮同一种观感（无文字、无底、40dp 点按区）。
     * 文字按钮在浮窗里既占宽度又要读，用户扫一眼认不出功能。
     */
    private fun iconButton(ctx: Context, res: Int, desc: String, onClick: () -> Unit): ImageView =
        ImageView(ctx).apply {
            setImageResource(res)
            contentDescription = desc
            scaleType = ImageView.ScaleType.FIT_CENTER
            setColorFilter(textControlColor(), PorterDuff.Mode.SRC_IN)
            val pad = dp(8)
            val box = dp(22)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(box + pad * 2, box + pad * 2)
            isClickable = true
            setOnClickListener { onClick() }
            tintIcons.add(this)
        }

    private fun changeScale(next: Float) {
        scale = next.coerceIn(MIN_SCALE, MAX_SCALE)
        applyTextScale()
        onScaleChange?.invoke(scale)
        // 调完字号顺延自动收起计时
        if (controlsVisible()) scheduleControlsHide()
    }

    private fun collapseFromOverlay() {
        if (!collapsed) {
            switchModeCollapsedByUser()
        }
    }

    private fun expandFromBall() {
        if (!collapsed) return
        collapsed = false
        switchMode()
        onCollapsedChange?.invoke(false)
    }

    private fun switchModeCollapsedByUser() {
        collapsed = true
        switchMode()
        onCollapsedChange?.invoke(true)
    }

    private fun closeFromOverlay() {
        hide()
        onRequestClose?.invoke()
    }

    private fun toggleControls() {
        val box = controlsBox ?: return
        if (box.visibility == View.VISIBLE) {
            box.visibility = View.GONE
            box.removeCallbacks(hideControlsRunnable)
        } else {
            box.visibility = View.VISIBLE
            scheduleControlsHide()
        }
        relayout()
    }

    private fun scheduleControlsHide() {
        val box = controlsBox ?: return
        box.removeCallbacks(hideControlsRunnable)
        box.postDelayed(hideControlsRunnable, CONTROLS_TIMEOUT_MS)
    }

    private val hideControlsRunnable = Runnable {
        if (controlsBox?.visibility == View.VISIBLE) {
            controlsBox?.visibility = View.GONE
            relayout()
        }
    }

    private fun getString(resId: Int): String = appContext.getString(resId)

    private fun dp(v: Int): Int = (v * density).toInt()
}

/**
 * 带描边的歌词文本：先按 STROKE 画一圈深色轮廓，再按 FILL 画正常文字。
 *
 * 纯歌词模式下没有底板托底，白字压在浅色壁纸上同样会糊，描边负责把它从背景里抠出来。
 * [outlineWidth] 为 0 时与普通 TextView 完全一致（卡片模式）。
 */
private class OutlinedTextView(context: Context) : TextView(context) {
    var outlineWidth: Float = 0f
    var outlineColor: Int = 0xE6000000.toInt()

    override fun onDraw(canvas: Canvas) {
        if (outlineWidth > 0f) {
            val tp = paint
            val savedColor = tp.color
            val savedStyle = tp.style
            val savedJoin = tp.strokeJoin
            val savedWidth = tp.strokeWidth
            tp.style = Paint.Style.STROKE
            tp.strokeJoin = Paint.Join.ROUND
            tp.strokeWidth = outlineWidth
            tp.color = outlineColor
            super.onDraw(canvas)
            tp.style = savedStyle
            tp.strokeJoin = savedJoin
            tp.strokeWidth = savedWidth
            tp.color = savedColor
        }
        super.onDraw(canvas)
    }
}
