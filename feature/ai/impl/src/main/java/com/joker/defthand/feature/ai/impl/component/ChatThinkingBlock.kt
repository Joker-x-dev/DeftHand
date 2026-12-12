package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall as HS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.model.AiAssistantPhase
import com.joker.defthand.feature.ai.impl.model.AiAssistantStatus
import com.joker.defthand.feature.ai.impl.model.AiThinkingEntry
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.AiToolState
import com.joker.defthand.feature.ai.impl.model.AiTraceFieldFormatter
import com.joker.defthand.feature.ai.impl.preview.AiChatPreviewData
import com.joker.defthand.feature.ai.impl.runtime.local.AiLocalModelState
import com.joker.defthand.feature.ai.impl.runtime.local.LocalModelInitStatus
import com.valentinilk.shimmer.ShimmerBounds
import com.valentinilk.shimmer.rememberShimmer
import com.valentinilk.shimmer.shimmer
import com.joker.defthand.feature.ai.impl.markdown.text

/** 时间线容器顶部内边距：2dp。 */
private val ContainerVerticalInset = 2.dp

/** 时间线容器底部内边距：6dp。 */
private val ContainerBottomInset = 6.dp

/**
 * 思考与执行过程的单层状态行。
 *
 * 结构固定为「图标 → 状态文本 → 展开箭头」：图标在最左，箭头紧跟文本而不是靠右；
 * 运行中整行闪光，点击整行展开或收起。展开后是思考与工具混排的时间线，
 * 不再提供额外的运行控制入口。
 *
 * @param entries 按次拆分的思考明细
 * @param tools 本轮工具活动
 * @param status 助手运行状态
 * @param totalMs 本轮统计耗时，缺失时回落到思考与工具耗时之和
 * @param onOpenDetails 打开完整过程弹层回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun ChatThinkingBlock(
    entries: List<AiThinkingEntry>,
    tools: List<AiToolActivity>,
    status: AiAssistantStatus,
    totalMs: Long? = null,
    contentStarted: Boolean = false,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = status.phase.isActivePhase() || entries.any { entry -> entry.streaming }
    // 状态行随内容到达重新初始化展开选择：运行中默认展开，结束后默认收起。
    val stateKey = entries.firstOrNull()?.key ?: tools.firstOrNull()?.key ?: "trace"
    var manualExpanded by rememberSaveable(stateKey) { mutableStateOf<Boolean?>(null) }
    val expanded = resolveThinkingExpanded(manual = manualExpanded, streaming = active)
    val counts = remember(entries, tools, totalMs) {
        traceSummaryCounts(entries = entries, tools = tools, totalMs = totalMs)
    }
    // 没有内容时只保留一行状态文案，不展示箭头与详情。
    val hasContent = traceHasContent(entries = entries, tools = tools)
    val summary = traceSummary(
        counts = counts,
        phase = status.phase,
        active = active,
        contentStarted = contentStarted,
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "trace_chevron",
    )
    // 运行中整行闪光，提示模型仍在处理；结束即停止动画，避免空转。
    val shimmer = rememberShimmer(shimmerBounds = ShimmerBounds.View)
    // 水平方向不再叠加内边距：状态行与正文共用气泡内边距，高亮区域左右对称。
    AppColumn(
        modifier = modifier.padding(
            top = ContainerVerticalInset,
            bottom = ContainerBottomInset,
        ),
    ) {
        AppRow(
            modifier = Modifier
                .then(if (hasContent) Modifier.clickable { manualExpanded = !expanded } else Modifier)
                .padding(vertical = SpaceVerticalXSmall)
                .then(if (active) Modifier.shimmer(shimmer) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CommonIcon(
                painter = painterResource(CoreRes.drawable.ic_tabler_sparkles),
                contentDescription = null,
                size = TraceHeaderIconSize,
                tint = if (active) AppColors.primary else AppColors.onSurfaceVariantSummary,
            )
            HS()
            AppText(
                text = summary,
                level = AppTextLevel.SECONDARY,
                color = if (active) AppColors.onSurface else AppColors.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // 箭头紧跟文本，不把展开入口推到屏幕右侧。
                modifier = Modifier.weight(1f, fill = false),
            )
            if (hasContent) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_chevron_down),
                    contentDescription = stringResource(
                        if (expanded) {
                            ImplRes.string.ai_chat_thinking_collapse
                        } else {
                            ImplRes.string.ai_chat_thinking_expand
                        },
                    ),
                    size = SizeIconCompact,
                    tint = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier
                        .padding(start = SpaceVerticalXSmall)
                        .rotate(chevronRotation),
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            if (hasContent) {
                ChatTraceStepList(
                    entries = entries,
                    tools = tools,
                    onOpenDetails = onOpenDetails,
                )
            }
        }
    }
}

/**
 * 状态行文案。
 *
 * 没有步骤时按运行阶段显示发送中、已暂停或思考完成；出现步骤后统一显示汇总数字，
 * 保证状态行与本轮运行阶段同步。
 *
 * @param counts 汇总数字
 * @param phase 助手当前阶段
 * @param active 是否仍处于活动运行
 * @return 状态行文本
 * @author Joker.X
 */
@Composable
private fun traceSummary(
    counts: TraceSummaryCounts,
    phase: AiAssistantPhase,
    active: Boolean,
    contentStarted: Boolean,
): String {
    val localModelStatus by AiLocalModelState.status.collectAsStateWithLifecycle()
    return when (traceStatusKind(phase = phase, active = active)) {
        TraceStatusKind.PAUSED -> stringResource(ImplRes.string.ai_chat_thinking_paused)
        TraceStatusKind.FAILED -> stringResource(ImplRes.string.ai_chat_trace_failed)
        TraceStatusKind.CANCELLED -> stringResource(ImplRes.string.ai_chat_trace_cancelled)
        // 步骤尚未出现时先显示初始化或发送中，思考或工具到达后切到汇总文案。
        TraceStatusKind.RUNNING, TraceStatusKind.DONE -> {
            if (counts.thoughts == 0 && counts.tools == 0) {
                when {
                    active && localModelStatus is LocalModelInitStatus.Initializing ->
                        stringResource(ImplRes.string.ai_chat_model_initializing)
                    active && contentStarted -> stringResource(ImplRes.string.ai_chat_trace_generating)
                    active -> stringResource(ImplRes.string.ai_chat_trace_sending)
                    else -> stringResource(ImplRes.string.ai_chat_trace_done)
                }
            } else {
                buildSummaryText(counts = counts)
            }
        }
    }
}

/**
 * 汇总头文案：思考 N 次 · 调用 N 个工具 · [N 个失败 ·] 用时 N 秒。
 *
 * @param counts 汇总数字
 * @return 汇总文本
 * @author Joker.X
 */
@Composable
private fun buildSummaryText(counts: TraceSummaryCounts): String {
    val separator = stringResource(ImplRes.string.ai_chat_trace_separator)
    val parts = traceSummarySegments(counts).mapNotNull { segment ->
        when (segment) {
            TraceSummarySegment.THOUGHTS ->
                stringResource(ImplRes.string.ai_chat_trace_summary_thoughts, counts.thoughts)

            TraceSummarySegment.TOOLS ->
                stringResource(ImplRes.string.ai_chat_trace_summary_tools, counts.tools)

            TraceSummarySegment.FAILURES ->
                stringResource(ImplRes.string.ai_chat_trace_summary_failures, counts.failures)

            TraceSummarySegment.DURATION -> counts.durationMs
                ?.let(AiTraceFieldFormatter::formatDuration)
                ?.let { duration ->
                    stringResource(ImplRes.string.ai_chat_trace_summary_duration, duration)
                }
        }
    }
    return parts.joinToString(separator)
}

/**
 * 状态行阶段。
 *
 * @author Joker.X
 */
internal enum class TraceStatusKind {

    /** 运行中。 */
    RUNNING,

    /** 已暂停。 */
    PAUSED,

    /** 已结束。 */
    DONE,

    /** 运行失败。 */
    FAILED,

    /** 运行已取消。 */
    CANCELLED,
}

/**
 * 判定状态行阶段。
 *
 * @param phase 助手阶段
 * @param active 是否仍处于活动运行
 * @return 状态行阶段
 * @author Joker.X
 */
internal fun traceStatusKind(phase: AiAssistantPhase, active: Boolean): TraceStatusKind = when {
    phase == AiAssistantPhase.PAUSED -> TraceStatusKind.PAUSED
    phase == AiAssistantPhase.FAILED -> TraceStatusKind.FAILED
    phase == AiAssistantPhase.CANCELLED -> TraceStatusKind.CANCELLED
    active -> TraceStatusKind.RUNNING
    else -> TraceStatusKind.DONE
}

/**
 * 计算思考条目是否展开。
 *
 * 用户手动切换后以手动值为准；否则跟随该次思考是否仍在输出。
 *
 * @param manual 手动选择，未操作时为 null
 * @param streaming 是否仍在输出
 * @return 是否展开
 * @author Joker.X
 */
internal fun resolveThinkingExpanded(manual: Boolean?, streaming: Boolean): Boolean = manual ?: streaming

/**
 * 把思考耗时换算为整秒。
 *
 * @param elapsedMs 毫秒耗时
 * @return 秒数，未提供时为 null
 * @author Joker.X
 */
internal fun thinkingElapsedSeconds(elapsedMs: Long?): Long? =
    elapsedMs?.let { ms -> (ms / 1_000L).coerceAtLeast(0L) }

/**
 * 判断阶段是否仍处于活动运行。
 *
 * @return 思考、执行、等待审批与已暂停时为 true
 * @author Joker.X
 */
private fun AiAssistantPhase.isActivePhase(): Boolean = when (this) {
    AiAssistantPhase.THINKING,
    AiAssistantPhase.WORKING,
    AiAssistantPhase.AWAITING_APPROVAL,
    AiAssistantPhase.PAUSED,
    -> true

    else -> false
}

/**
 * 工具状态对应的展示色。
 *
 * @author Joker.X
 */
internal val AiToolState.displayColor: androidx.compose.ui.graphics.Color
    @Composable get() = when (this) {
        AiToolState.SUCCEEDED -> AppColors.primary
        AiToolState.FAILED -> AppColors.error
        AiToolState.RUNNING,
        AiToolState.WAITING_APPROVAL,
        -> AppColors.primary

        else -> AppColors.onSurfaceVariantSummary
    }

/**
 * 单层状态行浅色/深色预览。
 *
 * 覆盖完成态、运行中空内容与工具步骤三种状态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ChatThinkingBlockPreview() {
    AppTheme {
        AppColumn(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceVerticalSmall),
        ) {
            ChatThinkingBlock(
                entries = AiChatPreviewData.withTools.thinkingEntries,
                tools = AiChatPreviewData.withTools.tools,
                status = AiChatPreviewData.withTools.status,
                onOpenDetails = {},
            )
            ChatThinkingBlock(
                entries = emptyList(),
                tools = emptyList(),
                status = AiChatPreviewData.thinkingRunning.status,
                onOpenDetails = {},
            )
        }
    }
}
