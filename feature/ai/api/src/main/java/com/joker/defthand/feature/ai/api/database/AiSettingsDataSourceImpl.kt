package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.database.dao.AiSettingsDao
import com.joker.defthand.feature.ai.api.database.entity.AiSettingsEntity
import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.RecognitionMode
import javax.inject.Inject

/**
 * AI 模式运行参数本地数据源。
 *
 * 隔离运行参数 DAO，向上层提供设置读写；DAO 不暴露给上层。
 *
 * @param dao 运行参数 DAO
 * @author Joker.X
 */
class AiSettingsDataSourceImpl @Inject constructor(
    private val dao: AiSettingsDao,
) : AiSettingsDataSource {

    /**
     * 读取 AI 设置。
     *
     * @return 已保存的设置，未保存时为 null
     * @author Joker.X
     */
    override suspend fun load(): AiSettingsUiState? = dao.query()?.toState()

    /**
     * 保存 AI 设置。
     *
     * @param state AI 设置
     * @author Joker.X
     */
    override suspend fun save(state: AiSettingsUiState) {
        dao.upsert(state.toEntity())
    }
}

/**
 * 设置状态转运行参数实体。
 *
 * @return 运行参数实体
 * @author Joker.X
 */
private fun AiSettingsUiState.toEntity(): AiSettingsEntity = AiSettingsEntity(
    id = 0,
    selectedCloudModelId = selectedCloudModelId,
    recognitionMode = recognitionMode.name,
    useLocalModel = useLocalModel,
    selectedLocalModelId = selectedLocalModelId,
    confirmPolicy = confirmPolicy,
    elementLimit = elementLimit,
)

/**
 * 运行参数实体转设置状态。
 *
 * @return 设置状态
 * @author Joker.X
 */
private fun AiSettingsEntity.toState(): AiSettingsUiState = AiSettingsUiState(
    selectedCloudModelId = selectedCloudModelId,
    recognitionMode = runCatching { RecognitionMode.valueOf(recognitionMode) }
        .getOrDefault(RecognitionMode.AUTO),
    useLocalModel = useLocalModel,
    selectedLocalModelId = selectedLocalModelId,
    confirmPolicy = confirmPolicy,
    elementLimit = elementLimit,
)
