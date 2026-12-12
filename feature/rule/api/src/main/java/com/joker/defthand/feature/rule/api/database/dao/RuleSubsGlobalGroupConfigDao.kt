package com.joker.defthand.feature.rule.api.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsGlobalGroupConfigEntity
import kotlinx.coroutines.flow.Flow

/**
 * 全局规则组用户配置 DAO
 *
 * @author Joker.X
 */
@Dao
interface RuleSubsGlobalGroupConfigDao {

    /**
     * 观察全部全局规则组配置。
     *
     * @return 全局规则组配置 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_subs_global_group_config")
    fun queryAllFlow(): Flow<List<RuleSubsGlobalGroupConfigEntity>>

    /**
     * 查询全部全局规则组配置。
     *
     * @return 全局规则组配置列表
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_subs_global_group_config")
    suspend fun queryAll(): List<RuleSubsGlobalGroupConfigEntity>

    /**
     * 查询单条全局规则组配置。
     *
     * @param subsId 订阅 ID
     * @param groupKey 规则组键
     * @return 配置，不存在时返回 null
     * @author Joker.X
     */
    @Query(
        "SELECT * FROM rule_subs_global_group_config " +
            "WHERE subs_id = :subsId AND group_key = :groupKey"
    )
    suspend fun getConfig(subsId: Long, groupKey: Int): RuleSubsGlobalGroupConfigEntity?

    /**
     * 新增或覆盖全局规则组配置。
     *
     * @param entity 全局规则组配置
     * @author Joker.X
     */
    @Upsert
    suspend fun upsert(entity: RuleSubsGlobalGroupConfigEntity)

    /**
     * 批量新增全局规则组配置，冲突时忽略。
     *
     * @param entities 全局规则组配置列表
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(entities: List<RuleSubsGlobalGroupConfigEntity>)

    /**
     * 删除全局规则组配置。
     *
     * @param entities 全局规则组配置列表
     * @author Joker.X
     */
    @Delete
    suspend fun delete(entities: List<RuleSubsGlobalGroupConfigEntity>)

    /**
     * 删除指定订阅的全部全局规则组配置。
     *
     * @param subsId 订阅 ID
     * @author Joker.X
     */
    @Query("DELETE FROM rule_subs_global_group_config WHERE subs_id = :subsId")
    suspend fun deleteBySubsId(subsId: Long)
}
