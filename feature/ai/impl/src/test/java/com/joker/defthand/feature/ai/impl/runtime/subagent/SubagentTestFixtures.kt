package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.database.entity.SubagentSessionEntity
import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import com.joker.defthand.feature.ai.api.repository.SubagentSessionRepository
import com.joker.defthand.feature.ai.api.repository.SubagentSettingsRepository
import com.joker.defthand.feature.ai.impl.state.SubagentSettingsState
import kotlinx.coroutines.CoroutineScope

/**
 * 测试用子智能体设置数据源，读写均落在内存字段。
 */
internal class FakeSubagentSettingsDataSource(
    initial: SubagentSettings? = null,
) : com.joker.defthand.feature.ai.api.datastore.SubagentSettingsStoreDataSource {

    /** 当前保存的设置。 */
    var stored: SubagentSettings? = initial

    /** 是否模拟读取失败。 */
    var failReads: Boolean = false

    override suspend fun readSettings(): SubagentSettings? {
        if (failReads) error("读取设置失败")
        return stored
    }

    override suspend fun writeSettings(settings: SubagentSettings): Result<Unit> {
        stored = settings.normalized()
        return Result.success(Unit)
    }
}

/**
 * 测试用子智能体会话仓库，使用有序映射模拟联合主键存储。
 */
internal class FakeSubagentSessionRepository : SubagentSessionRepository {

    /** 会话存储，键为作用域与实例标识。 */
    val rows = LinkedHashMap<String, SubagentSessionEntity>()

    /** 是否模拟所有操作失败。 */
    var failAll: Boolean = false

    /** 持久化调用次数。 */
    var upsertCount: Int = 0

    private fun key(scope: String, id: String): String = scope + "::" + id

    override suspend fun findSession(sessionScopeKey: String, subagentId: String): SubagentSessionEntity? {
        if (failAll) error("读取会话失败")
        return rows[key(sessionScopeKey, subagentId)]
    }

    override suspend fun listSubagentIds(sessionScopeKey: String): List<String> {
        if (failAll) error("读取会话失败")
        return rows.values
            .filter { row -> row.sessionScopeKey == sessionScopeKey }
            .sortedBy { row -> row.createdAt }
            .map { row -> row.subagentId }
    }

    override suspend fun listDigests(sessionScopeKey: String, limit: Int): List<SubagentSessionEntity> {
        if (failAll) error("读取会话失败")
        return rows.values
            .filter { row -> row.sessionScopeKey == sessionScopeKey }
            .sortedByDescending { row -> row.updatedAt }
            .take(limit)
    }

    override suspend fun upsert(entity: SubagentSessionEntity) {
        if (failAll) error("写入会话失败")
        upsertCount += 1
        rows[key(entity.sessionScopeKey, entity.subagentId)] = entity
    }

    override suspend fun delete(sessionScopeKey: String, subagentId: String) {
        if (failAll) error("删除会话失败")
        rows.remove(key(sessionScopeKey, subagentId))
    }

    override suspend fun deleteByScope(sessionScopeKey: String) {
        if (failAll) error("删除会话失败")
        rows.keys.filter { key -> key.startsWith(sessionScopeKey + "::") }.forEach { key -> rows.remove(key) }
    }
}

/**
 * 构造已关闭持久化读取的水合状态，便于同步判断。
 *
 * @param scope 应用级作用域
 * @param dataSource 设置数据源
 */
internal fun newSubagentSettingsState(
    scope: CoroutineScope,
    dataSource: FakeSubagentSettingsDataSource = FakeSubagentSettingsDataSource(),
): SubagentSettingsState = SubagentSettingsState(
    repository = SubagentSettingsRepository(dataSource),
    applicationScope = scope,
)
