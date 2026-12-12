package com.joker.defthand.feature.rule.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.joker.defthand.feature.rule.api.database.entity.RuleActivityLogEntity
import kotlinx.coroutines.flow.Flow

/**
 * 界面切换记录 DAO
 *
 * @author Joker.X
 */
@Dao
interface RuleActivityLogDao {

    /**
     * 批量写入界面切换记录。
     *
     * @param objects 界面切换记录
     * @return 新增记录主键
     * @author Joker.X
     */
    @Insert
    suspend fun insert(vararg objects: RuleActivityLogEntity): List<Long>

    /**
     * 观察最近 1000 条界面切换记录，按时间倒序。
     *
     * @return 界面切换记录 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_activity_log ORDER BY id DESC LIMIT 1000")
    fun query(): Flow<List<RuleActivityLogEntity>>

    /**
     * 按应用聚合最后一次顶层活动时间，用于「最近使用」排序。
     *
     * @return 应用与最近使用时间 Flow
     * @author Joker.X
     */
    @Query("SELECT app_id AS appId, MAX(ctime) AS lastVisit FROM rule_activity_log GROUP BY app_id")
    fun recentAppVisits(): Flow<List<AppVisitRow>>

    /**
     * 清空全部界面切换记录。
     *
     * @author Joker.X
     */
    @Query("DELETE FROM rule_activity_log")
    suspend fun deleteAll()

    /**
     * 只保留最近 500 条记录。
     *
     * @author Joker.X
     */
    @Query(
        """
        DELETE FROM rule_activity_log
        WHERE (SELECT COUNT(*) FROM rule_activity_log) > 500
          AND id <= (SELECT id FROM rule_activity_log ORDER BY id DESC LIMIT 1 OFFSET 500)
        """,
    )
    suspend fun deleteKeepLatest()
}

/**
 * 应用最近使用记录
 *
 * @param appId 应用包名
 * @param lastVisit 最后一次顶层活动时间
 * @author Joker.X
 */
data class AppVisitRow(
    val appId: String,
    val lastVisit: Long,
)
