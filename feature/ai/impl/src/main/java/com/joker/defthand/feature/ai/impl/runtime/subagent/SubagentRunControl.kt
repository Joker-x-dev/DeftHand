package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 子智能体运行控制。
 *
 * 子智能体只接受取消：暂停、恢复与补充指令不改变运行；工具审批在嵌套运行中直接拒绝，
 * 避免等待不存在的界面。取消时同步通知登记的监听器，用于中止在途模型请求与释放资源。
 */
internal class SubagentRunControl : AgentRunControl {

    /** 取消标记。 */
    private val cancelled = AtomicBoolean(false)

    /** 已经触发的取消动作，保证监听器只执行一次。 */
    private val listenersFired = AtomicBoolean(false)

    /** 取消监听器集合。 */
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    /** 运行是否已取消。 */
    override val isCancelled: Boolean
        get() = cancelled.get()

    /** 子智能体不支持暂停。 */
    override val isPaused: Boolean
        get() = false

    /** 子智能体不产生审批等待。 */
    override val isAwaitingApproval: Boolean
        get() = false

    /** 子智能体不接收补充指令。 */
    override val hasPendingSteering: Boolean
        get() = false

    /** 取消运行并同步触发取消监听器。 */
    override fun cancel() {
        cancelled.set(true)
        if (listenersFired.compareAndSet(false, true)) {
            listeners.forEach { listener -> runCatching { listener() } }
        }
    }

    /** 暂停运行，子智能体不支持暂停。 */
    override fun pause() = Unit

    /** 恢复运行，子智能体不支持暂停。 */
    override fun resume() = Unit

    /**
     * 接收补充指令，子智能体不接收补充指令。
     *
     * @param text 补充指令文本
     * @return 恒为 false
     */
    override fun steer(text: String): Boolean = false

    /**
     * 等待工具审批，子智能体不开放交互式审批。
     *
     * @param request 审批请求
     * @return 拒绝决策，说明写入模型上下文
     */
    override suspend fun awaitApproval(request: AgentApprovalRequest): AgentApprovalDecision =
        AgentApprovalDecision.Reject(REASON_NO_APPROVAL)

    /**
     * 回传审批结果，子智能体不接受审批结果。
     *
     * @param requestId 审批请求标识
     * @param decision 审批决策
     * @return 恒为 false
     */
    override fun resolveApproval(requestId: String, decision: AgentApprovalDecision): Boolean = false

    /**
     * 注册取消监听。
     *
     * 已取消时立即执行监听器，保证迟到注册的资源同样被回收。
     *
     * @param listener 取消监听器
     * @return 注销句柄
     */
    override fun addCancelListener(listener: () -> Unit): AutoCloseable {
        if (cancelled.get()) {
            runCatching { listener() }
            return AutoCloseable {}
        }
        listeners += listener
        return AutoCloseable { listeners.remove(listener) }
        }

    companion object {

        /** 子智能体运行不接受交互式审批时的拒绝说明。 */
        const val REASON_NO_APPROVAL = "子智能体运行不接受交互式审批，请改用不需要审批的工具完成任务。"
    }
}
