package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunMessage

/**
 * 运行快照的出现次序索引。
 *
 * 思考块与工具调用按消息顺序统一编号，界面据此把两类步骤混排回真实发生顺序；
 * 序号只在本轮内有意义，不参与持久化。
 *
 * @param messages 快照消息
 * @return 思考块与工具调用的出现次序
 * @author Joker.X
 */
internal fun buildTraceOrderIndex(messages: List<AgentRunMessage>): Map<String, Int> {
    val index = HashMap<String, Int>()
    var cursor = 0
    messages.forEach { message ->
        when (message) {
            is AgentRunMessage.Assistant -> {
                if (message.thinkingBlocks.isEmpty()) {
                    index["thinking:" + message.round] = cursor++
                } else {
                    message.thinkingBlocks.forEach { block ->
                        index["thinking:" + message.round + ":" + block.index] = cursor++
                    }
                }
            }

            is AgentRunMessage.Tool -> index["tool:" + message.toolCallId] = cursor++
            is AgentRunMessage.User -> Unit
        }
    }
    return index
}
