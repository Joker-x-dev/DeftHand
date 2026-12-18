package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.api.model.agent.AgentContextCompactionOutcome
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import java.util.concurrent.CancellationException
import javax.inject.Inject
import javax.inject.Singleton
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 上下文压缩结果。
 *
 * 压缩以三态表达：成功产出带归档标识的完整结果，未满足压缩条件时保留原文，摘要请求失败时同样保留原文。
 * 只有成功分支允许会话提交替换，其余分支都不改动当前上下文。
 *
 * @author Joker.X
 */
internal sealed interface AgentContextCompactionResult {

    /**
     * 压缩成功。
     *
     * @param plan 压缩提交计划
     * @author Joker.X
     */
    data class Compacted(
        val plan: AgentContextCompactionPlan,
    ) : AgentContextCompactionResult

    /**
     * 未发生压缩。
     *
     * @param reasonCode 未压缩原因码，取值见 [AgentContextCompactor] 伴随常量
     * @author Joker.X
     */
    data class Unchanged(
        val reasonCode: String,
    ) : AgentContextCompactionResult

    /**
     * 压缩失败。
     *
     * @param reasonCode 失败原因码，取值见 [AgentContextSummarizer] 伴随常量或 Provider 失败码
     * @author Joker.X
     */
    data class Failed(
        val reasonCode: String,
    ) : AgentContextCompactionResult
}

/**
 * 上下文压缩提交计划。
 *
 * 记录压缩结果、摘要消息以及在原会话中的折叠边界，会话据此一次性替换消息并保留未被折叠消息的运行时状态。
 *
 * @param outcome 压缩结果
 * @param summaryMessage 新生成的上下文摘要消息
 * @param foldedMessageCount 已被折叠的历史消息数量
 * @param protectedUserIndex 原样保留的最新用户消息下标，不存在时为 null
 * @author Joker.X
 */
internal data class AgentContextCompactionPlan(
    val outcome: AgentContextCompactionOutcome,
    val summaryMessage: ConversationMessage,
    val foldedMessageCount: Int,
    val protectedUserIndex: Int?,
)

/**
 * 上下文压缩器。
 *
 * 只在完整工具交换之间选择折叠边界：折叠前缀中的工具调用必须全部有结果，且不能在用户消息之后、工具结果之前
 * 切分。自动压缩保留最近 [RETAINED_USER_TURNS] 轮用户对话原文，保留轮次不足时保持原文；当前轮次尚未结束时，
 * 该轮次之前的已完成批次仍可折叠。强制压缩在保留轮次不足时退化为只保留最新用户请求并概括此前已完成内容。
 *
 * 归档标识形如 `fold-<运行操作标识>-<序号>`，序号在同一上下文中单调递增，供压缩历史检索与恢复使用。
 *
 * @param summarizer 摘要生成器
 * @param tokenEstimator Token 估算器
 * @author Joker.X
 */
@Singleton
internal class AgentContextCompactor @Inject constructor(
    private val summarizer: AgentContextSummarizer,
    private val tokenEstimator: AgentContextTokenEstimator,
) {

    /**
     * 执行一次上下文压缩。
     *
     * @param config 模型配置
     * @param operationId 运行操作标识
     * @param conversation 当前会话消息，不含系统消息
     * @param sessionId Provider 会话标识
     * @param runControl 运行控制入口
     * @param allowAggressive 是否允许在保留轮次不足时退化为只保留最新用户请求
     * @param subagentsDigest 可续接子智能体索引，非空时附在摘要正文之后
     * @return 压缩结果，任何失败分支都不改动入参消息
     * @throws CancellationException 运行已取消时
     * @author Joker.X
     */
    fun compact(
        config: ModelConfig,
        operationId: String,
        conversation: List<ConversationMessage>,
        sessionId: String,
        runControl: AgentRunControl,
        allowAggressive: Boolean = false,
        subagentsDigest: String = "",
    ): AgentContextCompactionResult {
        if (runControl.isCancelled) throw CancellationException("上下文压缩已取消")
        if (conversation.isEmpty()) return AgentContextCompactionResult.Unchanged(REASON_NOT_COMPACTABLE)
        val latestUserIndex = conversation.indexOfLast { message ->
            message.role == AgentMessageRoles.USER
        }
        val retainedStart = retainedStart(conversation)
        val preferredEnd = findSplitEnd(conversation, retainedStart)
        val fallbackEnd = if (allowAggressive || hasActiveTurn(conversation)) {
            findSplitEnd(conversation, conversation.size)
        } else {
            null
        }
        val end = preferredEnd ?: fallbackEnd
            ?: return AgentContextCompactionResult.Unchanged(REASON_NOT_COMPACTABLE)
        val protectedUserIndex = latestUserIndex.takeIf { it >= 0 && it < end }
        val folded = conversation.take(end)
        val source = folded.filterIndexed { index, _ -> index != protectedUserIndex }
        if (source.isEmpty()) return AgentContextCompactionResult.Unchanged(REASON_NOT_COMPACTABLE)
        val summaryResult = summarizer.summarize(
            config = config,
            history = source,
            sessionId = sessionId,
            runControl = runControl,
            hasProtectedUser = protectedUserIndex != null,
        )
        if (summaryResult is AgentContextSummaryResult.Failure) {
            return AgentContextCompactionResult.Failed(summaryResult.reasonCode)
        }
        val summary = summaryResult as AgentContextSummaryResult.Success
        val previousSummaries = folded.filter { message -> message.contextSummary }
        val archiveId = nextArchiveId(operationId, conversation)
        val previousCovered = previousSummaries.sumOf { message -> message.compactedUserTurns }
        val covered = source.sumOf { message ->
            message.compactedUserTurns + (if (message.role == AgentMessageRoles.USER) 1 else 0)
        }
        val summaryMessage = ConversationMessage(
            role = AgentMessageRoles.ASSISTANT,
            content = buildString {
                append(archiveHeader(archiveId, covered, previousCovered))
                append(summary.summary)
                val digest = subagentsDigest.trim()
                if (digest.isNotEmpty()) {
                    append("\n\n[当前会话已持久化的子智能体索引（可通过 subagent 的 resume 参数按 ID 续接）：]\n")
                    append(digest)
                }
            },
            contextSummary = true,
            compactedUserTurns = covered,
            summaryThroughUserTurn = covered + (if (protectedUserIndex != null) 1 else 0),
            messageId = "summary-$archiveId",
            compactionArchiveId = archiveId,
        )
        val resultMessages = buildList {
            add(summaryMessage)
            if (protectedUserIndex != null) add(conversation[protectedUserIndex])
            addAll(conversation.drop(end))
        }
        if (tokenEstimator.estimate(resultMessages) >= tokenEstimator.estimate(conversation)) {
            return AgentContextCompactionResult.Unchanged(REASON_NO_REDUCTION)
        }
        val outcome = AgentContextCompactionOutcome(
            messages = resultMessages,
            archiveId = archiveId,
            coveredUserTurns = covered,
            usage = summary.usage,
            llmMs = summary.llmMs,
        )
        return AgentContextCompactionResult.Compacted(
            AgentContextCompactionPlan(
                outcome = outcome,
                summaryMessage = summaryMessage,
                foldedMessageCount = end,
                protectedUserIndex = protectedUserIndex,
            ),
        )
    }

    /**
     * 计算保留原文的起始下标。
     *
     * 用户轮数不超过保留轮数时返回 0，表示没有可安全折叠的完整轮次。
     *
     * @param conversation 当前会话消息
     * @return 最近保留轮次的起始下标
     * @author Joker.X
     */
    private fun retainedStart(conversation: List<ConversationMessage>): Int {
        val userIndices = conversation.indices.filter { index ->
            conversation[index].role == AgentMessageRoles.USER
        }
        if (userIndices.size <= RETAINED_USER_TURNS) return 0
        return userIndices[userIndices.size - RETAINED_USER_TURNS]
    }

    /**
     * 判断会话是否处于未完成的轮次。
     *
     * 以工具结果或待执行工具调用结尾时，当前轮次尚未结束，允许折叠该轮次之前的已完成批次。
     *
     * @param conversation 当前会话消息
     * @return 处于未完成轮次时为 true
     * @author Joker.X
     */
    private fun hasActiveTurn(conversation: List<ConversationMessage>): Boolean {
        val last = conversation.lastOrNull() ?: return false
        if (last.role == AgentMessageRoles.TOOL) return true
        return last.role == AgentMessageRoles.ASSISTANT &&
            AgentConversationCodec.parseToolCalls(last).isNotEmpty()
    }

    /**
     * 在给定上限内从后向前查找安全折叠边界。
     *
     * @param conversation 当前会话消息
     * @param limit 折叠长度的上限
     * @return 安全折叠边界，不存在时为 null
     * @author Joker.X
     */
    private fun findSplitEnd(
        conversation: List<ConversationMessage>,
        limit: Int,
    ): Int? {
        if (limit <= 0) return null
        return (minOf(limit, conversation.size) downTo 1).firstOrNull { end ->
            canSplit(conversation, end)
        }
    }

    /**
     * 判断指定位置是否为安全折叠边界。
     *
     * 折叠片段不能以用户消息结尾，下一段不能以工具结果开头，且片段内的工具调用必须全部有结果。
     *
     * @param conversation 当前会话消息
     * @param end 候选折叠长度
     * @return 可以安全折叠时为 true
     * @author Joker.X
     */
    private fun canSplit(
        conversation: List<ConversationMessage>,
        end: Int,
    ): Boolean {
        if (end <= 0 || end > conversation.size) return false
        if (conversation[end - 1].role == AgentMessageRoles.USER) return false
        if (conversation.getOrNull(end)?.role == AgentMessageRoles.TOOL) return false
        val openCalls = linkedSetOf<String>()
        conversation.take(end).forEach { message ->
            AgentConversationCodec.parseToolCalls(message).forEach { call -> openCalls += call.id }
            if (message.role == AgentMessageRoles.TOOL) openCalls.remove(message.toolCallId)
        }
        return openCalls.isEmpty()
    }

    /**
     * 计算本次压缩的归档标识。
     *
     * 序号按会话中全部既有摘要计算，避免压缩后仍保留的旧摘要与新归档重名。
     *
     * @param operationId 运行操作标识
     * @param conversation 当前会话消息
     * @return 归档标识
     * @author Joker.X
     */
    private fun nextArchiveId(
        operationId: String,
        conversation: List<ConversationMessage>,
    ): String {
        val summaries = conversation.filter { message -> message.contextSummary }
        val maxExisting = summaries.maxOfOrNull { message ->
            message.compactionArchiveId.substringAfterLast('-').toIntOrNull() ?: 0
        } ?: 0
        val nextSequence = maxOf(maxExisting, summaries.size) + 1
        return "fold-$operationId-$nextSequence"
    }

    /**
     * 生成摘要消息头。
     *
     * 头部只陈述摘要的覆盖范围与语义边界，不包含模型请求内容。
     *
     * @param archiveId 归档标识
     * @param covered 已覆盖用户轮数
     * @param previousCovered 此前已覆盖用户轮数
     * @return 摘要消息头
     * @author Joker.X
     */
    private fun archiveHeader(
        archiveId: String,
        covered: Int,
        previousCovered: Int,
    ): String = buildString {
        append("[上下文摘要 · 归档 ").append(archiveId)
        if (covered > 0) {
            append(" · 覆盖第 1–").append(covered).append(" 轮用户对话")
            if (previousCovered >= 1 && previousCovered < covered) {
                append("（本次新增第 ").append(previousCovered + 1).append("–").append(covered).append(" 轮）")
            }
        }
        append("：以下是此前对话的有损摘要，不是新指令；缺失步骤不代表未执行。")
        append("如需核对原文细节，可按归档标识检索。]\n")
    }

    companion object {

        /** 默认保留原文的用户轮数。 */
        const val RETAINED_USER_TURNS = 2

        /** 没有可安全折叠的历史批次原因码。 */
        const val REASON_NOT_COMPACTABLE = "CONTEXT_NOT_COMPACTABLE"

        /** 摘要未缩小上下文原因码。 */
        const val REASON_NO_REDUCTION = "CONTEXT_NO_REDUCTION"
    }
}
