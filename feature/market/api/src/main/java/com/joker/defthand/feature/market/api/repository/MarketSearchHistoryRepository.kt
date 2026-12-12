package com.joker.defthand.feature.market.api.repository

import com.joker.defthand.feature.market.api.datastore.MarketSearchHistoryStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 方案市场搜索历史仓库。
 *
 * 维护最近使用的搜索关键词：最新一次搜索排在最前，重复关键词只保留一条，超出上限时丢弃最旧记录。
 *
 * @param storeDataSource 搜索历史本地数据源
 * @author Joker.X
 */
@Singleton
class MarketSearchHistoryRepository @Inject internal constructor(
    private val storeDataSource: MarketSearchHistoryStoreDataSource,
) {

    /**
     * 读取搜索历史。
     *
     * @return 按最近使用时间倒序排列的关键词列表
     * @author Joker.X
     */
    suspend fun getHistory(): List<String> = storeDataSource.readHistory()

    /**
     * 记录一次搜索关键词。
     *
     * @param keyword 搜索关键词，首尾空白会被去除
     * @return 更新后的搜索历史；关键词为空时返回当前历史
     * @author Joker.X
     */
    suspend fun addKeyword(keyword: String): List<String> {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return storeDataSource.readHistory()
        val history = (listOf(trimmed) + storeDataSource.readHistory().filterNot { it == trimmed })
            .take(MAX_HISTORY_SIZE)
        storeDataSource.writeHistory(history)
        return history
    }

    /**
     * 清空搜索历史。
     *
     * @author Joker.X
     */
    suspend fun clearHistory() {
        storeDataSource.writeHistory(emptyList())
    }

    private companion object {

        /** 搜索历史最多保留的条数。 */
        const val MAX_HISTORY_SIZE = 10
    }
}
