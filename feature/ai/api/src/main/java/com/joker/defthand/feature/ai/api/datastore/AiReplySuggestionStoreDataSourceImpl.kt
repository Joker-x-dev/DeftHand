package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject

/**
 * 基于 MMKV 的 AI 推荐回复开关数据源。
 *
 * 单个布尔量不值得占用数据库列，单独存于 KV；缺键时返回开启，保证新安装即有推荐回复。
 *
 * @author Joker.X
 */
internal class AiReplySuggestionStoreDataSourceImpl @Inject constructor() :
    AiReplySuggestionStoreDataSource {

    private companion object {
        /** MMKV 键名：AI 推荐回复开关。 */
        const val KEY_REPLY_SUGGESTION = "ai_reply_suggestion_enabled"
    }

    override suspend fun readEnabled(): Boolean = MMKVUtils.getBoolean(KEY_REPLY_SUGGESTION, true)

    override suspend fun writeEnabled(enabled: Boolean) {
        MMKVUtils.putBoolean(KEY_REPLY_SUGGESTION, enabled)
    }
}
