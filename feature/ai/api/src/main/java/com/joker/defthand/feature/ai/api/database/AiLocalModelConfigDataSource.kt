package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import kotlinx.coroutines.flow.Flow

/**
 * 端侧模型个性化设置本地数据源契约。
 *
 * 与网络、键值存储、文件存储数据源写法一致：接口对外提供能力，实现由 Hilt 绑定，
 * 其他模块统一通过仓库取用数据。
 *
 * @author Joker.X
 */
interface AiLocalModelConfigDataSource {

    /**
     * 写入或更新一条个性化设置。
     *
     * @param modelId 模型标识
     * @param config 推理参数
     * @author Joker.X
     */
    suspend fun upsert(modelId: String, config: LocalModelConfig)

    /**
     * 删除指定模型的个性化设置。
     *
     * @param modelId 模型标识
     * @author Joker.X
     */
    suspend fun delete(modelId: String)

    /**
     * 观察全部个性化设置，按模型标识索引。
     *
     * @return 个性化设置映射 Flow
     * @author Joker.X
     */
    fun observeAll(): Flow<Map<String, LocalModelConfig>>
}
