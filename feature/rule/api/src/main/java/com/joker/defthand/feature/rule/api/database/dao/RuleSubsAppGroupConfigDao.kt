package com.joker.defthand.feature.rule.api.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppGroupConfigEntity
import kotlinx.coroutines.flow.Flow

/**
 * 应用规则组用户配置 DAO
 *
 * @author Joker.X
 */
@Dao
interface RuleSubsAppGroupConfigDao {

    /**
     * 观察全部应用规则组配置。
     *
     * @return 应用规则组配置 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_subs_app_group_config")
    fun queryAllFlow(): Flow<List<RuleSubsAppGroupConfigEntity>>

    /**
     * 查询全部应用规则组配置。
     *
     * @return 应用规则组配置列表
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_subs_app_group_config")
    suspend fun queryAll(): List<RuleSubsAppGroupConfigEntity>

    /**
     * 查询单条应用规则组配置。
     *
     * @param subsId 订阅 ID
     * @param appId 应用包名
     * @param groupKey 规则组键
     * @return 配置，不存在时返回 null
     * @author Joker.X
     */
    @Query(
        "SELECT * FROM rule_subs_app_group_config " +
            "WHERE subs_id = :subsId AND app_id = :appId AND group_key = :groupKey"
    )
    suspend fun getConfig(subsId: Long, appId: String, groupKey: Int): RuleSubsAppGroupConfigEntity?

    /**
     * 新增或覆盖应用规则组配置。
     *
     * @param entity 应用规则组配置
     * @author Joker.X
     */
    @Upsert
    suspend fun upsert(entity: RuleSubsAppGroupConfigEntity)

    /**
     * 批量新增应用规则组配置，冲突时忽略。
     *
     * @param entities 应用规则组配置列表
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(entities: List<RuleSubsAppGroupConfigEntity>)

    /**
     * 删除应用规则组配置。
     *
     * @param entities 应用规则组配置列表
     * @author Joker.X
     */
    @Delete
    suspend fun delete(entities: List<RuleSubsAppGroupConfigEntity>)

    /**
     * 删除指定订阅的全部应用规则组配置。
     *
     * @param subsId 订阅 ID
     * @author Joker.X
     */
    @Query("DELETE FROM rule_subs_app_group_config WHERE subs_id = :subsId")
    suspend fun deleteBySubsId(subsId: Long)
}
