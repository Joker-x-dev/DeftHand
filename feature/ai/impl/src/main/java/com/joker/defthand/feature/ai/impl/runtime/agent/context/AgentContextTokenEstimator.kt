package com.joker.defthand.feature.ai.impl.runtime.agent.context

import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.impl.runtime.util.TokenEstimator
import javax.inject.Inject
import javax.inject.Singleton
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage

/**
 * 上下文 Token 估算器。
 *
 * 服务商未上报上下文用量时，会话以消息文本估算窗口占用；估算计入正文、多模态内容、思考内容、工具调用与
 * 单条消息结构开销，中日韩字符按单 Token 估算，避免长中文对话被低估。
 *
 * 估算只用于压缩触发与占用展示，不参与 [com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage] 的用量上报。
 *
 * @author Joker.X
 */
@Singleton
internal class AgentContextTokenEstimator @Inject constructor() {

    /**
     * 估算单段文本的 Token 数。
     *
     * @param text 文本
     * @return 估算 Token 数
     * @author Joker.X
     */
    fun estimate(text: String): Int = TokenEstimator.estimate(text)

    /**
     * 估算单条会话消息的 Token 数。
     *
     * @param message 会话消息
     * @return 估算 Token 数，包含消息结构开销
     * @author Joker.X
     */
    fun estimate(message: ConversationMessage): Int =
        MESSAGE_OVERHEAD_TOKENS +
            estimate(message.content) +
            estimate(message.contentJson) +
            estimate(message.toolCallId) +
            estimate(message.reasoningContent) +
            estimate(message.toolCallsJson)

    /**
     * 估算多条会话消息的 Token 总数。
     *
     * @param messages 会话消息集合
     * @return 估算 Token 总数
     * @author Joker.X
     */
    fun estimate(messages: Iterable<ConversationMessage>): Int = messages.sumOf { message -> estimate(message) }

    companion object {

        /** 单条消息的角色与结构开销。 */
        const val MESSAGE_OVERHEAD_TOKENS = 4
    }
}
