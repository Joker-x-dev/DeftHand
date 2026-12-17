package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentRunRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentSteeringSource
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * Agent 运行协调器。
 *
 * 把 Agent 运行事件流与会话生命周期收敛为页面可直接观察的 [AgentRunSnapshot] 状态流：
 *
 * - 启动一次运行并独占该次运行的协程作用域，运行结束后释放；
 * - 收集 [AgentEvent] 并逐条归约为快照，终态之后到达的事件不再改写快照；
 * - 提供取消、暂停、恢复、补充指令与审批回传命令；
 * - 运行取消、失败或结束时释放未处理的审批请求，等待方不会永久挂起。
 *
 * 同一时刻只承载一次运行，运行进行中拒绝新的启动请求；连续运行之间不共享消息、工具、用量与审批状态。
 * 协调器不持久化会话，也不负责页面渲染，界面层按快照与命令接入。
 *
 * 事件来源由 [AgentRunCoordinatorModule] 以 Agent 主循环装配，协调器本身不依赖循环的构造依赖。
 * 运行结束时的最终正文在事件流结束之后写入快照，终态阶段可能先于最终正文出现在同一帧内。
 *
 * @param stream 运行事件流入口
 * @author Joker.X
 */
@Singleton
internal class AgentRunCoordinator @Inject constructor(
    private val stream: AgentRunStream,
) {

    /** 运行快照可变状态源。 */
    private val _snapshot = MutableStateFlow(AgentRunSnapshot())

    /** 对外暴露的运行快照。 */
    val snapshot: StateFlow<AgentRunSnapshot> = _snapshot.asStateFlow()

    /** 活动运行与快照更新的互斥锁。 */
    private val lock = Any()

    /** 当前活动运行，空闲时为 null。 */
    private var active: ActiveRun? = null

    /**
     * 启动一次运行。
     *
     * 运行输入由工厂函数组装，运行控制与补充指令入口由协调器注入，调用方不感知其实现。
     *
     * @param factory 运行输入工厂
     * @return 受理成功时为 true，已有运行进行中时为 false
     * @author Joker.X
     */
    fun start(factory: AgentRunRequestFactory): Boolean {
        val control = CoordinatedRunControl()
        val run = synchronized(lock) {
            if (active != null) return false
            val request = factory.create(control, control)
            val scope = CoroutineScope(SupervisorJob() + RUN_DISPATCHER)
            // 起始快照立即清空上一次运行的数据，事件到达前页面即可切换为运行态
            _snapshot.value = _snapshot.value.launching(
                prompt = request.prompt,
                isCompactRun = request.compactOnly,
                userImages = request.displayImages,
            )
            val job = scope.launch(start = CoroutineStart.LAZY) {
                observe(request, control, scope)
            }
            ActiveRun(control = control, job = job).also { active = it }
        }
        run.job.start()
        return true
    }

    /**
     * 取消当前运行。
     *
     * 取消标记阻止主循环在下一个检查点继续推进，未处理的审批请求按拒绝完成，快照立即进入
     * [AgentRunPhase.CANCELLED]；取消后到达的事件不再改写快照。
     *
     * @author Joker.X
     */
    fun cancel() {
        val run = currentRun() ?: return
        _snapshot.update { snapshot -> snapshot.cancelled() }
        run.control.cancel()
        run.control.releasePendingApprovals(CoordinatedRunControl.REASON_CANCELLED)
        synchronized(lock) {
            if (active?.control === run.control) active = null
        }
        run.job.cancel()
    }

    /**
     * 暂停当前运行。
     *
     * 暂停在主循环的轮次边界与工具调用前生效，已发出的模型请求不被打断。
     *
     * @author Joker.X
     */
    fun pause() {
        val run = currentRun() ?: return
        run.control.pause()
        _snapshot.update { snapshot -> snapshot.paused() }
    }

    /**
     * 恢复当前运行。
     *
     * @author Joker.X
     */
    fun resume() {
        val run = currentRun() ?: return
        run.control.resume()
        _snapshot.update { snapshot -> snapshot.resumed() }
    }

    /**
     * 排入一条补充指令。
     *
     * 补充指令在下一个轮次边界注入上下文，不打断进行中的模型请求或工具批次。
     *
     * @param text 补充指令文本
     * @return 入队成功时为 true，无活动运行、运行已取消或文本为空时为 false
     * @author Joker.X
     */
    fun steer(text: String): Boolean = currentRun()?.control?.steer(text) ?: false

    /**
     * 回传工具审批决策。
     *
     * @param toolCallId 工具调用标识，取自 [AgentRunSnapshot.pendingApprovals]
     * @param decision 审批决策
     * @return 命中等待中的审批请求时为 true
     * @author Joker.X
     */
    fun approve(toolCallId: String, decision: AgentApprovalDecision): Boolean {
        val run = currentRun() ?: return false
        if (!run.control.resolveApprovalOf(toolCallId, decision)) return false
        _snapshot.update { snapshot -> snapshot.approvalResolved(toolCallId) }
        return true
    }

    /**
     * 允许本次工具调用。
     *
     * @param toolCallId 工具调用标识
     * @return 命中等待中的审批请求时为 true
     * @author Joker.X
     */
    fun approve(toolCallId: String): Boolean = approve(toolCallId, AgentApprovalDecision.Approve)

    /**
     * 拒绝本次工具调用。
     *
     * @param toolCallId 工具调用标识
     * @param reason 拒绝说明，回填给模型
     * @return 命中等待中的审批请求时为 true
     * @author Joker.X
     */
    fun reject(toolCallId: String, reason: String = ""): Boolean =
        approve(toolCallId, AgentApprovalDecision.Reject(reason))

    /**
     * 结束会话并清理运行态。
     *
     * 终止仍在进行的运行、释放未处理的审批请求，并把快照恢复为未启动状态；协调器可继续承载新的运行。
     *
     * @author Joker.X
     */
    fun finish() {
        val run = currentRun()
        if (run != null) {
            run.control.cancel()
            run.control.releasePendingApprovals(CoordinatedRunControl.REASON_FINISHED)
            synchronized(lock) {
                if (active?.control === run.control) active = null
            }
            run.job.cancel()
        }
        _snapshot.value = AgentRunSnapshot()
    }

    /**
     * 收集运行事件并驱动快照。
     *
     * 事件收集、异常兜底与收尾释放集中在同一处：事件只在本运行仍处于活动状态时归约，最终正文在事件流
     * 结束后写入，随后释放未处理的审批请求并取消本次运行的协程作用域。
     *
     * @param request 运行输入
     * @param control 本次运行的运行控制
     * @param scope 本次运行的协程作用域
     * @author Joker.X
     */
    private suspend fun observe(
        request: AgentRunRequest,
        control: CoordinatedRunControl,
        scope: CoroutineScope,
    ) {
        // 最终正文在事件流结束后统一写入，完成回调与事件归约的到达顺序因此不影响消息序列
        val completion = AtomicReference<ModelResponse.Text?>(null)
        val wrapped = request.copy(onCompleted = { response ->
            completion.set(response)
            request.onCompleted(response)
        })
        // 每次运行独立实测耗时，连续运行之间不继承计时与工具时长。
        val timing = AgentRunTiming()
        try {
            stream.run(wrapped).collect { event ->
                if (!isActive(control)) return@collect
                val timed = timing.enrich(event)
                _snapshot.update { snapshot ->
                    if (isActive(control)) snapshot.reduce(timed) else snapshot
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Throwable) {
            _snapshot.update { snapshot ->
                if (!isActive(control)) {
                    snapshot
                } else {
                    snapshot.reduce(
                        AgentEvent.RunFailed(
                            round = snapshot.round,
                            code = CODE_STREAM_FAILED,
                            message = failure.message ?: failure.javaClass.simpleName,
                            retryable = false,
                        ),
                    )
                }
            }
        } finally {
            completion.get()?.let { response ->
                _snapshot.update { snapshot ->
                    if (isActive(control)) snapshot.completed(response.content) else snapshot
                }
            }
            control.releasePendingApprovals(CoordinatedRunControl.REASON_RUN_ENDED)
            synchronized(lock) {
                if (active?.control === control) active = null
            }
            scope.cancel()
        }
    }

    /**
     * 读取当前活动运行。
     *
     * @return 活动运行，空闲时为 null
     * @author Joker.X
     */
    private fun currentRun(): ActiveRun? = synchronized(lock) { active }

    /**
     * 判断指定运行控制是否仍代表当前活动运行。
     *
     * @param control 运行控制
     * @return 仍在活动时为 true
     * @author Joker.X
     */
    private fun isActive(control: CoordinatedRunControl): Boolean =
        synchronized(lock) { active?.control === control }

    /**
     * 单次运行的活动句柄。
     *
     * @param control 本次运行的运行控制
     * @param job 事件收集任务
     * @author Joker.X
     */
    private class ActiveRun(
        val control: CoordinatedRunControl,
        val job: Job,
    )

    private companion object {

        /** 事件收集任务使用的调度器，界面通过状态流观察结果，无需占用主线程。 */
        val RUN_DISPATCHER: CoroutineDispatcher = Dispatchers.Default

        /** 事件流异常终止的失败码。 */
        const val CODE_STREAM_FAILED = "AGENT_COORDINATOR_STREAM_FAILED"
    }
}

/**
 * 单次运行输入工厂。
 *
 * 运行输入依赖协调器持有的运行控制与补充指令入口，由工厂在启动时组装，避免调用方自行构造控制实现。
 *
 * @author Joker.X
 */
internal fun interface AgentRunRequestFactory {

    /**
     * 组装运行输入。
     *
     * @param control 本次运行的运行控制入口
     * @param steering 本次运行的补充指令读取入口
     * @return 运行输入
     * @author Joker.X
     */
    fun create(control: AgentRunControl, steering: AgentSteeringSource): AgentRunRequest
}
