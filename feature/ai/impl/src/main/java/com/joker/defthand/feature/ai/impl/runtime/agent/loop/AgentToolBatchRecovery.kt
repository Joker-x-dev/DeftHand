package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentConversationCodec
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 工具批次中断恢复。
 *
 * 运行中断后，发起过工具调用的助手消息可能与结果消息配对不完整。把缺失结果补齐为显式失败记录，
 * 使恢复后的会话满足「每个工具调用都有结果」的协议约束，同时标记执行状态未知，避免重放已经执行过的工具。
 *
 * 恢复只补齐缺失结果，不重排、不删除既有消息；完整的历史原样返回。
 *
 * @author Joker.X
 */
internal object AgentToolBatchRecovery {

    /** 中断补齐结果的原因码。 */
    const val CODE_INTERRUPTED = "TOOL_INTERRUPTED"

    /** 中断补齐结果面向模型的说明。 */
    private const val MESSAGE_INTERRUPTED =
        "工具批次已中断，未取得该调用的完整结果；执行状态未知，请先核实，不要自动重放。"

    /**
     * 补齐中断的工具批次。
     *
     * 同一助手消息发起的多个调用在遇到非工具结果消息时收口，缺失的调用按原顺序追加失败结果；
     * 历史末尾仍未收口的批次同样补齐。
     *
     * @param messages 待恢复的会话消息
     * @return 补齐后的会话消息列表
     * @author Joker.X
     */
    fun completeInterrupted(messages: List<ConversationMessage>): List<ConversationMessage> {
        val openCallIds = linkedSetOf<String>()
        val recovered = mutableListOf<ConversationMessage>()
        messages.forEach { message ->
            if (message.role != AgentMessageRoles.TOOL) closeBatch(openCallIds, recovered)
            recovered += message
            AgentConversationCodec.parseToolCalls(message).forEach { call -> openCallIds += call.id }
            if (message.role == AgentMessageRoles.TOOL) openCallIds.remove(message.toolCallId)
        }
        closeBatch(openCallIds, recovered)
        return recovered
    }

    /**
     * 为未完成的调用追加显式失败结果。
     *
     * @param openCallIds 尚未取得结果的工具调用标识
     * @param recovered 正在累积的消息列表
     * @author Joker.X
     */
    private fun closeBatch(
        openCallIds: MutableSet<String>,
        recovered: MutableList<ConversationMessage>,
    ) {
        if (openCallIds.isEmpty()) return
        openCallIds.forEach { toolCallId ->
            recovered += ConversationMessage(
                role = AgentMessageRoles.TOOL,
                content = buildJsonObject {
                    put("ok", false)
                    put("code", CODE_INTERRUPTED)
                    put("message", MESSAGE_INTERRUPTED)
                }.toString(),
                toolCallId = toolCallId,
            )
        }
        openCallIds.clear()
    }
}
