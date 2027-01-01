package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 设备敏感操作工具目录。
 *
 * 声明响铃模式、勿扰策略、个人热点、系统设置、系统开关与包状态控制工具的 Schema；
 * 参数名、必填项、枚举值与取值范围取自 Eta 同名工具，模型侧调用契约保持一致。
 *
 * 工具按 Eta 的写入分组归入 [AgentToolCategory.DEVICE_SENSITIVE_ACTION]，由
 * [AgentToolCatalogOptions.deviceSensitiveActionTools] 决定是否参与发布，执行身份与系统授权由目录按需求注册表判定。
 *
 * 执行侧依赖高级服务命令通道、通知策略服务、热点管理接口、系统设置写入与包状态控制；
 * 这些能力未随本分区交付时仍然发布定义。
 *
 * @author Joker.X
 */
internal class AgentDeviceSensitiveActionToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.DEVICE_SENSITIVE_ACTION

    /**
     * 列出设备敏感操作工具条目。
     *
     * @param options 目录开关，关闭设备敏感操作分组时返回空列表
     * @param capabilities 当前设备能力快照，分区不按其收窄，可用性由目录组装器统一裁决
     * @return 设备敏感操作工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.deviceSensitiveActionTools) return emptyList()
        return listOf(
            agentToolDescriptor(
                name = BuiltinTool.SET_SOUND_MODE,
                description = "设置正常、静音或振动模式并验证；普通身份可能需要勿扰访问权限。",
                properties = linkedMapOf(
                    "mode" to AgentToolSchema.enumString(
                        "响铃模式。",
                        "normal",
                        "silent",
                        "vibrate",
                    ),
                ),
                required = listOf("mode"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.SET_DO_NOT_DISTURB,
                description = "直接设置勿扰策略并读回验证。",
                properties = linkedMapOf(
                    "mode" to AgentToolSchema.enumString(
                        "勿扰模式。",
                        "off",
                        "priority",
                        "alarms",
                        "silent",
                    ),
                ),
                required = listOf("mode"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.SET_HOTSPOT,
                description = "使用现有热点配置开启或关闭网络共享，不更改名称和密码。",
                properties = linkedMapOf(
                    "enabled" to AgentToolSchema.boolean("目标状态，true 开启，false 关闭。"),
                ),
                required = listOf("enabled"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.SET_SETTING,
                description = "修改一个 Android Settings 值，并读回验证。user_id 默认当前应用所属用户；" +
                    "global 命名空间影响设备。仅 verified=true 表示已确认目标值，未确认时不要直接重放。",
                properties = linkedMapOf(
                    "namespace" to AgentToolSchema.enumString(
                        "设置命名空间",
                        "system",
                        "secure",
                        "global",
                    ),
                    "key" to AgentToolSchema.text("精确设置键", maxLength = 200),
                    "value" to AgentToolSchema.text("新值", maxLength = 2_000),
                    "user_id" to AgentToolSchema.userId(),
                ),
                required = listOf("namespace", "key", "value"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.SET_DEVICE_STATE,
                description = "直接设置 Wi‑Fi、蓝牙、移动数据、飞行模式、定位、NFC、省电、自动旋转、自动亮度、深色模式和夜间模式并读回状态。" +
                    "异步切换尚未完成时返回未确认，请检查状态，不要直接重放。",
                properties = linkedMapOf(
                    "target" to AgentToolSchema.enumString(
                        "系统开关名称。",
                        "wifi",
                        "bluetooth",
                        "mobile_data",
                        "airplane_mode",
                        "location",
                        "nfc",
                        "battery_saver",
                        "auto_rotate",
                        "auto_brightness",
                        "dark_mode",
                        "night_light",
                    ),
                    "enabled" to AgentToolSchema.boolean("true 启用，false 关闭。"),
                    "user_id" to AgentToolSchema.userId(),
                ),
                required = listOf("target", "enabled"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.APP_STATE_CONTROL,
                description = "停止、冻结或解冻当前 Android 用户中的一个精确包名，包括系统应用，并读回 stopped/enabled 状态。" +
                    "仅 verified=true 表示目标状态已确认；不跨用户或工作资料执行。",
                properties = linkedMapOf(
                    "package_name" to AgentToolSchema.text("精确 Android 包名", maxLength = 255),
                    "action" to AgentToolSchema.enumString(
                        "动作",
                        "force_stop",
                        "freeze",
                        "unfreeze",
                    ),
                    "user_id" to AgentToolSchema.userId(),
                ),
                required = listOf("package_name", "action"),
            ),
        )
    }
}
