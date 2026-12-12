package com.joker.defthand.feature.rule.api.database

import com.joker.defthand.feature.rule.api.database.dao.RuleSnapshotDao
import com.joker.defthand.feature.rule.api.database.entity.RuleSnapshotEntity
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * 规则快照数据源。
 *
 * 隔离快照 DAO，向仓库提供查询流与挂起写入、删除方法；写入后退化清理一次，避免快照表无上限增长。
 * DAO 不应暴露给上层。
 *
 * @param dao 快照 DAO
 * @author Joker.X
 */
class RuleSnapshotDataSourceImpl @Inject constructor(
    private val dao: RuleSnapshotDao,
) : RuleSnapshotDataSource {

    override fun observeSnapshots(): Flow<List<RuleSnapshotEntity>> = dao.query()

    override fun observeSnapshot(id: Long): Flow<RuleSnapshotEntity?> = dao.queryById(id)

    override suspend fun insertSnapshot(entity: RuleSnapshotEntity): Long {
        val rowId = dao.insert(entity)
        dao.deleteKeepLatest()
        return rowId
    }

    override suspend fun deleteSnapshot(id: Long) {
        dao.deleteById(id)
    }

    override suspend fun clearSnapshots() {
        dao.deleteAll()
    }

    override suspend fun queryImagePaths(): List<String> = dao.queryImagePaths()
}
