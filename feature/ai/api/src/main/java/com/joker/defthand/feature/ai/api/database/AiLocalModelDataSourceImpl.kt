package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.dao.AiLocalModelDao
import com.joker.defthand.feature.ai.api.database.entity.AiLocalModelEntity
import com.joker.defthand.feature.ai.api.model.LocalModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 端侧本地模型本地数据源。
 *
 * 隔离本地模型 DAO，向上层提供运行时模型描述读写；DAO 不暴露给上层。
 *
 * @param dao 本地模型 DAO
 * @author Joker.X
 */
class AiLocalModelDataSourceImpl @Inject constructor(
    private val dao: AiLocalModelDao,
) : AiLocalModelDataSource {

    /**
     * 写入或更新一条本地模型记录。
     *
     * @param model 运行时模型描述
     * @author Joker.X
     */
    override suspend fun upsert(model: LocalModel) {
        dao.upsert(model.toEntity())
    }

    /**
     * 删除指定模型的记录。
     *
     * @param id 模型标识
     * @author Joker.X
     */
    override suspend fun delete(id: String) {
        dao.deleteById(id)
    }

    /**
     * 读取全部本地模型。
     *
     * @return 运行时模型列表
     * @author Joker.X
     */
    override suspend fun loadAll(): List<LocalModel> = dao.queryAll().map { it.toModel() }

    /**
     * 观察全部本地模型。
     *
     * @return 运行时模型列表 Flow
     * @author Joker.X
     */
    override fun observeAll(): Flow<List<LocalModel>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }
}

/**
 * 运行时模型描述转本地模型实体。
 *
 * @return 本地模型实体
 * @author Joker.X
 */
private fun LocalModel.toEntity(): AiLocalModelEntity = AiLocalModelEntity(
    id = id,
    displayName = displayName,
    modelId = modelId,
    fileName = fileName,
    commitHash = commitHash,
    sizeBytes = sizeBytes,
    minRamGb = minRamGb,
    supportVision = supportVision,
    supportAudio = supportAudio,
    description = description,
    downloadUrl = downloadUrl,
    maxContextLength = maxContextLength,
    defaultMaxTokens = defaultMaxTokens,
    defaultTopK = defaultTopK,
    defaultTopP = defaultTopP,
    defaultTemperature = defaultTemperature,
    accelerators = accelerators.joinToString(","),
    visionAccelerator = visionAccelerator,
    speculativeDecoding = speculativeDecoding,
    supportThinking = supportThinking,
    supportAgent = supportAgent,
    imported = imported,
    downloadedAt = System.currentTimeMillis(),
)

/**
 * 本地模型实体转运行时模型描述。
 *
 * @return 运行时模型描述
 * @author Joker.X
 */
private fun AiLocalModelEntity.toModel(): LocalModel = LocalModel(
    id = id,
    displayName = displayName,
    modelId = modelId,
    fileName = fileName,
    commitHash = commitHash,
    sizeBytes = sizeBytes,
    minRamGb = minRamGb,
    supportVision = supportVision,
    supportAudio = supportAudio,
    description = description,
    downloadUrl = downloadUrl,
    maxContextLength = maxContextLength,
    defaultMaxTokens = defaultMaxTokens,
    defaultTopK = defaultTopK,
    defaultTopP = defaultTopP,
    defaultTemperature = defaultTemperature,
    accelerators = accelerators.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    visionAccelerator = visionAccelerator,
    speculativeDecoding = speculativeDecoding,
    supportThinking = supportThinking,
    supportAgent = supportAgent,
    imported = imported,
)
