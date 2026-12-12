package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject

/**
 * 基于 MMKV 的语音凭据数据源。
 *
 * 存储键独立于语音设置，读写统一经过 [AiSpeechCredentialsCodec]；空内容与非法内容都不会进入运行期。
 * 凭据文本只在内存与本地存储之间传递，不写日志。
 *
 * @author Joker.X
 */
internal class AiSpeechCredentialsStoreDataSourceImpl @Inject constructor() : AiSpeechCredentialsStoreDataSource {

    private companion object {

        /** 语音凭据存储键。 */
        const val KEY_SPEECH_CREDENTIALS = "ai_speech_credentials"
    }

    override suspend fun readCredentials(): AiSpeechCredentials? =
        AiSpeechCredentialsCodec.decodeOrNull(
            MMKVUtils.getString(KEY_SPEECH_CREDENTIALS, ""),
        )

    override suspend fun writeCredentials(credentials: AiSpeechCredentials): Result<Unit> =
        runCatching {
            MMKVUtils.putString(
                KEY_SPEECH_CREDENTIALS,
                AiSpeechCredentialsCodec.encode(credentials),
            )
        }
}
