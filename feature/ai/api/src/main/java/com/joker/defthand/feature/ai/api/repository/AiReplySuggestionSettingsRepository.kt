package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiReplySuggestionStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AI 推荐回复设置仓库。
 *
 * 收敛推荐回复开关的持久化入口，供设置页读写与对话页生成前校验。
 *
 * @param aiReplySuggestionStoreDataSource 推荐回复开关本地数据源
 * @author Joker.X
 */
@Singleton
class AiReplySuggestionSettingsRepository @Inject constructor(
    private val aiReplySuggestionStoreDataSource: AiReplySuggestionStoreDataSource,
) {

    /**
     * 读取推荐回复开关。
     *
     * @return 是否启用推荐回复
     * @author Joker.X
     */
    suspend fun getEnabled(): Boolean = aiReplySuggestionStoreDataSource.readEnabled()

    /**
     * 保存推荐回复开关。
     *
     * @param enabled 是否启用推荐回复
     * @author Joker.X
     */
    suspend fun saveEnabled(enabled: Boolean) {
        aiReplySuggestionStoreDataSource.writeEnabled(enabled)
    }
}
