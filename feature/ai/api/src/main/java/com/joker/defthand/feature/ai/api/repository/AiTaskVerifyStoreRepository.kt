package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiTaskVerifyStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AI 任务完成校验开关仓库。
 *
 * 收敛该开关的持久化入口，供 `AiSettingsState` 水合与写回。
 *
 * @param aiTaskVerifyStoreDataSource 完成校验开关本地数据源
 * @author Joker.X
 */
@Singleton
class AiTaskVerifyStoreRepository @Inject constructor(
    private val aiTaskVerifyStoreDataSource: AiTaskVerifyStoreDataSource,
) {

    /**
     * 读取任务完成校验开关。
     *
     * @return 是否启用完成校验
     * @author Joker.X
     */
    suspend fun getEnabled(): Boolean = aiTaskVerifyStoreDataSource.readEnabled()

    /**
     * 保存任务完成校验开关。
     *
     * @param enabled 是否启用完成校验
     * @author Joker.X
     */
    suspend fun saveEnabled(enabled: Boolean) {
        aiTaskVerifyStoreDataSource.writeEnabled(enabled)
    }
}
