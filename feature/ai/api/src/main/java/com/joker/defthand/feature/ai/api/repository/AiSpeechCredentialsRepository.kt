package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentials
import com.joker.defthand.feature.ai.api.datastore.AiSpeechCredentialsStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 语音凭据仓库。
 *
 * 收敛语音服务密钥的持久化入口，供语音设置页与播报、识别运行时读取。读取失败或未保存时返回空凭据，
 * 由各服务商实现自行判定凭据缺失并给出提示。
 *
 * @param credentialsStoreDataSource 语音凭据本地数据源
 * @author Joker.X
 */
@Singleton
class AiSpeechCredentialsRepository @Inject constructor(
    private val credentialsStoreDataSource: AiSpeechCredentialsStoreDataSource,
) {

    /**
     * 读取语音凭据。
     *
     * @return 已保存凭据，未保存或内容损坏时为空凭据
     * @author Joker.X
     */
    suspend fun getCredentials(): AiSpeechCredentials =
        credentialsStoreDataSource.readCredentials() ?: AiSpeechCredentials()

    /**
     * 保存语音凭据。
     *
     * @param credentials 语音凭据
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun saveCredentials(credentials: AiSpeechCredentials): Result<Unit> =
        credentialsStoreDataSource.writeCredentials(credentials)
}
