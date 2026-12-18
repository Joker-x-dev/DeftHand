package com.joker.defthand.feature.ai.api.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.joker.defthand.feature.ai.api.database.entity.ScheduledTaskEntity
import com.joker.defthand.feature.ai.api.database.entity.ScheduledTaskRunEntity
import kotlinx.coroutines.flow.Flow

/** 定时任务与运行记录的本地数据访问。 */
@Dao
interface ScheduledTaskDao {
    /** 观察全部任务：启用优先、按下次触发时间升序、同时间按更新时间倒序。 */
    @Query("SELECT * FROM scheduled_tasks ORDER BY enabled DESC, COALESCE(next_run_at, 9223372036854775807) ASC, updated_at DESC")
    fun observeTasks(): Flow<List<ScheduledTaskEntity>>

    /** 观察单个任务。 */
    @Query("SELECT * FROM scheduled_tasks WHERE id = :taskId LIMIT 1")
    fun observeTask(taskId: String): Flow<ScheduledTaskEntity?>

    /** 读取全部任务快照。 */
    @Query("SELECT * FROM scheduled_tasks ORDER BY enabled DESC, COALESCE(next_run_at, 9223372036854775807) ASC, updated_at DESC")
    suspend fun allTasks(): List<ScheduledTaskEntity>

    /** 读取单个任务快照。 */
    @Query("SELECT * FROM scheduled_tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTask(taskId: String): ScheduledTaskEntity?

    /** 读取最近到期的已启用任务，用于单一主闹钟对账。 */
    @Query("SELECT * FROM scheduled_tasks WHERE enabled = 1 AND next_run_at IS NOT NULL ORDER BY next_run_at ASC LIMIT 1")
    suspend fun nextEnabledTask(): ScheduledTaskEntity?

    /** 读取指定时刻已到期的全部启用任务，按触发时间升序。 */
    @Query("SELECT * FROM scheduled_tasks WHERE enabled = 1 AND next_run_at IS NOT NULL AND next_run_at <= :nowMs ORDER BY next_run_at ASC")
    suspend fun dueTasks(nowMs: Long): List<ScheduledTaskEntity>

    /** 写入或覆盖任务。 */
    @Upsert
    suspend fun upsertTask(entity: ScheduledTaskEntity)

    /** 只更新任务小记事本及其更新时间，不触碰任务配置与排期。 */
    @Query("UPDATE scheduled_tasks SET memo = :memo, memo_updated_at = :updatedAt, updated_at = :updatedAt WHERE id = :taskId")
    suspend fun updateMemo(taskId: String, memo: String, updatedAt: Long)

    /** 回写专属频道的归档会话标识，不触碰任务配置与排期。 */
    @Query("UPDATE scheduled_tasks SET dedicated_conversation_key = :conversationKey, updated_at = :updatedAt WHERE id = :taskId")
    suspend fun updateDedicatedConversationKey(taskId: String, conversationKey: String, updatedAt: Long)

    /** 更新运行记录的送达标记。 */
    @Query("UPDATE scheduled_task_runs SET notified = :notified WHERE id = :runId")
    suspend fun updateRunNotified(runId: String, notified: Boolean)

    /** 删除任务，运行记录随外键级联删除。 */
    @Query("DELETE FROM scheduled_tasks WHERE id = :taskId")
    suspend fun deleteTask(taskId: String)

    /** 观察单个任务的运行记录，最新在前。 */
    @Query("SELECT * FROM scheduled_task_runs WHERE task_id = :taskId ORDER BY started_at DESC LIMIT :limit")
    fun observeRuns(taskId: String, limit: Int = 50): Flow<List<ScheduledTaskRunEntity>>

    /** 读取单个任务的运行记录，最新在前。 */
    @Query("SELECT * FROM scheduled_task_runs WHERE task_id = :taskId ORDER BY started_at DESC LIMIT :limit")
    suspend fun listRuns(taskId: String, limit: Int = 50): List<ScheduledTaskRunEntity>

    /** 读取单条运行记录。 */
    @Query("SELECT * FROM scheduled_task_runs WHERE id = :runId LIMIT 1")
    suspend fun getRun(runId: String): ScheduledTaskRunEntity?

    /** 读取仍处于运行中的记录，用于进程重启后的中断收尾。 */
    @Query("SELECT * FROM scheduled_task_runs WHERE status = 'running'")
    suspend fun runningRuns(): List<ScheduledTaskRunEntity>

    /** 写入或覆盖运行记录。 */
    @Upsert
    suspend fun upsertRun(entity: ScheduledTaskRunEntity)

    /** 保留每个任务最新的若干条运行记录，清理更早的历史。 */
    @Query(
        "DELETE FROM scheduled_task_runs WHERE task_id = :taskId AND id NOT IN (" +
            "SELECT id FROM scheduled_task_runs WHERE task_id = :taskId ORDER BY started_at DESC LIMIT :keepCount" +
            ")"
    )
    suspend fun trimRuns(taskId: String, keepCount: Int = 100)
}
