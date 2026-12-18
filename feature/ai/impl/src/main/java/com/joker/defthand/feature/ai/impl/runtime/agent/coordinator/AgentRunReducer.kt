package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent.AssistantBlockKind
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot

/**
 * Agent 运行事件归约。
 *
 * [reduce] 是快照唯一的归约入口：输入当前快照与一条运行事件，输出新的不可变快照，不读取协程上下文、
 * 不持有可变状态，因此可以脱离协调器与协程调度单独验证。
 *
 * 归约规则：
 *
 * - 终态阶段只接收 [AgentEvent.RunStarted]，其余事件全部丢弃，避免收尾期间到达的迟到事件改写终态。
 * - 运行启动事件重置运行期数据但保留已建立的消息序列，消息序列由启动入口按新请求重建。
 * - 助手正文与思考增量写入同一轮次的 [AgentRunMessage.Assistant]，输出结束标记在轮次结束与终态时清除。
 * - 工具审批请求进入 [AgentRunSnapshot.pendingApprovals] 并把阶段切换为
 *   [AgentRunPhase.AWAITING_APPROVAL]，工具开始或结束时按工具调用标识清除对应请求。
 * - 用量累计只统计对话请求；每轮用量同时写入该轮助手消息，连续轮次之间互不覆盖。
 * - 压缩请求的用量记录在 [AgentRunCompaction.usage]，并单列累计到 [AgentRunUsage.compactionInputTokens] 等字段，不混入对话 Token。
 * - 暂停阶段不会被事件改回运行中，只有显式恢复才回到 [AgentRunPhase.RUNNING]。
 *
 * 运行结束时的最终正文由 [com.joker.defthand.feature.ai.api.model.agent.ModelResponse.Text] 交付，
 * 事件流只携带字符数，正文通过 [completed] 写入快照。
 *
 * @author Joker.X
 */

/**
 * 按单条运行事件归约快照。
 *
 * @param event 运行事件
 * @return 归约后的快照，无需变化时返回当前实例
 * @author Joker.X
 */
/**
 * 按块序号写入思考明细。
 *
 * @param index 块序号
 * @param transform 已有块或新建块的变换
 * @return 写入后的块列表，保持原有顺序
 * @author Joker.X
 */
private fun List<AgentThinkingBlock>.upsertThinkingBlock(
    index: Int,
    transform: (AgentThinkingBlock?) -> AgentThinkingBlock,
): List<AgentThinkingBlock> {
    val existing = firstOrNull { block -> block.index == index }
    return if (existing == null) {
        this + transform(null)
    } else {
        map { block -> if (block.index == index) transform(block) else block }
    }
}

/**
 * 创建空思考块。
 *
 * @param index 块序号
 * @return 空块
 * @author Joker.X
 */
private fun emptyThinkingBlock(index: Int): AgentThinkingBlock = AgentThinkingBlock(
    index = index,
    text = "",
    streaming = true,
)

internal fun AgentRunSnapshot.reduce(event: AgentEvent): AgentRunSnapshot {
    if (phase.isTerminal && event !is AgentEvent.RunStarted) return this
    return when (event) {
        is AgentEvent.RunStarted -> copy(
            // 启动事件可能晚于用户的暂停操作到达，此时必须保留暂停态，不能被事件冲掉。
            phase = if (phase == AgentRunPhase.PAUSED) AgentRunPhase.PAUSED else AgentRunPhase.RUNNING,
            round = 0,
            info = AgentRunInfo(
                initialImages = event.initialImages,
                initialImageBytes = event.initialImageBytes,
                toolCount = event.toolCount,
                terminalTools = event.terminalTools,
            ),
            runningTools = emptyList(),
            pendingApprovals = emptyList(),
            usage = AgentRunUsage(),
            retry = null,
            compaction = null,
            error = null,
            subagents = emptyMap(),
        )

        is AgentEvent.RoundStarted -> copy(
            round = event.round,
            retry = null,
            phase = phase.continueRunning(),
        )

        is AgentEvent.ModelRetryScheduled -> copy(
            retry = AgentRunRetry(
                round = event.round,
                attempt = event.attempt,
                maxAttempts = event.maxAttempts,
                delayMs = event.delayMs,
                reasonCode = event.reasonCode,
            ),
            phase = phase.continueRunning(),
        )

        is AgentEvent.AssistantBlockStart -> when (event.kind) {
            AssistantBlockKind.TEXT -> upsertAssistant(event.round) { message ->
                message.copy(streaming = true)
            }

            AssistantBlockKind.THINKING -> upsertAssistant(event.round) { message ->
                message.copy(
                    streaming = true,
                    thinkingBlocks = message.thinkingBlocks.upsertThinkingBlock(event.index) { existing ->
                        (existing ?: emptyThinkingBlock(event.index)).copy(
                            streaming = true,
                            startedAtEpochMs = event.startedAtEpochMs ?: existing?.startedAtEpochMs,
                        )
                    },
                )
            }

            AssistantBlockKind.TOOL_CALL -> copy(phase = phase.continueRunning())
        }

        is AgentEvent.AssistantBlockDelta -> when (event.kind) {
            AssistantBlockKind.TEXT -> upsertAssistant(event.round) { message ->
                message.copy(text = message.text + event.delta, streaming = true)
            }

            AssistantBlockKind.THINKING -> upsertAssistant(event.round) { message ->
                message.copy(
                    thinking = message.thinking + event.delta,
                    streaming = true,
                    thinkingBlocks = message.thinkingBlocks.upsertThinkingBlock(event.index) { existing ->
                        (existing ?: emptyThinkingBlock(event.index)).copy(
                            text = existing?.text.orEmpty() + event.delta,
                            streaming = true,
                        )
                    },
                )
            }

            AssistantBlockKind.TOOL_CALL -> copy(phase = phase.continueRunning())
        }

        is AgentEvent.AssistantBlockEnd -> {
            val replacement = event.replacementContent
            when {
                event.kind == AssistantBlockKind.THINKING -> upsertAssistant(event.round) { message ->
                    val blocks = message.thinkingBlocks.upsertThinkingBlock(event.index) { existing ->
                        (existing ?: emptyThinkingBlock(event.index)).copy(
                            text = replacement ?: existing?.text.orEmpty(),
                            streaming = false,
                            elapsedMs = event.elapsedMs ?: existing?.elapsedMs,
                        )
                    }
                    message.copy(
                        // 仅当没有流式增量时用服务商全文补齐旧字段，避免与已累积内容重复。
                        thinking = if (replacement != null && message.thinking.isBlank()) replacement else message.thinking,
                        streaming = false,
                        thinkingBlocks = blocks,
                    )
                }

                replacement == null -> copy(phase = phase.continueRunning())
                event.kind == AssistantBlockKind.TEXT -> upsertAssistant(event.round) { message ->
                    message.copy(text = replacement, streaming = false)
                }

                else -> copy(phase = phase.continueRunning())
            }
        }

        is AgentEvent.AssistantReceived -> updateAssistant(event.round) { message ->
            // 协议未流式下发思考内容时以助手消息中的思考正文补齐，并生成单条思考明细。
            val reasoning = event.reasoningContent
            val blocks = if (message.thinkingBlocks.isEmpty() && reasoning.isNotBlank()) {
                listOf(AgentThinkingBlock(index = 0, text = reasoning, streaming = false))
            } else {
                message.thinkingBlocks.map { block -> block.copy(streaming = false) }
            }
            message.copy(
                streaming = false,
                thinking = message.thinking.ifBlank { reasoning },
                thinkingBlocks = blocks,
            )
        }

        is AgentEvent.ToolStarted -> copy(
            runningTools = runningTools.filterNot { tool -> tool.toolCallId == event.toolCallId } +
                AgentRunningTool(
                    round = event.round,
                    toolCallId = event.toolCallId,
                    name = event.name,
                    argsPreview = event.argsPreview,
                    command = event.command,
                ),
            pendingApprovals = pendingApprovals.filterNot { approval ->
                approval.toolCallId == event.toolCallId
            },
            phase = phase.continueRunning(),
        )

        is AgentEvent.ToolFinished -> copy(
            runningTools = runningTools.filterNot { tool -> tool.toolCallId == event.toolCallId },
            pendingApprovals = pendingApprovals.filterNot { approval ->
                approval.toolCallId == event.toolCallId
            },
            // 工具耗时属于运行期「操作」阶段，由执行层测量后累加，覆盖服务商不上报的情况。
            usage = usage.copy(toolMs = usage.toolMs + event.elapsedMs),
            messages = messages + AgentRunMessage.Tool(
                round = event.round,
                toolCallId = event.toolCallId,
                toolName = event.name,
                summary = event.resultSummary,
                success = event.success,
                sensitive = event.sensitive,
                imageCount = event.imageCount,
                imageBytes = event.imageBytes,
                command = event.command,
                screenshotPath = event.screenshotPath,
                resultContent = event.resultContent,
                argumentsJson = event.argumentsJson,
                elapsedMs = event.elapsedMs,
            ),
            phase = phase.continueRunning(),
        )

        is AgentEvent.ToolApprovalRequired -> copy(
            pendingApprovals = pendingApprovals.filterNot { approval ->
                approval.toolCallId == event.toolCallId
            } + AgentPendingApproval(
                round = event.round,
                toolCallId = event.toolCallId,
                toolName = event.name,
                argsPreview = event.argsPreview,
                requirement = event.requirement,
            ),
            phase = AgentRunPhase.AWAITING_APPROVAL,
        )

        is AgentEvent.SubagentProgress -> {
            val snapshot = SubagentActivitySnapshot.decode(event.snapshotJson) ?: return this
            copy(
                subagents = subagents + (event.toolCallId to snapshot),
                // 进行中子智能体把最新快照写入工具调用命令，时间线与终态归档共用同一解码入口。
                runningTools = runningTools.map { tool ->
                    if (tool.toolCallId == event.toolCallId) tool.copy(command = event.snapshotJson) else tool
                },
            )
        }

        is AgentEvent.UsageReceived -> {
            // 本轮用量同时挂到对应助手消息：连续轮次与历史回看都以轮为单位，不会互相覆盖。
            val withRoundUsage = updateAssistant(event.round) { message ->
                message.copy(usage = message.usage.mergedWith(event.usage))
            }
            withRoundUsage.copy(
                usage = withRoundUsage.usage.plus(event.usage),
                phase = withRoundUsage.phase.continueRunning(),
            )
        }

        is AgentEvent.ContextCompaction -> copy(
            compaction = AgentRunCompaction(
                operationId = event.operationId,
                phase = AgentCompactionPhase.from(event.phase),
                tokensBefore = event.tokensBefore,
                tokensAfter = event.tokensAfter,
                reasonCode = event.reasonCode,
                archiveId = event.archiveId,
                usage = event.usage,
            ),
            // 只有完成的压缩计入会话压缩统计；开始与失败阶段只更新状态，不累计用量。
            usage = if (event.phase == AgentEvent.ContextCompaction.PHASE_COMPLETED) {
                usage.incorporatingCompaction(event.usage, event.tokensBefore, event.tokensAfter)
            } else {
                usage
            },
            phase = phase.continueRunning(),
        )

        is AgentEvent.RoundFinished -> copy(
            round = event.round,
            retry = null,
            messages = messages.settled(),
            phase = phase.continueRunning(),
        )

        is AgentEvent.RunFinished -> copy(
            phase = AgentRunPhase.COMPLETED,
            round = event.round,
            runningTools = emptyList(),
            pendingApprovals = emptyList(),
            retry = null,
            messages = messages.settled(),
        )

        is AgentEvent.RunFailed -> copy(
            phase = AgentRunPhase.FAILED,
            round = event.round,
            runningTools = emptyList(),
            pendingApprovals = emptyList(),
            retry = null,
            messages = messages.settled(),
            error = AgentRunError(
                code = event.code,
                message = event.message,
                retryable = event.retryable,
            ),
        )

        is AgentEvent.Cancelled -> copy(
            phase = AgentRunPhase.CANCELLED,
            round = event.round,
            runningTools = emptyList(),
            pendingApprovals = emptyList(),
            retry = null,
            messages = messages.settled(),
        )
    }
}
