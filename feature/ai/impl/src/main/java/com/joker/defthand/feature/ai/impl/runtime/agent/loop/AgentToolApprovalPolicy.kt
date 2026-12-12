package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolCall

/**
 * 工具审批策略。
 *
 * 决定单次工具调用在执行前是否需要用户审批，以及审批界面展示执行条件。工具粒度权限、敏感工具清单与
 * 用户授权设置属于工具执行层的决策，循环只消费结论：返回非空声明时先请求审批，用户允许后继续执行。
 *
 * 默认实现不要求审批，因此纯只读工具与已授权场景不需要额外交互。
 *
 * @author Joker.X
 */
internal fun interface AgentToolApprovalPolicy {

    /**
     * 计算工具调用的审批触发条件。
     *
     * @param toolCall 待执行的工具调用
     * @return 需要审批时返回触发审批的执行条件声明，直接执行时返回 null
     * @author Joker.X
     */
    fun approvalRequirement(toolCall: ToolCall): LocalToolRequirement?

    companion object {

        /** 不要求审批的策略。 */
        val NO_APPROVAL: AgentToolApprovalPolicy = AgentToolApprovalPolicy { null }
    }
}
