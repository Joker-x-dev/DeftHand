package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 系统控制工具目录。
 *
 * 声明系统开关、显示、热点、闹钟、计时与音量控制工具的 Schema；参数名、必填项、枚举值与取值范围
 * 取自 Eta 同名工具，模型侧调用契约保持一致。
 *
 * 工具按 Eta 的直接控制分组归入 [AgentToolCategory.DEVICE_DIRECT]，由
 * [AgentToolCatalogOptions.deviceDirectTools] 决定是否参与发布，执行身份与系统授权由目录按需求注册表判定。
 *
 * 执行侧依赖高级服务命令通道、系统设置读写、热点管理接口、系统时钟仓库与音频服务；
 * 这些能力未随本分区交付时仍然发布定义，保证模型侧工具目录与 Eta 一致。
 *
 * @author Joker.X
 */
internal class AgentSystemControlToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.DEVICE_DIRECT

    /**
     * 列出系统控制工具条目。
     *
     * @param options 目录开关，关闭设备直接控制分组时返回空列表
     * @param capabilities 当前设备能力快照，分区不按其收窄，可用性由目录组装器统一裁决
     * @return 系统控制工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.deviceDirectTools) return emptyList()
        return listOf(
            agentToolDescriptor(
                name = BuiltinTool.GET_DEVICE_STATE,
                description = "查询指定系统开关，不用 GUI。",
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
                ),
                required = listOf("target"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.GET_DISPLAY_STATE,
                description = "查询亮度、自动亮度、旋转和息屏时间。",
            ),
            agentToolDescriptor(
                name = BuiltinTool.SET_BRIGHTNESS,
                description = "按系统亮度滑块百分比设置并读回验证；不支持可靠百分比接口时明确失败。",
                properties = linkedMapOf(
                    "percent" to AgentToolSchema.integer(
                        "亮度百分比，0 到 100。",
                        minimum = 0,
                        maximum = 100,
                    ),
                ),
                required = listOf("percent"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.SET_SCREEN_TIMEOUT,
                description = "设置无操作后的自动息屏秒数，并读回验证。",
                properties = linkedMapOf(
                    "seconds" to AgentToolSchema.integer(
                        "自动息屏秒数，15 到 1800。",
                        minimum = 15,
                        maximum = 1800,
                    ),
                ),
                required = listOf("seconds"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.GET_HOTSPOT,
                description = "查询互联网共享热点是否开启；需要系统提供兼容接口。",
            ),
            agentToolDescriptor(
                name = BuiltinTool.SET_ALARM,
                description = "直接创建系统闹钟，不要用 GUI。涉及相对日期时先用 get_current_context 换算；" +
                    "hour/minute 使用设备本地时间。系统不接受直达操作时可能只打开时钟页面。",
                properties = linkedMapOf(
                    "hour" to AgentToolSchema.integer("0 到 23", minimum = 0, maximum = 23),
                    "minute" to AgentToolSchema.integer("0 到 59", minimum = 0, maximum = 59),
                    "label" to AgentToolSchema.text("闹钟标签，最多 100 字", maxLength = 100),
                    "repeat_days" to AgentToolSchemaExtensions.enumStringArray(
                        "重复星期；不提供表示仅下一次",
                        maxItems = 7,
                        "mon",
                        "tue",
                        "wed",
                        "thu",
                        "fri",
                        "sat",
                        "sun",
                    ),
                    "vibrate" to AgentToolSchema.boolean("是否振动，默认 true"),
                ),
                required = listOf("hour", "minute"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.SET_TIMER,
                description = "直接创建系统计时器，不要用 GUI。duration_seconds 必须是 1 到 86400 秒。",
                properties = linkedMapOf(
                    "duration_seconds" to AgentToolSchema.integer(
                        "计时秒数",
                        minimum = 1,
                        maximum = 86_400,
                    ),
                    "label" to AgentToolSchema.text("计时器标签，最多 100 字", maxLength = 100),
                ),
                required = listOf("duration_seconds"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.SET_VOLUME,
                description = "直接设置系统音量，不要操作音量 GUI。",
                properties = linkedMapOf(
                    "stream" to AgentToolSchema.enumString(
                        "音量通道",
                        "media",
                        "alarm",
                        "ring",
                        "notification",
                        "voice_call",
                        "system",
                    ),
                    "percent" to AgentToolSchema.integer(
                        "0 到 100 的音量百分比",
                        minimum = 0,
                        maximum = 100,
                    ),
                    "user_id" to AgentToolSchema.userId(),
                ),
                required = listOf("stream", "percent"),
            ),
        )
    }
}
