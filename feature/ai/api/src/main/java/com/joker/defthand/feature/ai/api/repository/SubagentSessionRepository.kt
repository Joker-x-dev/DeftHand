package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.database.entity.SubagentSessionEntity

/**
 * 子智能体会话仓库契约。
 *
 * 运行时只经本仓库读取与落盘会话上下文，不直接依赖 Room；实现失败由调用方决定是否回落内存态。
 */
interface SubagentSessionRepository {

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
     * 读取指定作用域内最近更新的会话摘要行。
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
