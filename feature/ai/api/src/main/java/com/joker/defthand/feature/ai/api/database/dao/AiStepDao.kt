package com.joker.defthand.feature.ai.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.joker.defthand.feature.ai.api.database.entity.AiStepEntity
import kotlinx.coroutines.flow.Flow

/**
 * AI 执行步骤记录 DAO。
 *
 * @author Joker.X
 */
@Dao
interface AiStepDao {

    /**
     * 写入一条步骤记录。
     *
     * @param entity 步骤记录
     * @return 新增记录主键
     * @author Joker.X
     */
    @Insert
    suspend fun insert(entity: AiStepEntity): Long

    /**
     * 观察指定会话的步骤记录，按步骤升序。
     *
     * @param sessionId 会话标识
     * @return 步骤记录 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_steps WHERE sessionId = :sessionId ORDER BY step ASC")
    fun queryBySession(sessionId: Long): Flow<List<AiStepEntity>>

    /**
     * 观察最近若干条步骤记录，按时间倒序。
     *
     * @param limit 数量上限
     * @return 步骤记录 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_steps ORDER BY id DESC LIMIT :limit")
    fun queryLatest(limit: Int): Flow<List<AiStepEntity>>

    /**
     * 读取指定对话最近一次执行的步骤记录，按步骤升序。
     *
     * 用于重启后在历史会话里做转换：步骤目标（选择器、归一化坐标）只在步骤表里，
     * 消息表只保留展示文本。
     *
     * @param conversationId 对话标识
     * @return 最近一次执行的步骤记录，没有记录时为空列表
     * @author Joker.X
     */
    @Query(
        "SELECT * FROM ai_steps WHERE conversationId = :conversationId " +
            "AND sessionId = (SELECT MAX(sessionId) FROM ai_steps WHERE conversationId = :conversationId) " +
            "ORDER BY step ASC"
    )
    suspend fun queryLatestByConversation(conversationId: String): List<AiStepEntity>

    /**
     * 删除除指定会话外的全部步骤记录，避免历史无限累积。
     *
     * @param keepSessionId 保留的会话标识
     * @author Joker.X
     */
    @Query("DELETE FROM ai_steps WHERE sessionId != :keepSessionId")
    suspend fun deleteOtherSessions(keepSessionId: Long)
}
