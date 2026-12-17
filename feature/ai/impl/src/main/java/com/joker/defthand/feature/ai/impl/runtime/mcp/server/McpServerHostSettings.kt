package com.joker.defthand.feature.ai.impl.runtime.mcp.server

/**
 * 本地 MCP 服务的持久化配置。
 *
 * 服务默认关闭且仅监听本机回环地址；开放分级默认只包含基础信息与设备控制，Root 默认关闭，
 * 敏感调用默认需要手机主人在通知上确认。
 *
 * @param enabled 是否启用服务
 * @param lanEnabled 是否允许局域网访问
 * @param port 首选监听端口
 * @param tiers 已开放的能力分级集合
 * @param allowRoot 是否允许对外使用依赖 Root 的工具
 * @param confirmSensitive 是否在手机上确认敏感调用
 * @author Joker.X
 */
internal data class McpServerHostSettings(
    /** 服务总开关。 */
    val enabled: Boolean = false,
    /** 是否监听全部网卡并接受私有网段来源。 */
    val lanEnabled: Boolean = false,
    /** 首选监听端口。 */
    val port: Int = DEFAULT_PORT,
    /** 已开放的能力分级集合。 */
    val tiers: Set<McpExposureTier> = McpExposureTier.defaults,
    /** 是否允许对外使用依赖 Root 的工具。 */
    val allowRoot: Boolean = false,
    /** 敏感分级调用是否需要在通知上确认。 */
    val confirmSensitive: Boolean = true,
) {
    companion object {
        /** 默认监听端口。 */
        const val DEFAULT_PORT = 8790
    }
}
