package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentSteeringSource
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 协调器持有的运行控制。
 *
 * 实现 [AgentRunControl] 与 [AgentSteeringSource]，把界面侧命令投影为 Agent 主循环可观察的状态：
 * 取消与暂停使用无锁标记，补充指令进入先进先出队列，工具审批以 [CompletableDeferred] 挂起等待外部决策。
 *
 * 审批请求按调用标识建立索引，外部决策以工具调用标识回传，避免界面依赖主循环内部生成的请求标识。
 * 运行结束或取消时未处理的审批统一按拒绝完成，等待方不会永久挂起。
 *
 * 实例随单次运行创建，运行结束后不再复用。
 *
 * @author Joker.X
 */
internal class CoordinatedRunControl : AgentRunControl, AgentSteeringSource {

    /** 取消标记。 */
    private val cancelled = AtomicBoolean(false)

    /** 暂停标记。 */
    private val paused = AtomicBoolean(false)

    /** 待处理补充指令队列。 */
    private val supplements = ConcurrentLinkedQueue<String>()

    /** 等待决策的审批请求，键为请求标识。 */
    private val approvals = ConcurrentHashMap<String, CompletableDeferred<AgentApprovalDecision>>()

    /** 工具调用标识到审批请求标识的索引。 */
    private val requestIds = ConcurrentHashMap<String, String>()

    /** 取消监听器集合，取消时同步通知并清空。 */
    private val cancelListeners = CopyOnWriteArrayList<() -> Unit>()

    /** 运行是否已取消。 */
    override val isCancelled: Boolean
        get() = cancelled.get()

    /** 运行是否已暂停。 */
    override val isPaused: Boolean
        get() = paused.get()

    /** 是否存在等待决策的审批请求。 */
    override val isAwaitingApproval: Boolean
        get() = requestIds.isNotEmpty()

    /** 是否仍有未消费的补充指令。 */
    override val hasPendingSteering: Boolean
        get() = supplements.isNotEmpty()

    /**
     * 取消运行并通知登记的监听器。
     *
     * 重复取消不重复触发监听器，避免子任务与资源回收被多次执行。
     */
    override fun cancel() {
        val alreadyCancelled = cancelled.getAndSet(true)
        if (alreadyCancelled) return
        releasePendingApprovals(REASON_CANCELLED)
        val listeners = cancelListeners.toList()
        cancelListeners.clear()
        listeners.forEach { listener -> runCatching { listener() } }
    }

    /**
     * 注册取消监听。
     *
     * 已取消时立即执行监听器；正常注销只移除对应监听器，不影响其他子任务。
     *
     * @param listener 取消监听器
     * @return 注销句柄
     */
    override fun addCancelListener(listener: () -> Unit): AutoCloseable {
        if (cancelled.get()) {
            runCatching { listener() }
            return AutoCloseable {}
        }
        cancelListeners += listener
        if (cancelled.get() && cancelListeners.remove(listener)) {
            runCatching { listener() }
        }
        return AutoCloseable { cancelListeners.remove(listener) }
    }

    /** 暂停运行。 */
    override fun pause() {
        paused.set(true)
    }

    /** 恢复运行。 */
    override fun resume() {
        paused.set(false)
    }

    /**
     * 排入一条补充指令。
     *
     * @param text 补充指令文本，空白文本不入队
     * @return 入队成功时为 true，运行已取消或文本为空时为 false
     * @author Joker.X
     */
    override fun steer(text: String): Boolean {
        val supplement = text.trim()
        if (supplement.isEmpty() || cancelled.get()) return false
        supplements.add(supplement)
        return true
    }

    /**
     * 挂起等待工具审批决策。
     *
     * @param request 审批请求
     * @return 用户审批决策；运行已取消时直接返回拒绝
     * @author Joker.X
     */
    override suspend fun awaitApproval(request: AgentApprovalRequest): AgentApprovalDecision {
        if (cancelled.get()) return AgentApprovalDecision.Reject(REASON_RUN_ENDED)
        val deferred = CompletableDeferred<AgentApprovalDecision>()
        approvals[request.requestId] = deferred
        requestIds[request.toolCallId] = request.requestId
        // 取消可能发生在首次检测和登记之间，登记后复核避免永久等待。
        if (cancelled.get()) deferred.complete(AgentApprovalDecision.Reject(REASON_CANCELLED))
        return try {
            deferred.await()
        } finally {
            approvals.remove(request.requestId)
            requestIds.remove(request.toolCallId, request.requestId)
        }
    }

    /**
     * 按请求标识回传审批决策。
     *
     * @param requestId 审批请求标识
     * @param decision 审批决策
     * @return 命中等待中的请求时为 true
     * @author Joker.X
     */
    override fun resolveApproval(requestId: String, decision: AgentApprovalDecision): Boolean {
        val deferred = approvals[requestId] ?: return false
        return deferred.complete(decision)
    }

    /**
     * 按工具调用标识回传审批决策。
     *
     * 界面从快照获得的是工具调用标识，请求标识由本类内部维护。
     *
     * @param toolCallId 工具调用标识
     * @param decision 审批决策
     * @return 命中等待中的请求时为 true
     * @author Joker.X
     */
    fun resolveApprovalOf(toolCallId: String, decision: AgentApprovalDecision): Boolean {
        val requestId = requestIds[toolCallId] ?: return false
        return resolveApproval(requestId, decision)
    }

    /**
     * 释放全部等待中的审批请求。
     *
     * 运行结束、取消或会话清理时调用，等待方按拒绝完成，不会永久挂起。
     *
     * @param reason 拒绝说明，回填给模型
     * @author Joker.X
     */
    fun releasePendingApprovals(reason: String) {
        approvals.values.forEach { deferred ->
            deferred.complete(AgentApprovalDecision.Reject(reason))
        }
        approvals.clear()
        requestIds.clear()
    }

    /**
     * 取出下一条待处理的补充指令。
     *
     * @return 补充指令正文，队列为空时为 null
     * @author Joker.X
     */
    override fun pollSteering(): String? = supplements.poll()

    companion object {

        /** 运行已结束或已取消时回填给模型的审批拒绝说明。 */
        const val REASON_RUN_ENDED = "运行已结束，未处理的工具审批请求已失效。"

        /** 用户主动取消运行时的审批拒绝说明。 */
        const val REASON_CANCELLED = "用户已取消本次运行，工具调用未执行。"

        /** 会话清理时的审批拒绝说明。 */
        const val REASON_FINISHED = "会话已结束，工具调用未执行。"
    }
}
