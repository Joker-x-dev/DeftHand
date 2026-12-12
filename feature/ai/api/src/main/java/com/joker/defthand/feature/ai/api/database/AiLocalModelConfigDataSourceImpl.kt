package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.dao.AiLocalModelConfigDao
import com.joker.defthand.feature.ai.api.database.entity.AiLocalModelConfigEntity
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.ModelBackend
import com.joker.defthand.feature.ai.api.model.RecognitionMode
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 端侧模型个性化设置本地数据源。
 *
 * 隔离个性化设置 DAO，向上层提供域模型读写；DAO 不暴露给上层。
 *
 * @param dao 个性化设置 DAO
 * @author Joker.X
 */
class AiLocalModelConfigDataSourceImpl @Inject constructor(
    private val dao: AiLocalModelConfigDao,
) : AiLocalModelConfigDataSource {

    /**
     * 写入或更新一条个性化设置。
     *
     * @param modelId 模型标识
     * @param config 推理参数
     * @author Joker.X
     */
    override suspend fun upsert(modelId: String, config: LocalModelConfig) {
        dao.upsert(config.toEntity(modelId))
    }

    /**
     * 删除指定模型的个性化设置。
     *
     * @param modelId 模型标识
     * @author Joker.X
     */
    override suspend fun delete(modelId: String) {
        dao.deleteById(modelId)
    }

    /**
     * 观察全部个性化设置，按模型标识索引。
     *
     * @return 个性化设置映射 Flow
     * @author Joker.X
     */
    override fun observeAll(): Flow<Map<String, LocalModelConfig>> =
        dao.observeAll().map { list -> list.associate { it.modelId to it.toConfig() } }
}

/**
 * 推理参数转本地实体。
 *
 * @param modelId 模型标识
 * @return 本地实体
 * @author Joker.X
 */
private fun LocalModelConfig.toEntity(modelId: String): AiLocalModelConfigEntity =
    AiLocalModelConfigEntity(
        modelId = modelId,
        backend = backend.name,
        maxNumTokens = maxNumTokens,
        topK = topK,
        topP = topP,
        temperature = temperature,
        enableSpeculativeDecoding = enableSpeculativeDecoding,
        recognitionMode = recognitionMode.name,
        thinkingEnabled = thinkingEnabled,
        thinkingBudget = thinkingBudget,
    )

/**
 * 本地实体转推理参数。
 *
 * @return 推理参数
 * @author Joker.X
 */
private fun AiLocalModelConfigEntity.toConfig(): LocalModelConfig = LocalModelConfig(
    backend = runCatching { ModelBackend.valueOf(backend) }.getOrDefault(ModelBackend.GPU),
    maxNumTokens = maxNumTokens,
    topK = topK,
    topP = topP,
    temperature = temperature,
    enableSpeculativeDecoding = enableSpeculativeDecoding,
    recognitionMode = runCatching { RecognitionMode.valueOf(recognitionMode) }
        .getOrDefault(RecognitionMode.AUTO),
    thinkingEnabled = thinkingEnabled,
    thinkingBudget = thinkingBudget,
)
