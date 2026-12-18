package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentStepSnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentUsageSnapshot
import com.joker.defthand.feature.ai.api.model.subagent.takeLastUtf16Safe
import com.joker.defthand.feature.ai.api.model.subagent.takeUtf16Safe
import com.joker.defthand.feature.ai.api.model.subagent.truncateWithEllipsis

/**
 * 子智能体步进跟踪器。
 *
 * 把子运行的事件流投影为可发布的活动快照：思考、正文增量与工具步骤随事件推进刷新，
 * 用量按模型上报累计，终态由完成、失败与取消入口写入。事件来自子运行协程，快照读取来自
 * 父运行事件发布，两者通过实例锁串行化。
 *
 * @param subagentId 子智能体标识
 * @param modeLabel 展示模式标签
 * @param description 任务标题
 * @param prompt 任务指令
 * @param model 实际模型展示名
 * @param resumed 是否为续接运行
 * @param readonly 是否只读
 * @param forked 是否继承父历史
 * @param parentRunId 父运行标识
 * @param parentToolCallId 父工具调用标识
 * @param sessionScopeKey 会话作用域键
 */
internal class SubagentStepTracker(
    private val subagentId: String,
    private val modeLabel: String,
    private val description: String,
    private val prompt: String,
    private val model: String,
    private val resumed: Boolean,
    private val readonly: Boolean,
    private val forked: Boolean,
    private val parentRunId: String,
    private val parentToolCallId: String,
    private val sessionScopeKey: String,
) {

    /** 状态锁。 */
    private val lock = Any()

    /** 步骤列表。 */
    private val steps = mutableListOf<SubagentStepSnapshot>()

    /** 累计工具调用次数。 */
    private var totalToolSteps = 0

    /** 当前状态。 */
    private var status = SubagentActivitySnapshot.STATUS_RUNNING

    /** 结束原因。 */
    private var stopReason = ""

    /** 当前动作文案。 */
    private var currentAction = ACTION_THINKING

    /** 各轮正文增量。 */
    private val roundTexts = linkedMapOf<Int, StringBuilder>()

    /** 最终输出。 */
    private var finalOutput = ""

    /** 失败或停止说明。 */
    private var errorText: String? = null

    /** 累计用量。 */
    private var inputTokens = 0L
    private var cachedTokens = 0L
    private var cacheWriteTokens = 0L
    private var outputTokens = 0L
    private var reasoningTokens = 0L
    private var llmMs = 0L

    /** 累计用量是否包含任一非零项。 */
    private var usageReported = false

    /** 标记进入排队状态。 */
    fun markQueued() = synchronized(lock) {
        status = SubagentActivitySnapshot.STATUS_QUEUED
        currentAction = ACTION_QUEUED
    }

    /** 标记开始运行。 */
    fun markRunning() = synchronized(lock) {
        if (status == SubagentActivitySnapshot.STATUS_QUEUED) {
            status = SubagentActivitySnapshot.STATUS_RUNNING
            currentAction = ACTION_THINKING
        }
    }

    /**
     * 消费子运行事件。
     *
     * @param event 子运行事件
     * @return 是否应立即发布快照
     */
    fun onEvent(event: AgentEvent): Boolean = synchronized(lock) {
        when (event) {
            is AgentEvent.RoundStarted -> {
                status = SubagentActivitySnapshot.STATUS_RUNNING
                currentAction = if (event.round <= 1) ACTION_THINKING else "第 " + event.round + " 轮思考…"
                true
            }

            is AgentEvent.AssistantBlockDelta -> when (event.kind) {
                AgentEvent.AssistantBlockKind.THINKING -> {
                    upsertThinkingDelta(event.round, event.index, event.delta)
                    currentAction = ACTION_THINKING
                    false
                }

                AgentEvent.AssistantBlockKind.TEXT -> {
                    roundTexts.getOrPut(event.round) { StringBuilder() }.append(event.delta)
                    currentAction = ACTION_REPORTING
                    false
                }

                AgentEvent.AssistantBlockKind.TOOL_CALL -> false
            }

            is AgentEvent.AssistantBlockEnd -> when (event.kind) {
                AgentEvent.AssistantBlockKind.THINKING -> {
                    finishThinking(event.round, event.index, event.replacementContent)
                    true
                }

                AgentEvent.AssistantBlockKind.TEXT -> {
                    event.replacementContent?.let { content -> roundTexts[event.round] = StringBuilder(content) }
                    true
                }

                AgentEvent.AssistantBlockKind.TOOL_CALL -> false
            }

            is AgentEvent.ToolStarted -> {
                finishRunningThinking()
                val stepId = "tool-" + event.round + "-" + event.toolCallId
                val title = event.argsPreview.ifBlank { event.name }
                if (steps.none { step -> step.id == stepId }) {
                    totalToolSteps += 1
                    appendStepBounded(
                        SubagentStepSnapshot(
                            id = stepId,
                            kind = SubagentStepSnapshot.KIND_TOOL,
                            title = title,
                            detail = event.command?.trim().orEmpty().takeUtf16Safe(MAX_STEP_DETAIL_CHARS),
                            status = SubagentStepSnapshot.STATUS_RUNNING,
                            toolName = event.name,
                        ),
                    )
                }
                currentAction = title
                true
            }

            is AgentEvent.ToolFinished -> {
                val stepId = "tool-" + event.round + "-" + event.toolCallId
                val index = steps.indexOfLast { step -> step.id == stepId }
                val stepStatus = if (event.success == false) {
                    SubagentStepSnapshot.STATUS_FAILED
                } else {
                    SubagentStepSnapshot.STATUS_SUCCESS
                }
                if (index >= 0) {
                    val current = steps[index]
                    val headDetail = event.command?.trim()?.takeIf { it.isNotBlank() } ?: current.detail
                    val combinedDetail = listOfNotNull(
                        headDetail.takeIf { it.isNotBlank() },
                        event.resultSummary.trim().takeIf { it.isNotBlank() },
                    ).joinToString("\n").takeUtf16Safe(MAX_STEP_DETAIL_CHARS)
                    steps[index] = current.copy(status = stepStatus, detail = combinedDetail)
                }
                currentAction = ACTION_ANALYZING
                true
            }

            is AgentEvent.ModelRetryScheduled -> {
                val delaySeconds = (event.delayMs / 1_000L).coerceAtLeast(1L)
                currentAction = "模型暂时不可用，" + delaySeconds + " 秒后重试（" +
                    event.attempt + "/" + event.maxAttempts + "）…"
                true
            }

            is AgentEvent.UsageReceived -> {
                addUsage(event.usage)
                false
            }

            is AgentEvent.ContextCompaction -> {
                if (event.phase == AgentEvent.ContextCompaction.PHASE_COMPLETED) {
                    event.usage?.let { usage -> addUsage(usage) }
                }
                false
            }

            else -> false
        }
    }

    /**
     * 记录运行正常完成。
     *
     * @param content 最终正文
     * @param reason 结束原因
     */
    fun markCompleted(content: String, reason: String) = synchronized(lock) {
        finishRunningThinking()
        status = SubagentActivitySnapshot.STATUS_COMPLETED
        stopReason = reason
        finalOutput = content.trim().takeUtf16Safe(MAX_PERSISTED_OUTPUT_CHARS)
        currentAction = if (totalToolSteps > 0) "完成 · " + totalToolSteps + " 次工具调用" else ACTION_COMPLETED
    }

    /**
     * 记录运行失败。
     *
     * @param error 失败说明
     * @param partial 部分输出
     * @param reason 结束原因
     */
    fun markFailed(error: String, partial: String, reason: String) = synchronized(lock) {
        finishAllRunning(SubagentStepSnapshot.STATUS_FAILED)
        status = SubagentActivitySnapshot.STATUS_FAILED
        stopReason = reason
        errorText = error.takeUtf16Safe(1_000)
        if (partial.isNotBlank()) finalOutput = partial.takeUtf16Safe(MAX_PARTIAL_OUTPUT_CHARS)
        currentAction = error.lineSequence().firstOrNull()?.takeUtf16Safe(80) ?: ACTION_FAILED
    }

    /**
     * 记录运行被取消或由用户停止。
     *
     * @param partial 部分输出
     * @param reason 结束原因
     */
    fun markCancelled(partial: String, reason: String) = synchronized(lock) {
        finishAllRunning(SubagentStepSnapshot.STATUS_FAILED)
        status = SubagentActivitySnapshot.STATUS_CANCELLED
        stopReason = reason
        errorText = ACTION_STOPPED
        if (partial.isNotBlank()) finalOutput = partial.takeUtf16Safe(MAX_PARTIAL_OUTPUT_CHARS)
        currentAction = ACTION_STOPPED
    }

    /**
     * 读取当前运行状态。
     *
     * @return 状态取值
     */
    fun status(): String = synchronized(lock) { status }

    /**
     * 读取当前结束原因。
     *
     * @return 结束原因
     */
    fun stopReason(): String = synchronized(lock) { stopReason }

    /**
     * 回收部分输出。
     *
     * @return 已有最终输出或已完成轮次的正文；无正文时回落已完成步骤摘要
     */
    fun partialOutput(): String = synchronized(lock) {
        if (finalOutput.isNotBlank()) return finalOutput.takeLastUtf16Safe(MAX_PARTIAL_OUTPUT_CHARS)
        val streamed = roundTexts.values
            .map { builder -> builder.toString().trim() }
            .filter { text -> text.isNotEmpty() }
            .joinToString("\n\n")
            .takeLastUtf16Safe(MAX_PARTIAL_OUTPUT_CHARS)
        if (streamed.isNotBlank()) return streamed
        val completedTools = steps
            .filter { step -> step.kind == SubagentStepSnapshot.KIND_TOOL && step.status == SubagentStepSnapshot.STATUS_SUCCESS }
            .takeLast(8)
        if (completedTools.isEmpty()) return ""
        buildString {
            appendLine("[已完成步骤记录]")
            completedTools.forEach { step ->
                append("- ").append(step.title.ifBlank { step.toolName })
                if (step.detail.isNotBlank()) {
                    append(": ").append(step.detail.lineSequence().firstOrNull().orEmpty().takeUtf16Safe(160))
                }
                appendLine()
            }
        }.trim().takeLastUtf16Safe(MAX_PARTIAL_OUTPUT_CHARS)
    }

    /**
     * 读取累计工具调用次数。
     *
     * @return 工具调用次数
     */
    fun toolCount(): Int = synchronized(lock) { totalToolSteps }

    /**
     * 读取未折叠的完整步骤列表。
     *
     * @return 步骤列表副本
     */
    fun fullSteps(): List<SubagentStepSnapshot> = synchronized(lock) { steps.toList() }

    /**
     * 读取当前累计用量。
     *
     * @return 用量快照，未上报任何非零项时为 null
     */
    fun currentUsage(): SubagentUsageSnapshot? = synchronized(lock) {
        if (!usageReported) {
            null
        } else {
            SubagentUsageSnapshot(
                inputTokens = inputTokens,
                cachedTokens = cachedTokens,
                cacheWriteTokens = cacheWriteTokens,
                outputTokens = outputTokens,
                reasoningTokens = reasoningTokens,
                llmMs = llmMs,
            )
        }
    }

    /**
     * 生成用于事件发布的受限快照。
     *
     * @return 预算内的活动快照
     */
    fun wireSnapshot(): SubagentActivitySnapshot = snapshot().let { snapshot -> snapshot.boundedForWire() }

    /**
     * 生成完整活动快照。
     *
     * @return 活动快照
     */
    fun snapshot(): SubagentActivitySnapshot = synchronized(lock) {
        val liveOutput = if (finalOutput.isNotBlank()) {
            finalOutput.takeUtf16Safe(MAX_WIRE_OUTPUT_CHARS)
        } else {
            roundTexts.values.lastOrNull()?.toString()?.trim().orEmpty().takeLastUtf16Safe(MAX_WIRE_OUTPUT_CHARS)
        }
        val retainedSteps = steps.takeLast(MAX_WIRE_STEPS)
        SubagentActivitySnapshot(
            subagentId = subagentId,
            subagentType = modeLabel,
            description = description,
            prompt = prompt.takeUtf16Safe(MAX_SNAPSHOT_PROMPT_CHARS),
            model = model,
            resumed = resumed,
            readonly = readonly,
            forked = forked,
            status = status,
            stopReason = stopReason,
            currentAction = currentAction,
            steps = retainedSteps,
            output = liveOutput,
            error = errorText,
            usage = currentUsageLocked(),
            totalToolSteps = totalToolSteps,
            omittedSteps = (steps.size - retainedSteps.size).coerceAtLeast(0),
            parentRunId = parentRunId,
            parentToolCallId = parentToolCallId,
            sessionScopeKey = sessionScopeKey,
        )
    }

    /**
     * 更新思考步骤的增量内容。
     *
     * @param round 所属轮次
     * @param index 块序号
     * @param delta 增量文本
     */
    private fun upsertThinkingDelta(round: Int, index: Int, delta: String) {
        val stepId = "thinking-" + round + "-" + index
        val existingIndex = steps.indexOfFirst { step -> step.id == stepId }
        if (existingIndex >= 0) {
            val current = steps[existingIndex]
            steps[existingIndex] = current.copy(
                detail = (current.detail + delta).takeLastUtf16Safe(MAX_STEP_DETAIL_CHARS),
                status = SubagentStepSnapshot.STATUS_RUNNING,
            )
        } else {
            appendStepBounded(
                SubagentStepSnapshot(
                    id = stepId,
                    kind = SubagentStepSnapshot.KIND_THINKING,
                    title = ACTION_THINKING_TITLE,
                    detail = delta.takeLastUtf16Safe(MAX_STEP_DETAIL_CHARS),
                    status = SubagentStepSnapshot.STATUS_RUNNING,
                ),
            )
        }
    }

    /**
     * 结束思考步骤。
     *
     * @param round 所属轮次
     * @param index 块序号
     * @param replacement 替换正文，可为空
     */
    private fun finishThinking(round: Int, index: Int, replacement: String?) {
        val stepId = "thinking-" + round + "-" + index
        val existingIndex = steps.indexOfFirst { step -> step.id == stepId }
        if (existingIndex >= 0) {
            val current = steps[existingIndex]
            steps[existingIndex] = current.copy(
                detail = (replacement ?: current.detail).trim().takeLastUtf16Safe(MAX_STEP_DETAIL_CHARS),
                status = SubagentStepSnapshot.STATUS_SUCCESS,
            )
        }
    }

    /**
     * 把仍在运行的思考步骤标记为成功。
     */
    private fun finishRunningThinking() {
        for (index in steps.indices) {
            val step = steps[index]
            if (step.kind == SubagentStepSnapshot.KIND_THINKING && step.status == SubagentStepSnapshot.STATUS_RUNNING) {
                steps[index] = step.copy(status = SubagentStepSnapshot.STATUS_SUCCESS)
            }
        }
    }

    /**
     * 把仍在运行的步骤标记为指定终态。
     *
     * @param terminalStatus 终态状态
     */
    private fun finishAllRunning(terminalStatus: String) {
        for (index in steps.indices) {
            val step = steps[index]
            if (step.status == SubagentStepSnapshot.STATUS_RUNNING) {
                steps[index] = step.copy(status = terminalStatus)
            }
        }
    }

    /**
     * 追加步骤并在超过持久化上限时移除最早步骤。
     *
     * @param step 新步骤
     */
    private fun appendStepBounded(step: SubagentStepSnapshot) {
        if (steps.size >= MAX_PERSISTED_STEPS) steps.removeAt(0)
        steps += step
    }

    /**
     * 累加一次模型用量上报。
     *
     * @param usage 用量
     */
    private fun addUsage(usage: AgentTokenUsage) {
        val input = usage.inputTokens ?: 0
        val cached = usage.cachedTokens ?: 0
        val cacheWrite = usage.cacheWriteTokens ?: 0
        val output = usage.outputTokens ?: 0
        val reasoning = usage.reasoningTokens ?: 0
        val millis = usage.llmMs ?: 0L
        if (input > 0 || cached > 0 || cacheWrite > 0 || output > 0 || reasoning > 0 || millis > 0L) {
            usageReported = true
        }
        inputTokens += input
        cachedTokens += cached
        cacheWriteTokens += cacheWrite
        outputTokens += output
        reasoningTokens += reasoning
        llmMs += millis
    }

    /**
     * 在持有锁时构造用量快照。
     *
     * @return 用量快照
     */
    private fun currentUsageLocked(): SubagentUsageSnapshot? = if (!usageReported) {
        null
    } else {
        SubagentUsageSnapshot(
            inputTokens = inputTokens,
            cachedTokens = cachedTokens,
            cacheWriteTokens = cacheWriteTokens,
            outputTokens = outputTokens,
            reasoningTokens = reasoningTokens,
            llmMs = llmMs,
        )
    }

    companion object {

        /** 默认动作文案。 */
        const val ACTION_THINKING = "正在思考…"

        /** 思考步骤标题。 */
        const val ACTION_THINKING_TITLE = "思考"

        /** 整理汇报动作。 */
        const val ACTION_REPORTING = "正在整理汇报…"

        /** 分析结果动作。 */
        const val ACTION_ANALYZING = "正在分析结果…"

        /** 排队动作。 */
        const val ACTION_QUEUED = "排队等待执行…"

        /** 已完成动作。 */
        const val ACTION_COMPLETED = "完成"

        /** 失败动作。 */
        const val ACTION_FAILED = "执行失败"

        /** 已停止动作。 */
        const val ACTION_STOPPED = "已停止"

        /** 快照中任务指令的最大字符数。 */
        const val MAX_SNAPSHOT_PROMPT_CHARS = 4_000

        /** 单步详情最大字符数。 */
        const val MAX_STEP_DETAIL_CHARS = 2_000

        /** 事件中汇报正文的最大字符数。 */
        const val MAX_WIRE_OUTPUT_CHARS = 12_000

        /** 部分输出最大字符数。 */
        const val MAX_PARTIAL_OUTPUT_CHARS = 16_000

        /** 持久化最终输出最大字符数。 */
        const val MAX_PERSISTED_OUTPUT_CHARS = 64_000

        /** 事件中最多携带的步骤数。 */
        const val MAX_WIRE_STEPS = 48

        /** 实例保留的最大步骤数。 */
        const val MAX_PERSISTED_STEPS = 256
    }
}
