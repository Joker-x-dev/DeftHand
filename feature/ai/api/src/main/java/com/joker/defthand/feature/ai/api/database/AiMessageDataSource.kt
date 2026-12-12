package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import kotlinx.coroutines.flow.Flow

/**
 * AI 消息本地数据源契约。
 *
 * 与网络、键值存储、文件存储数据源写法一致：接口对外提供能力，实现由 Hilt 绑定，
 * 其他模块统一通过仓库取用数据。
 *
 * @author Joker.X
 */
interface AiMessageDataSource {

    /**
     * 观察指定会话的消息。
     *
     * @param conversationId 会话标识
     * @return 按顺序号升序的消息流
     * @author Joker.X
     */
    fun observeByConversation(conversationId: String): Flow<List<AiMessageEntity>>

    /**
     * 读取指定会话的消息快照。
     *
     * @param conversationId 会话标识
     * @return 按顺序号升序的消息列表
     * @author Joker.X
     */
    suspend fun listByConversation(conversationId: String): List<AiMessageEntity>

    /**
     * 读取单条消息。
     *
     * @param id 消息标识
     * @return 消息，不存在时为 null
     * @author Joker.X
     */
    suspend fun findById(id: String): AiMessageEntity?

    /**
     * 读取会话内下一个可用的顺序号。
     *
     * @param conversationId 会话标识
     * @return 下一个顺序号
     * @author Joker.X
     */
    suspend fun nextSortIndex(conversationId: String): Int

    /**
     * 写入或覆盖单条消息。
     *
     * @param entity 消息实体
     * @author Joker.X
     */
    suspend fun upsert(entity: AiMessageEntity)

    /**
     * 用一批消息替换会话尾部。
     *
     * @param conversationId 会话标识
     * @param fromSortIndex 本次写入的起始顺序号
     * @param entities 待写入的消息
     * @author Joker.X
     */
    suspend fun replaceFrom(conversationId: String, fromSortIndex: Int, entities: List<AiMessageEntity>)

    /**
     * 更新流式正文与状态。
     *
     * @param id 消息标识
     * @param content 当前完整正文
     * @param reasoningContent 当前完整思考正文
     * @param status 消息状态
     * @author Joker.X
     */
    suspend fun updateContent(id: String, content: String, reasoningContent: String, status: String)

    /**
     * 把会话内指定状态的消息改为另一状态。
     *
     * @param conversationId 会话标识
     * @param from 原状态
     * @param to 目标状态
     * @author Joker.X
     */
    suspend fun updateStatusByConversation(conversationId: String, from: String, to: String)

    /**
     * 读取指定轮次用户消息的顺序号。
     *
     * @param conversationId 会话标识
     * @param turnIndex 用户消息序号，从 0 开始
     * @return 顺序号，轮次不存在时为 null
     * @author Joker.X
     */
    suspend fun userSortIndex(conversationId: String, turnIndex: Int): Int?

    /**
     * 删除指定顺序号起的消息。
     *
     * @param conversationId 会话标识
     * @param fromSortIndex 起始顺序号（含）
     * @author Joker.X
     */
    suspend fun deleteFromSortIndex(conversationId: String, fromSortIndex: Int)

    /**
     * 删除单条消息。
     *
     * @param id 消息标识
     * @author Joker.X
     */
    suspend fun deleteById(id: String)

    /**
     * 删除指定会话的全部消息。
     *
     * @param conversationId 会话标识
     * @author Joker.X
     */
    suspend fun deleteByConversation(conversationId: String)

    /** 清空全部消息。 */
    suspend fun deleteAll()

    /**
     * 统计指定会话的消息数量。
     *
     * @param conversationId 会话标识
     * @return 消息条数
     * @author Joker.X
     */
    suspend fun countByConversation(conversationId: String): Int
}
