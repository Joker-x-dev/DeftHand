package com.joker.defthand.feature.ai.impl.runtime.imagegen

import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import com.joker.defthand.feature.ai.api.repository.AiConversationMessageRepository
import javax.inject.Inject

/**
 * 生图工具读取会话历史的入口。
 *
 * 工具执行只需要按会话读取消息记录，用于定位最近用户图片与最近一次成功生成结果。
 *
 * @author Joker.X
 */
internal interface ImageGenConversationHistory {
    /**
     * 读取会话消息。
     *
     * @param conversationId 会话标识
     * @return 会话消息列表
     * @author Joker.X
     */
    suspend fun messages(conversationId: String): List<AiMessageEntity>
}

/**
 * 基于对话消息仓库的会话历史实现。
 *
 * @param repository 对话消息仓库
 * @author Joker.X
 */
internal class RepositoryImageGenConversationHistory @Inject constructor(
    private val repository: AiConversationMessageRepository,
) : ImageGenConversationHistory {
    override suspend fun messages(conversationId: String): List<AiMessageEntity> = repository.messages(conversationId)
}
