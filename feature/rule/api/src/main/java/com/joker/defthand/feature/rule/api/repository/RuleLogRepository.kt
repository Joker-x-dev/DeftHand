package com.joker.defthand.feature.rule.api.repository


import com.joker.defthand.feature.rule.api.database.RuleLogDataSource
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleA11yEventLogRow
import com.joker.defthand.feature.rule.api.model.RuleActionStats
import com.joker.defthand.feature.rule.api.model.RuleActivityLogRow
import com.joker.defthand.feature.rule.api.model.TriggerRecordRow
import com.joker.defthand.feature.rule.api.model.RuleGroupType
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import com.joker.defthand.core.data.repository.AppInfoRepository

/**
 * 计算指定时刻所在自然日的起始时间戳。
 *
 * 以设备当前时区划分自然日，用于按天聚合触发记录。
 *
 * @param timeMillis 参考时刻，毫秒
 * @param zone 时区，默认取设备当前时区
 * @return 该自然日零点的毫秒时间戳
 * @author Joker.X
 */
fun startOfDayMillis(timeMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
    Instant.ofEpochMilli(timeMillis)
        .atZone(zone)
        .toLocalDate()
        .atStartOfDay(zone)
        .toInstant()
        .toEpochMilli()

/**
 * 规则记录仓库
 *
 * 把数据库中的触发记录与订阅正文、应用列表组合为可直接渲染的数据，
 * 同时向首页提供「最近命中」摘要。
 *
 * @param ruleLogDataSource 规则记录数据源
 * @param subscriptionRepository 订阅仓库
 * @author Joker.X
 */
@Singleton
class RuleLogRepository @Inject internal constructor(
    private val ruleLogDataSource: RuleLogDataSource,
    private val subscriptionRepository: SubscriptionRepository,
) {

    /**
     * 观察触发记录列表。
     *
     * @return 触发记录行 Flow，按时间倒序
     * @author Joker.X
     */
    fun observeTriggerRecords(): Flow<List<TriggerRecordRow>> = combine(
        ruleLogDataSource.observeActions(),
        subscriptionRepository.observeSubsEntries(),
        AppInfoRepository.appInfoMapFlow,
    ) { records, entries, appInfoMap ->
        val subsMap = entries.associate { it.subsItem.id to it.subscription }
        records.mapNotNull { record ->
            val subscription = subsMap[record.subsId] ?: return@mapNotNull null
            val resolved = resolveGroup(subscription, record.appId, record.groupType, record.groupKey)
                ?: return@mapNotNull null
            TriggerRecordRow(
                id = record.id,
                subsId = record.subsId,
                groupKey = record.groupKey,
                global = record.groupType == RuleGroupType.Global,
                appId = record.appId,
                appName = appInfoMap[record.appId]?.name ?: record.appId,
                groupName = resolved.first,
                ruleName = resolved.second?.getOrNull(record.ruleIndex)?.name,
                ctime = record.ctime,
            )
        }
    }

    /**
     * 观察最近一条触发记录的摘要。
     *
     * @return 摘要 Flow，无记录时为 null
     * @author Joker.X
     */
    fun observeLatestRecordDesc(): Flow<String?> = combine(
        ruleLogDataSource.observeLatestAction(),
        subscriptionRepository.observeSubsEntries(),
        AppInfoRepository.appInfoMapFlow,
    ) { record, entries, appInfoMap ->
        if (record == null) return@combine null
        val subscription = entries.firstOrNull { it.subsItem.id == record.subsId }?.subscription
            ?: return@combine null
        val groupName = resolveGroup(subscription, record.appId, record.groupType, record.groupKey)
            ?.first ?: return@combine null
        val appName = appInfoMap[record.appId]?.name ?: record.appId
        if (record.groupType == RuleGroupType.App) "$appName/$groupName" else "$groupName/$appName"
    }

    /**
     * 观察今日触发次数。
     *
     * 「今日」按设备当前时区的自然日划分，起始时刻在每次收集时确定，
     * 跨天后重新订阅即可拿到新一天的计数。
     *
     * @return 今日触发次数 Flow
     * @author Joker.X
     */
    fun observeTodayCount(): Flow<Int> = flow {
        emitAll(ruleLogDataSource.observeActionCountSince(startOfDayMillis(System.currentTimeMillis())))
    }

    /**
     * 观察今日触发次数与成功次数。
     *
     * 「今日」口径与 [observeTodayCount] 一致，成功率与次数来自同一次聚合。
     *
     * @return 今日执行统计 Flow
     * @author Joker.X
     */
    fun observeTodayActionStats(): Flow<RuleActionStats> = flow {
        emitAll(ruleLogDataSource.observeActionStatsSince(startOfDayMillis(System.currentTimeMillis())))
    }

    /**
     * 观察界面切换记录。
     *
     * @return 界面切换记录 Flow，按时间倒序
     * @author Joker.X
     */
    fun observeActivityRecords(): Flow<List<RuleActivityLogRow>> = combine(
        ruleLogDataSource.observeActivities(),
        AppInfoRepository.appInfoMapFlow,
    ) { records, appInfoMap ->
        records.map { record ->
            RuleActivityLogRow(
                id = record.id,
                appId = record.appId,
                appName = appInfoMap[record.appId]?.name ?: record.appId,
                activityId = record.activityId,
                ctime = record.ctime,
            )
        }
    }

    /**
     * 观察各应用的最近使用时间。
     *
     * 直接由界面日志聚合，无需额外记录表。
     *
     * @return 应用包名到最近使用时间的映射
     * @author Joker.X
     */
    fun observeRecentAppVisits(): Flow<Map<String, Long>> = ruleLogDataSource.observeRecentAppVisits()

    /**
     * 观察各应用的最近触发时间。
     *
     * 直接由触发记录聚合，用于「按最近触发」排序。
     *
     * @return 应用包名到最近触发时间的映射
     * @author Joker.X
     */
    fun observeRecentTriggered(): Flow<Map<String, Long>> = ruleLogDataSource.observeRecentTriggered()

    /**
     * 观察各规则组的最近触发时间。
     *
     * 键为「订阅|应用|规则组」，用于规则组列表的「按最近触发」排序。
     *
     * @return 规则组到最近触发时间的映射
     * @author Joker.X
     */
    fun observeRecentGroupTriggered(): Flow<Map<String, Long>> = ruleLogDataSource.observeRecentGroupTriggered()

    /**
     * 观察无障碍事件记录。
     *
     * @return 事件记录 Flow，按时间倒序
     * @author Joker.X
     */
    fun observeA11yEventRecords(): Flow<List<RuleA11yEventLogRow>> = combine(
        ruleLogDataSource.observeA11yEvents(),
        AppInfoRepository.appInfoMapFlow,
    ) { records, appInfoMap ->
        records.map { record ->
            RuleA11yEventLogRow(
                id = record.id,
                eventType = record.eventType,
                appName = appInfoMap[record.appId]?.name ?: record.appId,
                className = record.className,
                text = record.text,
                ctime = record.ctime,
            )
        }
    }

    /**
     * 清空全部无障碍事件记录。
     *
     * @author Joker.X
     */
    suspend fun clearA11yEventRecords() {
        ruleLogDataSource.clearA11yEvents()
    }

    /**
     * 清空全部触发记录。
     *
     * @author Joker.X
     */
    suspend fun clearTriggerRecords() {
        ruleLogDataSource.clearActions()
    }

    /**
     * 清空全部界面切换记录。
     *
     * @author Joker.X
     */
    suspend fun clearActivityRecords() {
        ruleLogDataSource.clearActivities()
    }

    /**
     * 解析记录对应的规则组名称与规则列表。
     *
     * @param subscription 所属订阅
     * @param appId 应用包名
     * @param groupType 规则组类型
     * @param groupKey 规则组键
     * @return 规则组名称与规则列表，规则组已被删除时返回 null
     * @author Joker.X
     */
    private fun resolveGroup(
        subscription: RawSubscription,
        appId: String,
        groupType: Int,
        groupKey: Int,
    ): Pair<String, List<RawSubscription.RawRuleProps>?>? =
        if (groupType == RuleGroupType.App) {
            subscription.apps.find { it.id == appId }
                ?.groups?.find { it.key == groupKey }
                ?.let { it.name to it.rules }
        } else {
            subscription.globalGroups.find { it.key == groupKey }
                ?.let { it.name to it.rules }
        }
}
