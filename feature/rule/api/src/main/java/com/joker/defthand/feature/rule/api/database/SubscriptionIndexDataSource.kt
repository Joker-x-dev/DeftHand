package com.joker.defthand.feature.rule.api.database

import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import kotlinx.coroutines.flow.Flow

/**
 * 订阅索引数据源契约。
 *
 * 只负责订阅索引表（排序、来源、更新时间），订阅正文由文件数据源承担。
 *
 * @author Joker.X
 */
interface SubscriptionIndexDataSource {

    /**
     * 观察订阅索引列表。
     *
     * @return 订阅索引 Flow
     * @author Joker.X
     */
    fun observeItems(): Flow<List<RuleSubsItemEntity>>

    /**
     * 查询全部订阅索引。
     *
     * @return 订阅索引列表
     * @author Joker.X
     */
    suspend fun queryItems(): List<RuleSubsItemEntity>

    /**
     * 新增或覆盖订阅索引。
     *
     * @param item 订阅索引
     * @author Joker.X
     */
    suspend fun upsertItem(item: RuleSubsItemEntity)

    /**
     * 更新订阅启用状态。
     *
     * @param id 订阅 ID
     * @param enable 是否启用
     * @author Joker.X
     */
    suspend fun updateItemEnable(id: Long, enable: Boolean)

    /**
     * 删除订阅索引。
     *
     * @param id 订阅 ID
     * @author Joker.X
     */
    suspend fun deleteItem(id: Long)
}
