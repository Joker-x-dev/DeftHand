package com.joker.defthand.core.service.window.feedback

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.service.window.WindowPalette
import io.github.suqi8.coui.kmp.basic.Text
import kotlin.math.sin

/** 出场缓动：先快后慢，用于扩散与光晕外扩。 */
private val EaseOutCubic = Easing { t -> 1f - (1f - t) * (1f - t) * (1f - t) }

/** 出场回弹缓动：越过终点再回落，用于中心点弹入。 */
private val EaseOutBack = Easing { t ->
    val c1 = 1.70158f
    val c3 = c1 + 1f
    1f + c3 * (t - 1f) * (t - 1f) * (t - 1f) + c1 * (t - 1f) * (t - 1f)
}

/** 退场缓动：先慢后快，用于收尾淡出。 */
private val EaseInCubic = Easing { t -> t * t * t }

/**
 * 操作反馈绘制帧。
 *
 * 只负责把一次操作按 [progress] 画出来，不持有任何动画与载体：
 * 悬浮窗浮层与无障碍覆盖层都直接复用本组件，逐点独立成窗的浮层传入窗口内坐标即可。
 *
 * @param mark 操作反馈；坐标须为绘制层局部坐标
 * @param palette 配色
 * @param progress 播放进度，0 为动作开始、1 为动画结束
 * @param modifier 尺寸约束
 * @author Joker.X
 */
@Composable
fun ActionFeedbackFrame(
    mark: ActionFeedbackMark,
    palette: ActionFeedbackPalette,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val glowRadiusPx = with(density) { ActionFeedbackMetrics.GLOW_RADIUS_DP.dp.toPx() }
    val labelRadiusPx = with(density) { LABEL_RADIUS_DP.dp.toPx() }
    val total = ActionFeedbackMetrics.totalMillis(mark.effectiveKind).toFloat()
    val elapsed = progress.coerceIn(0f, 1f) * total
    val head = mark.points.first()

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (mark.effectiveKind) {
                ActionFeedbackKind.CLICK ->
                    drawSingleClick(head, palette, elapsed, glowRadiusPx)
                ActionFeedbackKind.BURST ->
                    repeat(ActionFeedbackMetrics.BURST_COUNT) { index ->
                        drawSingleClick(
                            center = head,
                            palette = palette,
                            t = elapsed - index * ActionFeedbackMetrics.BURST_STEP_MS,
                            glowRadiusPx = glowRadiusPx,
                        )
                    }
                ActionFeedbackKind.LONG_PRESS ->
                    drawLongPress(head, palette, elapsed, glowRadiusPx)
                ActionFeedbackKind.SWIPE ->
                    drawSwipe(mark, palette, elapsed, glowRadiusPx)
                ActionFeedbackKind.INPUT ->
                    drawInput(head, palette, elapsed, glowRadiusPx)
            }
        }
        // 编号徽标：仅录制传入 label，规则与 AI 不显示步数
        val label = mark.label
        if (label != null) {
            val alpha = labelAlpha(mark, elapsed)
            if (alpha > 0f) {
                val x = head.x + glowRadiusPx * 0.62f
                val y = head.y - glowRadiusPx * 0.62f - labelRadiusPx * 2f
                Box(
                    modifier = Modifier
                        .offset { IntOffset((x - labelRadiusPx).toInt(), y.toInt()) }
                        .size(LABEL_RADIUS_DP.dp * 2f)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .alpha(alpha),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = palette.onAccent,
                        fontSize = LABEL_FONT_SP.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 操作反馈标记（自带入场与淡出动画）。
 *
 * 动画结束后回调 [onFinished]，由调用方移除标记；调用方无需自行安排生命周期，
 * 因此各模式只需把标记交给本组件即可获得一致的节奏。
 *
 * @param mark 操作反馈；坐标为屏幕坐标
 * @param palette 配色
 * @param origin 绘制层窗口在屏幕上的原点，用于把屏幕坐标换算为层内坐标
 * @param onFinished 动画播放完成回调
 * @param modifier 尺寸约束
 * @author Joker.X
 */
@Composable
fun ActionFeedbackMarkView(
    mark: ActionFeedbackMark,
    palette: ActionFeedbackPalette,
    origin: Offset = Offset.Zero,
    onFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val progress = remember(mark) { Animatable(0f) }
    LaunchedEffect(mark) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = ActionFeedbackMetrics.totalMillis(mark.effectiveKind).toInt(),
                easing = LinearEasing,
            ),
        )
        onFinished()
    }
    // 原点在布局后才测量完成，逐帧换算即可：动画由 mark 的标识驱动，不会因原点变化重播。
    ActionFeedbackFrame(
        mark = if (origin == Offset.Zero) mark else mark.translated(-origin),
        palette = palette,
        progress = progress.value,
        modifier = modifier,
    )
}

/**
 * 把全部绘制点平移指定偏移。
 *
 * @param delta 平移量
 * @return 平移后的操作反馈
 * @author Joker.X
 */
private fun ActionFeedbackMark.translated(delta: Offset): ActionFeedbackMark =
    copy(points = points.map { it + delta })

/** 编号徽标的直径。 */
private const val LABEL_RADIUS_DP = 9f

/** 编号徽标文字字号。 */
private const val LABEL_FONT_SP = 10f

/**
 * 编号徽标的透明度：与点击类标记的淡出节奏同步。
 *
 * @param mark 操作反馈
 * @param elapsed 已播放时长（毫秒）
 * @return 透明度
 * @author Joker.X
 */
private fun labelAlpha(mark: ActionFeedbackMark, elapsed: Float): Float {
    val holdUntil = ActionFeedbackMetrics.totalMillis(mark.effectiveKind) - ActionFeedbackMetrics.FADE_MS
    if (elapsed <= holdUntil) return 1f
    return (1f - (elapsed - holdUntil) / ActionFeedbackMetrics.FADE_MS).coerceIn(0f, 1f)
}

/**
 * 绘制一次点击反馈。
 *
 * 组合四层：能量光晕、双层错峰扩散环、停驻细环与呼吸中心点；
 * 光晕与扩散环用渐变衰减代替模糊，适配 minSdk 26。
 *
 * @param center 落点
 * @param palette 配色
 * @param t 相对本次点击起点的时间，负数表示尚未开始
 * @param glowRadiusPx 光晕基准半径（像素）
 * @author Joker.X
 */
private fun DrawScope.drawSingleClick(
    center: Offset,
    palette: ActionFeedbackPalette,
    t: Float,
    glowRadiusPx: Float,
) {
    val total = (
        ActionFeedbackMetrics.APPEAR_MS +
            ActionFeedbackMetrics.LINGER_MS +
            ActionFeedbackMetrics.FADE_MS
        ).toFloat()
    if (t < 0f || t > total) return
    val line = 1.8.dp.toPx()

    // 能量光晕：径向渐变 alpha 衰减，无模糊
    val glowProgress = (t / GLOW_DURATION_MS).coerceIn(0f, 1f)
    if (glowProgress < 1f) {
        val eased = EaseOutCubic.transform(glowProgress)
        val radius = glowRadiusPx * (0.60f + 0.95f * eased)
        val alpha = 0.78f * (1f - eased)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.accent.copy(alpha = alpha),
                    palette.accentMid.copy(alpha = alpha * 0.70f),
                    palette.accentAlt.copy(alpha = alpha * 0.36f),
                    palette.accentAlt.copy(alpha = 0f),
                ),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }

    // 双层错峰扩散环
    repeat(RING_COUNT) { index ->
        val ringProgress = ((t - index * RING_STAGGER_MS) / RING_DURATION_MS).coerceIn(0f, 1f)
        if (ringProgress > 0f && ringProgress < 1f) {
            val eased = EaseOutCubic.transform(ringProgress)
            val radius = glowRadiusPx * (0.34f + 1.05f * eased)
            val alpha = 0.85f * (1f - eased)
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = alpha),
                        palette.accentAlt.copy(alpha = alpha),
                    ),
                    start = center - Offset(radius, radius),
                    end = center + Offset(radius, radius),
                ),
                radius = radius,
                center = center,
                style = Stroke(width = line),
            )
        }
    }

    // 停驻细环：光晕散去后仍标明「这里被命中过」
    val ringAlpha = if (t <= LINGER_END_MS) {
        1f
    } else {
        (1f - (t - LINGER_END_MS) / ActionFeedbackMetrics.FADE_MS).coerceIn(0f, 1f)
    }
    if (ringAlpha > 0f) {
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.accent.copy(alpha = 0.55f * ringAlpha),
                    palette.accentAlt.copy(alpha = 0.55f * ringAlpha),
                ),
                start = center - Offset(glowRadiusPx, glowRadiusPx),
                end = center + Offset(glowRadiusPx, glowRadiusPx),
            ),
            radius = glowRadiusPx * 0.44f,
            center = center,
            style = Stroke(width = 1.4.dp.toPx()),
        )
    }

    // 呼吸中心点：先回弹弹入，停留后随停驻细环一同淡出
    val appear = ActionFeedbackMetrics.APPEAR_MS
    val scale: Float
    val alpha: Float
    when {
        t < appear -> {
            scale = 0.55f + 0.57f * EaseOutBack.transform(t / appear)
            alpha = (t / (appear * 0.85f)).coerceAtMost(1f)
        }
        t < LINGER_END_MS -> {
            scale = 1f
            alpha = 1f
        }
        else -> {
            val eased = ((t - LINGER_END_MS) / ActionFeedbackMetrics.FADE_MS).coerceIn(0f, 1f)
            scale = 1f - 0.4f * eased
            alpha = 1f - eased
        }
    }
    if (alpha > 0f) {
        val coreRadius = glowRadiusPx * 0.34f * scale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.onAccent.copy(alpha = alpha * 0.98f),
                    palette.onAccent.copy(alpha = alpha * 0.60f),
                    palette.accent.copy(alpha = 0f),
                ),
                center = center,
                radius = coreRadius * 1.6f,
            ),
            radius = coreRadius * 1.6f,
            center = center,
        )
        drawCircle(
            color = palette.onAccent.copy(alpha = alpha),
            radius = coreRadius * 0.66f,
            center = center,
        )
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.accent.copy(alpha = alpha),
                    palette.accentAlt.copy(alpha = alpha),
                ),
                start = center - Offset(coreRadius, coreRadius),
                end = center + Offset(coreRadius, coreRadius),
            ),
            radius = coreRadius,
            center = center,
            style = Stroke(width = line * 1.5f),
        )
    }
}

/**
 * 绘制长按反馈。
 *
 * 外圈充能弧随按压进度走满一整圈，中心点持续脉冲，走满后向外扩散一次表示「已触发长按」。
 *
 * @param center 落点
 * @param palette 配色
 * @param t 相对动作起点的时间
 * @param glowRadiusPx 光晕基准半径（像素）
 * @author Joker.X
 */
private fun DrawScope.drawLongPress(
    center: Offset,
    palette: ActionFeedbackPalette,
    t: Float,
    glowRadiusPx: Float,
) {
    val chargeMs = ActionFeedbackMetrics.LONG_PRESS_CHARGE_MS.toFloat()
    val total = chargeMs + ActionFeedbackMetrics.LINGER_MS + ActionFeedbackMetrics.FADE_MS
    if (t < 0f || t > total) return
    val line = 1.8.dp.toPx()
    val radius = glowRadiusPx * 0.82f
    val charge = (t / chargeMs).coerceIn(0f, 1f)

    // 充能底环
    drawCircle(
        color = palette.accent.copy(alpha = 0.16f),
        radius = radius,
        center = center,
        style = Stroke(width = line * 1.6f),
    )
    // 充能弧：从正上方开始顺时针走满
    if (charge > 0f) {
        drawArc(
            brush = Brush.sweepGradient(listOf(palette.accent, palette.accentMid, palette.accentAlt, palette.accent)),
            startAngle = -90f,
            sweepAngle = 360f * charge,
            useCenter = false,
            topLeft = center - Offset(radius, radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = line * 1.6f, cap = StrokeCap.Round),
        )
    }
    // 中心点：按压期间持续脉冲
    val pulse = 1f + 0.10f * sin(t / 90f)
    val holdUntil = chargeMs + ActionFeedbackMetrics.LINGER_MS
    val alpha = if (t <= holdUntil) {
        1f
    } else {
        (1f - (t - holdUntil) / ActionFeedbackMetrics.FADE_MS).coerceIn(0f, 1f)
    }
    if (alpha > 0f) {
        val coreRadius = glowRadiusPx * 0.34f * pulse
        drawCircle(
            color = palette.onAccent.copy(alpha = alpha),
            radius = coreRadius * 0.66f,
            center = center,
        )
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.accent.copy(alpha = alpha),
                    palette.accentAlt.copy(alpha = alpha),
                ),
                start = center - Offset(coreRadius, coreRadius),
                end = center + Offset(coreRadius, coreRadius),
            ),
            radius = coreRadius,
            center = center,
            style = Stroke(width = line * 1.5f),
        )
    }
    // 走满后向外扩散一次
    val after = t - chargeMs
    if (after in 0f..RELEASE_RING_MS) {
        val eased = EaseOutCubic.transform(after / RELEASE_RING_MS)
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.accent.copy(alpha = 0.85f * (1f - eased)),
                    palette.accentAlt.copy(alpha = 0.85f * (1f - eased)),
                ),
                start = center - Offset(radius, radius),
                end = center + Offset(radius, radius),
            ),
            radius = glowRadiusPx * (0.5f + 1.1f * eased),
            center = center,
            style = Stroke(width = line),
        )
    }
}

/**
 * 绘制滑动反馈。
 *
 * 按 [PathMeasure] 截取已推进的路径段绘制渐变拖尾，起点与终点各画一个标记点；
 * 已推进部分以外的路径不绘制。
 *
 * @param mark 操作反馈
 * @param palette 配色
 * @param t 相对动作起点的时间
 * @param glowRadiusPx 光晕基准半径（像素）
 * @author Joker.X
 */
private fun DrawScope.drawSwipe(
    mark: ActionFeedbackMark,
    palette: ActionFeedbackPalette,
    t: Float,
    glowRadiusPx: Float,
) {
    val points = mark.points
    if (points.size < 2) return
    val headMs = if (mark.durationMillis > 0L) {
        mark.durationMillis.toFloat()
    } else {
        ActionFeedbackMetrics.SWIPE_HEAD_MS.toFloat()
    }
    val total = headMs + ActionFeedbackMetrics.SWIPE_LINGER_MS + ActionFeedbackMetrics.SWIPE_FADE_MS
    if (t < 0f || t > total) return
    val line = 5.dp.toPx()
    // 录制侧路径已完整呈现过，直接按终点状态绘制，避免重复播放
    val advance = if (mark.animatePathReveal) (t / headMs).coerceIn(0f, 1f) else 1f
    val overallAlpha = if (t <= headMs + ActionFeedbackMetrics.SWIPE_LINGER_MS) {
        1f
    } else {
        (1f - (t - headMs - ActionFeedbackMetrics.SWIPE_LINGER_MS) / ActionFeedbackMetrics.SWIPE_FADE_MS)
            .coerceIn(0f, 1f)
    }
    if (overallAlpha <= 0f) return

    val fullPath = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    val measure = PathMeasure().apply { setPath(fullPath, false) }
    val length = measure.length
    if (length <= 0f) return
    val revealedEnd = length * advance
    val tailStart = (revealedEnd - length * SWIPE_TAIL_RATIO).coerceAtLeast(0f)

    // 已推进的整段路径：从主色渐变到次色
    val revealed = Path()
    measure.getSegment(0f, revealedEnd, revealed, true)
    drawPath(
        path = revealed,
        brush = Brush.linearGradient(
            colors = listOf(
                palette.accent.copy(alpha = overallAlpha * 0.55f),
                palette.accentAlt.copy(alpha = overallAlpha * 0.55f),
            ),
            start = points.first(),
            end = points.last(),
        ),
        style = Stroke(width = line, cap = StrokeCap.Round),
    )
    // 头部一小段更亮，形成拖尾的方向感
    if (revealedEnd > tailStart) {
        val tail = Path()
        measure.getSegment(tailStart, revealedEnd, tail, true)
        drawPath(
            path = tail,
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.accent.copy(alpha = overallAlpha),
                    palette.accentAlt.copy(alpha = overallAlpha),
                ),
                start = points.first(),
                end = points.last(),
            ),
            style = Stroke(width = line, cap = StrokeCap.Round),
        )
    }
    // 起点：随推进逐渐减弱；一次性呈现时保持完整
    val startAlpha = if (mark.animatePathReveal) {
        overallAlpha * (1f - (advance * 0.6f))
    } else {
        overallAlpha
    }
    if (startAlpha > 0f) {
        drawCircle(
            color = palette.onAccent.copy(alpha = startAlpha),
            radius = glowRadiusPx * 0.26f,
            center = points.first(),
        )
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.accent.copy(alpha = startAlpha),
                    palette.accentAlt.copy(alpha = startAlpha),
                ),
                start = points.first() - Offset(glowRadiusPx, glowRadiusPx),
                end = points.first() + Offset(glowRadiusPx, glowRadiusPx),
            ),
            radius = glowRadiusPx * 0.26f,
            center = points.first(),
            style = Stroke(width = 1.8.dp.toPx()),
        )
    }
    // 终点：抵达后放大并带光晕
    if (advance >= 1f) {
        val eased = EaseOutCubic.transform(
            ((t - headMs) / END_GROW_MS).coerceIn(0f, 1f),
        )
        val endCenter = points.last()
        val endRadius = glowRadiusPx * (0.55f + 0.45f * eased)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.accent.copy(alpha = overallAlpha * 0.70f),
                    palette.accentMid.copy(alpha = overallAlpha * 0.40f),
                    palette.accentAlt.copy(alpha = 0f),
                ),
                center = endCenter,
                radius = endRadius,
            ),
            radius = endRadius,
            center = endCenter,
        )
        drawCircle(
            color = palette.onAccent.copy(alpha = overallAlpha),
            radius = glowRadiusPx * 0.26f * (1f + 0.4f * eased),
            center = endCenter,
        )
    }
}

/**
 * 绘制文字输入反馈。
 *
 * 入场时先在落点扩散一次表示「点中了输入框」，随后展开一个打字胶囊，
 * 胶囊内三点依次亮起模拟输入节奏，输入结束后整体淡出。
 *
 * @param center 落点
 * @param palette 配色
 * @param t 相对动作起点的时间
 * @param glowRadiusPx 光晕基准半径（像素）
 * @author Joker.X
 */
private fun DrawScope.drawInput(
    center: Offset,
    palette: ActionFeedbackPalette,
    t: Float,
    glowRadiusPx: Float,
) {
    val inputMs = ActionFeedbackMetrics.INPUT_MS.toFloat()
    val total = inputMs + ActionFeedbackMetrics.INPUT_LINGER_MS + ActionFeedbackMetrics.INPUT_FADE_MS
    if (t < 0f || t > total) return
    val line = 1.8.dp.toPx()

    // 入场命中环
    val hit = (t / HIT_RING_MS).coerceIn(0f, 1f)
    if (hit < 1f) {
        val eased = EaseOutCubic.transform(hit)
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.accent.copy(alpha = 0.80f * (1f - eased)),
                    palette.accentAlt.copy(alpha = 0.80f * (1f - eased)),
                ),
                start = center - Offset(glowRadiusPx, glowRadiusPx),
                end = center + Offset(glowRadiusPx, glowRadiusPx),
            ),
            radius = glowRadiusPx * (0.35f + 0.85f * eased),
            center = center,
            style = Stroke(width = line),
        )
    }

    // 输入阶段：打字胶囊；输入结束后：落点实心点
    if (t <= inputMs) {
        val grow = EaseOutBack.transform((t / CAPSULE_GROW_MS).coerceIn(0f, 1f))
        val width = CAPSULE_WIDTH_DP.dp.toPx() * grow
        val height = CAPSULE_HEIGHT_DP.dp.toPx() * grow
        val alpha = (t / CAPSULE_GROW_MS).coerceAtMost(1f)
        if (width > 0.5f && height > 0.5f) {
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = alpha),
                        palette.accentAlt.copy(alpha = alpha),
                    ),
                    start = center - Offset(width / 2f, height / 2f),
                    end = center + Offset(width / 2f, height / 2f),
                ),
                topLeft = center - Offset(width / 2f, height / 2f),
                size = Size(width, height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(CAPSULE_CORNER_DP.dp.toPx()),
                style = Stroke(width = line),
            )
            // 胶囊内三点依次亮起
            val phase = (t % TYPING_PERIOD_MS) / TYPING_PERIOD_MS
            val gap = width * 0.21f
            val dotRadius = 2.0.dp.toPx()
            repeat(TYPING_DOT_COUNT) { index ->
                val dotPhase = (phase + (TYPING_DOT_COUNT - 1 - index) / TYPING_DOT_COUNT.toFloat()) % 1f
                val lit = 0.22f + 0.78f * maxOf(0f, sin(dotPhase * Math.PI.toFloat()))
                // 胶囊内部是透明的，三点实际压在下方应用的背景上，必须用强调色而非 onAccent：
                // onAccent 自身是白色，画在白色应用界面上会完全看不见。
                drawCircle(
                    color = palette.accent.copy(alpha = alpha * lit),
                    radius = dotRadius,
                    center = Offset(center.x - gap + index * gap, center.y),
                )
            }
        }
    } else {
        val holdUntil = inputMs + ActionFeedbackMetrics.INPUT_LINGER_MS
        val alpha = if (t <= holdUntil) {
            1f
        } else {
            (1f - (t - holdUntil) / ActionFeedbackMetrics.INPUT_FADE_MS).coerceIn(0f, 1f)
        }
        if (alpha > 0f) {
            drawCircle(
                color = palette.onAccent.copy(alpha = alpha),
                radius = glowRadiusPx * 0.30f,
                center = center,
            )
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = alpha),
                        palette.accentAlt.copy(alpha = alpha),
                    ),
                    start = center - Offset(glowRadiusPx, glowRadiusPx),
                    end = center + Offset(glowRadiusPx, glowRadiusPx),
                ),
                radius = glowRadiusPx * 0.30f,
                center = center,
                style = Stroke(width = line * 1.5f),
            )
        }
    }
}

/** 光晕外扩时长。 */
private const val GLOW_DURATION_MS = 760f

/** 扩散环层数。 */
private const val RING_COUNT = 2

/** 扩散环错峰间隔。 */
private const val RING_STAGGER_MS = 110f

/** 单层扩散环时长。 */
private const val RING_DURATION_MS = 760f

/** 点击类标记中心点的停留结束时刻。 */
private const val LINGER_END_MS = 1000f

/** 长按走满后释放环的时长。 */
private const val RELEASE_RING_MS = 420f

/** 滑动拖尾占整条路径的比例。 */
private const val SWIPE_TAIL_RATIO = 0.42f

/** 滑动终点放大时长。 */
private const val END_GROW_MS = 260f

/** 输入反馈入场命中环时长。 */
private const val HIT_RING_MS = 420f

/** 输入胶囊展开时长。 */
private const val CAPSULE_GROW_MS = 220f

/** 输入胶囊宽度（dp）。 */
private const val CAPSULE_WIDTH_DP = 42f

/** 输入胶囊高度（dp）。 */
private const val CAPSULE_HEIGHT_DP = 16f

/** 输入胶囊圆角（dp），对应 ShapeXSmall 的 4dp。 */
private const val CAPSULE_CORNER_DP = 4f

/** 输入胶囊内三点依次亮起的周期。 */
private const val TYPING_PERIOD_MS = 520f

/** 输入胶囊内亮点数量。 */
private const val TYPING_DOT_COUNT = 3

/* ============================================================
   预览
   ============================================================ */
/** 预览取样进度：覆盖入场、推进、停留与淡出四个阶段。 */
private val PREVIEW_PROGRESS = listOf(0.08f, 0.26f, 0.50f, 0.82f)

/** 预览单元边长（dp）。 */
private const val PREVIEW_BOX_DP = 68

/**
 * 预览中的动作类型、编号徽标与是否绘制为滑动路径。
 *
 * 滑动必须给出两个以上端点，否则绘制层会判定为无效路径而整条不绘制。
 */
private val PREVIEW_CASES = listOf(
    Triple(ActionFeedbackKind.CLICK, null, false),
    Triple(ActionFeedbackKind.LONG_PRESS, null, false),
    Triple(ActionFeedbackKind.SWIPE, null, true),
    Triple(ActionFeedbackKind.INPUT, null, false),
    Triple(ActionFeedbackKind.CLICK, "3", false),
    Triple(ActionFeedbackKind.BURST, null, false),
)

/**
 * 按预览单元尺寸生成绘制点。
 *
 * @param swipe 是否生成滑动路径
 * @return 绘制点列表
 * @author Joker.X
 */
private fun previewPoints(swipe: Boolean): List<Offset> {
    val edge = PREVIEW_BOX_DP.toFloat()
    return if (swipe) {
        // 斜向路径，便于观察拖尾推进与终点放大
        listOf(Offset(edge * 0.16f, edge * 0.78f), Offset(edge * 0.84f, edge * 0.24f))
    } else {
        listOf(Offset(edge / 2f, edge / 2f))
    }
}

/**
 * 操作反馈样式总览。
 *
 * 每种动作一组：名称置于上方、进度帧横向铺开，因此整体宽度只由进度帧决定，
 * 不会因名称长短被挤出预览范围；设计期即可看出完整动画时间线。
 * 末尾两组分别是带编号徽标的录制样式与连点样式。
 *
 * @param palette 配色
 * @param background 预览底色，用于同时核对浅色与深色场景
 * @param labelColor 名称文字颜色
 * @author Joker.X
 */
@Composable
private fun ActionFeedbackGallery(
    palette: ActionFeedbackPalette,
    background: Color,
    labelColor: Color,
) {
    Column(
        modifier = Modifier
            .background(background)
            .padding(SpacePaddingLarge, SpacePaddingLarge),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalLarge),
    ) {
        PREVIEW_CASES.forEach { (kind, label, swipe) ->
            Column(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                Text(
                    text = kind.name + if (label != null) " + 编号" else "",
                    color = labelColor,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium)) {
                    PREVIEW_PROGRESS.forEach { progress ->
                        val mark = remember(kind, label, swipe) {
                            ActionFeedbackMark(
                                kind = kind,
                                points = previewPoints(swipe),
                                label = label,
                                durationMillis = 0L,
                            )
                        }
                        ActionFeedbackFrame(
                            mark = mark,
                            palette = palette,
                            progress = progress,
                            modifier = Modifier.size(PREVIEW_BOX_DP.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 规则、录制与连点器共用的单色操作反馈预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ActionFeedbackRulePreview() {
    AppTheme {
        ActionFeedbackGallery(
            palette = ruleFeedbackPalette(),
            background = AppColors.surface,
            labelColor = AppColors.onSurface,
        )
    }
}

/**
 * AI 专用能量配色操作反馈预览。
 *
 * 底色与文字色取悬浮窗深色令牌，贴近该反馈在真实悬浮层上的观感。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ActionFeedbackAiPreview() {
    AppTheme {
        ActionFeedbackGallery(
            palette = aiFeedbackPalette(),
            background = WindowPalette.surfaceDeep,
            labelColor = WindowPalette.onSurface,
        )
    }
}
