package com.joker.defthand.core.automation.privilege


/**
 * 高级权限偏好本地数据源。
 *
 * 只负责「上次成功连接的特权来源」与「是否允许自动重连」两个键值，不持有进程内状态。
 *
 * [autoReconnect] 与 [lastSource] 为同步读取：应用启动阶段需要在协程调度前立即判定
 * 是否保留特权服务生命周期并按来源重连，且底层 MMKV 本身即同步读取，因此不做挂起封装。
 *
 * @author Joker.X
 */
interface PrivilegeStoreDataSource {

    /** 是否允许应用重启后自动重连高级权限。 */
    val autoReconnect: Boolean

    /** 上次成功连接的特权来源，未连接过时为 [PrivilegeSource.NONE]。 */
    val lastSource: PrivilegeSource

    /** 上一次主动启动服务的方式。 */
    var lastTransport: PrivilegeTransport

    /** 是否允许应用被系统结束后在后台自动恢复。 */
    val backgroundResident: Boolean

    /**
     * 记录最近一次成功连接的特权来源，并开启自动重连。
     *
     * @param source 特权来源身份
     * @author Joker.X
     */
    suspend fun saveSource(source: PrivilegeSource)

    /**
     * 记录「后台常驻」偏好。
     *
     * @param enabled 是否启用后台常驻
     * @author Joker.X
     */
    fun setBackgroundResident(enabled: Boolean)

    /** 主动断开后清除自动重连依据，保留后台常驻偏好。 */
    fun clearReconnect()
}
