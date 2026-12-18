package com.joker.defthand.feature.ai.impl.runtime.subagent

/**
 * 子智能体工具名集合。
 *
 * 模型侧只发布 [SUBAGENT] 一个工具；[LEGACY_PROFILE_TOOL_NAME] 只用于执行器拒绝旧会话日志里的
 * 历史调用名，不进入工具目录。子智能体内部的同名校验以 [ALL] 为准，嵌套调用在入口即被拒绝。
 */
internal object SubagentToolNames {

    /** 子智能体委派工具名。 */
    const val SUBAGENT = "subagent"

    /** 历史档案管理工具名，仅用于兼容拒绝。 */
    const val LEGACY_PROFILE_TOOL_NAME = "subagent_profile"

    /** 子智能体层禁止调用的工具名集合。 */
    val ALL: Set<String> = setOf(SUBAGENT, LEGACY_PROFILE_TOOL_NAME)
}
