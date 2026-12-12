package com.joker.defthand.feature.ai.api.datastore

/**
 * AI 小窗开关本地数据源。
 *
 * 只负责两个开关键值的读写，不持有进程内状态；小窗开关属于运行偏好，
 * 与数据库中的 AI 运行参数分属两条存储通道，避免为新增开关升级数据库。
 *
 * @author Joker.X
 */
interface AiPipStoreDataSource {

    /**
     * 读取小窗打开开关。
     *
     * @return 是否启用小窗，未保存时为 false
     * @author Joker.X
     */
    suspend fun readEnabled(): Boolean

    /**
     * 保存小窗打开开关。
     *
     * @param enabled 是否启用小窗
     * @author Joker.X
     */
    suspend fun writeEnabled(enabled: Boolean)

    /**
     * 读取「允许在小窗内操作」开关。
     *
     * @return 是否允许操作，未保存时为 false
     * @author Joker.X
     */
    suspend fun readOperable(): Boolean

    /**
     * 保存「允许在小窗内操作」开关。
     *
     * @param operable 是否允许操作
     * @author Joker.X
     */
    suspend fun writeOperable(operable: Boolean)
}
