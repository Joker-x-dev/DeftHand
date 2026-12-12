package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject

/**
 * 基于 MMKV 的 AI 任务完成校验开关数据源。
 *
 * 单个布尔量不值得占用数据库列，单独存于 KV；缺键时返回关闭，与默认行为一致。
 *
 * @author Joker.X
 */
class AiTaskVerifyStoreDataSourceImpl @Inject constructor() : AiTaskVerifyStoreDataSource {

    private companion object {
        /** MMKV 键名：AI 任务完成校验开关。 */
        const val KEY_TASK_VERIFY = "ai_task_verify"
    }

    override suspend fun readEnabled(): Boolean = MMKVUtils.getBoolean(KEY_TASK_VERIFY, false)

    override suspend fun writeEnabled(enabled: Boolean) {
        MMKVUtils.putBoolean(KEY_TASK_VERIFY, enabled)
    }
}
