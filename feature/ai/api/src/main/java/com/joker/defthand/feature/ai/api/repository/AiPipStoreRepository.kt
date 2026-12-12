package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiPipStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AI 小窗开关仓库。
 *
 * 收敛两个开关的持久化入口，供 `AiSettingsState` 水合与写回。
 *
 * @param aiPipStoreDataSource 小窗开关本地数据源
 * @author Joker.X
 */
@Singleton
class AiPipStoreRepository @Inject constructor(
    private val aiPipStoreDataSource: AiPipStoreDataSource,
) {

    /**
     * 读取小窗打开开关。
     *
     * @return 是否启用小窗
     * @author Joker.X
     */
    suspend fun getEnabled(): Boolean = aiPipStoreDataSource.readEnabled()

    /**
     * 保存小窗打开开关。
     *
     * @param enabled 是否启用小窗
     * @author Joker.X
     */
    suspend fun saveEnabled(enabled: Boolean) {
        aiPipStoreDataSource.writeEnabled(enabled)
    }

    /**
     * 读取「允许在小窗内操作」开关。
     *
     * @return 是否允许操作
     * @author Joker.X
     */
    suspend fun getOperable(): Boolean = aiPipStoreDataSource.readOperable()

    /**
     * 保存「允许在小窗内操作」开关。
     *
     * @param operable 是否允许操作
     * @author Joker.X
     */
    suspend fun saveOperable(operable: Boolean) {
        aiPipStoreDataSource.writeOperable(operable)
    }
}
