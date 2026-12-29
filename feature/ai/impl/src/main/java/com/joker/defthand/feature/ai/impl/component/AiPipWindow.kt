package com.joker.defthand.feature.ai.impl.component

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import android.os.SystemClock
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.squircleShape
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.service.window.LocalWindowGesture
import com.joker.defthand.core.ui.component.floating.FloatingEdgeMargin
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.feature.ai.impl.R as AiPipRes
import com.joker.defthand.feature.ai.impl.runtime.display.AiDisplaySession
import com.joker.defthand.feature.ai.impl.runtime.display.AiPipSizeStore
import com.joker.defthand.feature.ai.impl.runtime.display.AiPipUiState
import com.joker.defthand.feature.ai.api.runtime.AutomationCompletionTone
import com.joker.defthand.feature.ai.api.runtime.AutomationOverlayGateway
import io.github.suqi8.coui.kmp.squircle.squircleBorder
import io.github.suqi8.coui.kmp.squircle.squircleSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 小窗内容。
 *
 * 画面铺满窗口，「更多」圆点与控制条悬浮在画面顶部，不额外占用标题栏高度。
 * 四角拖拽等比缩放，缩到最小即挂起态：四周显示半透明描边、整块可拖动、点击恢复默认大小。
 * 收起态只保留应用图标，点击图标回到展开态。
 *
 * @param onClose 关闭回调
 * @param onSessionLost 会话失效回调，虚拟屏释放后触发，用于关闭已无画面的窗口
 * @author Joker.X
 */
@Composable
fun AiPipWindow(
    onClose: () -> Unit,
    onSessionLost: () -> Unit = {},
) {
    val frame by AiDisplaySession.frames.collectAsState()
    val operable by AiDisplaySession.operable.collectAsState()
    val displayId by AiDisplaySession.displayId.collectAsState()
    val targetPackage by AiDisplaySession.targetPackage.collectAsState()
    val barExpanded by AiPipUiState.barExpanded.collectAsState()
    // 小窗内光圈跟随当前活跃任务：执行过工具调用才点亮，纯问答不点亮；结束时转绿或转红。
    val taskActive by AutomationOverlayGateway.taskActive.collectAsState()
    val completion by AutomationOverlayGateway.completion.collectAsState()
    val glowState = when {
        taskActive -> AiGlowState.NORMAL
        completion?.tone == AutomationCompletionTone.SUCCESS -> AiGlowState.SUCCESS
        completion?.tone == AutomationCompletionTone.FAILURE -> AiGlowState.FAILURE
        else -> AiGlowState.NORMAL
    }
    // 会话释放后窗口不应继续存在；仅在曾经激活过时判定失效，避免启动瞬间误关。
    var sessionWasActive by remember { mutableStateOf(AiDisplaySession.active) }
    LaunchedEffect(displayId) {
        if (displayId != AiDisplaySession.INVALID_DISPLAY) {
            sessionWasActive = true
        } else if (sessionWasActive) {
            onSessionLost()
        }
    }

    PipWindowContent(
        frame = frame,
        operable = operable,
        targetPackage = targetPackage,
        barExpanded = barExpanded,
        collapseBar = AiPipUiState::collapseBar,
        glowState = glowState,
        onClose = onClose,
    )
}

/**
 * 小窗交互预览，仅使用本地画面与手势，不绑定显示服务或持久化窗口尺寸。
 * @param drag 窗口拖动手势
 * @param onClose 关闭预览
 * @param content 虚拟屏的替代画面
 */
@Composable
fun AiPipWindowPreview(drag: Modifier, onClose: () -> Unit, content: @Composable () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    PipWindowContent(
        frame = null,
        operable = false,
        targetPackage = LocalContext.current.packageName,
        barExpanded = expanded,
        collapseBar = { expanded = false },
        glowState = AiGlowState.NORMAL,
        onClose = onClose,
        drag = drag,
        handle = drag.pointerInput(Unit) { detectTapGestures { expanded = !expanded } },
        preview = content,
    )
}

/**
 * 正式窗口和预览共用的画面、控制胶囊、四角手柄与收放动画。
 * @param frame 实时屏幕帧
 * @param operable 是否允许向虚拟屏发送触摸
 * @param targetPackage 收起时的应用图标来源
 * @param barExpanded 顶部胶囊展开状态
 * @param collapseBar 收起控制胶囊
 * @param glowState 任务光效
 * @param onClose 关闭窗口
 * @param drag 挂起与收起态拖动手势
 * @param handle 顶部胶囊手势
 * @param preview 本地预览画面，空值表示真实会话
 */
@Composable
private fun PipWindowContent(
    frame: Bitmap?,
    operable: Boolean,
    targetPackage: String?,
    barExpanded: Boolean,
    collapseBar: () -> Unit,
    glowState: AiGlowState,
    onClose: () -> Unit,
    drag: Modifier = LocalWindowGesture.current,
    handle: Modifier = LocalWindowGesture.current,
    preview: (@Composable () -> Unit)? = null,
) {
    // 胶囊展开后一段时间没有操作就自动收回，避免长时间盖住画面。
    LaunchedEffect(barExpanded) {
        if (barExpanded) {
            delay(4000L)
            collapseBar()
        }
    }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    // 在预览舞台中保留拖动空间，最大高度限制在可见区域内。
    val defaultScale = if (preview == null) AiPipSizeStore.DEFAULT_SCALE else 0.72f
    val maxScale = if (preview == null) AiPipSizeStore.MAX_SCALE else 0.88f
    val scale = remember { Animatable(if (preview == null) AiPipSizeStore.read() else defaultScale) }
    // 小尺寸预览展开操作栏时，为四个操作键留出完整宽度。
    LaunchedEffect(barExpanded) {
        if (preview != null && barExpanded && scale.value < defaultScale) {
            scale.animateTo(defaultScale, tween(200))
        }
    }
    var collapsed by remember { mutableStateOf(false) }
    // 收起进度：0 为展开卡片，1 为方形图标；尺寸、圆角、内边距与内容淡入淡出都由它驱动。
    val collapse = remember { Animatable(if (collapsed) 1f else 0f) }
    LaunchedEffect(collapsed) {
        collapse.animateTo(
            targetValue = if (collapsed) 1f else 0f,
            animationSpec = tween(if (collapsed) 220 else 200),
        )
    }
    // 拖拽缩放期间才显示四角标识，平时不干扰画面。
    var resizing by remember { mutableStateOf(false) }
    // 最近一次触摸窗口的时刻，用于让圆角弧线在操作后短暂停留再自动隐去。
    var lastTouchAt by remember { mutableLongStateOf(0L) }
    var arcsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(lastTouchAt) {
        if (lastTouchAt == 0L) return@LaunchedEffect
        arcsVisible = true
        delay(2500L)
        arcsVisible = false
    }
    val aspect = remember(frame) {
        val bitmap = frame ?: return@remember 0.46f
        if (bitmap.height <= 0) 0.46f else bitmap.width.toFloat() / bitmap.height
    }
    val currentScale = scale.value
    val isMin = currentScale <= AiPipSizeStore.MIN_SCALE + 0.002f
    val compact = isMin || collapsed
    val collapseProgress = collapse.value
    val expandedCardWidth = 220.dp * currentScale
    val expandedCardHeight = expandedCardWidth / aspect.coerceIn(0.3f, 2.2f)
    val cardWidth = lerp(expandedCardWidth, 52.dp, collapseProgress)
    val cardHeight = lerp(expandedCardHeight, 52.dp, collapseProgress)
    // 卡片四周固定留透明边距，展开、挂起与收起态统一与屏幕边缘保持同一间距。
    val marginHorizontal = FloatingEdgeMargin
    val marginTop = FloatingEdgeMargin
    val marginBottom = FloatingEdgeMargin
    val width = cardWidth + marginHorizontal * 2
    val height = cardHeight + marginTop + marginBottom
    // 动作落点从目标屏坐标映射到卡片坐标：与画面绘制一致按 cover 缩放并居中。
    val displayWidthPx = if (preview != null) 1 else AiDisplaySession.displayWidth.coerceAtLeast(1)
    val displayHeightPx = if (preview != null) 1 else AiDisplaySession.displayHeight.coerceAtLeast(1)
    val cardWidthPx = with(density) { cardWidth.toPx() }
    val cardHeightPx = with(density) { cardHeight.toPx() }
    val coverScale = maxOf(cardWidthPx / displayWidthPx, cardHeightPx / displayHeightPx)
    val coverOffsetX = (cardWidthPx - displayWidthPx * coverScale) / 2f
    val coverOffsetY = (cardHeightPx - displayHeightPx * coverScale) / 2f
    // 触摸节流用的时间戳，仅在协程外读取，避免每帧触发重组。
    var lastTouchAtLast by remember { mutableLongStateOf(0L) }
    val baseWidthDp = 220.dp.value
    val cornerRadius = lerp(16.dp, 14.dp, collapseProgress)
    // 投影只接受 Shape，取与卡片填充、描边同一份平滑圆角几何。
    val shape = squircleShape(cornerRadius)
    val overlayColor = AppColors.surface.copy(alpha = 0.92f)
    val borderColor = AppColors.surface.copy(alpha = 0.55f)
    // 圆角弧线与卡片同色，深浅色主题下都跟随设计令牌。
    val arcLightColor = AppColors.surface

    // 拖拽时逐帧提交尺寸，让窗口跟随手指；松手落盘，下次打开保持同一大小。
    val resizeBy: (Float) -> Unit = { deltaPx ->
        val deltaDp = with(density) { deltaPx.toDp().value }
        scope.launch {
            scale.snapTo(
                (scale.value + deltaDp / baseWidthDp)
                    .coerceIn(AiPipSizeStore.MIN_SCALE, maxScale),
            )
        }
    }
    val persistScale: () -> Unit = { if (preview == null) AiPipSizeStore.write(scale.value) }
    // 挂起是临时状态，不写入存储，避免下次打开停在小尺寸。
    val animateTo: (Float, Boolean) -> Unit = { target, persist ->
        scope.launch { scale.animateTo(target, tween(220)) }
        if (persist && preview == null) AiPipSizeStore.write(target)
    }
    val expand: () -> Unit = {
        collapsed = false
        animateTo(defaultScale, true)
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .then(if (compact) drag else Modifier)
            // 只观察事件、不消费，用于驱动圆角弧线的显隐节流。
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed }) {
                            val now = SystemClock.uptimeMillis()
                            if (now - lastTouchAtLast > 200L) {
                                lastTouchAtLast = now
                                lastTouchAt = now
                            }
                        }
                    }
                }
            }
            .drawWithContent {
                // 先画卡片内容，再把圆角弧线覆盖在上层，避免被卡片阴影遮挡。
                drawContent()
                if (compact) return@drawWithContent
                // 圆角弧线只在操作窗口时出现，操作结束后自动隐去；收起过程中一并淡出。
                if ((!resizing && !arcsVisible) || collapseProgress > 0.01f) return@drawWithContent
                // 两段圆角挂耳画在卡片下方的透明边距里，位于窗口之外，与系统小窗观感一致。
                val stroke = (if (resizing) 6.dp else 4.dp).toPx()
                val marginH = FloatingEdgeMargin.toPx()
                val cardBottom = size.height - FloatingEdgeMargin.toPx()
                // 弧线与卡片圆角同心、半径外扩，贴着圆角绕过去，而不是吊在下方。
                val arcCornerRadius = cornerRadius.toPx()
                val radius = arcCornerRadius +
                    if (resizing) (4.dp + 2.dp).toPx() else 4.dp.toPx()
                val leftCenter = Offset(marginH + arcCornerRadius, cardBottom - arcCornerRadius)
                val rightCenter = Offset(
                    marginH + cardWidth.toPx() - arcCornerRadius,
                    cardBottom - arcCornerRadius,
                )
                listOf(
                    90f to Offset(leftCenter.x - radius, leftCenter.y - radius),
                    0f to Offset(rightCenter.x - radius, rightCenter.y - radius),
                ).forEach { (startAngle, arcOffset) ->
                    drawArc(
                        color = arcLightColor,
                        startAngle = startAngle,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = arcOffset,
                        size = Size(radius * 2, radius * 2),
                        style = Stroke(width = stroke),
                    )
                }
            },
    ) {
        Box(
            modifier = Modifier
                .padding(
                    start = marginHorizontal,
                    top = marginTop,
                    end = marginHorizontal,
                    bottom = marginBottom,
                )
                .fillMaxSize()
                // 收起过程中边距收窄，投影会挤在窗口四角发黑，因此随收起进度淡出。
                .shadow(elevation = 6.dp * (1f - collapseProgress), shape = shape, clip = false)
                // 平滑圆角填充与裁剪：关闭平滑圆角时自动回退为圆弧圆角。
                .squircleSurface(color = AppColors.surface, cornerRadius = cornerRadius)
                // 挂起与收起态四周描边区分状态；描边随收起进度渐显，避免一开始就整圈跳出。
                .then(
                    if (compact) {
                        // 挂起态描边常驻；收起途中随进度渐显，收起完成后保持可见。
                        val borderAlpha = if (isMin) 0.55f else 0.55f * collapseProgress
                        Modifier.squircleBorder(
                            width = 1.5.dp,
                            color = borderColor.copy(alpha = borderAlpha),
                            cornerRadius = cornerRadius,
                        )
                    } else {
                        Modifier
                    },
                )
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(compact, operable) {
                    detectTapGestures { offset ->
                        if (compact) {
                            // 挂起与收起态点击即展开，优先于向目标应用转发。
                            expand()
                            return@detectTapGestures
                        }
                        if (!operable) return@detectTapGestures
                        val widthPx = size.width.toFloat()
                        val heightPx = size.height.toFloat()
                        if (widthPx <= 0f || heightPx <= 0f) return@detectTapGestures
                        val targetX = (offset.x / widthPx * AiDisplaySession.displayWidth).toInt()
                        val targetY = (offset.y / heightPx * AiDisplaySession.displayHeight).toInt()
                        scope.launch { AiDisplaySession.tap(targetX, targetY) }
                    }
                },
        ) {
            // 画面与图标叠放并交叉淡入淡出，避免收起瞬间内容整块跳变。
            if (collapseProgress < 0.995f) {
                val bitmap = frame
                if (preview != null) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - collapseProgress }) {
                        preview()
                    }
                } else if (bitmap != null) {
                    // 直接按画布尺寸计算目标矩形绘制：不依赖 Image 的测量与缩放路径，
                    // 窗口尺寸连续变化时画面始终铺满且不产生偏移。
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val image = bitmap.asImageBitmap()
                        val scale = maxOf(
                            size.width / image.width,
                            size.height / image.height,
                        )
                        val drawWidth = (image.width * scale).toInt()
                        val drawHeight = (image.height * scale).toInt()
                        drawImage(
                            image = image,
                            dstOffset = IntOffset(
                                x = ((size.width - drawWidth) / 2f).toInt(),
                                y = ((size.height - drawHeight) / 2f).toInt(),
                            ),
                            dstSize = IntSize(drawWidth, drawHeight),
                            alpha = 1f - collapseProgress,
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AppText(
                            text = stringResource(R.string.ai_pip_window_waiting),
                            level = AppTextLevel.CAPTION,
                            color = AppColors.onSurfaceVariantSummary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            // 小窗炫光画在卡片内侧、贴着画面边缘，与全屏模式一样把内容框在光晕里。
            // 只在任务运行中或刚结束有通知时展示，空闲时不打扰画面。
            if (preview == null && collapseProgress < 0.01f) {
                AiEdgeGlow(
                    state = glowState,
                    cornerRadius = cornerRadius,
                    layerScale = 0.45f,
                )
            }
            // 点击与滑动落点直接画在小窗画面之上，与全屏模式保持一致的手感。
            if (preview == null && collapseProgress < 0.01f) {
                AiActionTrail(
                    transform = { point ->
                        Offset(
                            x = point.x * coverScale + coverOffsetX,
                            y = point.y * coverScale + coverOffsetY,
                        )
                    },
                )
            }
            if (collapseProgress > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = collapseProgress
                            scaleX = 0.55f + 0.45f * collapseProgress
                            scaleY = 0.55f + 0.45f * collapseProgress
                            // 逐帧混合：离屏层里材质滤镜没有底色会发黑。
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        },
                ) {
                    AppIcon(packageName = targetPackage)
                }
            }
        }

        if (!isMin && !collapsed) {
            // 顶部胶囊：收起时只显示一个把手图标，点击后变大成一排操作按钮。
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    // 整圆由运行时尺寸决定半径，平滑圆角仅作用于圆角矩形，保留圆弧。
                    .clip(RoundedCornerShape(percent = 50))
                    .background(overlayColor)
                    .animateContentSize(),
                contentAlignment = Alignment.Center,
            ) {
                // 拖动层铺满胶囊且位于内容之下：只处理拖动，点按继续交给窗口服务的点击回调。
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .then(handle),
                )
                if (barExpanded) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        PanelIconButton(
                            painter = painterResource(AiPipRes.drawable.ic_tabler_window_minimize),
                            contentDescription = stringResource(R.string.ai_pip_dock),
                        ) {
                            collapsed = true
                            collapseBar()
                        }
                        PanelIconButton(
                            painter = painterResource(AiPipRes.drawable.ic_tabler_arrows_diagonal_minimize),
                            contentDescription = stringResource(R.string.ai_pip_suspend),
                        ) {
                            animateTo(AiPipSizeStore.MIN_SCALE, false)
                            collapseBar()
                        }
                        PanelIconButton(
                            painter = painterResource(AiPipRes.drawable.ic_tabler_refresh),
                            contentDescription = stringResource(R.string.ai_pip_reset_size),
                        ) {
                            animateTo(defaultScale, true)
                            collapseBar()
                        }
                        PanelIconButton(
                            painter = painterResource(CoreRes.drawable.ic_tabler_x),
                            contentDescription = stringResource(R.string.ai_pip_close),
                            onClick = onClose,
                        )
                    }
                } else {
                    CommonIcon(
                        painter = painterResource(AiPipRes.drawable.ic_tabler_dots),
                        contentDescription = stringResource(R.string.ai_pip_more),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        size = SizeIconCompact,
                        tint = AppColors.onSurfaceVariantSummary,
                    )
                }
            }
        }
        }

        // 手柄放在卡片外层，不被卡片圆角裁剪，可覆盖卡片外侧的弧线与透明边距。
        if (!isMin && !collapsed) {
            listOf(
                Triple(Alignment.TopStart, -1f, -1f),
                Triple(Alignment.TopEnd, 1f, -1f),
                Triple(Alignment.BottomStart, -1f, 1f),
                Triple(Alignment.BottomEnd, 1f, 1f),
            ).forEach { (alignment, signX, signY) ->
                // 缩小后的预览顶部手柄与操作栏重叠，展开时优先响应操作栏。
                if (preview != null && barExpanded && signY < 0) return@forEach
                ResizeHandle(
                    modifier = Modifier.align(alignment),
                    signX = signX,
                    signY = signY,
                    onStart = { resizing = true },
                    onDrag = resizeBy,
                    onEnd = {
                        resizing = false
                        persistScale()
                    },
                )
            }
        }
    }
}
