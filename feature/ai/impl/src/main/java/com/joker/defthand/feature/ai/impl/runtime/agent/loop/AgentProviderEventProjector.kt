package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderEvent

/**
 * Provider 流式事件到运行事件的投影。
 *
 * 请求开始、响应头、服务商托管工具与检索建议只属于协议层诊断，不下沉到运行事件；用量与输出块
 * 逐条投影，思考增量同时累积到本轮结果。思考块的起止时刻按运行实例记录，换算为块结束事件的耗时。
 *
 * @author Joker.X
 */
internal class AgentProviderEventProjector {

/**
 * 思考块开始时刻（单调时钟，纳秒），键为轮次与块序号。
 *
 * 服务商协议通常不提供块耗时，运行层在块开始事件到达时记录起点，块结束事件到达时换算耗时；
 * 计时口径是「事件到达时间」，不是服务商自报的推理耗时。
 */
private val thinkingBlockStartNanos = mutableMapOf<Pair<Int, Int>, Long>()

    /**
     * 把 Provider 流式事件投影为运行事件。
     *
     * 请求开始、响应头、服务商托管工具与检索建议只属于协议层诊断，不下沉到运行事件；用量与输出块
     * 逐条投影，思考增量同时累积到本轮结果。
     *
     * @param state 运行状态
     * @param round 事件所属轮次
     * @param event Provider 流式事件
     * @author Joker.X
     */
    internal fun handleProviderEvent(
        state: AgentRunState,
        round: Int,
        event: ProviderEvent,
    ) {
        when (event) {
            is ProviderEvent.Usage -> {
                state.session.observeContextTokens(event.contextInputTokens)
                state.emit(AgentEvent.UsageReceived(round, event.usage))
            }

            is ProviderEvent.BlockStart -> {
                if (event.kind == AgentEvent.AssistantBlockKind.THINKING) {
                    thinkingBlockStartNanos.getOrPut(round to event.index) { System.nanoTime() }
                }
                state.emit(
                    AgentEvent.AssistantBlockStart(
                        round = round,
                        kind = event.kind,
                        index = event.index,
                        blockId = event.blockId,
                        name = event.name,
                        startedAtEpochMs = if (event.kind == AgentEvent.AssistantBlockKind.THINKING) {
                            System.currentTimeMillis()
                        } else {
                            null
                        },
                    ),
                )
            }

            is ProviderEvent.BlockDelta -> {
                if (event.kind == AgentEvent.AssistantBlockKind.THINKING) {
                    state.reasoning.append(event.delta)
                    // 部分协议只下发增量、不补开始事件，以首个增量到达时间作为起点。
                    thinkingBlockStartNanos.putIfAbsent(round to event.index, System.nanoTime())
                }
                state.emit(
                    AgentEvent.AssistantBlockDelta(
                        round = round,
                        kind = event.kind,
                        index = event.index,
                        deltaChars = event.delta.length,
                        delta = event.delta,
                    ),
                )
            }

            is ProviderEvent.BlockEnd -> state.emit(
                AgentEvent.AssistantBlockEnd(
                    round = round,
                    kind = event.kind,
                    index = event.index,
                    blockId = event.blockId,
                    name = event.name,
                    contentChars = event.content.length,
                    replacementContent = event.content.takeIf { event.replaceContent },
                    elapsedMs = if (event.kind == AgentEvent.AssistantBlockKind.THINKING) {
                        thinkingBlockStartNanos.remove(round to event.index)?.let { startedAt ->
                            ((System.nanoTime() - startedAt) / NANOS_PER_MILLI).coerceAtLeast(0L)
                        }
                    } else {
                        null
                    },
                ),
            )

            ProviderEvent.RequestStarted,
            is ProviderEvent.ResponseHeaders,
            is ProviderEvent.HostedToolStarted,
            is ProviderEvent.HostedToolFinished,
            is ProviderEvent.SearchSuggestions,
            is ProviderEvent.Completed,
            -> Unit
        }
    }
}
