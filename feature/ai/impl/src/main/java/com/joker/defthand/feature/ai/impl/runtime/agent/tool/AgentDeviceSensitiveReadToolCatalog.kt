package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 设备敏感读取工具目录。
 *
 * 声明保存的 Wi‑Fi 凭据、闹钟、计时器、短信验证码、系统设置、设备日志、应用使用情况、位置、
 * 设备环境与健康摘要读取工具的 Schema；参数名、必填项与取值范围取自 Eta 同名工具，
 * 模型侧调用契约保持一致。
 *
 * 条目全部由 [AgentSensitiveToolPolicy] 标记为敏感，原始参数与结果不写入持久会话。分组开关
 * [AgentToolCatalogOptions.deviceSensitiveReadTools] 关闭时整个分区不参与发布。
 *
 * 执行侧依赖高级服务命令通道、系统设置读取、日志采集、使用情况访问与定位权限；
 * 这些能力未随本分区交付时仍然发布定义。
 *
 * @author Joker.X
 */
internal class AgentDeviceSensitiveReadToolCatalog : AgentToolCatalogSection {

    /** 分区类别。 */
    override val category: AgentToolCategory = AgentToolCategory.DEVICE_SENSITIVE_READ

    /**
     * 列出设备敏感读取工具条目。
     *
     * @param options 目录开关，关闭设备敏感读取分组时返回空列表
     * @param capabilities 当前设备能力快照，分区不按其收窄，可用性由目录组装器统一裁决
     * @return 设备敏感读取工具条目列表
     * @author Joker.X
     */
    override fun descriptors(
        options: AgentToolCatalogOptions,
        capabilities: AgentToolCapabilities,
    ): List<AgentToolDescriptor> {
        if (!options.deviceSensitiveReadTools) return emptyList()
        return listOf(
            agentToolDescriptor(
                name = BuiltinTool.WIFI_CREDENTIALS,
                description = "读取手机保存的 Wi‑Fi 名称与密码。原始结果不会持久化。",
                properties = linkedMapOf(
                    "ssid" to AgentToolSchema.text(
                        "可选的精确 Wi‑Fi 名称",
                        maxLength = 128,
                    ),
                    "limit" to AgentToolSchema.integer(
                        "最多返回数量，默认 20",
                        minimum = 1,
                        maximum = 50,
                    ),
                ),
            ),
            agentToolDescriptor(
                name = BuiltinTool.LIST_ALARMS,
                description = "读取时钟中的原始闹钟 ID、时间、重复规则和开关；可筛选并分页。",
                properties = linkedMapOf(
                    "enabled_only" to AgentToolSchema.boolean("是否只返回已启用闹钟，默认 true"),
                    "query" to AgentToolSchema.text("可选标签关键词", maxLength = 200),
                    "hour" to AgentToolSchema.integer("指定小时", minimum = 0, maximum = 23),
                    "minute" to AgentToolSchema.integer("指定分钟", minimum = 0, maximum = 59),
                    "offset" to AgentToolSchema.integer("分页起点", minimum = 0, maximum = 10_000),
                    "limit" to AgentToolSchema.integer(
                        "最多返回数量，默认 20",
                        minimum = 1,
                        maximum = 50,
                    ),
                ),
            ),
            agentToolDescriptor(
                name = BuiltinTool.LIST_ACTIVE_TIMERS,
                description = "读取 ColorOS 时钟中正在运行或暂停的计时器。",
                properties = linkedMapOf(
                    "limit" to AgentToolSchema.integer(
                        "最多返回数量，默认 20",
                        minimum = 1,
                        maximum = 50,
                    ),
                ),
            ),
            agentToolDescriptor(
                name = BuiltinTool.READ_SMS_CODE,
                description = "从最近短信中只提取 4 到 8 位验证码、发送方和时间，不返回完整短信正文。",
                properties = linkedMapOf(
                    "max_age_minutes" to AgentToolSchema.integer(
                        "只检查多少分钟内的短信，默认 10",
                        minimum = 1,
                        maximum = 1_440,
                    ),
                ),
            ),
            agentToolDescriptor(
                name = BuiltinTool.GET_SETTING,
                description = "读取一个 Android Settings 值。结果可能包含设备标识等敏感信息，原始结果不会持久化。",
                properties = linkedMapOf(
                    "namespace" to AgentToolSchema.enumString(
                        "设置命名空间",
                        "system",
                        "secure",
                        "global",
                    ),
                    "key" to AgentToolSchema.text("精确设置键", maxLength = 200),
                    "user_id" to AgentToolSchema.userId(),
                ),
                required = listOf("namespace", "key"),
            ),
            agentToolDescriptor(
                name = BuiltinTool.RECENT_APP_ACTIVITY,
                description = "读取最近打开应用的时间顺序，需要系统使用情况访问权。",
                properties = linkedMapOf(
                    "package_name" to AgentToolSchema.text("可选精确包名", maxLength = 255),
                    "max_age_hours" to AgentToolSchema.integer(
                        "回溯小时数，默认 24",
                        minimum = 1,
                        maximum = 168,
                    ),
                    "limit" to AgentToolSchema.integer(
                        "最多返回数量，默认 20",
                        minimum = 1,
                        maximum = 50,
                    ),
                ),
            ),
            agentToolDescriptor(
                name = BuiltinTool.APP_USAGE_SUMMARY,
                description = "按前台时长汇总最近应用使用情况，需要系统使用情况访问权。",
                properties = linkedMapOf(
                    "max_age_hours" to AgentToolSchema.integer(
                        "统计小时数，默认 24",
                        minimum = 1,
                        maximum = 168,
                    ),
                    "limit" to AgentToolSchema.integer(
                        "最多返回数量，默认 20",
                        minimum = 1,
                        maximum = 50,
                    ),
                ),
            ),
            agentToolDescriptor(
                name = BuiltinTool.GET_CURRENT_LOCATION,
                description = "读取系统已有的最近位置，不持续监听或主动唤醒 GPS。",
            ),
            agentToolDescriptor(
                name = BuiltinTool.GET_DEVICE_ENVIRONMENT,
                description = "读取锁屏、勿扰、铃声、音频输出和外接显示器状态。",
            ),
            agentToolDescriptor(
                name = BuiltinTool.GET_HEALTH_SUMMARY,
                description = "汇总系统健康数据中的步数、睡眠、运动、心率、体重和血氧；不返回原始测量序列。",
                properties = linkedMapOf(
                    "days" to AgentToolSchema.integer(
                        "汇总最近天数，默认 7",
                        minimum = 1,
                        maximum = 30,
                    ),
                ),
            ),
            agentToolDescriptor(
                name = BuiltinTool.GET_LOGCAT,
                description = DESCRIPTION_GET_LOGCAT,
                properties = linkedMapOf(
                    "query" to AgentToolSchema.text("可选过滤文本", maxLength = 200),
                    "max_lines" to AgentToolSchema.integer(
                        "最多返回匹配行数，默认 200；另有总字符上限",
                        minimum = 1,
                        maximum = 500,
                    ),
                    "scan_lines" to AgentToolSchema.integer(
                        "最多采集的最近日志行数，默认 2000，与返回行数不同",
                        minimum = 1,
                        maximum = 10_000,
                    ),
                    "pid" to AgentToolSchema.integer(
                        "只采集此进程 PID",
                        minimum = 1,
                        maximum = Int.MAX_VALUE,
                    ),
                    "tag" to JsonObject(
                        AgentToolSchema.text(
                            "精确日志 tag，仅字母、数字、下划线、点或连字符",
                            maxLength = 100,
                        ) + ("pattern" to JsonPrimitive("^[A-Za-z0-9_.-]{1,100}$")),
                    ),
                    "level" to AgentToolSchema.enumString(
                        "最低优先级，默认 V",
                        "V",
                        "D",
                        "I",
                        "W",
                        "E",
                        "F",
                    ),
                    "buffer" to AgentToolSchema.enumString(
                        "日志缓冲区，默认 default",
                        "main",
                        "system",
                        "crash",
                        "events",
                        "radio",
                        "all",
                        "default",
                    ),
                    "since" to AgentToolSchema.text(
                        "样本中的起始时间，带时区的 ISO 8601 格式，如 2026-10-05T08:00:00Z",
                        maxLength = 64,
                    ),
                ),
            ),
        )
    }

    /** 设备敏感读取工具面向模型的用途说明。 */
    private companion object {

        /** 读取设备日志。 */
        const val DESCRIPTION_GET_LOGCAT =
            "读取设备日志环形缓冲区的有界样本，需要已连接的 Shell 或 Root 服务。先按 PID/tag/level/buffer 采集最近 scan_lines 条，" +
                "再按 since/query 过滤并返回最近 max_lines 条。无匹配不代表更早记录不存在；" +
                "查看 scan_start/end、scan_limited、has_more 和 complete_within_scan。日志不是按 Android 用户隔离的。"
    }
}
