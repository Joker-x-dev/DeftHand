package com.joker.defthand.feature.ai.impl.model

import androidx.annotation.DrawableRes
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.service.R as CoreServiceRes
import com.joker.defthand.feature.ai.api.R as AiApiRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 工具展示信息。
 *
 * 工具目录只声明工具 ID，界面需要中文名称与图标：本对象按工具 ID 提供展示名与图标资源，
 * 覆盖当前发布的全部工具。未登记的工具回落英文 ID 与通用工具图标，保证新增工具不会导致崩溃。
 *
 * 名称与图标是展示数据，不参与工具发布与执行判断；权限、分组与启用状态仍由工具目录与需求注册表决定。
 *
 * @author Joker.X
 */
internal object AiToolDisplay {

    /** 工具 ID 到中文显示名。 */
    private val names: Map<String, String> = mapOf(
        // 屏幕观察
        "observe_screen" to "观察屏幕",
        "ask_explorer" to "查找界面元素",
        "release_gui" to "释放手机操作",
        // 手势
        "tap" to "点击",
        "tap_area" to "点击区域",
        "tap_element" to "点击元素",
        "click_sequence" to "连续点击",
        "long_press" to "长按",
        "long_press_element" to "长按元素",
        "swipe" to "滑动",
        "scroll" to "滚动",
        "scroll_element" to "滚动元素",
        // 文本与系统按键
        "type_text" to "输入文字",
        "set_clipboard" to "写入剪贴板",
        "get_clipboard" to "读取剪贴板",
        "press_key" to "按键",
        "wait" to "等待",
        "wait_for_text" to "等待文本",
        "wait_for_package" to "等待应用",
        "open_system_panel" to "系统面板",
        // 设备直接控制
        "get_flashlight" to "查询手电筒",
        "set_flashlight" to "设置手电筒",
        "get_sound_state" to "查询声音状态",
        "device_status" to "设备状态",
        "network_info" to "网络状态",
        "inspect_app" to "检查应用",
        "media_control" to "媒体控制",
        "top_memory_apps" to "内存排行",
        "top_storage_apps" to "存储排行",
        // 系统控制
        "get_device_state" to "查询系统开关",
        "get_display_state" to "查询显示状态",
        "set_brightness" to "设置亮度",
        "set_screen_timeout" to "设置息屏时间",
        "get_hotspot" to "查询热点",
        "set_alarm" to "设置闹钟",
        "set_timer" to "设置计时器",
        "set_volume" to "设置音量",
        // 设备敏感读取
        "wifi_credentials" to "Wi-Fi 密码",
        "list_alarms" to "闹钟列表",
        "list_active_timers" to "活动计时器",
        "read_sms_code" to "读取验证码",
        "get_setting" to "读取系统设置",
        "recent_app_activity" to "最近应用",
        "app_usage_summary" to "应用使用统计",
        "get_current_location" to "当前位置",
        "get_device_environment" to "设备环境",
        "get_health_summary" to "健康摘要",
        "get_logcat" to "系统日志",
        // 设备敏感操作
        "set_sound_mode" to "设置声音模式",
        "set_do_not_disturb" to "设置勿扰模式",
        "set_hotspot" to "设置热点",
        "set_setting" to "修改系统设置",
        "set_device_state" to "网络开关",
        "app_state_control" to "应用状态",
        // 网页与浏览器
        "web_search" to "搜索网页",
        "fetch_url" to "读取网页正文",
        "browser_use" to "Agent 浏览器",
        "generate_image" to "AI 生图",
        // 文件与图片
        "read_image" to "读取图片",
        "read_file" to "读取文件",
        "write_file" to "写入文件",
        "edit_file" to "精确编辑文件",
        "stat_file" to "查看文件信息",
        "list_directory" to "列目录",
        "glob_files" to "按路径查找文件",
        "grep_files" to "搜索文件内容",
        // 应用与系统入口
        "get_current_context" to "时间与位置",
        "search_apps" to "搜索应用",
        "launch_app" to "打开 App",
        "present_to_user" to "呈现到主屏",
        "open_uri" to "用应用打开",
        // 记忆
        "memory_get" to "读取记忆",
        "memory_write" to "整理记忆",
        // 技能
        "skills_list" to "列出技能",
        "skills_read" to "读取技能",
        "skills_read_resource" to "读取技能资源",
        "skills_list_curated" to "精选技能",
        "skills_inspect_github" to "检查 GitHub 技能",
        "skills_install_from_github" to "安装 GitHub 技能",
        "manage_automation" to "管理录制与规则",
        // 子代理
        "subagent_run" to "派发子代理",
        "subagent_profile" to "管理子代理档案",
        // 通知
        "recent_notifications" to "读取通知",
        "search_notification_history" to "通知历史",
    )

    /** 工具 ID 到图标资源。 */
    private val icons: Map<String, Int> = mapOf(
        // 屏幕观察
        "observe_screen" to AiImplRes.drawable.ic_tabler_eye,
        "ask_explorer" to CoreRes.drawable.ic_tabler_search,
        "release_gui" to AiImplRes.drawable.ic_tabler_lock_open,
        // 手势
        "tap" to AiImplRes.drawable.ic_tabler_hand_click,
        "tap_area" to CoreRes.drawable.ic_tabler_focus_centered,
        "tap_element" to AiImplRes.drawable.ic_tabler_pointer,
        "click_sequence" to AiImplRes.drawable.ic_tabler_hand_click,
        "long_press" to AiImplRes.drawable.ic_tabler_hand_stop,
        "long_press_element" to AiImplRes.drawable.ic_tabler_hand_finger,
        "swipe" to AiImplRes.drawable.ic_tabler_swipe,
        "scroll" to CoreRes.drawable.ic_tabler_arrows_sort,
        "scroll_element" to AiImplRes.drawable.ic_tabler_mouse,
        // 文本与系统按键
        "type_text" to AiImplRes.drawable.ic_tabler_keyboard,
        "set_clipboard" to AiImplRes.drawable.ic_tabler_clipboard_text,
        "get_clipboard" to AiImplRes.drawable.ic_tabler_clipboard,
        "press_key" to AiImplRes.drawable.ic_tabler_command,
        "wait" to AiImplRes.drawable.ic_tabler_clock,
        "wait_for_text" to AiImplRes.drawable.ic_tabler_text_recognition,
        "wait_for_package" to AiImplRes.drawable.ic_tabler_apps,
        "open_system_panel" to AiImplRes.drawable.ic_tabler_layout_navbar,
        // 设备直接控制
        "get_flashlight" to AiImplRes.drawable.ic_tabler_bulb,
        "set_flashlight" to AiImplRes.drawable.ic_tabler_bolt,
        "get_sound_state" to AiApiRes.drawable.ic_tabler_volume,
        "device_status" to AiImplRes.drawable.ic_tabler_device_mobile,
        "network_info" to AiImplRes.drawable.ic_tabler_wifi,
        "inspect_app" to AiImplRes.drawable.ic_tabler_shield_check,
        "media_control" to CoreRes.drawable.ic_tabler_player_play,
        "top_memory_apps" to AiApiRes.drawable.ic_tabler_database,
        "top_storage_apps" to AiImplRes.drawable.ic_tabler_device_floppy,
        // 系统控制
        "get_device_state" to CoreRes.drawable.ic_tabler_adjustments_horizontal,
        "get_display_state" to AiImplRes.drawable.ic_tabler_sun,
        "set_brightness" to AiImplRes.drawable.ic_tabler_brightness_up,
        "set_screen_timeout" to AiImplRes.drawable.ic_tabler_clock,
        "get_hotspot" to AiImplRes.drawable.ic_tabler_wifi,
        "set_alarm" to AiImplRes.drawable.ic_tabler_alarm,
        "set_timer" to AiImplRes.drawable.ic_tabler_hourglass,
        "set_volume" to AiApiRes.drawable.ic_tabler_volume,
        // 设备敏感读取
        "wifi_credentials" to AiImplRes.drawable.ic_tabler_wifi,
        "list_alarms" to AiImplRes.drawable.ic_tabler_alarm,
        "list_active_timers" to AiImplRes.drawable.ic_tabler_hourglass,
        "read_sms_code" to AiImplRes.drawable.ic_tabler_key,
        "get_setting" to CoreRes.drawable.ic_tabler_adjustments_horizontal,
        "recent_app_activity" to AiImplRes.drawable.ic_tabler_history,
        "app_usage_summary" to AiImplRes.drawable.ic_tabler_chart_line,
        "get_current_location" to AiApiRes.drawable.ic_tabler_route,
        "get_device_environment" to AiImplRes.drawable.ic_tabler_device_mobile,
        "get_health_summary" to CoreRes.drawable.ic_tabler_heart,
        "get_logcat" to AiApiRes.drawable.ic_tabler_file,
        // 设备敏感操作
        "set_sound_mode" to AiApiRes.drawable.ic_tabler_volume,
        "set_do_not_disturb" to AiImplRes.drawable.ic_tabler_bell_off,
        "set_hotspot" to AiImplRes.drawable.ic_tabler_wifi,
        "set_setting" to CoreRes.drawable.ic_tabler_adjustments_horizontal,
        "set_device_state" to AiImplRes.drawable.ic_tabler_device_mobile,
        "app_state_control" to AiImplRes.drawable.ic_tabler_apps,
        // 网页与浏览器
        "web_search" to CoreRes.drawable.ic_tabler_search,
        "fetch_url" to AiImplRes.drawable.ic_tabler_world,
        "browser_use" to AiImplRes.drawable.ic_tabler_browser,
        "generate_image" to AiApiRes.drawable.ic_tabler_photo,
        // 文件与图片
        "read_image" to AiApiRes.drawable.ic_tabler_photo,
        "read_file" to AiApiRes.drawable.ic_tabler_file,
        "write_file" to AiImplRes.drawable.ic_tabler_file_text_plus,
        "edit_file" to CoreRes.drawable.ic_tabler_pencil,
        "stat_file" to AiImplRes.drawable.ic_tabler_info_circle,
        "list_directory" to AiApiRes.drawable.ic_tabler_folder,
        "glob_files" to AiImplRes.drawable.ic_tabler_folder_search,
        "grep_files" to AiImplRes.drawable.ic_tabler_file_text_search,
        // 应用与系统入口
        "get_current_context" to AiImplRes.drawable.ic_tabler_clock,
        "search_apps" to CoreRes.drawable.ic_tabler_search,
        "launch_app" to AiImplRes.drawable.ic_tabler_apps,
        "present_to_user" to AiImplRes.drawable.ic_tabler_presentation,
        "open_uri" to AiImplRes.drawable.ic_tabler_external_link,
        // 记忆
        "memory_get" to CoreRes.drawable.ic_tabler_brain,
        "memory_write" to CoreRes.drawable.ic_tabler_pencil,
        // 技能
        "skills_list" to AiImplRes.drawable.ic_tabler_puzzle,
        "skills_read" to AiImplRes.drawable.ic_tabler_puzzle,
        "skills_read_resource" to AiImplRes.drawable.ic_tabler_puzzle,
        "skills_list_curated" to AiImplRes.drawable.ic_tabler_puzzle,
        "skills_inspect_github" to AiImplRes.drawable.ic_tabler_puzzle,
        "skills_install_from_github" to AiImplRes.drawable.ic_tabler_puzzle,
        "manage_automation" to AiImplRes.drawable.ic_tabler_tool,
        // 子代理
        "subagent_run" to AiImplRes.drawable.ic_tabler_ai_agent,
        "subagent_profile" to AiImplRes.drawable.ic_tabler_users,
        // 通知
        "recent_notifications" to AiImplRes.drawable.ic_tabler_bell,
        "search_notification_history" to CoreRes.drawable.ic_tabler_search,
    )

    /** 通用兜底图标。 */
    private val fallbackIcon: Int = AiImplRes.drawable.ic_tabler_tool

    /**
     * 查询工具中文显示名。
     *
     * @param toolId 工具 ID
     * @return 中文显示名，未登记时回落工具 ID
     * @author Joker.X
     */
    fun name(toolId: String): String = names[toolId] ?: toolId

    /**
     * 查询工具图标资源。
     *
     * @param toolId 工具 ID
     * @return 图标资源，未登记时回落通用工具图标
     * @author Joker.X
     */
    @DrawableRes
    fun icon(toolId: String): Int = icons[toolId] ?: fallbackIcon

    /**
     * 判断工具是否有中文显示名。
     *
     * @param toolId 工具 ID
     * @return 已登记时为 true
     * @author Joker.X
     */
    fun hasName(toolId: String): Boolean = toolId in names

    /**
     * 判断工具是否有专属图标。
     *
     * @param toolId 工具 ID
     * @return 已登记专属图标时为 true
     * @author Joker.X
     */
    fun hasIcon(toolId: String): Boolean = toolId in icons

    /** 已登记显示名的工具 ID 集合。 */
    fun nameToolIds(): Set<String> = names.keys

    /** 已登记专属图标的工具 ID 集合。 */
    fun iconToolIds(): Set<String> = icons.keys
}