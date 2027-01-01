package com.joker.defthand.feature.ai.impl.model

import androidx.annotation.DrawableRes
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.service.R as CoreServiceRes
import com.joker.defthand.feature.ai.api.R as AiApiRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames
import com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenToolCatalog

/**
 * 内置工具的协议标识和展示信息，外部扩展工具使用各自注册的名称。
 * @property id 模型调用与持久化使用的稳定标识
 * @property title 中文功能名称
 * @property icon 列表图标
 */
internal enum class BuiltinTool(
    val id: String,
    val title: String,
    @get:DrawableRes val icon: Int,
) {
    /** 观察屏幕。 */
    OBSERVE_SCREEN("observe_screen", "观察屏幕", AiImplRes.drawable.ic_tabler_eye),
    /** 查找界面元素。 */
    ASK_EXPLORER("ask_explorer", "查找界面元素", CoreRes.drawable.ic_tabler_search),
    /** 释放手机操作。 */
    RELEASE_GUI("release_gui", "释放手机操作", AiImplRes.drawable.ic_tabler_lock_open),
    /** 点击。 */
    TAP("tap", "点击", AiImplRes.drawable.ic_tabler_hand_click),
    /** 点击区域。 */
    TAP_AREA("tap_area", "点击区域", CoreRes.drawable.ic_tabler_focus_centered),
    /** 点击元素。 */
    TAP_ELEMENT("tap_element", "点击元素", AiImplRes.drawable.ic_tabler_pointer),
    /** 连续点击。 */
    CLICK_SEQUENCE("click_sequence", "连续点击", AiImplRes.drawable.ic_tabler_hand_click),
    /** 长按。 */
    LONG_PRESS("long_press", "长按", AiImplRes.drawable.ic_tabler_hand_stop),
    /** 长按元素。 */
    LONG_PRESS_ELEMENT("long_press_element", "长按元素", AiImplRes.drawable.ic_tabler_hand_finger),
    /** 滑动。 */
    SWIPE("swipe", "滑动", AiImplRes.drawable.ic_tabler_swipe),
    /** 滚动。 */
    SCROLL("scroll", "滚动", CoreRes.drawable.ic_tabler_arrows_sort),
    /** 滚动元素。 */
    SCROLL_ELEMENT("scroll_element", "滚动元素", AiImplRes.drawable.ic_tabler_mouse),
    /** 输入文字。 */
    TYPE_TEXT("type_text", "输入文字", AiImplRes.drawable.ic_tabler_keyboard),
    /** 写入剪贴板。 */
    SET_CLIPBOARD("set_clipboard", "写入剪贴板", AiImplRes.drawable.ic_tabler_clipboard_text),
    /** 读取剪贴板。 */
    GET_CLIPBOARD("get_clipboard", "读取剪贴板", AiImplRes.drawable.ic_tabler_clipboard),
    /** 按键。 */
    PRESS_KEY("press_key", "按键", AiImplRes.drawable.ic_tabler_command),
    /** 等待。 */
    WAIT("wait", "等待", AiImplRes.drawable.ic_tabler_clock),
    /** 等待文本。 */
    WAIT_FOR_TEXT("wait_for_text", "等待文本", AiImplRes.drawable.ic_tabler_text_recognition),
    /** 等待应用。 */
    WAIT_FOR_PACKAGE("wait_for_package", "等待应用", AiImplRes.drawable.ic_tabler_apps),
    /** 系统面板。 */
    OPEN_SYSTEM_PANEL("open_system_panel", "系统面板", AiImplRes.drawable.ic_tabler_layout_navbar),
    /** 查询手电筒。 */
    GET_FLASHLIGHT("get_flashlight", "查询手电筒", AiImplRes.drawable.ic_tabler_bulb),
    /** 设置手电筒。 */
    SET_FLASHLIGHT("set_flashlight", "设置手电筒", AiImplRes.drawable.ic_tabler_bolt),
    /** 查询声音状态。 */
    GET_SOUND_STATE("get_sound_state", "查询声音状态", AiApiRes.drawable.ic_tabler_volume),
    /** 设备状态。 */
    DEVICE_STATUS("device_status", "设备状态", AiImplRes.drawable.ic_tabler_device_mobile),
    /** 网络状态。 */
    NETWORK_INFO("network_info", "网络状态", AiImplRes.drawable.ic_tabler_wifi),
    /** 检查应用。 */
    INSPECT_APP("inspect_app", "检查应用", AiImplRes.drawable.ic_tabler_shield_check),
    /** 媒体控制。 */
    MEDIA_CONTROL("media_control", "媒体控制", CoreRes.drawable.ic_tabler_player_play),
    /** 内存排行。 */
    TOP_MEMORY_APPS("top_memory_apps", "内存排行", AiApiRes.drawable.ic_tabler_database),
    /** 存储排行。 */
    TOP_STORAGE_APPS("top_storage_apps", "存储排行", AiImplRes.drawable.ic_tabler_device_floppy),
    /** 查询系统开关。 */
    GET_DEVICE_STATE("get_device_state", "查询系统开关", CoreRes.drawable.ic_tabler_adjustments_horizontal),
    /** 查询显示状态。 */
    GET_DISPLAY_STATE("get_display_state", "查询显示状态", AiImplRes.drawable.ic_tabler_sun),
    /** 设置亮度。 */
    SET_BRIGHTNESS("set_brightness", "设置亮度", AiImplRes.drawable.ic_tabler_brightness_up),
    /** 设置息屏时间。 */
    SET_SCREEN_TIMEOUT("set_screen_timeout", "设置息屏时间", AiImplRes.drawable.ic_tabler_clock),
    /** 查询热点。 */
    GET_HOTSPOT("get_hotspot", "查询热点", AiImplRes.drawable.ic_tabler_wifi),
    /** 设置闹钟。 */
    SET_ALARM("set_alarm", "设置闹钟", AiImplRes.drawable.ic_tabler_alarm),
    /** 设置计时器。 */
    SET_TIMER("set_timer", "设置计时器", AiImplRes.drawable.ic_tabler_hourglass),
    /** 设置音量。 */
    SET_VOLUME("set_volume", "设置音量", AiApiRes.drawable.ic_tabler_volume),
    /** Wi-Fi 密码。 */
    WIFI_CREDENTIALS("wifi_credentials", "Wi-Fi 密码", AiImplRes.drawable.ic_tabler_wifi),
    /** 闹钟列表。 */
    LIST_ALARMS("list_alarms", "闹钟列表", AiImplRes.drawable.ic_tabler_alarm),
    /** 活动计时器。 */
    LIST_ACTIVE_TIMERS("list_active_timers", "活动计时器", AiImplRes.drawable.ic_tabler_hourglass),
    /** 读取验证码。 */
    READ_SMS_CODE("read_sms_code", "读取验证码", AiImplRes.drawable.ic_tabler_key),
    /** 读取系统设置。 */
    GET_SETTING("get_setting", "读取系统设置", CoreRes.drawable.ic_tabler_adjustments_horizontal),
    /** 最近应用。 */
    RECENT_APP_ACTIVITY("recent_app_activity", "最近应用", AiImplRes.drawable.ic_tabler_history),
    /** 应用使用统计。 */
    APP_USAGE_SUMMARY("app_usage_summary", "应用使用统计", AiImplRes.drawable.ic_tabler_chart_line),
    /** 当前位置。 */
    GET_CURRENT_LOCATION("get_current_location", "当前位置", AiApiRes.drawable.ic_tabler_route),
    /** 设备环境。 */
    GET_DEVICE_ENVIRONMENT("get_device_environment", "设备环境", AiImplRes.drawable.ic_tabler_device_mobile),
    /** 健康摘要。 */
    GET_HEALTH_SUMMARY("get_health_summary", "健康摘要", CoreRes.drawable.ic_tabler_heart),
    /** 系统日志。 */
    GET_LOGCAT("get_logcat", "系统日志", AiApiRes.drawable.ic_tabler_file),
    /** 设置声音模式。 */
    SET_SOUND_MODE("set_sound_mode", "设置声音模式", AiApiRes.drawable.ic_tabler_volume),
    /** 设置勿扰模式。 */
    SET_DO_NOT_DISTURB("set_do_not_disturb", "设置勿扰模式", AiImplRes.drawable.ic_tabler_bell_off),
    /** 设置热点。 */
    SET_HOTSPOT("set_hotspot", "设置热点", AiImplRes.drawable.ic_tabler_wifi),
    /** 修改系统设置。 */
    SET_SETTING("set_setting", "修改系统设置", CoreRes.drawable.ic_tabler_adjustments_horizontal),
    /** 网络开关。 */
    SET_DEVICE_STATE("set_device_state", "网络开关", AiImplRes.drawable.ic_tabler_device_mobile),
    /** 应用状态。 */
    APP_STATE_CONTROL("app_state_control", "应用状态", AiImplRes.drawable.ic_tabler_apps),
    /** 搜索网页。 */
    WEB_SEARCH("web_search", "搜索网页", CoreRes.drawable.ic_tabler_search),
    /** 读取网页正文。 */
    FETCH_URL("fetch_url", "读取网页正文", AiImplRes.drawable.ic_tabler_world),
    /** 网页操作。 */
    BROWSER_USE("browser_use", "网页操作", AiImplRes.drawable.ic_tabler_browser),
    /** AI 生图。 */
    GENERATE_IMAGE(ImageGenToolCatalog.TOOL_NAME, "AI 生图", AiApiRes.drawable.ic_tabler_photo),
    /** 读取图片。 */
    READ_IMAGE("read_image", "读取图片", AiApiRes.drawable.ic_tabler_photo),
    /** 读取文件。 */
    READ_FILE("read_file", "读取文件", AiApiRes.drawable.ic_tabler_file),
    /** 写入文件。 */
    WRITE_FILE("write_file", "写入文件", AiImplRes.drawable.ic_tabler_file_text_plus),
    /** 精确编辑文件。 */
    EDIT_FILE("edit_file", "精确编辑文件", CoreRes.drawable.ic_tabler_pencil),
    /** 查看文件信息。 */
    STAT_FILE("stat_file", "查看文件信息", AiImplRes.drawable.ic_tabler_info_circle),
    /** 列目录。 */
    LIST_DIRECTORY("list_directory", "列目录", AiApiRes.drawable.ic_tabler_folder),
    /** 按路径查找文件。 */
    GLOB_FILES("glob_files", "按路径查找文件", AiImplRes.drawable.ic_tabler_folder_search),
    /** 搜索文件内容。 */
    GREP_FILES("grep_files", "搜索文件内容", AiImplRes.drawable.ic_tabler_file_text_search),
    /** 时间与位置。 */
    GET_CURRENT_CONTEXT("get_current_context", "时间与位置", AiImplRes.drawable.ic_tabler_clock),
    /** 搜索应用。 */
    SEARCH_APPS("search_apps", "搜索应用", CoreRes.drawable.ic_tabler_search),
    /** 打开应用。 */
    LAUNCH_APP("launch_app", "打开应用", AiImplRes.drawable.ic_tabler_apps),
    /** 呈现到主屏。 */
    PRESENT_TO_USER("present_to_user", "呈现到主屏", AiImplRes.drawable.ic_tabler_presentation),
    /** 用应用打开。 */
    OPEN_URI("open_uri", "用应用打开", AiImplRes.drawable.ic_tabler_external_link),
    /** 读取记忆。 */
    MEMORY_GET("memory_get", "读取记忆", CoreRes.drawable.ic_tabler_brain),
    /** 整理记忆。 */
    MEMORY_WRITE("memory_write", "整理记忆", CoreRes.drawable.ic_tabler_pencil),
    /** 查看个人文档。 */
    MIND_READ("mind_read", "查看个人文档", CoreRes.drawable.ic_tabler_brain),
    /** 更新个人文档。 */
    MIND_UPDATE("mind_update", "更新个人文档", CoreRes.drawable.ic_tabler_pencil),
    /** 保存探索笔记。 */
    MIND_WRITE_BRIEF("mind_write_brief", "保存探索笔记", CoreRes.drawable.ic_tabler_pencil),
    /** 遗忘指定内容。 */
    MIND_FORGET("mind_forget", "遗忘指定内容", CoreRes.drawable.ic_tabler_brain),
    /** 列出技能。 */
    SKILLS_LIST("skills_list", "列出技能", AiImplRes.drawable.ic_tabler_puzzle),
    /** 读取技能。 */
    SKILLS_READ("skills_read", "读取技能", AiImplRes.drawable.ic_tabler_puzzle),
    /** 读取技能资源。 */
    SKILLS_READ_RESOURCE("skills_read_resource", "读取技能资源", AiImplRes.drawable.ic_tabler_puzzle),
    /** 精选技能。 */
    SKILLS_LIST_CURATED("skills_list_curated", "精选技能", AiImplRes.drawable.ic_tabler_puzzle),
    /** 检查 GitHub 技能。 */
    SKILLS_INSPECT_GITHUB("skills_inspect_github", "检查 GitHub 技能", AiImplRes.drawable.ic_tabler_puzzle),
    /** 安装 GitHub 技能。 */
    SKILLS_INSTALL_FROM_GITHUB("skills_install_from_github", "安装 GitHub 技能", AiImplRes.drawable.ic_tabler_puzzle),
    /** 管理录制与规则。 */
    MANAGE_AUTOMATION("manage_automation", "管理录制与规则", AiImplRes.drawable.ic_tabler_tool),
    /** 管理定时任务。 */
    SCHEDULED_TASKS(ScheduledTaskToolCatalog.TOOL_MANAGE, "管理定时任务", AiImplRes.drawable.ic_tabler_clock),
    /** 子智能体。 */
    SUBAGENT(SubagentToolNames.SUBAGENT, "子智能体", AiImplRes.drawable.ic_tabler_ai_agent),
    /** 读取通知。 */
    RECENT_NOTIFICATIONS("recent_notifications", "读取通知", AiImplRes.drawable.ic_tabler_bell),
    /** 通知历史。 */
    SEARCH_NOTIFICATION_HISTORY("search_notification_history", "通知历史", CoreRes.drawable.ic_tabler_search),
    ;

    /** 面向用户的功能说明，模型参数和执行约束由工具目录单独维护。 */
    val summary: String
        get() = when (this) {
            OBSERVE_SCREEN -> "读取当前画面的文字、按钮和可操作区域"
            ASK_EXPLORER -> "按关键词在当前页面查找按钮、文字或输入框"
            RELEASE_GUI -> "结束自动操作，把手机交还给用户"
            TAP -> "轻触屏幕上的指定位置"
            TAP_AREA -> "在指定的屏幕区域内点击"
            TAP_ELEMENT -> "按名称或位置点击页面上的按钮等控件"
            CLICK_SEQUENCE -> "按指定顺序依次点击多个位置"
            LONG_PRESS -> "按住屏幕上的指定位置"
            LONG_PRESS_ELEMENT -> "按住页面上的指定按钮或其他控件"
            SWIPE -> "在屏幕上按指定方向和距离滑动"
            SCROLL -> "上下或左右翻动当前页面"
            SCROLL_ELEMENT -> "只滚动指定列表或页面区域"
            TYPE_TEXT -> "将文字填入当前输入框"
            SET_CLIPBOARD -> "将指定文字复制到系统剪贴板"
            GET_CLIPBOARD -> "读取剪贴板中的文字，可能包含私人内容"
            PRESS_KEY -> "模拟返回、回到桌面等系统按键"
            WAIT -> "暂停一段时间后继续执行"
            WAIT_FOR_TEXT -> "等到指定文字出现在画面中"
            WAIT_FOR_PACKAGE -> "等待指定应用进入前台"
            OPEN_SYSTEM_PANEL -> "打开系统提供的快捷设置面板"
            GET_FLASHLIGHT -> "查看手电筒是否打开"
            SET_FLASHLIGHT -> "打开或关闭手电筒"
            GET_SOUND_STATE -> "查看音量、铃声和勿扰状态"
            DEVICE_STATUS -> "查询设备的基本信息和运行状态"
            NETWORK_INFO -> "查看当前网络连接情况"
            INSPECT_APP -> "查看指定应用的版本、安装来源和状态"
            MEDIA_CONTROL -> "控制音乐或视频的播放与暂停"
            TOP_MEMORY_APPS -> "查看哪些应用占用的内存较多"
            TOP_STORAGE_APPS -> "查看哪些应用占用的存储空间较多"
            GET_DEVICE_STATE -> "查看无线网络、蓝牙等系统开关的状态"
            GET_DISPLAY_STATE -> "查看屏幕亮度、自动旋转和自动息屏时间"
            SET_BRIGHTNESS -> "调节屏幕亮度"
            SET_SCREEN_TIMEOUT -> "设置无操作多久后自动关闭屏幕"
            GET_HOTSPOT -> "查看个人热点是否开启"
            SET_ALARM -> "向系统时钟提交闹钟时间和提醒信息"
            SET_TIMER -> "向系统时钟提交倒计时"
            SET_VOLUME -> "调节媒体、铃声或闹钟等音量"
            WIFI_CREDENTIALS -> "查看已保存的无线网络密码，内容敏感"
            LIST_ALARMS -> "查看系统时钟中的闹钟"
            LIST_ACTIVE_TIMERS -> "查看正在计时的倒计时"
            READ_SMS_CODE -> "查找短信中的验证码，内容敏感"
            GET_SETTING -> "读取指定的系统设置值，可能涉及设备标识"
            RECENT_APP_ACTIVITY -> "按时间查看最近打开过的应用"
            APP_USAGE_SUMMARY -> "查看一段时间内各应用的使用情况"
            GET_CURRENT_LOCATION -> "获取设备当前位置，可能涉及个人行踪"
            GET_DEVICE_ENVIRONMENT -> "查看锁屏、声音输出和外接显示器等状态"
            GET_HEALTH_SUMMARY -> "汇总步数、睡眠和心率等健康信息"
            GET_LOGCAT -> "查看近期系统日志，可能包含私人信息"
            SET_SOUND_MODE -> "切换响铃、静音或振动模式"
            SET_DO_NOT_DISTURB -> "开启或关闭系统勿扰模式"
            SET_HOTSPOT -> "打开或关闭个人热点"
            SET_SETTING -> "修改指定的系统设置项，可能影响设备运行"
            SET_DEVICE_STATE -> "切换无线网络、蓝牙、定位等系统开关"
            APP_STATE_CONTROL -> "停止、冻结或解冻应用，可能影响其正常运行"
            WEB_SEARCH -> "按关键词查找网页"
            FETCH_URL -> "提取指定网页的正文"
            BROWSER_USE -> "打开网页并在浏览器中进行交互"
            GENERATE_IMAGE -> "根据描述生成图片"
            READ_IMAGE -> "查看指定图片的内容"
            READ_FILE -> "读取文件中的文字"
            WRITE_FILE -> "创建文件或写入内容，覆盖时原内容会被替换"
            EDIT_FILE -> "仅替换文件中指定的文字"
            STAT_FILE -> "查看文件大小、路径和修改时间等信息"
            LIST_DIRECTORY -> "列出文件夹中的文件和子文件夹"
            GLOB_FILES -> "按名称或路径查找文件"
            GREP_FILES -> "在多个文件中查找指定文字"
            GET_CURRENT_CONTEXT -> "获取当前时间、时区和最近一次记录的位置"
            SEARCH_APPS -> "按名称查找手机上已安装的应用"
            LAUNCH_APP -> "启动指定的手机应用"
            PRESENT_TO_USER -> "将后台虚拟屏幕中的应用切换到手机前台"
            OPEN_URI -> "使用手机上的应用打开链接"
            MEMORY_GET -> "按关键词或分区查找已保存的记忆"
            MEMORY_WRITE -> "新增、修改或删除已保存的记忆"
            MIND_READ -> "查找当前关注、互动偏好、长期记忆和探索笔记"
            MIND_UPDATE -> "按指定内容新增、修改或移除一条记录"
            MIND_WRITE_BRIEF -> "将调研摘要单独保存为一篇可编辑的笔记"
            MIND_FORGET -> "仅删除明确指定的一条记录或一篇探索笔记"
            SKILLS_LIST -> "查看可用技能及其用途"
            SKILLS_READ -> "查看指定技能的使用说明"
            SKILLS_READ_RESOURCE -> "读取技能附带的参考资料"
            SKILLS_LIST_CURATED -> "浏览推荐的技能"
            SKILLS_INSPECT_GITHUB -> "检查远程技能仓库中的安装内容"
            SKILLS_INSTALL_FROM_GITHUB -> "从远程仓库下载并安装技能"
            MANAGE_AUTOMATION -> "查看、重命名、启停或删除录制与规则"
            SCHEDULED_TASKS -> "创建、修改、启停、试跑或删除定时任务"
            SUBAGENT -> "把独立任务交给另一个助手处理并汇总结果"
            RECENT_NOTIFICATIONS -> "查看通知栏的标题和正文，可能包含私人消息"
            SEARCH_NOTIFICATION_HISTORY -> "查找授权后记录的最近七天通知"
        }

    companion object {
        /** 以协议名检索内置工具，重复声明由目录测试拦截。 */
        val byId = entries.associateBy { it.id }
    }
}
