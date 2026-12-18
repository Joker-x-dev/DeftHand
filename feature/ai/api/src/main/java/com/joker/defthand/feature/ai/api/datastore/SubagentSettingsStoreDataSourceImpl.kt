package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import javax.inject.Inject

/**
 * 基于本地键值存储的子智能体设置数据源。
 *
 * 单键 JSON 持久化，读取后与写入前都经过 [SubagentSettingsCodec] 收敛取值。
 */
internal class SubagentSettingsStoreDataSourceImpl @Inject constructor() : SubagentSettingsStoreDataSource {

    private companion object {

        /** 子智能体设置存储键。 */
        const val KEY_SUBAGENT_SETTINGS = "ai_subagent_settings"
    }

    /**
     * 读取持久化设置。
     *
     * @return 已保存设置，未保存或内容损坏时为 null
     */
    override suspend fun readSettings(): SubagentSettings? =
        SubagentSettingsCodec.decodeOrNull(MMKVUtils.getString(KEY_SUBAGENT_SETTINGS, ""))

    /**
     * 保存设置。
     *
     * @param settings 子智能体设置
     * @return 写入结果
     */
    override suspend fun writeSettings(settings: SubagentSettings): Result<Unit> = runCatching {
        MMKVUtils.putString(KEY_SUBAGENT_SETTINGS, SubagentSettingsCodec.encode(settings))
    }
}
