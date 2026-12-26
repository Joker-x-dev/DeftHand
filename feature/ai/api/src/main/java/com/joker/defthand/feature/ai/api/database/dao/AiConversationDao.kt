package com.joker.defthand.feature.ai.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.joker.defthand.feature.ai.api.database.entity.AiConversationEntity
import com.joker.defthand.feature.ai.api.database.entity.AiConversationIndexRow
import kotlinx.coroutines.flow.Flow

/**
 * 会话列表查询语句。
 *
 * 预览取自最后一条消息的展示文本（工具与系统提示取结果摘要），条数按会话实时统计；
 * 排序为置顶优先、同组内按最后更新时间倒序。
 */
private const val SQL_CONVERSATION_COLUMNS = """
    SELECT c.id AS id,
           c.title AS title,
           c.createdAt AS createdAt,
           c.updatedAt AS updatedAt,
           c.pinnedAt AS pinnedAt,
           c.parentConversationId AS parentConversationId,
           c.status AS status,
           (SELECT COUNT(*) FROM ai_messages m WHERE m.conversationId = c.id) AS messageCount,
           (SELECT COALESCE(m.resultSummary, m.content)
              FROM ai_messages m
             WHERE m.conversationId = c.id
             ORDER BY m.sortIndex DESC LIMIT 1) AS preview
      FROM ai_conversations c
"""

/** 会话列表语句：置顶优先，其余按更新时间倒序。 */
private const val SQL_CONVERSATION_INDEX =
    SQL_CONVERSATION_COLUMNS + """
     ORDER BY (CASE WHEN c.pinnedAt IS NULL THEN 1 ELSE 0 END) ASC,
              c.pinnedAt DESC,
              c.updatedAt DESC
"""

/** 单个会话投影语句。 */
private const val SQL_CONVERSATION_INDEX_BY_ID =
    SQL_CONVERSATION_COLUMNS + " WHERE c.id = :id LIMIT 1"

/**
 * AI 会话 DAO。
 *
 * 会话只负责元信息；列表数据由 [observeIndex] / [indexRows] 的投影查询给出，
 * 调用方不需要分别取会话与消息再自行汇总。
 *
 * @author Joker.X
 */
@Dao
interface AiConversationDao {

    /**
     * 观察会话列表，置顶优先、其余按更新时间倒序。
     *
     * @return 会话列表投影 Flow
     * @author Joker.X
     */
    @Query(SQL_CONVERSATION_INDEX)
    fun observeIndex(): Flow<List<AiConversationIndexRow>>

    /**
     * 读取会话列表快照。
     *
     * @return 会话列表投影
     * @author Joker.X
     */
    @Query(SQL_CONVERSATION_INDEX)
    suspend fun indexRows(): List<AiConversationIndexRow>

    /**
     * 读取单个会话列表投影。
     *
     * @param id 会话标识
     * @return 会话投影，不存在时为 null
     * @author Joker.X
     */
    @Query(SQL_CONVERSATION_INDEX_BY_ID)
    suspend fun indexRow(id: String): AiConversationIndexRow?

    /**
     * 读取单个会话。
     *
     * @param id 会话标识
     * @return 会话，不存在时为 null
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_conversations WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): AiConversationEntity?

    /**
     * 读取最近更新的会话。
     *
     * @return 会话，无会话时为 null
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_conversations ORDER BY updatedAt DESC, id ASC LIMIT 1")
    suspend fun latest(): AiConversationEntity?

    /**
     * 写入或覆盖会话。
     *
     * @param entity 会话实体
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AiConversationEntity)

    /**
     * 更新标题。
     *
     * @param id 会话标识
     * @param title 新标题
     * @author Joker.X
     */
    @Query("UPDATE ai_conversations SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: String, title: String)

    /**
     * 刷新最后更新时间。
     *
     * @param id 会话标识
     * @param updatedAt 更新时间戳
     * @author Joker.X
     */
    @Query("UPDATE ai_conversations SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateUpdatedAt(id: String, updatedAt: Long)

    /**
     * 更新运行状态与更新时间。
     *
     * @param id 会话标识
     * @param status 状态数值
     * @param updatedAt 更新时间戳
     * @author Joker.X
     */
    @Query("UPDATE ai_conversations SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: Int, updatedAt: Long)

    /**
     * 设置或取消置顶。
     *
     * @param id 会话标识
     * @param pinnedAt 置顶时间戳，取消置顶传 null
     * @author Joker.X
     */
    @Query("UPDATE ai_conversations SET pinnedAt = :pinnedAt WHERE id = :id")
    suspend fun updatePinned(id: String, pinnedAt: Long?)

    /**
     * 删除会话；消息由外键级联删除。
     *
     * @param id 会话标识
     * @author Joker.X
     */
    @Query("DELETE FROM ai_conversations WHERE id = :id")
    suspend fun deleteById(id: String)

    /** 清空全部会话；消息由外键级联删除。 */
    @Query("DELETE FROM ai_conversations")
    suspend fun deleteAll()

    /**
     * 统计会话数量。
     *
     * @return 会话总数
     * @author Joker.X
     */
    @Query("SELECT COUNT(*) FROM ai_conversations")
    suspend fun count(): Int
}
