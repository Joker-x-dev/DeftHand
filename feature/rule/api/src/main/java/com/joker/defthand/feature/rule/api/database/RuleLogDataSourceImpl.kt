package com.joker.defthand.feature.rule.api.database

import com.joker.defthand.feature.rule.api.database.dao.RuleA11yEventLogDao
import com.joker.defthand.feature.rule.api.database.dao.RuleActionLogDao
import com.joker.defthand.feature.rule.api.database.dao.RuleActivityLogDao
import com.joker.defthand.feature.rule.api.database.entity.RuleA11yEventLogEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleActionLogEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleActivityLogEntity
import com.joker.defthand.feature.rule.api.model.RuleActionStats
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 规则记录数据源。
 *
 * 隔离触发记录、界面切换记录与无障碍事件记录的 DAO，向仓库提供查询流与写入方法；
 * 写入后退化清理一次，避免记录表无上限增长。DAO 不应暴露给上层。
 *
 * @param actionLogDao 触发记录 DAO
 * @param activityLogDao 界面切换记录 DAO
 * @param a11yEventLogDao 无障碍事件日志 DAO
 * @author Joker.X
 */
class RuleLogDataSourceImpl @Inject constructor(
    private val actionLogDao: RuleActionLogDao,
    private val activityLogDao: RuleActivityLogDao,
    private val a11yEventLogDao: RuleA11yEventLogDao,
) : RuleLogDataSource {

    override fun observeActions(): Flow<List<RuleActionLogEntity>> = actionLogDao.query()

    override fun observeLatestAction(): Flow<RuleActionLogEntity?> = actionLogDao.queryLatest()

    override fun observeActionCountSince(since: Long): Flow<Int> = actionLogDao.countSince(since)

    override fun observeActionStatsSince(since: Long): Flow<RuleActionStats> =
        actionLogDao.actionStatsSince(since).map { row ->
            RuleActionStats(total = row.total, succeeded = row.succeeded)
        }

    override suspend fun insertAction(entity: RuleActionLogEntity) {
        actionLogDao.insert(entity)
        actionLogDao.deleteKeepLatest()
    }

    override suspend fun clearActions() {
        actionLogDao.deleteAll()
    }

    override fun observeActivities(): Flow<List<RuleActivityLogEntity>> = activityLogDao.query()

    override fun observeRecentAppVisits(): Flow<Map<String, Long>> =
        activityLogDao.recentAppVisits().map { rows ->
            rows.associate { it.appId to it.lastVisit }
        }

    override fun observeRecentTriggered(): Flow<Map<String, Long>> =
        actionLogDao.recentTriggeredApps().map { rows ->
            rows.associate { it.appId to it.lastTime }
        }

    override fun observeRecentGroupTriggered(): Flow<Map<String, Long>> =
        actionLogDao.recentGroupTriggered().map { rows ->
            rows.associate { "${it.subsId}|${it.appId}|${it.groupKey}" to it.lastTime }
        }

    override suspend fun insertActivities(entities: List<RuleActivityLogEntity>) {
        if (entities.isEmpty()) return
        activityLogDao.insert(*entities.toTypedArray())
        activityLogDao.deleteKeepLatest()
    }

    override suspend fun clearActivities() {
        activityLogDao.deleteAll()
    }

    override fun observeA11yEvents(): Flow<List<RuleA11yEventLogEntity>> = a11yEventLogDao.query()

    override suspend fun insertA11yEvents(entities: List<RuleA11yEventLogEntity>) {
        if (entities.isEmpty()) return
        a11yEventLogDao.insert(*entities.toTypedArray())
        a11yEventLogDao.deleteKeepLatest()
    }

    override suspend fun clearA11yEvents() {
        a11yEventLogDao.deleteAll()
    }
}
