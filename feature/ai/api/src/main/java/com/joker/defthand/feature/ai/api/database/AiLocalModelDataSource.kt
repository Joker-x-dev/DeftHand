package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.model.LocalModel
import kotlinx.coroutines.flow.Flow

/**
 * 端侧本地模型本地数据源契约。
 *
 * 与网络、键值存储、文件存储数据源写法一致：接口对外提供能力，实现由 Hilt 绑定，
 * 其他模块统一通过仓库取用数据。
 *
 * @author Joker.X
 */
interface AiLocalModelDataSource {

    /**
     * 写入或更新一条本地模型记录。
     *
     * @param model 运行时模型描述
     * @author Joker.X
     */
    suspend fun upsert(model: LocalModel)

    /**
     * 删除指定模型的记录。
     *
     * @param id 模型标识
     * @author Joker.X
     */
    suspend fun delete(id: String)

    /**
     * 读取全部本地模型。
     *
     * @return 运行时模型列表
     * @author Joker.X
     */
    suspend fun loadAll(): List<LocalModel>

    /**
     * 观察全部本地模型。
     *
     * @return 运行时模型列表 Flow
     * @author Joker.X
     */
    fun observeAll(): Flow<List<LocalModel>>
}
