package com.joker.defthand.feature.rule.api.database

import com.joker.defthand.feature.rule.api.database.dao.RuleSubsAppConfigDao
import com.joker.defthand.feature.rule.api.database.dao.RuleSubsAppGroupConfigDao
import com.joker.defthand.feature.rule.api.database.dao.RuleSubsCategoryConfigDao
import com.joker.defthand.feature.rule.api.database.dao.RuleSubsGlobalGroupConfigDao
import com.joker.defthand.feature.rule.api.database.dao.RuleSubsItemDao
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppGroupConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsCategoryConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsGlobalGroupConfigEntity
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 订阅配置聚合数据源。
 *
 * 汇总订阅索引与四张用户配置表，向规则引擎提供单次一致读取，向页面提供读写入口。
 * 本层只做聚合与原子写入，不决定规则是否生效。
 *
 * @param subsItemDao 订阅索引 DAO
 * @param appConfigDao 应用配置 DAO
 * @param categoryConfigDao 类别配置 DAO
 * @param appGroupConfigDao 应用规则组配置 DAO
 * @param globalGroupConfigDao 全局规则组配置 DAO
 * @author Joker.X
 */
class RuleSubsConfigStoreImpl @Inject constructor(
    private val subsItemDao: RuleSubsItemDao,
    private val appConfigDao: RuleSubsAppConfigDao,
    private val categoryConfigDao: RuleSubsCategoryConfigDao,
    private val appGroupConfigDao: RuleSubsAppGroupConfigDao,
    private val globalGroupConfigDao: RuleSubsGlobalGroupConfigDao,
) : RuleSubsConfigStore {

    /**
     * 规则组配置的写入互斥锁。
     *
     * 应用与全局规则组配置是「读取现有配置 → 变换 → 写回」的读改写流程，
     * 并发写入同一规则组时后写者会基于过期快照覆盖前写者。
     */
    private val groupConfigWriteMutex = Mutex()

    override fun observe(): Flow<RuleSubsConfigSnapshot> {
        return combine(
            subsItemDao.queryAllFlow(),
            appConfigDao.queryAllFlow(),
            categoryConfigDao.queryAllFlow(),
            appGroupConfigDao.queryAllFlow(),
            globalGroupConfigDao.queryAllFlow(),
        ) { subsItems, appConfigs, categoryConfigs, appGroupConfigs, globalGroupConfigs ->
            RuleSubsConfigSnapshot(
                subsItems = subsItems,
                appConfigs = appConfigs,
                categoryConfigs = categoryConfigs,
                appGroupConfigs = appGroupConfigs,
                globalGroupConfigs = globalGroupConfigs,
            )
        }.distinctUntilChanged().flowOn(Dispatchers.IO)
    }

    override suspend fun capture(): RuleSubsConfigSnapshot = withContext(Dispatchers.IO) {
        RuleSubsConfigSnapshot(
            subsItems = subsItemDao.queryAll(),
            appConfigs = appConfigDao.queryAll(),
            categoryConfigs = categoryConfigDao.queryAll(),
            appGroupConfigs = appGroupConfigDao.queryAll(),
            globalGroupConfigs = globalGroupConfigDao.queryAll(),
        )
    }

    override suspend fun updateSubsEnable(id: Long, enable: Boolean) = withContext(Dispatchers.IO) {
        subsItemDao.updateEnable(id, enable)
    }

    override suspend fun updateSubsEnableUpdate(id: Long, enableUpdate: Boolean) =
        withContext(Dispatchers.IO) {
            subsItemDao.updateEnableUpdate(id, enableUpdate)
        }

    override suspend fun updateAppConfig(subsId: Long, appId: String, enable: Boolean) =
        withContext(Dispatchers.IO) {
            appConfigDao.upsert(RuleSubsAppConfigEntity(subsId, appId, enable))
        }

    override suspend fun updateCategoryConfig(subsId: Long, categoryKey: Int, enable: Boolean?) =
        withContext(Dispatchers.IO) {
            categoryConfigDao.upsert(RuleSubsCategoryConfigEntity(subsId, categoryKey, enable))
        }

    override suspend fun updateAppGroupConfig(
        subsId: Long,
        appId: String,
        groupKey: Int,
        transform: (RuleSubsAppGroupConfigEntity) -> RuleSubsAppGroupConfigEntity,
    ) = withContext(Dispatchers.IO) {
        groupConfigWriteMutex.withLock {
            val current = appGroupConfigDao.getConfig(subsId, appId, groupKey)
                ?: RuleSubsAppGroupConfigEntity(subsId = subsId, appId = appId, groupKey = groupKey)
            val next = transform(current)
            require(next.subsId == subsId && next.appId == appId && next.groupKey == groupKey) {
                "应用规则组配置的订阅、应用与规则组键不可修改"
            }
            if (next != current) appGroupConfigDao.upsert(next)
        }
    }

    override suspend fun updateGlobalGroupConfig(
        subsId: Long,
        groupKey: Int,
        transform: (RuleSubsGlobalGroupConfigEntity) -> RuleSubsGlobalGroupConfigEntity,
    ) = withContext(Dispatchers.IO) {
        groupConfigWriteMutex.withLock {
            val current = globalGroupConfigDao.getConfig(subsId, groupKey)
                ?: RuleSubsGlobalGroupConfigEntity(subsId = subsId, groupKey = groupKey)
            val next = transform(current)
            require(next.subsId == subsId && next.groupKey == groupKey) {
                "全局规则组配置的订阅与规则组键不可修改"
            }
            if (next != current) globalGroupConfigDao.upsert(next)
        }
    }

    override suspend fun cleanupObsoleteConfigs(
        subsId: Long,
        appGroupKeys: Map<String, Set<Int>>,
        globalGroupKeys: Set<Int>,
    ) = withContext(Dispatchers.IO) {
        val appConfigs = appGroupConfigDao.queryAll().filter { it.subsId == subsId }
        val obsoleteAppConfigs = appConfigs.filter { config ->
            appGroupKeys[config.appId]?.contains(config.groupKey) != true
        }
        if (obsoleteAppConfigs.isNotEmpty()) appGroupConfigDao.delete(obsoleteAppConfigs)
        val globalConfigs = globalGroupConfigDao.queryAll()
            .filter { it.subsId == subsId && it.groupKey !in globalGroupKeys }
        if (globalConfigs.isNotEmpty()) globalGroupConfigDao.delete(globalConfigs)
    }

    override suspend fun deleteBySubsId(subsId: Long) = withContext(Dispatchers.IO) {
        appConfigDao.deleteBySubsId(subsId)
        categoryConfigDao.deleteBySubsId(subsId)
        appGroupConfigDao.deleteBySubsId(subsId)
        globalGroupConfigDao.deleteBySubsId(subsId)
    }
}
