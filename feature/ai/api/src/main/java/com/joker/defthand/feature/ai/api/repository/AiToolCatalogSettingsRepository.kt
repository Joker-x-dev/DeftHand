package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogSettings
import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions

/**
 * 工具目录设置仓库。
 *
 * 收敛工具开关的持久化入口，供 `AiToolCatalogState` 水合、写回与构造 `AgentToolCatalogOptions`。
 * 读取失败或未保存时返回 [AiToolCatalogSettings] 的默认值，使工具页与运行期目录始终有确定结果。
 *
 * @param aiToolCatalogStoreDataSource 工具目录设置本地数据源
 * @author Joker.X
 */
@Singleton
class AiToolCatalogSettingsRepository @Inject constructor(
    private val aiToolCatalogStoreDataSource: AiToolCatalogStoreDataSource,
) {

    /**
     * 读取工具目录设置。
     *
     * @return 已保存设置，未保存或内容损坏时为默认设置
     * @author Joker.X
     */
    suspend fun getSettings(): AiToolCatalogSettings =
        aiToolCatalogStoreDataSource.readSettings() ?: AiToolCatalogSettings()

    /**
     * 保存工具目录设置。
     *
     * @param settings 工具目录设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun saveSettings(settings: AiToolCatalogSettings): Result<Unit> =
        aiToolCatalogStoreDataSource.writeSettings(settings)
}
