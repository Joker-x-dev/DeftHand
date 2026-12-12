package com.joker.defthand.feature.rule.api.database

import com.joker.defthand.feature.rule.api.database.entity.RuleA11yEventLogEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleActionLogEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleActivityLogEntity
import com.joker.defthand.feature.rule.api.model.RuleActionStats
import kotlinx.coroutines.flow.Flow

/**
 * 规则记录数据源契约。
 *
 * 与网络、键值存储、文件存储数据源写法一致：接口对外提供能力，实现由 Hilt 绑定，
 * 其他模块统一通过仓库取用数据。
 *
 * @author Joker.X
 */
interface RuleLogDataSource {

    /**
     * 观察触发记录，按时间倒序。
     *
     * @return 触发记录 Flow
     * @author Joker.X
     */
    fun observeActions(): Flow<List<RuleActionLogEntity>>

    /**
     * 观察最近一条触发记录。
     *
     * @return 最近一条触发记录 Flow
     * @author Joker.X
     */
    fun observeLatestAction(): Flow<RuleActionLogEntity?>

    /**
     * 观察指定时刻之后触发记录的数量。
     *
     * @param since 起始时间戳，毫秒
     * @return 记录数量 Flow
     * @author Joker.X
     */
    fun observeActionCountSince(since: Long): Flow<Int>

    /**
     * 观察指定时刻之后触发记录的执行统计。
     *
     * @param since 起始时间戳，毫秒
     * @return 执行统计 Flow
     * @author Joker.X
     */
    fun observeActionStatsSince(since: Long): Flow<RuleActionStats>

    /**
     * 写入一条触发记录并清理超额记录。
     *
     * @param entity 触发记录实体
     * @author Joker.X
     */
    suspend fun insertAction(entity: RuleActionLogEntity)

    /** 清空全部触发记录。 */
    suspend fun clearActions()

    /**
     * 观察界面切换记录，按时间倒序。
     *
     * @return 界面切换记录 Flow
     * @author Joker.X
     */
    fun observeActivities(): Flow<List<RuleActivityLogEntity>>

    /**
     * 观察各应用的最近使用时间，键为包名。
     *
     * @return 应用包名到最近使用时间的映射 Flow
     * @author Joker.X
     */
    fun observeRecentAppVisits(): Flow<Map<String, Long>>

    /**
     * 观察各应用的最近触发时间，键为包名。
     *
     * @return 应用包名到最近触发时间的映射 Flow
     * @author Joker.X
     */
    fun observeRecentTriggered(): Flow<Map<String, Long>>

    /**
     * 观察各规则组的最近触发时间，键为「订阅|应用|规则组」。
     *
     * @return 规则组标识到最近触发时间的映射 Flow
     * @author Joker.X
     */
    fun observeRecentGroupTriggered(): Flow<Map<String, Long>>

    /**
     * 写入一批界面切换记录并清理超额记录。
     *
     * @param entities 界面切换记录实体
     * @author Joker.X
     */
    suspend fun insertActivities(entities: List<RuleActivityLogEntity>)

    /** 清空全部界面切换记录。 */
    suspend fun clearActivities()

    /**
     * 观察无障碍事件记录，按时间倒序。
     *
     * @return 无障碍事件记录 Flow
     * @author Joker.X
     */
    fun observeA11yEvents(): Flow<List<RuleA11yEventLogEntity>>

    /**
     * 写入一批无障碍事件记录并清理超额记录。
     *
     * @param entities 无障碍事件记录实体
     * @author Joker.X
     */
    suspend fun insertA11yEvents(entities: List<RuleA11yEventLogEntity>)

    /** 清空全部无障碍事件记录。 */
    suspend fun clearA11yEvents()
}
