package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 无人值守定时运行的控制入口。
 *
 * 只支持取消：无人值守没有交互界面，暂停、恢复、补充指令与人工审批均不生效；
 * 工具审批策略已置为不审批，审批请求若意外到达则直接拒绝。
 */
internal class ScheduledTaskRunControl : AgentRunControl {

    /** 取消标记，可跨线程写入。 */
    private val cancelled = AtomicBoolean(false)

    override val isCancelled: Boolean get() = cancelled.get()
    override val isPaused: Boolean get() = false
    override val isAwaitingApproval: Boolean get() = false
    override val hasPendingSteering: Boolean get() = false

    override fun cancel() {
        cancelled.set(true)
    }

    override fun pause() = Unit

    override fun resume() = Unit

    override fun steer(text: String): Boolean = false

    override suspend fun awaitApproval(request: AgentApprovalRequest): AgentApprovalDecision =
        AgentApprovalDecision.Reject("无人值守运行不等待工具审批")

    override fun resolveApproval(requestId: String, decision: AgentApprovalDecision): Boolean = false
}
