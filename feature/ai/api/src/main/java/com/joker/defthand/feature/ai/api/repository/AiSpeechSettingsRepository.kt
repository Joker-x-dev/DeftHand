package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettingsStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 语音设置仓库。
 *
 * 收敛语音设置的持久化入口，供语音设置页、消息朗读控制器与自动朗读逻辑读取。读取失败或未保存时
 * 返回默认设置，使朗读链路始终有确定配置。
 *
 * @param aiSpeechSettingsStoreDataSource 语音设置本地数据源
 * @author Joker.X
 */
@Singleton
class AiSpeechSettingsRepository @Inject constructor(
    private val aiSpeechSettingsStoreDataSource: AiSpeechSettingsStoreDataSource,
) {

    /**
     * 读取语音设置。
     *
     * @return 已保存设置，未保存或内容损坏时为默认设置
     * @author Joker.X
     */
    suspend fun getSettings(): AiSpeechSettings =
        aiSpeechSettingsStoreDataSource.readSettings() ?: AiSpeechSettings()

    /**
     * 保存语音设置。
     *
     * @param settings 语音设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun saveSettings(settings: AiSpeechSettings): Result<Unit> =
        aiSpeechSettingsStoreDataSource.writeSettings(settings)
}
