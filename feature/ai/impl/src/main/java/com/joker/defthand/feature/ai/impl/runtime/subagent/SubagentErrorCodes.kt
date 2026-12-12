package com.joker.defthand.feature.ai.impl.runtime.subagent

/**
 * 子代理失败原因码。
 *
 * 原因码写入回传主 Agent 的工具结果，供模型区分「档案不存在」「并发已满」「工具被裁剪」
 * 等不同处置；取值稳定，不承载异常文本与实现细节。
 *
 * @author Joker.X
 */
internal object SubagentErrorCodes {

    /** 主运行尚未发布继承上下文，子代理无法构造嵌套运行。 */
    const val CONTEXT_UNAVAILABLE = "SUBAGENT_CONTEXT_UNAVAILABLE"

    /** 档案不存在或已停用。 */
    const val PROFILE_UNAVAILABLE = "SUBAGENT_PROFILE_UNAVAILABLE"

    /** 并发名额已满。 */
    const val CONCURRENCY_LIMIT = "SUBAGENT_CONCURRENCY_LIMIT"

    /** 子代理不允许调用该工具。 */
    const val TOOL_FORBIDDEN = "SUBAGENT_TOOL_FORBIDDEN"

    /** 子代理内禁止再次发起子代理。 */
    const val RECURSION_DENIED = "SUBAGENT_RECURSION_DENIED"

    /** 子代理执行失败。 */
    const val RUN_FAILED = "SUBAGENT_FAILED"

    /** 子代理运行被取消。 */
    const val CANCELLED = "SUBAGENT_CANCELLED"

    /** 子代理未返回结果。 */
    const val EMPTY_RESULT = "SUBAGENT_EMPTY_RESULT"

    /** 内置档案不可修改。 */
    const val BUILTIN_IMMUTABLE = "SUBAGENT_BUILTIN_IMMUTABLE"

    /** 档案参数不完整。 */
    const val PROFILE_INVALID = "SUBAGENT_PROFILE_INVALID"

    /** 档案名已存在。 */
    const val PROFILE_EXISTS = "SUBAGENT_PROFILE_EXISTS"

    /** 档案不存在。 */
    const val PROFILE_MISSING = "SUBAGENT_PROFILE_MISSING"

    /** 档案保存失败。 */
    const val PROFILE_SAVE_FAILED = "SUBAGENT_PROFILE_SAVE_FAILED"

    /** 档案删除失败。 */
    const val PROFILE_DELETE_FAILED = "SUBAGENT_PROFILE_DELETE_FAILED"

    /** 未知的档案管理动作。 */
    const val UNKNOWN_ACTION = "SUBAGENT_UNKNOWN_ACTION"
}
