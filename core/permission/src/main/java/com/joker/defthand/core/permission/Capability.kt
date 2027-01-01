package com.joker.defthand.core.permission

import androidx.annotation.StringRes
import com.joker.defthand.core.permission.R
import com.joker.defthand.core.resource.R as CoreRes

/** 规则常驻通知渠道，沿用已有渠道以保留系统偏好。 */
const val RULE_STATUS_CHANNEL_ID = "rule_status"

/**
 * 妙手执行所需的系统能力。
 *
 * 规则、录制与 AI 三种模式共用同一套能力术语，缺失时由统一权限弹层引导开通。
 *
 * @param nameResId 能力名称资源 ID
 * @param summaryResId 能力说明资源 ID
 * @author Joker.X
 */
enum class Capability(
    @param:StringRes val nameResId: Int,
    @param:StringRes val summaryResId: Int,
) {
    /** 辅助点击：无障碍服务，读取屏幕并替用户操作。 */
    A11Y(
        nameResId = CoreRes.string.capability_a11y_name,
        summaryResId = CoreRes.string.capability_a11y_summary,
    ),

    /** 高级权限要求已连接的服务具有 Shell 或 Root 身份。 */
    PRIVILEGE(
        nameResId = CoreRes.string.capability_privilege_name,
        summaryResId = CoreRes.string.capability_privilege_summary,
    ),

    /** 悬浮窗：显示悬浮按键与运行状态条。 */
    OVERLAY(
        nameResId = CoreRes.string.capability_overlay_name,
        summaryResId = CoreRes.string.capability_overlay_summary,
    ),

    /** 语音会话采集麦克风音频。 */
    MICROPHONE(R.string.permission_microphone, R.string.permission_microphone_summary),

    /** 规则常驻通知需同时允许应用通知和对应渠道。 */
    RULE_STATUS_NOTIFICATION(
        nameResId = R.string.permission_rule_status,
        summaryResId = R.string.permission_rule_status_summary,
    ),

    /** 通知：任务开始时提醒。 */
    NOTIFY(
        nameResId = CoreRes.string.capability_notify_name,
        summaryResId = CoreRes.string.capability_notify_summary,
    ),

    /**
     * 应用列表：读取已安装应用。
     *
     * 规则需要按包名匹配应用才能生效，AI 需要按应用名反查包名才能启动应用；
     * 部分 ROM 在缺失该权限时只返回极少量应用，页面会整体为空或启动应用失败。
     */
    APP_LIST(
        nameResId = CoreRes.string.capability_app_list_name,
        summaryResId = CoreRes.string.capability_app_list_summary,
    ),

    /** 当前策略要求通过 Root 身份运行的高级服务。 */
    ROOT(R.string.permission_root, R.string.permission_root_summary),

    /** 查询应用活动或使用时长。 */
    USAGE(R.string.permission_usage, R.string.permission_usage_summary),

    /** 读取设备通知内容。 */
    LISTENER(R.string.permission_listener, R.string.permission_listener_summary),

    /** 读取最近的位置样本。 */
    LOCATION(R.string.permission_location, R.string.permission_location_summary),

    /** 读取日历事件。 */
    CALENDAR_READ(R.string.permission_calendar_read, R.string.permission_calendar_read_summary),
    /** 写入日历事件。 */
    CALENDAR_WRITE(R.string.permission_calendar_write, R.string.permission_calendar_write_summary),

    /** 允许调整受勿扰策略限制的声音设置。 */
    DND(R.string.permission_dnd, R.string.permission_dnd_summary),
}
