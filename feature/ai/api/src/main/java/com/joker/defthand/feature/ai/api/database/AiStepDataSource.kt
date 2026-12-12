package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.entity.AiStepEntity
import kotlinx.coroutines.flow.Flow

/**
 * AI 执行步骤记录本地数据源契约。
 *
 * 与网络、键值存储、文件存储数据源写法一致：接口对外提供能力，实现由 Hilt 绑定，
 * 其他模块统一通过仓库取用数据。
 *
 * @author Joker.X
 */
interface AiStepDataSource {

    /**
     * 写入一条步骤记录。
     *
     * @param entity 步骤记录
     * @return 新增记录主键
     * @author Joker.X
     */
    suspend fun insert(entity: AiStepEntity): Long

    /**
     * 删除除指定会话外的全部步骤记录。
     *
     * @param keepSessionId 保留的会话标识
     * @author Joker.X
     */
    suspend fun deleteOtherSessions(keepSessionId: Long)

    /**
     * 观察指定会话的步骤记录，按步骤升序。
     *
     * @param sessionId 会话标识
     * @return 步骤记录 Flow
     * @author Joker.X
     */
    fun observeBySession(sessionId: Long): Flow<List<AiStepEntity>>

    /**
     * 读取指定对话最近一次执行的步骤记录。
     *
     * @param conversationId 对话标识
     * @return 最近一次执行的步骤记录，没有记录时为空列表
     * @author Joker.X
     */
    suspend fun latestByConversation(conversationId: String): List<AiStepEntity>
}
