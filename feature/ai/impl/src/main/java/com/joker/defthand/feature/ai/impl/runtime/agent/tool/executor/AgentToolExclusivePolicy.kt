package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 工具共享执行范围判定。
 *
 * 屏幕、剪贴板、前台界面与设备状态的写操作，以及会改写共享观测快照的工具，都占用同一份
 * 手机控制权；只有无副作用的读取、网络查询与子代理派发入口无需互斥。默认按占用处理，
 * 新增工具未登记为豁免时自动受共享闸门保护。
 *
 * @author Joker.X
 */
internal object AgentToolExclusivePolicy {

    /** 无需与其它调用互斥的工具名集合。 */
    private val concurrentTools: Set<String> = setOf(
        // 文件与记忆只读
        "read_file", "stat_file", "list_directory", "glob_files", "grep_files", "read_image", "memory_get",
        // 网络检索与远程技能目录只读
        "web_search", "fetch_url", "skills_list", "skills_read", "skills_read_resource",
        "skills_list_curated", "skills_inspect_github",
        // 设备状态只读
        "get_current_context", "get_setting", "get_device_state", "get_display_state", "get_flashlight",
        "get_sound_state", "get_hotspot", "get_logcat", "get_current_location", "get_device_environment",
        "get_health_summary", "device_status", "network_info", "inspect_app", "search_apps",
        "app_usage_summary", "recent_app_activity", "recent_notifications", "search_notification_history",
        "top_memory_apps", "top_storage_apps", "read_sms_code", "wifi_credentials",
        "list_alarms", "list_active_timers",
        // 子智能体派发入口自身不占用屏幕或设备；子智能体内部每次工具调用都再次经过本判定，
        // 派发等待期间释放共享闸门，避免并发子任务的受保护工具等待父入口持有的互斥量。
        "subagent",
        "subagent_run",
    )

    /**
     * 判断工具是否需要进入共享独占范围。
     *
     * @param toolName 内置工具名
     * @return 需要独占执行时为 true
     * @author Joker.X
     */
    fun requiresExclusiveAccess(toolName: String): Boolean = toolName !in concurrentTools
}
