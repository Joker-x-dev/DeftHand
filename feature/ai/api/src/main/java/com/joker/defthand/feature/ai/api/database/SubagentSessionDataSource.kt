package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.entity.SubagentSessionEntity

/**
 * 子智能体会话表数据源契约。
 */
interface SubagentSessionDataSource {

    /**
     * 读取指定作用域内的单个会话。
     *
     * @param sessionScopeKey 会话作用域键
     * @param subagentId 子智能体标识
     * @return 会话记录，不存在时为 null
     */
    suspend fun findSession(sessionScopeKey: String, subagentId: String): SubagentSessionEntity?

    /**
     * 列出指定作用域内的子智能体标识。
     *
     * @param sessionScopeKey 会话作用域键
     * @return 子智能体标识列表
     */
    suspend fun listSubagentIds(sessionScopeKey: String): List<String>

    /**
     * 读取指定作用域内的最近会话摘要行。
     *
     * @param sessionScopeKey 会话作用域键
     * @param limit 最多返回条数
     * @return 会话记录列表
     */
    suspend fun listDigests(sessionScopeKey: String, limit: Int): List<SubagentSessionEntity>

    /**
     * 写入或更新会话记录。
     *
     * @param entity 会话记录
     */
    suspend fun upsert(entity: SubagentSessionEntity)

    /**
     * 删除指定作用域内的单个会话。
     *
     * @param sessionScopeKey 会话作用域键
     * @param subagentId 子智能体标识
     */
    suspend fun delete(sessionScopeKey: String, subagentId: String)

    /**
     * 删除指定作用域内的全部会话。
     *
     * @param sessionScopeKey 会话作用域键
     */
    suspend fun deleteByScope(sessionScopeKey: String)
}
