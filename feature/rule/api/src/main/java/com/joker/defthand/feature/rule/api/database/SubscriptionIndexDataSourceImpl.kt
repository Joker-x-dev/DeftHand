package com.joker.defthand.feature.rule.api.database

import com.joker.defthand.feature.rule.api.database.dao.RuleSubsItemDao
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/**
 * 订阅索引数据源。
 *
 * 隔离订阅索引 DAO，订阅正文的读写由文件数据源承担。
 *
 * @param subsItemDao 订阅索引 DAO
 * @author Joker.X
 */
class SubscriptionIndexDataSourceImpl @Inject constructor(
    private val subsItemDao: RuleSubsItemDao,
) : SubscriptionIndexDataSource {

    override fun observeItems(): Flow<List<RuleSubsItemEntity>> = subsItemDao.queryAllFlow()

    override suspend fun queryItems(): List<RuleSubsItemEntity> = subsItemDao.queryAll()

    override suspend fun upsertItem(item: RuleSubsItemEntity) {
        subsItemDao.upsert(item)
    }

    override suspend fun updateItemEnable(id: Long, enable: Boolean) {
        subsItemDao.updateEnable(id, enable)
    }

    override suspend fun deleteItem(id: Long) {
        subsItemDao.deleteById(id)
    }
}
