package com.joker.defthand.core.automation.privilege

import com.joker.defthand.core.automation.privilege.PrivilegeTransport
import com.joker.defthand.core.automation.privilege.PrivilegeStoreDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 高级权限偏好仓库。
 *
 * 收敛「上次成功连接的特权来源」与「自动重连开关」的读写，供 `PrivilegeState`
 * 在应用启动时恢复高级权限。读取为同步：启动阶段需要在协程调度前完成判定。
 *
 * @param privilegeStoreDataSource 高级权限偏好本地数据源
 * @author Joker.X
 */
@Singleton
class PrivilegeStoreRepository @Inject constructor(
    private val privilegeStoreDataSource: PrivilegeStoreDataSource,
) {

    /** 是否允许应用重启后自动重连高级权限。 */
    val autoReconnect: Boolean
        get() = privilegeStoreDataSource.autoReconnect

    /** 上次成功连接的特权来源，未连接过时为 [PrivilegeSource.NONE]。 */
    val lastSource: PrivilegeSource
        get() = privilegeStoreDataSource.lastSource

    /** 是否允许应用被系统结束后在后台自动恢复。 */
    val backgroundResident: Boolean
        get() = privilegeStoreDataSource.backgroundResident

    /**
     * 记录「后台常驻」偏好。
     *
     * @param enabled 是否启用后台常驻
     * @author Joker.X
     */
    fun setBackgroundResident(enabled: Boolean) {
        privilegeStoreDataSource.setBackgroundResident(enabled)
    }

    /**
     * 记录最近一次成功连接的特权来源，并开启自动重连。
     *
     * @param source 特权来源身份
     * @author Joker.X
     */
    suspend fun saveSource(source: PrivilegeSource) {
        privilegeStoreDataSource.saveSource(source)
    }

    /** 记录主动启动方式，仅用于重连与展示。 */
    var lastTransport: PrivilegeTransport
        get() = privilegeStoreDataSource.lastTransport
        set(value) {
            privilegeStoreDataSource.lastTransport = value
        }

    /** 主动断开后清除自动重连依据，保留后台常驻偏好。 */
    fun clearReconnect() = privilegeStoreDataSource.clearReconnect()
}
