package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 执行前目标校验结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentToolTargetVerdict {

    /** 校验通过，按快照坐标执行。 */
    data object Proceed : AgentToolTargetVerdict

    /**
     * 目标已位移，按新坐标执行。
     *
     * @param point 目标当前中心点
     * @author Joker.X
     */
    data class Heal(val point: AgentToolPoint) : AgentToolTargetVerdict

    /**
     * 校验不通过。
     *
     * @param reason 拒绝原因
     * @author Joker.X
     */
    data class Reject(val reason: String) : AgentToolTargetVerdict
}

/**
 * 执行前目标校验接口。
 *
 * 节点类工具在派发手势前通过本接口复核目标是否仍然存在；生产实现委托既有 SafetyNet，
 * 单元测试使用假实现返回位移或拒绝，使「命中后改用新坐标」的分支可以独立验证。
 *
 * @author Joker.X
 */
internal fun interface AgentToolTargetVerifier {

    /**
     * 校验快照中的目标节点。
     *
     * @param target 目标节点
     * @param snapshot 目标所属快照的全部节点
     * @return 校验结果
     * @author Joker.X
     */
    suspend fun verify(
        target: AgentToolNode,
        snapshot: List<AgentToolNode>,
    ): AgentToolTargetVerdict
}
