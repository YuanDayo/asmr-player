package com.kiite.player.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kiite.player.ui.theme.SkinStyle
import com.kiite.player.ui.theme.ThemeMode
import com.kiite.player.ui.theme.AsmrTheme
import com.kiite.player.ui.theme.LocalBarAlpha
import com.kiite.player.ui.theme.LocalCardAlpha
import com.kiite.player.ui.theme.LocalClassicSkin
import com.kiite.player.ui.theme.LocalEditorial
import com.kiite.player.ui.theme.LocalHazeState
import com.kiite.player.ui.theme.LocalIsBright
import com.kiite.player.ui.theme.LocalLiveBlur
import com.kiite.player.ui.theme.LiquidGlassSpec
import com.kiite.player.ui.theme.LocalLiquidGlass
import com.kiite.player.ui.theme.GlassTier
import com.kiite.player.ui.theme.Motion
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.SmoothRoundedCornerShape
import com.kiite.player.ui.theme.HairlineStroke
import com.kiite.player.ui.theme.Radius
import com.kiite.player.ui.theme.Spacing
import com.kiite.player.ui.theme.Stroke
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * AsmrCard 独有的控件尺寸。
 *
 * 这些不进全局令牌：它们是本页特有的控件大小（图标按钮、进度条、封面档位），
 * 同值不同义，硬塞进 Spacing / IconSize 会让令牌表变成一张数字表。
 * 集中在这里的目的是可搜、可一处改；真正的归一化（图标按钮统一到 48dp
 * 触控目标）留给单独一批，因为会改变布局。
 */
private object CardDim {
    val box10 = 10.dp
    val box20 = 20.dp
    val box24 = 24.dp
    val height4 = 4.dp
    val height11 = 11.dp
}


/**
 * 全项目**唯一**的圆角入口：页面写 `asmrShape(Radius.md)`，不写 `RoundedCornerShape(12.dp)`，
 * 也不要再用 `SmoothRoundedCornerShape` 另开一套（两套形状家族是「同一类行在不同页面圆角看着不一样」
 * 的根源：曲库行是连续曲率，队列行是正圆角，摆在一起肉眼能看出折角差）。
 *
 * - iOS 玻璃皮肤：连续曲率（squircle）+ 圆角不小于 10dp；
 * - 其它皮肤：普通圆角，沿用调用点传入的档位。
 *
 * 只作用于「面」（背景 / 描边 / 裁剪）。`Modifier.shadow` 也吃 Shape，同样可以用它。
 */
@Composable
fun asmrShape(radius: Dp): Shape =
    if (LocalEditorial.current) {
        SmoothRoundedCornerShape(radius.coerceAtLeast(CardDim.box10))
    } else {
        RoundedCornerShape(radius)
    }

/** 只有上沿两角的面（底部弹层）：其余两角为 0，不要拿全圆角的形状硬裁。 */
@Composable
fun asmrTopShape(radius: Dp): Shape =
    if (LocalEditorial.current) {
        SmoothRoundedCornerShape(
            topStart = radius.coerceAtLeast(CardDim.box10),
            topEnd = radius.coerceAtLeast(CardDim.box10),
            bottomStart = 0.dp,
            bottomEnd = 0.dp,
        )
    } else {
        RoundedCornerShape(topStart = radius, topEnd = radius)
    }

/**
 * 卡片的轮廓边 —— **现在是 no-op**。
 *
 * 用户 2026-12-13 明确要求「不要出现明显的描边」：这套界面本来就走「无描边卡片、
 * 靠白底 / 浅灰底（深色是 #1C1C1E / #000）对比分层」，1dp 描边只会变成一圈框。
 * 早期它是一道极淡的渐变（上亮下淡），在浅色下勉强算轮廓提示，但在深色下、
 * 以及一屏排十几张卡时非常显眼，所以整体取消。
 *
 * 保留函数签名是因为调用点很多（列表行、banner、胶囊都 `.then(asmrBorder(shape))`），
 * 一处改实现比改 20 处调用安全；需要边界时请用**底色差**，不要把这行改回 `border`。
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun asmrBorder(shape: Shape = RoundedCornerShape(Radius.md)): Modifier = Modifier

/**
 * 玻璃边缘：顶部一道高光、往下淡出。
 *
 * 用在悬浮栏（导航胶囊、迷你条、顶栏、提示条）上 —— 顶边一道**很淡**的高光，
 * 让栏看起来是一块浮起来的玻璃。取消描边之后这里也压到「几乎看不见」：
 * 浅色 0.28、深色 0.10，只在下沿扫光时读得出来。
 *
 * **经典皮肤例外**：它没有玻璃也没有磨砂，栏面退回一块不透明 surface，浅色下
 * 和页面底色几乎同色 —— 完全没有边界时导航胶囊就是一坨白块（用户报过
 * 「经典皮肤底栏显示异常」）。经典分支保留一道 outline 细边。
 */
@Composable
fun Modifier.glassEdge(shape: Shape = RoundedCornerShape(Radius.md)): Modifier {
    if (LocalClassicSkin.current) {
        return this.border(1.dp, MaterialTheme.colorScheme.outline, shape)
    }
    if (!LocalEditorial.current) return this
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    return this.border(1.dp, litEdge(light, glass = true), shape)
}

/** 只有右侧两角的面（左侧抽屉 / 左侧悬浮面板）：与 asmrTopShape 对称。 */
@Composable
fun asmrStartShape(radius: Dp): Shape =
    if (LocalEditorial.current) {
        SmoothRoundedCornerShape(
            topStart = 0.dp,
            bottomStart = 0.dp,
            topEnd = radius.coerceAtLeast(CardDim.box10),
            bottomEnd = radius.coerceAtLeast(CardDim.box10),
        )
    } else {
        RoundedCornerShape(topEnd = radius, bottomEnd = radius)
    }

/** 只有左侧两角的面（右侧抽屉 / 右侧悬浮面板）：与 asmrTopShape 对称。 */
@Composable
fun asmrEndShape(radius: Dp): Shape =
    if (LocalEditorial.current) {
        SmoothRoundedCornerShape(
            topStart = radius.coerceAtLeast(CardDim.box10),
            bottomStart = radius.coerceAtLeast(CardDim.box10),
            topEnd = 0.dp,
            bottomEnd = 0.dp,
        )
    } else {
        RoundedCornerShape(topStart = radius, bottomStart = radius)
    }

/** 上亮下淡的 1dp 描边渐变；[glass] 时高光更强（悬浮玻璃），否则是卡片的极淡轮廓。 */
private fun litEdge(light: Boolean, glass: Boolean = false): Brush {
    val base = HairlineStroke.of(light)
    val top = if (glass) {
        Color.White.copy(alpha = if (light) 0.28f else 0.10f)
    } else {
        base.copy(alpha = (base.alpha * 1.9f).coerceAtMost(0.3f))
    }
    val bottom = if (glass) {
        Color.White.copy(alpha = if (light) 0.05f else 0.01f)
    } else {
        base.copy(alpha = base.alpha * 0.4f)
    }
    return Brush.verticalGradient(listOf(top, bottom))
}

/**
 * 弹层的描边，按皮肤分两种语言：
 *
 * - **明快 / 经典**：墨线 2dp 是它们的版式语言，保留；
 * - **iOS 玻璃**：整站都是「白卡片 + 无硬描边」，弹层却挂着 2dp 黑边，一换皮肤就突兀
 *   （用户反馈「更多」菜单与主题不和谐）。这里退回和卡片同一档的极淡 hairline。
 */
@Composable
fun asmrMenuBorder(): BorderStroke? = when {
    LocalIsBright.current -> BorderStroke(Stroke.thin, MaterialTheme.colorScheme.onBackground)
    // iOS 玻璃：无描边。菜单 / 下拉靠 containerColor（surface）与背后的黑底 / 灰底分层，
    // 一圈发丝线在深色下是「白框」、浅色下是「灰框」，都属于用户说的「明显的描边」。
    LocalEditorial.current -> null
    else -> BorderStroke(Stroke.thin, MaterialTheme.colorScheme.onBackground)
}

/**
 * 高斯模糊磨砂：真正的毛玻璃 —— 把身后内容（背景层 + 滚动内容）做高斯模糊再叠色。
 * 背景（AsmrTheme 背景层）与页面内容（AppRoot 内容层）都注册进了 LocalHazeState。
 *
 * 观感参数沿用 2.2beta1：半径 20dp、不降采样（更细腻的磨砂颗粒）、
 * 浅色 tint 0.72 / 深色 0.60。低端设备掉帧时可用设置里的「实时毛玻璃」开关整体关闭
 * （退回半透明纯色，零 GPU 成本）。
 *
 * **非 iOS 玻璃皮肤一律退回 [asmrBarColor] 的实底**（不是 no-op）。以前这里直接
 * `return this`，而迷你播放条自己不带 `background` —— 于是经典 / 明快 / 深海等皮肤下
 * 迷你条整条是透明的，只剩投影和一排字浮在曲库上面（经典皮肤的「底栏显示异常」）。
 * 导航胶囊、顶栏、提示条在调用点已经先铺了同色底，多这一层不影响观感。
 *
 * **半径恒定**：滚动 / 拖动 / 切页时不再把半径从 20dp 掉到 10dp。
 * 以前那档降级是为了省一点每帧捕获成本，但它只省了「高斯核」那一小截，捕获本身照做；
 * 换来的却是手指一下去、转场一开始就「糊一下」—— 用户读成「毛玻璃消失了」。
 * 真正的性能退路只有一条：设置里的「实时毛玻璃」开关（关掉后整块退回半透明纯色）。
 */
@Composable
fun Modifier.asmrFrost(): Modifier {
    if (!LocalEditorial.current) return this.background(asmrBarColor())
    if (!LocalLiveBlur.current) return this.background(asmrBarColor())
    val scheme = MaterialTheme.colorScheme
    val light = scheme.surface.luminance() > 0.5f
    val frostStyle = HazeStyle(
        backgroundColor = scheme.background,
        // 深色下压到 0.44：既压暗整条栏，又能透出背后内容的层次
        tints = listOf(HazeTint(scheme.surface.copy(alpha = if (light) 0.72f else 0.44f))),
        blurRadius = CardDim.box24,
        noiseFactor = 0f,
    )
    return this.hazeEffect(LocalHazeState.current, frostStyle)
}

/**
 * 只有模糊、不上色的「背后糊一层」：给**卡片**用，用来做「玻璃压住封面」。
 *
 * 和 [Modifier.asmrFrost] 的区别在于它**不带 tint、不加底色**：卡片自己的半透明底色
 * 会画在它上面，磨砂只负责把身后的封面糊掉。所以底色有多透，玻璃就有多明显。
 *
 * 这里的所有退路都是 no-op（返回原 Modifier）：非 iOS 玻璃皮肤、关掉实时毛玻璃。
 * 这两条情况下调用点继续用原来的纯色底，观感与改动前一致。
 */
@Composable
fun Modifier.asmrBackdropBlur(state: HazeState = LocalHazeState.current): Modifier {
    if (!LocalEditorial.current) return this
    if (!LocalLiveBlur.current) return this
    // 半径恒定，理由同 asmrFrost：早期版本拖动时直接 `return this`、后来改成收半径，
    // 两次都让「播放页一按下封面、玻璃底就变成一块实色 / 糊一下」。
    val frostStyle = HazeStyle(
        backgroundColor = Color.Transparent,
        tints = emptyList(),
        blurRadius = CardDim.box24,
        noiseFactor = 0f,
    )
    return this.hazeEffect(state, frostStyle)
}

// 进出场规格统一在 `ui/theme/MotionTransitions.kt`（asmrEnter / asmrExit / collapseEnter …）。
// 这里不再保留同名转发：两份入口一定会慢慢跑偏，页面直接 import 令牌那份。

/**
 * 液态玻璃的**模糊层**：和 [asmrBackdropBlur] 同一份 Haze 配置，单独抽出来是因为
 * 面板要把「模糊 → 底色 → 高光」三层按顺序排开，底色必须夹在中间。
 *
 * 非玻璃皮肤 / 关掉实时毛玻璃时返回原 Modifier（no-op），调用点不需要分支。
 */
@Composable
fun Modifier.asmrGlassBlur(state: HazeState = LocalHazeState.current): Modifier {
    if (!LocalEditorial.current) return this
    if (!LocalLiveBlur.current) return this
    return this.hazeEffect(
        state,
        HazeStyle(
            backgroundColor = Color.Transparent,
            tints = emptyList(),
            blurRadius = CardDim.box24,
            noiseFactor = 0f,
        ),
    )
}

/**
 * 液态玻璃的**高光层**：镜面高光 → 折射色散 → 包边 → 边缘光 → 噪点。
 *
 * 全部画在 `drawBehind` 里（内容之下、底色之上），所以文字不会被白纱糊住。
 * `press` 传进来时高光会跟着按压轻轻往里挪一点 —— 读的是 [Animatable] 的值，
 * 在绘制相位读 State，只重绘不重组（这是 2.5.5 那轮掉帧的教训）。
 *
 * 关闭路径是 `return this`：非玻璃皮肤、关实时毛玻璃、减少透明，都是这一条。
 */
@Composable
fun Modifier.asmrLiquidGlass(
    shape: Shape,
    spec: LiquidGlassSpec = LocalLiquidGlass.current,
    tint: Color? = null,
    press: InteractionSource? = null,
    /** 调用点已经自己铺过 [asmrGlassBlur] 时传 false，避免糊两遍。 */
    blur: Boolean = true,
): Modifier {
    if (!spec.enabled) return this
    val scheme = MaterialTheme.colorScheme
    val light = scheme.surface.luminance() > 0.5f
    val direction = LocalLayoutDirection.current
    // 色散的两端颜色只能在组合里取（DrawScope 读不到 MaterialTheme）
    val dispersion = remember(scheme.primary, scheme.tertiary) {
        listOf(scheme.primary, scheme.tertiary, scheme.primary)
    }
    val pressAnim = remember(press) { Animatable(0f) }
    LaunchedEffect(press) {
        val source = press ?: return@LaunchedEffect
        source.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> pressAnim.animateTo(1f, Motion.standard(Motion.SHORT))
                is PressInteraction.Release,
                is PressInteraction.Cancel,
                -> pressAnim.animateTo(0f, Motion.standard(Motion.MEDIUM))
                else -> Unit
            }
        }
    }
    val glass = Modifier.drawBehind {
        drawLiquidGlass(
            shape = shape,
            spec = spec,
            tint = tint,
            press = if (press != null) pressAnim.value else 0f,
            light = light,
            direction = direction,
            dispersion = dispersion,
        )
    }
    return if (blur) this.then(asmrGlassBlur()).then(glass) else this.then(glass)
}

/**
 * 液态玻璃面板：模糊 → 半透明底色 → 高光层 → 内容。
 *
 * 这是「一块玻璃」的唯一写法。页面不要再自己拼 `background + border + 渐变`：
 * 三层顺序一旦写反（底色压在模糊下面、高光压在文字上面），观感就从玻璃变成塑料。
 * 关闭实时毛玻璃 / 减少透明时自动退回「半透明底色」，和改动前一致。
 */
@Composable
fun LiquidGlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = asmrShape(Radius.xl),
    base: Color = asmrSurfaceColor(),
    /** 环境光取色：封面主色，`null` 时只用皮肤底色。 */
    tint: Color? = null,
    press: InteractionSource? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val spec = LocalLiquidGlass.current
    Box(
        modifier = modifier
            .clip(shape)
            .then(if (spec.enabled) Modifier.asmrGlassBlur() else Modifier)
            .background(base)
            .then(
                if (spec.enabled) {
                    Modifier.asmrLiquidGlass(shape, spec, tint, press, blur = false)
                } else {
                    Modifier
                },
            ),
        content = content,
    )
}

/**
 * 给**自己裁剪**的容器用的玻璃层：形状是一个每帧重算的 [Path]（播放页那张会改变圆角的卡片）。
 *
 * 和 [asmrLiquidGlass] 的区别只有形状来源：这里不调 `createOutline`，直接吃调用点
 * 那一份已经算好的路径，保证玻璃边缘和卡片裁剪切在同一毫米上。
 * 模糊层不在这里（播放页的 `pageHaze` 已经铺好了），只画高光层。
 */
@Composable
fun Modifier.asmrLiquidGlassPath(
    path: Path,
    spec: LiquidGlassSpec = LocalLiquidGlass.current,
    tint: Color? = null,
    press: InteractionSource? = null,
): Modifier {
    if (!spec.enabled) return this
    val scheme = MaterialTheme.colorScheme
    val light = scheme.surface.luminance() > 0.5f
    val dispersion = remember(scheme.primary, scheme.tertiary) {
        listOf(scheme.primary, scheme.tertiary, scheme.primary)
    }
    val pressAnim = remember(press) { Animatable(0f) }
    LaunchedEffect(press) {
        val source = press ?: return@LaunchedEffect
        source.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> pressAnim.animateTo(1f, Motion.standard(Motion.SHORT))
                is PressInteraction.Release,
                is PressInteraction.Cancel,
                -> pressAnim.animateTo(0f, Motion.standard(Motion.MEDIUM))
                else -> Unit
            }
        }
    }
    return this.drawBehind {
        drawLiquidGlassPath(
            path = path,
            spec = spec,
            tint = tint,
            press = if (press != null) pressAnim.value else 0f,
            dispersion = dispersion,
        )
    }
}

/**
 * 玻璃各层的实际绘制。
 *
 * 数值语义见 [LiquidGlassSpec]；这里只负责「按顺序画」：
 * 底色取色 → 顶部径向高光 → 斜向纱光 → 色散描边 → 包边 → 边缘光 → 噪点。
 * 所有描边都画在裁剪路径内侧，外沿不会溢出一圈毛边。
 */
private fun DrawScope.drawLiquidGlass(
    shape: Shape,
    spec: LiquidGlassSpec,
    tint: Color?,
    press: Float,
    light: Boolean,
    direction: LayoutDirection,
    dispersion: List<Color>,
) {
    if (size.width <= 0f || size.height <= 0f) return
    val path = Path().apply { addOutline(shape.createOutline(size, direction, this@drawLiquidGlass)) }
    drawLiquidGlassPath(path, spec, tint, press, dispersion)
}

internal fun DrawScope.drawLiquidGlassPath(
    path: Path,
    spec: LiquidGlassSpec,
    tint: Color?,
    press: Float,
    dispersion: List<Color>,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f || path.isEmpty) return
    val white = Color.White
    val rim = spec.edge.width.toPx().coerceAtLeast(1f)
    val shift = spec.specular.pressShift * press

    clipPath(path) {
        // 0) 底色里混一点封面主色：玻璃「属于这块内容」，而不是一块白板
        if (tint != null && spec.tint.alpha > 0f) {
            drawRect(tint.copy(alpha = spec.tint.alpha))
        }
        // 1) 顶部径向高光：贴住上沿，斜向偏左，半径按长边算
        if (spec.specular.alpha > 0f) {
            drawRect(
                Brush.radialGradient(
                    colors = listOf(white.copy(alpha = spec.specular.alpha), Color.Transparent),
                    center = Offset(
                        w * (spec.specular.centerX + shift * 0.4f),
                        h * (spec.specular.centerY + shift),
                    ),
                    radius = maxOf(w, h) * spec.specular.radiusScale,
                ),
            )
        }
        // 2) 斜向纱光（对应原型里的 158deg 渐变）：左上最亮，右下回一点
        if (spec.specular.sheenAlpha > 0f) {
            drawRect(
                Brush.linearGradient(
                    0f to white.copy(alpha = spec.specular.sheenAlpha),
                    0.45f to Color.Transparent,
                    0.64f to Color.Transparent,
                    1f to white.copy(alpha = spec.specular.sheenAlpha * 0.55f),
                    start = Offset(0f, 0f),
                    end = Offset(w, h * 0.92f),
                ),
            )
        }
        // 3) 折射：本版只做边缘色散（两色宽描边），真正的位移折射没有便宜通路
        if (spec.refraction.enabled && spec.refraction.dispersionAlpha > 0f) {
            drawPath(
                path = path,
                brush = Brush.linearGradient(
                    colors = dispersion.map { it.copy(alpha = spec.refraction.dispersionAlpha) },
                    start = Offset(0f, 0f),
                    end = Offset(w, h),
                ),
                style = DrawStroke(width = rim * 2.4f),
            )
        }
        // 4) 包边（bezel）：宽一圈的极淡白环，让边缘像「磨过的玻璃厚边」
        if (spec.bezel.alpha > 0f) {
            drawPath(path, white.copy(alpha = spec.bezel.alpha), style = DrawStroke(width = rim * 2f))
        }
        // 5) 边缘光：上亮下淡，替代原来的外描边（画在内侧，圆角处不会漏）
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                0f to white.copy(alpha = spec.edge.topAlpha),
                0.55f to white.copy(alpha = spec.edge.topAlpha * 0.10f),
                1f to white.copy(alpha = spec.edge.bottomAlpha),
                startY = 0f,
                endY = h,
            ),
            style = DrawStroke(width = rim),
        )
    }
    // 6) 噪点：叠加混合的灰噪声，跨整个面；默认极淡，只在重效果档加一点
    if (spec.grain.alpha > 0f) {
        clipPath(path) {
            drawRect(brush = GrainBrush, alpha = spec.grain.alpha, blendMode = BlendMode.Overlay)
        }
    }
}

/**
 * 噪点贴图：一张 96×96 的灰噪声，`TileMode.Repeated` 平铺。
 *
 * 只生成一次（lazy），固定随机种子 —— 每次启动噪点图案都一样，不会「一开 App 就换一张脸」。
 * 用 Overlay 混合、以 128 为中性值，画上去只是让玻璃表面有一点颗粒，不会发灰。
 */
private val GrainBrush: ShaderBrush by lazy {
    val n = 96
    val bitmap = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
    val random = java.util.Random(20261213L)
    val pixels = IntArray(n * n)
    for (i in pixels.indices) {
        val v = (128 + random.nextInt(41) - 20).coerceIn(0, 255)
        pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    bitmap.setPixels(pixels, 0, n, 0, 0, n, n)
    val image: ImageBitmap = bitmap.asImageBitmap()
    object : ShaderBrush() {
        override fun createShader(size: Size): Shader =
            ImageShader(image, TileMode.Repeated, TileMode.Repeated)
    }
}

@Composable
private fun LiquidGlassSample() {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(Spacing.lg),
    ) {
        LiquidGlassPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Spacing.lg)) {
                Text("液态玻璃面板", style = MaterialTheme.typography.titleMedium)
                Text(
                    "镜面高光 · 边缘色散 · 边缘光 · 噪点",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Preview(name = "液态玻璃 · 浅色", showBackground = true)
@Composable
private fun LiquidGlassLightPreview() {
    AsmrTheme(themeMode = ThemeMode.LIGHT, style = SkinStyle.EDITORIAL) { LiquidGlassSample() }
}

@Preview(name = "液态玻璃 · 深色", showBackground = true)
@Composable
private fun LiquidGlassDarkPreview() {
    AsmrTheme(themeMode = ThemeMode.DARK, style = SkinStyle.EDITORIAL) { LiquidGlassSample() }
}

@Preview(name = "液态玻璃 · 大字体", showBackground = true, fontScale = 1.3f)
@Composable
private fun LiquidGlassLargeFontPreview() {
    AsmrTheme(themeMode = ThemeMode.LIGHT, style = SkinStyle.EDITORIAL) { LiquidGlassSample() }
}

/** 统一卡片容器：默认皮肤是「半透明 + 大圆角」的轻玻璃卡片（磨砂只用于栏，列表卡片不用以保证滚动性能）。 */
@Composable
fun AsmrCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val alpha = LocalCardAlpha.current
    val editorial = LocalEditorial.current
    // 圆角跟曲库作品卡 / 设置分组卡同档，不再借用 Material 的 shapes（两套半径体系）
    val radius: Dp = if (editorial) Radius.lg else Radius.md
    val shape: Shape = asmrShape(radius)
    // 深色模式「大卡片包小卡片」：底栏胶囊 / 播放页面板本身已经接近纯黑，
    // 内卡如果还是同色半透明，两层就糊成一整块。深色下把卡面抬亮一档（向白色混合 10%），
    // 靠**底色**拉开层次 —— 不再补描边：一圈 1dp 亮线在纯黑底上比色差更扎眼，
    // 用户明确要求「不要出现明显的描边」。
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val base = if (dark) {
        androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.surface, Color.White, 0.10f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    // 统一到 Miuix 卡片：曲库作品卡、设置分组卡都是它，首页与播放页的卡片
    // 以前还是 Material3 `Card`（阴影与按压都不一样），是「同一皮肤下两种卡片」的来源。
    // 内边距交给内容自己（各卡片布局不同），容器不再加。
    MiuixCard(
        modifier = modifier,
        color = base.copy(
            alpha = if (editorial) (alpha * 0.78f).coerceIn(0.45f, 0.92f) else alpha,
        ),
        cornerRadius = radius,
        insideMargin = PaddingValues(0.dp),
        // 按压反馈由调用方决定（TapCard 走 MiuixCard 自己的 Sink；纯展示卡片不要反馈）
        pressFeedbackType = PressFeedbackType.None,
        onClick = null,
    ) {
        content()
    }
}

/** 给非 Card 的容器用：取出当前卡片色。 */
@Composable
fun asmrSurfaceColor(): Color = MaterialTheme.colorScheme.surface.copy(alpha = LocalCardAlpha.current)

/**
 * 列表行底色：默认皮肤半透明轻玻璃（背景能透出来）；其它皮肤沿用原行为。
 */
@Composable
fun asmrRowColor(): Color {
    val scheme = MaterialTheme.colorScheme
    if (LocalEditorial.current) {
        return scheme.surface.copy(alpha = (LocalCardAlpha.current * 0.74f).coerceIn(0.4f, 0.9f))
    }
    val alpha = LocalCardAlpha.current
    return if (LocalIsBright.current) {
        scheme.surface
    } else {
        scheme.surface.copy(alpha = (alpha * 0.72f).coerceIn(0.28f, 0.86f))
    }
}

/** 给顶栏 / 底栏 / 迷你条用：iOS 半透明毛玻璃栏（无背景图时也有轻微通透感）。 */
@Composable
fun asmrBarColor(): Color {
    val scheme = MaterialTheme.colorScheme
    if (LocalEditorial.current) {
        val a = (LocalBarAlpha.current * 0.74f).coerceIn(0.55f, 0.72f)
        return scheme.surface.copy(alpha = a)
    }
    return if (LocalIsBright.current) {
        scheme.surface
    } else {
        scheme.surface.copy(alpha = LocalBarAlpha.current)
    }
}

/** 默认皮肤的索引标签（01 / 02 / VI 之类），小号加粗。 */
@Composable
fun IndexTag(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * 顶栏标题旁的三色小条（蓝 / 靛 / 绿）。
 *
 * **只在「经典（旧版）」皮肤显示**：iOS 玻璃皮肤的首页是纯 iOS 蓝 + 克制配色，
 * 这三根彩条属于皮肤外的装饰（用户 2026-11-22 定的）。以前判定写反了 ——
 * 玻璃皮肤显示、其它皮肤反而没有。
 */
@Composable
fun ClassicTicks(modifier: Modifier = Modifier) {
    if (!LocalClassicSkin.current) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.tertiary,
        ).forEach { c ->
            Box(
                Modifier
                    .size(width = CardDim.height4, height = CardDim.height11)
                    .background(c, asmrShape(Radius.xxs)),
            )
        }
    }
}
