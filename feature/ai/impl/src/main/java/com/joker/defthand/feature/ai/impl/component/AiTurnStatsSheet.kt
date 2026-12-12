package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.VerticalScroll
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.model.AiRunStats
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 单轮统计底部弹出层。
 *
 * 与输入栏的会话统计弹层相互独立：本层只描述一条助手回复的用量，入口是气泡操作行右侧的
 * 统计胶囊；未上报的字段不显示占位值。标题里的轮数与步数取会话累计口径，便于在同一入口
 * 对照本轮与会话规模。
 *
 * @author Joker.X
 */
internal object AiTurnStatsSheet {

    /**
     * 打开单轮统计弹层。
     *
     * @param stats 本轮运行统计
     * @param sessionTurns 会话累计轮数
     * @param sessionSteps 会话累计步数
     * @author Joker.X
     */
    fun show(stats: AiRunStats, sessionTurns: Int, sessionSteps: Int) {
        AppBottomSheetState.showContent(
            content = {
                AiTurnStatsContent(
                    stats = stats,
                    sessionTurns = sessionTurns,
                    sessionSteps = sessionSteps,
                )
            },
            title = AppBottomSheetState.resolveString(AiRes.string.ai_stats_title),
            onDismissRequest = { AppBottomSheetState.hide() },
            options = AppSheetOptions(insideMargin = DpSize.Zero),
        )
    }
}

/**
 * 单轮统计内容。
 *
 * 仅展示会话统计四要素：模型用时、工具调用用时、首 token 平均（TTFT）、输出速度（TPS），
 * 与 Eta 的 TurnStatsPill 弹层字段一致；Token 明细不在本弹层展示。
 *
 * @param stats 本轮运行统计
 * @param sessionTurns 会话累计轮数
 * @param sessionSteps 会话累计步数
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun AiTurnStatsContent(
    stats: AiRunStats,
    sessionTurns: Int,
    sessionSteps: Int,
    modifier: Modifier = Modifier,
) {
    VerticalScroll(
        modifier = modifier.padding(
            start = SpaceHorizontalMedium,
            end = SpaceHorizontalMedium,
            top = SpaceVerticalMedium,
            bottom = sheetBottomSpace() + SpaceVerticalMedium,
        ),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        if (stats.hasPerformanceStats) {
            StatsSectionHeader(
                iconRes = AiRes.drawable.ic_tabler_gauge,
                title = stringResource(AiRes.string.ai_stats_section_performance),
                value = stringResource(ImplRes.string.ai_stats_turn_steps, sessionTurns, sessionSteps),
            )
            StatsDivider()
            if (stats.llmMs > 0L) {
                StatsDetailRow(
                    label = stringResource(AiRes.string.ai_stats_model_ms),
                    value = statDurationText(stats.llmMs),
                )
            }
            if (stats.toolMs > 0L) {
                StatsDetailRow(
                    label = stringResource(AiRes.string.ai_stats_tool_ms),
                    value = statDurationText(stats.toolMs),
                )
            }
            val ttft = stats.averageTtftMs
            if (ttft != null) {
                StatsDetailRow(
                    label = stringResource(AiRes.string.ai_stats_ttft),
                    value = statDurationText(ttft),
                )
            }
            val tps = stats.tokensPerSecond
            if (tps != null) {
                StatsDetailRow(
                    label = stringResource(AiRes.string.ai_stats_tps),
                    value = statTokensPerSecondText(tps),
                )
            }
        }
        if (!stats.hasPerformanceStats) {
            AppText(
                text = stringResource(AiRes.string.ai_stats_empty),
                level = AppTextLevel.SECONDARY,
                color = AppColors.onSurfaceVariantSummary,
            )
        }
    }
}

/**
 * 单轮统计内容浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiTurnStatsContentPreview() {
    AppTheme {
        AiTurnStatsContent(
            stats = PreviewTurnStats,
            sessionTurns = 3,
            sessionSteps = 7,
        )
    }
}

/** 单轮统计预览数据。 */
private val PreviewTurnStats = AiRunStats(
    llmMs = 7_800L,
    toolMs = 1_200L,
    ttftMs = 2_400L,
    ttftSteps = 3,
    decodeMs = 8_000L,
    decodeTokens = 640,
    inputTokens = 12_400L,
    outputTokens = 680L,
    reasoningTokens = 120L,
    cachedTokens = 8_200L,
    cacheWriteTokens = 900L,
    contextTokens = 18_600,
    requestCount = 3,
)
