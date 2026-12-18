package com.joker.defthand.feature.ai.impl.runtime.mcp.server

/**
 * 本地 MCP 服务对外开放的能力分级。
 *
 * 分级决定工具是否默认开放与是否需要手机主人确认；默认值即设置页首次展示的状态。
 *
 * @param wireValue 持久化使用的稳定取值
 * @param defaultEnabled 首次启用服务时是否默认开放
 * @param requiresConfirmation 每次调用是否需要手机主人确认
 * @author Joker.X
 */
internal enum class McpExposureTier(
    /** 持久化使用的稳定取值。 */
    val wireValue: String,
    /** 首次启用服务时是否默认开放。 */
    val defaultEnabled: Boolean,
    /** 每次调用是否需要手机主人确认。 */
    val requiresConfirmation: Boolean,
) {
    /** 基础只读信息。 */
    BASIC("basic", defaultEnabled = true, requiresConfirmation = false),

    /** 设备直接控制。 */
    DEVICE_CONTROL("device_control", defaultEnabled = true, requiresConfirmation = false),

    /** 屏幕观察与操控。 */
    SCREEN("screen", defaultEnabled = false, requiresConfirmation = false),

    /** 个人数据读取。 */
    PERSONAL("personal", defaultEnabled = false, requiresConfirmation = true),

    /** 验证码与凭据。 */
    CREDENTIALS("credentials", defaultEnabled = false, requiresConfirmation = true),

    /** 系统修改与删除。 */
    SYSTEM_MODIFY("system_modify", defaultEnabled = false, requiresConfirmation = true),

    /** 终端与文件。 */
    TERMINAL("terminal", defaultEnabled = false, requiresConfirmation = false),

    /** 网页与浏览器。 */
    WEB("web", defaultEnabled = false, requiresConfirmation = false);

    companion object {

        /** 默认开放的分级集合。 */
        val defaults: Set<McpExposureTier> = entries.filterTo(linkedSetOf()) { it.defaultEnabled }

        /**
         * 按持久化取值查找分级。
         *
         * @param value 持久化取值
         * @return 对应分级，未知取值为 null
         */
        fun fromWireValue(value: String): McpExposureTier? = entries.firstOrNull { it.wireValue == value }
    }
}
