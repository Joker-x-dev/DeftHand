package com.joker.defthand.feature.ai.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.joker.defthand.feature.ai.api.database.entity.SubagentSessionEntity

/**
 * 子智能体会话表访问入口。
 */
@Dao
interface SubagentSessionDao {

    /**
     * 写入或更新一条子智能体会话记录。
     *
     * @param entity 会话记录
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SubagentSessionEntity)

    /**
     * 查询指定会话作用域内的单个子智能体会话。
     *
     * @param sessionScopeKey 会话作用域键
     * @param subagentId 子智能体标识
     * @return 会话记录，不存在时为 null
     */
    @Query("SELECT * FROM subagent_sessions WHERE sessionScopeKey = :sessionScopeKey AND subagentId = :subagentId LIMIT 1")
    suspend fun findSession(sessionScopeKey: String, subagentId: String): SubagentSessionEntity?

    /**
     * 列出指定会话作用域内已登记的子智能体标识。
     *
     * @param sessionScopeKey 会话作用域键
     * @return 按创建时间排序的子智能体标识
     */
    @Query("SELECT subagentId FROM subagent_sessions WHERE sessionScopeKey = :sessionScopeKey ORDER BY createdAt ASC")
    suspend fun listSubagentIds(sessionScopeKey: String): List<String>

    /**
     * 读取最近更新的会话摘要行，用于生成上下文压缩后的可续接索引。
     *
     * @param sessionScopeKey 会话作用域键
     * @param limit 最多返回条数
     * @return 按更新时间倒序排列的会话记录
     */
    @Query("SELECT * FROM subagent_sessions WHERE sessionScopeKey = :sessionScopeKey ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun listDigests(sessionScopeKey: String, limit: Int): List<SubagentSessionEntity>

    /**
     * 删除指定会话作用域内的全部子智能体会话。
     *
     * @param sessionScopeKey 会话作用域键
     */
    @Query("DELETE FROM subagent_sessions WHERE sessionScopeKey = :sessionScopeKey")
    suspend fun deleteByScope(sessionScopeKey: String)

    /**
     * 删除指定会话作用域内的单个子智能体会话。
     *
     * @param sessionScopeKey 会话作用域键
     * @param subagentId 子智能体标识
     */
    @Query("DELETE FROM subagent_sessions WHERE sessionScopeKey = :sessionScopeKey AND subagentId = :subagentId")
    suspend fun delete(sessionScopeKey: String, subagentId: String)

    /**
     * 清空全部子智能体会话。
     */
    @Query("DELETE FROM subagent_sessions")
    suspend fun deleteAll()
}
