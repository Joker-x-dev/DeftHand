package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconBadge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 压缩标记胶囊形状：两端全圆角。
 *
 * 整圆由运行时尺寸决定半径，平滑圆角仅作用于圆角矩形，保留圆弧。
 */
private val MarkerShape: Shape = RoundedCornerShape(percent = 50)

/** 进行中图标的呼吸动画周期（毫秒）。 */
private const val PULSE_MILLIS = 900

/** 呼吸动画的最低透明度。 */
private const val PULSE_MIN_ALPHA = 0.35f

/**
 * 对话时间线里的上下文压缩标记。
 *
 * 压缩不是一轮对话结果，而是上下文维护事件：用居中胶囊与助手正文区分，进行中让图标呼吸，
 * 结束后保留结果文案。样式对齐 Eta 的 ContextCompactionMarker。
 *
 * @param running 是否正在压缩
 * @param text 结束后的结果文案；进行中为空，使用内置进行中文案
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun AiCompactionMarker(
    running: Boolean,
    text: String?,
    modifier: Modifier = Modifier,
) {
    val label = if (running) {
        stringResource(AiRes.string.ai_context_compaction_started)
    } else {
        text.orEmpty()
    }
    if (label.isBlank()) return
    // 进行中图标呼吸：没有骨架或进度条，靠透明度脉冲表达仍在推进。
    val transition = rememberInfiniteTransition(label = "compaction_pulse")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = PULSE_MIN_ALPHA,
        animationSpec = infiniteRepeatable(
            animation = tween(PULSE_MILLIS, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "compaction_pulse_alpha",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(MarkerShape)
                .background(AppColors.surface)
                .border(0.5.dp, AppColors.outline.copy(alpha = 0.5f), MarkerShape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        ) {
            CommonIcon(
                painter = painterResource(AiRes.drawable.ic_tabler_arrows_minimize),
                contentDescription = null,
                size = SizeIconBadge,
                tint = if (running) AppColors.primary else AppColors.onSurfaceVariantSummary,
                modifier = if (running) Modifier.alpha(pulse) else Modifier,
            )
            AppText(
                text = label,
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 上下文压缩提示浅色/深色预览。
 *
 * 同时展示压缩完成与压缩进行中两种状态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiCompactionMarkerPreview() {
    AppTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(vertical = SpaceVerticalSmall),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
        ) {
            AiCompactionMarker(running = false, text = PreviewCompactionDoneText)
            AiCompactionMarker(running = true, text = null)
        }
    }
}

/** 压缩完成提示文案。 */
private const val PreviewCompactionDoneText = "上下文已压缩，保留最近 8 轮对话"
