package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.impl.model.ToolAnswerLabels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall as HS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.feature.ai.impl.markdown.MarkdownTone
import com.joker.defthand.feature.ai.impl.markdown.StaticMarkdown
import com.joker.defthand.feature.ai.impl.markdown.StreamingMarkdown
import com.joker.defthand.feature.ai.impl.markdown.StreamingMarkdownState
import com.joker.defthand.feature.ai.impl.model.AiThinkingEntry
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.AiToolDisplay
import com.joker.defthand.feature.ai.impl.model.AiToolState
import com.joker.defthand.feature.ai.impl.model.AiToolTraceFormatter
import com.joker.defthand.feature.ai.impl.model.AiTraceFieldFormatter
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 过程时间线步骤列表。
 *
 * 思考与工具按发生顺序混排，每行由竖线、节点、标题与详情组成；
 * 末尾保留完整过程入口，打开执行过程弹层。
 *
 * @param entries 思考条目
 * @param tools 工具活动
 * @param onOpenDetails 打开完整过程弹层回调
 * @author Joker.X
 */
@Composable
internal fun ChatTraceStepList(
    entries: List<AiThinkingEntry>,
    tools: List<AiToolActivity>,
    onOpenDetails: () -> Unit,
) {
    val appLabel = rememberAppLabelResolver()
    val steps = remember(entries, tools) { mergeTraceSteps(entries, tools) }
    AppColumn {
        var index = 0
        while (index < steps.size) {
            val step = steps[index]
            when (step) {
                is ChatTraceStep.Thinking -> {
                    ThinkingTimelineRow(
                        entry = step.entry,
                        index = index,
                        count = steps.size,
                    )
                    index += 1
                }

                is ChatTraceStep.Tool -> {
                    // 连续的同轮子智能体调用合并为一个并行分组，单次调用保持独立节点卡片。
                    val parallel = mutableListOf(step.activity)
                    var next = index + 1
                    if (step.activity.toolName == com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames.SUBAGENT) {
                        while (next < steps.size) {
                            val candidate = steps[next] as? ChatTraceStep.Tool ?: break
                            if (candidate.activity.toolName != step.activity.toolName) break
                            parallel += candidate.activity
                            next += 1
                        }
                    }
                    if (parallel.size > 1) {
                        SubagentActivityGroupCard(activities = parallel)
                        index = next
                    } else {
                        ToolTimelineRow(
                            activity = step.activity,
                            appLabel = appLabel,
                            index = index,
                            count = steps.size,
                        )
                        index += 1
                    }
                }
            }
        }
        if (tools.isNotEmpty()) {
            AppRow(
                modifier = Modifier
                    .padding(
                        start = TraceContentIndent,
                        top = SpaceVerticalXSmall,
                        bottom = SpaceVerticalSmall,
                    )
                    .clickable(onClick = onOpenDetails),
                verticalAlignment = Alignment.CenterVertically,
                fillMaxWidth = false,
            ) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_chevron_right),
                    contentDescription = null,
                    size = SizeIconCompact,
                    tint = AppColors.primary,
                )
                HS()
                AppText(
                    text = stringResource(ImplRes.string.ai_chat_trace_view_details),
                    level = AppTextLevel.LABEL,
                    color = AppColors.primary,
                )
            }
        }
    }
}

/**
 * 思考步骤行。
 *
 * 标题是思考状态与耗时，箭头紧跟标题；点击展开思考正文，正文平铺在该行下方并保持原文。
 *
 * @param entry 思考条目
 * @param index 行序号
 * @param count 行总数
 * @author Joker.X
 */
@Composable
private fun ThinkingTimelineRow(entry: AiThinkingEntry, index: Int, count: Int) {
    var expanded by rememberSaveable(entry.key) { mutableStateOf(entry.streaming) }
    val state = rememberStreamingMarkdown(entry)
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "thinking_step_chevron",
    )
    val nodeState = traceNodeState(running = entry.streaming, failed = false)
    TraceTimelineRow(
        index = index,
        count = count,
        state = nodeState,
        iconRes = ImplRes.drawable.ic_tabler_bulb,
        title = {
            AppRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppText(
                    text = thinkingTitle(entry = entry),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // 箭头紧跟标题文本，不推到行尾。
                    modifier = Modifier.weight(1f, fill = false),
                )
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
        },
        details = {
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                ThinkingTraceBody(entry = entry, state = state)
            }
        },
    )
}

/**
 * 思考正文。
 *
 * @param entry 思考条目
 * @param state 流式解析会话
 * @author Joker.X
 */
@Composable
private fun ThinkingTraceBody(entry: AiThinkingEntry, state: StreamingMarkdownState?) {
    val displayText = remember(entry.text, entry.streaming) {
        ToolAnswerLabels.render(entry.text, thinking = true)
    }
    val completedDocument = state?.snapshot?.completedDocumentFor(displayText)
    val contentModifier = Modifier
        .fillMaxWidth()
        .padding(bottom = SpaceVerticalSmall)
    if (state != null && (entry.streaming || completedDocument == null)) {
        StreamingMarkdown(
            state = state,
            content = displayText,
            isStreaming = entry.streaming,
            tone = MarkdownTone.Thinking,
            modifier = contentModifier,
        )
    } else {
        StaticMarkdown(
            content = displayText,
            tone = MarkdownTone.Thinking,
            parsed = completedDocument,
            modifier = contentModifier,
        )
    }
}

/**
 * 工具步骤行。
 *
 * 标题是「中文动作 · 关键参数」，副标题是中文结果或失败原因；失败时两者都使用错误色。
 *
 * @param activity 工具活动
 * @param appLabel 应用名解析器
 * @param index 行序号
 * @param count 行总数
 * @author Joker.X
 */
@Composable
private fun ToolTimelineRow(
    activity: AiToolActivity,
    appLabel: (String) -> String?,
    index: Int,
    count: Int,
) {
    if (activity.toolName == com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames.SUBAGENT) {
        SubagentActivityCard(activity = activity)
        return
    }
    val failed = activity.state == AiToolState.FAILED
    val running = activity.success == null
    val nodeState = traceNodeState(running = running, failed = failed)
    val textTone = traceTextTone(nodeState)
    val title = remember(activity.toolName, activity.argsPreview, appLabel) {
        AiToolTraceFormatter.rowTitle(
            toolName = activity.toolName,
            argumentsJson = activity.argsPreview,
            appLabel = appLabel,
        )
    }
    val subtitle = toolSubtitle(activity = activity, appLabel = appLabel)
    TraceTimelineRow(
        index = index,
        count = count,
        state = nodeState,
        iconRes = AiToolDisplay.icon(activity.toolName),
        title = {
            AppText(
                text = ToolAnswerLabels.render(title),
                level = AppTextLevel.CAPTION,
                color = rowTextColor(tone = textTone, fallback = AppColors.onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        details = {
            if (!subtitle.isNullOrBlank()) {
                AppText(
                    text = ToolAnswerLabels.render(subtitle),
                    level = AppTextLevel.LABEL,
                    color = rowTextColor(
                        tone = textTone,
                        fallback = AppColors.onSurfaceVariantSummary,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    )
}

/**
 * 工具行副标题。
 *
 * @param activity 工具活动
 * @param appLabel 应用名解析器
 * @return 副标题，没有可展示结论时为 null
 * @author Joker.X
 */
@Composable
private fun toolSubtitle(activity: AiToolActivity, appLabel: (String) -> String?): String? {
    val summary = if (activity.success == null) {
        AiToolTraceFormatter.argumentSummary(
            toolName = activity.toolName,
            argumentsJson = activity.argsPreview,
            appLabel = appLabel,
        )
    } else {
        AiToolTraceFormatter.resultSummary(
            toolName = activity.toolName,
            argumentsJson = activity.argsPreview,
            resultJson = activity.rawResult.ifBlank { activity.summary },
            success = activity.success,
            elapsedMs = activity.elapsedMs,
            appLabel = appLabel,
        )
    }
    // 没有摘要时也保持一行副标题，给出进行 / 完成状态。
    return summary ?: when {
        activity.success == null -> stringResource(ImplRes.string.ai_chat_trace_step_running)
        activity.state == AiToolState.FAILED -> stringResource(ImplRes.string.ai_chat_trace_step_unfinished)
        else -> stringResource(ImplRes.string.ai_chat_trace_step_finished)
    }
}

/**
 * 行内文本颜色。
 *
 * @param tone 文本配色角色
 * @param fallback 正常态颜色
 * @return 颜色
 * @author Joker.X
 */
@Composable
private fun rowTextColor(tone: TraceTextTone, fallback: androidx.compose.ui.graphics.Color) =
    if (tone == TraceTextTone.ERROR) AppColors.error else fallback

/**
 * 思考状态标题。
 *
 * @param entry 思考条目
 * @return 标题文本
 * @author Joker.X
 */
@Composable
private fun thinkingTitle(entry: AiThinkingEntry): String {
    if (entry.streaming) return stringResource(ImplRes.string.ai_chat_thinking_in_progress)
    val duration = AiTraceFieldFormatter.formatDuration(entry.elapsedMs)
        ?: return stringResource(ImplRes.string.ai_chat_thinking_entry_done)
    return stringResource(ImplRes.string.ai_chat_trace_step_done_duration, duration)
}

/**
 * 为思考条目保留流式解析会话。
 *
 * @param entry 思考条目
 * @return 流式状态，条目未流式输出时为 null
 * @author Joker.X
 */
@Composable
private fun rememberStreamingMarkdown(entry: AiThinkingEntry): StreamingMarkdownState? {
    if (!entry.streaming) return null
    return remember(entry.key) { StreamingMarkdownState() }
}
