package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage

/**
 * 运行耗时实测器。
 *
 * 服务商的用量上报只包含 Token 数，模型与工具耗时由运行事件的时间戳实测：轮次开始到用量上报为
 * 模型耗时，轮次开始到首个正文或思考分片为首字延迟，首字到用量上报为解码耗时，工具开始到结束为
 * 工具调用耗时。所有耗时都来自真实事件时间，缺失计时点时保持未知。
 *
 * 同一轮可能收到多次用量上报，只有首次上报携带本轮耗时，避免累计字段被重复计算。
 *
 * @param clockMs 毫秒时钟，测试可注入固定时钟
 * @author Joker.X
 */
internal class AgentRunTiming(
    private val clockMs: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
) {

    /** 当前轮次序号。 */
    private var round: Int = 0

    /** 当前轮次请求开始时刻。 */
    private var roundStartedAtMs: Long? = null

    /** 当前轮次首个正文或思考分片时刻。 */
    private var firstTokenAtMs: Long? = null

    /** 已测量但尚未随用量上报的工具耗时。 */
    private var pendingToolMs: Long = 0L

    /** 工具调用开始时刻，按调用标识记录。 */
    private val toolStartedAtMs = mutableMapOf<String, Long>()

    /** 已上报过耗时的轮次。 */
    private val timedRounds = mutableSetOf<Int>()

    /**
     * 按事件时间戳补全用量上报中的耗时字段。
     *
     * @param event 运行事件
     * @return 补全耗时后的运行事件，非用量事件原样返回
     * @author Joker.X
     */
    fun enrich(event: AgentEvent): AgentEvent = when (event) {
        is AgentEvent.RoundStarted -> {
            round = event.round
            roundStartedAtMs = clockMs()
            firstTokenAtMs = null
            event
        }

        is AgentEvent.AssistantBlockDelta -> {
            if (event.kind == AgentEvent.AssistantBlockKind.TEXT ||
                event.kind == AgentEvent.AssistantBlockKind.THINKING
            ) {
                if (firstTokenAtMs == null) firstTokenAtMs = clockMs()
            }
            event
        }

        is AgentEvent.ToolStarted -> {
            toolStartedAtMs[event.toolCallId] = clockMs()
            event
        }

        is AgentEvent.ToolFinished -> {
            toolStartedAtMs.remove(event.toolCallId)?.let { startedAt ->
                pendingToolMs += (clockMs() - startedAt).coerceAtLeast(0L)
            }
            event
        }

        is AgentEvent.UsageReceived -> event.copy(usage = event.usage.withMeasuredTiming(event.round))

        else -> event
    }

    /**
     * 读取并清空待归集的工具耗时。
     *
     * @return 工具耗时，没有新测量值时为 0
     * @author Joker.X
     */
    private fun consumeToolMs(): Long = pendingToolMs.also { pendingToolMs = 0L }

    /**
     * 用实测时间补全一次用量上报。
     *
     * @param reportedRound 上报所属轮次
     * @return 补全耗时后的用量
     * @author Joker.X
     */
    private fun AgentTokenUsage.withMeasuredTiming(reportedRound: Int): AgentTokenUsage {
        val now = clockMs()
        val startedAt = roundStartedAtMs?.takeIf { reportedRound == round }
        val firstToken = firstTokenAtMs?.takeIf { startedAt != null }
        val firstReport = timedRounds.add(reportedRound)
        val toolMs = consumeToolMs()
        val llmMs = if (startedAt != null && firstReport) (now - startedAt).coerceAtLeast(0L) else null
        val ttftMs = if (startedAt != null && firstToken != null && firstReport) {
            (firstToken - startedAt).coerceAtLeast(0L)
        } else {
            null
        }
        val decodeMs = if (firstToken != null && firstReport) {
            (now - firstToken).coerceAtLeast(0L)
        } else {
            null
        }
        // 服务商已上报的耗时优先，实测值只补空缺，避免覆盖更精确的上报值。
        return copy(
            llmMs = this.llmMs ?: llmMs,
            toolMs = this.toolMs ?: toolMs.takeIf { it > 0L },
            ttftMs = this.ttftMs ?: ttftMs,
            ttftSteps = this.ttftSteps ?: if (ttftMs != null) 1 else null,
            decodeMs = this.decodeMs ?: decodeMs,
            decodeTokens = this.decodeTokens ?: this.outputTokens?.takeIf { decodeMs != null },
        )
    }

    private companion object {

        /** 每秒纳秒数。 */
        const val NANOS_PER_MILLI = 1_000_000L
    }
}