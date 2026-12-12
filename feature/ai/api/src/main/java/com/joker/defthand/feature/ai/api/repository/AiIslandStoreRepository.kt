package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.model.AiIslandConfig
import com.joker.defthand.feature.ai.api.datastore.AiIslandStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AI 灵动岛外观仓库。
 *
 * 收敛灵动岛位置与尺寸的持久化入口，供 `AiIslandConfigState` 水合与写回。
 *
 * @param aiIslandStoreDataSource 灵动岛外观本地数据源
 * @author Joker.X
 */
@Singleton
class AiIslandStoreRepository @Inject constructor(
    private val aiIslandStoreDataSource: AiIslandStoreDataSource,
) {

    /**
     * 读取已保存的灵动岛外观。
     *
     * @return 灵动岛外观配置
     * @author Joker.X
     */
    suspend fun getConfig(): AiIslandConfig = aiIslandStoreDataSource.readConfig()

    /**
     * 保存灵动岛外观。
     *
     * @param config 灵动岛外观配置
     * @author Joker.X
     */
    suspend fun saveConfig(config: AiIslandConfig) {
        aiIslandStoreDataSource.writeConfig(config)
    }
}
