package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.dao.AiStepDao
import com.joker.defthand.feature.ai.api.database.entity.AiStepEntity
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * AI 执行步骤记录本地数据源。
 *
 * 隔离步骤记录 DAO，向上层提供落库与查询；DAO 不暴露给上层。
 *
 * @param dao 步骤记录 DAO
 * @author Joker.X
 */
class AiStepDataSourceImpl @Inject constructor(
    private val dao: AiStepDao,
) : AiStepDataSource {

    /**
     * 写入一条步骤记录。
     *
     * @param entity 步骤记录
     * @return 新增记录主键
     * @author Joker.X
     */
    override suspend fun insert(entity: AiStepEntity): Long = dao.insert(entity)

    /**
     * 删除除指定会话外的全部步骤记录。
     *
     * @param keepSessionId 保留的会话标识
     * @author Joker.X
     */
    override suspend fun deleteOtherSessions(keepSessionId: Long) = dao.deleteOtherSessions(keepSessionId)

    /**
     * 观察指定会话的步骤记录，按步骤升序。
     *
     * @param sessionId 会话标识
     * @return 步骤记录 Flow
     * @author Joker.X
     */
    override fun observeBySession(sessionId: Long): Flow<List<AiStepEntity>> = dao.queryBySession(sessionId)

    /**
     * 读取指定对话最近一次执行的步骤记录。
     *
     * @param conversationId 对话标识
     * @return 最近一次执行的步骤记录，没有记录时为空列表
     * @author Joker.X
     */
    override suspend fun latestByConversation(conversationId: String): List<AiStepEntity> =
        dao.queryLatestByConversation(conversationId)
}
