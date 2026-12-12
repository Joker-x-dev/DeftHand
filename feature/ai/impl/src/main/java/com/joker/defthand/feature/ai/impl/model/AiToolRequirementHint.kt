package com.joker.defthand.feature.ai.impl.model


/**
 * 工具能力提示。
 *
 * 描述工具在当前设备上缺失的能力，供设置页展示原因并给出授权入口；能力齐全时没有提示。
 *
 * @author Joker.X
 */
internal enum class AiToolRequirementHint {

    /** 必须使用 Root 权限。 */
    ROOT_REQUIRED,

    /** 缺少 Root 时仍可降级执行。 */
    ROOT_PARTIAL,

    /** 需要无障碍服务。 */
    ACCESSIBILITY,

    /** 需要通知使用权。 */
    NOTIFICATION_ACCESS,

    /** 需要应用使用情况访问权限。 */
    USAGE_ACCESS,

    /** 需要定位权限。 */
    LOCATION_ACCESS,

    /** 需要日历权限。 */
    CALENDAR_ACCESS,

    /** 仅 ColorOS 系设备可用。 */
    COLOROS_ONLY,
}
