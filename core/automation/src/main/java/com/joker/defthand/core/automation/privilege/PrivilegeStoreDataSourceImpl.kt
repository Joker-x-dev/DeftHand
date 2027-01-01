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
        /** 保存连接方式，避免将 Shizuku 的 Root 身份当成直接 Root 授权。 */
        const val KEY_TRANSPORT = "last_transport"
        const val KEY_LAST_SOURCE = "last_source"
        const val KEY_AUTO_RECONNECT = "auto_reconnect"
        const val KEY_BACKGROUND_RESIDENT = "background_resident"
    }

    private val kv get() = MMKVUtils.getInstance(STORE_NAME)

    override val autoReconnect: Boolean
        get() = kv.decodeBool(KEY_AUTO_RECONNECT, false)

    override val backgroundResident: Boolean
        get() = kv.decodeBool(KEY_BACKGROUND_RESIDENT, false)

    /** 未记录连接方式时只允许被动重连。 */
    override var lastTransport: PrivilegeTransport
        get() = PrivilegeTransport.entries.firstOrNull { it.name == kv.decodeString(KEY_TRANSPORT, "") }
            ?: PrivilegeTransport.UNKNOWN
        set(value) {
            kv.encode(KEY_TRANSPORT, value.name)
        }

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

    /** 主动断开后清除自动重连依据，保留后台常驻偏好。 */
    override fun clearReconnect() {
        kv.encode(KEY_AUTO_RECONNECT, false)
        kv.removeValueForKey(KEY_TRANSPORT)
        kv.removeValueForKey(KEY_LAST_SOURCE)
    }
}
