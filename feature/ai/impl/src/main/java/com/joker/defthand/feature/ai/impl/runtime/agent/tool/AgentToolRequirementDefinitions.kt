package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolSystemAccess

/**
 * 本地工具的静态权限登记表。
 *
 * 工具名与 Root 等级与 Eta 的 `AgentToolRequirements` 对齐，并作为本项目发布与执行的唯一调用契约；
 * 设计文档的工具清单由本表与各工具目录反推维护，两者不一致时以代码为准。登记表只包含无状态数据，
 * 运行期登记与注销由 [DefaultAgentToolRequirementRegistry] 承担。
 *
 * 登记顺序为「先按 Root 等级分组，再按语义叠加标记」：无障碍、GUI 控制权、执行前新观察与
 * 系统能力分别由独立集合声明，新增工具只需参与对应集合。同一工具重复登记视为登记错误，
 * 构造阶段立即失败，避免发布侧与执行侧读取到不同声明。
 *
 * @author Joker.X
 */
internal object AgentToolRequirementDefinitions {

    /** 屏幕观察与 GUI 操作权工具。 */
    private val SCREEN_TOOLS = listOf(
        "observe_screen",
        "ask_explorer",
        "release_gui",
    )

    /** 手势类工具，全部不依赖 Root。 */
    private val GESTURE_TOOLS = listOf(
        "tap",
        "tap_area",
        "tap_element",
        "click_sequence",
        "long_press",
        "long_press_element",
        "swipe",
        "scroll",
        "scroll_element",
    )

    /** 无需特权的文本与系统工具。 */
    private val TEXT_SYSTEM_TOOLS = listOf(
        "type_text",
        "set_clipboard",
        "get_clipboard",
        "wait",
        "wait_for_text",
        "wait_for_package",
    )

    /** 依赖无障碍能力或特殊权限的文本与系统工具。 */
    private val TEXT_SYSTEM_PARTIAL_TOOLS = listOf(
        "press_key",
        "open_system_panel",
    )

    /**
     * 历史文本工具名。
     *
     * 这些名称保留执行契约：旧会话仍可能按旧名称调用，需求注册表必须能给出权限声明；
     * 但它们不再进入模型工具目录，模型侧只有 [TEXT_SYSTEM_TOOLS] 中的写入工具。
     */
    private val LEGACY_TEXT_TOOLS = listOf(
        "input_text",
        "replace_text",
        "clear_text",
        "paste_text",
    )

    /** 无需特权的设备直接控制工具。 */
    private val DEVICE_DIRECT_TOOLS = listOf(
        "get_flashlight",
        "set_flashlight",
        "get_sound_state",
        "device_status",
        "inspect_app",
        "media_control",
        "set_volume",
    )

    /** 设备敏感读取中不依赖 Root、但依赖系统授权或系统查询通道的工具。 */
    private val DEVICE_READ_TOOLS = listOf(
        "recent_app_activity",
        "app_usage_summary",
        "get_current_location",
        "get_device_environment",
    )

    /** 依赖特殊权限或降级路径的设备工具。 */
    private val DEVICE_PARTIAL_TOOLS = listOf(
        "network_info",
        "set_sound_mode",
        "get_current_context",
        "recent_notifications",
        "get_setting",
        "set_alarm",
        "set_timer",
    )

    /** 文件组中需要特殊授权读取图片的工具。 */
    private val FILE_PARTIAL_TOOLS = listOf(
        "read_image",
    )

    /** 必须使用 Root 权限的设备工具。 */
    private val DEVICE_REQUIRED_TOOLS = listOf(
        "get_device_state",
        "get_display_state",
        "set_brightness",
        "set_screen_timeout",
        "set_do_not_disturb",
        "get_hotspot",
        "set_hotspot",
        "wifi_credentials",
        "list_alarms",
        "list_active_timers",
        "read_sms_code",
        "top_memory_apps",
        "top_storage_apps",
        "set_setting",
        "set_device_state",
        "app_state_control",
        "get_logcat",
        "get_health_summary",
    )

    /** 公开网页工具。 */
    private val WEB_TOOLS = listOf(
        "web_search",
        "fetch_url",
    )

    /** 共享离屏浏览器工具。 */
    private val BROWSER_TOOLS = listOf(
        "browser_use",
    )

    /** 文件工具。 */
    private val FILE_TOOLS = listOf(
        "read_file",
        "write_file",
        "edit_file",
        "stat_file",
        "list_directory",
        "glob_files",
        "grep_files",
    )

    /** 手机专属工具。 */
    private val PHONE_TOOLS = listOf(
        "search_apps",
        "launch_app",
        "present_to_user",
        "open_uri",
    )

    /** 记忆工具。 */
    private val MEMORY_TOOLS = listOf(
        "memory_get",
        "memory_write",
    )

    /** 技能工具。 */
    private val SKILL_TOOLS = listOf(
        "skills_list",
        "skills_read",
        "skills_read_resource",
        "skills_list_curated",
        "skills_inspect_github",
        "skills_install_from_github",
        "manage_automation",
    )

    /** 通知历史检索工具。 */
    private val NOTIFICATION_TOOLS = listOf(
        "search_notification_history",
    )

    /** AI 生图工具。 */
    private val IMAGE_GEN_TOOLS = listOf("generate_image")

    /** 子代理派发与档案管理工具。 */
    private val SUBAGENT_TOOLS = listOf(
        "subagent_run",
        "subagent_profile",
    )

    /** 定时任务管理工具与自作用域工具，均为无 Root 要求的域内工具。 */
    private val SCHEDULED_TOOLS = listOf(
        "scheduled_tasks",
        "scheduled_task_update_memo",
        "scheduled_task_report",
    )

    /** 依赖无障碍服务的工具。 */
    private val ACCESSIBILITY_TOOLS = GESTURE_TOOLS + LEGACY_TEXT_TOOLS + listOf(
        "observe_screen",
        "ask_explorer",
        "type_text",
        "press_key",
        "open_system_panel",
        "wait_for_text",
        "wait_for_package",
    )

    /** 占用 GUI 控制权的工具，执行期间持有前台控制权。 */
    private val GUI_TOOLS = GESTURE_TOOLS + LEGACY_TEXT_TOOLS + listOf(
        "observe_screen",
        "type_text",
        "press_key",
        "open_system_panel",
        "wait",
        "wait_for_text",
        "wait_for_package",
        "set_clipboard",
        "get_clipboard",
        "launch_app",
        "present_to_user",
        "open_uri",
    )

    /** 执行前必须重新观察屏幕的工具，旧快照的节点引用不可复用。 */
    private val FRESH_OBSERVATION_TOOLS = GESTURE_TOOLS + LEGACY_TEXT_TOOLS + listOf(
        "type_text",
        "press_key",
    )

    /** 依赖通知访问权的工具。 */
    private val NOTIFICATION_ACCESS_TOOLS = listOf(
        "recent_notifications",
        "search_notification_history",
    )

    /** 依赖应用使用情况访问权的工具。 */
    private val USAGE_ACCESS_TOOLS = listOf(
        "recent_app_activity",
        "app_usage_summary",
    )

    /** 依赖定位权限的工具。 */
    private val LOCATION_ACCESS_TOOLS = listOf(
        "get_current_location",
    )

    /**
     * 静态登记的工具名集合。
     *
     * 运行期登记据此判定同名冲突：内置工具声明优先，外部动态工具不能覆盖同名的静态工具。
     *
     * @author Joker.X
     */
    val staticToolNames: Set<String> by lazy { build().keys }

    /**
     * 构造静态权限登记表。
     *
     * @return 工具名到权限声明的映射，顺序与登记顺序一致
     * @throws IllegalStateException 同一工具重复登记时
     * @author Joker.X
     */
    fun build(): Map<String, LocalToolRequirement> {
        val definitions = LinkedHashMap<String, LocalToolRequirement>()

        fun register(root: RootRequirement, names: List<String>) {
            names.forEach { name ->
                val previous = definitions.put(name, LocalToolRequirement(rootRequirement = root))
                check(previous == null) { "工具权限登记重复：" + name }
            }
        }

        fun flag(names: List<String>, transform: (LocalToolRequirement) -> LocalToolRequirement) {
            names.forEach { name ->
                val declared = definitions.getValue(name)
                definitions[name] = transform(declared)
            }
        }

        register(
            root = RootRequirement.NONE,
            names = SCREEN_TOOLS + GESTURE_TOOLS + TEXT_SYSTEM_TOOLS + LEGACY_TEXT_TOOLS +
                DEVICE_DIRECT_TOOLS + DEVICE_READ_TOOLS + WEB_TOOLS + BROWSER_TOOLS + FILE_TOOLS +
                PHONE_TOOLS + MEMORY_TOOLS + SKILL_TOOLS + SUBAGENT_TOOLS + IMAGE_GEN_TOOLS,
                PHONE_TOOLS + MEMORY_TOOLS + SKILL_TOOLS + SUBAGENT_TOOLS + SCHEDULED_TOOLS,
        )
        register(
            root = RootRequirement.PARTIAL,
            names = TEXT_SYSTEM_PARTIAL_TOOLS + DEVICE_PARTIAL_TOOLS + FILE_PARTIAL_TOOLS +
                NOTIFICATION_TOOLS,
        )
        register(root = RootRequirement.REQUIRED, names = DEVICE_REQUIRED_TOOLS)

        flag(ACCESSIBILITY_TOOLS) { it.copy(accessibility = true) }
        flag(GUI_TOOLS) { it.copy(gui = true) }
        flag(FRESH_OBSERVATION_TOOLS) { it.copy(freshObservation = true) }
        flag(NOTIFICATION_ACCESS_TOOLS) { it.copy(systemAccess = ToolSystemAccess.NOTIFICATIONS) }
        flag(USAGE_ACCESS_TOOLS) { it.copy(systemAccess = ToolSystemAccess.USAGE) }
        flag(LOCATION_ACCESS_TOOLS) { it.copy(systemAccess = ToolSystemAccess.LOCATION) }

        return definitions
    }
}