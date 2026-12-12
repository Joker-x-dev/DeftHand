package com.joker.defthand.feature.main.impl.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.squircle.isSquircleEnabled
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import com.joker.defthand.feature.main.api.R as MainRes

/**
 * 可滑出的侧边栏容器。
 *
 * 侧栏从左侧推入并占据大部分屏宽，主内容同步右移并缩小，只留一条贴右的窄边可见，
 * 形成「后台页面被推到一边」的层次。全程跟随手指，松手后按拖拽比例与弹簧曲线吸附。
 *
 * 几何关系与 Kimi 侧边栏一致：侧栏宽度取屏宽的 [SidebarWidthRatio]，主内容在图形层等比缩到
 * [MIN_SCALE] 并裁成圆角卡片，四周留出边距；内容始终保持整屏排版，展开过程不触发重新测量。
 *
 * @param open 侧边栏是否处于打开状态
 * @param onOpenChange 打开状态变化回调，手势吸附或点击主内容后触发
 * @param modifier 修饰符
 * @param enabled 是否启用侧栏；关闭时只渲染主内容
 * @param sidebarContent 侧边栏内容，占满侧栏区域
 * @param mainContent 主内容，占满整个容器
 * @author Joker.X
 */
@Composable
fun SwipeSidebarLayout(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    sidebarContent: @Composable BoxScope.() -> Unit,
    mainContent: @Composable BoxScope.() -> Unit,
) {
    if (!enabled) {
        // 未启用的页面直接渲染主内容，不创建侧栏与缩放层。
        Box(modifier = modifier.fillMaxSize()) { mainContent() }
        return
    }
    // 容器需要覆盖整屏（含系统栏），页面自身的 inset 由内部内容处理。
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        // 侧栏占屏宽固定比例，剩余部分留给主内容的可见窄边。
        val widthPx = with(density) { (maxWidth * SidebarWidthRatio).toPx() }
        val widthDp = maxWidth * SidebarWidthRatio
        // 主内容位移：0 为收起，widthPx 为打开；手势与动画共用同一份状态。
        val offset = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        // 手势进行中由手势独占位移，外部状态变化不再介入。
        var dragging by remember { mutableStateOf(false) }
        // 起手时的位移与累计拖动量：动画取值存在滞后，吸附判定改用这两项计算。
        var dragStartOffset by remember { mutableFloatStateOf(0f) }
        var dragDistance by remember { mutableFloatStateOf(0f) }
        val currentOnOpenChange by rememberUpdatedState(onOpenChange)

        /** 把位移吸附到指定锚点。 */
        suspend fun settle(target: Float) {
            offset.animateTo(
                targetValue = target,
                animationSpec = spring(
                    stiffness = Spring.StiffnessMediumLow,
                    dampingRatio = Spring.DampingRatioNoBouncy,
                ),
            )
        }

        // 外部开关变化时把位移过渡到锚点；手势期间跳过，由手势松手后自行吸附。
        LaunchedEffect(open, dragging, widthPx) {
            if (dragging) return@LaunchedEffect
            settle(if (open) widthPx else 0f)
        }

        // 展开进度只在绘制或手势回调里读取，动画过程中不触发重组与重新测量。
        // 禁止在组合逻辑中直接调用，否则会退回每帧重组。
        fun progressNow(): Float =
            if (widthPx <= 0f) 0f else (offset.value / widthPx).coerceIn(0f, 1f)

        // 描边颜色与 squircle 开关在组合期取值，绘制 lambda 内只使用结果。
        val outlineColor = AppColors.onSurface.copy(alpha = CardOutlineAlpha)
        val squircleEnabled = isSquircleEnabled()
        // 点击拦截层只在跨过阈值时切换一次，位移仍由图形层读取动画值。
        val interceptTouches by produceState(false) {
            snapshotFlow { progressNow() > ContentTouchThreshold }
                .distinctUntilChanged()
                .collect { value = it }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                // 横向拖动需要优先于系统返回手势，否则从屏幕左缘起手会被系统截获。
                .systemGestureExclusion()
                // 任意位置横向拖动都可以拉出侧栏：收起时向右拖开，展开时向左拖回。
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        dragDistance += delta
                        scope.launch {
                            offset.snapTo((offset.value + delta).coerceIn(0f, widthPx))
                        }
                    },
                    onDragStarted = {
                        dragging = true
                        dragStartOffset = offset.value
                        dragDistance = 0f
                    },
                    onDragStopped = { velocity ->
                        dragging = false
                        // 甩动优先于位移判定：向右快甩展开，向左快甩收起。
                        val settled = (dragStartOffset + dragDistance).coerceIn(0f, widthPx)
                        val shouldOpen = when {
                            velocity > FlingOpenVelocity -> true
                            velocity < -FlingOpenVelocity -> false
                            // 收起态需要拉过展开阈值，展开态需要拖回收起阈值。
                            dragStartOffset >= widthPx / 2f -> settled >= widthPx * CloseThresholdRatio
                            else -> settled >= widthPx * SwipeThresholdRatio
                        }
                        currentOnOpenChange(shouldOpen)
                        settle(if (shouldOpen) widthPx else 0f)
                    },
                ),
        ) {
            // 侧栏底板铺满整屏：卡片缩小后四周都会露出底板，
            // 因此与页面容器使用同一表面色，避免右侧留白比侧栏更亮。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppColors.surface),
            )
            // 侧栏内容限定在侧栏宽度内，随手势位移从屏幕左缘滑入与推走。
            Box(
                modifier = Modifier
                    .width(widthDp)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = offset.value - widthPx },
            ) {
                sidebarContent()
            }

            // 主内容：整体右移并轻微缩小，形成悬浮卡片，只留贴右的窄边可见。
            // 缩放、位移、圆角裁剪与描边都在绘制阶段读取动画值，展开过程不重组页面。
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val fullWidthPx = with(density) { maxWidth.toPx() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // 居中缩放自带一半内缩，反向平移同样的内缩量，
                        // 再叠加打开位移，使卡片左边缘正好落在侧栏右边界上。
                        .graphicsLayer {
                            val scale = scaleAt(progressNow())
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.value - fullWidthPx * (1f - scale) / 2f
                        }
                        // 圆角裁剪在图形层完成；半径按缩放反向补偿，视觉圆角保持稳定。
                        .graphicsLayer {
                            val p = progressNow()
                            val scale = scaleAt(p)
                            clip = p > 0f
                            if (p > 0f) {
                                val visualRadius = RadiusExtraLarge * p
                                val radius = if (scale > 0f) visualRadius / scale else visualRadius
                                shape = if (squircleEnabled) {
                                    SquircleShape(radius)
                                } else {
                                    RoundedCornerShape(radius)
                                }
                            }
                        }
                        .background(AppColors.surface),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        content = mainContent,
                    )
                    // 描边在内容之后绘制：squircleBorder 的 onDrawBehind 会被卡片底色盖住。
                    // 线宽与半径同样按缩放反向补偿，视觉线宽保持 1.5dp。
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                drawContent()
                                val p = progressNow()
                                if (p <= 0f) return@drawWithContent
                                val scale = scaleAt(p)
                                val safeScale = if (scale > 0f) scale else 1f
                                val visualRadius = RadiusExtraLarge * p
                                val radius = visualRadius / safeScale
                                val shape: Shape = if (squircleEnabled) {
                                    SquircleShape(radius)
                                } else {
                                    RoundedCornerShape(radius)
                                }
                                val strokePx = 1.5.dp.toPx() / safeScale
                                val half = strokePx / 2f
                                translate(half, half) {
                                    val outline = shape.createOutline(
                                        size = Size(size.width - strokePx, size.height - strokePx),
                                        layoutDirection = layoutDirection,
                                        density = this,
                                    )
                                    drawOutline(
                                        outline = outline,
                                        color = outlineColor.copy(alpha = CardOutlineAlpha * p),
                                        style = Stroke(width = strokePx),
                                    )
                                }
                            },
                    )
                }
            }

            // 点击主内容的可见区域收起侧栏；只在接近完全打开时拦截，避免遮挡交互。
            if (interceptTouches) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationX = offset.value }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { currentOnOpenChange(false) },
                )
            }
        }
    }
}

/** 侧栏宽度占屏宽的比例，剩余部分为主内容的可见窄边。 */
private const val SidebarWidthRatio = 0.85f

/** 侧栏完全打开时主内容的缩放比例，留出上下悬浮边距。 */
private const val MIN_SCALE = 0.92f

/**
 * 按打开进度插值主内容的缩放比例。
 *
 * @param progress 打开进度，0 为完全收起
 * @return 当前应使用的缩放比例
 * @author Joker.X
 */
private fun scaleAt(progress: Float): Float = 1f - progress * (1f - MIN_SCALE)


/** 甩动打开侧栏所需的最小速度，单位像素每秒。 */
private const val FlingOpenVelocity = 800f

/** 展开态拖回时仍判定为打开的下限比例。 */
private const val CloseThresholdRatio = 0.6f

/** 松手后判定为打开所需的拖拽比例。 */
private const val SwipeThresholdRatio = 0.25f

/** 主内容拦截点击所需的最小打开进度。 */
private const val ContentTouchThreshold = 0.9f

/** 卡片描边的渐隐强度。 */
private const val CardOutlineAlpha = 0.10f
/**
 * 可滑出的侧边栏容器浅色 + 深色预览。
 *
 * 左右两栏使用同一份占位内容，用于确认侧栏宽度、主内容圆角与两者之间的层次关系。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun SwipeSidebarLayoutPreview() {
    // 侧栏与主内容共用同一份占位布局，只用于确认几何关系。
    val placeholder: @Composable BoxScope.() -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = SpaceHorizontalLarge,
                    vertical = SpaceVerticalLarge,
                ),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalLarge),
        ) {
            AppText(
                text = stringResource(MainRes.string.workspace_sidebar_settings),
                level = AppTextLevel.BODY,
                color = AppColors.onSurface,
            )
        }
    }
    AppTheme {
        SwipeSidebarLayout(
            open = true,
            onOpenChange = {},
            sidebarContent = placeholder,
            mainContent = placeholder,
        )
    }
}