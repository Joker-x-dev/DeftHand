package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunMessage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.mergedWith

/**
 * 运行用量到统计模型的转换。
 *
 * 只处理本轮各次上报的合并与字段过滤：已知值累加、未知字段保持未知，
 * 让界面按是否有值决定展示而不是用 0 填充。
 *
 * @author Joker.X
 */

/**
 * 把一轮内各次用量上报合并为统计模型。
 *
 * @return 可展示的统计，本轮没有用量上报时为 null
 * @author Joker.X
 */
internal fun List<AgentRunMessage.Assistant>.toRunStats(): AiRunStats? =
    mapNotNull { message -> message.usage }
        .reduceOrNull { accumulator, usage -> accumulator.mergedWith(usage) }
        ?.toRunStats()

/**
 * 单次用量上报转换为统计模型。
 *
 * @return 可展示的统计，字段全部未知时为 null
 * @author Joker.X
 */
internal fun AgentTokenUsage.toRunStats(): AiRunStats? {
    val stats = AiRunStats(
        llmMs = llmMs ?: 0L,
        toolMs = toolMs ?: 0L,
        // 首字与解码数据在未上报时保持 null，由界面隐藏对应行而不是显示 0。
        ttftMs = ttftMs?.takeIf { value -> value > 0L },
        ttftSteps = ttftSteps?.takeIf { value -> value > 0 },
        decodeMs = decodeMs?.takeIf { value -> value > 0L },
        decodeTokens = decodeTokens?.takeIf { value -> value > 0 },
        inputTokens = (inputTokens ?: 0).toLong(),
        outputTokens = (outputTokens ?: 0).toLong(),
        reasoningTokens = (reasoningTokens ?: 0).toLong(),
        cachedTokens = (cachedTokens ?: 0).toLong(),
        cacheWriteTokens = (cacheWriteTokens ?: 0).toLong(),
        contextTokens = contextTokens,
        requestCount = 1,
    )
    return stats.takeIf { it.hasAny }
}
