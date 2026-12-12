package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiSkillSettings
import com.joker.defthand.feature.ai.api.datastore.AiSkillSettingsStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 技能设置仓库。
 *
 * 收敛技能启用开关的持久化入口，供技能运行时状态持有者水合与写回。
 * 读取失败或未保存时返回 [AiSkillSettings] 的默认值，使技能页与运行期启用状态始终有确定结果。
 *
 * @param skillSettingsStoreDataSource 技能设置本地数据源
 * @author Joker.X
 */
@Singleton
class AiSkillSettingsRepository @Inject constructor(
    private val skillSettingsStoreDataSource: AiSkillSettingsStoreDataSource,
) {

    /**
     * 读取技能设置。
     *
     * @return 已保存设置，未保存或内容损坏时为默认设置
     * @author Joker.X
     */
    suspend fun getSettings(): AiSkillSettings =
        skillSettingsStoreDataSource.readSettings() ?: AiSkillSettings()

    /**
     * 保存技能设置。
     *
     * @param settings 技能设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun saveSettings(settings: AiSkillSettings): Result<Unit> =
        skillSettingsStoreDataSource.writeSettings(settings)
}
