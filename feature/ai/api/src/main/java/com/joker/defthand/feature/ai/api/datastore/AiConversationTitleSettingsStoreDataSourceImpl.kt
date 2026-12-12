package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject

/**
 * 基于 MMKV 的会话标题设置数据源。
 *
 * 存储键固定为单键 JSON，读写统一经过 [AiConversationTitleSettingsCodec]；读取后收敛设置，
 * 非法或空白内容不会进入运行期。
 *
 * @author Joker.X
 */
internal class AiConversationTitleSettingsStoreDataSourceImpl @Inject constructor() :
    AiConversationTitleSettingsStoreDataSource {

    private companion object {

        /** 会话标题设置存储键。 */
        const val KEY_TITLE_SETTINGS = "ai_conversation_title_settings"
    }

    override suspend fun readSettings(): AiConversationTitleSettings? =
        AiConversationTitleSettingsCodec.decodeOrNull(
            MMKVUtils.getString(KEY_TITLE_SETTINGS, ""),
        )

    override suspend fun writeSettings(settings: AiConversationTitleSettings): Result<Unit> =
        runCatching {
            MMKVUtils.putString(
                KEY_TITLE_SETTINGS,
                AiConversationTitleSettingsCodec.encode(settings),
            )
        }
}
