package com.joker.defthand.core.ui.component.floating

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrain
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.SizeIconButton
import com.joker.defthand.core.designsystem.theme.SpacePaddingMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.designsystem.theme.SquircleWeightCapsule
import com.joker.defthand.core.designsystem.theme.SquircleWeightNormal
import com.joker.defthand.core.designsystem.theme.squircleShape
import io.github.suqi8.coui.kmp.effect.LocalCOUIMaterialEffectEnabled
import io.github.suqi8.coui.kmp.effect.LocalMaterialBackdrop
import io.github.suqi8.coui.kmp.effect.LocalPanelMaterialBlur
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 在有界区域内共享收起态和展开态的外壳。相对坐标在尺寸变化时保留停靠方向。
 * @param expanded 是否展开面板
 * @param onExpand 点击收起态的事件
 * @param modifier 指定舞台尺寸
 * @param dock 松手策略
 * @param compactWidth 收起态宽度，默认圆球，可加宽为胶囊
 * @param compactHeight 收起态高度，快捷操作组可容纳多行
 * @param dimWhenIdle 静置后降低不透明度
 * @param tuckWhenIdle 贴边静置后将部分控件移出可视范围
 * @param slow 是否慢放动画
 * @param initialPosition 初始位置占可移动范围的比例
 * @param panelRadius 展开面板的目标圆角
 * @param animatePanelSize 内容变化时平滑过渡面板尺寸
 * @param systemWindow 由系统窗口负责定位和拖动，仅在组合内执行形状过渡
 * @param systemCompactGesture 系统窗口收起态轮廓内的操作，不包含阴影留白
 * @param proxyPressed 外部触摸代理的按压状态
 * @param anchorCenter 系统触摸代理提供的屏幕中心点，传入时由宿主处理手势
 * @param onCompactBounds 收起态实际触摸矩形
 * @param compact 收起态图标或胶囊内容
 * @param panel 展开态内容，自行提供收起操作
 */
@Composable
fun AppFloatingStage(
    expanded: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    dock: FloatingDock = FloatingDock.Inertia,
    compactWidth: Dp = FloatingBallSize,
    compactHeight: Dp = if (compactWidth > FloatingBallSize) SizeIconButton else FloatingBallSize,
    dimWhenIdle: Boolean = false,
    tuckWhenIdle: Boolean = false,
    slow: Boolean = false,
    initialPosition: Offset = Offset(1f, 0.55f),
    panelRadius: Dp = RadiusExtraLarge,
    animatePanelSize: Boolean = true,
    systemWindow: Boolean = false,
    systemCompactGesture: Modifier = Modifier,
    proxyPressed: Boolean = false,
    anchorCenter: Offset? = null,
    onCompactBounds: ((IntRect) -> Unit)? = null,
    compact: @Composable () -> Unit,
    panel: @Composable () -> Unit,
) {
    val speed = if (slow) 3 else 1
    val progress by animateFloatAsState(
        if (expanded) 1f else 0f, tween(280 * speed), label = "floatingExpansion",
    )
    var horizontal by rememberSaveable { mutableStateOf(initialPosition.x.coerceIn(0f, 1f)) }
    var vertical by rememberSaveable { mutableStateOf(initialPosition.y.coerceIn(0f, 1f)) }
    val radius by animateDpAsState(panelRadius, tween(240 * speed), label = "panelRadius")
    // 球与任务胶囊切换时，布局、裁剪和停靠边界使用同一组过渡尺寸。
    val animatedWidth by animateDpAsState(compactWidth, tween(240 * speed), label = "compactWidth")
    val animatedHeight by animateDpAsState(compactHeight, tween(240 * speed), label = "compactHeight")
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed || proxyPressed) 0.96f else 1f, label = "pressScale")
    // 只观察按压，点击和拖动仍由当前宿主处理。
    val pressGesture: (() -> Unit) -> Modifier = { onDown ->
        Modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    onDown()
                    pressed = true
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        pressed = false
                    }
                }
            }
    }
    val host = if (systemWindow) LocalFloatingWindowMotion.current else null
    var settling by remember { mutableStateOf<Job?>(null) }
    var idle by remember { mutableStateOf(false) }
    val compactActive = !expanded && progress == 0f && !pressed && !proxyPressed && (!systemWindow || host != null)
    LaunchedEffect(compactActive, settling, dimWhenIdle, tuckWhenIdle, dock) {
        idle = false
        if (compactActive && (dimWhenIdle || tuckWhenIdle)) {
            settling?.join()
            delay(2500)
            idle = true
        }
    }
    val dim by animateFloatAsState(
        if (idle && dimWhenIdle) 1f else 0f, tween(if (idle) 240 else 100), label = "idleDim",
    )
    val tuckProgress by animateFloatAsState(
        if (idle && tuckWhenIdle && dock != FloatingDock.Free) 1f else 0f,
        tween(220), label = "edgeTuck",
    )
    if (systemWindow) {
        SideEffect {
            // 展开期间恢复完整窗口，不将半隐藏偏移带入面板。
            if (expanded || progress > 0f) host?.invoke(FloatingDock.Free, 0f)
            else host?.invoke(dock, tuckProgress)
        }
        FloatingSurface(
            progress, animatedWidth, animatedHeight, radius, modifier,
            gesture = if (!expanded && progress == 0f) (pressGesture {}).then(systemCompactGesture) else Modifier,
            scale = scale, dim = dim, systemWindow = true, animatePanelSize = animatePanelSize, compact = compact, panel = panel,
        )
        return
    }
    BoxWithConstraints(modifier.padding(SpacePaddingMedium)) {
        val density = LocalDensity.current
        val width = with(density) { animatedWidth.roundToPx() }.coerceAtMost(constraints.maxWidth)
        val height = with(density) { animatedHeight.roundToPx() }.coerceAtMost(constraints.maxHeight)
        val limit = Offset((constraints.maxWidth - width).toFloat(), (constraints.maxHeight - height).toFloat())
        val position = { Offset(horizontal * limit.x, vertical * limit.y) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(dock, limit) {
            // 停靠策略或可用区域变化后，旧动画的目标不再有效。
            settling?.cancel()
        }
        val tuck = if (horizontal == 0f || horizontal == 1f) {
            (width / 2f + with(density) { SpacePaddingMedium.toPx() }) * (horizontal * 2f - 1f) * tuckProgress
        } else 0f
        val drag = if (anchorCenter != null || expanded || progress > 0f) Modifier else Modifier
            .then(pressGesture { settling?.cancel() })
            .pointerInput(limit, dock, speed) {
                val tracker = VelocityTracker()
                var displacement = Offset.Zero
                detectDragGestures(
                    onDragStart = {
                        tracker.resetTracking()
                        displacement = Offset.Zero
                    },
                    onDragEnd = {
                        val velocity = tracker.calculateVelocity()
                        val release = Offset(velocity.x, velocity.y)
                        val start = position()
                        val target = dock.destination(start, release, limit)
                        if (target != start) {
                            settling = scope.launch {
                                // 慢放按时间比例同步缩放刚度与初速度，保持相同运动轨迹。
                                val initial = if (dock == FloatingDock.Inertia) release / speed.toFloat() else Offset.Zero
                                animate(
                                    typeConverter = Offset.VectorConverter,
                                    initialValue = start,
                                    targetValue = target,
                                    initialVelocity = initial,
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 550f / (speed * speed)),
                                ) { value, _ ->
                                    val point = value.boundedBy(limit)
                                    if (limit.x > 0) horizontal = point.x / limit.x
                                    if (limit.y > 0) vertical = point.y / limit.y
                                }
                            }
                        }
                    },
                ) { change, delta ->
                    change.consume()
                    // 以累计位移跟踪速度，避免移动窗口自身的局部坐标抵消手指速度。
                    displacement += delta
                    tracker.addPosition(change.uptimeMillis, displacement)
                    val point = (position() + delta).boundedBy(limit)
                    if (limit.x > 0) horizontal = point.x / limit.x
                    if (limit.y > 0) vertical = point.y / limit.y
                }
            }
            .clickable(onClick = onExpand)
        // 外部触控代理与舞台共用紧凑态坐标，避免将舞台全屏范围登记为触摸区。
        val inset = with(density) { SpacePaddingMedium.roundToPx() }
        val external = anchorCenter?.let {
            Offset(it.x - inset - width / 2f, it.y - inset - height / 2f).boundedBy(limit)
        }
        if (onCompactBounds != null && !expanded) {
            val anchor = external ?: position()
            SideEffect {
                val left = anchor.x.roundToInt() + inset
                val top = anchor.y.roundToInt() + inset
                onCompactBounds(IntRect(left, top, left + width, top + height))
            }
        }
        val placement = Modifier.fillMaxSize().layout { measurable, bounds ->
            val child = measurable.measure(bounds.copy(minWidth = 0, minHeight = 0))
            layout(bounds.maxWidth, bounds.maxHeight) {
                // 面板围绕球心展开，靠近边缘时只向剩余空间延伸。
                val anchor = external ?: position()
                val x = (anchor.x + (width - child.width) / 2f).roundToInt()
                val y = (anchor.y + (height - child.height) / 2f).roundToInt()
                child.place(
                    x.coerceIn(0, bounds.maxWidth - child.width) + tuck.roundToInt(),
                    y.coerceIn(0, bounds.maxHeight - child.height),
                )
            }
        }
        FloatingSurface(
            progress, animatedWidth, animatedHeight, radius,
            modifier = placement,
            gesture = drag, scale = scale, dim = dim, speed = speed,
            animatePanelSize = animatePanelSize, compact = compact, panel = panel,
        )
    }
}

/** 测量过程中记录终态与过渡区域，不把逐帧的裁剪尺寸写回系统窗口。 */
private class WindowMeasure {
    /** 面板最终排版尺寸。 */
    var target = IntSize.Zero
    /** 动画期间覆盖起点和终点的最小窗口。 */
    var envelope = IntSize.Zero
}

/**
 * 统一圆球、胶囊和面板的尺寸、曲率及内容透明度。
 * @param progress 展开进度
 * @param animatedWidth 紧凑宽度
 * @param animatedHeight 紧凑高度
 * @param radius 面板圆角
 * @param modifier 定位与尺寸
 * @param gesture 宿主手势
 * @param scale 按压比例
 * @param dim 静置淡化程度
 * @param speed 动画时长倍率
 * @param systemWindow 是否需要稳定系统窗口外框
 * @param animatePanelSize 面板是否平滑调整大小
 * @param compact 收起内容
 * @param panel 展开内容
 */
@Composable
private fun FloatingSurface(
    progress: Float,
    animatedWidth: Dp,
    animatedHeight: Dp,
    radius: Dp,
    modifier: Modifier,
    gesture: Modifier = Modifier,
    scale: Float = 1f,
    dim: Float = 0f,
    speed: Int = 1,
    systemWindow: Boolean = false,
    animatePanelSize: Boolean,
    compact: @Composable () -> Unit,
    panel: @Composable () -> Unit,
) {
    val measure = remember { WindowMeasure() }
    val frame = if (!systemWindow) Modifier else Modifier.layout { measurable, constraints ->
        val child = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val target = measure.target
        // 展开只申请一次终态空间，收起在裁剪结束后才缩小系统窗口。
        val size = if (progress == 0f || (progress == 1f && child.width == target.width && child.height == target.height)) {
            IntSize(child.width, child.height)
        } else {
            IntSize(maxOf(measure.envelope.width, target.width, child.width), maxOf(measure.envelope.height, target.height, child.height))
        }
        measure.envelope = constraints.constrain(size)
        layout(measure.envelope.width, measure.envelope.height) { child.place(0, 0) }
    }
    val shape = squircleShape(
        radius = lerp(minOf(animatedHeight, animatedWidth) / 2, radius, progress),
        weight = lerp(SquircleWeightCapsule, SquircleWeightNormal, progress),
    )
    Box(
        // 独立窗口只分配实测大小，阴影需在窗口边界内留出透明绘制区域。
        modifier.then(if (systemWindow) Modifier.padding(SpacePaddingMedium) else Modifier).then(frame)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            // 阴影独立于内容的透明度图层，避免离屏合成按矩形边界截断阴影。
            .floatingShadow(shape, dim)
            .clip(shape)
            .graphicsLayer { alpha = 1f - dim * 0.4f }
            .background(floatingSurfaceColor())
            .then(gesture)
            .layout { measurable, bounds ->
                // 内容按最终尺寸排版，动画只改变裁剪边界，避免文字逐帧换行。
                val child = measurable.measure(bounds)
                val w = lerp(animatedWidth.roundToPx().coerceAtMost(bounds.maxWidth), child.width, progress)
                val h = lerp(animatedHeight.roundToPx().coerceAtMost(bounds.maxHeight), child.height, progress)
                layout(w, h) { child.place((w - child.width) / 2, (h - child.height) / 2) }
            },
        contentAlignment = Alignment.Center,
    ) {
        // 独立窗口无法复用页面的背景采样层，收起和展开内容统一使用实色材质。
        AppFloatingHost {
            if (progress < 1f) {
                Box(Modifier.widthIn(max = animatedWidth).alpha((1f - progress * 3).coerceAtLeast(0f))) {
                    compact()
                }
            }
            if (progress > 0f) {
                // 仅对面板内容做尺寸过渡，避免与收起时的外层裁剪重复插值。
                val sizeMotion = if (animatePanelSize) {
                    Modifier.animateContentSize(tween(240 * speed), alignment = Alignment.TopStart)
                } else Modifier
                val target = if (!systemWindow) Modifier else Modifier.layout { measurable, constraints ->
                    val child = measurable.measure(constraints)
                    measure.target = IntSize(child.width, child.height)
                    layout(child.width, child.height) { child.place(0, 0) }
                }
                Box((if (systemWindow) Modifier else Modifier.widthIn(max = 340.dp)).then(sizeMotion).then(target).alpha(progress * progress)) { panel() }
            }
        }
    }

}

/** 悬浮球直径，同时作为收起态胶囊的高度。 */
val FloatingBallSize = 52.dp

/**
 * 独立窗口缺少可采样的页面背板，统一关闭材质和模糊。
 * @param content 已由窗口宿主提供主题的交互内容
 */
@Composable
fun AppFloatingHost(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalCOUIMaterialEffectEnabled provides false,
        LocalMaterialBackdrop provides null,
        LocalPanelMaterialBlur provides null,
        LocalPopupMaterialBlur provides null,
    ) {
        content()
    }
}

/**
 * 悬浮球、面板和附属提示共用的外阴影。
 * @param shape 裁剪轮廓
 * @param dim 静置淡化进度
 * @return 保留内容外部阴影的修饰符
 */
fun Modifier.floatingShadow(shape: Shape, dim: Float = 0f): Modifier =
    shadow(SpacePaddingSmall * (1f - dim), shape, clip = false)
