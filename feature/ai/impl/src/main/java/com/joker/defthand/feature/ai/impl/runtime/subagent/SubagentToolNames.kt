package com.joker.defthand.feature.ai.impl.runtime.subagent

/**
 * 子代理工具名与工具集合。
 *
 * [ALL] 是子代理相关工具的全部名称，用于两处硬约束：工具目录不向子代理自身发布这些工具，
 * 子代理的受限执行入口也拒绝这些名称，因此嵌套深度上限为 1 层，且不依赖调用方自觉。
 *
 * [GUI_FORBIDDEN] 是独占前台 GUI、剪贴板输入与交互式浏览器等工具：并发子代理同时操作会互相抢占
 * 前台控制权，因此无论档案如何配置都不向子代理发布。
 *
 * [READ_ONLY] 是默认开放给子代理的只读工具集合。采用封闭白名单而非按工具名排除写入工具，
 * 新增工具不会因为遗漏判断被默认授权给子代理。
 *
 * @author Joker.X
 */
internal object SubagentToolNames {

    /** 发起子代理的工具名。 */
    const val RUN = "subagent_run"

    /** 档案管理工具名。 */
    const val PROFILE = "subagent_profile"

    /** 子代理相关工具名集合，禁止发布给子代理自身。 */
    val ALL: Set<String> = linkedSetOf(RUN, PROFILE)

    /**
     * 禁止发布给子代理的工具。
     *
     * 覆盖屏幕观察、手势、文本输入、等待、前台应用启动、交互式浏览器、记忆写入与技能安装：
     * 这些能力要么独占前台交互，要么直接改动主运行的持久状态。
     */
    val GUI_FORBIDDEN: Set<String> = linkedSetOf(
        "observe_screen",
        "release_gui",
        "tap",
        "tap_area",
        "tap_element",
        "long_press",
        "long_press_element",
        "swipe",
        "scroll",
        "scroll_element",
        "type_text",
        "set_clipboard",
        "press_key",
        "wait",
        "wait_for_text",
        "wait_for_package",
        "open_system_panel",
        "launch_app",
        "present_to_user",
        "open_uri",
        "browser_use",
        "memory_write",
        "skills_install_from_github",
        "media_control",
    )

    /** 仅允许主对话运行调用的工具：依赖主运行的用户附件与会话上下文。 */
    val MAIN_RUN_ONLY: Set<String> = linkedSetOf("generate_image")

    /** 默认开放给子代理的只读工具。 */
    val READ_ONLY: Set<String> = linkedSetOf(
        "read_file",
        "stat_file",
        "list_directory",
        "glob_files",
        "grep_files",
        "read_image",
        "web_search",
        "fetch_url",
        "get_current_context",
        "search_apps",
        "inspect_app",
        "device_status",
        "network_info",
        "top_memory_apps",
        "top_storage_apps",
        "get_setting",
        "get_logcat",
        "get_current_location",
        "list_alarms",
        "list_active_timers",
        "get_health_summary",
        "recent_notifications",
        "search_notification_history",
        "recent_app_activity",
        "app_usage_summary",
        "get_clipboard",
        "get_flashlight",
        "get_sound_state",
        "get_device_state",
        "get_display_state",
        "get_hotspot",
        "memory_get",
        "skills_list",
        "skills_read",
        "skills_read_resource",
        "skills_list_curated",
        "skills_inspect_github",
    )
}