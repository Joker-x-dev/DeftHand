package com.joker.defthand.feature.ai.impl.model


/**
 * 工具能力提示。
 *
 * 描述工具在当前设备上缺失的能力，供设置页展示原因并给出授权入口；能力齐全时没有提示。
 *
 * @author Joker.X
 */
internal enum class AiToolRequirementHint {

    /** 需要已连接的高级执行服务。 */
    PRIVILEGE,

    /** 当前设备缺少对应硬件或系统支持。 */
    UNSUPPORTED,

    /** 工具尚无可用后端。 */
    UNIMPLEMENTED,

    /** 敏感工具策略要求 Root 执行身份。 */
    ROOT_REQUIRED,

    /** 缺少高级服务时仍提供基础结果。 */
    PRIVILEGE_OPTIONAL,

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
