package com.joker.defthand.feature.market.api.datastore

/**
 * 方案市场搜索历史本地数据源。
 *
 * 只负责搜索关键词列表的键值持久化，去重、排序与条数限制由上层仓库处理。
 *
 * @author Joker.X
 */
internal interface MarketSearchHistoryStoreDataSource {

    /**
     * 读取搜索历史。
     *
     * @return 搜索历史关键词列表，无数据或解析失败时为空列表
     * @author Joker.X
     */
    suspend fun readHistory(): List<String>

    /**
     * 保存搜索历史。
     *
     * @param history 搜索历史关键词列表，传入空列表表示清空
     * @author Joker.X
     */
    suspend fun writeHistory(history: List<String>)
}
