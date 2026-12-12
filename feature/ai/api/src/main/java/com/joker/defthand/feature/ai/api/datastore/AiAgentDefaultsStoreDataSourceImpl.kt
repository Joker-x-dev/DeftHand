package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject

/**
 * 基于 MMKV 的 AI 新建配置默认值数据源。
 *
 * 两个布尔量不值得占用数据库列，单独存于 KV；缺键时返回与供应商配置字段默认值一致的取值，
 * 保证首次使用时新建配置的行为不随存储为空而改变。
 *
 * @author Joker.X
 */
internal class AiAgentDefaultsStoreDataSourceImpl @Inject constructor() : AiAgentDefaultsStoreDataSource {

    private companion object {

        /** MMKV 键名：深度思考默认开关。 */
        const val KEY_THINKING_DEFAULT = "ai_agent_thinking_default"

        /** MMKV 键名：自动压缩默认开关。 */
        const val KEY_AUTO_COMPACTION_DEFAULT = "ai_agent_auto_compaction_default"

        /** 深度思考默认值，与供应商配置字段默认值一致。 */
        const val DEFAULT_THINKING_ENABLED = false

        /** 自动压缩默认值，与供应商配置字段默认值一致。 */
        const val DEFAULT_AUTO_COMPACTION_ENABLED = true

        /** MMKV 键名：操作截图开关。 */
        const val KEY_RECORD_SCREENSHOTS = "ai_agent_record_screenshots"

        /** 操作截图默认值：默认记录，便于回看每一步。 */
        const val DEFAULT_RECORD_SCREENSHOTS = true
    }

    override suspend fun readThinkingEnabled(): Boolean =
        MMKVUtils.getBoolean(KEY_THINKING_DEFAULT, DEFAULT_THINKING_ENABLED)

    override suspend fun writeThinkingEnabled(enabled: Boolean) {
        MMKVUtils.putBoolean(KEY_THINKING_DEFAULT, enabled)
    }

    override suspend fun readAutoCompactionEnabled(): Boolean =
        MMKVUtils.getBoolean(KEY_AUTO_COMPACTION_DEFAULT, DEFAULT_AUTO_COMPACTION_ENABLED)

    override suspend fun writeAutoCompactionEnabled(enabled: Boolean) {
        MMKVUtils.putBoolean(KEY_AUTO_COMPACTION_DEFAULT, enabled)
    }

    override suspend fun readRecordScreenshots(): Boolean =
        MMKVUtils.getBoolean(KEY_RECORD_SCREENSHOTS, DEFAULT_RECORD_SCREENSHOTS)

    override suspend fun writeRecordScreenshots(enabled: Boolean) {
        MMKVUtils.putBoolean(KEY_RECORD_SCREENSHOTS, enabled)
    }
}
