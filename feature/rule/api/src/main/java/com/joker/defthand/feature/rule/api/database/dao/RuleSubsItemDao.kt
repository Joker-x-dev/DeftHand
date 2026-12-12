package com.joker.defthand.feature.rule.api.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import kotlinx.coroutines.flow.Flow

/**
 * 订阅表 DAO
 *
 * @author Joker.X
 */
@Dao
interface RuleSubsItemDao {

    /**
     * 新增或覆盖订阅记录。
     *
     * @param item 订阅记录
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RuleSubsItemEntity)

    /**
     * 更新订阅记录。
     *
     * @param item 订阅记录
     * @author Joker.X
     */
    @Update
    suspend fun update(item: RuleSubsItemEntity)

    /**
     * 更新订阅启用状态。
     *
     * @param id 订阅 ID
     * @param enable 启用状态
     * @author Joker.X
     */
    @Query("UPDATE rule_subs_items SET enable = :enable WHERE id = :id")
    suspend fun updateEnable(id: Long, enable: Boolean)

    /**
     * 更新订阅自动更新状态。
     *
     * @param id 订阅 ID
     * @param enableUpdate 是否允许自动更新
     * @author Joker.X
     */
    @Query("UPDATE rule_subs_items SET enable_update = :enableUpdate WHERE id = :id")
    suspend fun updateEnableUpdate(id: Long, enableUpdate: Boolean)

    /**
     * 更新订阅排序序号。
     *
     * @param id 订阅 ID
     * @param order 排序序号
     * @author Joker.X
     */
    @Query("UPDATE rule_subs_items SET `order` = :order WHERE id = :id")
    suspend fun updateOrder(id: Long, order: Int)

    /**
     * 按主键删除订阅记录。
     *
     * @param id 订阅 ID
     * @author Joker.X
     */
    @Query("DELETE FROM rule_subs_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    /**
     * 删除订阅记录。
     *
     * @param item 订阅记录
     * @author Joker.X
     */
    @Delete
    suspend fun delete(item: RuleSubsItemEntity)

    /**
     * 查询全部订阅记录，按排序序号升序。
     *
     * @return 订阅记录列表
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_subs_items ORDER BY `order` ASC, id ASC")
    suspend fun queryAll(): List<RuleSubsItemEntity>

    /**
     * 观察全部订阅记录，按排序序号升序。
     *
     * @return 订阅记录 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM rule_subs_items ORDER BY `order` ASC, id ASC")
    fun queryAllFlow(): Flow<List<RuleSubsItemEntity>>
}
