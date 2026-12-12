package com.joker.defthand.feature.rule.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.joker.defthand.feature.rule.api.database.entity.RuleA11yEventLogEntity
import kotlinx.coroutines.flow.Flow

/**
 * 无障碍事件日志 DAO
 *
 * @author Joker.X
 */
@Dao
interface RuleA11yEventLogDao {

    /**
     * 批量写入事件日志。
     *
     * @param objects 事件日志
     * @return 新增记录主键
     * @author Joker.X
     */
    @Insert
    suspend fun insert(vararg objects: RuleA11yEventLogEntity): List<Long>

    /**
     * 观察最近 1000 条事件日志，按时间倒序。
     *
     * @return 事件日志 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_a11y_event_log ORDER BY id DESC LIMIT 1000")
    fun query(): Flow<List<RuleA11yEventLogEntity>>

    /**
     * 清空全部事件日志。
     *
     * @author Joker.X
     */
    @Query("DELETE FROM rule_a11y_event_log")
    suspend fun deleteAll()

    /**
     * 只保留最近 500 条事件日志。
     *
     * @author Joker.X
     */
    @Query(
        """
        DELETE FROM rule_a11y_event_log
        WHERE (SELECT COUNT(*) FROM rule_a11y_event_log) > 500
          AND id <= (SELECT id FROM rule_a11y_event_log ORDER BY id DESC LIMIT 1 OFFSET 500)
        """,
    )
    suspend fun deleteKeepLatest()
}
