package com.joker.defthand.feature.ai.api.datastore

/**
 * AI 推荐回复开关本地数据源。
 *
 * 只负责这一个布尔偏好的读写，不持有进程内状态；开关属于 AI 对话的展示偏好，
 * 与数据库中的运行参数分属两条存储通道。未保存过时读取为开启，与默认体验一致。
 *
 * @author Joker.X
 */
interface AiReplySuggestionStoreDataSource {

    /**
     * 读取推荐回复开关。
     *
     * @return 是否启用推荐回复，未保存时为 true
     * @author Joker.X
     */
    suspend fun readEnabled(): Boolean

    /**
     * 保存推荐回复开关。
     *
     * @param enabled 是否启用推荐回复
     * @author Joker.X
     */
    suspend fun writeEnabled(enabled: Boolean)
}
