package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import java.util.concurrent.atomic.AtomicBoolean
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 子代理运行控制。
 *
 * 子代理运行只接受取消：暂停与补充指令属于主 Agent 的交互能力，嵌套运行没有对应界面，
 * 因此 [pause]、[resume] 与 [steer] 不改变运行；交互式工具审批在嵌套运行中不开放，
 * [awaitApproval] 直接拒绝，保证子代理不会因为等待不存在的界面而挂起。
 *
 * 取消既可由运行结束时的资源回收触发，也可由调用方主动触发；取消后检查点立即终止运行。
 *
 * @author Joker.X
 */
internal class SubagentRunControl : AgentRunControl {

    /** 取消标记。 */
    private val cancelled = AtomicBoolean(false)

    /** 运行是否已取消。 */
    override val isCancelled: Boolean
        get() = cancelled.get()

    /** 子代理运行不支持暂停，恒为 false。 */
    override val isPaused: Boolean
        get() = false

    /** 子代理运行不产生审批等待。 */
    override val isAwaitingApproval: Boolean
        get() = false

    /** 子代理运行不接收补充指令。 */
    override val hasPendingSteering: Boolean
        get() = false

    /** 取消运行。 */
    override fun cancel() {
        cancelled.set(true)
    }

    /** 暂停运行，子代理运行不支持暂停，此处不改变运行状态。 */
    override fun pause() = Unit

    /** 恢复运行，子代理运行不支持暂停，此处不改变运行状态。 */
    override fun resume() = Unit

    /**
     * 接收补充指令，子代理运行不接收补充指令。
     *
     * @param text 补充指令文本
     * @return 恒为 false
     * @author Joker.X
     */
    override fun steer(text: String): Boolean = false

    /**
     * 等待工具审批，子代理运行不开放交互式审批。
     *
     * @param request 审批请求
     * @return 拒绝决策，说明写入模型上下文
     * @author Joker.X
     */
    override suspend fun awaitApproval(request: AgentApprovalRequest): AgentApprovalDecision =
        AgentApprovalDecision.Reject(REASON_NO_APPROVAL)

    /**
     * 回传审批结果，子代理运行不接受审批结果。
     *
     * @param requestId 审批请求标识
     * @param decision 审批决策
     * @return 恒为 false
     * @author Joker.X
     */
    override fun resolveApproval(requestId: String, decision: AgentApprovalDecision): Boolean = false

    companion object {

        /** 子代理运行不接受交互式审批时的拒绝说明。 */
        const val REASON_NO_APPROVAL = "子代理运行不接受交互式审批，请改用不需要审批的工具完成任务。"
    }
}
