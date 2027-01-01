package com.joker.defthand.feature.ai.impl.runtime.agent.tool

/**
 * 敏感工具策略。
 *
 * 标记原始参数与结果不得进入持久会话的工具。集合覆盖设计文档的敏感工具清单，以及读取设备标识、
 * 个人内容与凭据的工具；外部注册工具（如 MCP 工具）按其前缀统一标记，避免逐个维护。
 *
 * 清单中尚未移植的工具名保持登记，移植后无需再次修改策略。
 *
 * @author Joker.X
 */
internal object AgentSensitiveToolPolicy {
    /** 只读操作不需要写入审批。 */
    private val automationQueries = setOf("macro.list", "macro.steps", "rule.list", "rule.steps", "snapshot.list")

    /**
     * @param name 工具名称
     * @param arguments 工具参数
     * @return 编辑自动化内容或读取快照文字时要求确认
     */
    fun requiresAutomationApproval(name: String, arguments: String): Boolean {
        if (name != "manage_automation") return false
        val op = try {
            val json = kotlinx.serialization.json.Json.parseToJsonElement(arguments) as? kotlinx.serialization.json.JsonObject
            (json?.get("op") as? kotlinx.serialization.json.JsonPrimitive)?.content
        } catch (_: IllegalArgumentException) {
            null
        }
        return op !in automationQueries
    }


    /** 外部注册工具名前缀，此类工具的来源与内容不可预知。 */
    private const val EXTERNAL_TOOL_PREFIX = "mcp_"

    /** 敏感工具名集合。 */
    private val SENSITIVE_TOOLS = setOf(
        "mind_read", "mind_update", "mind_write_brief", "mind_forget",
        "get_setting",
        "set_setting",
        "wifi_credentials",
        "recent_notifications",
        "search_notification_history",
        "recent_app_activity",
        "app_usage_summary",
        "get_current_location",
        "get_device_environment",
        "get_health_summary",
        "list_alarms",
        "list_active_timers",
        "read_sms_code",
        "get_logcat",
        "search_media",
        "search_audio",
        "search_recordings",
        "search_files",
        "search_calendar_events",
        "search_contacts",
        "search_call_history",
        "search_messages",
        "search_downloads",
        "search_notes",
        "search_coloros_notes",
        "search_recording_summaries",
        "search_coloros_memories",
        "search_system_memories",
        "search_saved_places",
        "search_personal_orders",
        "search_qq_chat_images",
        "search_wechat_chat_images",
        "read_image",
    )

    /**
     * 判断工具是否为敏感工具。
     *
     * @param toolName 工具名
     * @return 原始参数与结果禁止写入持久会话时为 true
     * @author Joker.X
     */
    fun isSensitive(toolName: String): Boolean =
        toolName.startsWith(EXTERNAL_TOOL_PREFIX) || toolName in SENSITIVE_TOOLS
}
