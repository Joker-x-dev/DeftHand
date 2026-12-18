package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.SubagentSettingsStoreDataSource
import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 子智能体设置仓库。
 *
 * 收敛设置读写入口；未保存或内容损坏时返回默认设置，使设置页与运行时得到确定结果。
 *
 * @param dataSource 子智能体设置本地数据源
 */
@Singleton
class SubagentSettingsRepository @Inject constructor(
    private val dataSource: SubagentSettingsStoreDataSource,
) {

    /**
     * 读取设置。
     *
     * @return 已保存设置，未保存或内容损坏时为默认设置
     */
    suspend fun getSettings(): SubagentSettings = dataSource.readSettings() ?: SubagentSettings()

    /**
     * 保存设置。
     *
     * @param settings 子智能体设置
     * @return 写入结果
     */
    suspend fun saveSettings(settings: SubagentSettings): Result<Unit> =
        dataSource.writeSettings(settings.normalized())
}
