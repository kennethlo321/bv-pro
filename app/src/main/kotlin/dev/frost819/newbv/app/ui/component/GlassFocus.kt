package dev.frost819.newbv.app.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** 卡片聚焦时的放大倍数（与玻璃板尺寸一致）。 */
const val GLASS_FOCUS_SCALE = 1.06f

/** 卡片默认圆角（TV Material3 shapes.large）。 */
val GLASS_CARD_CORNER: Dp = 16.dp

/**
 * 玻璃板几何：聚焦时放大倍数、玻璃板超出元素的留白、元素圆角。
 *
 * [Card] 用于视频卡片（放大 + 外圈玻璃边）；[Row] 用于设置、播放器菜单等列表行（不放大，玻璃板就是整行）。
 */
data class GlassGeometry(
    val scale: Float,
    val padding: Dp,
    val corner: Dp,
) {
    companion object {
        val Card = GlassGeometry(GLASS_FOCUS_SCALE, 6.dp, GLASS_CARD_CORNER)
        val Row = GlassGeometry(1f, 0.dp, 12.dp)
        val Pill = GlassGeometry(1f, 0.dp, 24.dp)
        val Icon = GlassGeometry(1f, 0.dp, 8.dp)
        val Circle = GlassGeometry(1f, 0.dp, 20.dp)
    }
}


/** 与 Glass Pro Launcher 相同的弹簧参数（刚度 420、阻尼比 0.72）：快速到位、略带回弹。 */
private val GLASS_SPRING = spring<Rect>(dampingRatio = 0.72f, stiffness = 420f)

/**
 * 共享玻璃焦点板的状态：当前聚焦卡片在根坐标系中的玻璃板矩形。
 *
 * 由 [GlassHighlightLayer] 读取并以弹簧动画移动到目标；卡片通过 [glassFocusSource] 写入。
 */
@Stable
class GlassHighlightState {
    /** 当前卡片的玻璃板（滚动时每帧更新，图层在绘制阶段直接读取，零延迟跟随）。 */
    internal var target by mutableStateOf<GlassPlate?>(null)

    /** 当前聚焦的卡片；只在焦点切换时变化，用来触发「飞过去」的弹簧动画。 */
    internal var owner by mutableStateOf<Any?>(null)

    /** 图层所在的窗口；对话框是另一个窗口，坐标系不同，里面的元素改为自己画玻璃板。 */
    internal var hostView: android.view.View? = null

    internal fun show(
        owner: Any,
        plate: GlassPlate,
    ) {
        if (this.owner !== owner) this.owner = owner
        if (target != plate) target = plate
    }

    internal fun hide(owner: Any) {
        if (this.owner === owner) this.owner = null
    }
}

/** 图层的非状态记录：上一帧画在哪里、正在从哪里飞过来。 */
private class GlassTrack {
    var lastOwner: Any? = null
    var lastPlate: GlassPlate? = null
    var lastDrawn: Rect? = null
    var from: Rect? = null
}

/** 玻璃板几何：矩形（根坐标）与圆角半径（像素）。 */
internal data class GlassPlate(
    val rect: Rect,
    val radius: Float,
    val padding: Float = 0f,
)

/** 当前页面提供的共享玻璃板；为 null 时卡片各自画自己的玻璃板。 */
val LocalGlassHighlight = staticCompositionLocalOf<GlassHighlightState?> { null }

/**
 * 共享玻璃焦点板图层，须放在卡片列表**上方**（同一个 Box 中后于内容声明）；卡片区域会被挖空。
 *
 * 整个页面只有一块玻璃板，焦点移动时以弹簧动画「飞」到新卡片后方，列表滚动时跟随；
 * 没有卡片聚焦时淡出。只在绘制阶段读取动画值，动画期间不触发重组。
 *
 * @param state 共享状态，同时通过 [LocalGlassHighlight] 提供给卡片
 * @param filled true 时画整块玻璃板（须放在列表**下方**，用于背景透明的列表行）；false 时只画卡片外的一圈玻璃边
 */
@Composable
fun GlassHighlightLayer(
    state: GlassHighlightState,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    val view = LocalView.current
    SideEffect { state.hostView = view }
    // 玻璃板 = 卡片当前位置 + 偏移。偏移在切换卡片时从「旧位置 - 新位置」弹回 0；
    // 列表滚动只改变卡片位置，玻璃板在同一帧直接跟上，不会追赶落后。
    val offset = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    val alpha = remember { Animatable(0f) }
    val track = remember { GlassTrack() }
    var origin by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(state) {
        snapshotFlow { state.owner }.collectLatest { owner ->
            if (owner == null) {
                track.from = null
                alpha.animateTo(0f, tween(120))
                return@collectLatest
            }
            val plate = state.target ?: return@collectLatest
            // 绘制阶段可能已先发现切换并记下起点；否则起点就是上一帧画的位置
            val from = if (track.lastOwner !== owner) track.lastDrawn else track.from
            track.lastOwner = owner
            track.from = null
            val start =
                if (from == null || alpha.value == 0f) {
                    Rect.Zero // 从隐藏状态出现：直接就位，不从远处飞来
                } else {
                    Rect(
                        from.left - plate.rect.left,
                        from.top - plate.rect.top,
                        from.right - plate.rect.right,
                        from.bottom - plate.rect.bottom,
                    )
                }
            offset.snapTo(start)
            coroutineScope {
                launch { alpha.animateTo(1f, tween(100)) }
                offset.animateTo(Rect.Zero, GLASS_SPRING)
            }
        }
    }

    Canvas(
        modifier =
            modifier
                .fillMaxSize()
                // 独立图层：玻璃框每帧重画时只重录这一层，不牵动整页
                .graphicsLayer()
                .onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        val owner = state.owner
        state.target?.let { track.lastPlate = it }
        val base = track.lastPlate ?: return@Canvas
        // 焦点刚切换、动画协程还没启动的这一帧：停在原处，避免先闪到新卡片再飞
        if (owner != null && owner !== track.lastOwner) {
            track.from = track.lastDrawn
            track.lastOwner = owner
        }
        val a = alpha.value
        if (a <= 0f) return@Canvas
        val d = offset.value
        val root =
            track.from ?: Rect(
                base.rect.left + d.left,
                base.rect.top + d.top,
                base.rect.right + d.right,
                base.rect.bottom + d.bottom,
            )
        track.lastDrawn = root
        val plate = root.translate(-origin)
        // 图层画在内容上方（页面背景不透明，画在下方会被盖住），所以只画卡片外的一圈玻璃边。
        // 用粗描边而不是 clipPath 挖空：任意形状裁剪在电视 GPU 上每帧都很贵。
        if (filled) drawGlassPlate(plate, base.radius, a) else drawGlassRing(plate, base.radius, a, base.padding)
    }
}

/**
 * 把卡片登记为玻璃板的目标：聚焦时玻璃板飞到它后方。
 *
 * 页面没有提供 [LocalGlassHighlight] 时，退回为卡片自己画一块淡入淡出的玻璃板。
 * 应放在卡片 Modifier 链的最外层。
 *
 * @param focused 卡片当前是否聚焦
 */
fun Modifier.glassFocusSource(
    focused: Boolean,
    geometry: GlassGeometry = GlassGeometry.Card,
): Modifier =
    composed {
        val state = LocalGlassHighlight.current
        if (state == null || (state.hostView != null && state.hostView !== LocalView.current)) {
            val progress = rememberGlassFocusProgress(focused)
            return@composed glassFocusPlate(progress, geometry)
        }
        val token = remember { Any() }
        val coordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }
        val density = LocalDensity.current
        val plateOf = { coords: LayoutCoordinates ->
            with(density) {
                plateFor(coords.positionInRoot(), Size(coords.size.width.toFloat(), coords.size.height.toFloat()), geometry)
            }
        }
        DisposableEffect(state) { onDispose { state.hide(token) } }
        // SideEffect 在本次组合提交后立即执行，比 LaunchedEffect 少等一帧
        SideEffect {
            val coords = coordsHolder[0]
            if (focused && coords != null && coords.isAttached) {
                state.show(token, plateOf(coords))
            } else if (!focused) {
                state.hide(token)
            }
        }
        onGloballyPositioned { coords ->
            coordsHolder[0] = coords
            // 列表滚动时位置每帧变化，玻璃板随之跟随
            if (focused) state.show(token, plateOf(coords))
        }
    }

/** 由卡片位置与尺寸（未放大）计算玻璃板几何。 */
private fun androidx.compose.ui.unit.Density.plateFor(
    position: Offset,
    size: Size,
    geometry: GlassGeometry = GlassGeometry.Card,
): GlassPlate {
    val pad = geometry.padding.toPx()
    val width = size.width * geometry.scale + 2 * pad
    val height = size.height * geometry.scale + 2 * pad
    val left = position.x + (size.width - width) / 2f
    val top = position.y + (size.height - height) / 2f
    return GlassPlate(
        rect = Rect(left, top, left + width, top + height),
        radius = geometry.corner.toPx() * geometry.scale + pad,
        padding = pad,
    )
}

/**
 * 记住卡片的聚焦进度（0 = 未聚焦，1 = 聚焦），带短暂淡入淡出。
 *
 * 返回 [State] 而非数值：在 [glassFocusPlate] 的绘制阶段读取，动画期间只重绘、不重组。
 *
 * @param focused 卡片当前是否聚焦
 */
@Composable
fun rememberGlassFocusProgress(focused: Boolean): State<Float> =
    animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(durationMillis = if (focused) 160 else 120),
        label = "glass-focus",
    )

/**
 * 单张卡片自带的玻璃板（没有共享图层时使用）：画在卡片后方，随聚焦淡入淡出。
 *
 * @param progress 聚焦进度，见 [rememberGlassFocusProgress]
 */
fun Modifier.glassFocusPlate(
    progress: State<Float>,
    geometry: GlassGeometry = GlassGeometry.Card,
): Modifier =
    drawBehind {
        val p = progress.value
        if (p <= 0f) return@drawBehind
        val plate = plateFor(Offset.Zero, size, geometry)
        drawGlassPlate(plate.rect, plate.radius, p)
    }

/**
 * 画玻璃外圈（中间留空给卡片）：一条与留白等宽的光泽渐变描边 + 3dp 亮边。只有两次描边，无裁剪。
 */
private fun DrawScope.drawGlassRing(
    rect: Rect,
    radius: Float,
    alpha: Float,
    pad: Float,
) {
    drawRoundRect(
        brush =
            Brush.verticalGradient(
                0f to Color(0x70FFFFFF),
                0.45f to Color(0x4DFFFFFF),
                1f to Color(0x40FFFFFF),
                startY = rect.top,
                endY = rect.bottom,
            ),
        topLeft = Offset(rect.left + pad / 2f, rect.top + pad / 2f),
        size = Size(rect.width - pad, rect.height - pad),
        cornerRadius = CornerRadius(radius - pad / 2f),
        style = Stroke(width = pad),
        alpha = alpha,
    )
    val stroke = 3.dp.toPx()
    drawRoundRect(
        color = Color(0xE6FFFFFF),
        topLeft = Offset(rect.left + stroke / 2f, rect.top + stroke / 2f),
        size = Size(rect.width - stroke, rect.height - stroke),
        cornerRadius = CornerRadius(radius - stroke / 2f),
        style = Stroke(width = stroke),
        alpha = alpha,
    )
}

/**
 * 画玻璃板：竖向光泽渐变 + 3dp 亮边。不用模糊和阴影，在电视 GPU 上开销很小。
 */
private fun DrawScope.drawGlassPlate(
    rect: Rect,
    radius: Float,
    alpha: Float,
) {
    drawRoundRect(
        brush =
            Brush.verticalGradient(
                0f to Color(0x70FFFFFF),
                0.45f to Color(0x4DFFFFFF),
                1f to Color(0x40FFFFFF),
                startY = rect.top,
                endY = rect.bottom,
            ),
        topLeft = rect.topLeft,
        size = rect.size,
        cornerRadius = CornerRadius(radius),
        alpha = alpha,
    )
    val stroke = 3.dp.toPx()
    drawRoundRect(
        color = Color(0xE6FFFFFF),
        topLeft = Offset(rect.left + stroke / 2f, rect.top + stroke / 2f),
        size = Size(rect.width - stroke, rect.height - stroke),
        cornerRadius = CornerRadius(radius - stroke / 2f),
        style = Stroke(width = stroke),
        alpha = alpha,
    )
}

/**
 * 自带共享玻璃板的容器：里面的 [glassFocusSource] 元素聚焦时，玻璃板以弹簧动画在它们之间飞动。
 *
 * 玻璃板画在内容下方（整块填充），适合背景透明的列表、按钮行。
 */
@Composable
fun GlassHighlightBox(
    modifier: Modifier = Modifier,
    contentAlignment: androidx.compose.ui.Alignment = androidx.compose.ui.Alignment.TopStart,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val state = remember { GlassHighlightState() }
    androidx.compose.foundation.layout.Box(modifier, contentAlignment = contentAlignment) {
        GlassHighlightLayer(state = state, modifier = Modifier.matchParentSize(), filled = true)
        androidx.compose.runtime.CompositionLocalProvider(LocalGlassHighlight provides state) {
            content()
        }
    }
}
