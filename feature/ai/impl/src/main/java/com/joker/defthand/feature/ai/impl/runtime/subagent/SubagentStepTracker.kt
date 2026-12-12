package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 子代理步进跟踪器。
 *
 * 把嵌套运行的 [AgentEvent] 流投影为可展示的活动快照：当前动作、工具调用次数、轮次与 Token 用量
 * 随事件推进刷新，步骤明细交由 [SubagentStepLedger] 维护，终态由完成、失败与取消三个入口写入。
 *
 * 跟踪器自身保证线程安全：事件来自嵌套运行的生产协程，快照读取来自发布方与界面，
 * 两者通过同一把锁串行化；输出按轮次聚合，失败时回收已完成轮次的正文。
 *
 * @param subagentId 子代理运行标识
 * @param profileName 档案名
 * @param description 任务标签
 * @param task 任务描述
 * @author Joker.X
 */
internal class SubagentStepTracker(
    private val subagentId: String,
    private val profileName: String,
    private val description: String,
    private val task: String,
) {

    /** 状态锁。 */
    private val lock = Any()

    /** 步骤台账。 */
    private val ledger = SubagentStepLedger()

    /** 运行状态。 */
    private var status = SubagentStatus.RUNNING

    /** 当前动作。 */
    private var currentAction = ACTION_STARTING

    /** 已完成轮次。 */
    private var rounds = 0

    /** 各轮正文增量，用于失败时回收部分输出。 */
    private val roundOutputs = linkedMapOf<Int, StringBuilder>()

    /** 最终输出。 */
    private var finalOutput = ""

    /** 失败原因。 */
    private var errorText: String? = null

    /** 输入 Token 累计。 */
    private var inputTokens = 0

    /** 输出 Token 累计。 */
    private var outputTokens = 0

    /**
     * 消费一个运行事件。
     *
     * @param event 运行事件
     * @return 事件是否改变了值得立即展示的状态
     * @author Joker.X
     */
    fun onEvent(event: AgentEvent): Boolean = synchronized(lock) {
        when (event) {
            is AgentEvent.RunStarted -> {
                currentAction = ACTION_STARTING
                true
            }

            is AgentEvent.RoundStarted -> {
                rounds = event.round
                currentAction = if (event.round <= 1) ACTION_THINKING else "第 " + event.round + " 轮思考…"
                true
            }

            is AgentEvent.AssistantBlockDelta -> onBlockDelta(event)

            is AgentEvent.AssistantBlockEnd -> onBlockEnd(event)

            is AgentEvent.AssistantReceived -> {
                currentAction = ACTION_ANALYZING
                false
            }

            is AgentEvent.ToolStarted -> {
                ledger.finishRunningThinking()
                ledger.startTool(event.round, event.toolCallId, event.name, event.argsPreview)
                currentAction = "调用 " + event.name
                true
            }

            is AgentEvent.ToolFinished -> {
                ledger.finishTool(event.round, event.toolCallId, event.resultSummary, event.success)
                currentAction = ACTION_ANALYZING
                true
            }

            is AgentEvent.UsageReceived -> {
                inputTokens += event.usage.inputTokens ?: 0
                outputTokens += event.usage.outputTokens ?: 0
                false
            }

            is AgentEvent.RunFinished -> {
                status = SubagentStatus.COMPLETED
                currentAction = ACTION_COMPLETED
                true
            }

            is AgentEvent.RunFailed -> {
                status = SubagentStatus.FAILED
                errorText = event.message.ifBlank { event.code }
                currentAction = actionOf(errorText)
                true
            }

            is AgentEvent.Cancelled -> {
                status = SubagentStatus.CANCELLED
                errorText = ACTION_CANCELLED
                currentAction = ACTION_CANCELLED
                true
            }

            is AgentEvent.RoundFinished,
            is AgentEvent.ModelRetryScheduled,
            is AgentEvent.AssistantBlockStart,
            is AgentEvent.ToolApprovalRequired,
            is AgentEvent.ContextCompaction,
            -> false
        }
    }

    /**
     * 记录运行正常结束。
     *
     * @param content 最终正文
     * @author Joker.X
     */
    fun markCompleted(content: String) = synchronized(lock) {
        ledger.finishRunningThinking()
        status = SubagentStatus.COMPLETED
        finalOutput = content.trim().take(MAX_OUTPUT_CHARS)
        val tools = ledger.toolCount()
        currentAction = if (tools > 0) "完成 · " + tools + " 次工具调用" else ACTION_COMPLETED
    }

    /**
     * 记录运行失败。
     *
     * @param message 失败说明
     * @author Joker.X
     */
    fun markFailed(message: String) = synchronized(lock) {
        ledger.finishAllRunning(SubagentStepStatus.FAILED)
        status = SubagentStatus.FAILED
        errorText = message.ifBlank { ACTION_FAILED }.take(MAX_ERROR_CHARS)
        if (finalOutput.isBlank()) finalOutput = partialOutputLocked()
        currentAction = actionOf(errorText)
    }

    /**
     * 记录运行被取消。
     *
     * @author Joker.X
     */
    fun markCancelled() = synchronized(lock) {
        ledger.finishAllRunning(SubagentStepStatus.FAILED)
        status = SubagentStatus.CANCELLED
        errorText = ACTION_CANCELLED
        if (finalOutput.isBlank()) finalOutput = partialOutputLocked()
        currentAction = ACTION_CANCELLED
    }

    /**
     * 读取当前运行状态。
     *
     * @return 运行状态
     * @author Joker.X
     */
    fun status(): SubagentStatus = synchronized(lock) { status }

    /**
     * 读取工具调用次数。
     *
     * @return 工具调用次数
     * @author Joker.X
     */
    fun toolCallCount(): Int = synchronized(lock) { ledger.toolCount() }

    /**
     * 读取已完成轮次。
     *
     * @return 轮次数
     * @author Joker.X
     */
    fun roundCount(): Int = synchronized(lock) { rounds }

    /**
     * 生成当前活动快照。
     *
     * @return 活动快照
     * @author Joker.X
     */
    fun snapshot(): SubagentActivitySnapshot = synchronized(lock) {
        SubagentActivitySnapshot(
            subagentId = subagentId,
            profileName = profileName,
            description = description,
            task = task,
            status = status,
            currentAction = currentAction,
            toolCalls = ledger.toolCount(),
            rounds = rounds,
            steps = ledger.snapshot(),
            output = if (finalOutput.isNotBlank()) finalOutput else partialOutputLocked(),
            error = errorText,
            inputTokens = inputTokens,
            outputTokens = outputTokens,
        )
    }

    /**
     * 处理助手输出块增量。
     *
     * @param event 输出块事件
     * @return 是否需要立即发布
     * @author Joker.X
     */
    private fun onBlockDelta(event: AgentEvent.AssistantBlockDelta): Boolean = when (event.kind) {
        AgentEvent.AssistantBlockKind.THINKING -> {
            ledger.appendThinking(event.round, event.index, event.delta)
            currentAction = ACTION_THINKING
            false
        }

        AgentEvent.AssistantBlockKind.TEXT -> {
            roundOutputs.getOrPut(event.round) { StringBuilder() }.append(event.delta)
            currentAction = ACTION_REPORTING
            false
        }

        AgentEvent.AssistantBlockKind.TOOL_CALL -> false
    }

    /**
     * 处理助手输出块结束。
     *
     * @param event 输出块事件
     * @return 是否需要立即发布
     * @author Joker.X
     */
    private fun onBlockEnd(event: AgentEvent.AssistantBlockEnd): Boolean = when (event.kind) {
        AgentEvent.AssistantBlockKind.THINKING -> {
            ledger.finishThinking(event.round, event.index, event.replacementContent)
            true
        }

        AgentEvent.AssistantBlockKind.TEXT -> {
            event.replacementContent?.let { content ->
                roundOutputs[event.round] = StringBuilder(content)
            }
            true
        }

        AgentEvent.AssistantBlockKind.TOOL_CALL -> false
    }

    /**
     * 回收部分输出。
     *
     * @return 已完成轮次的正文拼接，受输出长度上限约束
     * @author Joker.X
     */
    private fun partialOutputLocked(): String = roundOutputs.values
        .map { builder -> builder.toString().trim() }
        .filter { text -> text.isNotEmpty() }
        .joinToString(separator = "\n\n")
        .takeLast(MAX_OUTPUT_CHARS)

    /**
     * 取失败说明的首行作为动作文案。
     *
     * @param message 失败说明
     * @return 动作文案
     * @author Joker.X
     */
    private fun actionOf(message: String?): String = message
        ?.lineSequence()
        ?.firstOrNull()
        ?.take(ACTION_CHARS)
        .orEmpty()

    /** 子代理步进跟踪的固定文案与上限。 */
    private companion object {

        /** 启动中动作。 */
        const val ACTION_STARTING = "正在启动…"

        /** 思考中动作。 */
        const val ACTION_THINKING = "正在思考…"

        /** 分析结果动作。 */
        const val ACTION_ANALYZING = "正在分析结果…"

        /** 整理汇报动作。 */
        const val ACTION_REPORTING = "正在整理汇报…"

        /** 完成动作。 */
        const val ACTION_COMPLETED = "已完成"

        /** 失败动作。 */
        const val ACTION_FAILED = "执行失败"

        /** 取消动作。 */
        const val ACTION_CANCELLED = "已停止"

        /** 动作说明最大字符数。 */
        const val ACTION_CHARS = 80

        /** 输出最大字符数。 */
        const val MAX_OUTPUT_CHARS = 12_000

        /** 失败原因最大字符数。 */
        const val MAX_ERROR_CHARS = 1_000
    }
}
