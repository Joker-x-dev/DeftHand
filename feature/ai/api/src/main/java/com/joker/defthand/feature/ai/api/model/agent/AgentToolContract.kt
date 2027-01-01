package com.joker.defthand.feature.ai.api.model.agent

/**
 * 工具权限等级与执行决策契约。
 *
 * 声明每个本地工具的执行前置条件，以及执行前的统一决策结果。工具目录发布、设置页权限展示与
 * 执行前复核共用同一份声明，能力缺失时返回稳定错误码而不是让底层接口给出含糊失败。
 *
 * Root 权限要求等级决定工具在缺少特权时的可用性。
 *
 * @author Joker.X
 */
enum class RootRequirement {

    /** 不需要特权。 */
    NONE,

    /** 部分场景需要特权，缺少特权时仍可执行降级路径。 */
    PARTIAL,

    /** 必须使用特权，缺少特权时不可执行。 */
    REQUIRED,
}

/**
 * LSPosed 框架要求等级。
 *
 * @author Joker.X
 */
enum class LsposedRequirement {

    /** 不依赖 LSPosed。 */
    NONE,

    /** 优先使用 LSPosed 桥接，失效时有独立降级来源。 */
    OPTIONAL,

    /** 必须依赖 LSPosed。 */
    REQUIRED,
}

/**
 * 工具访问的系统能力类型。
 *
 * @author Joker.X
 */
enum class ToolSystemAccess {

    /** 不访问系统能力。 */
    NONE,

    /** 通知历史。 */
    NOTIFICATIONS,

    /** 应用使用记录。 */
    USAGE,

    /** 位置信息。 */
    LOCATION,

    /** 日历读取。 */
    CALENDAR_READ,

    /** 日历写入。 */
    CALENDAR_WRITE,
}

/**
 * 单个本地工具的执行条件声明。
 *
 * @param rootRequirement Root 权限要求等级
 * @param lsposedRequirement LSPosed 框架要求等级
 * @param accessibility 是否依赖无障碍服务
 * @param systemAccess 需要的系统能力
 * @param colorOs 是否仅 ColorOS 系设备可用
 * @param gui 是否占用 GUI 控制权
 * @param execution 工具实际使用的执行路径
 * @param freshObservation 执行前是否必须取得新的屏幕观察
 * @author Joker.X
 */
data class LocalToolRequirement(
    val rootRequirement: RootRequirement,
    val lsposedRequirement: LsposedRequirement = LsposedRequirement.NONE,
    val accessibility: Boolean = false,
    val systemAccess: ToolSystemAccess = ToolSystemAccess.NONE,
    val colorOs: Boolean = false,
    val gui: Boolean = false,
    val freshObservation: Boolean = false,
    val execution: ToolExecutionAccess = ToolExecutionAccess.APPLICATION,
)

/**
 * 工具执行前的统一决策结果。
 *
 * @author Joker.X
 */
sealed interface ToolExecutionDecision {

    /** 允许执行。 */
    data object Allow : ToolExecutionDecision

    /**
     * 拒绝执行。
     *
     * @param code 拒绝原因码，供模型与 UI 稳定识别
     * @param message 面向模型的拒绝说明
     * @author Joker.X
     */
    data class Reject(
        val code: String,
        val message: String,
    ) : ToolExecutionDecision
}

/**
 * 工具需求注册表契约。
 *
 * 保存工具名到 [LocalToolRequirement] 的映射，供工具目录发布、能力复核与执行前检查查询。
 * 未登记的工具不能发布，实现方负责保证登记项唯一。
 *
 * 静态工具由实现类在初始化阶段批量登记；MCP 等外部动态工具在连接建立时登记、断开时注销。
 * 只读实现可以只提供查询能力，写入口保留默认实现并在调用时抛出 [UnsupportedOperationException]，
 * 因此实现类不必为只读场景承担额外的状态管理逻辑。
 *
 * @author Joker.X
 */
interface AgentToolRequirementRegistry {

    /** 已登记的工具名集合。 */
    val toolNames: Set<String>

    /**
     * 登记工具的执行条件。
     *
     * 静态工具在实现类初始化时批量登记，外部动态工具在连接建立时登记。静态声明优先：工具名与
     * 内置工具相同时拒绝登记并记录日志，注册表保持内置声明不变；运行期登记项之间同名时以最新声明
     * 覆盖并保持工具名唯一。
     *
     * @param name 工具名
     * @param requirement 执行条件声明
     * @throws UnsupportedOperationException 只读实现未覆盖写入口时
     * @author Joker.X
     */
    fun register(name: String, requirement: LocalToolRequirement) {
        throw UnsupportedOperationException("工具需求注册表为只读实现，不能登记工具：$name")
    }

    /**
     * 注销工具的执行条件。
     *
     * 与 [register] 配对使用：外部动态工具在连接断开时注销，内置工具的静态声明不可注销。
     *
     * @param name 工具名
     * @return 被移除的执行条件声明，未登记时为 null
     * @throws UnsupportedOperationException 只读实现未覆盖写入口时
     * @author Joker.X
     */
    fun unregister(name: String): LocalToolRequirement? {
        throw UnsupportedOperationException("工具需求注册表为只读实现，不能注销工具：$name")
    }

    /**
     * 查询工具的执行条件声明。
     *
     * @param name 工具名
     * @return 执行条件声明，未登记时为 null
     * @author Joker.X
     */
    fun find(name: String): LocalToolRequirement?

    /**
     * 查询工具的 Root 权限要求等级。
     *
     * @param name 工具名
     * @return Root 权限要求等级
     * @throws IllegalArgumentException 工具未登记时
     * @author Joker.X
     */
    fun rootRequirement(name: String): RootRequirement

    /**
     * 判断工具是否依赖无障碍服务。
     *
     * @param name 工具名
     * @return 依赖无障碍服务时为 true
     * @author Joker.X
     */
    fun requiresAccessibility(name: String): Boolean

    /**
     * 判断工具是否占用 GUI 控制权。
     *
     * @param name 工具名
     * @return 占用 GUI 控制权时为 true
     * @author Joker.X
     */
    fun requiresGuiControl(name: String?): Boolean

    /**
     * 判断工具执行前是否必须取得新的屏幕观察。
     *
     * @param name 工具名
     * @return 需要新观察时为 true
     * @author Joker.X
     */
    fun requiresFreshObservation(name: String): Boolean
}


/** 本地工具的执行通道及接入状态。 */
enum class ToolExecutionAccess {
    /** 应用进程执行，系统权限另行校验。 */
    APPLICATION,

    /** 使用已连接的 Shell 或 Root 服务，具体操作仍需验证系统返回值。 */
    PRIVILEGED,

    /** 应用进程可执行基础功能，高级通道仅补充结果。 */
    OPTIONAL_PRIVILEGE,

    /** 当前执行层没有可完成请求的后端。 */
    UNIMPLEMENTED,
}
