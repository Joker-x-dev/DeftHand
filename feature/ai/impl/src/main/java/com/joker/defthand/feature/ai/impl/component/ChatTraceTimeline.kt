package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.isInDarkTheme

/** 时间线图标列宽：18dp。 */
internal val TraceGutterWidth = 18.dp

/** 图标列与正文的间距：8dp。 */
internal val TraceGutterGap = 8.dp

/** 汇总头图标尺寸：与底部消息操作行同档（SizeIconAction，18dp）。 */
internal val TraceHeaderIconSize: Dp = SizeIconAction

/** 图标尺寸台阶：时间线节点比汇总头小一档。 */
private val TraceIconStep = 2.dp

/** 时间线节点图标尺寸：汇总头尺寸减去一个台阶（16dp）。 */
internal val TraceNodeIconSize: Dp = TraceHeaderIconSize - TraceIconStep

/** 进行中节点光晕直径：节点图标加一个台阶（18dp），比图标大一号。 */
internal val TraceNodeGlowSize: Dp = TraceNodeIconSize + TraceIconStep

/** 行最小高度：30dp。 */
private val WorkRowMinHeight = 30.dp

/** 竖线宽度：1dp。 */
private val WorkLineWidth = 1.dp

/** 光环节点与竖线的间隙：2.5dp。 */
private val WorkLineGapGlow = 2.5.dp

/** 完成节点与竖线的间隙：3.5dp。 */
private val WorkLineGapDone = 3.5.dp

/** 正文相对内容区左边缘的缩进：图标列宽 + 列间距，与标题起点同基准。 */
internal val TraceContentIndent: Dp = TraceGutterWidth + TraceGutterGap

/** 时间线节点的三种状态。 */
internal enum class TraceNodeState {

    /** 进行中：18dp 浅色圆形光晕 + 脉冲 + 主色图标。 */
    RUNNING,

    /** 已完成：13.5dp 图标，onSurface α0.45。 */
    DONE,

    /** 失败：13.5dp 图标，错误色。 */
    FAILED,
}

/** 节点配色角色。 */
internal enum class TraceNodeTone {

    /** 主色。 */
    PRIMARY,

    /** 次要墨色。 */
    MUTED,

    /** 错误色。 */
    ERROR,
}

/** 行内文本配色角色。 */
internal enum class TraceTextTone {

    /** 正常墨色。 */
    NORMAL,

    /** 错误色。 */
    ERROR,
}

/**
 * 节点几何。
 *
 * @param size 节点直径
 * @param lineGap 节点与竖线的间隙
 * @author Joker.X
 */
internal data class TraceNodeMetrics(
    val size: Dp,
    val lineGap: Dp,
)

/**
 * 节点上下线段开关。
 *
 * @param hasTop 是否绘制节点上方线段
 * @param hasBottom 是否绘制节点下方线段
 * @author Joker.X
 */
internal data class TraceLineFlags(
    val hasTop: Boolean,
    val hasBottom: Boolean,
)

/**
 * 判定节点状态。
 *
 * @param running 是否进行中
 * @param failed 是否失败
 * @return 节点状态
 * @author Joker.X
 */
internal fun traceNodeState(running: Boolean, failed: Boolean): TraceNodeState = when {
    failed -> TraceNodeState.FAILED
    running -> TraceNodeState.RUNNING
    else -> TraceNodeState.DONE
}

/**
 * 读取节点几何：进行中为光晕尺寸，完成与失败为图标尺寸。
 *
 * @param state 节点状态
 * @return 节点几何
 * @author Joker.X
 */
internal fun traceNodeMetrics(state: TraceNodeState): TraceNodeMetrics = when (state) {
    TraceNodeState.RUNNING -> TraceNodeMetrics(size = TraceNodeGlowSize, lineGap = WorkLineGapGlow)
    TraceNodeState.DONE,
    TraceNodeState.FAILED,
    -> TraceNodeMetrics(size = TraceNodeIconSize, lineGap = WorkLineGapDone)
}

/**
 * 读取节点配色角色。
 *
 * @param state 节点状态
 * @return 配色角色
 * @author Joker.X
 */
internal fun traceNodeTone(state: TraceNodeState): TraceNodeTone = when (state) {
    TraceNodeState.RUNNING -> TraceNodeTone.PRIMARY
    TraceNodeState.DONE -> TraceNodeTone.MUTED
    TraceNodeState.FAILED -> TraceNodeTone.ERROR
}

/**
 * 读取行内文本配色：失败行的标题与副标题统一使用错误色。
 *
 * @param state 节点状态
 * @return 文本配色角色
 * @author Joker.X
 */
internal fun traceTextTone(state: TraceNodeState): TraceTextTone =
    if (state == TraceNodeState.FAILED) TraceTextTone.ERROR else TraceTextTone.NORMAL

/**
 * 计算节点上下线段：最后一个节点下方不再延伸。
 *
 * @param index 当前节点序号，从 0 开始
 * @param count 节点总数
 * @return 线段开关
 * @author Joker.X
 */
internal fun traceLineFlags(index: Int, count: Int): TraceLineFlags = TraceLineFlags(
    hasTop = true,
    hasBottom = index < count - 1,
)

/**
 * 时间线的一行：左侧竖线承载节点，右侧是标题与可选详情。
 *
 * 竖线绘制在整行背景上，节点压在线上；最后一个节点不再向下延伸。
 *
 * @param index 行序号，从 0 开始
 * @param count 行总数
 * @param state 节点状态
 * @param iconRes 节点图标
 * @param title 标题内容，固定在 30dp 行高中垂直居中
 * @param details 标题下方的详情内容，缩进与标题起点对齐
 * @author Joker.X
 */
@Composable
internal fun TraceTimelineRow(
    index: Int,
    count: Int,
    state: TraceNodeState,
    iconRes: Int,
    title: @Composable () -> Unit,
    details: (@Composable () -> Unit)? = null,
) {
    val flags = traceLineFlags(index = index, count = count)
    val metrics = traceNodeMetrics(state)
    val lineColor = timelineLineColor()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val centerX = TraceGutterWidth.toPx() / 2f
                val centerY = WorkRowMinHeight.toPx() / 2f
                val radius = metrics.size.toPx() / 2f
                val gap = metrics.lineGap.toPx()
                val stroke = WorkLineWidth.toPx()
                if (flags.hasTop) {
                    val end = (centerY - radius - gap).coerceAtLeast(0f)
                    drawLine(lineColor, Offset(centerX, 0f), Offset(centerX, end), stroke)
                }
                if (flags.hasBottom) {
                    val start = (centerY + radius + gap).coerceAtMost(size.height)
                    drawLine(lineColor, Offset(centerX, start), Offset(centerX, size.height), stroke)
                }
            },
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(TraceGutterWidth)
                    .height(WorkRowMinHeight),
                contentAlignment = Alignment.Center,
            ) {
                TraceNode(state = state, iconRes = iconRes)
            }
            Spacer(modifier = Modifier.width(TraceGutterGap))
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier.heightIn(min = WorkRowMinHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    title()
                }
                details?.invoke()
            }
        }
    }
}

/**
 * 时间线节点。
 *
 * 进行中显示带脉冲的浅色圆形底与主色图标；完成与失败只画图标，失败使用错误色。
 *
 * @param state 节点状态
 * @param iconRes 节点图标
 * @author Joker.X
 */
@Composable
private fun TraceNode(state: TraceNodeState, iconRes: Int) {
    when (traceNodeTone(state)) {
        TraceNodeTone.PRIMARY -> {
            val transition = rememberInfiniteTransition(label = "trace_node_pulse")
            val glow by transition.animateFloat(
                initialValue = 0.10f,
                targetValue = 0.24f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 900),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "trace_node_glow",
            )
            Box(
                modifier = Modifier
                    .size(TraceNodeGlowSize)
                    .clip(ShapeCircle)
                    .background(AppColors.primary.copy(alpha = glow)),
                contentAlignment = Alignment.Center,
            ) {
                CommonIcon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    size = TraceNodeIconSize,
                    tint = AppColors.primary,
                )
            }
        }

        TraceNodeTone.MUTED,
        TraceNodeTone.ERROR,
        -> CommonIcon(
            painter = painterResource(iconRes),
            contentDescription = null,
            size = TraceNodeIconSize,
            tint = nodeTint(tone = traceNodeTone(state)),
        )
    }
}

/**
 * 节点图标颜色。
 *
 * @param tone 配色角色
 * @return 颜色
 * @author Joker.X
 */
@Composable
private fun nodeTint(tone: TraceNodeTone): Color = when (tone) {
    TraceNodeTone.PRIMARY -> AppColors.primary
    TraceNodeTone.MUTED -> AppColors.onSurface.copy(alpha = 0.45f)
    TraceNodeTone.ERROR -> AppColors.error
}

/**
 * 竖线颜色：浅色 onSurface α0.085，深色 α0.12。
 *
 * @return 线色
 * @author Joker.X
 */
@Composable
internal fun timelineLineColor(): Color {
    val alpha = if (isInDarkTheme()) 0.12f else 0.085f
    return AppColors.onSurface.copy(alpha = alpha)
}