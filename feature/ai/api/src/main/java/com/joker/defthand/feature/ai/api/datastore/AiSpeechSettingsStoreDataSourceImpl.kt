package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject

/**
 * 基于 MMKV 的语音设置数据源。
 *
 * 存储键固定为单键 JSON，读写统一经过 [AiSpeechSettingsCodec]；读取后收敛设置，
 * 非法或空白内容不会进入运行期。
 *
 * @author Joker.X
 */
internal class AiSpeechSettingsStoreDataSourceImpl @Inject constructor() : AiSpeechSettingsStoreDataSource {

    private companion object {

        /** 语音设置存储键。 */
        const val KEY_SPEECH_SETTINGS = "ai_speech_settings"
    }

    override suspend fun readSettings(): AiSpeechSettings? =
        AiSpeechSettingsCodec.decodeOrNull(
            MMKVUtils.getString(KEY_SPEECH_SETTINGS, ""),
        )

    override suspend fun writeSettings(settings: AiSpeechSettings): Result<Unit> =
        runCatching {
            MMKVUtils.putString(
                KEY_SPEECH_SETTINGS,
                AiSpeechSettingsCodec.encode(settings),
            )
        }
}
