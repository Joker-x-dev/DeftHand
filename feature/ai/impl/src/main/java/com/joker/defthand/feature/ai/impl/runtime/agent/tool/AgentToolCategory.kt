package com.joker.defthand.feature.ai.impl.runtime.agent.tool

/**
 * 工具类别。
 *
 * 类别由各工具目录自行声明，目录组装、设置页分组与调试输出按类别归并，组装入口不按工具名推导类别。
 * 类别与权限等级相互独立：同一类别可以包含不同 Root 等级的工具，权限判定只读取需求注册表。
 *
 * @author Joker.X
 */
internal enum class AgentToolCategory {

    /** 屏幕观察与 GUI 操作权释放。 */
    SCREEN,

    /** 屏幕手势与节点交互。 */
    GESTURE,

    /** 文本输入、等待与系统按键。 */
    TEXT_SYSTEM,

    /** 无需特权的设备直接控制。 */
    DEVICE_DIRECT,

    /** 设备敏感读取。 */
    DEVICE_SENSITIVE_READ,

    /** 设备敏感操作。 */
    DEVICE_SENSITIVE_ACTION,

    /** 公开网页检索与正文读取。 */
    WEB,

    /** 共享离屏浏览器操作。 */
    BROWSER,

    /** 文件读取与检索。 */
    FILE,

    /** 手机专属的应用与系统入口。 */
    PHONE,

    /** 记忆读写。 */
    MEMORY,

    /** 录制与规则管理。 */
    AUTOMATION,

    /** 技能发现与安装。 */
    SKILL,

    /** 通知历史检索。 */
    NOTIFICATION,

    /** 子智能体派发与委派边界控制。 */
    SUBAGENT,

    /** AI 生图与图像编辑。 */
    IMAGE_GEN,
    /** 定时任务的查看、创建与管理。 */
    SCHEDULED,
    ;

    /** 工具目录索引展示的分组名称。 */
    val label: String
        get() = when (this) {
            SCREEN -> "屏幕观察"
            GESTURE -> "手势操作"
            TEXT_SYSTEM -> "文本与系统按键"
            DEVICE_DIRECT -> "设备控制"
            DEVICE_SENSITIVE_READ -> "设备敏感读取"
            DEVICE_SENSITIVE_ACTION -> "设备敏感操作"
            WEB -> "网页搜索"
            BROWSER -> "浏览器"
            FILE -> "文件"
            PHONE -> "手机应用"
            MEMORY -> "记忆"
            AUTOMATION -> "自动化"
            SKILL -> "技能"
            NOTIFICATION -> "通知"
            SUBAGENT -> "子智能体"
            IMAGE_GEN -> "AI 生图"
            SCHEDULED -> "定时任务"
        }
}