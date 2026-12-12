package com.joker.defthand.feature.demo.api.database

import com.joker.defthand.feature.demo.api.model.DemoItem
import kotlinx.coroutines.flow.Flow

/**
 * Demo 数据源契约。
 *
 * 与网络、键值存储、文件存储数据源写法一致：接口对外提供能力，实现由 Hilt 绑定，
 * 其他模块统一通过仓库取用数据。
 *
 * @author Joker.X
 */
interface DemoDataSource {

    /**
     * 新增一条记录。
     *
     * @param title 标题
     * @param description 描述
     * @return 新建记录的 ID
     * @author Joker.X
     */
    suspend fun createItem(title: String, description: String = ""): Long

    /**
     * 更新记录，同时刷新更新时间。
     *
     * @param item 待更新记录
     * @author Joker.X
     */
    suspend fun updateItem(item: DemoItem)

    /**
     * 根据 id 删除。
     *
     * @param id 记录主键
     * @author Joker.X
     */
    suspend fun deleteItem(id: Long)

    /** 清空示例表。 */
    suspend fun clearAll()

    /**
     * 监听所有记录。
     *
     * @return 记录列表 Flow
     * @author Joker.X
     */
    fun observeItems(): Flow<List<DemoItem>>

    /**
     * 查询单条记录。
     *
     * @param id 记录主键
     * @return 记录，未找到时为 null
     * @author Joker.X
     */
    suspend fun getItem(id: Long): DemoItem?
}
