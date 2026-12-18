package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl

/**
 * 不参与取消与审批的一次性操作控制入口。
 *
 * 用于目录查询与连接探测等独立请求，不需要运行暂停、补充指令或工具审批能力。
 */
internal object NoopRunControl : AgentRunControl {
    override val isCancelled: Boolean = false
    override val isPaused: Boolean = false
    override val isAwaitingApproval: Boolean = false
    override val hasPendingSteering: Boolean = false
    override fun cancel() = Unit
    override fun pause() = Unit
    override fun resume() = Unit
    override fun steer(text: String): Boolean = false
    override suspend fun awaitApproval(request: AgentApprovalRequest): AgentApprovalDecision =
        AgentApprovalDecision.Reject("当前操作不支持审批")
    override fun resolveApproval(requestId: String, decision: AgentApprovalDecision): Boolean = false
}
