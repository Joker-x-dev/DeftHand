package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.model.AiRunStats
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 气泡操作行里的单轮统计胶囊。
 *
 * 展示时长与输出速度；点击打开独立的单轮统计弹层，不复用输入栏的上下文用量弹层。
 *
 * @param stats 本轮运行统计
 * @param sessionTurns 会话累计轮数，供弹层的会话统计标题使用
 * @param sessionSteps 会话累计步数，供弹层的会话统计标题使用
 * @author Joker.X
 */
@Composable
internal fun AiTurnStatsPill(stats: AiRunStats, sessionTurns: Int, sessionSteps: Int) {
    // 有实测耗时才展示胶囊；Token 未知只影响弹层里的对应行，不影响入口。
    val label = turnStatsPillLabel(stats) ?: return
    AppRow(
        modifier = Modifier
            .clip(ShapeSmall)
            .clickable { AiTurnStatsSheet.show(stats, sessionTurns, sessionSteps) }
            .padding(horizontal = SpaceHorizontalSmall, vertical = SpaceVerticalXSmall),
        fillMaxWidth = false,
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        CommonIcon(
            painter = painterResource(ImplRes.drawable.ic_tabler_chart_line),
            contentDescription = stringResource(AiRes.string.ai_reply_stats),
            size = SizeIconAction,
            tint = AppColors.onSurfaceVariantSummary,
        )
        AppText(
            text = label,
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceVariantSummary,
        )
    }
}

/**
 * 统计胶囊文案。
 *
 * 依次退化到更粗粒度的耗时：首字延迟加输出速度、输出速度、首字延迟、模型耗时、解码耗时、
 * 工具耗时；都没有时返回 null，入口整体隐藏。
 *
 * @param stats 本轮运行统计
 * @return 胶囊文案，没有可展示耗时时为 null
 * @author Joker.X
 */
@Composable
private fun turnStatsPillLabel(stats: AiRunStats): String? {
    val averageTtft = stats.averageTtftMs
    val speedText = stats.tokensPerSecond?.let { tps -> statTokensPerSecondText(tps) }
    return when {
        averageTtft != null && speedText != null -> statDurationText(averageTtft) + " · " + speedText
        speedText != null -> speedText
        averageTtft != null -> stringResource(AiRes.string.ai_stats_ttft) + " " + statDurationText(averageTtft)
        stats.llmMs > 0L -> statDurationText(stats.llmMs)
        stats.decodeMs != null -> statDurationText(stats.decodeMs)
        stats.toolMs > 0L -> statDurationText(stats.toolMs)
        else -> null
    }
}

/**
 * 单轮统计内容的浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiTurnStatsContentPreview() {
    AppTheme {
        Column {
            AiTurnStatsContent(
                stats = AiRunStats(
                    llmMs = 12_400L,
                    toolMs = 3_100L,
                    ttftMs = 2_400L,
                    ttftSteps = 3,
                    decodeMs = 8_000L,
                    decodeTokens = 640,
                    inputTokens = 18_400L,
                    outputTokens = 680L,
                    reasoningTokens = 320L,
                    cachedTokens = 12_800L,
                    cacheWriteTokens = 1_200L,
                    contextTokens = 24_600,
                    requestCount = 3,
                ),
                sessionTurns = 2,
                sessionSteps = 5,
            )
        }
    }
}