package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.dao.SubagentSessionDao
import com.joker.defthand.feature.ai.api.database.entity.SubagentSessionEntity
import javax.inject.Inject

/**
 * 子智能体会话表 Room 数据源实现。
 *
 * @param dao 会话表访问入口
 */
internal class SubagentSessionDataSourceImpl @Inject constructor(
    private val dao: SubagentSessionDao,
) : SubagentSessionDataSource {

    override suspend fun findSession(sessionScopeKey: String, subagentId: String): SubagentSessionEntity? =
        dao.findSession(sessionScopeKey, subagentId)

    override suspend fun listSubagentIds(sessionScopeKey: String): List<String> =
        dao.listSubagentIds(sessionScopeKey)

    override suspend fun listDigests(sessionScopeKey: String, limit: Int): List<SubagentSessionEntity> =
        dao.listDigests(sessionScopeKey, limit)

    override suspend fun upsert(entity: SubagentSessionEntity) = dao.upsert(entity)

    override suspend fun delete(sessionScopeKey: String, subagentId: String) =
        dao.delete(sessionScopeKey, subagentId)

    override suspend fun deleteByScope(sessionScopeKey: String) = dao.deleteByScope(sessionScopeKey)
}
