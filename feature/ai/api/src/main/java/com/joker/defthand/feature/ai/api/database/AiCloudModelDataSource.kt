package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.model.CloudModel
import kotlinx.coroutines.flow.Flow

/**
 * 云端模型本地数据源契约。
 *
 * 与网络、键值存储、文件存储数据源写法一致：接口对外提供能力，实现由 Hilt 绑定，
 * 其他模块统一通过仓库取用数据。
 *
 * @author Joker.X
 */
interface AiCloudModelDataSource {

    /**
     * 用最新列表替换整表。
     *
     * @param models 云端模型列表
     * @author Joker.X
     */
    suspend fun replaceAll(models: List<CloudModel>)

    /**
     * 读取全部云端模型。
     *
     * @return 云端模型列表
     * @author Joker.X
     */
    suspend fun loadAll(): List<CloudModel>

    /**
     * 观察全部云端模型。
     *
     * @return 云端模型列表 Flow
     * @author Joker.X
     */
    fun observeAll(): Flow<List<CloudModel>>
}
