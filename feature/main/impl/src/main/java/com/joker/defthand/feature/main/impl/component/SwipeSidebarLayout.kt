package com.joker.defthand.feature.main.impl.component

import androidx.compose.animation.core.animate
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.setOutline
import androidx.compose.ui.graphics.rememberGraphicsLayer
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
        var offsetPx by remember { mutableFloatStateOf(0f) }
        // 拖动期间由手势独占位移，松手后交给吸附动画。
        var dragging by remember { mutableStateOf(false) }
        // 同一帧内开始并结束的短拖动也需要触发吸附。
        var dragSession by remember { mutableIntStateOf(0) }
        // 起手位置决定采用展开阈值或收起阈值。
        var dragStartOffset by remember { mutableFloatStateOf(0f) }
        val currentOnOpenChange by rememberUpdatedState(onOpenChange)

        // 由展开状态统一驱动吸附，避免松手和外部状态更新重复启动动画。
        LaunchedEffect(open, dragging, dragSession, widthPx) {
            if (dragging) return@LaunchedEffect
            val targetPx = if (open) widthPx else 0f
            if (offsetPx == targetPx) return@LaunchedEffect
            animate(
                initialValue = offsetPx,
                targetValue = targetPx,
                animationSpec = spring(
                    stiffness = Spring.StiffnessMediumLow,
                    dampingRatio = Spring.DampingRatioNoBouncy,
                ),
            ) { value, _ ->
                // 手势开始与组合取消之间可能相隔一帧，避免动画覆盖触摸位移。
                if (!dragging) offsetPx = value
            }
        }

        /** @return 侧栏展开比例，范围为 0 到 1。 */
        fun progressNow(): Float =
            if (widthPx <= 0f) 0f else (offsetPx / widthPx).coerceIn(0f, 1f)

        // 描边颜色与 squircle 开关在组合期取值，绘制 lambda 内只使用结果。
        val outlineColor = AppColors.onSurface.copy(alpha = CardOutlineAlpha)
        val squircleEnabled = isSquircleEnabled()
        // 点击拦截层只在跨过阈值时切换一次，位移仍由图形层读取动画值。
        val interceptTouches by remember(widthPx) {
            derivedStateOf { progressNow() > ContentTouchThreshold }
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
                        // 逐次限制位移，抵达边界后反向拖动可立即响应。
                        offsetPx = (offsetPx + delta).coerceIn(0f, widthPx)
                    },
                    onDragStarted = {
                        dragging = true
                        dragSession++
                        dragStartOffset = offsetPx
                    },
                    onDragStopped = { velocity ->
                        dragging = false
                        // 甩动优先于位移判定：向右快甩展开，向左快甩收起。
                        val shouldOpen = when {
                            velocity > FlingOpenVelocity -> true
                            velocity < -FlingOpenVelocity -> false
                            // 收起态需要拉过展开阈值，展开态需要拖回收起阈值。
                            dragStartOffset >= widthPx / 2f -> offsetPx >= widthPx * CloseThresholdRatio
                            else -> offsetPx >= widthPx * SwipeThresholdRatio
                        }
                        currentOnOpenChange(shouldOpen)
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
            // 布局坐标只在交互区域切换时更新，避免每帧触发材质子节点的全局定位回调。
            val anchorPx = if (interceptTouches) widthPx else 0f
            Box(
                modifier = Modifier
                    .width(widthDp)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = anchorPx - widthPx }
                    .drawWithContent {
                        translate(left = offsetPx - anchorPx) {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) {
                sidebarContent()
            }

            // 独立绘制层承载卡片变换，主页面与材质采样层的相对位置保持不变。
            val cardLayer = rememberGraphicsLayer()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = anchorPx }
                    .drawWithContent {
                        val progress = progressNow()
                        val scale = scaleAt(progress)
                        cardLayer.record { this@drawWithContent.drawContent() }
                        cardLayer.scaleX = scale
                        cardLayer.scaleY = scale
                        // 抵消居中缩放产生的内缩，卡片左边缘与侧栏右边缘对齐。
                        cardLayer.translationX = offsetPx - anchorPx - size.width * (1f - scale) / 2f
                        cardLayer.clip = progress > 0f
                        if (progress > 0f) {
                            val radius = RadiusExtraLarge * progress / scale
                            val shape = if (squircleEnabled) SquircleShape(radius) else RoundedCornerShape(radius)
                            cardLayer.setOutline(shape.createOutline(size, layoutDirection, this))
                        }
                        drawLayer(cardLayer)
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

            // 点击主内容的可见区域收起侧栏；只在接近完全打开时拦截，避免遮挡交互。
            if (interceptTouches) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationX = offsetPx }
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