package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.dao.AiMessageDao
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * AI 消息本地数据源。
 *
 * 隔离消息 DAO，向上层提供消息落库与查询；DAO 不暴露给上层。
 *
 * @param dao 消息 DAO
 * @author Joker.X
 */
class AiMessageDataSourceImpl @Inject constructor(
    private val dao: AiMessageDao,
) : AiMessageDataSource {

    override fun observeByConversation(conversationId: String): Flow<List<AiMessageEntity>> =
        dao.observeByConversation(conversationId)

    override suspend fun listByConversation(conversationId: String): List<AiMessageEntity> =
        dao.listByConversation(conversationId)

    override suspend fun findById(id: String): AiMessageEntity? = dao.findById(id)

    override suspend fun nextSortIndex(conversationId: String): Int =
        dao.nextSortIndex(conversationId)

    override suspend fun upsert(entity: AiMessageEntity) = dao.upsert(entity)

    override suspend fun replaceFrom(
        conversationId: String,
        fromSortIndex: Int,
        entities: List<AiMessageEntity>,
    ) = dao.replaceFrom(conversationId, fromSortIndex, entities)

    override suspend fun updateContent(
        id: String,
        content: String,
        reasoningContent: String,
        status: String,
    ) = dao.updateContent(id, content, reasoningContent, status)

    override suspend fun updateStatusByConversation(
        conversationId: String,
        from: String,
        to: String,
    ) = dao.updateStatusByConversation(conversationId, from, to)

    override suspend fun userSortIndex(conversationId: String, turnIndex: Int): Int? =
        dao.userSortIndex(conversationId, turnIndex)

    override suspend fun deleteFromSortIndex(conversationId: String, fromSortIndex: Int) =
        dao.deleteFromSortIndex(conversationId, fromSortIndex)

    override suspend fun deleteById(id: String) = dao.deleteById(id)

    override suspend fun deleteByConversation(conversationId: String) =
        dao.deleteByConversation(conversationId)

    override suspend fun deleteAll() = dao.deleteAll()

    override suspend fun countByConversation(conversationId: String): Int =
        dao.countByConversation(conversationId)
}
