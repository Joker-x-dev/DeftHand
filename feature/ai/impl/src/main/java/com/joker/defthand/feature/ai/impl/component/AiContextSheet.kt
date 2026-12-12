package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.VerticalScroll
import com.joker.defthand.core.designsystem.component.SpaceVerticalMedium as VM
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.model.AiComposerStats
import com.joker.defthand.feature.ai.impl.model.AiSessionStats
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentCompactionPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.ProgressIndicatorDefaults
import com.joker.defthand.feature.ai.impl.markdown.text

/** 上下文圆环进入高占用语境的阈值。 */
private const val CONTEXT_WARN_RATIO = 0.75f

/** 上下文圆环进入危险语境的阈值。 */
private const val CONTEXT_DANGER_RATIO = 0.92f

/** 非增量未命中的展示下限。 */
private const val PREFIX_MISS_VISIBLE_TOKENS = 5_000L

/**
 * 输入栏统计底部弹出层，与气泡单轮统计独立。入口是输入栏右侧圆环按钮。
 */
internal object AiContextSheet {

    /** 打开会话统计弹层。 @param canCompact 压缩按钮是否可点 @param isCompacting 压缩是否进行中 @param onCompact 点击压缩按钮回调 */
    fun show(
        stats: AiComposerStats,
        canCompact: Boolean = false,
        isCompacting: Boolean = false,
        onCompact: () -> Unit = {},
    ) {
        AppBottomSheetState.showContent(
            content = {
                AiContextContent(
                    stats = stats,
                    canCompact = canCompact,
                    isCompacting = isCompacting,
                    // 点击即收起弹层：压缩状态在对话流里呈现，弹层不遮挡反馈。
                    onCompact = {
                        AppBottomSheetState.hide()
                        onCompact()
                    },
                )
            },
            title = AppBottomSheetState.resolveString(AiRes.string.ai_context_title),
            onDismissRequest = { AppBottomSheetState.hide() },
            options = AppSheetOptions(insideMargin = DpSize.Zero),
        )
    }
}

/**
 * 输入栏右侧的上下文入口。
 *
 * 圆环进度表示上下文占用比例，正常为主色、高占用取告警色、接近上限取危险色；
 * 未上报用量时显示空环且仍可打开统计弹层。按钮与操作行其它按钮共用 40dp 尺寸，
 * 但不铺按钮底色：上下文入口只保留圆环本身，不参与按钮配色。
 *
 * @param stats 输入栏统计输入
 * @param canCompact 压缩按钮是否可点
 * @param onCompact 点击压缩回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun AiContextUsageButton(
    stats: AiComposerStats,
    canCompact: Boolean = false,
    onCompact: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val progress = contextProgress(stats.contextTokens, stats.contextWindow)
    val ringColor = when {
        progress == null -> AppColors.onSurfaceVariantSummary
        progress >= CONTEXT_DANGER_RATIO -> AppColors.error
        progress >= CONTEXT_WARN_RATIO -> AppColors.aiAccent
        else -> AppColors.primary
    }
    val description = stringResource(AiRes.string.ai_context_button)
    val isCompacting = stats.compaction?.phase == AgentCompactionPhase.STARTED
    // 与操作行其它按钮同为 40dp 尺寸，但不给按钮底色：圆环自身就是入口的视觉主体。
    ComposerButtonSurface(
        onClick = {
            AiContextSheet.show(
                stats = stats,
                canCompact = canCompact,
                isCompacting = isCompacting,
                onCompact = onCompact,
            )
        },
        enabled = true,
        onLongClick = null,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        // 40dp 容器内环形进度取 22dp、线宽 2.2dp，避免在按钮中显得单薄。
        CircularProgressIndicator(
            progress = progress ?: 0f,
            colors = ProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = ringColor,
                disabledForegroundColor = ringColor,
                backgroundColor = AppColors.onSurfaceVariantSummary.copy(alpha = 0.16f),
            ),
            strokeWidth = 2.2.dp,
            size = 22.dp,
        )
    }
}

/** 会话统计内容：Token 用量与性能统计两段。 @param stats 输入栏统计输入 @param canCompact 压缩按钮是否可点 @param isCompacting 压缩是否进行中 @param onCompact 点击压缩回调 @param modifier 修饰符 */
@Composable
internal fun AiContextContent(
    stats: AiComposerStats,
    canCompact: Boolean = false,
    isCompacting: Boolean = false,
    onCompact: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val session = stats.session
    VerticalScroll(
        modifier = modifier.padding(
            start = SpaceHorizontalMedium,
            end = SpaceHorizontalMedium,
            top = SpaceVerticalMedium,
            bottom = sheetBottomSpace() + SpaceVerticalMedium,
        ),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        StatsSectionHeader(
            iconRes = AiRes.drawable.ic_tabler_database,
            title = stringResource(AiRes.string.ai_stats_section_tokens),
            value = session.totalTokens.takeIf { session.hasTokenUsage }?.let { total ->
                statTokenText(total)
            },
        )
        StatsDivider()
        contextUsageText(stats)?.let { value ->
            StatsDetailRow(
                label = stringResource(AiRes.string.ai_stats_context),
                value = value,
            )
        } ?: AppText(
            text = stringResource(
                if (stats.contextWindow == null) {
                    AiRes.string.ai_context_no_limit
                } else {
                    AiRes.string.ai_context_no_usage
                },
            ),
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceVariantSummary,
        )
        if (session.hasTokenUsage) {
            session.statsCacheHitPercent()?.let { hit ->
                StatsDetailRow(
                    label = stringResource(AiRes.string.ai_stats_cache_hit),
                    value = stringResource(AiRes.string.ai_stats_percent, hit),
                )
            }
            StatsDetailRow(
                label = stringResource(ImplRes.string.ai_stats_uncached),
                value = statTokenText(session.uncachedInputTokens),
            )
            if (session.cacheWriteTokens > 0L) {
                StatsDetailRow(
                    label = stringResource(AiRes.string.ai_stats_cache_write),
                    value = statTokenText(session.cacheWriteTokens),
                )
            }
            if (session.cachedTokens > 0L) {
                StatsDetailRow(
                    label = stringResource(AiRes.string.ai_stats_cached),
                    value = statTokenText(session.cachedTokens),
                )
            }
            StatsOutputRow(
                outputTokens = session.outputTokens,
                reasoningTokens = session.reasoningTokens,
            )
        }
        if (session.hasCompaction) {
            // 单次压缩展示最近一次的量，多次压缩展示累计量，两者都来自已上报的压缩请求用量。
            val compactionLabel = if (session.compactionCount == 1) {
                stringResource(ImplRes.string.ai_stats_compaction_recent)
            } else {
                stringResource(ImplRes.string.ai_stats_compaction_total)
            }
            StatsDetailRow(
                label = compactionLabel,
                value = statTokenText(session.compactionTotalTokens),
            )
            session.paybackTurns?.let { required ->
                val value = if (session.paidBack) {
                    stringResource(ImplRes.string.ai_stats_payback_paid, session.stepsAfterCompaction)
                } else {
                    stringResource(
                        ImplRes.string.ai_stats_payback_pending,
                        required,
                        session.stepsAfterCompaction,
                    )
                }
                StatsDetailRow(
                    label = stringResource(ImplRes.string.ai_stats_payback),
                    value = value,
                )
            }
        }
        stats.compaction?.let { compaction ->
            val phaseText = stringResource(
                when (compaction.phase) {
                    AgentCompactionPhase.STARTED -> AiRes.string.ai_context_compaction_started
                    AgentCompactionPhase.COMPLETED -> AiRes.string.ai_context_compaction_completed
                    AgentCompactionPhase.FAILED -> AiRes.string.ai_context_compaction_failed
                    AgentCompactionPhase.UNKNOWN -> AiRes.string.ai_context_compaction_none
                },
            )
            StatsDetailRow(
                label = stringResource(AiRes.string.ai_context_compaction),
                value = phaseText,
            )
        }
        if (session.prefixMissTokens >= PREFIX_MISS_VISIBLE_TOKENS) {
            StatsDetailRow(
                label = stringResource(ImplRes.string.ai_stats_prefix_miss),
                value = statTokenText(session.prefixMissTokens),
            )
        }
        if (session.hasPerformanceStats) {
            StatsSectionHeader(
                iconRes = AiRes.drawable.ic_tabler_gauge,
                title = stringResource(AiRes.string.ai_stats_section_performance),
                value = stringResource(
                    ImplRes.string.ai_stats_turn_steps,
                    session.turns,
                    session.steps,
                ),
            )
            StatsDivider()
            if (session.llmMs > 0L) {
                StatsDetailRow(
                    label = stringResource(AiRes.string.ai_stats_model_ms),
                    value = statDurationText(session.llmMs),
                )
            }
            if (session.toolMs > 0L) {
                StatsDetailRow(
                    label = stringResource(AiRes.string.ai_stats_tool_ms),
                    value = statDurationText(session.toolMs),
                )
            }
            session.averageTtftMs?.let { ttft ->
                StatsDetailRow(
                    label = stringResource(AiRes.string.ai_stats_ttft),
                    value = statDurationText(ttft),
                )
            }
            session.tokensPerSecond?.let { tps ->
                StatsDetailRow(
                    label = stringResource(AiRes.string.ai_stats_tps),
                    value = statTokensPerSecondText(tps),
                )
            }
        }
        if (canCompact) {
            VM()
            val compactLabel = stringResource(ImplRes.string.ai_context_compact)
            AppTextButton(
                text = if (isCompacting) stringResource(AiRes.string.ai_context_compaction_started) else compactLabel,
                onClick = onCompact,
                enabled = !isCompacting,
                modifier = Modifier.fillMaxWidth(),
                tone = AppTextButtonTone.FILLED,
            )
        }
        if (!session.hasTokenUsage && !session.hasPerformanceStats && !session.hasCompaction) {
            AppText(
                text = stringResource(AiRes.string.ai_stats_empty),
                level = AppTextLevel.SECONDARY,
                color = AppColors.onSurfaceVariantSummary,
            )
        }
    }
}

/**
 * 上下文占用文案。
 *
 * @param stats 输入栏统计输入
 * @return 占用文案，缺少用量或窗口时为空
 * @author Joker.X
 */
@Composable
private fun contextUsageText(stats: AiComposerStats): String? {
    val used = stats.contextTokens ?: return null
    val window = stats.contextWindow?.takeIf { it > 0 } ?: return null
    val percent = used.toDouble() / window.toDouble() * 100.0
    return stringResource(
        ImplRes.string.ai_stats_context_line,
        formatCompactTokenCount(used.toLong()),
        formatCompactTokenCount(window.toLong()),
        String.format(java.util.Locale.US, "%.1f", percent),
    )
}

/**
 * 会话缓存命中率。
 *
 * @return 百分比文本，缺少输入或缓存用量时为 null
 * @author Joker.X
 */
private fun AiSessionStats.statsCacheHitPercent(): String? {
    if (inputTokens <= 0L || cachedTokens <= 0L) return null
    return formatCacheHitPercent(cachedTokens, inputTokens)
}

/**
 * 上下文占用比例。
 *
 * @param contextTokens 已用 Token 数
 * @param contextWindow 上下文窗口
 * @return 0 到 1 的比例，无法计算时为 null
 * @author Joker.X
 */
private fun contextProgress(contextTokens: Int?, contextWindow: Int?): Float? {
    if (contextTokens == null || contextWindow == null || contextWindow <= 0) return null
    return (contextTokens.toFloat() / contextWindow.toFloat()).coerceIn(0f, 1f)
}

/**
 * 会话统计内容的浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiContextContentPreview() {
    AppTheme {
        AiContextContent(
            stats = AiComposerStats(
                usage = AgentRunUsage(
                    contextTokens = 24_600,
                    steps = 6,
                    requestCount = 6,
                    inputTokens = 18_400L,
                    outputTokens = 680L,
                    cachedTokens = 12_800L,
                    cacheWriteTokens = 1_200L,
                    llmMs = 12_400L,
                    toolMs = 3_100L,
                    ttftMs = 2_400L,
                    ttftSteps = 3,
                    decodeMs = 8_000L,
                    decodeTokens = 640,
                ),
                contextWindow = 128_000,
                session = AiSessionStats(
                    turns = 3,
                    steps = 6,
                    usageSteps = 6,
                    llmMs = 12_400L,
                    toolMs = 3_100L,
                    ttftMs = 2_400L,
                    ttftSteps = 3,
                    decodeMs = 8_000L,
                    decodeTokens = 640,
                    inputTokens = 18_400L,
                    cachedTokens = 12_800L,
                    cacheWriteTokens = 1_200L,
                    outputTokens = 680L,
                    reasoningTokens = 320L,
                ),
            ),
        )
    }
}
