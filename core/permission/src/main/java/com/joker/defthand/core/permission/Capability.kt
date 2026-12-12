package com.joker.defthand.core.permission

import androidx.annotation.StringRes
import com.joker.defthand.core.permission.R
import com.joker.defthand.core.resource.R as CoreRes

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

    /** 高级权限：Shizuku 或 Root 二选一。 */
    PRIVILEGE(
        nameResId = CoreRes.string.capability_privilege_name,
        summaryResId = CoreRes.string.capability_privilege_summary,
    ),

    /** 悬浮窗：显示悬浮按键与运行状态条。 */
    OVERLAY(
        nameResId = CoreRes.string.capability_overlay_name,
        summaryResId = CoreRes.string.capability_overlay_summary,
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
}
