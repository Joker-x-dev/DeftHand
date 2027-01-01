package com.joker.defthand.core.permission

/**
 * 各入口执行前所需的能力组合。
 *
 * [required] 为必须能力，缺失时权限弹层拦截启动；[optional] 为可选增强，缺失不阻塞使用。
 * 规则模式按用户在「工作模式」页选择的执行方式拆成两个模式，录制与 AI 各一个模式；
 * 灵动岛设置入口只需要无障碍承载覆盖层，单独使用 [AI_ISLAND]。
 *
 * 应用列表 [Capability.APP_LIST] 只在这三个模式的启动入口校验（规则首页启停按钮、
 * AI 开始执行按钮），不在应用启动时要求：规则要拿到应用列表才能生效，
 * AI 要按应用名反查包名才能启动应用，都是「真正要用到时」才需要。
 *
 * @param required 必须能力
 * @param optional 可选增强能力
 * @author Joker.X
 */
enum class PermissionMode(
    val required: List<Capability>,
    val optional: List<Capability>,
) {
    /** 规则 · 辅助点击通道。 */
    RULE_A11Y(
        required = listOf(Capability.A11Y, Capability.APP_LIST),
        optional = listOf(Capability.NOTIFY),
    ),

    /** 规则 · 高级权限通道。 */
    RULE_PRIVILEGE(
        required = listOf(Capability.PRIVILEGE, Capability.APP_LIST),
        optional = listOf(Capability.NOTIFY),
    ),

    /** 独立系统窗口，仅校验窗口承载权限。 */
    OVERLAY_ONLY(listOf(Capability.OVERLAY), emptyList()),

    /** 无障碍覆盖层承载的悬浮球及效果。 */
    ACCESSIBILITY_OVERLAY(listOf(Capability.A11Y), emptyList()),

    /** 录制模式。 */
    RECORD(
        required = listOf(Capability.PRIVILEGE, Capability.OVERLAY),
        optional = listOf(Capability.NOTIFY),
    ),

    /**
     * AI 模式。
     *
     * 无障碍为执行通路，应用列表用于启动应用；灵动岛与运行期炫光都由无障碍承载，
     * 因此不需要悬浮窗权限。通知仅用于模型下载进度，属可选增强。
     */
    AI(
        required = listOf(Capability.A11Y, Capability.APP_LIST),
        optional = listOf(Capability.PRIVILEGE, Capability.NOTIFY),
    ),

    /**
     * 小窗模式。
     *
     * 虚拟屏建屏、把应用启动到该屏、以及向该屏注入输入都需要 shell 级权限，
     * 窗口展示还要求系统实际允许悬浮窗。
     */
    PIP(
        required = listOf(Capability.PRIVILEGE, Capability.OVERLAY),
        optional = listOf(Capability.A11Y, Capability.NOTIFY),
    ),

    /**
     * 灵动岛设置入口。
     *
     * 灵动岛预览由无障碍覆盖层直接承载，只依赖无障碍能力；
     * 应用列表与提权通道与悬浮窗外观无关，不在本入口校验。
     */
    AI_ISLAND(
        required = listOf(Capability.A11Y),
        optional = emptyList(),
    ),
}
