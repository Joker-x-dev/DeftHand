package com.joker.defthand.feature.ai.impl.runtime.mcp.server

import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor

/**
 * DeftHand 本地工具到对外开放分级的唯一映射。
 *
 * 只有在此显式登记的本机工具才会出现在本地 MCP 服务中；记忆、技能、子代理、自动化任务以及运行期
 * 登记的外部 MCP 工具均不对外。工具名必须对应 DeftHand 实际接入执行层的工具，新增工具需先完成
 * 归类再开放。
 *
 * @author Joker.X
 */
internal object McpServerToolPolicy {

    /** 工具名到分级的映射，构造阶段校验重名。 */
    private val tiers: Map<String, McpExposureTier> = buildMap {
        /** 批量登记同一分级的工具名。 */
        fun assign(tier: McpExposureTier, names: List<String>) = names.forEach { name ->
            check(put(name, tier) == null) { "Duplicate MCP exposure tier: $name" }
        }
        assign(
            McpExposureTier.BASIC,
            listOf(
                "get_current_context", "search_apps", "device_status", "inspect_app", "network_info",
                "top_memory_apps", "top_storage_apps", "list_alarms", "list_active_timers",
                "get_flashlight", "get_device_state", "get_display_state", "get_sound_state", "get_hotspot",
            ),
        )
        assign(
            McpExposureTier.DEVICE_CONTROL,
            listOf(
                "set_alarm", "set_timer", "set_volume", "media_control", "launch_app", "open_uri",
                "set_sound_mode", "set_do_not_disturb", "set_hotspot", "set_flashlight", "set_brightness",
                "set_screen_timeout",
            ),
        )
        assign(
            McpExposureTier.SCREEN,
            listOf(
                "observe_screen", "ask_explorer", "release_gui", "present_to_user", "tap", "tap_area",
                "tap_element", "click_sequence", "long_press", "long_press_element", "swipe", "scroll",
                "scroll_element", "type_text", "press_key", "set_clipboard", "wait", "wait_for_text",
                "wait_for_package", "open_system_panel",
            ),
        )
        assign(
            McpExposureTier.PERSONAL,
            listOf(
                "get_clipboard", "get_setting", "get_logcat", "recent_notifications",
                "search_notification_history", "recent_app_activity", "app_usage_summary",
                "get_current_location", "get_device_environment", "get_health_summary",
            ),
        )
        assign(McpExposureTier.CREDENTIALS, listOf("read_sms_code", "wifi_credentials"))
        assign(
            McpExposureTier.SYSTEM_MODIFY,
            listOf("set_setting", "set_device_state", "app_state_control"),
        )
        assign(
            McpExposureTier.TERMINAL,
            listOf(
                "read_file", "write_file", "edit_file", "stat_file", "list_directory", "glob_files",
                "grep_files", "read_image",
            ),
        )
        assign(McpExposureTier.WEB, listOf("web_search", "fetch_url", "browser_use"))
    }

    /** 已归类的工具名集合。 */
    val classifiedToolNames: Set<String> get() = tiers.keys

    /** 明确不对外提供的本机或运行期工具名，用于设置页展示与策略核对。 */
    val excludedToolNames: Set<String> = setOf(
        "memory_get", "memory_write", "mind_read", "mind_update", "mind_write_brief", "mind_forget", "skills_list", "skills_read", "skills_read_resource",
        "skills_list_curated", "skills_inspect_github", "skills_install_from_github", "manage_automation",
        "subagent", "generate_image",
        "scheduled_tasks", "scheduled_task_update_memo", "scheduled_task_report",
        "subagent_run", "subagent_profile",
    )

    /**
     * 查询工具所属的对外开放分级。
     *
     * @param toolName 工具名
     * @return 对应分级，未归类或明确排除时为 null
     */
    fun tierOf(toolName: String): McpExposureTier? = tiers[toolName]

    /**
     * 判断工具是否允许在当前开放分级下对 MCP 客户端发布。
     *
     * @param toolName 工具名
     * @param tiers 已开放的分级集合
     * @return 已归类且所属分级已开放时为 true
     */
    fun isExposed(toolName: String, tiers: Set<McpExposureTier>): Boolean = tierOf(toolName) in tiers

    /**
     * 从工具目录条目中筛出可对外的本机工具。
     *
     * 目录条目必须处于启用状态并带有参数 Schema；外部动态注册工具一律不发布。
     *
     * @param descriptors 工具目录全部条目
     * @param tiers 已开放的分级集合
     * @return 按目录顺序排列的可对外条目
     */
    fun exposedDescriptors(
        descriptors: List<AgentToolDescriptor>,
        tiers: Set<McpExposureTier>,
    ): List<AgentToolDescriptor> = descriptors.filter { descriptor ->
        !descriptor.external && descriptor.enabled && descriptor.schema != null && isExposed(descriptor.name, tiers)
    }

    /**
     * 汇总指定条目实际覆盖的分级，用于设置页判断哪些分级在本机存在可用工具。
     *
     * @param descriptors 已按设备能力与目录开关裁剪的工具条目
     * @return 存在至少一个可用工具的分级集合
     */
    fun availableTiers(descriptors: List<AgentToolDescriptor>): Set<McpExposureTier> =
        descriptors.asSequence()
            .filter { it.enabled && it.schema != null }
            .mapNotNull { tierOf(it.name) }
            .toSet()
}
