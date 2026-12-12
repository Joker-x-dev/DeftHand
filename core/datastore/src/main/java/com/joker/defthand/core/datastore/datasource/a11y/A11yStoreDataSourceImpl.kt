package com.joker.defthand.core.datastore.datasource.a11y

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import jakarta.inject.Inject

/**
 * 基于 MMKV 的无障碍用户意图数据源。
 *
 * 存储名与键名沿用历史实现，保证升级后用户已保存的常驻意图不丢失。
 *
 * @author Joker.X
 */
class A11yStoreDataSourceImpl @Inject constructor() : A11yStoreDataSource {

    private companion object {
        const val STORE_NAME = "a11y_prefs"
        const val KEY_USER_ENABLED = "user_enabled"
    }

    private val kv get() = MMKVUtils.getInstance(STORE_NAME)

    override suspend fun isUserEnabled(): Boolean = kv.decodeBool(KEY_USER_ENABLED, false)

    override suspend fun setUserEnabled(enabled: Boolean) {
        kv.encode(KEY_USER_ENABLED, enabled)
    }
}
