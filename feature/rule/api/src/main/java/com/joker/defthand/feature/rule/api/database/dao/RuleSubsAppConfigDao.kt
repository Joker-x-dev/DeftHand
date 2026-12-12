package com.joker.defthand.feature.rule.api.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppConfigEntity
import kotlinx.coroutines.flow.Flow

/**
 * 订阅内应用启用配置 DAO
 *
 * @author Joker.X
 */
@Dao
interface RuleSubsAppConfigDao {

    /**
     * 观察全部应用配置。
     *
     * @return 应用配置 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_subs_app_config")
    fun queryAllFlow(): Flow<List<RuleSubsAppConfigEntity>>

    /**
     * 查询全部应用配置。
     *
     * @return 应用配置列表
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_subs_app_config")
    suspend fun queryAll(): List<RuleSubsAppConfigEntity>

    /**
     * 新增或覆盖应用配置。
     *
     * @param entity 应用配置
     * @author Joker.X
     */
    @Upsert
    suspend fun upsert(entity: RuleSubsAppConfigEntity)

    /**
     * 批量新增应用配置，冲突时忽略。
     *
     * @param entities 应用配置列表
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(entities: List<RuleSubsAppConfigEntity>)

    /**
     * 删除应用配置。
     *
     * @param entities 应用配置列表
     * @author Joker.X
     */
    @Delete
    suspend fun delete(entities: List<RuleSubsAppConfigEntity>)

    /**
     * 删除指定订阅的全部应用配置。
     *
     * @param subsId 订阅 ID
     * @author Joker.X
     */
    @Query("DELETE FROM rule_subs_app_config WHERE subs_id = :subsId")
    suspend fun deleteBySubsId(subsId: Long)
}
