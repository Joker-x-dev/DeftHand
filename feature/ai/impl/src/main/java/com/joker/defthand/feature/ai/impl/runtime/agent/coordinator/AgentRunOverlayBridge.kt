package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.AiRunSnapshot
import com.joker.defthand.feature.ai.api.runtime.AutomationCompletionTone
import com.joker.defthand.feature.ai.api.runtime.AutomationOverlayControls
import com.joker.defthand.feature.ai.api.runtime.AutomationOverlayGateway
import com.joker.defthand.feature.ai.api.runtime.AutomationOwner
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
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 新引擎运行快照到旧悬浮窗格式的桥梁。
 *
 * 四周光圈、灵动岛、小窗等覆盖层订阅共享网关提供的 [AiRunSnapshot]，
 * 内部把 [AgentRunCoordinator] 的 [AgentRunSnapshot] 归约到兼容字段，
 * 并通过共享覆盖层网关注册普通 AI 的停止、暂停、继续与确认操作回调。
 *
 * 任务进入终态时给出一次结束光效：成功为绿色、失败或取消为红色，覆盖层播放完再收起光圈。
 * 纯问答与纯压缩运行不产生运行态与结果提示。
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

    /** 协程作用域，用于在快照变化时执行副作用（如发布通知）。 */
    private val scope: CoroutineScope = appScope

    init {
        // 注册普通 AI 的覆盖层控制回调，转发到协调器。
        AutomationOverlayGateway.registerControls(AutomationOwner.AI, object : AutomationOverlayControls {
            override fun requestStop() = stopRun()
            override fun requestPause() = coordinator.pause()
            override fun requestResume() = coordinator.resume()
            override fun requestApproveConfirm() = approvePending()
            override fun requestRejectConfirm() = rejectPending()
        })
        // 订阅协调器快照，按状态变化更新共享覆盖层并触发通知副作用。
        scope.launch {
            coordinator.snapshot.collect { agentSnapshot ->
                AutomationOverlayGateway.publish(AutomationOwner.AI, agentSnapshot.toOverlaySnapshot())
                if (agentSnapshot.phase in ACTIVE_PHASES) {
                    // 新一轮开始：清除上一轮的结束光效，避免复用旧结果。
                    AutomationOverlayGateway.clearCompletion()
                }
                AutomationOverlayGateway.publishTaskActive(
                    AutomationOwner.AI,
                    agentSnapshot.taskInProgress(),
                )
                if (agentSnapshot.phase.isTerminal) {
                    onRunTerminal(agentSnapshot)
                }
            }
        }
    }

    /**
     * 结束当前普通 AI 任务。
     *
     * @author Joker.X
     */
    private fun stopRun() {
        coordinator.cancel()
        coordinator.finish()
    }

    /** 允许执行待确认的敏感动作。 */
    private fun approvePending() {
        val pending = AutomationOverlayGateway.state.value.pendingConfirm ?: return
        coordinator.approve(pending.step.toString())
    }

    /** 拒绝执行待确认的敏感动作。 */
    private fun rejectPending() {
        val pending = AutomationOverlayGateway.state.value.pendingConfirm ?: return
        coordinator.reject(pending.step.toString(), reason = "用户拒绝")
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
        AutomationOverlayGateway.publishTaskActive(AutomationOwner.AI, false)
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
        AutomationOverlayGateway.complete(success)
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
        PendingConfirm(step = approval.round, description = AiToolDisplay.name(approval.toolName))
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
