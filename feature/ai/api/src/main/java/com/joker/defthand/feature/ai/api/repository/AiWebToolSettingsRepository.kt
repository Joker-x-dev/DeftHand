package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettings
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettingsStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 网页工具设置仓库。
 *
 * 收敛网页工具设置的持久化入口，供网页工具设置页与网页检索、正文抓取执行器读取。读取失败或未保存时
 * 返回默认设置（搜索后端为空），使工具在没有配置时给出明确的未配置错误。
 *
 * @param settingsStoreDataSource 网页工具设置本地数据源
 * @author Joker.X
 */
@Singleton
class AiWebToolSettingsRepository @Inject constructor(
    private val settingsStoreDataSource: AiWebToolSettingsStoreDataSource,
) {

    /**
     * 读取网页工具设置。
     *
     * @return 已保存设置，未保存或内容损坏时为默认设置
     * @author Joker.X
     */
    suspend fun getSettings(): AiWebToolSettings =
        settingsStoreDataSource.readSettings() ?: AiWebToolSettings.DEFAULT

    /**
     * 保存网页工具设置。
     *
     * @param settings 网页工具设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun saveSettings(settings: AiWebToolSettings): Result<Unit> =
        settingsStoreDataSource.writeSettings(settings.normalized())
}
