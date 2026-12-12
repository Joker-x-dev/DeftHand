package com.joker.defthand.feature.market.api.datastore

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import jakarta.inject.Inject
import kotlinx.serialization.json.Json

/**
 * 基于 MMKV 的方案市场搜索历史数据源。
 *
 * 搜索历史以 JSON 文本整体写入，解析失败时返回空列表，不影响页面继续搜索。
 *
 * @author Joker.X
 */
internal class MarketSearchHistoryStoreDataSourceImpl @Inject constructor() :
    MarketSearchHistoryStoreDataSource {

    private companion object {

        /** 搜索历史存储实例名。 */
        const val STORE_NAME = "market_search_history"

        /** 搜索历史关键词列表键名。 */
        const val KEY_HISTORY = "history"
    }

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val kv get() = MMKVUtils.getInstance(STORE_NAME)

    override suspend fun readHistory(): List<String> {
        val raw = kv.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }
            .onFailure { error -> AppLogger.e("市场搜索历史解析失败", error) }
            .getOrDefault(emptyList())
    }

    override suspend fun writeHistory(history: List<String>) {
        kv.putString(KEY_HISTORY, json.encodeToString(history))
    }
}
