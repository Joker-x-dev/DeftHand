package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentPendingApproval
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunMessage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunSnapshot
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunningTool
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentThinkingTimingSource
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 运行快照到消息模型的转换。
 *
 * 以用户消息划分轮次：同一轮内的助手正文、思考与工具结果合并到一个助手气泡，正文按产生顺序
 * 拼接，思考与工具活动保留完整细节供弹层展示。流式增量只更新当前轮气泡，历史轮次保持完成态。
 *
 * @author Joker.X
 */
internal object AiChatSnapshotMapper {

    /**
     * 转换运行快照。
     *
     * @param snapshot 运行快照
     * @param runToken 运行序号，用于区分连续运行的列表项键
     * @param turnOffset 会话历史已有的用户轮次数，用于把本轮轮次序号换算成会话内序号
     * @param userImages 本轮用户消息携带的图片 data URL
     * @return 消息列表，快照没有消息时为空
     * @author Joker.X
     */
    fun map(
        snapshot: AgentRunSnapshot,
        runToken: Long,
        turnOffset: Int = 0,
        userImages: List<String> = emptyList(),
    ): List<AiChatEntry> {
        if (snapshot.messages.isEmpty()) return emptyList()
        val turns = buildTurns(snapshot.messages)
        // 思考块与工具调用按快照消息顺序编号，界面据此把两类步骤混排回真实发生顺序。
        val orderIndex = buildTraceOrderIndex(snapshot.messages)
        val nextOrder = (orderIndex.values.maxOrNull() ?: -1) + 1
        val lastIndex = turns.lastIndex
        return buildList {
            turns.forEachIndexed { index, turn ->
                val isLast = index == lastIndex
                val keyPrefix = "run-" + runToken + "-turn-" + index
                turn.user?.let { user ->
                    add(
                        AiChatEntry.User(
                            key = keyPrefix + "-user",
                            text = user.text,
                            turnIndex = turnOffset + index,
                            // 一次运行只携带一份图片，只挂到首个用户消息上。
                            images = if (index == 0) userImages else emptyList(),
                        ),
                    )
                }
                val tools = buildTools(
                    turn = turn,
                    snapshot = snapshot,
                    isLast = isLast,
                    keyPrefix = keyPrefix,
                    orderIndex = orderIndex,
                    nextOrder = nextOrder,
                )
                val thinkingEntries = buildThinkingEntries(
                    messages = turn.assistants,
                    keyPrefix = keyPrefix,
                    orderIndex = orderIndex,
                )
                val thinkingText = thinkingEntries.joinToString(separator = "\n\n") { entry -> entry.text }
                val bodyText = turn.assistants
                    .mapNotNull { message -> message.text.takeIf { it.isNotBlank() } }
                    .joinToString(separator = "\n\n")
                val error = snapshot.error?.message?.takeIf { isLast }
                val hasContent = bodyText.isNotBlank() ||
                    thinkingText.isNotBlank() ||
                    tools.isNotEmpty() ||
                    error != null
                // 本次运行最近一轮始终保留助手条目：思考正文尚未到达时界面也要显示「思考中」状态行。
                val traceExpected = isLast
                if (!hasContent && !(traceExpected && snapshot.phase.isActive)) {
                    return@forEachIndexed
                }

                val status = buildStatus(
                    phase = if (isLast) snapshot.phase else AgentRunPhase.COMPLETED,
                    tools = tools,
                    thinkingText = thinkingText,
                    isLast = isLast,
                    traceExpected = traceExpected,
                )
                add(
                    AiChatEntry.Assistant(
                        key = keyPrefix + "-assistant",
                        body = AiAssistantBody(
                            text = bodyText,
                            streaming = turn.assistants.any { message -> message.streaming },
                            failed = isLast && snapshot.phase == AgentRunPhase.FAILED,
                        ),
                        thinking = thinkingEntries.takeIf { list -> list.isNotEmpty() }?.let { list ->
                            AiThinkingBlock(
                                key = keyPrefix + "-thinking",
                                streaming = list.any { entry -> entry.streaming },
                                count = list.size,
                            )
                        },
                        thinkingEntries = thinkingEntries,
                        tools = tools,
                        toolSummary = tools.takeIf { it.isNotEmpty() }?.let { list ->
                            buildToolSummary(
                                key = keyPrefix + "-tools",
                                tools = list,
                                usage = if (isLast) snapshot.usage else AgentRunUsage(),
                            )
                        },
                        status = status,
                        // 统计按轮取本轮各次上报的合并值，连续轮次之间不共用累计用量。
                        stats = turn.assistants.toRunStats(),
                        error = error,
                        turnIndex = turnOffset + index,
                    ),
                )
            }
        }
    }

    /**
     * 把助手消息里的思考块转换为界面条目。
     *
     * 新快照按块拆分；旧快照或未流式下发思考的协议只有合并文本，此时按消息各生成一条，
     * 保证「思考 N 次」与实际可展开条目数量一致。
     *
     * @param messages 本轮助手消息
     * @param keyPrefix 列表键前缀
     * @return 思考条目列表
     * @author Joker.X
     */
    private fun buildThinkingEntries(
        messages: List<AgentRunMessage.Assistant>,
        keyPrefix: String,
        orderIndex: Map<String, Int>,
    ): List<AiThinkingEntry> {
        val entries = mutableListOf<AiThinkingEntry>()
        messages.forEach { message ->
            if (message.thinkingBlocks.isNotEmpty()) {
                message.thinkingBlocks
                    .filter { block -> block.text.isNotBlank() }
                    .forEach { block ->
                        entries += AiThinkingEntry(
                            key = keyPrefix + "-thinking-" + message.round + "-" + block.index,
                            index = entries.size,
                            text = block.text,
                            streaming = message.streaming && block.streaming,
                            elapsedMs = block.elapsedMs,
                            timingSource = block.timingSource.toUiSource(),
                            order = orderIndex["thinking:" + message.round + ":" + block.index] ?: 0,
                        )
                    }
            } else if (message.thinking.isNotBlank()) {
                entries += AiThinkingEntry(
                    key = keyPrefix + "-thinking-" + message.round,
                    index = entries.size,
                    text = message.thinking,
                    streaming = message.streaming,
                    order = orderIndex["thinking:" + message.round] ?: 0,
                )
            }
        }
        return entries
    }

    /**
     * 把运行层的耗时来源转换为界面枚举。
     *
     * @return 界面耗时来源
     * @author Joker.X
     */
    private fun AgentThinkingTimingSource.toUiSource(): AiThinkingTimingSource = when (this) {
        AgentThinkingTimingSource.Provider -> AiThinkingTimingSource.Provider
        AgentThinkingTimingSource.Runtime -> AiThinkingTimingSource.Runtime
    }

    /**
     * 按用户消息划分轮次。
     *
     * @param messages 快照消息
     * @return 轮次列表
     * @author Joker.X
     */
    private fun buildTurns(messages: List<AgentRunMessage>): List<Turn> {
        val turns = mutableListOf<Turn>()
        var current: Turn? = null
        messages.forEach { message ->
            when (message) {
                is AgentRunMessage.User -> {
                    current = Turn(user = message)
                    turns.add(current)
                }

                is AgentRunMessage.Assistant -> {
                    val turn = current ?: Turn(user = null).also {
                        current = it
                        turns.add(it)
                    }
                    turn.assistants.add(message)
                }

                is AgentRunMessage.Tool -> {
                    val turn = current ?: Turn(user = null).also {
                        current = it
                        turns.add(it)
                    }
                    turn.tools.add(message)
                }
            }
        }
        return turns
    }

    /**
     * 汇总一轮内的工具活动。
     *
     * @param turn 轮次
     * @param snapshot 运行快照
     * @param isLast 是否为最近一轮
     * @param keyPrefix 列表键前缀
     * @return 工具活动列表
     * @author Joker.X
     */
    private fun buildTools(
        turn: Turn,
        snapshot: AgentRunSnapshot,
        isLast: Boolean,
        keyPrefix: String,
        orderIndex: Map<String, Int>,
        nextOrder: Int,
    ): List<AiToolActivity> = buildList {
        turn.tools.forEach { tool ->
            add(
                AiToolActivity(
                    key = keyPrefix + "-tool-" + tool.toolCallId,
                    toolName = tool.toolName,
                    summary = tool.summary,
                    state = when (tool.success) {
                        true -> AiToolState.SUCCEEDED
                        false -> AiToolState.FAILED
                        null -> AiToolState.UNKNOWN
                    },
                    command = tool.command,
                    sensitive = tool.sensitive,
                    imageCount = tool.imageCount,
                    imagePath = tool.screenshotPath,
                    // 敏感结果不把原始参数与结果带进界面详情，避免弹层展示密码等明文。
                    argsPreview = if (tool.sensitive) "" else tool.argumentsJson,
                    rawResult = if (tool.sensitive) "" else tool.resultContent,
                    elapsedMs = tool.elapsedMs,
                    order = orderIndex["tool:" + tool.toolCallId] ?: 0,
                ),
            )
        }
        if (!isLast) return@buildList
        val knownIds = turn.tools.mapTo(mutableSetOf()) { tool -> tool.toolCallId }
        var runningOrder = nextOrder
        snapshot.runningTools.forEach { tool ->
            if (knownIds.add(tool.toolCallId)) {
                add(tool.toActivity(keyPrefix, runningOrder++))
            }
        }
        snapshot.pendingApprovals.forEach { approval ->
            if (knownIds.add(approval.toolCallId)) {
                add(approval.toActivity(keyPrefix, runningOrder++))
            }
        }
    }

    /**
     * 计算助手状态。
     *
     * @param phase 运行阶段
     * @param tools 工具活动
     * @param thinkingText 思考正文
     * @param isLast 是否为最近一轮
     * @param traceExpected 是否必须展示思考状态行
     * @return 状态区数据
     * @author Joker.X
     */
    private fun buildStatus(
        phase: AgentRunPhase,
        tools: List<AiToolActivity>,
        thinkingText: String,
        isLast: Boolean,
        traceExpected: Boolean,
    ): AiAssistantStatus {
        val completed = tools.count { tool ->
            tool.state == AiToolState.SUCCEEDED || tool.state == AiToolState.FAILED
        }
        val running = tools.count { tool -> tool.isRunning }
        val assistantPhase = when {
            !isLast -> AiAssistantPhase.COMPLETED
            phase == AgentRunPhase.PAUSED -> AiAssistantPhase.PAUSED
            phase == AgentRunPhase.AWAITING_APPROVAL -> AiAssistantPhase.AWAITING_APPROVAL
            phase == AgentRunPhase.COMPLETED -> AiAssistantPhase.COMPLETED
            phase == AgentRunPhase.FAILED -> AiAssistantPhase.FAILED
            phase == AgentRunPhase.CANCELLED -> AiAssistantPhase.CANCELLED
            phase == AgentRunPhase.IDLE -> AiAssistantPhase.COMPLETED
            tools.any { tool -> tool.state == AiToolState.WAITING_APPROVAL } ->
                AiAssistantPhase.AWAITING_APPROVAL
            running > 0 -> AiAssistantPhase.WORKING
            thinkingText.isNotBlank() -> AiAssistantPhase.THINKING
            else -> AiAssistantPhase.WORKING
        }
        return AiAssistantStatus(
            phase = assistantPhase,
            toolCount = tools.size,
            completedToolCount = completed,
            runningToolCount = running,
            traceExpected = traceExpected,
        )
    }

    /**
     * 构造工具汇总。
     *
     * @param key 汇总稳定键
     * @param tools 工具活动
     * @param usage 运行用量
     * @return 工具汇总
     * @author Joker.X
     */
    private fun buildToolSummary(
        key: String,
        tools: List<AiToolActivity>,
        usage: AgentRunUsage,
    ): AiToolSummary = AiToolSummary(
        key = key,
        total = tools.size,
        succeeded = tools.count { tool -> tool.state == AiToolState.SUCCEEDED },
        failed = tools.count { tool -> tool.state == AiToolState.FAILED },
        running = tools.count { tool -> tool.state == AiToolState.RUNNING },
        waitingApproval = tools.count { tool -> tool.state == AiToolState.WAITING_APPROVAL },
        inputTokens = usage.inputTokens.toInt(),
        outputTokens = usage.outputTokens.toInt(),
        reasoningTokens = usage.reasoningTokens.toInt(),
        cachedTokens = usage.cachedTokens.toInt(),
        modelMs = usage.llmMs,
        toolMs = usage.toolMs,
    )

    /**
     * 正在执行的工具转换为活动。
     *
     * @param keyPrefix 列表键前缀
     * @return 工具活动
     * @author Joker.X
     */
    private fun AgentRunningTool.toActivity(keyPrefix: String, order: Int): AiToolActivity = AiToolActivity(
        key = keyPrefix + "-tool-" + toolCallId,
        toolName = name,
        summary = "",
        state = AiToolState.RUNNING,
        command = command,
        argsPreview = argsPreview,
        order = order,
    )

    /**
     * 待审批工具转换为活动。
     *
     * @param keyPrefix 列表键前缀
     * @return 工具活动
     * @author Joker.X
     */
    private fun AgentPendingApproval.toActivity(keyPrefix: String, order: Int): AiToolActivity = AiToolActivity(
        key = keyPrefix + "-tool-" + toolCallId,
        toolName = toolName,
        summary = "",
        state = AiToolState.WAITING_APPROVAL,
        argsPreview = argsPreview,
        order = order,
    )

    /**
     * 一轮消息的聚合容器。
     *
     * @param user 用户请求
     * @author Joker.X
     */
    private class Turn(
        val user: AgentRunMessage.User?,
        val assistants: MutableList<AgentRunMessage.Assistant> = mutableListOf(),
        val tools: MutableList<AgentRunMessage.Tool> = mutableListOf(),
    )
}
