package com.joker.defthand.feature.ai.api.datastore

/**
 * AI 任务完成校验开关本地数据源。
 *
 * 只负责这一个开关键值的读写，不持有进程内状态；开关属于 AI 模式的运行偏好，
 * 与数据库中的 AI 运行参数分属两条存储通道。
 *
 * @author Joker.X
 */
interface AiTaskVerifyStoreDataSource {

    /**
     * 读取任务完成校验开关。
     *
     * @return 是否启用完成校验，未保存时为 false
     * @author Joker.X
     */
    suspend fun readEnabled(): Boolean

    /**
     * 保存任务完成校验开关。
     *
     * @param enabled 是否启用完成校验
     * @author Joker.X
     */
    suspend fun writeEnabled(enabled: Boolean)
}
