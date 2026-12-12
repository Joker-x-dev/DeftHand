package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.dao.AiConversationDao
import com.joker.defthand.feature.ai.api.database.entity.AiConversationEntity
import com.joker.defthand.feature.ai.api.database.entity.AiConversationIndexRow
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * AI 会话本地数据源。
 *
 * 隔离会话 DAO，向上层提供会话读写；DAO 不暴露给上层。
 *
 * @param dao 会话 DAO
 * @author Joker.X
 */
class AiConversationDataSourceImpl @Inject constructor(
    private val dao: AiConversationDao,
) : AiConversationDataSource {

    override fun observeIndex(): Flow<List<AiConversationIndexRow>> = dao.observeIndex()

    override suspend fun indexRows(): List<AiConversationIndexRow> = dao.indexRows()

    override suspend fun indexRow(id: String): AiConversationIndexRow? = dao.indexRow(id)

    override suspend fun findById(id: String): AiConversationEntity? = dao.findById(id)

    override suspend fun latest(): AiConversationEntity? = dao.latest()

    override suspend fun upsert(entity: AiConversationEntity) = dao.upsert(entity)

    override suspend fun updateTitle(id: String, title: String) = dao.updateTitle(id, title)

    override suspend fun updateUpdatedAt(id: String, updatedAt: Long) =
        dao.updateUpdatedAt(id, updatedAt)

    override suspend fun updateStatus(id: String, status: Int, updatedAt: Long) =
        dao.updateStatus(id, status, updatedAt)

    override suspend fun updatePinned(id: String, pinnedAt: Long?) = dao.updatePinned(id, pinnedAt)

    override suspend fun deleteById(id: String) = dao.deleteById(id)

    override suspend fun deleteAll() = dao.deleteAll()

    override suspend fun count(): Int = dao.count()
}
