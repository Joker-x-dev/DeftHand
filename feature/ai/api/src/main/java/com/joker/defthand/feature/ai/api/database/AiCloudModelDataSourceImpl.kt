package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.dao.AiCloudModelDao
import com.joker.defthand.feature.ai.api.database.entity.AiCloudModelEntity
import com.joker.defthand.feature.ai.api.model.CloudModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 云端模型本地数据源。
 *
 * 隔离云端模型 DAO，向上层提供域模型读写；DAO 不暴露给上层。
 *
 * @param dao 云端模型 DAO
 * @author Joker.X
 */
class AiCloudModelDataSourceImpl @Inject constructor(
    private val dao: AiCloudModelDao,
) : AiCloudModelDataSource {

    /**
     * 用最新列表替换整表。
     *
     * @param models 云端模型列表
     * @author Joker.X
     */
    override suspend fun replaceAll(models: List<CloudModel>) {
        dao.replaceAll(models.mapIndexed { index, model -> model.toEntity(index) })
    }

    /**
     * 读取全部云端模型。
     *
     * @return 云端模型列表
     * @author Joker.X
     */
    override suspend fun loadAll(): List<CloudModel> = dao.queryAll().map { it.toModel() }

    /**
     * 观察全部云端模型。
     *
     * @return 云端模型列表 Flow
     * @author Joker.X
     */
    override fun observeAll(): Flow<List<CloudModel>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }
}

/**
 * 域模型转本地实体。
 *
 * @param sort 排序权重
 * @return 本地实体
 * @author Joker.X
 */
private fun CloudModel.toEntity(sort: Int): AiCloudModelEntity = AiCloudModelEntity(
    id = id,
    name = name,
    baseUrl = baseUrl,
    apiKey = apiKey,
    model = model,
    format = format,
    supportVision = supportVision,
    contextLength = contextLength,
    maxOutput = maxOutput,
    sort = sort,
)

/**
 * 本地实体转域模型。
 *
 * @return 域模型
 * @author Joker.X
 */
private fun AiCloudModelEntity.toModel(): CloudModel = CloudModel(
    id = id,
    name = name,
    baseUrl = baseUrl,
    apiKey = apiKey,
    model = model,
    format = format,
    supportVision = supportVision,
    contextLength = contextLength,
    maxOutput = maxOutput,
)
