package com.joker.defthand.feature.rule.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.joker.defthand.feature.rule.api.database.entity.RuleActionLogEntity
import kotlinx.coroutines.flow.Flow

/**
 * 规则触发记录 DAO
 *
 * @author Joker.X
 */
@Dao
interface RuleActionLogDao {

    /**
     * 写入触发记录。
     *
     * @param objects 触发记录
     * @return 新增记录主键
     * @author Joker.X
     */
    @Insert
    suspend fun insert(vararg objects: RuleActionLogEntity): List<Long>

    /**
     * 观察最近 1000 条成功执行的触发记录，按时间倒序。
     *
     * 记录表同时保存执行失败的动作，触发记录页只展示成功的命中，失败记录仅参与成功率统计。
     *
     * @return 触发记录 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_action_log WHERE success = 1 ORDER BY id DESC LIMIT 1000")
    fun query(): Flow<List<RuleActionLogEntity>>

    /**
     * 观察最近一条成功执行的触发记录。
     *
     * @return 最近触发记录 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_action_log WHERE success = 1 ORDER BY id DESC LIMIT 1")
    fun queryLatest(): Flow<RuleActionLogEntity?>

    /**
     * 观察触发记录总数。
     *
     * @return 记录总数 Flow
     * @author Joker.X
     */
    @Query("SELECT COUNT(*) FROM rule_action_log")
    fun count(): Flow<Int>

    /**
     * 观察指定时间之后写入的触发记录数。
     *
     * @param since 起始时间戳，毫秒
     * @return 区间内记录数 Flow
     * @author Joker.X
     */
    @Query("SELECT COUNT(*) FROM rule_action_log WHERE ctime >= :since")
    fun countSince(since: Long): Flow<Int>

    /**
     * 观察指定时间之后触发记录的执行统计。
     *
     * 成功次数按 `success` 列聚合，用于「我的」页面的成功率；无记录时两列均为 0。
     *
     * @param since 起始时间戳，毫秒
     * @return 总次数与成功次数的行 Flow
     * @author Joker.X
     */
    @Query(
        "SELECT COUNT(*) AS total, COUNT(CASE WHEN success = 1 THEN 1 END) AS succeeded " +
            "FROM rule_action_log WHERE ctime >= :since",
    )
    fun actionStatsSince(since: Long): Flow<ActionStatsRow>

    /**
     * 观察各应用的最近触发时间。
     *
     * 直接由触发记录聚合，用于「按最近触发」排序，无需额外记录表。
     *
     * @return 应用包名与最近触发时间的行列表
     * @author Joker.X
     */
    @Query(
        "SELECT app_id AS appId, MAX(ctime) AS lastTime FROM rule_action_log " +
            "WHERE success = 1 GROUP BY app_id",
    )
    fun recentTriggeredApps(): Flow<List<AppTriggerRow>>

    /**
     * 观察各规则组的最近触发时间。
     *
     * 用于规则组列表的「按最近触发」排序，键由订阅、应用与规则组共同决定。
     *
     * @return 订阅、应用、规则组与最近触发时间的行列表
     * @author Joker.X
     */
    @Query(
        "SELECT subs_id AS subsId, app_id AS appId, group_key AS groupKey, MAX(ctime) AS lastTime " +
            "FROM rule_action_log WHERE success = 1 GROUP BY subs_id, app_id, group_key",
    )
    fun recentGroupTriggered(): Flow<List<GroupTriggerRow>>

    /**
     * 清空全部触发记录。
     *
     * @author Joker.X
     */
    @Query("DELETE FROM rule_action_log")
    suspend fun deleteAll()

    /**
     * 删除指定订阅的全部触发记录。
     *
     * @param subsId 订阅 ID
     * @author Joker.X
     */
    @Query("DELETE FROM rule_action_log WHERE subs_id = :subsId")
    suspend fun deleteBySubsId(subsId: Long)

    /**
     * 只保留最近 500 条记录。
     *
     * @author Joker.X
     */
    @Query(
        """
        DELETE FROM rule_action_log
        WHERE (SELECT COUNT(*) FROM rule_action_log) > 500
          AND id <= (SELECT id FROM rule_action_log ORDER BY id DESC LIMIT 1 OFFSET 500)
        """,
    )
    suspend fun deleteKeepLatest()
}

/**
 * 触发记录执行统计行。
 *
 * @param total 记录总数
 * @param succeeded 执行成功的记录数
 * @author Joker.X
 */
data class ActionStatsRow(
    val total: Int,
    val succeeded: Int,
)

/**
 * 应用最近触发时间行。
 *
 * @param appId 应用包名
 * @param lastTime 最近一次触发时间，毫秒
 * @author Joker.X
 */
data class AppTriggerRow(
    val appId: String,
    val lastTime: Long,
)

/**
 * 规则组最近触发时间行。
 *
 * @param subsId 订阅 ID
 * @param appId 应用包名
 * @param groupKey 规则组键
 * @param lastTime 最近一次触发时间，毫秒
 * @author Joker.X
 */
data class GroupTriggerRow(
    val subsId: Long,
    val appId: String,
    val groupKey: Int,
    val lastTime: Long,
)
