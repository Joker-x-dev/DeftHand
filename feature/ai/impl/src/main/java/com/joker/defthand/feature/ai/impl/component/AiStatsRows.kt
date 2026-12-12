package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SpaceDivider
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as ImplRes

/**
 * 统计弹层共用的展示原子。
 *
 * 输入栏的会话统计与气泡里的单轮统计是两套独立入口，只共享无状态的标题、分割线与明细行，
 * 不共享数据模型与弹层容器。
 *
 * @author Joker.X
 */

/**
 * 统计分区标题。
 *
 * @param iconRes 图标资源
 * @param title 标题
 * @param value 右侧摘要值，可为空
 * @author Joker.X
 */
@Composable
internal fun StatsSectionHeader(iconRes: Int, title: String, value: String? = null) {
    AppRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.padding(top = SpaceVerticalSmall),
    ) {
        AppRow(
            fillMaxWidth = false,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            CommonIcon(
                painter = painterResource(iconRes),
                contentDescription = null,
                size = SizeIconCompact,
                tint = AppColors.primary,
            )
            AppText(
                text = title,
                level = AppTextLevel.SUBTITLE,
                color = AppColors.onSurface,
            )
        }
        if (!value.isNullOrBlank()) {
            AppText(
                text = value,
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurface,
            )
        }
    }
}

/**
 * 分区标题与明细之间的分割线。
 *
 * @author Joker.X
 */
@Composable
internal fun StatsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = SpaceVerticalXSmall)
            .height(SpaceDivider)
            .clip(ShapeSmall)
            .background(AppColors.dividerLine),
    )
}

/**
 * 统计明细行。
 *
 * @param label 指标名
 * @param value 指标值
 * @author Joker.X
 */
@Composable
internal fun StatsDetailRow(label: String, value: String) {
    AppRow(
        modifier = Modifier.padding(vertical = SpaceVerticalXSmall),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        AppText(
            text = label,
            level = AppTextLevel.SECONDARY,
            color = AppColors.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
        )
        AppText(
            text = value,
            level = AppTextLevel.SECONDARY,
            color = AppColors.onSurface,
        )
    }
}

/**
 * 输出 Token 行，推理用量以次要色并入同行。
 *
 * @param outputTokens 输出 Token 数
 * @param reasoningTokens 推理 Token 数
 * @author Joker.X
 */
@Composable
internal fun StatsOutputRow(outputTokens: Long, reasoningTokens: Long) {
    AppRow(
        modifier = Modifier.padding(vertical = SpaceVerticalXSmall),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        AppText(
            text = stringResource(AiRes.string.ai_stats_output),
            level = AppTextLevel.SECONDARY,
            color = AppColors.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
        )
        val valueColor = AppColors.onSurface
        val secondaryColor = AppColors.onSurfaceVariantSummary
        val text = buildAnnotatedString {
            withStyle(SpanStyle(color = valueColor)) {
                append(statTokenText(outputTokens))
            }
            if (reasoningTokens > 0L) {
                withStyle(SpanStyle(color = secondaryColor)) {
                    append(" ")
                    append(
                        stringResource(
                            ImplRes.string.ai_stats_reasoning_inline,
                            formatExactTokenCount(reasoningTokens),
                        ),
                    )
                }
            }
        }
        AppText(text = text, level = AppTextLevel.SECONDARY)
    }
}

/**
 * 统计行组件浅色/深色预览。
 *
 * 依次展示分区标题、明细行、分割线与输出 Token 行。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiStatsRowsPreview() {
    AppTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpaceHorizontalSmall),
        ) {
            StatsSectionHeader(
                iconRes = AiRes.drawable.ic_tabler_gauge,
                title = "运行耗时",
                value = "12.4 秒",
            )
            StatsDetailRow(label = "模型耗时", value = "7.8 秒")
            StatsDetailRow(label = "工具耗时", value = "1.2 秒")
            StatsDivider()
            StatsOutputRow(outputTokens = 680L, reasoningTokens = 120L)
        }
    }
}
