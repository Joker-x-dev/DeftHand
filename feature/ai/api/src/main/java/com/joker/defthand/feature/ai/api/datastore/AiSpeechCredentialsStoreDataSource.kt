package com.joker.defthand.feature.ai.api.datastore
import com.joker.defthand.feature.ai.api.repository.AiSpeechCredentialsRepository

/**
 * 语音凭据本地数据源。
 *
 * 与语音设置分开存储，接口位于 api 层以便仓库注入；实现类在本模块内绑定，其他模块只通过
 * `AiSpeechCredentialsRepository` 访问。内容缺失或损坏时返回 null，由仓库回落空凭据。
 *
 * @author Joker.X
 */
interface AiSpeechCredentialsStoreDataSource {

    /**
     * 读取已保存的语音凭据。
     *
     * @return 已保存凭据，未保存或内容损坏时为 null
     * @author Joker.X
     */
    suspend fun readCredentials(): AiSpeechCredentials?

    /**
     * 保存语音凭据。
     *
     * @param credentials 语音凭据
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun writeCredentials(credentials: AiSpeechCredentials): Result<Unit>
}
