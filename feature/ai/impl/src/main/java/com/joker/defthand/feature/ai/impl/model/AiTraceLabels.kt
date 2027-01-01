package com.joker.defthand.feature.ai.impl.model

import java.util.Locale

/**
 * 过程展示字段：中文键名与已本地化的值。
 *
 * 列表与详情只消费该结构，原始键名与原始 JSON 只进入「查看原始数据」折叠区。
 *
 * @param key 中文键名
 * @param value 已本地化的值
 * @author Joker.X
 */
internal data class TraceField(
    val key: String,
    val value: String,
)

/**
 * 工具轨迹的中文文案表。
 *
 * 集中放置工具动作、参数字段、结果字段、浏览器动作与失败原因的中文映射，供格式化器与界面共用；
 * 新增工具时只需在这里补条目，未知工具统一回落「执行操作」。
 *
 * @author Joker.X
 */
internal object AiTraceLabels {

    /** 动作参数值到中文短语：覆盖浏览器、媒体与应用状态。 */
    val ACTION_VALUES: Map<String, String> = mapOf(
        "navigate" to "打开网页",
        "get_readable" to "提取正文",
        "get_text" to "读取文本",
        "find_elements" to "查找元素",
        "click" to "点击网页",
        "type" to "输入内容",
        "scroll" to "滚动网页",
        "screenshot" to "网页截图",
        "get_page_info" to "查看网页信息",
        "go_back" to "网页后退",
        "go_forward" to "网页前进",
        "reload" to "刷新网页",
        "wait_for_selector" to "等待网页元素",
        "play" to "播放",
        "pause" to "暂停",
        "play_pause" to "播放或暂停",
        "next" to "下一个",
        "previous" to "上一个",
        "stop" to "停止",
        "force_stop" to "强制停止",
        "freeze" to "冻结",
        "unfreeze" to "解冻",
        "list" to "查看列表",
        "get" to "查看",
        "save" to "保存",
        "delete" to "删除",
    )

    /** 工具 ID 到中文动作。 */
    val ACTION_LABELS: Map<String, String> = mapOf(
        // 屏幕观察与手势
        "discover_capabilities" to "查找可用功能",
        "list_tools" to "查询可用工具",
        "load_tools" to "加载工具",
        "observe_screen" to "观察屏幕",
        "ask_explorer" to "查找界面元素",
        "release_gui" to "释放手机操作",
        "tap" to "点击屏幕",
        "tap_area" to "点击区域",
        "tap_element" to "点击元素",
        "click_sequence" to "连续点击",
        "long_press" to "长按屏幕",
        "long_press_element" to "长按元素",
        "swipe" to "滑动屏幕",
        "scroll" to "滚动屏幕",
        "scroll_element" to "滚动元素",
        // 文本与按键
        "type_text" to "输入文本",
        "set_clipboard" to "粘贴文本",
        "get_clipboard" to "读取剪贴板",
        "press_key" to "按键",
        "wait" to "等待",
        "wait_for_text" to "等待文本出现",
        "wait_for_package" to "等待应用就绪",
        "open_system_panel" to "打开系统面板",
        // 网页
        "web_search" to "搜索网页",
        "fetch_url" to "读取网页",
        "browser_use" to "浏览器操作",
        "generate_image" to "AI 生图",
        "open_uri" to "用应用打开",
        // 文件与图片
        "read_image" to "查看图片",
        "read_file" to "读取文件",
        "write_file" to "写入文件",
        "edit_file" to "精确编辑文件",
        "stat_file" to "查看文件信息",
        "list_directory" to "列出目录",
        "glob_files" to "按路径查找文件",
        "grep_files" to "搜索文件内容",
        // 应用与系统入口
        "inspect_app" to "检查应用",
        "search_apps" to "搜索应用",
        "launch_app" to "打开应用",
        "present_to_user" to "呈现到主屏",
        "get_current_context" to "读取时间与位置",
        // 记忆与技能
        "memory_get" to "读取记忆",
        "memory_write" to "整理记忆",
        "skills_list" to "查看技能列表",
        "skills_read" to "读取技能",
        "skills_read_resource" to "读取技能资源",
        "skills_list_curated" to "浏览精选技能",
        "skills_inspect_github" to "查看技能详情",
        "skills_install_from_github" to "安装技能",
        "scheduled_tasks" to "管理定时任务",
        "scheduled_task_update_memo" to "更新任务备忘",
        "scheduled_task_report" to "提交任务报告",
        "manage_automation" to "管理录制与规则",
        // 子智能体与通知
        "subagent" to "子智能体",
        "recent_notifications" to "读取通知",
        "search_notification_history" to "搜索通知历史",
        // 设备直接控制
        "get_flashlight" to "查询手电筒",
        "set_flashlight" to "设置手电筒",
        "get_sound_state" to "查询声音状态",
        "device_status" to "查看设备状态",
        "network_info" to "查看网络信息",
        "media_control" to "控制媒体播放",
        "top_memory_apps" to "查看内存占用排行",
        "top_storage_apps" to "查看存储占用排行",
        // 系统控制
        "get_device_state" to "查询系统开关",
        "get_display_state" to "查询显示状态",
        "set_brightness" to "设置亮度",
        "set_screen_timeout" to "设置息屏时间",
        "get_hotspot" to "查询热点",
        "set_alarm" to "设置闹钟",
        "set_timer" to "设置计时器",
        "set_volume" to "调整音量",
        // 设备敏感读取
        "wifi_credentials" to "读取 Wi-Fi 密码",
        "list_alarms" to "查看闹钟列表",
        "list_active_timers" to "查看计时器",
        "read_sms_code" to "读取短信验证码",
        "get_setting" to "读取系统设置",
        "recent_app_activity" to "查看应用活动",
        "app_usage_summary" to "查看应用使用统计",
        "get_current_location" to "获取当前位置",
        "get_device_environment" to "查看设备环境",
        "get_health_summary" to "查看健康摘要",
        "get_logcat" to "读取系统日志",
        // 设备敏感操作
        "set_sound_mode" to "设置声音模式",
        "set_do_not_disturb" to "设置勿扰模式",
        "set_hotspot" to "设置热点",
        "set_setting" to "修改系统设置",
        "set_device_state" to "修改设备状态",
        "app_state_control" to "管理应用状态",
    )

    /** 未知工具的统一动作文案。 */
    const val UNKNOWN_ACTION = "执行操作"

    /** 浏览器动作中文。 */
    val BROWSER_ACTIONS: Map<String, String> = mapOf(
        "navigate" to "打开网页",
        "get_readable" to "提取正文",
        "get_text" to "读取文本",
        "find_elements" to "查找元素",
        "click" to "点击网页",
        "type" to "输入内容",
        "scroll" to "滚动网页",
        "screenshot" to "网页截图",
        "get_page_info" to "查看网页信息",
        "go_back" to "网页后退",
        "go_forward" to "网页前进",
        "reload" to "刷新网页",
        "wait_for_selector" to "等待网页元素",
    )

    /** 参数与结果字段的中文键名。 */
    val FIELD_LABELS: Map<String, String> = mapOf(
        "query" to "关键词",
        "text" to "文本",
        "url" to "地址",
        "display_url" to "地址",
        "uri" to "链接",
        "host" to "域名",
        "title" to "标题",
        "action" to "动作",
        "index" to "元素序号",
        "direction" to "方向",
        "amount" to "幅度",
        "button" to "按键",
        "duration_ms" to "时长",
        "timeout_ms" to "超时时间",
        "x" to "横坐标",
        "y" to "纵坐标",
        "x1" to "起点横坐标",
        "y1" to "起点纵坐标",
        "x2" to "终点横坐标",
        "y2" to "终点纵坐标",
        "package_name" to "应用",
        "app_name" to "应用名称",
        "path" to "路径",
        "content" to "内容",
        "old_text" to "原文本",
        "new_text" to "新文本",
        "max_chars" to "最大字符数",
        "offset_chars" to "起始位置",
        "document_id" to "文档编号",
        "include_screenshot" to "包含截图",
        "include_ui_tree" to "界面树",
        "read_image" to "读取图片",
        "submit" to "提交",
        "mode" to "模式",
        "enabled" to "启用",
        "key" to "键名",
        "value" to "值",
        "status" to "状态",
        "ok" to "状态",
        "http_status" to "网络状态",
        "message" to "说明",
        "node_count" to "节点数量",
        "ui_tree_status" to "界面树状态",
        "datetime" to "时间",
        "timezone" to "时区",
        "weekday" to "星期",
        "location" to "位置",
        "latitude" to "纬度",
        "longitude" to "经度",
        "accuracy_m" to "精度",
        "age_s" to "更新于",
        "count" to "数量",
        "results" to "结果",
        "matches" to "匹配",
        "items" to "条目",
        "apps" to "应用",
        "entries" to "内容",
        "bytes_read" to "已读字节",
        "replacements" to "替换次数",
        "truncated" to "已截断",
        "has_more" to "还有更多",
        "success" to "结果",
        "released" to "已释放",
        "gui_control" to "界面控制",
        "waited_ms" to "等待时长",
    )

    /** 只保留在原始数据里的机器字段。 */
    val MACHINE_ONLY_KEYS: Set<String> = setOf(
        "epoch_millis",
        "observation_id",
        "observation_ttl_ms",
        "coordinate_space",
        "coordinate_note",
        "observation_note",
        "tool",
        "code",
    )

    /** 工具失败码的中文短语。 */
    val FAILURE_PHRASES: Map<String, String> = mapOf(
        "BROWSER_NAVIGATION_TIMEOUT" to "页面加载超时",
        "BROWSER_SCRIPT_TIMEOUT" to "网页脚本超时",
        "BROWSER_SCRIPT_FAILED" to "网页脚本执行失败",
        "BROWSER_ELEMENT_NOT_FOUND" to "未找到网页元素",
        "BROWSER_HTTP_ERROR" to "网页返回错误",
        "BROWSER_NO_PAGE" to "没有可用的网页",
        "BROWSER_HISTORY_UNAVAILABLE" to "没有可用的浏览历史",
        "BROWSER_SESSION_CLOSED" to "浏览器会话已关闭",
        "BROWSER_CANCELLED" to "网页操作已取消",
        "WEB_NETWORK_ERROR" to "网络连接失败",
        "TARGET_NOT_FOUND" to "未找到目标元素",
        "TARGET_NOT_VISIBLE" to "目标元素不可见",
        "TARGET_OCCLUDED" to "目标元素被遮挡",
        "TARGET_DISABLED" to "目标元素不可用",
        "TARGET_NOT_EDITABLE" to "目标元素不可编辑",
        "NODE_NOT_FOUND" to "未找到界面节点",
        "NODE_INVALID" to "界面节点已失效",
        "TARGET_LOST" to "目标已丢失",
        "OBSERVATION_MISSING" to "缺少页面观察",
        "OBSERVATION_EXPIRED" to "页面观察已过期",
        "ACTION_FAILED" to "操作未生效",
        "TEXT_INPUT_UNAVAILABLE" to "输入框不可用",
        "CLIPBOARD_UNAVAILABLE" to "剪贴板不可用",
        "WAIT_TIMEOUT" to "等待超时",
        "TOOL_EXECUTION_FAILED" to "工具执行失败",
        "INVALID_ARGUMENTS" to "参数不合法",
        "ACCESSIBILITY_UNAVAILABLE" to "无障碍服务未连接",
        "ACCESSIBILITY_PERMISSION_DENIED" to "无障碍权限被拒绝",
        "NO_SCREEN_ELEMENTS" to "没有读取到界面元素",
        "SCREEN_CAPTURE_FAILED" to "屏幕截图失败",
        "APP_NOT_FOUND" to "未找到应用",
        "FILE_NOT_FOUND" to "文件不存在",
        "FILE_ACCESS_DENIED" to "没有文件访问权限",
        "PATH_OUTSIDE_SANDBOX" to "路径超出可访问范围",
        "INVALID_PATH" to "路径不合法",
        "CONTENT_TOO_LARGE" to "内容过大",
        "PRIVILEGE_PERMISSION_DENIED" to "权限不足",
        "PRIVILEGE_UNAVAILABLE" to "提权通道不可用",
        "DEVICE_UNSUPPORTED" to "设备不支持该操作",
        "STATE_UNAVAILABLE" to "系统状态不可用",
        "STATE_CHANGE_UNCONFIRMED" to "状态变更未确认",
    )

    /**
     * 工具动作文案。
     *
     * @param toolName 工具名
     * @return 中文动作，未知工具回落「执行操作」
     * @author Joker.X
     */
    fun actionLabel(toolName: String): String = ACTION_LABELS[toolName] ?: ModelToolGroup.byId[toolName]?.title ?: BuiltinTool.byId[toolName]?.title ?: UNKNOWN_ACTION

    /**
     * 浏览器动作文案。
     *
     * @param raw 动作名
     * @return 中文动作
     * @author Joker.X
     */
    fun browserAction(raw: String?): String {
        val key = raw?.trim()?.lowercase(Locale.US).orEmpty()
        return BROWSER_ACTIONS[key] ?: "浏览器操作"
    }

    /**
     * 动作参数值文案。
     *
     * @param raw 动作值
     * @return 中文短语，未知时为 null
     * @author Joker.X
     */
    fun actionValue(raw: String?): String? {
        val key = raw?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
        return ACTION_VALUES[key]
    }

    /**
     * 失败码文案。
     *
     * @param code 失败码
     * @return 中文短语，未知时为 null
     * @author Joker.X
     */
    fun failurePhrase(code: String?): String? {
        val key = code?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return FAILURE_PHRASES[key]
    }
}