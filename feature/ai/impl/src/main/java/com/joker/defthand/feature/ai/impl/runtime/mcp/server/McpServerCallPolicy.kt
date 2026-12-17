package com.joker.defthand.feature.ai.impl.runtime.mcp.server

/**
 * 本地 MCP 服务敏感调用确认策略。
 *
 * 敏感分级调用默认必须经手机主人确认；只有系统通知可用且用户主动关闭确认开关时才跳过确认。
 * 通知不可用时即使关闭确认开关也不能放行，调用会被拒绝为确认不可用。
 *
 * @author Joker.X
 */
internal object McpServerCallPolicy {

    /**
     * 判断一次调用是否需要弹出确认。
     *
     * @param tier 工具所属分级
     * @param confirmSensitive 配置中的敏感确认开关
     * @param notificationsEnabled 系统通知是否可用
     * @return 需要请求确认时为 true
     */
    fun requiresConfirmation(
        tier: McpExposureTier,
        confirmSensitive: Boolean,
        notificationsEnabled: Boolean,
    ): Boolean = tier.requiresConfirmation && (confirmSensitive || !notificationsEnabled)
}
