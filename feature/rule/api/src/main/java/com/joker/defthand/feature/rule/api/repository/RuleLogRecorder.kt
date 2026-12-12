package com.joker.defthand.feature.rule.api.repository

import com.joker.defthand.feature.rule.api.model.ActionResult
import com.joker.defthand.feature.rule.api.model.RuleA11yEventLogEntry

/**
 * 规则触发记录。
 *
 * @param appId 触发时的应用包名
 * @param activityId 触发时的界面名
 * @param subsId 所属订阅 ID
 * @param subsVersion 触发时的订阅版本
 * @param groupKey 所属规则组键
 * @param groupType 规则组类型，取值见 [com.joker.defthand.feature.rule.api.model.RuleGroupType]
 * @param ruleIndex 规则在规则组内的下标
 * @param ruleKey 规则键
 * @param costMs 动作执行耗时，毫秒
 * @param ctime 触发时间
 * @author Joker.X
 */
data class RuleActionLogEntry(
    val appId: String,
    val activityId: String?,
    val subsId: Long,
    val subsVersion: Int,
    val groupKey: Int,
    val groupType: Int,
    val ruleIndex: Int,
    val ruleKey: Int?,
    val costMs: Long,
    val ctime: Long,
)

/**
 * 顶层活动记录。
 *
 * @param appId 应用包名
 * @param activityId 界面名
 * @param ctime 记录时间
 * @author Joker.X
 */
data class RuleActivityLogEntry(
    val appId: String,
    val activityId: String?,
    val ctime: Long,
)

/**
 * 规则记录写入器。
 *
 * 触发记录与活动记录需要落库，但数据库实现不属于引擎职责，因此以接口解耦，
 * 由数据层在初始化时注册实现；未注册时记录直接丢弃。
 *
 * @author Joker.X
 */
interface RuleLogRecorder {
    /**
     * 写入一条规则触发记录。
     *
     * @param entry 触发记录
     * @param result 动作执行结果
     * @author Joker.X
     */
    suspend fun recordAction(entry: RuleActionLogEntry, result: ActionResult)

    /**
     * 写入一批顶层活动记录。
     *
     * @param entries 顶层活动记录
     * @author Joker.X
     */
    suspend fun recordActivity(entries: List<RuleActivityLogEntry>)

    /**
     * 写入一批无障碍事件记录。
     *
     * @param entries 无障碍事件记录
     * @author Joker.X
     */
    suspend fun recordA11yEvents(entries: List<RuleA11yEventLogEntry>)
}

/**
 * 规则记录写入器注册表。
 *
 * @author Joker.X
 */
object RuleLogRecorderRegistry {
    /** 当前注册的写入器。 */
    var recorder: RuleLogRecorder? = null
        private set

    /**
     * 注册写入器。
     *
     * @param recorder 写入器实现
     * @author Joker.X
     */
    fun register(recorder: RuleLogRecorder) {
        this.recorder = recorder
    }
}
