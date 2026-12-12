package com.joker.defthand.feature.rule.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.joker.defthand.feature.rule.api.database.entity.RuleSnapshotEntity
import kotlinx.coroutines.flow.Flow

/**
 * 页面节点快照 DAO
 *
 * @author Joker.X
 */
@Dao
interface RuleSnapshotDao {

    /**
     * 写入快照。
     *
     * @param snapshot 快照
     * @return 新增记录主键
     * @author Joker.X
     */
    @Insert
    suspend fun insert(snapshot: RuleSnapshotEntity): Long

    /**
     * 观察全部快照，按时间倒序。
     *
     * @return 快照 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_snapshot ORDER BY id DESC")
    fun query(): Flow<List<RuleSnapshotEntity>>

    /**
     * 观察指定快照。
     *
     * @param id 快照主键
     * @return 快照 Flow，已删除时为空
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_snapshot WHERE id = :id")
    fun queryById(id: Long): Flow<RuleSnapshotEntity?>

    /**
     * 读取全部被引用的截图路径。
     *
     * @return 截图路径列表
     * @author Joker.X
     */
    @Query("SELECT image_path FROM rule_snapshot WHERE image_path IS NOT NULL")
    suspend fun queryImagePaths(): List<String>

    /**
     * 删除指定快照。
     *
     * @param id 快照主键
     * @author Joker.X
     */
    @Query("DELETE FROM rule_snapshot WHERE id = :id")
    suspend fun deleteById(id: Long)

    /**
     * 清空全部快照。
     *
     * @author Joker.X
     */
    @Query("DELETE FROM rule_snapshot")
    suspend fun deleteAll()

    /**
     * 只保留最近 20 条快照。
     *
     * @author Joker.X
     */
    @Query(
        """
        DELETE FROM rule_snapshot
        WHERE id <= (SELECT id FROM rule_snapshot ORDER BY id DESC LIMIT 1 OFFSET 20)
        """,
    )
    suspend fun deleteKeepLatest()
}
