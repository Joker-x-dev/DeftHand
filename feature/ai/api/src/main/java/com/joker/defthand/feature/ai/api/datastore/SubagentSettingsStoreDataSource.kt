package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings

/**
 * 子智能体设置本地存储契约。
 *
 * 页面与运行时都经仓库读取设置，不直接接触键值存储；读写返回统一结果，损坏内容回落 null。
 */
interface SubagentSettingsStoreDataSource {

    /**
     * 读取设置。
     *
     * @return 已保存设置，未保存或内容损坏时为 null
     */
    suspend fun readSettings(): SubagentSettings?

    /**
     * 保存设置。
     *
     * @param settings 收敛后的设置
     * @return 写入结果
     */
    suspend fun writeSettings(settings: SubagentSettings): Result<Unit>
}
