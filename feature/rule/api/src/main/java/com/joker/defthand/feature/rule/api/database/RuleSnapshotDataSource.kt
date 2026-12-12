package com.joker.defthand.feature.rule.api.database

import com.joker.defthand.feature.rule.api.database.entity.RuleSnapshotEntity
import kotlinx.coroutines.flow.Flow

/**
 * 规则快照数据源契约。
 *
 * 与网络、键值存储、文件存储数据源写法一致：接口对外提供能力，实现由 Hilt 绑定，
 * 其他模块统一通过仓库取用数据。
 *
 * @author Joker.X
 */
interface RuleSnapshotDataSource {

    /**
     * 观察全部快照，按时间倒序。
     *
     * @return 快照列表 Flow
     * @author Joker.X
     */
    fun observeSnapshots(): Flow<List<RuleSnapshotEntity>>

    /**
     * 观察指定快照。
     *
     * @param id 快照主键
     * @return 快照 Flow
     * @author Joker.X
     */
    fun observeSnapshot(id: Long): Flow<RuleSnapshotEntity?>

    /**
     * 写入一条快照并清理超额记录。
     *
     * @param entity 快照实体
     * @return 插入后的行 ID
     * @author Joker.X
     */
    suspend fun insertSnapshot(entity: RuleSnapshotEntity): Long

    /**
     * 删除指定快照。
     *
     * @param id 快照主键
     * @author Joker.X
     */
    suspend fun deleteSnapshot(id: Long)

    /** 清空全部快照。 */
    suspend fun clearSnapshots()

    /**
     * 读取全部快照图片路径，用于清理孤立文件。
     *
     * @return 图片路径列表
     * @author Joker.X
     */
    suspend fun queryImagePaths(): List<String>
}
