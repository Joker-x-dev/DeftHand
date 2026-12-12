package com.joker.defthand.feature.ai.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity
import kotlinx.coroutines.flow.Flow

/**
 * AI 消息 DAO。
 *
 * 消息按会话内顺序号 [AiMessageEntity.sortIndex] 升序排列；写入以覆盖语义进行，
 * 同一条消息的多次落库不会产生重复行。
 *
 * @author Joker.X
 */
@Dao
interface AiMessageDao {

    /**
     * 观察指定会话的消息。
     *
     * @param conversationId 会话标识
     * @return 按顺序号升序的消息流
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_messages WHERE conversationId = :conversationId ORDER BY sortIndex ASC")
    fun observeByConversation(conversationId: String): Flow<List<AiMessageEntity>>

    /**
     * 读取指定会话的消息快照。
     *
     * @param conversationId 会话标识
     * @return 按顺序号升序的消息列表
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_messages WHERE conversationId = :conversationId ORDER BY sortIndex ASC")
    suspend fun listByConversation(conversationId: String): List<AiMessageEntity>

    /**
     * 读取单条消息。
     *
     * @param id 消息标识
     * @return 消息，不存在时为 null
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_messages WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): AiMessageEntity?

    /**
     * 取会话内下一个可用的顺序号。
     *
     * @param conversationId 会话标识
     * @return 空会话为 0，否则为最大顺序号加一
     * @author Joker.X
     */
    @Query("SELECT COALESCE(MAX(sortIndex) + 1, 0) FROM ai_messages WHERE conversationId = :conversationId")
    suspend fun nextSortIndex(conversationId: String): Int

    /**
     * 写入或覆盖单条消息。
     *
     * @param entity 消息实体
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AiMessageEntity)

    /**
     * 批量写入或覆盖消息。
     *
     * @param entities 消息实体列表
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<AiMessageEntity>)

    /**
     * 更新流式正文与状态。
     *
     * @param id 消息标识
     * @param content 当前完整正文
     * @param reasoningContent 当前完整思考正文
     * @param status 消息状态
     * @author Joker.X
     */
    @Query(
        "UPDATE ai_messages SET content = :content, reasoningContent = :reasoningContent, " +
            "status = :status WHERE id = :id"
    )
    suspend fun updateContent(id: String, content: String, reasoningContent: String, status: String)

    /**
     * 把会话内指定状态的消息改为另一状态，用于中断收口。
     *
     * @param conversationId 会话标识
     * @param from 原状态
     * @param to 目标状态
     * @author Joker.X
     */
    @Query(
        "UPDATE ai_messages SET status = :to WHERE conversationId = :conversationId AND status = :from"
    )
    suspend fun updateStatusByConversation(conversationId: String, from: String, to: String)

    /**
     * 删除指定顺序号起的消息，用于回退会话尾部。
     *
     * @param conversationId 会话标识
     * @param fromSortIndex 起始顺序号（含）
     * @author Joker.X
     */
    @Query("DELETE FROM ai_messages WHERE conversationId = :conversationId AND sortIndex >= :fromSortIndex")
    suspend fun deleteFromSortIndex(conversationId: String, fromSortIndex: Int)

    /**
     * 读取指定轮次用户消息的顺序号。
     *
     * @param conversationId 会话标识
     * @param turnIndex 用户消息序号，从 0 开始
     * @return 顺序号，轮次不存在时为 null
     * @author Joker.X
     */
    @Query(
        "SELECT sortIndex FROM ai_messages WHERE conversationId = :conversationId " +
            "AND type = 'user' ORDER BY sortIndex ASC LIMIT 1 OFFSET :turnIndex"
    )
    suspend fun userSortIndex(conversationId: String, turnIndex: Int): Int?

    /**
     * 删除单条消息。
     *
     * @param id 消息标识
     * @author Joker.X
     */
    @Query("DELETE FROM ai_messages WHERE id = :id")
    suspend fun deleteById(id: String)

    /**
     * 删除指定会话的全部消息。
     *
     * @param conversationId 会话标识
     * @author Joker.X
     */
    @Query("DELETE FROM ai_messages WHERE conversationId = :conversationId")
    suspend fun deleteByConversation(conversationId: String)

    /** 清空全部消息。 */
    @Query("DELETE FROM ai_messages")
    suspend fun deleteAll()

    /**
     * 统计会话内消息数量。
     *
     * @param conversationId 会话标识
     * @return 消息条数
     * @author Joker.X
     */
    @Query("SELECT COUNT(*) FROM ai_messages WHERE conversationId = :conversationId")
    suspend fun countByConversation(conversationId: String): Int

    /**
     * 用一批消息替换会话尾部。
     *
     * 先按顺序号覆盖写入，再删除本次写入范围之后的多余行，保证一次运行的消息与内存快照一致。
     *
     * @param conversationId 会话标识
     * @param fromSortIndex 本次写入的起始顺序号
     * @param entities 待写入的消息
     * @author Joker.X
     */
    @Transaction
    suspend fun replaceFrom(conversationId: String, fromSortIndex: Int, entities: List<AiMessageEntity>) {
        upsertAll(entities)
        deleteFromSortIndex(conversationId, fromSortIndex + entities.size)
    }
}
