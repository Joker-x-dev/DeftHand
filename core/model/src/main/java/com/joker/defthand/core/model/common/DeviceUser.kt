package com.joker.defthand.core.model.common

/**
 * 设备用户。
 *
 * 特权服务可以枚举设备上的其他用户，用于把其他用户下安装的应用一并纳入匹配与展示。
 *
 * @param id 用户 ID
 * @param name 用户名称，部分系统上为空
 * @author Joker.X
 */
data class DeviceUser(
    val id: Int,
    val name: String?,
)
