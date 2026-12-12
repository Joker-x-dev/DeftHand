package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalXSmall as HXS
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall as VS
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall as VXS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.AiChatKind
import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.feature.ai.api.model.AiRunSummary
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.api.model.AiMessage

/**
 * 整轮运行汇总卡片。
 *
 * 首行给出总耗时、步数与结局；其下是阶段占比条与图例，最后是 Token 用量。
 *
 * @param summary 汇总数据
 * @param outcome 运行终态，历史轮次为空
 * @author Joker.X
 */
@Composable
internal fun RunSummaryCard(summary: AiRunSummary, outcome: AiRunOutcome?) {
    if (summary.stepCount == 0 && outcome == null) return
    val segments = summarySegments(summary)
        AppColumn() {
            AppRow {
                AppText(
                    text = stringResource(
                        AiRes.string.ai_process_summary_total,
                        durationText(summary.totalMs),
                        summary.stepCount,
                    ),
                    level = AppTextLevel.SUBTITLE,
                    color = AppColors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (outcome != null) {
                    OutcomePill(outcome)
                }
            }
            if (segments.isNotEmpty()) {
                VS()
                ProgressBar(segments)
                VS()
                // 图例换行展示：三个阶段在窄屏上并排会挤成两行半。
                FlowLegend(segments)
            }
            if (summary.inputTokens > 0 || summary.outputTokens > 0) {
                VS()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(AppColors.dividerLine),
                )
                VS()
                AppText(
                    text = stringResource(
                        AiRes.string.ai_process_summary_tokens_line,
                        formatTokenCount(summary.inputTokens),
                        formatTokenCount(summary.outputTokens),
                        formatTokenCount(summary.cachedTokens),
                    ),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceVariantSummary,
                )
                // 推理明细只在服务商上报时出现，未上报时不占一行。
                if (summary.reasoningTokens > 0) {
                    VXS()
                    AppText(
                        text = stringResource(
                            AiRes.string.ai_process_summary_reasoning,
                            formatTokenCount(summary.reasoningTokens),
                        ),
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                }
            }
    }
}

/**
 * 结局标签。
 *
 * 圆点加文案的胶囊样式，成功与失败各自使用语义容器色。
 *
 * @param outcome 运行终态
 * @author Joker.X
 */
@Composable
private fun OutcomePill(outcome: AiRunOutcome) {
    val container = when (outcome) {
        AiRunOutcome.SUCCESS -> AppColors.successContainer
        AiRunOutcome.FAILURE -> AppColors.errorContainer
    }
    val content = when (outcome) {
        AiRunOutcome.SUCCESS -> AppColors.onSuccessContainer
        AiRunOutcome.FAILURE -> AppColors.onErrorContainer
    }
    AppRow(
        modifier = Modifier
            .clip(ShapeCircle)
            .background(container)
            .padding(horizontal = SpaceHorizontalSmall, vertical = SpaceVerticalXSmall),
        fillMaxWidth = false,
    ) {
        Box(
            modifier = Modifier
                .width(SpaceHorizontalSmall)
                .height(SpaceHorizontalSmall)
                .clip(ShapeCircle)
                .background(content),
        )
        HXS()
        AppText(
            text = stringResource(
                when (outcome) {
                    AiRunOutcome.SUCCESS -> AiRes.string.ai_process_outcome_success
                    AiRunOutcome.FAILURE -> AiRes.string.ai_process_outcome_failure
                },
            ),
            level = AppTextLevel.CAPTION,
            color = content,
        )
    }
}

/**
 * 阶段占比条。
 *
 * 按耗时比例横向分段，段宽与占比一致；段内文字在过窄时省略，避免挤压。
 *
 * @param segments 阶段分段
 * @author Joker.X
 */
@Composable
private fun ProgressBar(segments: List<SummarySegment>) {
    val total = segments.sumOf { it.valueMs }
    if (total <= 0L) return
    AppRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(SpaceVerticalLarge)
            .clip(ShapeCircle),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        segments.forEach { segment ->
            val ratio = segment.valueMs.toFloat() / total
            Box(
                modifier = Modifier
                    .weight(segment.valueMs.toFloat())
                    .fillMaxSize()
                    .background(segment.container),
                contentAlignment = Alignment.Center,
            ) {
                if (ratio >= 0.18f) {
                    AppText(
                        text = stringResource(
                            AiRes.string.ai_process_summary_percent,
                            (ratio * 100).toInt(),
                        ),
                        level = AppTextLevel.LABEL,
                        color = segment.content,
                    )
                }
            }
        }
    }
}

/**
 * 阶段图例。
 *
 * 每项由圆点、名称与耗时占比组成，按行排列并在超出宽度时换行。
 *
 * @param segments 阶段分段
 * @author Joker.X
 */
@Composable
private fun FlowLegend(segments: List<SummarySegment>) {
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
        segments.chunked(2).forEach { row ->
            AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium)) {
                row.forEach { segment ->
                    AppRow(modifier = Modifier.weight(1f), fillMaxWidth = false) {
                        Box(
                            modifier = Modifier
                                .width(SpaceHorizontalSmall)
                                .height(SpaceHorizontalSmall)
                                .clip(ShapeSmall)
                                .background(segment.container),
                        )
                        HXS()
                        AppText(
                            text = stringResource(
                                AiRes.string.ai_process_summary_legend,
                                segment.label,
                                durationText(segment.valueMs),
                                segment.percent,
                            ),
                            level = AppTextLevel.LABEL,
                            color = AppColors.onSurfaceVariantSummary,
                        )
                    }
                }
                // 单数行补一个占位，保持两列宽度一致。
                if (row.size == 1) {
                    Box(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * 汇总中一个阶段的数据。
 *
 * @param label 阶段名称
 * @param valueMs 阶段耗时
 * @param percent 占总耗时百分比
 * @param container 分段与图例的底色
 * @param content 分段内文字颜色
 * @author Joker.X
 */
private data class SummarySegment(
    val label: String,
    val valueMs: Long,
    val percent: Int,
    val container: androidx.compose.ui.graphics.Color,
    val content: androidx.compose.ui.graphics.Color,
)

/**
 * 拆分汇总为阶段分段。
 *
 * 没有耗时的阶段不参与展示，避免出现 0 秒的分段。
 *
 * @param summary 汇总数据
 * @return 有耗时的阶段列表
 * @author Joker.X
 */
@Composable
private fun summarySegments(summary: AiRunSummary): List<SummarySegment> = buildList {
    if (summary.modelMs > 0) {
        add(
            SummarySegment(
                label = stringResource(AiRes.string.ai_process_summary_model),
                valueMs = summary.modelMs,
                percent = summary.percentOf(summary.modelMs),
                container = AppColors.primary,
                content = AppColors.onPrimary,
            ),
        )
    }
    if (summary.actionMs > 0) {
        add(
            SummarySegment(
                label = stringResource(AiRes.string.ai_process_summary_action),
                valueMs = summary.actionMs,
                percent = summary.percentOf(summary.actionMs),
                container = AppColors.onSuccessContainer,
                content = AppColors.successContainer,
            ),
        )
    }
    if (summary.observeMs > 0) {
        add(
            SummarySegment(
                label = stringResource(AiRes.string.ai_process_summary_other),
                valueMs = summary.observeMs,
                percent = summary.percentOf(summary.observeMs),
                container = AppColors.surfaceContainerHigh,
                content = AppColors.onSurfaceVariantSummary,
            ),
        )
    }
}

/**
 * 时长文案。
 *
 * 不足一秒按毫秒展示：动作执行常在数百毫秒内，按秒取整会全部变成 0。
 *
 * @param ms 毫秒
 * @return 带单位的时长文本
 * @author Joker.X
 */
@Composable
internal fun durationText(ms: Long): String =
    if (ms < 1000L) {
        stringResource(AiRes.string.ai_process_duration_ms, ms)
    } else {
        stringResource(AiRes.string.ai_process_duration_s, formatSeconds(ms))
    }

/**
 * 由过程消息推导整体汇总。
 *
 * 历史会话没有运行态汇总，按步骤消息的耗时与用量累加得出。
 *
 * @param messages 过程消息
 * @return 汇总结果
 * @author Joker.X
 */
internal fun summaryOf(messages: List<AiMessage>): AiRunSummary {
    val steps = messages.filter { it.kind == AiChatKind.STEP }
    val modelMs = steps.sumOf { it.modelMs }
    val actionMs = steps.sumOf { it.actionMs }
    val settleMs = steps.sumOf { it.durationMs }
    return AiRunSummary(
        totalMs = modelMs + actionMs + settleMs,
        modelMs = modelMs,
        actionMs = actionMs,
        observeMs = settleMs,
        stepCount = steps.size,
        modelCalls = steps.count { it.modelMs > 0 },
        actionCalls = steps.count { it.actionMs > 0 },
        inputTokens = steps.sumOf { it.inputTokens },
        outputTokens = steps.sumOf { it.outputTokens },
        cachedTokens = steps.sumOf { it.cachedTokens },
    )
}

/**
 * 秒数文案。
 *
 * 统一保留一位小数，单位由调用方的字符串资源补充。
 *
 * @param ms 毫秒
 * @return 秒数文本，不含单位
 * @author Joker.X
 */
private fun formatSeconds(ms: Long): String =
    "%.1f".format(java.util.Locale.ROOT, ms / 1000.0)

/**
 * Token 数量文案。
 *
 * 使用千分位，避免长数字难以扫读。
 *
 * @param value Token 数
 * @return 展示文本
 * @author Joker.X
 */
private fun formatTokenCount(value: Int): String =
    java.text.NumberFormat.getIntegerInstance().format(value.toLong())
