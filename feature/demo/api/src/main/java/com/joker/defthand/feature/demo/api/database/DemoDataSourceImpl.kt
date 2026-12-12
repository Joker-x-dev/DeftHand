package com.joker.defthand.feature.demo.api.database

import com.joker.defthand.feature.demo.api.database.dao.DemoDao
import com.joker.defthand.feature.demo.api.database.entity.DemoEntity
import com.joker.defthand.feature.demo.api.model.DemoItem
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Demo 数据源实现：演示最基础的增删改查写法。
 *
 * 表结构与对外模型在此互相转换，仓库与其他模块只接触 [DemoItem]。
 *
 * @param demoDao Demo 表 DAO
 * @author Joker.X
 */
class DemoDataSourceImpl @Inject constructor(
    private val demoDao: DemoDao,
) : DemoDataSource {

    /**
     * 新增一条记录。
     *
     * @param title 标题
     * @param description 描述
     * @return 新建记录的 ID
     * @author Joker.X
     */
    override suspend fun createItem(title: String, description: String): Long =
        demoDao.insertItem(DemoEntity(title = title, description = description))

    /**
     * 更新记录，同时刷新更新时间。
     *
     * @param item 待更新记录
     * @author Joker.X
     */
    override suspend fun updateItem(item: DemoItem) {
        demoDao.updateItem(item.toEntity())
    }

    /**
     * 根据 id 删除。
     *
     * @param id 记录主键
     * @author Joker.X
     */
    override suspend fun deleteItem(id: Long) {
        demoDao.deleteById(id)
    }

    /** 清空示例表。 */
    override suspend fun clearAll() {
        demoDao.clearAll()
    }

    /**
     * 监听所有记录。
     *
     * @return 记录列表 Flow
     * @author Joker.X
     */
    override fun observeItems(): Flow<List<DemoItem>> =
        demoDao.getAllItems().map { items -> items.map { it.toItem() } }

    /**
     * 查询单条记录。
     *
     * @param id 记录主键
     * @return 记录，未找到时为 null
     * @author Joker.X
     */
    override suspend fun getItem(id: Long): DemoItem? = demoDao.getItemById(id)?.toItem()

    /**
     * 表结构转换为对外模型。
     *
     * @return 对外模型
     * @author Joker.X
     */
    private fun DemoEntity.toItem() = DemoItem(
        id = id,
        title = title,
        description = description,
        updatedAt = updatedAt,
    )

    /**
     * 对外模型转换为表结构。
     *
     * @return 表结构
     * @author Joker.X
     */
    private fun DemoItem.toEntity() = DemoEntity(
        id = id,
        title = title,
        description = description,
        updatedAt = System.currentTimeMillis(),
    )
}
