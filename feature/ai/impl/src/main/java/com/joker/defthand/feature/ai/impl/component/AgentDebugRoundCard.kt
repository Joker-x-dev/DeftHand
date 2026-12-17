package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupHeader
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.tag.AppTagTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugFormatter
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugMessageInfo
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugRequestInfo
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugResponseInfo
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugRound
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugToolCallInfo
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugToolInfo
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugTrace
import com.joker.defthand.feature.ai.impl.runtime.debug.ROLE_ASSISTANT
import com.joker.defthand.feature.ai.impl.runtime.debug.ROLE_SYSTEM
import com.joker.defthand.feature.ai.impl.runtime.debug.ROLE_TOOL
import com.joker.defthand.feature.ai.impl.runtime.debug.ROLE_USER

/**
 * 单轮运行调试卡。
 *
 * 把一个轮次内的请求参数、系统提示词、上下文消息、工具声明、模型响应与工具记录归入同一条目，
 * 各区块按需展开；区块标题始终展示条目数量与摘要，便于快速定位本轮上下文。
 *
 * @param round 轮次调试视图
 * @author Joker.X
 */
@Composable
internal fun AgentDebugRoundCard(round: AgentDebugRound) {
    val request = round.request
    val response = round.response
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(SpacePaddingLarge),
    ) {
        AgentDebugRoundHeader(round = round, request = request, response = response)
        if (request == null && response == null && round.records.isEmpty()) {
            SpaceVerticalSmall()
            AppText(
                text = stringResource(AiImplRes.string.ai_debug_round_empty),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
            )
            return@AppCard
        }
        SpaceVerticalSmall()
        AgentDebugSection(
            sectionKey = round.key + "-request-params",
            title = stringResource(AiImplRes.string.ai_debug_request_params),
            summary = request?.let { info ->
                listOf(info.providerName.ifBlank { info.providerType }, info.model.ifBlank { info.modelDisplayName })
                    .filter { value -> value.isNotBlank() }
                    .joinToString(" · ")
            }.orEmpty().ifBlank { stringResource(AiImplRes.string.ai_debug_round_request_empty) },
        ) {
            if (request == null) {
                AgentDebugHint(stringResource(AiImplRes.string.ai_debug_round_request_empty))
            } else {
                AgentDebugRequestParams(request)
            }
        }
        SpaceVerticalXSmall()
        AgentDebugSection(
            sectionKey = round.key + "-system",
            title = stringResource(AiImplRes.string.ai_debug_system_prompt, systemPromptCount(request)),
            summary = systemPromptSummary(request),
            enabled = request != null,
        ) {
            AgentDebugSystemPrompts(request)
        }
        SpaceVerticalXSmall()
        AgentDebugSection(
            sectionKey = round.key + "-messages",
            title = stringResource(AiImplRes.string.ai_debug_context_messages, request?.conversationMessages?.size ?: 0),
            summary = messageRolesSummary(request),
            enabled = request != null && request.conversationMessages.isNotEmpty(),
        ) {
            request?.conversationMessages?.forEachIndexed { index, message ->
                if (index > 0) SpaceVerticalXSmall()
                AgentDebugMessageRow(
                    message = message,
                    index = index + 1,
                    stateKey = round.key + "-message-" + index,
                )
            }
        }
        SpaceVerticalXSmall()
        AgentDebugSection(
            sectionKey = round.key + "-tools",
            title = stringResource(AiImplRes.string.ai_debug_tool_declarations, request?.tools?.size ?: 0),
            summary = request?.tools?.takeIf { tools -> tools.isNotEmpty() }
                ?.take(3)
                ?.joinToString(" · ") { tool -> tool.name }
                .orEmpty(),
            enabled = request != null && request.tools.isNotEmpty(),
        ) {
            val tools = request?.tools.orEmpty()
            if (tools.isEmpty()) {
                AgentDebugHint(stringResource(AiImplRes.string.ai_debug_tool_declarations_empty))
            } else {
                tools.forEachIndexed { index, tool ->
                    if (index > 0) SpaceVerticalXSmall()
                    AgentDebugToolRow(
                        tool = tool,
                        index = index + 1,
                        stateKey = round.key + "-tool-" + index,
                    )
                }
            }
        }
        SpaceVerticalXSmall()
        AgentDebugSection(
            sectionKey = round.key + "-response",
            title = stringResource(AiImplRes.string.ai_debug_round_response),
            summary = response?.let { info ->
                listOf(info.stopReason, info.assistant?.let { message -> messagePreview(message) }.orEmpty())
                    .filter { value -> value.isNotBlank() }
                    .joinToString(" · ")
            }.orEmpty().ifBlank { stringResource(AiImplRes.string.ai_debug_round_response_empty) },
            enabled = response != null,
        ) {
            if (response == null) {
                AgentDebugHint(stringResource(AiImplRes.string.ai_debug_round_response_empty))
            } else {
                AgentDebugResponse(response)
            }
        }
        if (round.toolRecords.isNotEmpty()) {
            SpaceVerticalXSmall()
            AgentDebugSection(
                sectionKey = round.key + "-tool-records",
                title = stringResource(AiImplRes.string.ai_debug_tool_records, round.toolRecords.size),
                summary = round.toolRecords.take(2).joinToString(" · ") { record -> record.title },
            ) {
                round.toolRecords.forEachIndexed { index, record ->
                    if (index > 0) SpaceVerticalXSmall()
                    AgentDebugRecordBlock(
                        record = record,
                        stateKey = round.key + "-tool-record-" + record.sequence,
                    )
                }
            }
        }
        if (round.errorRecords.isNotEmpty()) {
            SpaceVerticalXSmall()
            AgentDebugSection(
                sectionKey = round.key + "-errors",
                title = stringResource(AiImplRes.string.ai_debug_error_records, round.errorRecords.size),
                summary = round.errorRecords.take(2).joinToString(" · ") { record -> record.title },
            ) {
                round.errorRecords.forEachIndexed { index, record ->
                    if (index > 0) SpaceVerticalXSmall()
                    AgentDebugRecordBlock(
                        record = record,
                        stateKey = round.key + "-error-record-" + record.sequence,
                    )
                }
            }
        }
        if (round.engineRecords.isNotEmpty()) {
            SpaceVerticalXSmall()
            AgentDebugSection(
                sectionKey = round.key + "-engine",
                title = stringResource(AiImplRes.string.ai_debug_engine_records, round.engineRecords.size),
                summary = round.engineRecords.take(2).joinToString(" · ") { record -> record.title },
            ) {
                round.engineRecords.forEachIndexed { index, record ->
                    if (index > 0) SpaceVerticalXSmall()
                    AgentDebugRecordBlock(
                        record = record,
                        stateKey = round.key + "-engine-record-" + record.sequence,
                    )
                }
            }
        }
        if (round.requestRaw.isNotBlank()) {
            SpaceVerticalXSmall()
            AgentDebugSection(
                sectionKey = round.key + "-raw-request",
                title = stringResource(AiImplRes.string.ai_debug_raw_request),
                summary = AgentDebugFormatter.formatCharCount(round.requestRaw.length),
            ) {
                AppText(
                    text = AgentDebugFormatter.formatPayload(round.requestRaw),
                    level = AppTextLevel.CAPTION,
                )
            }
        }
        if (round.responseRaw.isNotBlank()) {
            SpaceVerticalXSmall()
            AgentDebugSection(
                sectionKey = round.key + "-raw-response",
                title = stringResource(AiImplRes.string.ai_debug_raw_response),
                summary = AgentDebugFormatter.formatCharCount(round.responseRaw.length),
            ) {
                AppText(
                    text = AgentDebugFormatter.formatPayload(round.responseRaw),
                    level = AppTextLevel.CAPTION,
                )
            }
        }
    }
}

/**
 * 轮次卡片头部。
 *
 * @param round 轮次调试视图
 * @param request 请求视图
 * @param response 响应视图
 * @author Joker.X
 */
@Composable
private fun AgentDebugRoundHeader(
    round: AgentDebugRound,
    request: AgentDebugRequestInfo?,
    response: AgentDebugResponseInfo?,
) {
    AppRow(
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppTag(
            text = if (round.round > 0) {
                stringResource(AiImplRes.string.ai_debug_round_title, round.round)
            } else {
                stringResource(AiImplRes.string.ai_debug_round_unknown)
            },
            tone = AppTagTone.PRIMARY,
        )
        request?.purpose?.takeIf { purpose -> purpose.isNotBlank() }?.let { purpose ->
            AppTag(text = purpose, tone = AppTagTone.NEUTRAL)
        }
        response?.stopReason?.takeIf { reason -> reason.isNotBlank() }?.let { reason ->
            AppTag(text = reason, tone = stopReasonTone(reason))
        }
        if (round.errorRecords.isNotEmpty()) {
            AppTag(text = stringResource(AiImplRes.string.ai_debug_round_failed), tone = AppTagTone.DANGER)
        }
    }
    val requestInfo = request?.let { info ->
        listOf(
            info.model.ifBlank { info.modelDisplayName },
            stringResource(AiImplRes.string.ai_debug_round_message_count, info.messages.size),
            stringResource(AiImplRes.string.ai_debug_round_tool_count, info.tools.size),
        ).filter { value -> value.isNotBlank() }.joinToString(" · ")
    }.orEmpty()
    if (requestInfo.isNotBlank()) {
        SpaceVerticalXSmall()
        AppText(
            text = requestInfo,
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceVariantSummary,
        )
    }
    round.records.firstOrNull()?.let { record ->
        SpaceVerticalXSmall()
        AppText(
            text = AgentDebugFormatter.formatClock(record.timestamp),
            level = AppTextLevel.CAPTION,
            color = AppColors.onSurfaceVariantSummary,
        )
    }
}

/**
 * 可展开的调试区块。
 *
 * @param sectionKey 保存展开状态使用的稳定键
 * @param title 区块标题
 * @param summary 区块摘要
 * @param enabled 是否可展开
 * @param content 区块内容
 * @author Joker.X
 */
@Composable
internal fun AgentDebugSection(
    sectionKey: String,
    title: String,
    summary: String = "",
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable(sectionKey) { mutableStateOf(false) }
    AppExpandableGroupHeader(
        title = title,
        summary = summary.takeIf { text -> text.isNotBlank() },
        expanded = expanded,
        onExpandedChange = { value -> expanded = value },
        enabled = enabled,
        arrowColor = AppColors.onSurfaceVariantActions,
    )
    AppExpandableGroupContent(expanded = expanded && enabled) {
        content()
    }
}

/**
 * 请求参数区块。
 *
 * @param request 请求视图
 * @author Joker.X
 */
@Composable
private fun AgentDebugRequestParams(request: AgentDebugRequestInfo) {
    val rows = buildList {
        add(stringResource(AiImplRes.string.ai_debug_request_purpose) to request.purpose)
        add(stringResource(AiImplRes.string.ai_debug_provider) to request.providerName)
        add(stringResource(AiImplRes.string.ai_debug_provider_id) to request.providerId)
        add(stringResource(AiImplRes.string.ai_debug_provider_type) to request.providerType)
        add(stringResource(AiImplRes.string.ai_debug_base_url) to request.baseUrl)
        add(
            stringResource(AiImplRes.string.ai_debug_model) to
                request.model + if (request.modelDisplayName.isNotBlank() && request.modelDisplayName != request.model) {
                    "（" + request.modelDisplayName + "）"
                } else {
                    ""
                },
        )
        add(stringResource(AiImplRes.string.ai_debug_context_window) to request.contextWindow.toString())
        add(
            stringResource(AiImplRes.string.ai_debug_api_key) to stringResource(
                if (request.hasApiKey) AiImplRes.string.ai_debug_api_key_set else AiImplRes.string.ai_debug_api_key_empty,
            ),
        )
        add(stringResource(AiImplRes.string.ai_debug_thinking) to enabledLabel(request.thinkingEnabled))
        add(stringResource(AiImplRes.string.ai_debug_reasoning_effort) to request.reasoningEffort)
        add(stringResource(AiImplRes.string.ai_debug_auto_compaction) to enabledLabel(request.autoCompactionEnabled))
        add(stringResource(AiImplRes.string.ai_debug_terminal_tools) to enabledLabel(request.terminalTools))
        add(stringResource(AiImplRes.string.ai_debug_browser_tools) to enabledLabel(request.browserTools))
        add(stringResource(AiImplRes.string.ai_debug_device_direct_tools) to enabledLabel(request.deviceDirectTools))
        add(
            stringResource(AiImplRes.string.ai_debug_device_sensitive_read_tools) to
                enabledLabel(request.deviceSensitiveReadTools),
        )
        add(
            stringResource(AiImplRes.string.ai_debug_device_sensitive_action_tools) to
                enabledLabel(request.deviceSensitiveActionTools),
        )
        add(
            stringResource(AiImplRes.string.ai_debug_hosted_web_search) to
                enabledLabel(request.hostedWebSearchEnabled),
        )
        add(
            stringResource(AiImplRes.string.ai_debug_custom_headers) to
                request.customHeaderCount.toString(),
        )
        add(
            stringResource(AiImplRes.string.ai_debug_custom_body) to
                request.customBodyCount.toString(),
        )
        add(stringResource(AiImplRes.string.ai_debug_extra_body) to request.extraBodyJson)
    }
    rows.filter { row -> row.second.isNotBlank() }.forEachIndexed { index, row ->
        if (index > 0) SpaceVerticalXSmall()
        AgentDebugField(label = row.first, value = row.second)
    }
}

/**
 * 系统提示词区块。
 *
 * @param request 请求视图
 * @author Joker.X
 */
@Composable
private fun AgentDebugSystemPrompts(request: AgentDebugRequestInfo?) {
    val systemMessages = request?.systemMessages.orEmpty()
    // 自定义系统提示词已作为系统消息进入请求时不再重复展示
    val standalone = request?.systemPrompt.takeIf { prompt ->
        !prompt.isNullOrBlank() && systemMessages.none { message -> message.content == prompt }
    }
    if (systemMessages.isEmpty() && standalone == null) {
        AgentDebugHint(stringResource(AiImplRes.string.ai_debug_system_prompt_empty))
        return
    }
    systemMessages.forEachIndexed { index, message ->
        if (index > 0) SpaceVerticalSmall()
        AgentDebugLabeledBlock(
            label = stringResource(AiImplRes.string.ai_debug_system_message_title, index + 1, message.content.length),
            text = message.content.ifBlank { stringResource(AiImplRes.string.ai_debug_message_empty) },
            level = AppTextLevel.CAPTION,
        )
    }
    if (standalone != null) {
        if (systemMessages.isNotEmpty()) SpaceVerticalSmall()
        AgentDebugLabeledBlock(
            label = stringResource(AiImplRes.string.ai_debug_system_prompt_custom),
            text = standalone,
            level = AppTextLevel.CAPTION,
        )
    }
}

/**
 * 单条上下文消息。
 *
 * @param message 消息视图
 * @param index 消息序号，从 1 开始
 * @param stateKey 保存展开状态使用的稳定键
 * @author Joker.X
 */
@Composable
private fun AgentDebugMessageRow(
    message: AgentDebugMessageInfo,
    index: Int,
    stateKey: String,
) {
    var expanded by rememberSaveable(stateKey) { mutableStateOf(false) }
    AppExpandableGroupHeader(
        title = stringResource(
            AiImplRes.string.ai_debug_context_message_title,
            index,
            AgentDebugRoleLabels.label(message.role),
        ),
        summary = messagePreview(message),
        expanded = expanded,
        onExpandedChange = { value -> expanded = value },
        arrowColor = AppColors.onSurfaceVariantActions,
    )
    AppExpandableGroupContent(expanded = expanded) {
        if (message.content.isNotBlank()) {
            AgentDebugLabeledBlock(
                label = stringResource(AiImplRes.string.ai_debug_content),
                text = message.content,
                level = AppTextLevel.CAPTION,
            )
        } else {
            AgentDebugHint(stringResource(AiImplRes.string.ai_debug_message_empty))
        }
        if (message.reasoningContent.isNotBlank()) {
            SpaceVerticalXSmall()
            AgentDebugLabeledBlock(
                label = stringResource(AiImplRes.string.ai_debug_reasoning),
                text = message.reasoningContent,
                level = AppTextLevel.CAPTION,
            )
        }
        if (message.contentJson.isNotBlank()) {
            SpaceVerticalXSmall()
            AgentDebugLabeledBlock(
                label = stringResource(AiImplRes.string.ai_debug_content_json),
                text = AgentDebugFormatter.formatJson(message.contentJson),
                level = AppTextLevel.CAPTION,
            )
        }
        if (message.toolCallId.isNotBlank()) {
            SpaceVerticalXSmall()
            AgentDebugField(
                label = stringResource(AiImplRes.string.ai_debug_tool_call_id),
                value = message.toolCallId,
            )
        }
        if (message.toolCalls.isNotEmpty()) {
            SpaceVerticalXSmall()
            AgentDebugToolCalls(message.toolCalls)
        }
    }
}

/**
 * 工具调用列表。
 *
 * @param calls 工具调用视图列表
 * @author Joker.X
 */
@Composable
private fun AgentDebugToolCalls(calls: List<AgentDebugToolCallInfo>) {
    AppText(
        text = stringResource(AiImplRes.string.ai_debug_tool_calls, calls.size),
        level = AppTextLevel.LABEL,
        color = AppColors.onSurfaceVariantSummary,
    )
    calls.forEachIndexed { index, call ->
        SpaceVerticalXSmall()
        AgentDebugLabeledBlock(
            label = call.name.ifBlank { stringResource(AiImplRes.string.ai_debug_unknown_tool) } +
                if (call.id.isNotBlank()) " · " + call.id else "",
            text = call.arguments.takeIf { value -> value.isNotBlank() }?.let(AgentDebugFormatter::formatJson)
                ?: stringResource(AiImplRes.string.ai_debug_message_empty),
            level = AppTextLevel.CAPTION,
        )
    }
}

/**
 * 单条工具声明。
 *
 * @param tool 工具声明视图
 * @param index 工具序号，从 1 开始
 * @param stateKey 保存展开状态使用的稳定键
 * @author Joker.X
 */
@Composable
private fun AgentDebugToolRow(
    tool: AgentDebugToolInfo,
    index: Int,
    stateKey: String,
) {
    var expanded by rememberSaveable(stateKey) { mutableStateOf(false) }
    AppExpandableGroupHeader(
        title = tool.name.ifBlank { stringResource(AiImplRes.string.ai_debug_unknown_tool) },
        summary = tool.description.lineSequence().firstOrNull()?.trim().orEmpty()
            .ifBlank { stringResource(AiImplRes.string.ai_debug_tool_description_empty) },
        expanded = expanded,
        onExpandedChange = { value -> expanded = value },
        arrowColor = AppColors.onSurfaceVariantActions,
    )
    AppExpandableGroupContent(expanded = expanded) {
        AgentDebugLabeledBlock(
            label = stringResource(AiImplRes.string.ai_debug_tool_description),
            text = tool.description.ifBlank { stringResource(AiImplRes.string.ai_debug_tool_description_empty) },
            level = AppTextLevel.CAPTION,
        )
        if (tool.parametersJson.isNotBlank()) {
            SpaceVerticalXSmall()
            AgentDebugLabeledBlock(
                label = stringResource(AiImplRes.string.ai_debug_tool_parameters),
                text = AgentDebugFormatter.formatJson(tool.parametersJson),
                level = AppTextLevel.CAPTION,
            )
        }
        SpaceVerticalXSmall()
        AgentDebugLabeledBlock(
            label = stringResource(AiImplRes.string.ai_debug_tool_schema),
            text = AgentDebugFormatter.formatJson(tool.schemaJson),
            level = AppTextLevel.CAPTION,
        )
    }
}

/**
 * 模型响应区块。
 *
 * @param response 响应视图
 * @author Joker.X
 */
@Composable
private fun AgentDebugResponse(response: AgentDebugResponseInfo) {
    AppRow(
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (response.model.isNotBlank()) {
            AppTag(text = response.model, tone = AppTagTone.NEUTRAL)
        }
        if (response.providerType.isNotBlank()) {
            AppTag(text = response.providerType, tone = AppTagTone.NEUTRAL)
        }
        if (response.stopReason.isNotBlank()) {
            AppTag(text = response.stopReason, tone = stopReasonTone(response.stopReason))
        }
    }
    val assistant = response.assistant
    if (assistant == null) {
        SpaceVerticalXSmall()
        AgentDebugHint(stringResource(AiImplRes.string.ai_debug_round_response_empty))
        return
    }
    agentAssistantBody(assistant)
}

/**
 * 助手消息正文、思考与工具调用。
 *
 * @param message 助手消息视图
 * @author Joker.X
 */
@Composable
private fun agentAssistantBody(message: AgentDebugMessageInfo) {
    if (message.content.isNotBlank()) {
        SpaceVerticalXSmall()
        AgentDebugLabeledBlock(
            label = stringResource(AiImplRes.string.ai_debug_content),
            text = message.content,
            level = AppTextLevel.CAPTION,
        )
    } else {
        SpaceVerticalXSmall()
        AgentDebugHint(stringResource(AiImplRes.string.ai_debug_response_content_empty))
    }
    if (message.reasoningContent.isNotBlank()) {
        SpaceVerticalXSmall()
        AgentDebugLabeledBlock(
            label = stringResource(AiImplRes.string.ai_debug_reasoning),
            text = message.reasoningContent,
            level = AppTextLevel.CAPTION,
        )
    }
    if (message.toolCalls.isNotEmpty()) {
        SpaceVerticalXSmall()
        AgentDebugToolCalls(message.toolCalls)
    }
}

/**
 * 单条运行记录块。
 *
 * @param record 调试记录
 * @param stateKey 保存展开状态使用的稳定键
 * @author Joker.X
 */
@Composable
private fun AgentDebugRecordBlock(
    record: AgentDebugTrace.Record,
    stateKey: String,
) {
    var expanded by rememberSaveable(stateKey) { mutableStateOf(false) }
    AppExpandableGroupHeader(
        title = record.title,
        summary = AgentDebugFormatter.formatClock(record.timestamp),
        expanded = expanded,
        onExpandedChange = { value -> expanded = value },
        arrowColor = AppColors.onSurfaceVariantActions,
    )
    AppExpandableGroupContent(expanded = expanded) {
        AppText(
            text = AgentDebugFormatter.formatJson(record.detail),
            level = AppTextLevel.CAPTION,
        )
    }
}

/**
 * 带标签的文本块。
 *
 * @param label 标签文本
 * @param text 文本内容
 * @param level 文本层级
 * @author Joker.X
 */
@Composable
internal fun AgentDebugLabeledBlock(
    label: String,
    text: String,
    level: AppTextLevel,
) {
    AppText(
        text = label,
        level = AppTextLevel.LABEL,
        color = AppColors.onSurfaceVariantSummary,
    )
    SpaceVerticalXSmall()
    AppText(text = text, level = level)
}

/**
 * 调试提示文本。
 *
 * @param text 提示文本
 * @author Joker.X
 */
@Composable
internal fun AgentDebugHint(text: String) {
    AppText(
        text = text,
        level = AppTextLevel.CAPTION,
        color = AppColors.onSurfaceVariantSummary,
    )
}

/**
 * 调试字段行。
 *
 * @param label 字段名
 * @param value 字段值
 * @author Joker.X
 */
@Composable
internal fun AgentDebugField(label: String, value: String) {
    AppText(
        text = label,
        level = AppTextLevel.LABEL,
        color = AppColors.onSurfaceVariantSummary,
    )
    AppText(text = value, level = AppTextLevel.CAPTION)
}

/**
 * 系统提示词条目数量。
 *
 * @param request 请求视图
 * @return 系统消息数量，独立自定义提示词另计一条
 * @author Joker.X
 */
private fun systemPromptCount(request: AgentDebugRequestInfo?): Int {
    if (request == null) return 0
    val messages = request.systemMessages
    val standalone = request.systemPrompt.isNotBlank() &&
        messages.none { message -> message.content == request.systemPrompt }
    return messages.size + if (standalone) 1 else 0
}

/**
 * 系统提示词摘要。
 *
 * @param request 请求视图
 * @return 摘要文本
 * @author Joker.X
 */
@Composable
private fun systemPromptSummary(request: AgentDebugRequestInfo?): String {
    val count = systemPromptCount(request)
    if (count == 0) return stringResource(AiImplRes.string.ai_debug_system_prompt_empty)
    val info = request ?: return ""
    val chars = info.systemMessages.sumOf { message -> message.content.length } +
        info.systemPrompt.takeIf { prompt ->
            prompt.isNotBlank() && info.systemMessages.none { message -> message.content == prompt }
        }?.length.orZero()
    return stringResource(AiImplRes.string.ai_debug_system_prompt_summary, chars)
}

/**
 * 空值取零辅助。
 *
 * @return 非空整数，空时为 0
 * @author Joker.X
 */
private fun Int?.orZero(): Int = this ?: 0

/**
 * 消息内容预览。
 *
 * @param message 消息视图
 * @return 单行摘要
 * @author Joker.X
 */
private fun messagePreview(message: AgentDebugMessageInfo): String {
    val content = message.content.lineSequence()
        .map { line -> line.trim() }
        .firstOrNull { line -> line.isNotEmpty() }
        .orEmpty()
    val calls = message.toolCalls.joinToString(separator = ", ") { call -> call.name }
    return when {
        calls.isNotBlank() -> calls + if (content.isNotBlank()) " · " + content.take(PREVIEW_CHARS) else ""
        content.isNotBlank() -> content.take(PREVIEW_CHARS)
        message.reasoningContent.isNotBlank() -> message.reasoningContent.trim().take(PREVIEW_CHARS)
        else -> ""
    }
}

/**
 * 布尔开关显示文本。
 *
 * @param enabled 是否启用
 * @return 启用或关闭
 * @author Joker.X
 */
@Composable
private fun enabledLabel(enabled: Boolean): String = stringResource(
    if (enabled) AiImplRes.string.ai_debug_enabled else AiImplRes.string.ai_debug_disabled,
)

/**
 * 上下文消息角色摘要。
 *
 * @param request 请求视图
 * @return 角色分布摘要
 * @author Joker.X
 */
@Composable
private fun messageRolesSummary(request: AgentDebugRequestInfo?): String {
    val messages = request?.conversationMessages.orEmpty()
    if (messages.isEmpty()) return ""
    val parts = mutableListOf<String>()
    messages.groupBy { message -> message.role }.forEach { (role, group) ->
        parts += AgentDebugRoleLabels.label(role) + " × " + group.size
    }
    return parts.joinToString(separator = " / ")
}

/**
 * 结束原因对应标签色调。
 *
 * @param reason 结束原因
 * @return 标签色调
 * @author Joker.X
 */
private fun stopReasonTone(reason: String): AppTagTone = when (reason.uppercase()) {
    "END_TURN", "STOP" -> AppTagTone.SUCCESS
    "TOOL_USE", "TOOL_CALLS" -> AppTagTone.PRIMARY
    "OUTPUT_LIMIT", "LENGTH", "MAX_TOKENS" -> AppTagTone.WARNING
    "CONTENT_FILTER" -> AppTagTone.DANGER
    else -> AppTagTone.NEUTRAL
}

/** 消息预览最大字符数。 */
private const val PREVIEW_CHARS = 80

/**
 * 协议角色中文名称。
 *
 * @author Joker.X
 */
internal object AgentDebugRoleLabels {

    /**
     * 按角色取值返回中文名称。
     *
     * @param role 协议角色
     * @return 中文名称，未知角色原样返回
     * @author Joker.X
     */
    @Composable
    fun label(role: String): String = when (role) {
        ROLE_SYSTEM -> stringResource(AiImplRes.string.ai_debug_role_system)
        ROLE_USER -> stringResource(AiImplRes.string.ai_debug_role_user)
        ROLE_ASSISTANT -> stringResource(AiImplRes.string.ai_debug_role_assistant)
        ROLE_TOOL -> stringResource(AiImplRes.string.ai_debug_role_tool)
        else -> role
    }
}
