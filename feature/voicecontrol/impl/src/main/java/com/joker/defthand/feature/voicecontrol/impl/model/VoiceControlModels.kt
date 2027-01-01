package com.joker.defthand.feature.voicecontrol.impl.model

/**
 * 语音操控账号状态。
 *
 * 页面只展示脱敏状态，凭据与令牌由账号数据层独立持有。
 *
 * @author Joker.X
 */
internal enum class VoiceControlAccountStatus {
    /** 语音服务客户端尚未获得授权接入。 */
    UNAVAILABLE,

    /** 当前未登录。 */
    NOT_LOGGED_IN,

    /** 已登录且登录状态有效。 */
    SIGNED_IN,

    /** 登录已过期，需要重新登录。 */
    EXPIRED,

    /** 已登录但当前账号没有语音服务访问资格。 */
    INELIGIBLE,
}

/**
 * 无障碍服务状态。
 *
 * @author Joker.X
 */
internal enum class VoiceControlAccessibilityStatus {
    /** 系统设置中未启用本应用的无障碍服务。 */
    DISABLED,

    /** 系统已启用无障碍服务，但服务实例尚未连接。 */
    DISCONNECTED,

    /** 无障碍服务已连接。 */
    CONNECTED,
}

/**
 * 高级权限状态。
 *
 * @author Joker.X
 */
internal enum class VoiceControlPrivilegeStatus {
    /** 特权服务未连接。 */
    UNAVAILABLE,

    /** 特权服务正在启动或连接。 */
    CONNECTING,

    /** 特权服务已连接。 */
    CONNECTED,
}

/**
 * 语音操控主按钮动作。
 *
 * @author Joker.X
 */
internal enum class VoiceControlPrimaryAction {
    /** 查看当前不可用的原因。 */
    VIEW_REASON,

    /** 登录 ChatGPT 账号。 */
    LOGIN,

    /** 登录过期后重新登录。 */
    RE_LOGIN,

    /** 当前账号无访问资格，切换账号。 */
    SWITCH_ACCOUNT,

    /** 开启无障碍服务。 */
    REQUEST_ACCESSIBILITY,

    /** 等待或重试无障碍服务连接。 */
    WAIT_ACCESSIBILITY,

    /** 开启高级权限。 */
    REQUEST_PRIVILEGE,

    /** 选择小窗目标应用。 */
    SELECT_TARGET_APP,

    /** 开始操控。 */
    START,
}

/**
 * 页面提示原因。
 *
 * @author Joker.X
 */
internal enum class VoiceControlNotice {
    /** 语音服务客户端不可用。 */
    ACCOUNT_UNAVAILABLE,

    /** 设备无法创建屏幕采集授权请求。 */
    CAPTURE_UNAVAILABLE,
}

/**
 * 小窗目标应用。
 *
 * @param packageName 目标应用包名
 * @param name 应用显示名称
 * @author Joker.X
 */
internal data class VoiceControlTargetApp(
    val packageName: String,
    val name: String,
)
/**
 * 语音会话错误类型。
 *
 * @author Joker.X
 */
internal enum class VoiceControlSessionError {

    /** 服务启动条件或运行时授权失效。 */
    PERMISSION_UNAVAILABLE,

    /** 未登录 ChatGPT 账号。 */
    SIGN_IN_REQUIRED,

    /** 登录已过期，需要重新登录。 */
    SIGN_IN_EXPIRED,

    /** 用户拒绝屏幕采集授权。 */
    CAPTURE_DENIED,

    /** 小窗目标暂不可用。 */
    PIP_UNAVAILABLE,

    /** 远端连接或协议异常。 */
    CONNECTION_FAILED,

    /** 画面采集或编码失败。 */
    SCREEN_CAPTURE_FAILED,

    /** 已有普通 AI 任务正在操作设备。 */
    OTHER_TASK_ACTIVE,
}
