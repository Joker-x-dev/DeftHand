package com.joker.defthand.feature.rule.api.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsCategoryConfigEntity
import kotlinx.coroutines.flow.Flow

/**
 * 订阅内规则类别配置 DAO
 *
 * @author Joker.X
 */
@Dao
interface RuleSubsCategoryConfigDao {

    /**
     * 观察全部类别配置。
     *
     * @return 类别配置 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_subs_category_config")
    fun queryAllFlow(): Flow<List<RuleSubsCategoryConfigEntity>>

    /**
     * 查询全部类别配置。
     *
     * @return 类别配置列表
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_subs_category_config")
    suspend fun queryAll(): List<RuleSubsCategoryConfigEntity>

    /**
     * 新增或覆盖类别配置。
     *
     * @param entity 类别配置
     * @author Joker.X
     */
    @Upsert
    suspend fun upsert(entity: RuleSubsCategoryConfigEntity)

    /**
     * 批量新增类别配置，冲突时忽略。
     *
     * @param entities 类别配置列表
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(entities: List<RuleSubsCategoryConfigEntity>)

    /**
     * 删除类别配置。
     *
     * @param entities 类别配置列表
     * @author Joker.X
     */
    @Delete
    suspend fun delete(entities: List<RuleSubsCategoryConfigEntity>)

    /**
     * 删除指定订阅的全部类别配置。
     *
     * @param subsId 订阅 ID
     * @author Joker.X
     */
    @Query("DELETE FROM rule_subs_category_config WHERE subs_id = :subsId")
    suspend fun deleteBySubsId(subsId: Long)
}
