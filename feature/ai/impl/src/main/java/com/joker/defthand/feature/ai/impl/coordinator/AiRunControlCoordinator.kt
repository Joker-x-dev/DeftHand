package com.joker.defthand.feature.ai.impl.coordinator

import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.ai.impl.model.AiChatEntry
import com.joker.defthand.feature.ai.impl.model.AiSessionStats
import com.joker.defthand.feature.ai.impl.model.sessionStatsOf
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentContextCompactor
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentContextSession
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentCompactionPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunCompaction
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunUsage
import com.joker.defthand.feature.ai.impl.runtime.chat.AiChatTranscriptRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * AI 运行控制协调器。
 *
 * 从对话运行快照派生运行阶段、待审批请求、用量统计与上下文压缩状态，并把取消、暂停、继续、
 * 补充指令、审批决策与压缩入口统一转发到协调器命令入口。
 *
 * @param scope 视图模型协程作用域
 * @param chatController 对话运行接入层
 * @param transcriptRecorder 对话消息落库器
 * @param messages 当前会话的消息列表
 * @author Joker.X
 */
internal class AiRunControlCoordinator(
    private val scope: CoroutineScope,
    private val chatController: AiAgentChatController,
    private val transcriptRecorder: AiChatTranscriptRecorder,
    private val messages: StateFlow<List<AiChatEntry>>,
) {

    /** 当前运行阶段。 */
    val runPhase: StateFlow<AgentRunPhase> = chatController.snapshot
        .map { snapshot -> snapshot.phase }
        .stateIn(scope, SharingStarted.Eagerly, AgentRunPhase.IDLE)

    /** 等待用户审批的工具请求。 */
    val pendingApprovals = combine(chatController.snapshot, chatController.pendingAuthorization) { snapshot, pending ->
        if (pending == null) snapshot.pendingApprovals else listOf(pending)
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** 当前运行的用量统计。 */
    val runUsage: StateFlow<AgentRunUsage> = chatController.snapshot
        .map { snapshot -> snapshot.usage }
        .stateIn(scope, SharingStarted.Eagerly, AgentRunUsage())

    /** 最近一次上下文压缩状态。 */
    val compaction: StateFlow<AgentRunCompaction?> = chatController.snapshot
        .map { snapshot -> snapshot.compaction }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** 当前或最近一次运行是否为压缩操作：覆盖层与任务控制据此过滤。 */
    val isCompactRun: StateFlow<Boolean> = chatController.snapshot
        .map { snapshot -> snapshot.isCompactRun }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /** 压缩运行状态：STARTED 时返回 true（进行中），COMPLETED/FAILED 时返回 null，其他时返回 null。 */
    val isCompactingNow: StateFlow<Boolean> = combine(
        compaction,
        runPhase,
    ) { c, phase ->
        phase == AgentRunPhase.RUNNING && c?.phase == AgentCompactionPhase.STARTED
    }.stateIn(scope, SharingStarted.Eagerly, false)

    /** 压缩结束后的提示文案；进行中时为 null，由界面展示进行态。 */
    val compactResultText: StateFlow<String?> = compaction.map { result ->
        when (result?.phase) {
            AgentCompactionPhase.COMPLETED -> AppRuntimeContext.application.getString(
                AiRes.string.ai_context_compaction_completed,
                result.archiveId.ifBlank { "-" },
            )

            // 无安全折叠边界、压缩后没有变短、未达阈值：都属于「无需压缩」，不能按失败展示。
            AgentCompactionPhase.FAILED -> AppRuntimeContext.application.getString(
                if (result.reasonCode in NOT_COMPACTABLE_REASONS) {
                    AiRes.string.ai_context_compaction_skipped
                } else {
                    AiRes.string.ai_context_compaction_failed_kept
                },
            )

            else -> null
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** 会话累计统计：按轮汇总历史与本轮用量，压缩数据取当前运行的累计值。 */
    val sessionStats: StateFlow<AiSessionStats> = combine(messages, runUsage) { entries, usage ->
        sessionStatsOf(entries, usage)
    }.stateIn(scope, SharingStarted.Eagerly, AiSessionStats())

    /** 当前模型的上下文窗口。 */
    val contextWindow: StateFlow<Int?> = chatController.contextWindow

    /** 压缩上下文按钮是否可点：与 Eta 同口径，存在可折叠的助手历史且当前没有活动运行。 */
    val canCompactContext: StateFlow<Boolean> = combine(
        messages,
        chatController.snapshot,
    ) { entries, snapshot ->
        entries.any { entry -> entry is AiChatEntry.Assistant } &&
            snapshot.phase !in listOf(AgentRunPhase.RUNNING, AgentRunPhase.PAUSED, AgentRunPhase.AWAITING_APPROVAL)
    }.stateIn(scope, SharingStarted.Eagerly, false)

    /** 取消当前运行。 */
    fun cancel() = chatController.cancel()

    /** 暂停当前运行。 */
    fun pause() = chatController.pause()

    /** 继续当前运行。 */
    fun resume() = chatController.resume()

    /**
     * 排入补充指令。
     *
     * @param text 补充指令正文
     * @return 入队成功时为 true
     * @author Joker.X
     */
    fun steer(text: String): Boolean = chatController.steer(text)

    /**
     * 允许本次工具调用。
     *
     * @param toolCallId 工具调用标识
     * @return 命中等待中的审批请求时为 true
     * @author Joker.X
     */
    fun approve(toolCallId: String): Boolean = chatController.approve(toolCallId)

    /**
     * 拒绝本次工具调用。
     *
     * @param toolCallId 工具调用标识
     * @param reason 拒绝说明
     * @return 命中等待中的审批请求时为 true
     * @author Joker.X
     */
    fun reject(toolCallId: String, reason: String = ""): Boolean =
        chatController.reject(toolCallId, reason)

    /**
     * 启动一次纯压缩运行。
     *
     * 守卫条件：不在分支创建中、该会话没有活动运行、canCompactContext 为真、模型未在切换。
     * 任一不满足直接返回，不报错。压缩以一次独立运行启动，不发起模型请求，
     * 只加载会话历史、执行压缩、落库并刷新统计。
     *
     * @author Joker.X
     */
    fun compactCurrentContext() {
        if (!canCompactContext.value) return
        val conversationId = AiConversationState.currentConversationId.value
        scope.launch {
            val history = transcriptRecorder.loadContextHistory(conversationId, "")
            chatController.startCompact(conversationId, history)
        }
    }

    private companion object {

        /** 判定为「无需压缩」的原因码：没有安全折叠边界、压缩后没有变短、未达到阈值。 */
        val NOT_COMPACTABLE_REASONS = setOf(
            AgentContextCompactor.REASON_NOT_COMPACTABLE,
            AgentContextCompactor.REASON_NO_REDUCTION,
            AgentContextSession.REASON_BELOW_THRESHOLD,
        )
    }
}
