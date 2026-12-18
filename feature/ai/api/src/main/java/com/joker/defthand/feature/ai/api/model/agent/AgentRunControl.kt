package com.joker.defthand.feature.ai.api.model.agent

/**
 * Agent 运行控制契约。
 *
 * 定义暂停、恢复、取消、补充指令与工具审批的跨层入口：Agent 循环通过 [AgentRunControl] 在检查点
 * 阻塞或终止，UI 通过同一契约下发控制命令，并借助 [AgentApprovalDecision] 回应敏感工具审批。
 * Eta 的 `AgentRunController` 只包含取消、暂停与补充指令，审批需求由 DeftHand 的工具粒度权限模型
 * 引入，因此统一收敛到本契约。
 *
 * 工具审批请求由 Agent 循环发起，UI 依据 [AgentApprovalRequest] 的工具名、参数预览与执行条件
 * 渲染审批界面。
 *
 * @param requestId 审批请求标识，用于回传决策
 * @param round 发起审批的轮次
 * @param toolCallId 工具调用标识
 * @param toolName 工具名
 * @param argsPreview 参数预览文本
 * @param requirement 触发审批的执行条件声明
 * @author Joker.X
 */
data class AgentApprovalRequest(
    val requestId: String,
    val round: Int,
    val toolCallId: String,
    val toolName: String,
    val argsPreview: String,
    val requirement: LocalToolRequirement = LocalToolRequirement(RootRequirement.NONE),
)

/**
 * 工具审批决策。
 *
 * @author Joker.X
 */
sealed interface AgentApprovalDecision {

    /** 允许本次工具调用。 */
    data object Approve : AgentApprovalDecision

    /** 在本次运行内始终允许同名工具调用。 */
    data object AlwaysApprove : AgentApprovalDecision

    /**
     * 拒绝本次工具调用。
     *
     * @param reason 拒绝说明，回填给模型
     * @author Joker.X
     */
    data class Reject(val reason: String = "") : AgentApprovalDecision
}

/**
 * Agent 运行控制器契约。
 *
 * 取消即终止，暂停在检查点挂起，补充指令不打断当前模型请求或工具批次。实现方负责在每轮与
 * 每步调用检查点，保证控制命令作用于进行中的运行。
 *
 * @author Joker.X
 */
interface AgentRunControl {

    /** 运行是否已取消。 */
    val isCancelled: Boolean

    /** 运行是否已暂停。 */
    val isPaused: Boolean

    /** 是否存在等待用户回应的工具审批。 */
    val isAwaitingApproval: Boolean

    /** 是否仍有未消费的补充指令。 */
    val hasPendingSteering: Boolean

    /** 取消运行，运行中的检查点立即终止。 */
    fun cancel()

    /** 暂停运行，运行中的检查点在恢复前挂起。 */
    fun pause()

    /** 恢复运行，唤醒挂起的检查点。 */
    fun resume()

    /**
     * 将补充指令排入下一个轮次。
     *
     * @param text 补充指令文本
     * @return 成功入队时为 true，运行已取消或不再接收时为 false
     * @author Joker.X
     */
    fun steer(text: String): Boolean

    /**
     * 挂起等待工具审批结果。
     *
     * @param request 审批请求
     * @return 用户审批决策
     * @author Joker.X
     */
    suspend fun awaitApproval(request: AgentApprovalRequest): AgentApprovalDecision

    /**
     * 回传工具审批结果。
     *
     * @param requestId 审批请求标识
     * @param decision 审批决策
     * @return 匹配到等待中的请求时为 true
     * @author Joker.X
     */
    fun resolveApproval(requestId: String, decision: AgentApprovalDecision): Boolean

    /**
     * 注册取消监听。
     *
     * 取消发生时同步调用监听器，用于把父运行取消传播到正在执行的子任务与外部资源；
     * 默认实现不观察取消，需要传播的运行时实现应覆盖。
     *
     * @param listener 取消监听器
     * @return 注销句柄，关闭后不再收到通知
     */
    fun addCancelListener(listener: () -> Unit): AutoCloseable = AutoCloseable {}
}
