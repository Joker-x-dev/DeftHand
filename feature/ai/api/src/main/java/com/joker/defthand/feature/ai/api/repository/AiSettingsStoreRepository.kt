package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.database.AiSettingsDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AI 模式设置本地存储仓库（库驱动）。
 *
 * 运行参数存于数据库单行表，替代原 MMKV 存储。
 *
 * @param aiSettingsDataSource AI 设置数据源
 * @author Joker.X
 */
@Singleton
class AiSettingsStoreRepository @Inject constructor(
    private val aiSettingsDataSource: AiSettingsDataSource,
) {

    /**
     * 保存 AI 设置。
     *
     * @param settings AI 设置状态
     * @author Joker.X
     */
    suspend fun saveSettings(settings: AiSettingsUiState) {
        aiSettingsDataSource.save(settings)
    }

    /**
     * 读取 AI 设置。
     *
     * @return 已保存的设置，未保存时为 null
     * @author Joker.X
     */
    suspend fun getSettings(): AiSettingsUiState? = aiSettingsDataSource.load()
}
