package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiConversationTitleSettings
import com.joker.defthand.feature.ai.api.datastore.AiConversationTitleSettingsStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 会话标题设置仓库。
 *
 * 收敛标题设置的持久化入口，供设置页读写与标题生成器读取。读取失败或未保存时返回默认设置，
 * 使标题生成始终有确定配置。
 *
 * @param aiConversationTitleSettingsStoreDataSource 标题设置本地数据源
 * @author Joker.X
 */
@Singleton
class AiConversationTitleSettingsRepository @Inject constructor(
    private val aiConversationTitleSettingsStoreDataSource: AiConversationTitleSettingsStoreDataSource,
) {

    /**
     * 读取标题设置。
     *
     * @return 已保存设置，未保存或内容损坏时为默认设置
     * @author Joker.X
     */
    suspend fun getSettings(): AiConversationTitleSettings =
        aiConversationTitleSettingsStoreDataSource.readSettings() ?: AiConversationTitleSettings()

    /**
     * 保存标题设置。
     *
     * @param settings 标题设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun saveSettings(settings: AiConversationTitleSettings): Result<Unit> =
        aiConversationTitleSettingsStoreDataSource.writeSettings(settings)
}
