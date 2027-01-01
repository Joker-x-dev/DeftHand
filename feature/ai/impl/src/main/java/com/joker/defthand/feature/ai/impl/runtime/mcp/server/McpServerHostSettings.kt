package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import com.joker.defthand.core.automation.privilege.PrivilegeSource
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities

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
 * @param allowRoot 是否允许使用 Root 身份执行外部请求
 * @param allowShell 是否允许使用 Shell 身份执行外部请求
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
    /** 外部 Shell 执行独立授权，不继承 Root 开关。 */
    val allowShell: Boolean = false,
) {
    /**
     * 按工具执行当时的身份匹配独立授权。
     * @param source 连接身份
     * @return 是否允许该身份执行外部请求
     */
    fun allows(source: PrivilegeSource): Boolean = when (source) {
        PrivilegeSource.ROOT -> allowRoot
        PrivilegeSource.SHELL -> allowShell
        else -> false
    }

    /**
     * 仅收窄设备能力，禁止策略开关模拟未连接的服务。
     * @param device 当前设备状态
     * @return 对外可用的设备能力
     */
    fun restrict(device: AgentToolCapabilities): AgentToolCapabilities = device.copy(
        rootAvailable = device.rootAvailable && allowRoot,
        shellAvailable = device.shellAvailable && allowShell,
    )

    companion object {
        /** 默认监听端口。 */
        const val DEFAULT_PORT = 8790
    }
}
