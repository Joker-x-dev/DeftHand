package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.AiRunSnapshot
import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.feature.ai.api.model.PendingConfirm
import com.joker.defthand.feature.ai.api.model.AiIslandNotice
import com.joker.defthand.feature.ai.api.model.AiIslandNoticeCenter
import com.joker.defthand.feature.ai.api.model.AiIslandNoticeTone
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.core.service.window.WindowRuntime
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserRunSession
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserSessionRegistry
import com.joker.defthand.feature.ai.impl.runtime.display.AiRunScreenSession
import com.joker.defthand.feature.ai.impl.model.AiToolDisplay
import com.joker.defthand.feature.ai.api.R as AiRes
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 任务结束光效的语气。
 *
 * @author Joker.X
 */
enum class AgentRunCompletionTone {

    /** 任务成功：绿色完成光效。 */
    SUCCESS,

    /** 任务失败或被取消：红色光效。 */
    FAILURE,
}

/**
 * 一次任务结束光效。
 *
 * 携带自增标识，覆盖层按标识判断是否已播放，避免同一结果被重复播放。
 *
 * @param tone 结束语气
 * @param id 光效标识，每次任务结束自增
 * @author Joker.X
 */
data class AgentRunCompletion(
    val tone: AgentRunCompletionTone,
    val id: Long,
)

/**
 * 新引擎运行快照到旧悬浮窗格式的桥梁。
 *
 * 四周光圈、灵动岛、小窗等覆盖层订阅 [state] 提供的 [AiRunSnapshot]，
 * 内部把 [AgentRunCoordinator] 的 [AgentRunSnapshot] 归约到兼容字段，
 * 并提供 [requestStop]、[requestPause]、[requestResume]、[requestApproveConfirm]、
 * [requestRejectConfirm] 等旧回调入口，使覆盖层的控制逻辑无需改动。
 *
 * [taskActive] 表达「本轮是否在运行」：聊天、工具调用与自动化操作都属于运行态。
 * 只有纯压缩运行（[AgentRunSnapshot.isCompactRun]）不产生运行态，避免压缩历史时误点亮光圈。
 *
 * [completion] 在任务进入终态时给出一次结束光效：成功为绿色、失败或取消为红色，
 * 覆盖层播放完再收起光圈。
 *
 * @param coordinator Agent 运行协调器
 * @param screen 本轮屏幕目标会话
 * @author Joker.X
 */
@Singleton
class AgentRunOverlayBridge internal constructor(
    private val coordinator: AgentRunCoordinator,
    private val screen: AiRunScreenSession,
) {

    /** 映射后的运行快照；覆盖层订阅此流。 */
    private val _state = MutableStateFlow(AiRunSnapshot())
    val state: StateFlow<AiRunSnapshot> = _state.asStateFlow()

    /** 本轮是否正在执行任务（运行中且已执行过工具调用）。 */
    private val _taskActive = MutableStateFlow(false)
    val taskActive: StateFlow<Boolean> = _taskActive.asStateFlow()

    /** 最近一次任务结束光效，未结束或纯问答时为 null。 */
    private val _completion = MutableStateFlow<AgentRunCompletion?>(null)
    val completion: StateFlow<AgentRunCompletion?> = _completion.asStateFlow()

    /** 结束光效标识序列，用于去重播放。 */
    private val completionSequence = AtomicLong(0L)

    /** 协程作用域，用于在快照变化时执行副作用（如发布通知）。 */
    private val scope: CoroutineScope = appScope

    init {
        // 订阅协调器快照，按状态变化更新映射并触发通知副作用。
        scope.launch {
            coordinator.snapshot.collect { agentSnapshot ->
                _state.value = agentSnapshot.toOverlaySnapshot()
                if (agentSnapshot.phase in ACTIVE_PHASES) {
                    // 新一轮开始：清掉上一轮的结束光效，避免复用旧结果。
                    _completion.value = null
                }
                _taskActive.value = agentSnapshot.taskInProgress()
                if (agentSnapshot.phase.isTerminal) {
                    onRunTerminal(agentSnapshot)
                }
            }
        }
    }

    /**
     * 运行进入终态时的收尾。
     *
     * 先释放本轮屏幕目标；只有当本轮执行过工具调用时才发布结果通知并给出结束光效，
     * 纯问答与纯压缩运行静默结束。
     *
     * @param snapshot 终态快照
     * @author Joker.X
     */
    private fun onRunTerminal(snapshot: AgentRunSnapshot) {
        _taskActive.value = false
        scope.launch {
            screen.release()
            // 运行结束复位浏览器会话键，并回收超过空闲阈值的页面，避免常驻 WebView 累积。
            BrowserRunSession.end()
            BrowserSessionRegistry.releaseIdlePages()
        }
        if (snapshot.isCompactRun) return
        // 通用覆盖层只在应用退到后台时提示；前台由应用内状态自行表达。
        if (WindowRuntime.appForegroundFlow.value) return
        val success = snapshot.phase == AgentRunPhase.COMPLETED
        // 先发布灵动岛通知，再给出结束光效：覆盖层据此与通知同时出现、同时收起。
        AiIslandNoticeCenter.post(
            AiIslandNotice(
                text = AppRuntimeContext.application.getString(
                    if (success) AiRes.string.ai_island_run_done else AiRes.string.ai_island_run_failed,
                ),
                tone = if (success) AiIslandNoticeTone.SUCCESS else AiIslandNoticeTone.FAILURE,
            ),
        )
        _completion.value = AgentRunCompletion(
            tone = if (success) AgentRunCompletionTone.SUCCESS else AgentRunCompletionTone.FAILURE,
            id = completionSequence.incrementAndGet(),
        )
    }

    /**
     * 请求停止当前任务。
     *
     * @author Joker.X
     */
    fun requestStop() {
        coordinator.cancel()
        coordinator.finish()
    }

    /**
     * 请求暂停当前任务（用户接管）。
     *
     * @author Joker.X
     */
    fun requestPause() = coordinator.pause()

    /**
     * 请求继续当前任务。
     *
     * @author Joker.X
     */
    fun requestResume() = coordinator.resume()

    /**
     * 允许执行待确认的敏感动作。
     *
     * @author Joker.X
     */
    fun requestApproveConfirm() {
        val pending = _state.value.pendingConfirm ?: return
        coordinator.approve(pending.step.toString())
    }

    /**
     * 拒绝执行待确认的敏感动作。
     *
     * @author Joker.X
     */
    fun requestRejectConfirm() {
        val pending = _state.value.pendingConfirm ?: return
        coordinator.reject(pending.step.toString(), reason = "用户拒绝")
    }
}

/**
 * 判断本轮是否正在执行任务。
 *
 * 运行态覆盖聊天、工具调用与自动化操作；只有纯压缩运行不点亮。
 *
 * @return 正在运行时为 true
 * @author Joker.X
 */
internal fun AgentRunSnapshot.taskInProgress(): Boolean =
    phase in ACTIVE_PHASES && !isCompactRun

/**
 * 将 [AgentRunSnapshot] 映射为覆盖层可消费的 [AiRunSnapshot]。
 *
 * 通用覆盖层不再展示计划或执行步骤，只提供任务、当前状态与终态结果。
 *
 * @author Joker.X
 */
internal fun AgentRunSnapshot.toOverlaySnapshot(): AiRunSnapshot {
    val runningTool = runningTools.firstOrNull()
    val toolMessages = messages.filterIsInstance<AgentRunMessage.Tool>()
    val lastTool = toolMessages.lastOrNull()
    val currentTool = runningTool?.name ?: lastTool?.toolName
    val recentTools = (toolMessages.map { message -> message.toolName } + listOfNotNull(runningTool?.name))
        .distinct()
        .takeLast(3)
    return AiRunSnapshot(
    task = messages.filterIsInstance<AgentRunMessage.User>().firstOrNull()?.text.orEmpty(),
    message = overlayStatusText(),
    currentTool = currentTool,
    currentToolRunning = runningTool != null,
    recentTools = recentTools,
    lastToolSummary = lastTool?.summary,
    running = phase == AgentRunPhase.RUNNING || phase == AgentRunPhase.AWAITING_APPROVAL,
    paused = phase == AgentRunPhase.PAUSED,
    outcome = when (phase) {
        AgentRunPhase.COMPLETED -> AiRunOutcome.SUCCESS
        AgentRunPhase.FAILED, AgentRunPhase.CANCELLED -> AiRunOutcome.FAILURE
        else -> null
    },
    pendingConfirm = pendingApprovals.firstOrNull()?.let { approval ->
        PendingConfirm(step = approval.round, description = approval.toolName)
    },
    isCompactRun = isCompactRun,
    )
}

/**
 * 生成通用运行状态文案。
 *
 * @return 当前阶段的可读状态
 * @author Joker.X
 */
private fun AgentRunSnapshot.overlayStatusText(): String = when (phase) {
    AgentRunPhase.AWAITING_APPROVAL -> "等待你确认操作"
    AgentRunPhase.PAUSED -> "已暂停"
    AgentRunPhase.COMPLETED -> "已完成"
    AgentRunPhase.FAILED -> "运行失败"
    AgentRunPhase.CANCELLED -> "已停止"
    AgentRunPhase.RUNNING -> {
        val tool = runningTools.firstOrNull()
        val lastAssistant = messages.lastOrNull() as? AgentRunMessage.Assistant
        when {
            tool != null -> "正在执行：" + AiToolDisplay.name(tool.name)
            lastAssistant?.streaming == true -> "正在生成回复"
            else -> "正在思考"
        }
    }

    AgentRunPhase.IDLE -> "等待开始"
}

/**
 * 判断本轮运行是否执行过工具调用。
 *
 * 工具事件在纯聊天中不会出现，供需要区分「聊天」与「工具运行」的调用方使用；
 * 通用覆盖层本身只使用 [taskInProgress]。
 *
 * @return 执行过工具调用时为 true
 * @author Joker.X
 */
internal fun AgentRunSnapshot.executedTools(): Boolean {
    if (isCompactRun) return false
    return runningTools.isNotEmpty() ||
        pendingApprovals.isNotEmpty() ||
        messages.any { message -> message is AgentRunMessage.Tool }
}

/** 运行仍可继续推进的阶段。 */
private val ACTIVE_PHASES = setOf(
    AgentRunPhase.RUNNING,
    AgentRunPhase.PAUSED,
    AgentRunPhase.AWAITING_APPROVAL,
)