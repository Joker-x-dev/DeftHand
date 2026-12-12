package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.cancelled
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.paused

/**
 * 运行控制替身。
 *
 * 只实现 Provider 层依赖的取消与暂停状态，审批与补充指令保持空实现，
 * 使协议层测试不引入 Agent 循环。
 *
 * @param cancelled 初始取消状态
 * @param paused 初始暂停状态
 * @author Joker.X
 */
internal class FakeAgentRunControl(
    var cancelled: Boolean = false,
    var paused: Boolean = false,
) : AgentRunControl {

    /** 运行是否已取消。 */
    override val isCancelled: Boolean
        get() = cancelled

    /** 运行是否已暂停。 */
    override val isPaused: Boolean
        get() = paused

    /** 是否存在等待审批。 */
    override val isAwaitingApproval: Boolean
        get() = false

    /** 是否存在未消费的补充指令。 */
    override val hasPendingSteering: Boolean
        get() = false

    /** 取消运行。 */
    override fun cancel() {
        cancelled = true
    }

    /** 暂停运行。 */
    override fun pause() {
        paused = true
    }

    /** 恢复运行。 */
    override fun resume() {
        paused = false
    }

    /** 补充指令不参与协议层测试。 */
    override fun steer(text: String): Boolean = false

    /** 审批等待不参与协议层测试。 */
    override suspend fun awaitApproval(request: AgentApprovalRequest): AgentApprovalDecision =
        AgentApprovalDecision.Reject()

    /** 审批回传不参与协议层测试。 */
    override fun resolveApproval(requestId: String, decision: AgentApprovalDecision): Boolean = false
}
