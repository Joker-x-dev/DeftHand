package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.impl.model.AiAssistantBody
import com.joker.defthand.feature.ai.impl.model.AiAssistantPhase
import com.joker.defthand.feature.ai.impl.model.AiAssistantStatus
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiRunStats
import com.joker.defthand.feature.ai.impl.model.AiThinkingBlock
import com.joker.defthand.feature.ai.impl.model.AiThinkingEntry
import com.joker.defthand.feature.ai.impl.model.AiToolActivity
import com.joker.defthand.feature.ai.impl.model.AiToolState
import com.joker.defthand.feature.ai.impl.model.AiToolSummary
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 对话消息的静态预览数据。
 *
 * 覆盖仅有正文、有思考无工具、有工具、思考中与失败五类气泡状态，供页面和组件预览共用。
 *
 * @author Joker.X
 */
internal object AiChatPreviewData {

    /** 仅正文的助手消息。 */
    val bodyOnly: AiChatEntry.Assistant = assistant(
        id = "body",
        text = "已打开计算器并输入 10086，输入框显示 10,086。",
        phase = AiAssistantPhase.COMPLETED,
    )

    /** 有思考无工具的助手消息。 */
    val thinkingOnly: AiChatEntry.Assistant = assistant(
        id = "thinking",
        text = "输入框里已有 515÷2，需要先点清除，再依次输入目标数字。",
        thinking = "先读取输入框内容，再把旧表达式清空。\n\n最后逐位输入新数字，避免输入框里的旧内容被追加。",
        phase = AiAssistantPhase.COMPLETED,
    )

    /** 有思考与工具详情的助手消息。 */
    val withTools: AiChatEntry.Assistant = assistant(
        id = "tools",
        text = "已在计算器中输入 10086，并确认结果页显示正确。",
        thinking = "搜索入口在右上角，进入后需要先点击输入框再输入关键词。",
        tools = listOf(
            tool("tap", "tap", "已点击输入框", AiToolState.SUCCEEDED),
            tool("type", "type_text", "已输入 10086", AiToolState.SUCCEEDED),
            tool("verify", "observe_screen", "输入框显示 10,086", AiToolState.SUCCEEDED),
        ),
        phase = AiAssistantPhase.COMPLETED,
    )

    /** 思考中的助手消息。 */
    val thinkingRunning: AiChatEntry.Assistant = assistant(
        id = "running",
        text = "",
        thinking = "先确认当前页面是否已经打开目标应用。",
        tools = listOf(
            tool("observe", "observe_screen", "", AiToolState.RUNNING),
        ),
        phase = AiAssistantPhase.THINKING,
        thinkingStreaming = true,
        streaming = true,
    )

    /** 失败的助手消息。 */
    val failed: AiChatEntry.Assistant = assistant(
        id = "failed",
        text = "",
        thinking = "搜索按钮没有出现在预期位置，页面结构可能已经变化。",
        tools = listOf(
            tool("click", "tap_element", "未找到搜索结果入口", AiToolState.FAILED),
        ),
        phase = AiAssistantPhase.FAILED,
        error = "页面结构发生变化，未能找到搜索入口。",
    )

    /** 预览用用户消息。 */
    val user: AiChatEntry.User = AiChatEntry.User(
        key = "preview-user",
        text = "打开计算器输入 10086",
    )

    /** 预览用对话消息列表。 */
    val entries: List<AiChatEntry> = listOf(
        user,
        withTools,
        AiChatEntry.Assistant(
            key = "preview-answer",
            body = AiAssistantBody(
                text = "已完成输入，需要继续计算的话跟我说一声。",
                streaming = false,
                failed = false,
            ),
            thinking = null,
            tools = emptyList(),
            toolSummary = null,
            status = AiAssistantStatus(
                phase = AiAssistantPhase.COMPLETED,
            ),
        ),
    )

    /** 预览用失败对话消息列表。 */
    val failedEntries: List<AiChatEntry> = listOf(
        user,
        failed,
    )

    /** 预览用组件状态列表。 */
    val componentEntries: List<AiChatEntry.Assistant> = listOf(
        bodyOnly,
        thinkingOnly,
        withTools,
        thinkingRunning,
        failed,
    )

    /**
     * 构造助手消息。
     *
     * @param id 消息标识
     * @param text 正文
     * @param thinking 思考正文
     * @param tools 工具活动
     * @param phase 回复阶段
     * @param thinkingStreaming 思考是否流式输出
     * @param streaming 正文是否流式输出
     * @param error 失败说明
     * @return 助手消息
     * @author Joker.X
     */
    private fun assistant(
        id: String,
        text: String,
        thinking: String? = null,
        tools: List<AiToolActivity> = emptyList(),
        phase: AiAssistantPhase,
        thinkingStreaming: Boolean = false,
        streaming: Boolean = false,
        error: String? = null,
    ): AiChatEntry.Assistant {
        val completed = tools.count { tool ->
            tool.state == AiToolState.SUCCEEDED || tool.state == AiToolState.FAILED
        }
        // 预览里用空行切分思考段落，逐段生成可独立展开的条目。
        val thinkingSegments = thinking
            ?.split("\n\n")
            ?.filter { segment -> segment.isNotBlank() }
            .orEmpty()
        val thinkingEntries = thinkingSegments.mapIndexed { index, segment ->
            AiThinkingEntry(
                key = "preview-" + id + "-thinking-" + index,
                index = index,
                text = segment,
                streaming = thinkingStreaming,
                elapsedMs = if (thinkingStreaming) null else 1_200L + index * 900L,
            )
        }
        return AiChatEntry.Assistant(
            key = "preview-" + id,
            body = AiAssistantBody(
                text = text,
                streaming = streaming,
                failed = phase == AiAssistantPhase.FAILED,
            ),
            thinking = thinkingEntries.takeIf { list -> list.isNotEmpty() }?.let { list ->
                AiThinkingBlock(
                    key = "preview-" + id + "-thinking",
                    streaming = thinkingStreaming,
                    count = list.size,
                )
            },
            thinkingEntries = thinkingEntries,
            tools = tools,
            toolSummary = tools.takeIf { it.isNotEmpty() }?.let { list ->
                AiToolSummary(
                    key = "preview-" + id + "-tools",
                    total = list.size,
                    succeeded = list.count { tool -> tool.state == AiToolState.SUCCEEDED },
                    failed = list.count { tool -> tool.state == AiToolState.FAILED },
                    running = list.count { tool -> tool.state == AiToolState.RUNNING },
                    waitingApproval = list.count { tool -> tool.state == AiToolState.WAITING_APPROVAL },
                    inputTokens = 12_400,
                    outputTokens = 680,
                    cachedTokens = 8_200,
                    modelMs = 7_800L,
                    toolMs = 1_200L,
                )
            },
            status = AiAssistantStatus(
                phase = phase,
                toolCount = tools.size,
                completedToolCount = completed,
                runningToolCount = tools.count { tool -> tool.isRunning },
            ),
            stats = if (tools.isNotEmpty()) {
                AiRunStats(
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
            } else {
                null
            },
            error = error,
        )
    }

    /**
     * 构造工具活动。
     *
     * @param id 活动标识
     * @param name 工具名
     * @param summary 结果摘要
     * @param state 执行状态
     * @return 工具活动
     * @author Joker.X
     */
    private fun tool(
        id: String,
        name: String,
        summary: String,
        state: AiToolState,
    ): AiToolActivity = AiToolActivity(
        key = "preview-tool-" + id,
        toolName = name,
        summary = summary,
        state = state,
    )
}
