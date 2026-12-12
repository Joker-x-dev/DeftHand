package com.joker.defthand.core.automation.privilege

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import jakarta.inject.Inject

/**
 * 基于 MMKV 的高级权限偏好数据源。
 *
 * 存储名与键名沿用历史实现，保证升级后用户已保存的重连意图不丢失。
 *
 * @author Joker.X
 */
class PrivilegeStoreDataSourceImpl @Inject constructor() : PrivilegeStoreDataSource {

    private companion object {
        const val STORE_NAME = "privilege_prefs"
        const val KEY_LAST_SOURCE = "last_source"
        const val KEY_AUTO_RECONNECT = "auto_reconnect"
        const val KEY_BACKGROUND_RESIDENT = "background_resident"
    }

    private val kv get() = MMKVUtils.getInstance(STORE_NAME)

    override val autoReconnect: Boolean
        get() = kv.decodeBool(KEY_AUTO_RECONNECT, false)

    override val backgroundResident: Boolean
        get() = kv.decodeBool(KEY_BACKGROUND_RESIDENT, false)

    override val lastSource: PrivilegeSource
        get() = runCatching {
            PrivilegeSource.valueOf(kv.decodeString(KEY_LAST_SOURCE, "").orEmpty())
        }.getOrDefault(PrivilegeSource.NONE)

    override suspend fun saveSource(source: PrivilegeSource) {
        // 未连接任何通道时不覆盖上次来源，避免「来源变成 NONE」把重连依据抹掉。
        if (source == PrivilegeSource.NONE) return
        kv.encode(KEY_LAST_SOURCE, source.name)
        kv.encode(KEY_AUTO_RECONNECT, true)
    }

    override fun setBackgroundResident(enabled: Boolean) {
        kv.encode(KEY_BACKGROUND_RESIDENT, enabled)
    }
}
