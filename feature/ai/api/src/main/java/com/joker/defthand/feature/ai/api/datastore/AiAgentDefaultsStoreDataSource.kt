package com.joker.defthand.feature.ai.api.datastore

/**
 * AI 新建配置默认值本地数据源。
 *
 * 只负责两个全局默认值的键值读写，不持有进程内状态。默认值用于新建供应商配置时的初始取值：
 * 深度思考默认值决定 `thinkingEnabled` 的初始开关，自动压缩默认值决定 `autoCompactionEnabled` 的初始开关。
 * 两个开关属于 AI 模式的全局偏好，与数据库中的 AI 运行参数分属两条存储通道。
 *
 * @author Joker.X
 */
interface AiAgentDefaultsStoreDataSource {

    /**
     * 读取深度思考默认开关。
     *
     * @return 新建配置默认是否启用思考，未保存时为 false
     * @author Joker.X
     */
    suspend fun readThinkingEnabled(): Boolean

    /**
     * 保存深度思考默认开关。
     *
     * @param enabled 新建配置默认是否启用思考
     * @author Joker.X
     */
    suspend fun writeThinkingEnabled(enabled: Boolean)

    /**
     * 读取自动压缩默认开关。
     *
     * @return 新建配置默认是否启用自动压缩，未保存时为 true
     * @author Joker.X
     */
    suspend fun readAutoCompactionEnabled(): Boolean

    /**
     * 保存自动压缩默认开关。
     *
     * @param enabled 新建配置默认是否启用自动压缩
     * @author Joker.X
     */
    suspend fun writeAutoCompactionEnabled(enabled: Boolean)

    /**
     * 读取操作截图开关。
     *
     * @return 是否在每次工具执行后保存截图，未保存时为 true
     * @author Joker.X
     */
    suspend fun readRecordScreenshots(): Boolean

    /**
     * 保存操作截图开关。
     *
     * @param enabled 是否在每次工具执行后保存截图
     * @author Joker.X
     */
    suspend fun writeRecordScreenshots(enabled: Boolean)
}
