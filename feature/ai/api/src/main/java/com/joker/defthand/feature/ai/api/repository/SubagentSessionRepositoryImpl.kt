package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.database.SubagentSessionDataSource
import com.joker.defthand.feature.ai.api.database.entity.SubagentSessionEntity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 子智能体会话仓库实现。
 *
 * @param dataSource 子智能体会话表数据源
 */
@Singleton
internal class SubagentSessionRepositoryImpl @Inject constructor(
    private val dataSource: SubagentSessionDataSource,
) : SubagentSessionRepository {

    override suspend fun findSession(sessionScopeKey: String, subagentId: String): SubagentSessionEntity? =
        dataSource.findSession(sessionScopeKey, subagentId)

    override suspend fun listSubagentIds(sessionScopeKey: String): List<String> =
        dataSource.listSubagentIds(sessionScopeKey)

    override suspend fun listDigests(sessionScopeKey: String, limit: Int): List<SubagentSessionEntity> =
        dataSource.listDigests(sessionScopeKey, limit)

    override suspend fun upsert(entity: SubagentSessionEntity) = dataSource.upsert(entity)

    override suspend fun delete(sessionScopeKey: String, subagentId: String) =
        dataSource.delete(sessionScopeKey, subagentId)

    override suspend fun deleteByScope(sessionScopeKey: String) = dataSource.deleteByScope(sessionScopeKey)
}
