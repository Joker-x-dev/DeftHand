package com.joker.defthand.feature.rule.api.repository

import com.joker.defthand.feature.rule.api.database.RuleLogDataSource
import com.joker.defthand.feature.rule.api.database.entity.RuleA11yEventLogEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleActionLogEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleActivityLogEntity
import com.joker.defthand.feature.rule.api.model.RuleA11yEventLogEntry
import com.joker.defthand.feature.rule.api.repository.RuleActionLogEntry
import com.joker.defthand.feature.rule.api.repository.RuleActivityLogEntry
import com.joker.defthand.feature.rule.api.repository.RuleLogRecorder
import com.joker.defthand.feature.rule.api.model.ActionResult
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 规则记录落库实现。
 *
 * 引擎只负责产出记录，写入由数据层完成。触发记录与界面记录都只保留最近若干条，
 * 每次写入后退化清理一次，避免无上限增长。
 *
 * @param dataSource 规则记录数据源
 * @author Joker.X
 */
@Singleton
class RuleLogRecorderImpl @Inject internal constructor(
    private val dataSource: RuleLogDataSource,
) : RuleLogRecorder {

    override suspend fun recordAction(entry: RuleActionLogEntry, result: ActionResult) {
        dataSource.insertAction(
            RuleActionLogEntity(
                ctime = entry.ctime,
                appId = entry.appId,
                activityId = entry.activityId,
                subsId = entry.subsId,
                subsVersion = entry.subsVersion,
                groupKey = entry.groupKey,
                groupType = entry.groupType,
                ruleIndex = entry.ruleIndex,
                ruleKey = entry.ruleKey,
                // 执行结果以引擎回传的动作为准，成功率统计依赖该字段
                success = result.result,
                costMs = entry.costMs,
            ),
        )
    }

    override suspend fun recordActivity(entries: List<RuleActivityLogEntry>) {
        dataSource.insertActivities(
            entries.map { entry ->
                RuleActivityLogEntity(
                    ctime = entry.ctime,
                    appId = entry.appId,
                    activityId = entry.activityId,
                )
            },
        )
    }

    override suspend fun recordA11yEvents(entries: List<RuleA11yEventLogEntry>) {
        dataSource.insertA11yEvents(
            entries.map { entry ->
                RuleA11yEventLogEntity(
                    ctime = entry.ctime,
                    eventType = entry.eventType,
                    appId = entry.appId,
                    className = entry.className,
                    desc = entry.desc,
                    // 文本片段以换行拼接存储，读取时再拆分，避免为列表引入额外的类型转换器
                    text = entry.text.joinToString("\n"),
                )
            },
        )
    }
}
