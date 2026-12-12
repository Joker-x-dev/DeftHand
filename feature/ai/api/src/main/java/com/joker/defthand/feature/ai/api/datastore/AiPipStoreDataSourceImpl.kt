package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject

/**
 * 基于 MMKV 的 AI 小窗开关数据源。
 *
 * 两个布尔量不值得占用数据库列，单独存于 KV；缺键时返回关闭，与默认行为一致。
 *
 * @author Joker.X
 */
class AiPipStoreDataSourceImpl @Inject constructor() : AiPipStoreDataSource {

    private companion object {
        /** MMKV 键名：小窗打开开关。 */
        const val KEY_PIP_ENABLED = "ai_pip_enabled"

        /** MMKV 键名：允许在小窗内操作。 */
        const val KEY_PIP_OPERABLE = "ai_pip_operable"
    }

    override suspend fun readEnabled(): Boolean = MMKVUtils.getBoolean(KEY_PIP_ENABLED, false)

    override suspend fun writeEnabled(enabled: Boolean) {
        MMKVUtils.putBoolean(KEY_PIP_ENABLED, enabled)
    }

    override suspend fun readOperable(): Boolean = MMKVUtils.getBoolean(KEY_PIP_OPERABLE, false)

    override suspend fun writeOperable(operable: Boolean) {
        MMKVUtils.putBoolean(KEY_PIP_OPERABLE, operable)
    }
}
