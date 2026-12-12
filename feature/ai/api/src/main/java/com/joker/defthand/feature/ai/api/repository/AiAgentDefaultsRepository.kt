package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiAgentDefaultsStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AI 新建配置默认值仓库。
 *
 * 收敛两个全局默认值的持久化入口，供 `AiAgentDefaultsState` 水合与写回。默认值只在新建供应商
 * 配置时作为初始取值，不覆盖用户对已有配置的修改。
 *
 * @param aiAgentDefaultsStoreDataSource 默认值本地数据源
 * @author Joker.X
 */
@Singleton
class AiAgentDefaultsRepository @Inject constructor(
    private val aiAgentDefaultsStoreDataSource: AiAgentDefaultsStoreDataSource,
) {

    /**
     * 读取深度思考默认开关。
     *
     * @return 新建配置默认是否启用思考
     * @author Joker.X
     */
    suspend fun getThinkingEnabled(): Boolean =
        aiAgentDefaultsStoreDataSource.readThinkingEnabled()

    /**
     * 保存深度思考默认开关。
     *
     * @param enabled 新建配置默认是否启用思考
     * @author Joker.X
     */
    suspend fun saveThinkingEnabled(enabled: Boolean) {
        aiAgentDefaultsStoreDataSource.writeThinkingEnabled(enabled)
    }

    /**
     * 读取自动压缩默认开关。
     *
     * @return 新建配置默认是否启用自动压缩
     * @author Joker.X
     */
    suspend fun getAutoCompactionEnabled(): Boolean =
        aiAgentDefaultsStoreDataSource.readAutoCompactionEnabled()

    /**
     * 保存自动压缩默认开关。
     *
     * @param enabled 新建配置默认是否启用自动压缩
     * @author Joker.X
     */
    suspend fun saveAutoCompactionEnabled(enabled: Boolean) {
        aiAgentDefaultsStoreDataSource.writeAutoCompactionEnabled(enabled)
    }

    /**
     * 读取操作截图开关。
     *
     * @return 是否在每次工具执行后保存截图
     * @author Joker.X
     */
    suspend fun getRecordScreenshots(): Boolean =
        aiAgentDefaultsStoreDataSource.readRecordScreenshots()

    /**
     * 保存操作截图开关。
     *
     * @param enabled 是否在每次工具执行后保存截图
     * @author Joker.X
     */
    suspend fun saveRecordScreenshots(enabled: Boolean) {
        aiAgentDefaultsStoreDataSource.writeRecordScreenshots(enabled)
    }
}
