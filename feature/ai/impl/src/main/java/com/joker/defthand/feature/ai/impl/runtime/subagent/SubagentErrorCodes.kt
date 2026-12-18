package com.joker.defthand.feature.ai.impl.runtime.subagent

/**
 * 子智能体失败原因码。
 *
 * 原因码写入回传主 Agent 的工具结果，取值稳定，不承载异常文本与实现细节。
 */
internal object SubagentErrorCodes {

    /** 工具参数不是合法 JSON 对象或必填项为空。 */
    const val INVALID_ARGUMENTS = "INVALID_ARGUMENTS"

    /** 续接已有子智能体时同时设置 fork。 */
    const val RESUME_WITH_FORK_UNAVAILABLE = "RESUME_WITH_FORK_UNAVAILABLE"

    /** 续接已有子智能体时更改名称。 */
    const val RESUME_WITH_RENAME_UNAVAILABLE = "RESUME_WITH_RENAME_UNAVAILABLE"

    /** 目标子智能体正在运行，禁止并发重入续接。 */
    const val SUBAGENT_ALREADY_RUNNING = "SUBAGENT_ALREADY_RUNNING"

    /** 目标子智能体不存在或不属于当前会话。 */
    const val SUBAGENT_NOT_FOUND = "SUBAGENT_NOT_FOUND"

    /** 显式名称不符合命名约束或使用保留名。 */
    const val INVALID_SUBAGENT_NAME = "INVALID_SUBAGENT_NAME"

    /** 显式名称在当前会话已存在。 */
    const val DUPLICATE_SUBAGENT_NAME = "DUPLICATE_SUBAGENT_NAME"

    /** 无法解析子智能体模型配置。 */
    const val SUBAGENT_CONFIG_ERROR = "SUBAGENT_CONFIG_ERROR"

    /** 子智能体层再次调用 subagent 工具。 */
    const val DEPTH_EXCEEDED = "SUBAGENT_DEPTH_EXCEEDED"

    /** 子智能体调用仅主会话可用的全局能力。 */
    const val MAIN_AGENT_ONLY = "MAIN_AGENT_ONLY"

    /** 只读沙箱拒绝有副作用的工具调用。 */
    const val READONLY_LOCKED = "SUBAGENT_READONLY_LOCKED"

    /** 工具名为空。 */
    const val UNKNOWN_TOOL = "UNKNOWN_TOOL"

    /** 子智能体运行被父运行取消。 */
    const val CANCELLED = "SUBAGENT_CANCELLED"

    /** 用户单独停止子智能体。 */
    const val STOPPED_BY_USER = "SUBAGENT_STOPPED_BY_USER"

    /** 子智能体执行失败。 */
    const val RUN_FAILED = "SUBAGENT_FAILED"
}
